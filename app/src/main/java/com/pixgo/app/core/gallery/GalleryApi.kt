package com.pixgo.app.core.gallery

import com.pixgo.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class GalleryApiException(
    val httpStatus: Int,
    val errorCode: String,
    val userMessage: String,
    val retryable: Boolean
) : Exception("Gallery API $httpStatus ($errorCode)")

data class GalleryProject(val id: String, val name: String, val status: String)
data class GalleryAlbum(val id: String, val projectId: String, val name: String, val status: String)
data class GalleryUploadInit(val id: String, val status: String, val photoId: String?, val contentUrl: String)
data class GalleryCompletedPhoto(val uploadId: String, val photoId: String)
data class GalleryRemoteUpload(val id: String, val status: String, val photoId: String?)

@Singleton
class GalleryApi @Inject constructor(
    private val tokenProvider: GalleryTokenProvider
) {
    suspend fun listProjects(): List<GalleryProject> = listAllPages("/projects").map { item ->
        GalleryProject(item.getString("id"), item.getString("name"), item.getString("status"))
    }

    suspend fun listAlbums(projectId: String): List<GalleryAlbum> =
        listAllPages("/projects/${pathPart(projectId)}/albums").map { item ->
            GalleryAlbum(item.getString("id"), item.getString("projectId"), item.getString("name"), item.getString("status"))
        }

    private suspend fun listAllPages(path: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        repeat(MAX_PAGE_COUNT) {
            val query = buildString {
                append(path)
                append("?limit=100")
                cursor?.let { append("&cursor=").append(it) }
            }
            val page = request("GET", query)
            val items = page.optJSONArray("items")
                ?: throw GalleryApiException(502, "INVALID_PAGE_RESPONSE", "Gallery returned an invalid page", false)
            for (index in 0 until items.length()) {
                result += items.optJSONObject(index)
                    ?: throw GalleryApiException(502, "INVALID_PAGE_RESPONSE", "Gallery returned an invalid page", false)
            }
            val next = page.optString("nextCursor").takeUnless { it.isBlank() || it == "null" }
            if (next == null) return result
            if (next.length > MAX_CURSOR_LENGTH || !CURSOR_PATTERN.matches(next) || !cursors.add(next)) {
                throw GalleryApiException(502, "INVALID_PAGE_CURSOR", "Gallery returned an invalid page cursor", false)
            }
            cursor = next
        }
        throw GalleryApiException(502, "PAGE_LIMIT_EXCEEDED", "Gallery returned too many pages", false)
    }

    suspend fun registerNativeDevice(clientDeviceId: String): String {
        val body = JSONObject()
            .put("clientDeviceId", clientDeviceId)
            .put("deviceName", listOf(android.os.Build.MANUFACTURER, android.os.Build.MODEL).filter(String::isNotBlank).distinct().joinToString(" ").take(120))
            .put("platform", "android")
            .put("appVersion", BuildConfig.VERSION_NAME)
        return request("POST", "/devices/native", body).getString("deviceId")
    }

    suspend fun createSession(projectId: String, albumId: String, deviceId: String): String {
        val body = JSONObject().put("projectId", projectId).put("albumId", albumId)
        return request("POST", "/sessions", body, deviceId).getString("id")
    }

    suspend fun initializeUpload(
        localImportId: String,
        projectId: String,
        albumId: String,
        sessionId: String,
        deviceId: String,
        file: File,
        mimeType: String,
        sha256: String
    ): GalleryUploadInit {
        val body = JSONObject()
            .put("clientRequestId", localImportId)
            .put("projectId", projectId)
            .put("albumId", albumId)
            .put("sessionId", sessionId)
            .put("originalFilename", file.name.take(255))
            .put("fileSize", file.length())
            .put("mimeType", mimeType)
            .put("sha256", sha256)
            .put("capturedAt", JSONObject.NULL)
        val data = request("POST", "/uploads/init", body, deviceId)
        return GalleryUploadInit(data.getString("id"), data.optString("status"), data.optString("photoId").takeUnless { it == "null" || it.isBlank() }, data.getString("contentUrl"))
    }

    suspend fun uploadContent(
        uploadId: String,
        contentUrl: String,
        deviceId: String,
        file: File,
        mimeType: String,
        onProgress: suspend (Long) -> Unit = {}
    ) {
        withContext(Dispatchers.IO) {
            require(file.isFile && file.length() in 1..MAX_PHOTO_BYTES) { "Photo file is missing or exceeds the Gallery 32 MiB limit" }
            val relative = URI(contentUrl)
            require(!relative.isAbsolute && relative.rawAuthority == null && relative.rawQuery == null && relative.rawFragment == null) {
                "Gallery content URL must be same-origin relative path"
            }
            val expected = "/api/v1/photography/uploads/$uploadId/content"
            require(relative.path == expected) { "Gallery content URL did not match the initialized upload" }
            val boundary = "PixGo-${java.util.UUID.randomUUID()}"
            val connection = openConnection("PUT", "$API_PREFIX${relative.rawPath}", deviceId)
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setRequestProperty("Accept", "application/json")
            connection.setFixedLengthStreamingMode(multipartLength(file, boundary, mimeType))
            try {
                connection.outputStream.use { output -> writeMultipart(output, file, boundary, mimeType, onProgress) }
                val status = connection.responseCode
                val body = readResponse(connection)
                if (status !in 200..299) throw apiError(status, body)
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun getUpload(uploadId: String, deviceId: String): GalleryRemoteUpload {
        val data = request("GET", "/uploads/${pathPart(uploadId)}", deviceId = deviceId)
        return GalleryRemoteUpload(data.getString("id"), data.optString("status"), data.optString("photoId").takeUnless { it == "null" || it.isBlank() })
    }

    suspend fun retryUpload(uploadId: String, deviceId: String) {
        request("POST", "/uploads/${pathPart(uploadId)}/retry", JSONObject(), deviceId)
    }
    suspend fun completeUpload(uploadId: String, deviceId: String): GalleryCompletedPhoto {
        val data = request("POST", "/uploads/complete", JSONObject().put("uploadId", uploadId), deviceId)
        return GalleryCompletedPhoto(uploadId, data.getString("photoId"))
    }

    suspend fun finishSession(sessionId: String, deviceId: String) {
        request("PATCH", "/sessions/${pathPart(sessionId)}", JSONObject().put("status", "completed"), deviceId)
    }

    private suspend fun request(method: String, path: String, body: JSONObject? = null, deviceId: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val connection = openConnection(method, "$API_PREFIX$path", deviceId)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val response = readResponse(connection)
            if (status !in 200..299) throw apiError(status, response)
            val envelope = JSONObject(response)
            if (!envelope.optBoolean("ok")) throw apiError(status, response)
            envelope.optJSONObject("data") ?: JSONObject()
        } catch (error: GalleryApiException) {
            throw error
        } catch (error: Exception) {
            throw GalleryApiException(0, "NETWORK_ERROR", "Gallery connection interrupted; retry when online", true)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun openConnection(method: String, path: String, deviceId: String?): HttpURLConnection {
        val base = BuildConfig.GALLERY_API_BASE_URL.trim().trimEnd('/')
        require(base.isNotBlank()) { "Gallery API endpoint is not configured" }
        val baseUri = URI(base)
        val allowedHttp = BuildConfig.DEBUG && (baseUri.host == "127.0.0.1" || baseUri.host == "localhost" || baseUri.host == "10.0.2.2")
        require(baseUri.host?.isNotBlank() == true && (baseUri.path.isNullOrBlank() || baseUri.path == "/")) { "Gallery API endpoint must be an origin without a path" }
        require(baseUri.scheme == "https" || (baseUri.scheme == "http" && allowedHttp)) { "Gallery API requires HTTPS" }
        require(baseUri.rawQuery == null && baseUri.rawFragment == null && baseUri.rawUserInfo == null) { "Gallery API endpoint must be an origin without credentials or query" }
        val url = URL(base + path)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer ${tokenProvider.freshAccessToken()}")
        connection.setRequestProperty("Accept", "application/json")
        if (deviceId != null) connection.setRequestProperty("X-Photography-Device-Id", deviceId)
        return connection
    }

    private fun apiError(status: Int, body: String): GalleryApiException {
        val code = runCatching { JSONObject(body).optJSONObject("error")?.optString("code") }.getOrNull().orEmpty().ifBlank { "HTTP_$status" }
        val message = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        val retryable = status == 0 || status == 408 || status == 425 || status == 429 || status >= 500
        val safeMessage = when {
            status == 401 -> "Gallery login expired; reconnect the account"
            status == 403 -> "Gallery access was revoked or denied"
            status == 404 -> "The selected Gallery project, album, or upload no longer exists"
            status == 413 -> "Photo exceeds the Gallery upload limit"
            status == 415 -> "Gallery does not support this photo format"
            retryable -> "Gallery is temporarily unavailable; the task will retry"
            else -> message.take(240).ifBlank { "Gallery rejected this request ($code)" }
        }
        return GalleryApiException(status, code, safeMessage, retryable)
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode in 200..399) connection.inputStream else connection.errorStream
        return stream?.use { input ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (bytes.size() < MAX_RESPONSE_BYTES) {
                val count = input.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES - bytes.size()))
                if (count < 0) break
                if (count > 0) bytes.write(buffer, 0, count)
            }
            bytes.toString(Charsets.UTF_8.name())
        }.orEmpty()
    }

    private fun multipartLength(file: File, boundary: String, mimeType: String): Long {
        val prefix = multipartPrefix(file, boundary, mimeType).toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        return prefix.size.toLong() + file.length() + suffix.size
    }

    private suspend fun writeMultipart(
        output: OutputStream,
        file: File,
        boundary: String,
        mimeType: String,
        onProgress: suspend (Long) -> Unit
    ) {
        output.write(multipartPrefix(file, boundary, mimeType).toByteArray(Charsets.UTF_8))
        var uploadedBytes = 0L
        var lastReportedBytes = 0L
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                output.write(buffer, 0, count)
                uploadedBytes += count
                if (uploadedBytes - lastReportedBytes >= PROGRESS_REPORT_INTERVAL_BYTES) {
                    onProgress(uploadedBytes)
                    lastReportedBytes = uploadedBytes
                }
            }
        }
        output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        output.flush()
        onProgress(uploadedBytes)
    }

    private fun multipartPrefix(file: File, boundary: String, mimeType: String): String {
        val safeName = file.name.map { if (it.code in 0x20..0x7e && it != '"' && it != '\\') it else '_' }.joinToString("").take(255)
        return "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\nContent-Type: $mimeType\r\n\r\n"
    }

    private fun pathPart(value: String): String {
        require(value.matches(Regex("[A-Fa-f0-9-]{36}"))) { "Invalid Gallery identifier" }
        return value
    }

    companion object {
        const val MAX_PHOTO_BYTES = 33_554_432L
        private const val MAX_RESPONSE_BYTES = 64 * 1024
        private const val API_PREFIX = "/api/v1/photography"
        private const val MAX_PAGE_COUNT = 100
        private const val MAX_CURSOR_LENGTH = 512
        private const val PROGRESS_REPORT_INTERVAL_BYTES = 512 * 1024L
        private val CURSOR_PATTERN = Regex("[A-Za-z0-9_-]+")
    }
}
