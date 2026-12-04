package com.pixgo.app.core.gallery

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.pixgo.app.core.transfer.CompletedTransferFile
import com.pixgo.app.data.GalleryUploadTaskDao
import com.pixgo.app.data.GalleryUploadTaskRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Singleton
class GalleryCloudSyncRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: GalleryUploadTaskDao,
    private val settings: GallerySyncSettingsRepository
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)
    val tasks: Flow<List<GalleryUploadTaskRecord>> = dao.observeAll()

    suspend fun enqueueFinalized(files: List<CompletedTransferFile>) = withContext(Dispatchers.IO) {
        val target = settings.selectedTarget.first()
        val mode = settings.uploadMode.first()
        files.forEach { item ->
            val file = File(item.localPath)
            val fileSize = if (file.isFile) file.length() else item.sourceSize.coerceAtLeast(0L)
            val sha256 = item.contentHash.takeIf { it.matches(SHA256_PATTERN) }
                ?: if (file.isFile) computeSha256(file) else ""
            val stableInput = listOf(file.absolutePath, item.sourcePath, fileSize, sha256).joinToString("\u0000")
            val localId = UUID.nameUUIDFromBytes(stableInput.toByteArray(StandardCharsets.UTF_8)).toString()
            val extension = file.extension.lowercase()
            val mime = when (extension) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "application/octet-stream"
            }
            val unsupported = when {
                !file.isFile -> "Local imported file is no longer available"
                extension in RAW_EXTENSIONS -> "RAW is preserved locally; the Gallery 1.1.0 API contract does not accept RAW files"
                mime == "application/octet-stream" -> "Gallery API 1.1.0 accepts JPEG, PNG, or WebP only"
                file.length() !in 1..GalleryApi.MAX_PHOTO_BYTES -> "Gallery API 1.1.0 limits each upload to 32 MiB"
                else -> null
            }
            val record = GalleryUploadTaskRecord(
                localImportId = localId,
                accountSubjectHash = target?.accountSubjectHash,
                projectId = target?.projectId,
                projectName = target?.projectName,
                albumId = target?.albumId,
                albumName = target?.albumName,
                sessionId = null,
                localPath = file.absolutePath,
                originalFilename = file.name,
                fileSize = fileSize,
                uploadedBytes = 0L,
                sha256 = sha256,
                mimeType = mime,
                status = if (unsupported == null) "WAITING" else "FAILED",
                errorCode = unsupported?.let { if (extension in RAW_EXTENSIONS) "RAW_UNSUPPORTED_BY_API" else "LOCAL_FILE_NOT_UPLOADABLE" },
                errorMessage = unsupported
            )
            dao.insertIfAbsent(record)
            if (unsupported == null && target != null && mode != GalleryUploadMode.MANUAL) schedule(localId, mode)
        }
    }

    suspend fun assignWaitingTasks(target: GalleryTarget) = withContext(Dispatchers.IO) {
        dao.observeAll().first().filter { it.projectId.isNullOrBlank() && it.status == "WAITING" }.forEach { task ->
            dao.assignTarget(task.localImportId, target.accountSubjectHash, target.projectId, target.projectName, target.albumId, target.albumName)
        }
        if (settings.uploadMode.first() != GalleryUploadMode.MANUAL) schedulePending()
    }

    suspend fun retry(localImportId: String) = withContext(Dispatchers.IO) {
        val task = dao.findById(localImportId) ?: return@withContext
        if (task.status == "COMPLETED" || task.status == "CANCELLED") return@withContext
        dao.setState(localImportId, "RETRYING", null, null, task.retryCount)
        schedule(localImportId, settings.uploadMode.first(), force = true)
    }

    suspend fun retryFailed() = withContext(Dispatchers.IO) {
        val permanentCodes = setOf("RAW_UNSUPPORTED_BY_API", "LOCAL_FILE_NOT_UPLOADABLE", "FILE_SIZE_UNSUPPORTED", "FORMAT_UNSUPPORTED", "LOCAL_FILE_MISSING")
        val mode = settings.uploadMode.first()
        dao.observeAll().first()
            .filter { it.status == "FAILED" && it.errorCode !in permanentCodes && !it.projectId.isNullOrBlank() && !it.albumId.isNullOrBlank() }
            .forEach { task ->
                dao.setState(task.localImportId, "RETRYING", null, null, task.retryCount)
                schedule(task.localImportId, mode, force = true)
            }
    }

    suspend fun pause(localImportId: String) {
        dao.pause(localImportId)
        workManager.cancelUniqueWork(workName(localImportId))
    }

    suspend fun pauseAllForLogout() = withContext(Dispatchers.IO) {
        dao.pauseAllNonTerminal()
        workManager.cancelAllWorkByTag(GalleryUploadWorker.TAG)
    }

    suspend fun cancel(localImportId: String) {
        workManager.cancelUniqueWork(workName(localImportId))
        val task = dao.findById(localImportId) ?: return
        if (task.status != "COMPLETED") dao.setState(localImportId, "CANCELLED", null, "Cancelled by user", task.retryCount)
    }

    suspend fun schedulePending() = withContext(Dispatchers.IO) {
        dao.recoverInterrupted()
        val mode = settings.uploadMode.first()
        if (mode == GalleryUploadMode.MANUAL) return@withContext
        dao.getPending().filter { !it.projectId.isNullOrBlank() && !it.albumId.isNullOrBlank() }.forEach { schedule(it.localImportId, mode) }
    }

    suspend fun schedule(localImportId: String, mode: GalleryUploadMode, force: Boolean = false) {
        if (mode == GalleryUploadMode.MANUAL && !force) return
        val allowMobile = settings.allowMobileUploads.first()
        val requiredNetwork = if (mode == GalleryUploadMode.WIFI_ONLY || !allowMobile) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder().setRequiredNetworkType(requiredNetwork).build()
        val request = OneTimeWorkRequestBuilder<GalleryUploadWorker>()
            .setInputData(
                Data.Builder()
                    .putString(GalleryUploadWorker.KEY_LOCAL_IMPORT_ID, localImportId)
                    .putBoolean(GalleryUploadWorker.KEY_FORCE_REMOTE_RETRY, force)
                    .build()
            )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(GalleryUploadWorker.TAG)
            .build()
        workManager.enqueueUniqueWork(workName(localImportId), ExistingWorkPolicy.KEEP, request)
    }

    suspend fun task(localImportId: String): GalleryUploadTaskRecord? = dao.findById(localImportId)

    suspend fun savePrepared(localImportId: String, fileSize: Long, sha256: String, mimeType: String) {
        dao.updatePreparedFile(localImportId, fileSize, sha256, mimeType)
    }

    suspend fun updateUploadedBytes(localImportId: String, uploadedBytes: Long) {
        dao.updateUploadedBytes(localImportId, uploadedBytes.coerceAtLeast(0L))
    }

    suspend fun markCompleted(localImportId: String, photoId: String, uploadId: String) {
        dao.markCompleted(localImportId, photoId, uploadId)
    }

    suspend fun progress(task: GalleryUploadTaskRecord, sessionId: String?, uploadId: String?, status: String, retryCount: Int = task.retryCount, errorCode: String? = null, errorMessage: String? = null) {
        dao.updateProgress(task.localImportId, sessionId, uploadId, status, retryCount, errorCode, errorMessage)
    }

    suspend fun state(task: GalleryUploadTaskRecord, status: String, code: String?, message: String?, retries: Int = task.retryCount) {
        dao.setState(task.localImportId, status, code, message, retries)
    }

    private fun workName(id: String): String = "pixgo-gallery-upload-$id"

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val RAW_EXTENSIONS = setOf("arw", "cr2", "cr3", "nef", "nrw", "orf", "rw2", "raf", "dng", "pef", "srw")
        private val SHA256_PATTERN = Regex("[a-fA-F0-9]{64}")
    }
}
