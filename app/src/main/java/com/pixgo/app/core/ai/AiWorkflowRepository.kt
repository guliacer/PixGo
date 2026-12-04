package com.pixgo.app.core.ai

import android.content.Context
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pixgo.app.data.AiJobRecord
import com.pixgo.app.data.AssetProjectRefRecord
import com.pixgo.app.data.AssetRelationRecord
import com.pixgo.app.data.MediaAssetFileRecord
import com.pixgo.app.data.MediaAssetRecord
import com.pixgo.app.data.PixGoDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

@Singleton
class AiWorkflowRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PixGoDatabase,
    private val services: AiServiceRepository,
    private val api: AiApiClient
) {
    // One short state gate serializes claims/recovery/cancel/registration, never network IO.
    private val stateGate = Mutex()
    private val activeJobs = mutableSetOf<String>()
    private val json = Json { ignoreUnknownKeys = true }
    private val dao get() = database.aiJobDao()
    private val assets get() = database.assetLibraryDao()
    val jobs: Flow<List<AiJobRecord>> = database.aiJobDao().observeJobs()
    val works: Flow<List<AiJobRecord>> = database.aiJobDao().observeWorks()
    fun observeJob(id: String): Flow<AiJobRecord?> = dao.observe(id)
    suspend fun findJob(id: String): AiJobRecord = dao.find(id) ?: throw AiFailure("TASK_MISSING")

    suspend fun analyze(sourceId: String, referenceIds: List<String>, scopes: String, instruction: String,
        selection: AiModelSelection): String = withContext(Dispatchers.IO) {
        val (service, model) = checkedModel(selection, AiCapability.VISION)
        validateInputs(listOf(sourceId) + validateReferences(sourceId, referenceIds))
        if (instruction.length > 16000 || scopes.length > 8000) throw AiFailure("PROMPT_SIZE")
        enqueue(AiJobRecord(newId(), "ANALYZE", sourceId, JSONArray(referenceIds).toString(), scopes,
            service.id, service.revision, service.name, model.id, instruction = instruction,
            inputHashesJson = inputHashes(listOf(sourceId) + referenceIds), providerType = service.type.name,
            versionRootId = rootForAsset(sourceId)))
    }

    /** This explicit method is the confirmation boundary; analyzing never invokes it. */
    suspend fun edit(analysisJobId: String, prompt: String, selection: AiModelSelection,
        parameters: AiImageParameters = AiImageParameters()): String = withContext(Dispatchers.IO) {
        val parent = findJob(analysisJobId).takeIf { it.kind == "ANALYZE" && it.status == "SUCCEEDED" } ?: throw AiFailure("ANALYSIS_REQUIRED")
        createEdit(parent, parent.sourceAssetId, references(parent), prompt, selection, parameters)
    }

    /** Continue from a chosen completed version, preserving the original family and every old output. */
    suspend fun continueEdit(outputAssetId: String, prompt: String, referenceIds: List<String>, selection: AiModelSelection,
        parameters: AiImageParameters = AiImageParameters()): String = withContext(Dispatchers.IO) {
        val parent = dao.findByOutput(outputAssetId) ?: throw AiFailure("VERSION_REQUIRED")
        createEdit(parent, outputAssetId, referenceIds, prompt, selection, parameters)
    }
    private suspend fun createEdit(parent: AiJobRecord, sourceId: String, refs: List<String>, prompt: String,
        selection: AiModelSelection, parameters: AiImageParameters): String {
        checkPrompt(prompt)
        val (service, model) = checkedModel(selection, AiCapability.EDIT)

        checkParameters(service, parameters)
        validateInputs(listOf(sourceId) + validateReferences(sourceId, refs))
        val hashes = inputHashes(listOf(sourceId) + refs)
        if (parent.kind == "ANALYZE" && hashes != parent.inputHashesJson) throw AiFailure("INPUT_CHANGED")
        return enqueue(AiJobRecord(newId(), "EDIT", sourceId, JSONArray(refs).toString(), parent.referenceScopes,
            service.id, service.revision, service.name, model.id, parentJobId = parent.jobId, analysisText = parent.analysisText,
            instruction = parent.instruction, prompt = prompt.trim(), inputHashesJson = hashes,
            parametersJson = json.encodeToString(parameters), providerType = service.type.name,
            parentAssetId = sourceId, versionRootId = parent.versionRootId.ifEmpty { rootForAsset(sourceId) }))
    }

    suspend fun generate(prompt: String, selection: AiModelSelection, referenceIds: List<String> = emptyList(),
        parameters: AiImageParameters = AiImageParameters(), parentJobId: String? = null): String = withContext(Dispatchers.IO) {
        checkPrompt(prompt)
        val (service, model) = checkedModel(selection, AiCapability.GENERATE)

        checkParameters(service, parameters)
        validateReferences("", referenceIds)
        validateInputs(referenceIds)
        val parent = parentJobId?.let { findJob(it).takeIf { job -> job.kind == "GENERATE" && job.status == "SUCCEEDED" } ?: throw AiFailure("VERSION_REQUIRED") }
        val id = newId()
        enqueue(AiJobRecord(id, "GENERATE", "", JSONArray(referenceIds).toString(), "", service.id, service.revision,
            service.name, model.id, parentJobId = parent?.jobId.orEmpty(), prompt = prompt.trim(),
            inputHashesJson = inputHashes(referenceIds), parametersJson = json.encodeToString(parameters), providerType = service.type.name,
            parentAssetId = parent?.outputAssetId.orEmpty(), versionRootId = parent?.versionRootId?.ifEmpty { parent.jobId } ?: id))
    }

    suspend fun generatePrompt(instruction: String, selection: AiModelSelection, referenceIds: List<String> = emptyList(),
        analysisJobId: String? = null): String = withContext(Dispatchers.IO) {
        checkPrompt(instruction)
        val (service, model) = checkedModel(selection, AiCapability.TEXT)
        val parent = analysisJobId?.let { findJob(it).takeIf { job -> job.kind == "ANALYZE" && job.status == "SUCCEEDED" } ?: throw AiFailure("ANALYSIS_REQUIRED") }
        val refs = parent?.let(::references) ?: referenceIds
        val inputs = (parent?.sourceAssetId?.let(::listOf).orEmpty() + refs)
        validateReferences(parent?.sourceAssetId.orEmpty(), refs)
        validateInputs(inputs)

        val hashes = inputHashes(inputs)
        if (parent != null && hashes != parent.inputHashesJson) throw AiFailure("INPUT_CHANGED")
        enqueue(AiJobRecord(newId(), "PROMPT", parent?.sourceAssetId.orEmpty(), JSONArray(refs).toString(), parent?.referenceScopes.orEmpty(),
            service.id, service.revision, service.name, model.id, parentJobId = parent?.jobId.orEmpty(), instruction = instruction,
            analysisText = parent?.analysisText.orEmpty(), inputHashesJson = hashes, providerType = service.type.name,
            versionRootId = parent?.versionRootId.orEmpty()))
    }

    suspend fun savePromptVersion(parentJobId: String, prompt: String): String = withContext(Dispatchers.IO) {
        checkPrompt(prompt)
        val parent = findJob(parentJobId)
        if (parent.status != "SUCCEEDED") throw AiFailure("VERSION_REQUIRED")
        val id = newId()
        dao.insert(parent.copy(jobId = id, kind = "PROMPT_SAVED", parentJobId = parent.jobId, prompt = prompt.trim(),
            outputAssetId = "", isFinal = false, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
        id
    }

    /** User-triggered retry is a NEW task. Old inputs/history remain immutable. */
    suspend fun retry(id: String): String = withContext(Dispatchers.IO) {
        val old = findJob(id)
        if (old.status !in setOf("FAILED", "CANCELLED")) throw AiFailure("RETRY_UNAVAILABLE")
        val (service, model) = checkedModel(AiModelSelection(old.serviceId, old.modelId), capability(old))

        checkParameters(service, parameters(old))
        enqueue(old.copy(jobId = newId(), parentJobId = old.jobId, status = "PENDING", outputAssetId = "", errorCode = "", isFinal = false,
            serviceRevision = service.revision, serviceName = service.name, providerType = service.type.name,
            createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
    }
    suspend fun cancel(id: String) = withContext(Dispatchers.IO) {
        stateGate.withLock { dao.finishFailure(id, "CANCELLED", "CANCELLED", System.currentTimeMillis()) }
        WorkManager.getInstance(context).cancelUniqueWork("ai-$id")
        Unit
    }
    suspend fun recoverLocalResult(id: String): Boolean = withContext(Dispatchers.IO) {
        stateGate.withLock {
            val job = findJob(id)
            if (job.kind !in setOf("EDIT", "GENERATE") || job.status != "FAILED" || job.errorCode != "SAVE_FAILED") throw AiFailure("RECOVERY_UNAVAILABLE")
            val saved = File(context.filesDir, "ai-works/$id").listFiles()?.singleOrNull { it.name.startsWith("result.") && it.isFile } ?: throw AiFailure("RECOVERY_UNAVAILABLE")
            if (dao.claimLocalRecovery(id, System.currentTimeMillis()) != 1) return@withLock false
            try { finishImage(job, saved); true }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { dao.finishFailure(id, "FAILED", "SAVE_FAILED", System.currentTimeMillis()); false }
        }
    }
    suspend fun versions(assetId: String): List<AiJobRecord> = dao.versions(rootForAsset(assetId))
    suspend fun setFinalVersion(id: String) = withContext(Dispatchers.IO) {
        val job = findJob(id)
        if (job.status != "SUCCEEDED" || job.outputAssetId.isEmpty()) throw AiFailure("VERSION_REQUIRED")
        database.withTransaction {
            dao.versions(job.versionRootId.ifEmpty { job.sourceAssetId }).forEach { dao.markFinal(it.jobId, it.jobId == id) }
        }
    }
    suspend fun setFavorite(assetId: String, favorite: Boolean) {
        if (dao.findByOutput(assetId) == null) throw AiFailure("VERSION_REQUIRED")
        assets.setFavorite(assetId, favorite)
    }

    suspend fun schedulePending() = withContext(Dispatchers.IO) {
        stateGate.withLock {
            dao.running().filter { it.jobId !in activeJobs }.forEach { reconcile(it) }
        }
        dao.pending().forEach { schedule(it.jobId) }
    }
    private suspend fun enqueue(job: AiJobRecord): String {
        dao.insert(job)
        schedule(job.jobId)
        return job.jobId
    }
    private fun schedule(id: String) {
        val work = OneTimeWorkRequestBuilder<AiWorkflowWorker>().setInputData(workDataOf("jobId" to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniqueWork("ai-$id", ExistingWorkPolicy.KEEP, work)
    }
    internal suspend fun execute(id: String): Boolean = withContext(Dispatchers.IO) {
        var owned = false
        try {
        val job = stateGate.withLock {
            if (id in activeJobs) return@withContext false
            val old = dao.find(id) ?: return@withContext false
            if (old.status == "RUNNING") { reconcile(old); return@withContext dao.find(id)?.status == "SUCCEEDED" }
            if (old.status != "PENDING") return@withContext old.status == "SUCCEEDED"
            if (dao.claim(id, System.currentTimeMillis()) != 1) return@withContext false
            activeJobs.add(id)
            owned = true
            old.copy(status = "RUNNING")
        }
            val (service, model) = checkedModel(AiModelSelection(job.serviceId, job.modelId), capability(job))
            if (service.revision != job.serviceRevision || service.type.name != job.providerType) throw AiFailure("CONFIG_CHANGED")

            val params = parameters(job)
            checkParameters(service, params)
            val ids = inputs(job)
            validateInputs(ids)
            val expected = JSONObject(job.inputHashesJson)
            val images = ids.map { assetId ->
                currentCoroutineContext().ensureActive()
                val image = api.readImage(originalFile(assetId))
                if (hash(image.bytes) != expected.optString(assetId)) throw AiFailure("INPUT_CHANGED")
                image
            }
            val key = services.keyFor(service)
            currentCoroutineContext().ensureActive()
            if (dao.find(id)?.status != "RUNNING") return@withContext false
            when (job.kind) {
                "ANALYZE" -> {
                    val analysis = api.analyze(service, key, model.id, images, AiApiClient.ANALYSIS_INSTRUCTION +
                        "\nReference scopes by asset ID: ${job.referenceScopes}\nReference order: ${job.referenceIdsJson}\nUser instructions: ${job.instruction}")
                    stateGate.withLock { dao.finishSuccess(id, analysis.text, analysis.prompt, "", System.currentTimeMillis()) }
                }
                "PROMPT" -> {
                    val prompt = api.text(service, key, model.id, images, "Write a complete image-creation/editing prompt, without calling any image API. Return only the prompt.\nAnalysis: ${job.analysisText}\nInstructions: ${job.instruction}")
                    checkPrompt(prompt)
                    stateGate.withLock { dao.finishSuccess(id, job.analysisText, prompt, "", System.currentTimeMillis()) }
                }
                "EDIT", "GENERATE" -> {
                    val image = if (job.kind == "EDIT") api.edit(service, key, model.id, images, job.prompt, params)
                        else api.generate(service, key, model.id, job.prompt, images, params)
                    // A result already returned can be saved locally, without another provider request.
                    withContext(NonCancellable) { stateGate.withLock {
                        if (dao.find(id)?.status == "RUNNING") {
                            try { saveImage(job, image) }
                            catch (error: Exception) { throw if (error is AiFailure) error else AiFailure("SAVE_FAILED") }
                        }
                    } }
                }
                else -> throw AiFailure("TASK_KIND")
            }
            dao.find(id)?.status == "SUCCEEDED"
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { stateGate.withLock { if (owned) dao.finishFailure(id, "CANCELLED", "CANCELLED", System.currentTimeMillis()) } }
            throw cancelled
        } catch (error: Exception) {
            stateGate.withLock { if (owned) dao.finishFailure(id, "FAILED", (error as? AiFailure)?.code ?: "OPERATION_FAILED", System.currentTimeMillis()) }
            false
        } finally { withContext(NonCancellable) { stateGate.withLock { if (owned) activeJobs.remove(id) } } }
    }
    private suspend fun reconcile(job: AiJobRecord) {
        val saved = File(context.filesDir, "ai-works/${job.jobId}").listFiles()?.singleOrNull { it.name.startsWith("result.") && it.isFile }
        try {
            if (job.kind in setOf("EDIT", "GENERATE") && saved != null) finishImage(job, saved)
            else dao.finishFailure(job.jobId, "FAILED", "INTERRUPTED", System.currentTimeMillis())
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { dao.finishFailure(job.jobId, "FAILED", "SAVE_FAILED", System.currentTimeMillis()) }
    }
    private suspend fun saveImage(job: AiJobRecord, image: AiImage) {
        val directory = File(context.filesDir, "ai-works/${job.jobId}")
        if (!directory.isDirectory && !directory.mkdirs()) throw AiFailure("SAVE_FAILED")
        val ext = when (image.mime) { "image/jpeg" -> "jpg"; "image/webp" -> "webp"; else -> "png" }
        val target = File(directory, "result.$ext")
        val temporary = File(directory, "download.part")
        FileOutputStream(temporary).use { it.write(image.bytes); it.flush(); it.fd.sync() }
        if (target.exists() || !temporary.renameTo(target)) throw AiFailure("SAVE_FAILED")
        finishImage(job, target)
    }
    private suspend fun finishImage(job: AiJobRecord, file: File) {
        if (file.length() !in 1..30L * 1024 * 1024) throw AiFailure("INVALID_IMAGE_RESULT")
        val checked = api.readImage(file, 30L * 1024 * 1024)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(checked.bytes, 0, checked.bytes.size, bounds)
        val digest = hash(checked.bytes)
        val assetId = "ai-${job.jobId}"
        val relation = if (job.kind == "GENERATE") "AI_GENERATE" else "AI_EDIT"
        val projectIds = assets.observeProjectRefs().first().filter { it.assetId == job.sourceAssetId || it.assetId == job.parentAssetId }.map { it.projectId }.distinct()
        database.withTransaction {
            if (dao.find(job.jobId)?.status != "RUNNING") return@withTransaction
            assets.registerAsset(MediaAssetRecord(assetId, "PixGo-AI-${job.createdAt}.${file.extension}", "IMAGE", checked.mime,
                file.length(), bounds.outWidth, bounds.outHeight, sourceType = relation, sourceReference = job.sourceAssetId.ifEmpty { null },
                contentHash = digest, processingState = if (job.kind == "EDIT") "EDITED" else "GENERATED"),
                MediaAssetFileRecord(assetId = assetId, filePath = file.absolutePath, mimeType = checked.mime, byteSize = file.length(),
                    width = bounds.outWidth, height = bounds.outHeight, contentHash = digest), null)
            if (job.sourceAssetId.isNotEmpty()) assets.insertRelation(AssetRelationRecord(job.sourceAssetId, assetId, relation))
            if (job.parentAssetId.isNotEmpty() && job.parentAssetId != job.sourceAssetId) assets.insertRelation(AssetRelationRecord(job.parentAssetId, assetId, "AI_VERSION"))
            references(job).forEach { assets.insertRelation(AssetRelationRecord(it, assetId, "AI_REFERENCE")) }
            projectIds.forEach { assets.insertProjectRef(AssetProjectRefRecord(assetId, it)) }
            dao.finishSuccess(job.jobId, job.analysisText, job.prompt, assetId, System.currentTimeMillis())
        }
    }
    private suspend fun rootForAsset(assetId: String): String = dao.findByOutput(assetId)?.let { it.versionRootId.ifEmpty { it.sourceAssetId.ifEmpty { it.jobId } } } ?: assetId
    private suspend fun checkedModel(selection: AiModelSelection, capability: AiCapability): Pair<AiServiceConfig, AiModelConfig> {
        val pair = services.resolve(services.current(), selection)
        val type = if (capability in setOf(AiCapability.VISION, AiCapability.TEXT, AiCapability.STREAM)) AiModelType.TEXT else AiModelType.IMAGE
        if (pair.second.modelType != type) throw AiFailure("MODEL_REQUIRED")
        return pair
    }
    private fun capability(job: AiJobRecord): AiCapability = when (job.kind) {
        "ANALYZE" -> AiCapability.VISION
        "EDIT" -> AiCapability.EDIT
        "GENERATE" -> AiCapability.GENERATE
        "PROMPT" -> AiCapability.TEXT
        else -> throw AiFailure("TASK_KIND")
    }
    private fun checkParameters(service: AiServiceConfig, params: AiImageParameters) {
        params.validate()
        if (!adapter(service).imageParameters.containsAll(params.fields())) throw AiFailure("UNSUPPORTED_PARAMETERS")
    }
    private fun parameters(job: AiJobRecord): AiImageParameters = runCatching { json.decodeFromString<AiImageParameters>(job.parametersJson) }.getOrNull() ?: throw AiFailure("INVALID_PARAMETERS")
    private fun validateReferences(source: String, refs: List<String>): List<String> {
        if (refs.size > 5 || refs.distinct().size != refs.size || source in refs || refs.any(String::isBlank)) throw AiFailure("REFERENCE_LIMIT")
        return refs
    }
    private suspend fun validateInputs(ids: List<String>) {
        var total = 0L
        ids.forEach { id ->
            val asset = assets.findAsset(id) ?: throw AiFailure("ASSET_MISSING")
            if (asset.mimeType !in setOf("image/jpeg", "image/png", "image/webp")) throw AiFailure("IMAGE_FORMAT")
            val length = originalFile(id).length()
            total += length
            if (length !in 1..20L * 1024 * 1024 || total > 30L * 1024 * 1024) throw AiFailure("IMAGE_SIZE")
        }
    }
    private suspend fun originalFile(id: String): File = assets.findFiles(id).firstOrNull { it.role == "ORIGINAL" && File(it.filePath).isFile }?.let { File(it.filePath) } ?: throw AiFailure("ASSET_MISSING")
    private suspend fun inputHashes(ids: List<String>): String {
        val values = JSONObject()
        ids.forEach { values.put(it, hash(api.readImage(originalFile(it)).bytes)) }
        return values.toString()
    }
    private fun inputs(job: AiJobRecord) = (job.sourceAssetId.takeIf(String::isNotEmpty)?.let(::listOf).orEmpty() + references(job))
    private fun references(job: AiJobRecord): List<String> {
        val array = JSONArray(job.referenceIdsJson)
        return (0 until array.length()).map { array.getString(it) }
    }
    private fun checkPrompt(prompt: String) { if (prompt.isBlank() || prompt.length > 32000) throw AiFailure("PROMPT_REQUIRED") }
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun newId() = UUID.randomUUID().toString()
}
