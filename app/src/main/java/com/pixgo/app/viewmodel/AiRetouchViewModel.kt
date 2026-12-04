package com.pixgo.app.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.ai.AiModelUse
import com.pixgo.app.core.ai.AiWorksRepository
import com.pixgo.app.core.ai.AiConfiguration
import com.pixgo.app.core.ai.AiFailure
import com.pixgo.app.core.ai.AiModelSelection
import com.pixgo.app.core.ai.AiServiceRepository
import com.pixgo.app.core.ai.AiWorkflowRepository
import com.pixgo.app.core.asset.AssetLibraryRepository
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.core.asset.PhotoImportException
import com.pixgo.app.core.asset.PhotoImportFailure
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.data.AiJobRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class AiPhotoTarget { SOURCE, REFERENCE, CREATION }

data class AiRetouchUiState(
    val assets: List<AssetSummary> = emptyList(),
    val configuration: AiConfiguration = AiConfiguration(),
    val jobs: List<AiJobRecord> = emptyList(),
    val sourceId: String = "",
    val referenceIds: List<String> = emptyList(),
    val scopes: String = "{}",
    val instruction: String = "",
    val prompt: String = "",
    val analysisText: String = "",
    val analysisJobId: String = "",
    val loadedAnalysisId: String = "",
    val analysisModel: AiModelSelection? = null,
    val editModel: AiModelSelection? = null,
    val submitting: Boolean = false,
    val importingPhotos: Boolean = false,
    val creationPrompt: String = "",
    val creationInstruction: String = "",
    val creationRootId: String = "",
    val creationSelectedId: String = "",
    val shareUri: String = "",
    val creationReferences: List<String> = emptyList(),
    val creationPromptJobId: String = "",
    val creationModel: AiModelSelection? = null,
    val creationSize: String = "",
    val creationQuality: String = "",
    val creationRatio: String = "",
    val templateId: String = "",
    val templateBrief: String = "",
    val pendingPromptId: String = "",
    val notice: String = "",
    val error: String = ""
)

@HiltViewModel
class AiRetouchViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val library: AssetLibraryRepository,
    private val services: AiServiceRepository,
    private val workflow: AiWorkflowRepository,
    private val previewLoader: PhotoPreviewLoader,
    private val viewer: PhotoViewerSessionRepository,
    private val works: AiWorksRepository
) : ViewModel() {
    private val _state = MutableStateFlow(AiRetouchUiState(
        creationPrompt = saved["ai_creation_prompt"] ?: "", creationInstruction = saved["ai_creation_instruction"] ?: "",
        creationRootId = saved["ai_creation_root"] ?: "", creationSelectedId = saved["ai_creation_selected"] ?: "", creationReferences = parseIds(saved["ai_creation_refs"] ?: "[]"),
        creationPromptJobId = saved["ai_creation_prompt_job"] ?: "",
        creationModel = saved.get<String>("ai_creation_model_id")?.let { model -> saved.get<String>("ai_creation_service_id")?.let { AiModelSelection(it, model) } },
        creationSize = saved["ai_creation_size"] ?: "", creationQuality = saved["ai_creation_quality"] ?: "", creationRatio = saved["ai_creation_ratio"] ?: "",
        templateId = saved["ai_template"] ?: "", templateBrief = saved["ai_template_brief"] ?: "",
        pendingPromptId = saved["ai_pending_prompt"] ?: "",
        sourceId = saved["ai_source"] ?: "", instruction = saved["ai_instruction"] ?: "",
        prompt = saved["ai_prompt"] ?: "", analysisJobId = saved["ai_analysis"] ?: "",
        referenceIds = parseIds(saved["ai_refs"] ?: "[]"), scopes = saved["ai_scopes"] ?: "{}"
    ))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { library.assets.collect { assets -> _state.update { it.copy(assets = assets.filter { item ->
            item.asset.mimeType in listOf("image/jpeg", "image/png", "image/webp") && item.primaryFile != null
        }) } } }
        viewModelScope.launch { services.configuration.collect { config -> _state.update { it.copy(configuration = config) } } }
        viewModelScope.launch { workflow.jobs.collect { jobs ->
            _state.update { current ->
                val creation = jobs.firstOrNull { it.jobId == current.creationPromptJobId && it.status == "SUCCEEDED" }
                if (creation != null) {
                    saved["ai_creation_prompt"] = creation.prompt
                    saved["ai_creation_prompt_job"] = ""
                    return@update current.copy(jobs = jobs, creationPrompt = creation.prompt, creationPromptJobId = "")
                }
                val generated = jobs.firstOrNull { it.jobId == current.pendingPromptId && it.status == "SUCCEEDED" }
                if (generated != null) {
                    saved["ai_prompt"] = generated.prompt
                    saved["ai_pending_prompt"] = ""
                    return@update current.copy(jobs = jobs, prompt = generated.prompt, pendingPromptId = "")
                }
                val result = jobs.firstOrNull { it.jobId == current.analysisJobId && it.status == "SUCCEEDED" }
                if (result != null && current.loadedAnalysisId != result.jobId) {
                    // A restored edited prompt wins over its already persisted analysis result.
                    val prompt = if (current.loadedAnalysisId.isEmpty() && current.prompt.isNotBlank()) current.prompt else result.prompt
                    saved["ai_prompt"] = prompt
                    current.copy(jobs = jobs, analysisText = result.analysisText, prompt = prompt, loadedAnalysisId = result.jobId)
                } else current.copy(jobs = jobs)
            }
        } }
    }

    fun photoPickerFailed() { _state.update { it.copy(error = "PHOTO_IMPORT_FAILED") } }

    fun importPhonePhotos(uris: List<Uri>, target: AiPhotoTarget, replaceId: String = "") {
        if (uris.isEmpty() || _state.value.submitting || _state.value.importingPhotos) return
        _state.update { it.copy(importingPhotos = true, error = "", notice = "") }
        viewModelScope.launch {
            var failure = ""
            try {
                val imported = mutableListOf<AssetSummary>()
                for (uri in uris.distinct()) {
                    try { imported += library.importPhonePhoto(uri) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: PhotoImportException) {
                        failure = when (error.failure) {
                            PhotoImportFailure.SIZE -> "PHOTO_IMPORT_SIZE"
                            PhotoImportFailure.FORMAT -> "PHOTO_IMPORT_FORMAT"
                            PhotoImportFailure.UNREADABLE -> "PHOTO_IMPORT_FAILED"
                        }
                    }
                }
                // Supply the snapshot immediately; the Room flow will reconcile the same persistent records.
                _state.update { current -> current.copy(assets = imported.distinctBy { it.asset.assetId } +
                    current.assets.filter { existing -> imported.none { it.asset.assetId == existing.asset.assetId } }) }
                val ids = imported.map { it.asset.assetId }.distinct()
                val current = _state.value
                when (target) {
                    AiPhotoTarget.SOURCE -> ids.firstOrNull()?.let(::setSource)
                    AiPhotoTarget.REFERENCE -> {
                        val eligible = ids.filter { it != current.sourceId && (it !in current.referenceIds || it == replaceId) }
                        if (ids.size != eligible.size) failure = "PHOTO_ALREADY_SELECTED"
                        if (replaceId.isNotBlank()) eligible.firstOrNull()?.let { if (it != replaceId) replaceReference(replaceId, it) }
                        else {
                            if (eligible.size > 5 - current.referenceIds.size) failure = "REFERENCE_LIMIT"
                            eligible.take(5 - current.referenceIds.size).forEach(::addReference)
                        }
                    }
                    AiPhotoTarget.CREATION -> {
                        val eligible = ids.filter { it !in current.creationReferences }
                        if (ids.size != eligible.size) failure = "PHOTO_ALREADY_SELECTED"
                        if (eligible.size > 5 - current.creationReferences.size) failure = "REFERENCE_LIMIT"
                        setCreationReferences(current.creationReferences + eligible.take(5 - current.creationReferences.size))
                    }
                }
                _state.update { it.copy(error = failure) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(error = "PHOTO_IMPORT_FAILED") }
            } finally { _state.update { it.copy(importingPhotos = false) } }
        }
    }

    fun setSource(id: String) {
        if (id == _state.value.sourceId) return
        saved["ai_pending_prompt"] = ""
        saved["ai_source"] = id
        saved["ai_refs"] = "[]"
        saved["ai_scopes"] = "{}"
        saved["ai_analysis"] = ""
        saved["ai_prompt"] = ""
        _state.update { it.copy(sourceId = id, referenceIds = emptyList(), scopes = "{}", analysisJobId = "", loadedAnalysisId = "", analysisText = "", prompt = "", pendingPromptId = "", notice = "", error = "") }
    }

    fun addReference(id: String) {
        val current = _state.value
        if (id == current.sourceId || id in current.referenceIds) return
        if (current.referenceIds.size >= 5) { _state.update { it.copy(error = "REFERENCE_LIMIT") }; return }
        setReferences(current.referenceIds + id)
    }

    fun replaceReference(previousId: String, id: String) {
        val current = _state.value
        if (previousId !in current.referenceIds || id == current.sourceId || id in current.referenceIds) return
        val scopes = JSONObject(current.scopes)
        scopes.optJSONArray(previousId)?.let { scopes.put(id, it) }
        setReferences(current.referenceIds.map { if (it == previousId) id else it }, scopes.toString())
    }

    fun removeReference(id: String) = setReferences(_state.value.referenceIds - id)

    private fun setReferences(ids: List<String>, scopeMapping: String = _state.value.scopes) {
        saved["ai_refs"] = JSONArray(ids).toString()
        saved["ai_scopes"] = JSONObject(scopeMapping).let { value -> JSONObject().apply { ids.forEach { key -> if (value.has(key)) put(key, value.get(key)) } }.toString() }
        saved["ai_analysis"] = ""
        saved["ai_pending_prompt"] = ""
        saved["ai_prompt"] = ""
        _state.update { it.copy(referenceIds = ids, scopes = saved["ai_scopes"] ?: "{}", analysisJobId = "", loadedAnalysisId = "", analysisText = "", prompt = "", pendingPromptId = "", notice = "") }
    }

    fun setScopes(id: String, scopes: Set<String>) {
        val value = JSONObject(_state.value.scopes).put(id, JSONArray(scopes.toList())).toString()
        saved["ai_scopes"] = value
        saved["ai_analysis"] = ""
        saved["ai_pending_prompt"] = ""
        saved["ai_prompt"] = ""
        _state.update { it.copy(scopes = value, analysisJobId = "", loadedAnalysisId = "", analysisText = "", prompt = "", pendingPromptId = "", notice = "") }
    }

    fun setInstruction(text: String) { saved["ai_instruction"] = text; _state.update { it.copy(instruction = text) } }
    fun setPrompt(text: String) { saved["ai_prompt"] = text; _state.update { it.copy(prompt = text) } }
    fun selectModel(selection: AiModelSelection, edit: Boolean) { _state.update { if (edit) it.copy(editModel = selection) else it.copy(analysisModel = selection) } }

    fun startAnalysis() = action {
        val current = _state.value
        val selection = current.analysisModel ?: current.configuration.defaultFor(AiModelUse.ANALYSIS) ?: throw AiFailure("MODEL_REQUIRED")
        val id = workflow.analyze(current.sourceId, current.referenceIds, current.scopes, listOf(current.templateBrief, current.instruction).filter(String::isNotBlank).joinToString("\n\n"), selection)
        saved["ai_analysis"] = id
        saved["ai_prompt"] = ""
        _state.update { it.copy(analysisJobId = id, loadedAnalysisId = "", analysisText = "", prompt = "") }
    }

    fun selectTemplate(id: String, brief: String) {
        saved["ai_pending_prompt"] = ""
        saved["ai_template"] = id
        saved["ai_template_brief"] = brief
        saved["ai_analysis"] = ""
        saved["ai_prompt"] = ""
        _state.update { it.copy(templateId = id, templateBrief = brief, pendingPromptId = "", notice = "", analysisJobId = "", loadedAnalysisId = "", analysisText = "", prompt = "", error = "") }
    }

    fun savePromptVersion() = action {
        workflow.savePromptVersion(_state.value.analysisJobId, _state.value.prompt)
        _state.update { it.copy(notice = "PROMPT_SAVED") }
    }

    fun regeneratePrompt() = action {
        val current = _state.value
        val selection = current.configuration.defaultFor(AiModelUse.RETOUCH_PROMPT) ?: current.analysisModel ?: current.configuration.defaultFor(AiModelUse.ANALYSIS) ?: throw AiFailure("MODEL_REQUIRED")
        val id = workflow.generatePrompt(listOf(current.templateBrief, current.instruction).filter(String::isNotBlank).joinToString("\n\n").ifBlank { current.prompt }, selection,
            analysisJobId = current.analysisJobId)
        saved["ai_pending_prompt"] = id
        _state.update { it.copy(pendingPromptId = id, notice = "") }
    }

    fun usePromptVersion(job: AiJobRecord) = setPrompt(job.prompt)
    fun retryJob(id: String) = action { workflow.retry(id) }
    fun chooseFinal(id: String) = action { works.chooseFinal(id) }
    fun favorite(asset: AssetSummary) = action { works.favorite(asset.asset.assetId, !asset.asset.isFavorite) }
    fun shareResult(id: String) = action { val file = works.share(id); _state.update { it.copy(shareUri = file.uri.toString()) } }
    fun consumeShare() { _state.update { it.copy(shareUri = "") } }
    fun shareFailed() { _state.update { it.copy(error = "OPERATION_FAILED") } }
    fun exportResult(id: String) = action { works.export(id); _state.update { it.copy(notice = "EXPORTED") } }
    fun continueFrom(id: String) = action {
        val current = _state.value
        workflow.continueEdit(id, current.prompt, current.referenceIds, current.editModel ?: current.configuration.defaultFor(AiModelUse.EDIT) ?: throw AiFailure("MODEL_REQUIRED"))
    }

    fun setCreationInstruction(text: String) { saved["ai_creation_instruction"] = text; _state.update { it.copy(creationInstruction = text) } }
    fun setCreationPrompt(text: String) { saved["ai_creation_prompt"] = text; _state.update { it.copy(creationPrompt = text) } }
    fun selectCreationModel(selection: AiModelSelection) {
        saved["ai_creation_service_id"] = selection.serviceId; saved["ai_creation_model_id"] = selection.modelId
        _state.update { it.copy(creationModel = selection) }
    }
    fun setCreationParameters(size: String = _state.value.creationSize, quality: String = _state.value.creationQuality,
        ratio: String = _state.value.creationRatio) {
        saved["ai_creation_size"] = size; saved["ai_creation_quality"] = quality; saved["ai_creation_ratio"] = ratio
        _state.update { it.copy(creationSize = size, creationQuality = quality, creationRatio = ratio) }
    }
    fun setCreationReferences(ids: List<String>) {
        if (ids.size > 5 || ids.distinct().size != ids.size) return
        saved["ai_creation_refs"] = JSONArray(ids).toString()
        _state.update { it.copy(creationReferences = ids) }
    }
    fun optimizeCreationPrompt() = action {
        val current = _state.value
        val selection = current.configuration.defaultFor(AiModelUse.GENERATION_PROMPT) ?: throw AiFailure("MODEL_REQUIRED")
        val id = workflow.generatePrompt(current.creationInstruction.ifBlank { current.creationPrompt }, selection, current.creationReferences)
        saved["ai_creation_prompt_job"] = id
        _state.update { it.copy(creationPromptJobId = id) }
    }
    fun generateArtwork(parentJobId: String? = null) = action {
        val current = _state.value
        val selection = current.creationModel ?: current.configuration.defaultFor(AiModelUse.GENERATE) ?: throw AiFailure("MODEL_REQUIRED")
        val parent = parentJobId?.let { id -> current.jobs.firstOrNull { it.jobId == id } }
        val prompt = current.creationPrompt.ifBlank { current.creationInstruction }.ifBlank { parent?.prompt.orEmpty() }
        val references = if (parent != null && current.creationReferences.isEmpty()) parseIds(parent.referenceIdsJson) else current.creationReferences
        val service = current.configuration.services.firstOrNull { it.id == selection.serviceId }
        val supported = service?.let { com.pixgo.app.core.ai.adapter(it).imageParameters }.orEmpty()
        val parameters = com.pixgo.app.core.ai.AiImageParameters(
            size = current.creationSize.takeIf { it.isNotBlank() && "size" in supported },
            quality = current.creationQuality.takeIf { it.isNotBlank() && "quality" in supported },
            aspectRatio = current.creationRatio.takeIf { it.isNotBlank() && "aspectRatio" in supported })
        val id = workflow.generate(prompt, selection, references, parameters, parentJobId)
        val root = parentJobId?.let { parent -> current.jobs.firstOrNull { it.jobId == parent }?.versionRootId }?.ifBlank { parentJobId } ?: id
        saved["ai_creation_root"] = root
        saved["ai_creation_selected"] = ""
        _state.update { it.copy(creationRootId = root, creationSelectedId = "", error = "", notice = "") }
    }
    fun selectCreationVersion(job: AiJobRecord) {
        if (job.kind != "GENERATE") return
        saved["ai_creation_selected"] = job.jobId
        saved["ai_creation_root"] = job.versionRootId.ifBlank { job.jobId }
        saved["ai_creation_prompt"] = job.prompt
        _state.update { it.copy(creationRootId = job.versionRootId.ifBlank { job.jobId }, creationSelectedId = job.jobId, creationPrompt = job.prompt) }
    }

    fun confirmEdit() = action {
        val current = _state.value
        workflow.edit(current.analysisJobId, current.prompt, current.editModel ?: current.configuration.defaultFor(AiModelUse.EDIT) ?: throw AiFailure("MODEL_REQUIRED"))
    }

    fun restoreAnalysis(job: AiJobRecord) {
        if (job.kind != "ANALYZE" || job.status != "SUCCEEDED") return
        saved["ai_pending_prompt"] = ""
        saved["ai_source"] = job.sourceAssetId
        saved["ai_refs"] = job.referenceIdsJson
        saved["ai_scopes"] = job.referenceScopes
        saved["ai_analysis"] = job.jobId
        saved["ai_prompt"] = job.prompt
        saved["ai_instruction"] = job.instruction
        saved["ai_template"] = ""
        saved["ai_template_brief"] = ""
        _state.update { it.copy(sourceId = job.sourceAssetId, referenceIds = parseIds(job.referenceIdsJson), scopes = job.referenceScopes,
            pendingPromptId = "", notice = "", analysisJobId = job.jobId, loadedAnalysisId = job.jobId, analysisText = job.analysisText, prompt = job.prompt, instruction = job.instruction, templateId = "", templateBrief = "") }
    }

    fun cancel(id: String) = action { workflow.cancel(id) }

    suspend fun thumbnail(asset: AssetSummary): Bitmap? = asset.primaryFile?.let {
        previewLoader.loadThumbnail(it.filePath, minEdgePx = 960, sourceVersionKey = "${it.contentHash}|${it.byteSize}")
    }

    fun prepareViewer(asset: AssetSummary): String? {
        val file = asset.primaryFile ?: return null
        viewer.updateSession(listOf(CameraFile(asset.asset.displayName, file.filePath, file.byteSize,
            FileManager.determineFileType(asset.asset.displayName), asset.asset.captureTime ?: 0L, contentHash = file.contentHash)))
        return file.filePath
    }

    private fun action(block: suspend () -> Unit) {
        if (_state.value.submitting) return
        _state.update { it.copy(submitting = true, error = "") }
        viewModelScope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { _state.update { it.copy(error = (error as? AiFailure)?.code ?: "OPERATION_FAILED") } }
            finally { _state.update { it.copy(submitting = false) } }
        }
    }

    companion object {
        private fun parseIds(value: String): List<String> = JSONArray(value).let { array -> (0 until array.length()).map { array.getString(it) } }
    }
}
