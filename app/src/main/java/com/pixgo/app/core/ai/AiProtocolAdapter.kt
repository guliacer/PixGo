package com.pixgo.app.core.ai

import android.util.Base64
import java.net.URLEncoder
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class AiModelPage(val ids: List<String>, val cursor: String? = null)
internal data class AiRemoteImage(val encoded: String? = null, val url: String? = null)

internal interface AiProtocolAdapter {
    fun headers(key: String): Map<String, String>
    fun models(cursor: String?): AiRequest
    fun modelPage(response: JSONObject): AiModelPage
    fun text(model: String, images: List<AiImage>, instruction: String, stream: Boolean): AiRequest
    fun textResult(response: JSONObject): String
    fun delta(event: JSONObject): String
    fun streamDone(event: JSONObject): Boolean
    fun image(model: String, images: List<AiImage>, prompt: String, parameters: AiImageParameters): AiRequest
    fun imageResult(response: JSONObject): AiRemoteImage
    val imageParameters: Set<String>
    fun supports(capability: AiCapability): Boolean = capability != AiCapability.TASK_QUERY
}

internal fun jsonRequest(path: String, body: JSONObject): AiRequest {
    val bytes = body.toString().toByteArray(Charsets.UTF_8)
    return AiRequest(path, "application/json") { it.write(bytes) }
}
private fun base64(image: AiImage) = Base64.encodeToString(image.bytes, Base64.NO_WRAP)
private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
private fun strings(array: JSONArray?, field: String): List<String> = if (array == null) throw AiFailure("INVALID_RESPONSE") else
    (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString(field)?.takeIf(AiServiceRepository::validModel) }

internal class OpenAiProtocolAdapter(private val routes: AiRoutes) : AiProtocolAdapter {
    override val imageParameters = setOf("size", "quality", "output_format", "background")
    override fun headers(key: String) = mapOf("Authorization" to "Bearer $key")
    override fun models(cursor: String?) = AiRequest(routes.models)
    override fun modelPage(response: JSONObject) = AiModelPage(strings(response.optJSONArray("data"), "id"))
    override fun text(model: String, images: List<AiImage>, instruction: String, stream: Boolean): AiRequest {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", instruction))
        images.forEachIndexed { index, image ->
            content.put(JSONObject().put("type", "text").put("text", if (index == 0) "Original/input image" else "Reference $index"))
            content.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:${image.mime};base64,${base64(image)}")))
        }
        return jsonRequest(routes.chat, JSONObject().put("model", model).put("stream", stream).put("messages", JSONArray().put(
            JSONObject().put("role", "user").put("content", content))))
    }
    override fun textResult(response: JSONObject): String {
        val choice = response.optJSONArray("choices")?.optJSONObject(0) ?: throw AiFailure("INVALID_RESPONSE")
        if (choice.optString("finish_reason") in setOf("length", "content_filter")) throw AiFailure("TRUNCATED_RESPONSE")
        val content = choice.optJSONObject("message")?.opt("content")
        return if (content is String) content else if (content is JSONArray)
            (0 until content.length()).joinToString("") { content.optJSONObject(it)?.optString("text").orEmpty() } else ""
    }
    override fun delta(event: JSONObject) = event.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")?.optString("content").orEmpty()
    override fun streamDone(event: JSONObject): Boolean = event.optJSONArray("choices")?.optJSONObject(0)?.let { !it.isNull("finish_reason") } ?: false
    override fun image(model: String, images: List<AiImage>, prompt: String, parameters: AiImageParameters): AiRequest {
        val values = linkedMapOf("model" to model, "prompt" to prompt, "n" to "1")
        parameters.size?.let { values["size"] = it }
        parameters.quality?.let { values["quality"] = it }
        parameters.outputFormat?.let { values["output_format"] = it }
        parameters.background?.let { values["background"] = it }
        if (images.isEmpty()) {
            val body = JSONObject()
            values.forEach { (name, value) -> body.put(name, if (name == "n") 1 else value) }
            return jsonRequest(routes.generations, body)
        }
        val boundary = "PixGo" + UUID.randomUUID().toString().replace("-", "")
        return AiRequest(routes.edits, "multipart/form-data; boundary=$boundary") { out ->
            values.forEach { (name, value) -> out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray(Charsets.UTF_8)) }
            images.forEach { image ->
                val field = if (images.size == 1) "image" else "image[]"
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$field\"; filename=\"${image.name}\"\r\nContent-Type: ${image.mime}\r\n\r\n".toByteArray(Charsets.UTF_8))
                out.write(image.bytes); out.write("\r\n".toByteArray())
            }
            out.write("--$boundary--\r\n".toByteArray())
        }
    }
    override fun imageResult(response: JSONObject): AiRemoteImage {
        val data = response.optJSONArray("data") ?: throw AiFailure("INVALID_RESPONSE")
        if (data.length() != 1) throw AiFailure("RESULT_COUNT")
        val item = data.optJSONObject(0) ?: throw AiFailure("INVALID_RESPONSE")
        return AiRemoteImage(item.optString("b64_json").takeIf(String::isNotBlank), item.optString("url").takeIf(String::isNotBlank))
    }
}

internal class AnthropicProtocolAdapter : AiProtocolAdapter {
    override val imageParameters = emptySet<String>()
    override fun supports(capability: AiCapability) = capability in setOf(AiCapability.TEXT, AiCapability.VISION, AiCapability.STREAM)
    override fun headers(key: String) = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
    override fun models(cursor: String?) = AiRequest("/models?limit=100" + (cursor?.let { "&after_id=" + encode(it) } ?: ""))
    override fun modelPage(response: JSONObject): AiModelPage {
        val cursor = if (response.optBoolean("has_more")) response.optString("last_id").takeIf(String::isNotBlank) ?: throw AiFailure("INVALID_RESPONSE") else null
        return AiModelPage(strings(response.optJSONArray("data"), "id"), cursor)
    }
    override fun text(model: String, images: List<AiImage>, instruction: String, stream: Boolean): AiRequest {
        val content = JSONArray()
        images.forEach { image -> content.put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", image.mime).put("data", base64(image)))) }
        content.put(JSONObject().put("type", "text").put("text", instruction))
        return jsonRequest("/messages", JSONObject().put("model", model).put("max_tokens", 4096).put("stream", stream)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content))))
    }
    override fun textResult(response: JSONObject): String {
        val content = response.optJSONArray("content") ?: throw AiFailure("INVALID_RESPONSE")
        if (response.optString("stop_reason") == "max_tokens") throw AiFailure("TRUNCATED_RESPONSE")
        return (0 until content.length()).joinToString("") { content.optJSONObject(it)?.takeIf { part -> part.optString("type") == "text" }?.optString("text").orEmpty() }
    }
    override fun delta(event: JSONObject): String = if (event.optString("type") == "content_block_delta") event.optJSONObject("delta")?.optString("text").orEmpty() else ""
    override fun streamDone(event: JSONObject) = event.optString("type") == "message_stop"
    override fun image(model: String, images: List<AiImage>, prompt: String, parameters: AiImageParameters): AiRequest = throw AiFailure("UNSUPPORTED")
    override fun imageResult(response: JSONObject): AiRemoteImage = throw AiFailure("UNSUPPORTED")
}

internal class GeminiProtocolAdapter : AiProtocolAdapter {
    override val imageParameters = setOf("size", "aspectRatio")
    override fun headers(key: String) = mapOf("x-goog-api-key" to key)
    override fun models(cursor: String?) = AiRequest("/models?pageSize=1000" + (cursor?.let { "&pageToken=" + encode(it) } ?: ""))
    override fun modelPage(response: JSONObject) = AiModelPage(strings(response.optJSONArray("models"), "name"), response.optString("nextPageToken").takeIf(String::isNotBlank))
    private fun route(model: String, stream: Boolean): String {
        val id = model.removePrefix("models/")
        if (!id.matches(Regex("[A-Za-z0-9._-]{1,200}"))) throw AiFailure("MODEL_REQUIRED")
        return "/models/$id:" + if (stream) "streamGenerateContent?alt=sse" else "generateContent"
    }
    private fun content(images: List<AiImage>, prompt: String): JSONArray {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        images.forEach { image -> parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", image.mime).put("data", base64(image)))) }
        return JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
    }
    override fun text(model: String, images: List<AiImage>, instruction: String, stream: Boolean) = jsonRequest(route(model, stream), JSONObject().put("contents", content(images, instruction)))
    private fun parts(response: JSONObject): JSONArray {
        if (response.has("promptFeedback") && response.getJSONObject("promptFeedback").has("blockReason")) throw AiFailure("MODEL_REJECTED")
        val candidate = response.optJSONArray("candidates")?.optJSONObject(0) ?: throw AiFailure("INVALID_RESPONSE")
        val reason = candidate.optString("finishReason")
        if (reason.isNotEmpty() && reason != "STOP") throw AiFailure(if (reason == "MAX_TOKENS") "TRUNCATED_RESPONSE" else "MODEL_REJECTED")
        return candidate.optJSONObject("content")?.optJSONArray("parts") ?: throw AiFailure("INVALID_RESPONSE")
    }
    override fun textResult(response: JSONObject): String {
        val parts = parts(response)
        return (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.takeUnless { part -> part.optBoolean("thought") }?.optString("text").orEmpty() }
    }
    override fun delta(event: JSONObject) = textResult(event)
    override fun streamDone(event: JSONObject) = event.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason") == "STOP"
    override fun image(model: String, images: List<AiImage>, prompt: String, parameters: AiImageParameters): AiRequest {
        val config = JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
        if (parameters.size != null || parameters.aspectRatio != null) {
            if (parameters.size != null && parameters.size !in setOf("1K", "2K", "4K")) throw AiFailure("INVALID_PARAMETERS")
            val imageConfig = JSONObject()
            parameters.size?.let { imageConfig.put("imageSize", it) }
            parameters.aspectRatio?.let { imageConfig.put("aspectRatio", it) }
            config.put("imageConfig", imageConfig)
        }
        return jsonRequest(route(model, false), JSONObject().put("contents", content(images, prompt)).put("generationConfig", config))
    }
    override fun imageResult(response: JSONObject): AiRemoteImage {
        val parts = parts(response)
        val images = (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optJSONObject("inlineData") ?: parts.optJSONObject(it)?.optJSONObject("inline_data") }
        if (images.size != 1) throw AiFailure("RESULT_COUNT")
        val item = images.single()
        if (!item.optString("mimeType", item.optString("mime_type")).startsWith("image/")) throw AiFailure("INVALID_IMAGE_RESULT")
        return AiRemoteImage(encoded = item.optString("data").takeIf(String::isNotBlank) ?: throw AiFailure("INVALID_IMAGE_RESULT"))
    }
}

internal fun adapter(service: AiServiceConfig): AiProtocolAdapter = when (service.type) {
    AiProviderType.ANTHROPIC -> AnthropicProtocolAdapter()
    AiProviderType.GEMINI -> GeminiProtocolAdapter()
    AiProviderType.OPENAI, AiProviderType.OPENAI_COMPATIBLE -> OpenAiProtocolAdapter(AiRoutes())
    AiProviderType.CUSTOM_OPENAI -> OpenAiProtocolAdapter(service.routes)
}
