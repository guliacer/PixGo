package com.pixgo.app.core.ai

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/** No key or original import text is exposed to logs/toString or persisted before confirmation. */
class AiImportPreview internal constructor(val token: String, val name: String, val baseUrl: String,
    val type: AiProviderType, val modelIds: List<String>, val hasKey: Boolean) {
    override fun toString() = "AiImportPreview(redacted)"
}
private class PendingImport(val name: String, val url: String, val type: AiProviderType, val key: String,
    val models: List<String>, val routes: AiRoutes, val expires: Long) {
    override fun toString() = "PendingImport(redacted)"
}

@Singleton
class AiConfigurationImport @Inject constructor(private val repository: AiServiceRepository) {
    private val pending = ConcurrentHashMap<String, PendingImport>()
    @Synchronized fun preview(text: String): List<AiImportPreview> {
        prune()
        if (text.isBlank() || text.length > 256000) throw AiFailure("INVALID_IMPORT")
        val entries = try {
            val raw = text.trim()
            if (raw.startsWith('[')) items(JSONArray(raw))
            else if (raw.startsWith('{')) {
                val root = JSONObject(raw)
                if (root.has("services")) items(root.getJSONArray("services")) else listOf(root)
            } else listOf(parseLines(raw))
        } catch (_: Exception) { throw AiFailure("INVALID_IMPORT") }
        if (entries.isEmpty() || entries.size > 20 || pending.size + entries.size > 40) throw AiFailure("IMPORT_LIMIT")
        val parsed = entries.map { parse(it) }
        return parsed.map { value ->
            val token = UUID.randomUUID().toString()
            pending[token] = value
            AiImportPreview(token, value.name, value.url, value.type, value.models, value.key.isNotEmpty())
        }
    }
    suspend fun confirm(token: String): String {
        prune()
        val value = pending.remove(token) ?: throw AiFailure("IMPORT_EXPIRED")
        val id = repository.saveService(null, value.name, value.url, value.key, value.type, value.routes)
        if (value.models.isNotEmpty()) repository.addModels(id, value.models)
        return id
    }
    fun discard(token: String) { pending.remove(token) }
    private fun prune() { val now = System.currentTimeMillis(); pending.entries.removeIf { it.value.expires < now } }
    private fun items(array: JSONArray) = (0 until array.length()).map { array.getJSONObject(it) }
    private fun parseLines(text: String): JSONObject {
        val result = JSONObject()
        text.lines().filter { it.isNotBlank() }.forEach { line ->
            val index = line.indexOf('=').takeIf { it > 0 } ?: line.indexOf(':').takeIf { it > 0 } ?: throw AiFailure("INVALID_IMPORT")
            val name = line.substring(0, index).trim()
            if (result.has(name)) throw AiFailure("INVALID_IMPORT")
            result.put(name, line.substring(index + 1).trim().removeSurrounding("\"").removeSurrounding("'"))
        }
        return result
    }
    private fun parse(value: JSONObject): PendingImport {
        fun field(vararg aliases: String): String {
            val values = aliases.filter { value.has(it) }.map { value.getString(it) }.distinct()
            if (values.size != 1) throw AiFailure("INVALID_IMPORT")
            return values.single()
        }
        val name = field("name", "serviceName")
        val url = AiServiceRepository.validateUrl(field("baseUrl", "base_url", "url", "BASE_URL", "OPENAI_BASE_URL"))
        val key = field("apiKey", "api_key", "key", "API_KEY", "OPENAI_API_KEY")
        val type = runCatching { AiProviderType.valueOf(field("type", "apiType", "API_TYPE").uppercase()) }.getOrNull() ?: throw AiFailure("INVALID_IMPORT")
        if (name.isBlank() || name.length > 100 || name.any(Char::isISOControl) || key.isEmpty() || key.length > 8192 || key.any { it.code !in 33..126 }) throw AiFailure("INVALID_IMPORT")
        val models = value.optJSONArray("models")?.let { array -> (0 until array.length()).map { array.getString(it) }.distinct() }.orEmpty()
        if (models.size > 2000 || models.any { !AiServiceRepository.validModel(it) }) throw AiFailure("INVALID_IMPORT")
        val routes = value.optJSONObject("routes")?.let { AiRoutes(it.getString("models"), it.getString("chat"), it.getString("edits"), it.getString("generations")) } ?: AiRoutes()
        AiServiceRepository.validateRoutes(routes)
        if (type != AiProviderType.CUSTOM_OPENAI && routes != AiRoutes()) throw AiFailure("INVALID_IMPORT")
        return PendingImport(name, url, type, key, models, routes, System.currentTimeMillis() + 10 * 60 * 1000)
    }
}
