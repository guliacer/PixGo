package com.pixgo.app.core.ai

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pixgo.app.BuildConfig
import com.pixgo.app.core.security.EncryptedData
import com.pixgo.app.core.security.KeyStoreManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URI
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.aiServiceStore by preferencesDataStore(name = "pixgo_ai_services")

@Singleton
class AiServiceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyStore: KeyStoreManager
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val configKey = stringPreferencesKey("configuration_v1")
    private fun decode(value: String?): AiConfiguration = try {
        value?.let { json.decodeFromString<AiConfiguration>(it) } ?: AiConfiguration()
    } catch (_: Exception) { throw AiFailure("CONFIG_CORRUPT") }
    val configuration: Flow<AiConfiguration> = context.aiServiceStore.data.map { decode(it[configKey]) }
    suspend fun current(): AiConfiguration = configuration.first()
    private suspend fun update(transform: (AiConfiguration) -> AiConfiguration) {
        context.aiServiceStore.edit { prefs -> prefs[configKey] = json.encodeToString(transform(decode(prefs[configKey]))) }
    }

    suspend fun saveService(id: String?, name: String, baseUrl: String, newKey: String,
        type: AiProviderType? = null, routes: AiRoutes? = null,
        modelConfigs: List<AiModelConfig>? = null, textDefaultId: String? = null, imageDefaultId: String? = null, enabled: Boolean? = null): String = withContext(Dispatchers.IO) {
        if (modelConfigs != null && (modelConfigs.isEmpty() || modelConfigs.size > 2000 || modelConfigs.any { !validModel(it.id) } || modelConfigs.map { it.id }.distinct().size != modelConfigs.size)) throw AiFailure("MODEL_REQUIRED")
        val url = validateUrl(baseUrl)
        if (name.isBlank() || name.length > 100 || name.any(Char::isISOControl) ||
            newKey.length > 8192 || newKey.any { it.code !in 33..126 } && newKey.isNotEmpty()) throw AiFailure("INVALID_CONFIG")
        routes?.let(::validateRoutes)
        val encrypted = if (newKey.isEmpty()) null else {
            val value = keyStore.encryptData(newKey.toByteArray(Charsets.UTF_8), KEY_ALIAS) ?: throw AiFailure("KEYSTORE")
            listOf(value.iv, value.ciphertext, value.tag).joinToString(".") { Base64.encodeToString(it, Base64.NO_WRAP) }
        }
        val resultId = id ?: UUID.randomUUID().toString()
        update { config ->
            val old = config.services.firstOrNull { it.id == resultId }
            if (id != null && old == null) throw AiFailure("SERVICE_REQUIRED")
            val provider = type ?: old?.type ?: AiProviderType.OPENAI_COMPATIBLE
            val paths = routes ?: old?.routes ?: AiRoutes()
            validateRoutes(paths)
            if (provider != AiProviderType.CUSTOM_OPENAI && paths != AiRoutes()) throw AiFailure("INVALID_ROUTES")
            val changed = old != null && (old.baseUrl != url || encrypted != null || old.type != provider || old.routes != paths)
            val service = AiServiceConfig(resultId, name.trim(), url, encrypted ?: old?.encryptedKey ?: throw AiFailure("KEY_REQUIRED"),
                enabled = enabled ?: old?.enabled ?: true, revision = (old?.revision ?: 1) + if (changed) 1 else 0,
                models = (modelConfigs ?: old?.models.orEmpty()).map { if (changed) it.copy(proofs = emptyMap(), checkedAt = emptyMap(), proofDetails = emptyMap(), verifiedParameters = emptySet(), verifiedEditParameters = emptySet()) else it },
                type = provider, routes = paths)
            val updated = config.copy(services = if (old == null) config.services + service else config.services.map { if (it.id == resultId) service else it })
            if (modelConfigs == null) updated else {
                var defaults = updated.defaults
                AiModelType.entries.forEach { modelType ->
                    val idForType = if (modelType == AiModelType.TEXT) textDefaultId else imageDefaultId
                    val use = if (modelType == AiModelType.TEXT) AiModelUse.ANALYSIS else AiModelUse.GENERATE
                    val selection = idForType?.takeIf { id -> service.enabled && service.models.any { it.id == id && it.enabled && it.modelType == modelType } }
                        ?.let { AiModelSelection(resultId, it) } ?: updated.defaultFor(use)
                    AiModelUse.entries.filter { it.modelType == modelType }.forEach { item ->
                        defaults = if (selection == null) defaults - item else defaults + (item to selection)
                    }
                }
                updated.copy(defaults = defaults, analysis = defaults[AiModelUse.ANALYSIS], edit = defaults[AiModelUse.EDIT])
            }
        }
        resultId
    }

    suspend fun keyFor(service: AiServiceConfig): String = withContext(Dispatchers.IO) {
        val parts = service.encryptedKey.split('.')
        if (parts.size != 3) throw AiFailure("KEYSTORE")
        val clear = runCatching { keyStore.decryptData(EncryptedData(
            ciphertext = Base64.decode(parts[1], Base64.NO_WRAP), iv = Base64.decode(parts[0], Base64.NO_WRAP),
            tag = Base64.decode(parts[2], Base64.NO_WRAP)), KEY_ALIAS) }.getOrNull() ?: throw AiFailure("KEYSTORE")
        try { clear.toString(Charsets.UTF_8) } finally { clear.fill(0) }
    }

    suspend fun addModels(serviceId: String, ids: List<String>) {
        if (ids.isEmpty() || ids.size > 2000 || ids.any { !validModel(it) }) throw AiFailure("MODEL_REQUIRED")
        changeService(serviceId) { service -> service.copy(models = service.models + ids.distinct().filterNot { id -> service.models.any { it.id == id } }.map { AiModelConfig(it) }) }
    }
    suspend fun updateModel(selection: AiModelSelection, displayName: String, enabled: Boolean) {
        if (displayName.isBlank() || displayName.length > 256 || displayName.any(Char::isISOControl)) throw AiFailure("INVALID_CONFIG")
        changeService(selection.serviceId) { service ->
            if (service.models.none { it.id == selection.modelId }) throw AiFailure("MODEL_REQUIRED")
            service.copy(models = service.models.map { if (it.id == selection.modelId) it.copy(displayName = displayName.trim(), enabled = enabled) else it })
        }
    }
    suspend fun reorderServices(ids: List<String>) = update { config ->
        if (ids.size != config.services.size || ids.toSet() != config.services.map { it.id }.toSet()) throw AiFailure("INVALID_ORDER")
        config.copy(services = ids.map { id -> config.services.first { it.id == id } })
    }
    suspend fun reorderModels(serviceId: String, ids: List<String>) = changeService(serviceId) { service ->
        if (ids.size != service.models.size || ids.toSet() != service.models.map { it.id }.toSet()) throw AiFailure("INVALID_ORDER")
        service.copy(models = ids.map { id -> service.models.first { it.id == id } })
    }
    suspend fun setDefault(selection: AiModelSelection, forEdit: Boolean) = setDefault(selection, if (forEdit) AiModelUse.EDIT else AiModelUse.ANALYSIS)
    suspend fun setDefault(selection: AiModelSelection?, use: AiModelUse) = update { config ->
        if (selection != null && resolve(config, selection).second.modelType != use.modelType) throw AiFailure("MODEL_REQUIRED")
        var defaults = config.defaults
        AiModelUse.entries.filter { it.modelType == use.modelType }.forEach { item ->
            defaults = if (selection == null) defaults - item else defaults + (item to selection)
        }
        config.copy(defaults = defaults, analysis = defaults[AiModelUse.ANALYSIS], edit = defaults[AiModelUse.EDIT])
    }
    suspend fun eligibleModels(use: AiModelUse): List<AiModelSelection> = current().services.filter { it.enabled }.flatMap { service ->
        service.models.filter { it.enabled && it.modelType == use.modelType }.map { AiModelSelection(service.id, it.id) }
    }
    /** Resolve an unsaved form for model discovery without writing preferences or credentials. */
    suspend fun connectionDraft(id: String?, baseUrl: String, newKey: String): Pair<AiServiceConfig, String> {
        val old = id?.let { serviceId -> current().services.firstOrNull { it.id == serviceId } ?: throw AiFailure("SERVICE_REQUIRED") }
        val url = validateUrl(baseUrl)
        if (newKey.length > 8192 || newKey.any { it.code !in 33..126 }) throw AiFailure("INVALID_CONFIG")
        val key = newKey.ifEmpty { old?.let { keyFor(it) } ?: throw AiFailure("KEY_REQUIRED") }
        return (old?.copy(baseUrl = url) ?: AiServiceConfig("draft", "", url, "")) to key
    }
    suspend fun removeService(id: String) = update { config ->
        if (config.services.none { it.id == id }) throw AiFailure("SERVICE_REQUIRED")
        config.copy(services = config.services.filterNot { it.id == id }, analysis = config.analysis?.takeUnless { it.serviceId == id },
            edit = config.edit?.takeUnless { it.serviceId == id }, defaults = config.defaults.filterValues { it.serviceId != id })
    }
    suspend fun toggleService(id: String) = changeService(id) { it.copy(enabled = !it.enabled) }
    suspend fun removeModel(serviceId: String, modelId: String) = update { config ->
        if (config.services.firstOrNull { it.id == serviceId }?.models?.none { it.id == modelId } != false) throw AiFailure("MODEL_REQUIRED")
        val selection = AiModelSelection(serviceId, modelId)
        config.copy(services = config.services.map { if (it.id == serviceId) it.copy(models = it.models.filterNot { it.id == modelId }) else it },
            analysis = config.analysis?.takeUnless { it == selection }, edit = config.edit?.takeUnless { it == selection }, defaults = config.defaults.filterValues { it != selection })
    }
    suspend fun recordProof(selection: AiModelSelection, revision: Long, capability: AiCapability, proof: AiProof,
        detail: String = proof.name, parameters: Set<String> = emptySet()) = update { config ->
        // Only fixed codes are persisted. Never store provider responses or exception messages here.
        val target = config.services.firstOrNull { it.id == selection.serviceId } ?: throw AiFailure("SERVICE_REQUIRED")
        if (target.revision != revision) throw AiFailure("CONFIG_CHANGED")
        if (target.models.none { it.id == selection.modelId }) throw AiFailure("MODEL_REQUIRED")
        if (!detail.matches(Regex("[A-Z0-9_]{1,80}"))) throw AiFailure("INVALID_PROOF")
        config.copy(services = config.services.map { service ->
            if (service.id != selection.serviceId || service.revision != revision) service else service.copy(models = service.models.map { model ->
                if (model.id != selection.modelId) model else model.copy(proofs = model.proofs + (capability to proof),
                    checkedAt = model.checkedAt + (capability to System.currentTimeMillis()), proofDetails = model.proofDetails + (capability to detail),
                    verifiedParameters = if (capability in setOf(AiCapability.PARAMETERS, AiCapability.GENERATE_PARAMETERS)) { if (proof == AiProof.VERIFIED) parameters else emptySet() } else model.verifiedParameters,
                    verifiedEditParameters = if (capability == AiCapability.EDIT_PARAMETERS) { if (proof == AiProof.VERIFIED) parameters else emptySet() } else model.verifiedEditParameters)
            })
        })
    }
    fun resolve(config: AiConfiguration, selection: AiModelSelection): Pair<AiServiceConfig, AiModelConfig> {
        val service = config.services.firstOrNull { it.id == selection.serviceId && it.enabled } ?: throw AiFailure("SERVICE_REQUIRED")
        val model = service.models.firstOrNull { it.id == selection.modelId && it.enabled } ?: throw AiFailure("MODEL_REQUIRED")
        return service to model
    }
    private suspend fun changeService(id: String, block: (AiServiceConfig) -> AiServiceConfig) = update { config ->
        if (config.services.none { it.id == id }) throw AiFailure("SERVICE_REQUIRED")
        config.copy(services = config.services.map { if (it.id == id) block(it) else it })
    }
    companion object {
        private const val KEY_ALIAS = "pixgo_ai_api_key_v1"
        internal fun validModel(id: String): Boolean = id.isNotBlank() && id.length <= 256 && id == id.trim() && !id.any(Char::isISOControl)
        fun requiredCapability(use: AiModelUse): AiCapability = when (use) {
            AiModelUse.ANALYSIS -> AiCapability.VISION
            AiModelUse.EDIT -> AiCapability.EDIT
            AiModelUse.GENERATE -> AiCapability.GENERATE
            else -> AiCapability.TEXT
        }
        internal fun validateUrl(value: String): String {
            val candidate = value.trim().trimEnd('/')
            val suffix = listOf("/images/generations", "/images/edits", "/chat/completions", "/models").firstOrNull { candidate.endsWith(it) }
            val url = if (suffix == null) candidate else candidate.removeSuffix(suffix)
            val uri = runCatching { URI(url) }.getOrNull() ?: throw AiFailure("INVALID_URL")
            val debug = BuildConfig.DEBUG && uri.scheme == "http" && uri.host in listOf("127.0.0.1", "localhost")
            if ((uri.scheme != "https" && !debug) || uri.host.isNullOrBlank() || uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null || uri.port !in -1..65535 || uri.port == 0 || uri.normalize() != uri || url.length > 2048) throw AiFailure("INVALID_URL")
            return url
        }
        internal fun validateRoutes(routes: AiRoutes) {
            listOf(routes.models, routes.chat, routes.edits, routes.generations).forEach { value ->
                val uri = runCatching { URI(value) }.getOrNull() ?: throw AiFailure("INVALID_ROUTES")
                if (!value.startsWith('/') || value.startsWith("//") || uri.isAbsolute || uri.rawQuery != null || uri.rawFragment != null || uri.normalize() != uri || value.contains('%') || value.contains('\\') || value.length > 256) throw AiFailure("INVALID_ROUTES")
            }
        }
    }
}
