package com.pixgo.app.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Singleton
class AiApiClient @Inject constructor(private val transport: AiHttpTransport) {
    internal fun readImage(file: File, maxBytes: Long = MAX_INPUT_BYTES): AiImage {
        if (!file.isFile || file.length() !in 1..maxBytes) throw AiFailure("IMAGE_SIZE")
        val bytes = file.inputStream().use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > maxBytes) throw AiFailure("IMAGE_SIZE")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth.toLong() * bounds.outHeight > 100_000_000) {
            throw AiFailure("IMAGE_FORMAT")
        }
        val mime = bounds.outMimeType ?: throw AiFailure("IMAGE_FORMAT")
        if (mime !in listOf("image/jpeg", "image/png", "image/webp")) throw AiFailure("IMAGE_FORMAT")
        val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
        return AiImage(bytes, "image.$ext", mime)
    }


    suspend fun discover(service: AiServiceConfig, key: String): List<String> = response {
        validateService(service)
        val protocol = adapter(service)
        val result = linkedSetOf<String>()
        val seen = mutableSetOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            if (++pages > 20) throw AiFailure("MODEL_LIMIT")
            val request = protocol.models(cursor)
            val page = protocol.modelPage(call(service, key, protocol, request))
            result.addAll(page.ids)
            if (result.size > 2000) throw AiFailure("MODEL_LIMIT")
            cursor = page.cursor
            if (cursor != null && !seen.add(cursor)) throw AiFailure("INVALID_RESPONSE")
        } while (cursor != null)
        result.toList()
    }
    suspend fun testConnection(service: AiServiceConfig, key: String): AiConnectionResult {
        // A successful authenticated discovery is a connection proof, not a model capability proof.
        return AiConnectionResult(true, discover(service, key).size)
    }
    internal suspend fun text(service: AiServiceConfig, key: String, modelId: String, images: List<AiImage>,
        instruction: String, onDelta: ((String) -> Unit)? = null): String = response {
        checkInputs(images, true)
        if (instruction.isBlank() || instruction.length > 64000) throw AiFailure("PROMPT_REQUIRED")
        validateService(service)
        val protocol = adapter(service)
        val request = protocol.text(modelId, images, instruction, onDelta != null)
        val result = if (onDelta == null) protocol.textResult(call(service, key, protocol, request)) else {
            val text = StringBuilder()
            var done = false
            transport.send(service.baseUrl + request.path, protocol.headers(key), request) { event ->
                if (event == "[DONE]") done = true else {
                    val value = parse(event)
                    if (value.has("error") || value.optString("type") == "error") throw AiFailure("STREAM_FAILED")
                    val reason = value.optJSONArray("choices")?.optJSONObject(0)?.optString("finish_reason")
                    if (reason in listOf("length", "content_filter") || value.optJSONObject("delta")?.optString("stop_reason") == "max_tokens") throw AiFailure("TRUNCATED_RESPONSE")
                    val delta = protocol.delta(value)
                    text.append(delta)
                    if (text.length > 128000) throw AiFailure("RESPONSE_SIZE")
                    if (delta.isNotEmpty()) onDelta(delta)
                    if (protocol.streamDone(value)) done = true
                }
                done
            }
            if (!done) throw AiFailure("TRUNCATED_RESPONSE")
            text.toString()
        }
        if (result.isBlank() || result.length > 128000) throw AiFailure("INVALID_RESPONSE")
        result.trim()
    }
    internal suspend fun analyze(service: AiServiceConfig, key: String, modelId: String, images: List<AiImage>, instruction: String): AiAnalysis {
        checkInputs(images)
        val raw = text(service, key, modelId, images, instruction)
        val stripped = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val result = runCatching { JSONObject(stripped) }.getOrNull() ?: throw AiFailure("INVALID_ANALYSIS")
        val keys = listOf("original", "references", "differences", "plan", "prompt")
        if (keys.any { result.opt(it) !is String || result.getString(it).isBlank() }) throw AiFailure("INVALID_ANALYSIS")
        val prompt = result.getString("prompt").trim()
        if (prompt.length > 32000) throw AiFailure("PROMPT_SIZE")
        return AiAnalysis(JSONObject().apply { keys.dropLast(1).forEach { put(it, result.getString(it).trim()) } }.toString(), prompt)
    }
    internal suspend fun edit(service: AiServiceConfig, key: String, modelId: String, images: List<AiImage>, prompt: String,
        parameters: AiImageParameters = AiImageParameters()): AiImage {
        checkInputs(images)
        return createImage(service, key, modelId, images, prompt, parameters)
    }
    internal suspend fun generate(service: AiServiceConfig, key: String, modelId: String, prompt: String,
        references: List<AiImage> = emptyList(), parameters: AiImageParameters = AiImageParameters()): AiImage {
        checkInputs(references, true)
        return createImage(service, key, modelId, references, prompt, parameters)
    }
    private suspend fun createImage(service: AiServiceConfig, key: String, model: String, images: List<AiImage>, prompt: String,
        parameters: AiImageParameters): AiImage = response {
        if (prompt.isBlank() || prompt.length > 32000) throw AiFailure("PROMPT_REQUIRED")
        parameters.validate()
        val protocol = adapter(service)
        if (!protocol.supports(if (images.isEmpty()) AiCapability.GENERATE else AiCapability.EDIT)) throw AiFailure("UNSUPPORTED")
        if (!protocol.imageParameters.containsAll(parameters.fields())) throw AiFailure("UNSUPPORTED_PARAMETERS")
        val remote = protocol.imageResult(call(service, key, protocol, protocol.image(model, images, prompt, parameters)))
        val bytes = if (remote.encoded != null) {
            if (remote.encoded.length > 42 * 1024 * 1024) throw AiFailure("RESPONSE_SIZE")
            runCatching { Base64.decode(remote.encoded, Base64.DEFAULT) }.getOrNull() ?: throw AiFailure("INVALID_IMAGE_RESULT")
        } else {
            val url = remote.url ?: throw AiFailure("INVALID_RESPONSE")
            val uri = runCatching { URI(url) }.getOrNull() ?: throw AiFailure("RESULT_URL")
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null || uri.fragment != null) throw AiFailure("RESULT_URL")
            // No service headers on a returned file URL; redirects are rejected by the transport.
            transport.send(url, emptyMap(), AiRequest(""))
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bytes.isEmpty() || bytes.size > MAX_OUTPUT_BYTES || bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
            bounds.outWidth.toLong() * bounds.outHeight > 100_000_000 || bounds.outMimeType !in listOf("image/png", "image/jpeg", "image/webp")) throw AiFailure("INVALID_IMAGE_RESULT")
        AiImage(bytes, "result", bounds.outMimeType)
    }
    suspend fun verify(service: AiServiceConfig, key: String, modelId: String, capability: AiCapability,
        parameters: AiImageParameters = AiImageParameters()): AiCapabilityResult {
        if (!adapter(service).supports(capability)) return AiCapabilityResult(AiProof.UNSUPPORTED, "PROTOCOL_UNSUPPORTED")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
        val bytes = ByteArrayOutputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream); stream.toByteArray() }
        bitmap.recycle()
        val image = AiImage(bytes, "capability.png", "image/png")
        when (capability) {
            AiCapability.TEXT -> text(service, key, modelId, emptyList(), "Reply with PixGo.")
            AiCapability.STREAM -> text(service, key, modelId, emptyList(), "Reply with PixGo.") { }
            AiCapability.VISION -> analyze(service, key, modelId, listOf(image), ANALYSIS_INSTRUCTION + "\nThis is a capability check. Describe the supplied image.")
            AiCapability.EDIT -> edit(service, key, modelId, listOf(image), "Change the red image into a blue image.")
            AiCapability.MULTI_IMAGE_EDIT -> edit(service, key, modelId, listOf(image, image), "Use both inputs as references and return one edited image.")
            AiCapability.GENERATE -> generate(service, key, modelId, "A plain blue square.")
            AiCapability.REFERENCE_GENERATE -> generate(service, key, modelId, "Use both supplied references and return one image.", listOf(image, image))
            AiCapability.PARAMETERS, AiCapability.GENERATE_PARAMETERS, AiCapability.EDIT_PARAMETERS -> {
                if (parameters.fields().isEmpty()) throw AiFailure("INVALID_PARAMETERS")
                if (capability == AiCapability.EDIT_PARAMETERS) edit(service, key, modelId, listOf(image), "A plain blue square.", parameters)
                else generate(service, key, modelId, "A plain blue square.", parameters = parameters)
            }
            AiCapability.TASK_QUERY -> return AiCapabilityResult(AiProof.UNSUPPORTED, "PROTOCOL_UNSUPPORTED")
        }
        return AiCapabilityResult(AiProof.VERIFIED, "REQUEST_SUCCEEDED")
    }
    private suspend fun call(service: AiServiceConfig, key: String, protocol: AiProtocolAdapter, request: AiRequest): JSONObject {
        validateService(service)
        return parse(String(transport.send(service.baseUrl + request.path, protocol.headers(key), request), Charsets.UTF_8))
    }
    private fun validateService(service: AiServiceConfig) {
        if (AiServiceRepository.validateUrl(service.baseUrl) != service.baseUrl) throw AiFailure("INVALID_URL")
        AiServiceRepository.validateRoutes(service.routes)
        if (service.type != AiProviderType.CUSTOM_OPENAI && service.routes != AiRoutes()) throw AiFailure("INVALID_ROUTES")
    }
    private fun parse(text: String): JSONObject = runCatching { JSONObject(text) }.getOrNull()?.also {
        if (it.has("error")) throw AiFailure("PROVIDER_ERROR")
    } ?: throw AiFailure("INVALID_RESPONSE")
    private suspend fun <T> response(block: suspend () -> T): T = try { block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: AiFailure) { throw error }
        catch (_: Exception) { throw AiFailure("INVALID_RESPONSE") }
    private fun checkInputs(images: List<AiImage>, allowEmpty: Boolean = false) {
        if ((!allowEmpty && images.isEmpty()) || images.size > 6 || images.sumOf { it.bytes.size.toLong() } > 30L * 1024 * 1024) throw AiFailure("IMAGE_SIZE")
    }
    companion object {
        private const val MAX_INPUT_BYTES = 20L * 1024 * 1024
        private const val MAX_OUTPUT_BYTES = 30 * 1024 * 1024
        internal const val ANALYSIS_INSTRUCTION = "You are a photographic retouching assistant. Analyze the original photo, each reference photo, their differences, and a practical retouching plan. Do not edit or generate an image. Preserve the original subject identity. Return ONLY a JSON object with five non-empty string fields: original, references, differences, plan, prompt. If there are no references, explicitly say so in references and differences. The prompt must be a complete image-editing instruction for the next stage. Respond in the language of the user's instructions, or Chinese by default."
    }
}
