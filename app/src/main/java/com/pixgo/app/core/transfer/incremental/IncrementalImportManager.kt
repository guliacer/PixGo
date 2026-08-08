package com.pixgo.app.core.transfer.incremental

import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.data.ImportedFile
import com.pixgo.app.data.ImportedFileDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class IncrementalImportManager(
    private val importedFileDao: ImportedFileDao,
    private val appLogger: AppLogger? = null
) {
    companion object {
        private const val SQLITE_IN_CHUNK_SIZE = 500
    }
    suspend fun getNewFiles(allFiles: List<CameraFile>): List<CameraFile> {
        val sourceKeys = allFiles.map { buildImportedFileSourceKey(it) }
        val importedFiles = withContext(Dispatchers.IO) {
            if (sourceKeys.size <= SQLITE_IN_CHUNK_SIZE) {
                runCatching { importedFileDao.findByPaths(sourceKeys) }.getOrDefault(emptyList())
            } else {
                sourceKeys.chunked(SQLITE_IN_CHUNK_SIZE).flatMap { chunk ->
                    runCatching { importedFileDao.findByPaths(chunk) }.getOrDefault(emptyList())
                }
            }
        }
        val importedBySourceKey = importedFiles.associateBy { it.filePath }
        val importedContentHashesBySourceKey = importedFiles
            .filter { it.contentHash.isNotBlank() }
            .associate { it.filePath to it.contentHash }
        val importedLegacyHashesByPath = importedFiles
            .groupBy { it.filePath }
            .mapValues { (_, files) -> files.map { it.fileHash }.filter { it.isNotBlank() }.toSet() }
        val newFiles = allFiles.filterNot { file ->
            isImportedFileWithCompatibility(
                file = file,
                importedBySourceKey = importedBySourceKey,
                importedContentHashesBySourceKey = importedContentHashesBySourceKey,
                importedLegacyHashesByPath = importedLegacyHashesByPath
            )
        }
        appLogger?.debug("IncrementalImport", "Found ${newFiles.size} new files out of ${allFiles.size} total files")
        return newFiles
    }

    suspend fun markAsImported(files: List<CameraFile>) {
        withContext(Dispatchers.IO) {
            importedFileDao.insertAll(files.map { file ->
                ImportedFile(
                    filePath = buildImportedFileSourceKey(file),
                    fileName = file.name,
                    fileSize = file.size,
                    fileHash = computeFileHash(file),
                    contentHash = file.contentHash.ifBlank { computeContentHash(file) }
                )
            })
        }
        appLogger?.debug("IncrementalImport", "Marked ${files.size} files as imported")
    }

    fun computeFileHash(file: CameraFile): String {
        val input = "${buildImportedFileSourceKey(file)}:${file.size}:${file.modifiedTime}"
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun computeContentHash(file: CameraFile): String {
        val localFile = File(file.path)
        if (localFile.exists() && localFile.isFile) {
            return runCatching { FileChecksum.computeFileHash(localFile) }.getOrDefault("")
        }
        return ""
    }
}

internal fun isImportedFileWithCompatibility(
    file: CameraFile,
    importedBySourceKey: Map<String, ImportedFile>,
    importedContentHashesBySourceKey: Map<String, String>,
    importedLegacyHashesByPath: Map<String, Set<String>>
): Boolean {
    val sourceKey = buildImportedFileSourceKey(file)
    val importedRecord = importedBySourceKey[sourceKey]
    if (importedRecord != null) {
        if (file.contentHash.isNotBlank() && importedContentHashesBySourceKey.containsKey(sourceKey)) {
            val importedContentHash = importedContentHashesBySourceKey[sourceKey]
            if (importedContentHash != file.contentHash) {
                return false
            }
        }
        return true
    }

    if (sourceKey == file.path) {
        return false
    }

    return importedLegacyHashesByPath[file.path]?.contains(computeLegacyFileHash(file)) == true
}

internal fun buildImportedFileSourceKey(file: CameraFile): String {
    val sourceConnectionType = file.sourceConnectionType.trim().uppercase()
    val sourceCameraAddress = file.sourceCameraAddress.trim()
    return if (sourceConnectionType.isBlank() || sourceCameraAddress.isBlank()) {
        file.path
    } else {
        "$sourceConnectionType|$sourceCameraAddress|${file.path}"
    }
}

internal fun computeLegacyFileHash(file: CameraFile): String {
    val input = "${file.path}:${file.size}:${file.modifiedTime}"
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}
