package com.pixgo.app.core.file

import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.data.BrowsedCameraFileDao
import com.pixgo.app.data.BrowsedCameraFileRecord
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileBrowseCacheRepository @Inject constructor(
    private val browsedCameraFileDao: BrowsedCameraFileDao,
    private val appLogger: AppLogger
) {
    suspend fun getCachedFiles(cameraId: String, connectionType: ConnectionType): List<CameraFile> {
        return browsedCameraFileDao.getBySource(buildSourceKey(cameraId, connectionType)).map { record ->
            CameraFile(
                name = record.fileName,
                path = record.filePath,
                size = record.fileSize,
                type = record.fileType.toFileType(),
                modifiedTime = record.modifiedTime,
                thumbnailUri = record.thumbnailUri,
                directory = record.directory,
                isDirectory = record.isDirectory,
                sourceConnectionType = connectionType.toStorageValue(),
                sourceCameraAddress = cameraId
            )
        }
    }

    suspend fun cacheFiles(cameraId: String, connectionType: ConnectionType, files: List<CameraFile>) {
        val sourceKey = buildSourceKey(cameraId, connectionType)
        try {
            browsedCameraFileDao.replaceSource(
                sourceKey = sourceKey,
                files = files.map { file ->
                    BrowsedCameraFileRecord(
                        sourceKey = sourceKey,
                        connectionType = connectionType.toStorageValue(),
                        cameraId = cameraId,
                        fileName = file.name,
                        filePath = file.path,
                        fileSize = file.size,
                        fileType = file.type.storageValue(),
                        modifiedTime = file.modifiedTime,
                        thumbnailUri = file.thumbnailUri,
                        directory = file.directory,
                        isDirectory = file.isDirectory
                    )
                }
            )
        } catch (e: Exception) {
            appLogger.error("FileBrowseCacheRepository", "Failed to replace source $sourceKey: ${e.message}")
            throw e
        }
    }

    private fun buildSourceKey(cameraId: String, connectionType: ConnectionType): String {
        return "${connectionType.toStorageValue()}:${cameraId.ifBlank { "unknown" }}"
    }
}

private fun String.toFileType(): FileType {
    return when (uppercase()) {
        "JPEG" -> FileType.JPEG
        "RAW" -> FileType.RAW
        "VIDEO" -> FileType.VIDEO
        else -> FileType.OTHER
    }
}

private fun FileType.storageValue(): String {
    return when (this) {
        FileType.JPEG -> "JPEG"
        FileType.RAW -> "RAW"
        FileType.VIDEO -> "VIDEO"
        FileType.OTHER -> "OTHER"
    }
}
