package com.pixgo.app.core.ai

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal data class AiRequest(
    val path: String,
    val contentType: String? = null,
    val write: ((OutputStream) -> Unit)? = null
)

@Singleton
class AiHttpTransport @Inject constructor() {
    private val executor = Executors.newFixedThreadPool(3)
    internal suspend fun send(url: String, headers: Map<String, String>, request: AiRequest,
        onEvent: ((String) -> Boolean)? = null): ByteArray = suspendCancellableCoroutine { continuation ->
        val active = AtomicReference<HttpURLConnection?>()
        val future = AtomicReference<Future<*>?>()
        continuation.invokeOnCancellation { active.get()?.disconnect(); future.get()?.cancel(true) }
        future.set(executor.submit {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(url).openConnection() as HttpURLConnection
                active.set(connection)
                if (!continuation.isActive) return@submit
                connection.connectTimeout = 15000
                connection.readTimeout = 300000
                connection.instanceFollowRedirects = false
                connection.requestMethod = if (request.write == null) "GET" else "POST"
                connection.setRequestProperty("Accept", if (onEvent == null) "application/json" else "text/event-stream")
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                if (request.write != null) {
                    connection.doOutput = true
                    connection.setChunkedStreamingMode(65536)
                    connection.setRequestProperty("Content-Type", request.contentType)
                    connection.outputStream.use(request.write)
                }
                val status = connection.responseCode
                if (status !in 200..299) throw AiFailure(when (status) {
                    401, 403 -> "AUTH"
                    404, 405, 501 -> "UNSUPPORTED"
                    408, 504 -> "TIMEOUT"
                    413 -> "IMAGE_SIZE"
                    415, 422, 400 -> "INVALID_REQUEST"
                    429 -> "RATE_LIMIT"
                    in 300..399 -> "REDIRECT_REJECTED"
                    else -> "HTTP_$status"
                })
                val bytes = if (onEvent == null) connection.inputStream.use(::boundedRead) else {
                    if (!connection.contentType.orEmpty().startsWith("text/event-stream", ignoreCase = true)) throw AiFailure("INVALID_STREAM")
                    connection.inputStream.use { readEvents(it, onEvent) }
                    byteArrayOf()
                }
                if (continuation.isActive) continuation.resume(bytes)
            } catch (error: Exception) {
                if (continuation.isActive) continuation.resumeWithException(when (error) {
                    is AiFailure -> error
                    is SocketTimeoutException -> AiFailure("TIMEOUT")
                    else -> AiFailure("NETWORK")
                })
            } finally { connection?.disconnect() }
        })
        if (!continuation.isActive) future.get()?.cancel(true)
    }
    private fun boundedRead(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(65536)
        while (true) {
            if (Thread.currentThread().isInterrupted) throw AiFailure("CANCELLED")
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size().toLong() + count > MAX_RESPONSE_BYTES) throw AiFailure("RESPONSE_SIZE")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
    private fun readEvents(input: InputStream, emit: (String) -> Boolean) {
        // Read characters incrementally: readLine() alone could allocate an unbounded hostile line.
        val reader = input.bufferedReader(Charsets.UTF_8)
        val line = StringBuilder()
        val event = StringBuilder()
        var total = 0
        fun finishLine(): Boolean {
            val value = line.toString().trimEnd('\r')
            line.setLength(0)
            if (value.isEmpty()) {
                if (event.isNotEmpty()) {
                    val stop = emit(event.toString().trimEnd('\n'))
                    event.setLength(0)
                    if (stop) return true
                }
            } else if (value.startsWith("data:")) {
                event.append(value.substring(5).removePrefix(" ")).append('\n')
                if (event.length > 1_000_000) throw AiFailure("RESPONSE_SIZE")
            }
            return false
        }
        while (true) {
            if (Thread.currentThread().isInterrupted) throw AiFailure("CANCELLED")
            val ch = reader.read()
            if (ch < 0) break
            if (++total > 4_000_000) throw AiFailure("RESPONSE_SIZE")
            if (ch == 10) { if (finishLine()) return } else {
                line.append(ch.toChar())
                if (line.length > 1_000_000) throw AiFailure("RESPONSE_SIZE")
            }
        }
        if (line.isNotEmpty()) finishLine()
        if (event.isNotEmpty()) emit(event.toString().trimEnd('\n'))
    }
    companion object { private const val MAX_RESPONSE_BYTES = 42L * 1024 * 1024 }
}
