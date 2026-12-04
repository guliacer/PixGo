package com.pixgo.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.ai.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiServiceDraft(
    val id: String? = null,
    val name: String = "",
    val url: String = "",
    // Deliberately held only in memory, never in SavedStateHandle or the clipboard.
    val key: String = "",
    val models: List<AiModelConfig> = emptyList(),
    val textDefaultId: String = "",
    val imageDefaultId: String = "",
    val enabled: Boolean = true
)

data class AiSettingsUiState(
    val configuration: AiConfiguration = AiConfiguration(),
    val draft: AiServiceDraft = AiServiceDraft(),
    val initialized: Boolean = false,
    val busy: Boolean = false,
    val dirty: Boolean = false,
    val error: String = "",
    val status: String = "",
    val candidates: List<String> = emptyList(),
    val operation: String = "",
    val revealedKey: String? = null
)

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    private val repository: AiServiceRepository,
    private val api: AiApiClient
) : ViewModel() {
    private val _state = MutableStateFlow(AiSettingsUiState())
    val state = _state.asStateFlow()
    private var operation: Job? = null
    private var keyOperation: Job? = null

    init {
        viewModelScope.launch {
            repository.configuration.collect { config ->
                _state.update { current ->
                    val initialize = !current.initialized
                    current.copy(configuration = config, initialized = true,
                        draft = if (initialize) draftFor(config, config.services.firstOrNull()?.id) else current.draft)
                }
            }
        }
    }

    private fun draftFor(config: AiConfiguration, id: String?): AiServiceDraft {
        val service = config.services.firstOrNull { it.id == id } ?: return AiServiceDraft()
        return AiServiceDraft(service.id, service.name, service.baseUrl, models = service.models,
            textDefaultId = config.defaultFor(AiModelUse.ANALYSIS)?.takeIf { it.serviceId == id }?.modelId.orEmpty(),
            imageDefaultId = config.defaultFor(AiModelUse.GENERATE)?.takeIf { it.serviceId == id }?.modelId.orEmpty(),
            enabled = service.enabled)
    }
    fun selectService(id: String?) {
        if (_state.value.busy) return
        _state.update { it.copy(draft = draftFor(it.configuration, id), dirty = false, error = "", status = "", candidates = emptyList(), revealedKey = null) }
    }
    private fun edit(block: (AiServiceDraft) -> AiServiceDraft) {
        if (_state.value.busy) return
        _state.update { it.copy(draft = block(it.draft), dirty = true, status = "", error = "") }
    }
    fun setName(value: String) = edit { it.copy(name = value) }
    fun setUrl(value: String) = edit { it.copy(url = value) }
    fun setKey(value: String) { clearRevealedKey(); edit { it.copy(key = value) } }
    fun setEnabled(value: Boolean) = edit { it.copy(enabled = value) }
    fun clearRevealedKey() { keyOperation?.cancel(); _state.update { it.copy(revealedKey = null) } }
    fun revealKey() {
        val id = _state.value.draft.id ?: return
        keyOperation?.cancel()
        keyOperation = viewModelScope.launch {
            try {
                val service = repository.current().services.firstOrNull { it.id == id } ?: return@launch
                val key = repository.keyFor(service)
                _state.update { if (it.draft.id == id) it.copy(revealedKey = key) else it }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _state.update { it.copy(error = "KEYSTORE") } }
        }
    }
    fun clearError() { _state.update { it.copy(error = "") } }

    fun discover() = action("FETCH") {
        val draft = _state.value.draft
        val (service, key) = repository.connectionDraft(draft.id, draft.url, draft.key)
        val candidates = api.discover(service, key).filterNot(::isVideoModel)
        if (candidates.isEmpty()) throw AiFailure("MODELS_EMPTY")
        _state.update { it.copy(candidates = candidates) }
    }
    private fun isVideoModel(id: String): Boolean = Regex("(^|[-_./])(video|sora|veo|kling|runway)([-_./]|$)", RegexOption.IGNORE_CASE).containsMatchIn(id)
    fun clearCandidates() { _state.update { it.copy(candidates = emptyList()) } }
    fun addModels(ids: List<String>) {
        if (ids.isEmpty() || ids.any { !AiServiceRepository.validModel(it) || isVideoModel(it) }) {
            _state.update { it.copy(error = "MODEL_REQUIRED") }; return
        }
        edit { draft ->
            val models = draft.models + ids.distinct().filterNot { id -> draft.models.any { it.id == id } }.map { AiModelConfig(it) }
            if (models.size > 2000) return@edit draft
            draft.copy(models = models,
                textDefaultId = draft.textDefaultId.ifBlank { models.firstOrNull { it.modelType == AiModelType.TEXT }?.id.orEmpty() },
                imageDefaultId = draft.imageDefaultId.ifBlank { models.firstOrNull { it.modelType == AiModelType.IMAGE }?.id.orEmpty() })
        }
        clearCandidates()
    }
    fun removeModel(id: String) = edit { draft -> draft.copy(models = draft.models.filterNot { it.id == id },
        textDefaultId = draft.textDefaultId.takeUnless { it == id }.orEmpty(), imageDefaultId = draft.imageDefaultId.takeUnless { it == id }.orEmpty()) }
    fun setModelType(id: String, type: AiModelType) = edit { draft -> draft.copy(
        models = draft.models.map { if (it.id == id) it.copy(type = type) else it },
        textDefaultId = draft.textDefaultId.takeUnless { it == id && type != AiModelType.TEXT }.orEmpty(),
        imageDefaultId = draft.imageDefaultId.takeUnless { it == id && type != AiModelType.IMAGE }.orEmpty()) }
    fun setDefault(id: String) = edit { draft ->
        when (draft.models.firstOrNull { it.id == id }?.modelType) {
            AiModelType.TEXT -> draft.copy(textDefaultId = id)
            AiModelType.IMAGE -> draft.copy(imageDefaultId = id)
            null -> draft
        }
    }
    fun save() = action("SAVE") {
        val draft = _state.value.draft
        val id = repository.saveService(draft.id, draft.name.trim().ifBlank {
            runCatching { java.net.URI(draft.url.trim()).host }.getOrNull().orEmpty()
        }, draft.url.trim(), draft.key,
            modelConfigs = draft.models.map { it.copy(type = it.modelType) }, textDefaultId = draft.textDefaultId, imageDefaultId = draft.imageDefaultId, enabled = draft.enabled)
        val config = repository.current()
        _state.update { it.copy(configuration = config, draft = draftFor(config, id), dirty = false, status = "SAVED", revealedKey = null) }
    }
    fun removeService(id: String) = action("DELETE") {
        repository.removeService(id)
        val config = repository.current()
        _state.update { it.copy(configuration = config, draft = draftFor(config, config.services.firstOrNull()?.id), dirty = false, revealedKey = null) }
    }
    fun cancelOperation() { operation?.cancel() }

    private fun action(label: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, operation = label, error = "", status = "") }
        operation = viewModelScope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { _state.update { it.copy(error = (error as? AiFailure)?.code ?: "OPERATION_FAILED") } }
            finally { _state.update { it.copy(busy = false, operation = "") } }
        }
    }
}
