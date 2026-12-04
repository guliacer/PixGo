package com.pixgo.app.core.gallery

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pixgo.app.core.logging.AppLogger
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class GalleryUploadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: GalleryCloudSyncRepository,
    private val settings: GallerySyncSettingsRepository,
    private val api: GalleryApi,
    private val appLogger: AppLogger
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val localImportId = inputData.getString(KEY_LOCAL_IMPORT_ID) ?: return@withContext Result.failure()
        var task = repository.task(localImportId) ?: return@withContext Result.success()
        if (task.status in setOf("COMPLETED", "CANCELLED", "PAUSED")) return@withContext Result.success()
        val mode = settings.uploadMode.first()
        if (mode == GalleryUploadMode.WIFI_ONLY && !isWifiConnected()) return@withContext Result.retry()
        val projectId = task.projectId?.takeIf(String::isNotBlank)
        val albumId = task.albumId?.takeIf(String::isNotBlank)
        if (projectId == null || albumId == null) {
            repository.state(task, "WAITING", "TARGET_REQUIRED", "Choose a Gallery project and album before uploading")
            return@withContext Result.success()
        }
        val currentSubjectHash = settings.currentAccountSubjectHash()
        if (task.accountSubjectHash.isNullOrBlank() || currentSubjectHash.isNullOrBlank()) {
            repository.state(task, "FAILED", "ACCOUNT_CONTEXT_MISSING", "Reconnect the Gallery account and select a project before uploading")
            return@withContext Result.success()
        }
        if (task.accountSubjectHash != currentSubjectHash) {
            repository.state(task, "FAILED", "ACCOUNT_CHANGED", "This upload belongs to a different Gallery account. Sign in to that account before retrying.")
            return@withContext Result.success()
        }

        try {
            repository.state(task, "PREPARING", null, null)
            val file = File(task.localPath)
            if (!file.isFile || !file.canRead()) throw PermanentUploadException("LOCAL_FILE_MISSING", "Local photo is unavailable")
            val initialLength = file.length()
            if (initialLength !in 1..GalleryApi.MAX_PHOTO_BYTES) throw PermanentUploadException("FILE_SIZE_UNSUPPORTED", "Gallery API 1.1.0 limits each photo to 32 MiB")
            val mimeType = detectMimeType(file) ?: throw PermanentUploadException(
                if (file.extension.lowercase() in RAW_EXTENSIONS) "RAW_UNSUPPORTED_BY_API" else "FORMAT_UNSUPPORTED",
                if (file.extension.lowercase() in RAW_EXTENSIONS) "RAW is preserved locally; the current Gallery API does not accept RAW" else "Gallery accepts JPEG, PNG, or WebP only"
            )
            val sha256 = computeSha256(file)
            if (file.length() != initialLength) throw PermanentUploadException("FILE_CHANGED", "Local photo changed while preparing upload")
            repository.savePrepared(localImportId, initialLength, sha256, mimeType)

            val deviceId = settings.getRegisteredDeviceId() ?: run {
                val clientDeviceId = settings.getOrCreateClientDeviceId()
                api.registerNativeDevice(clientDeviceId).also { settings.saveRegisteredDeviceId(it) }
            }

            var activeSessionId = task.sessionId
            if (activeSessionId.isNullOrBlank()) {
                activeSessionId = api.createSession(projectId, albumId, deviceId)
                repository.progress(task, activeSessionId, task.uploadId, "PREPARING")
                task = repository.task(localImportId) ?: task.copy(sessionId = activeSessionId)
            }
            val sessionId = activeSessionId ?: throw PermanentUploadException("SESSION_UNAVAILABLE", "Gallery did not create a shooting session")

            var uploadId = task.uploadId
            var remoteStatus: String? = null
            var remotePhotoId: String? = null
            var contentUrl: String? = null
            if (!uploadId.isNullOrBlank()) {
                val remote = api.getUpload(uploadId, deviceId)
                remoteStatus = remote.status
                remotePhotoId = remote.photoId
            }
            if (remoteStatus == "completed" && !remotePhotoId.isNullOrBlank()) {
                repository.updateUploadedBytes(localImportId, initialLength)
                repository.markCompleted(localImportId, remotePhotoId, uploadId!!)
                runCatching { api.finishSession(sessionId, deviceId) }
                return@withContext Result.success()
            }
            if (!uploadId.isNullOrBlank() && remoteStatus in setOf("failed", "unknown", "expired")) {
                if (!inputData.getBoolean(KEY_FORCE_REMOTE_RETRY, false)) {
                    throw PermanentUploadException("REMOTE_UPLOAD_${remoteStatus!!.uppercase()}", "Gallery upload needs an explicit retry")
                }
                api.retryUpload(uploadId, deviceId)
                contentUrl = "/api/v1/photography/uploads/$uploadId/content"
            } else if (uploadId.isNullOrBlank()) {
                val initialized = api.initializeUpload(
                    localImportId = localImportId,
                    projectId = projectId,
                    albumId = albumId,
                    sessionId = sessionId,
                    deviceId = deviceId,
                    file = file,
                    mimeType = mimeType,
                    sha256 = sha256
                )
                uploadId = initialized.id
                contentUrl = initialized.contentUrl
                remoteStatus = initialized.status
                remotePhotoId = initialized.photoId
                repository.progress(task, sessionId, uploadId, "PREPARING")
                task = repository.task(localImportId) ?: task.copy(sessionId = sessionId, uploadId = uploadId)
                if (remoteStatus == "completed" && !remotePhotoId.isNullOrBlank()) {
                    repository.updateUploadedBytes(localImportId, initialLength)
                    repository.markCompleted(localImportId, remotePhotoId, uploadId)
                    runCatching { api.finishSession(sessionId, deviceId) }
                    return@withContext Result.success()
                }
                if (remoteStatus in setOf("failed", "unknown", "expired")) {
                    if (!inputData.getBoolean(KEY_FORCE_REMOTE_RETRY, false)) {
                        throw PermanentUploadException("REMOTE_UPLOAD_${remoteStatus!!.uppercase()}", "Gallery upload needs an explicit retry")
                    }
                    api.retryUpload(uploadId, deviceId)
                    contentUrl = "/api/v1/photography/uploads/$uploadId/content"
                }
            }

            if (remoteStatus != "uploaded") {
                repository.updateUploadedBytes(localImportId, 0L)
                repository.progress(task, sessionId, uploadId, "UPLOADING")
                api.uploadContent(
                    uploadId!!,
                    contentUrl ?: "/api/v1/photography/uploads/$uploadId/content",
                    deviceId,
                    file,
                    mimeType
                ) { uploadedBytes -> repository.updateUploadedBytes(localImportId, uploadedBytes) }
            } else {
                repository.updateUploadedBytes(localImportId, initialLength)
            }
            repository.progress(task, sessionId, uploadId, "VERIFYING")
            val completed = api.completeUpload(uploadId!!, deviceId)
            repository.markCompleted(localImportId, completed.photoId, completed.uploadId)
            runCatching { api.finishSession(sessionId, deviceId) }
            appLogger.info("GalleryUploadWorker", "Cloud photo confirmed for local import $localImportId")
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (permanent: PermanentUploadException) {
            repository.state(task, "FAILED", permanent.code, permanent.message)
            appLogger.warning("GalleryUploadWorker", "Upload stopped for local import $localImportId: ${permanent.code}")
            Result.failure()
        } catch (authError: GalleryAuthException) {
            repository.state(task, "FAILED", "LOGIN_REQUIRED", "Reconnect the Gallery account, then retry")
            appLogger.warning("GalleryUploadWorker", "Gallery authentication unavailable for local import $localImportId")
            Result.failure()
        } catch (apiError: GalleryApiException) {
            val retries = task.retryCount + 1
            if (apiError.retryable) {
                repository.state(task, "RETRYING", apiError.errorCode, apiError.userMessage, retries)
                appLogger.warning("GalleryUploadWorker", "Temporary Gallery upload failure for local import $localImportId: ${apiError.errorCode}")
                Result.retry()
            } else {
                repository.state(task, "FAILED", apiError.errorCode, apiError.userMessage, retries)
                appLogger.warning("GalleryUploadWorker", "Gallery rejected local import $localImportId: ${apiError.errorCode}")
                Result.failure()
            }
        } catch (error: IllegalArgumentException) {
            repository.state(task, "FAILED", "CONFIGURATION_OR_DATA_INVALID", error.message?.take(200) ?: "Gallery configuration is invalid")
            Result.failure()
        } catch (error: Exception) {
            val retries = task.retryCount + 1
            repository.state(task, "RETRYING", "UNEXPECTED_ERROR", "Upload interrupted; retry when the network is available", retries)
            appLogger.warning("GalleryUploadWorker", "Unexpected cloud upload failure for local import $localImportId")
            Result.retry()
        }
    }

    private fun isWifiConnected(): Boolean {
        val manager = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun detectMimeType(file: File): String? {
        val prefix = ByteArray(12)
        val count = file.inputStream().use { it.read(prefix) }
        val extension = file.extension.lowercase()
        return when {
            extension in setOf("jpg", "jpeg") && count >= 3 && prefix[0] == 0xFF.toByte() && prefix[1] == 0xD8.toByte() && prefix[2] == 0xFF.toByte() -> "image/jpeg"
            extension == "png" && count >= 8 && prefix.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) -> "image/png"
            extension == "webp" && count >= 12 && String(prefix, 0, 4, Charsets.US_ASCII) == "RIFF" && String(prefix, 8, 4, Charsets.US_ASCII) == "WEBP" -> "image/webp"
            else -> null
        }
    }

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

    private class PermanentUploadException(val code: String, override val message: String) : Exception(message)

    companion object {
        const val KEY_LOCAL_IMPORT_ID = "local_import_id"
        const val KEY_FORCE_REMOTE_RETRY = "force_remote_retry"
        const val TAG = "gallery-upload"
        private val RAW_EXTENSIONS = setOf("arw", "cr2", "cr3", "nef", "nrw", "orf", "rw2", "raf", "dng", "pef", "srw")
    }
}
