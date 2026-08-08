package com.pixgo.app.core.transfer

import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.GalleryPendingEntry
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.file.StorageInfo
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.incremental.IncrementalImportManager
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class CompletedTransferFile(
    val sourcePath: String,
    val localPath: String,
    val sourceSize: Long = 0L,
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = "",
    val contentHash: String = "",
    val galleryEntry: GalleryPendingEntry? = null
)

data class TransferImportFinalizationResult(
    val success: Boolean,
    val importedCount: Int,
    val galleryPublishedCount: Int,
    val finalizedFiles: List<CompletedTransferFile> = emptyList(),
    val warningMessage: String? = null,
    val storageInfo: StorageInfo? = null,
    val finalizationProgress: String = ""
)

private data class FinalizedPathResult(
    val pathByOriginalLocalPath: Map<String, String> = emptyMap(),
    val galleryPublishedCount: Int = 0
)

@Singleton
class TransferImportFinalizer @Inject constructor(
    private val fileSaveHelper: FileSaveHelper,
    private val settingsRepository: SettingsRepository,
    private val incrementalImportManager: IncrementalImportManager,
    private val appLogger: AppLogger
) {
    private val galleryPublishSemaphore = Semaphore(4)

    suspend fun finalizeTransfer(files: List<CompletedTransferFile>, verifyIntegrity: Boolean = true): TransferImportFinalizationResult {
        if (files.isEmpty()) {
            return TransferImportFinalizationResult(
                success = true,
                importedCount = 0,
                galleryPublishedCount = 0
            )
        }

        val existingFiles = files.mapNotNull { item ->
            val file = File(item.localPath)
            if (!file.exists()) {
                appLogger.error("TransferImportFinalizer", "Completed transfer file missing: ${item.localPath}")
                return@mapNotNull null
            }
            item to file
        }

        if (existingFiles.size != files.size) {
            val missingEntries = files.filter { item -> existingFiles.none { it.first == item } }
            missingEntries.mapNotNull { it.galleryEntry }.let { entries ->
                fileSaveHelper.rollbackGalleryEntries(entries)
            }
            return TransferImportFinalizationResult(
                success = false,
                importedCount = 0,
                galleryPublishedCount = 0,
                warningMessage = "Some completed transfer files are missing, so the import could not be finalized."
            )
        }

        val warnings = mutableListOf<String>()
        val autoSyncGalleryEnabled = settingsRepository.autoSyncGallery.first()

        val finalizedFiles = existingFiles.map { (item, localFile) ->
            val contentHash = if (verifyIntegrity && item.contentHash.isBlank()) {
                runCatching { FileChecksum.computeFileHash(localFile) }.getOrDefault("")
            } else {
                item.contentHash
            }
            item.copy(contentHash = contentHash)
        }

        val importedCameraFiles = finalizedFiles.map { item ->
            buildImportedCameraFile(item, File(item.localPath))
        }

        val hasGalleryEntries = finalizedFiles.any { it.galleryEntry != null }

        val pathResult = if (hasGalleryEntries) {
            val result = finalizeWithGalleryEntries(finalizedFiles, autoSyncGalleryEnabled, warnings)
            appLogger.info(
                "TransferImportFinalizer",
                "Gallery-entry path: committed gallery entries"
            )
            result
        } else {
            finalizeLegacyPath(finalizedFiles, autoSyncGalleryEnabled, warnings)
        }
        val resolvedFinalizedFiles = finalizedFiles.map { item ->
            pathResult.pathByOriginalLocalPath[item.localPath]
                ?.let { finalPath -> item.copy(localPath = finalPath) }
                ?: item
        }

        incrementalImportManager.markAsImported(importedCameraFiles)
        appLogger.info(
            "TransferImportFinalizer",
            "Finalized ${finalizedFiles.size} files"
        )

        val finalStorageInfo = runCatching {
            val saveDir = fileSaveHelper.getSaveDirectory()
            StorageChecker.getStorageInfo(saveDir)
        }.getOrDefault(null)

        return TransferImportFinalizationResult(
            success = true,
            importedCount = importedCameraFiles.size,
            galleryPublishedCount = pathResult.galleryPublishedCount,
            finalizedFiles = resolvedFinalizedFiles,
            warningMessage = warnings.distinct().joinToString(" ").ifBlank { null },
            storageInfo = finalStorageInfo,
            finalizationProgress = "${finalizedFiles.size}/${finalizedFiles.size}"
        )
    }

    private suspend fun finalizeWithGalleryEntries(
        finalizedFiles: List<CompletedTransferFile>,
        autoSyncGalleryEnabled: Boolean,
        warnings: MutableList<String>
    ): FinalizedPathResult {
        val pathUpdates = mutableMapOf<String, String>()
        var galleryPublishedCount = 0

        finalizedFiles.forEach { item ->
            val entry = item.galleryEntry
            val localFile = File(item.localPath)
            if (entry == null) {
                publishLegacyFile(item, autoSyncGalleryEnabled, warnings)?.let { finalPath ->
                    pathUpdates[item.localPath] = finalPath
                    galleryPublishedCount++
                }
                return@forEach
            }

            if (!autoSyncGalleryEnabled) {
                fileSaveHelper.rollbackGalleryEntry(entry)
                return@forEach
            }

            val committed = copyLocalFileToGalleryEntry(localFile, entry) &&
                fileSaveHelper.commitGalleryEntry(entry)

            if (committed) {
                val finalPath = entry.absolutePath.takeIf { it.isNotBlank() } ?: item.localPath
                pathUpdates[item.localPath] = finalPath
                galleryPublishedCount++
                if (localFile.absolutePath.contains("transfer-staging")) {
                    runCatching { localFile.delete() }
                }
            } else {
                fileSaveHelper.rollbackGalleryEntry(entry)
                val fallbackPath = publishLegacyFile(item, autoSyncGalleryEnabled, warnings)
                    ?: moveToSaveDirectoryQuietly(localFile)
                if (fallbackPath != null) {
                    pathUpdates[item.localPath] = fallbackPath
                    galleryPublishedCount++
                } else {
                    warnings += "Some gallery entries could not be committed."
                }
            }
        }

        return FinalizedPathResult(
            pathByOriginalLocalPath = pathUpdates,
            galleryPublishedCount = galleryPublishedCount
        )
    }

    private suspend fun finalizeLegacyPath(
        finalizedFiles: List<CompletedTransferFile>,
        autoSyncGalleryEnabled: Boolean,
        warnings: MutableList<String>
    ): FinalizedPathResult {
        val pathUpdates = mutableMapOf<String, String>()
        var galleryPublishedCount = 0
        if (autoSyncGalleryEnabled) {
            finalizedFiles.forEach { item ->
                galleryPublishSemaphore.withPermit {
                    publishLegacyFile(item, autoSyncGalleryEnabled, warnings)?.let { finalPath ->
                        pathUpdates[item.localPath] = finalPath
                        galleryPublishedCount++
                    }
                }
            }
            if (galleryPublishedCount < finalizedFiles.size) {
                warnings += "Some files were imported but could not be published to the system gallery."
            }
        } else {
            // 未开启自动同步到相册：将文件移动到保存目录，确保文件保留且历史记录可见。
            finalizedFiles.forEach { item ->
                val localFile = File(item.localPath)
                if (localFile.exists() && localFile.isFile) {
                    fileSaveHelper.moveToSaveDirectory(localFile)?.let { finalPath ->
                        pathUpdates[item.localPath] = finalPath.absolutePath
                    }
                }
            }
        }

        appLogger.info(
            "TransferImportFinalizer",
            "Legacy path: published $galleryPublishedCount items to gallery, moved ${pathUpdates.size} to save directory"
        )
        return FinalizedPathResult(
            pathByOriginalLocalPath = pathUpdates,
            galleryPublishedCount = galleryPublishedCount
        )
    }

    private fun copyLocalFileToGalleryEntry(
        localFile: File,
        entry: GalleryPendingEntry
    ): Boolean {
        if (!localFile.exists() || !localFile.isFile || localFile.length() <= 0L) {
            return false
        }

        return runCatching {
            val output = fileSaveHelper.openGalleryOutputStream(entry) ?: return@runCatching false
            output.use { target ->
                FileInputStream(localFile).use { source ->
                    source.copyTo(target, 256 * 1024)
                }
                target.flush()
            }
            true
        }.getOrDefault(false)
    }

    private suspend fun moveToSaveDirectoryQuietly(localFile: File): String? {
        return runCatching { fileSaveHelper.moveToSaveDirectory(localFile) }
            .getOrNull()
            ?.absolutePath
    }

    private suspend fun publishLegacyFile(
        item: CompletedTransferFile,
        autoSyncGalleryEnabled: Boolean,
        warnings: MutableList<String>
    ): String? {
        if (!autoSyncGalleryEnabled) return null

        val localFile = File(item.localPath)
        val targetFile = fileSaveHelper.buildDestinationFile(localFile.name)
        val published = fileSaveHelper.publishToGallery(
            file = localFile,
            mimeType = fileSaveHelper.getMimeType(localFile.name)
        )

        return if (published) {
            appLogger.info(
                "TransferImportFinalizer",
                "Published imported file to MediaStore: ${localFile.absolutePath}"
            )
            when {
                targetFile.exists() -> targetFile.absolutePath
                localFile.exists() -> localFile.absolutePath
                else -> targetFile.absolutePath
            }
        } else {
            warnings += "Some files were imported but could not be published to the system gallery."
            appLogger.warning(
                "TransferImportFinalizer",
                "Gallery publish skipped or failed for ${localFile.absolutePath}"
            )
            null
        }
    }
}

internal fun buildImportedCameraFile(item: CompletedTransferFile, localFile: File): CameraFile {
    return CameraFile(
        name = localFile.name,
        path = item.sourcePath,
        size = item.sourceSize.takeIf { it > 0 } ?: localFile.length(),
        type = FileManager.determineFileType(localFile.name),
        modifiedTime = localFile.lastModified(),
        sourceConnectionType = item.sourceConnectionType,
        sourceCameraAddress = item.sourceCameraAddress,
        contentHash = item.contentHash
    )
}
