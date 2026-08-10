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
                // 关闭相册同步：丢弃 pending MediaStore 条目，强制落到用户配置的保存目录。
                fileSaveHelper.rollbackGalleryEntry(entry)
                val finalPath = moveToSaveDirectoryQuietly(localFile) ?: item.localPath
                if (finalPath != item.localPath) {
                    pathUpdates[item.localPath] = finalPath
                } else if (!localFile.exists()) {
                    warnings += "Some files could not be moved to the configured save folder."
                } else {
                    // 已在目标目录内
                    pathUpdates[item.localPath] = finalPath
                }
                return@forEach
            }

            val committed = copyLocalFileToGalleryEntry(localFile, entry) &&
                fileSaveHelper.commitGalleryEntry(entry)

            if (committed) {
                val finalPath = entry.absolutePath.takeIf { it.isNotBlank() } ?: item.localPath
                pathUpdates[item.localPath] = finalPath
                galleryPublishedCount++
                val shouldDeleteLocal = localFile.absolutePath.contains("transfer-staging") ||
                    localFile.absolutePath.contains("ftp-inbox")
                if (shouldDeleteLocal && localFile.absolutePath != finalPath) {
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
            // 未开启自动同步到相册：必须落到用户配置的保存目录（公共 Pictures/… 或 SAF），
            // 不能停留在 FTP 收件箱 / transfer-staging 等应用私有目录。
            finalizedFiles.forEach { item ->
                val localFile = File(item.localPath)
                if (localFile.exists() && localFile.isFile) {
                    val finalPath = moveToSaveDirectoryQuietly(localFile)
                    if (finalPath != null) {
                        pathUpdates[item.localPath] = finalPath
                    } else {
                        warnings += "Some files could not be moved to the configured save folder."
                        appLogger.warning(
                            "TransferImportFinalizer",
                            "Failed to move imported file to save directory: ${localFile.absolutePath}"
                        )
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
        // publishToGallery 返回 MediaStore 实际落盘路径（可能与 buildDestinationFile 不一致，
        // 例如 Photo → Pictures/Photo），必须用它写回历史记录，否则传输历史存在性检查会过滤掉。
        val publishedFile = fileSaveHelper.publishToGallery(
            file = localFile,
            mimeType = fileSaveHelper.getMimeType(localFile.name)
        )

        return if (publishedFile != null) {
            val finalPath = publishedFile.absolutePath
            if (isEphemeralImportPath(localFile) && localFile.absolutePath != finalPath) {
                runCatching { localFile.delete() }
            }
            appLogger.info(
                "TransferImportFinalizer",
                "Published imported file to MediaStore: $finalPath"
            )
            finalPath
        } else {
            warnings += "Some files were imported but could not be published to the system gallery."
            appLogger.warning(
                "TransferImportFinalizer",
                "Gallery publish skipped or failed for ${localFile.absolutePath}"
            )
            // 相册发布失败时仍尝试落到保存目录，避免文件卡在 ftp-inbox / staging
            moveToSaveDirectoryQuietly(localFile)
        }
    }

    private fun isEphemeralImportPath(file: File): Boolean {
        val path = file.absolutePath
        return path.contains("transfer-staging") || path.contains("ftp-inbox")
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
