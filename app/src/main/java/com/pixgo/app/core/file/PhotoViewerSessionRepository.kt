package com.pixgo.app.core.file

import com.pixgo.app.core.logging.AppLogger
import javax.inject.Inject
import javax.inject.Singleton

data class PhotoViewerSession(
    val files: List<CameraFile>,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Singleton
class PhotoViewerSessionRepository @Inject constructor(
    private val appLogger: AppLogger
) {
    @Volatile
    private var currentSession: PhotoViewerSession? = null

    fun updateSession(files: List<CameraFile>) {
        val previewableFiles = files
            .filter(::isPreviewable)
            .distinctBy { it.path }

        currentSession = PhotoViewerSession(files = previewableFiles)
        appLogger.debug(
            "PhotoViewerSession",
            "Prepared viewer session with ${previewableFiles.size} files"
        )
    }

    fun getSession(): PhotoViewerSession? = currentSession

    private fun isPreviewable(file: CameraFile): Boolean {
        return file.type == FileType.JPEG ||
            file.type == FileType.RAW
    }
}
