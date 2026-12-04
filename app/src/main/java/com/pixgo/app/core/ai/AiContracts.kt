package com.pixgo.app.core.ai

import kotlinx.serialization.Serializable

@Serializable
enum class AiProviderType { OPENAI, OPENAI_COMPATIBLE, ANTHROPIC, GEMINI, CUSTOM_OPENAI }
@Serializable
enum class AiCapability { VISION, EDIT, MULTI_IMAGE_EDIT, TEXT, STREAM, GENERATE, REFERENCE_GENERATE, PARAMETERS, EDIT_PARAMETERS, GENERATE_PARAMETERS, TASK_QUERY }
@Serializable
enum class AiProof { UNVERIFIED, VERIFIED, FAILED, UNSUPPORTED }
@Serializable
enum class AiModelUse { ANALYSIS, RETOUCH_PROMPT, GENERATION_PROMPT, EDIT, GENERATE }
@Serializable
enum class AiModelType { TEXT, IMAGE }

val AiModelUse.modelType: AiModelType get() = when (this) {
    AiModelUse.EDIT, AiModelUse.GENERATE -> AiModelType.IMAGE
    else -> AiModelType.TEXT
}

@Serializable
data class AiModelConfig(
    val id: String,
    val enabled: Boolean = true,
    val proofs: Map<AiCapability, AiProof> = emptyMap(),
    val checkedAt: Map<AiCapability, Long> = emptyMap(),
    val displayName: String = id,
    val proofDetails: Map<AiCapability, String> = emptyMap(),
    val verifiedParameters: Set<String> = emptySet(),
    val verifiedEditParameters: Set<String> = emptySet(),
    val type: AiModelType? = null
) {
    // Older preferences have no type; keep them usable without a network probe.
    val modelType: AiModelType get() = type ?: if (
        proofs.any { (capability, proof) -> capability in setOf(AiCapability.EDIT, AiCapability.GENERATE, AiCapability.REFERENCE_GENERATE) && proof == AiProof.VERIFIED } ||
        Regex("image|dall[-_]?e|flux|stable[-_]?diffusion|imagen|midjourney", RegexOption.IGNORE_CASE).containsMatchIn(id)
    ) AiModelType.IMAGE else AiModelType.TEXT
}

/** Paths are relative to the configured base URL; never accept another origin. */
@Serializable
data class AiRoutes(
    val models: String = "/models",
    val chat: String = "/chat/completions",
    val edits: String = "/images/edits",
    val generations: String = "/images/generations"
)

@Serializable
data class AiServiceConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val encryptedKey: String,
    val enabled: Boolean = true,
    val revision: Long = 1,
    val models: List<AiModelConfig> = emptyList(),
    val type: AiProviderType = AiProviderType.OPENAI_COMPATIBLE,
    val routes: AiRoutes = AiRoutes()
)
@Serializable
data class AiModelSelection(val serviceId: String, val modelId: String)
@Serializable
data class AiConfiguration(
    val services: List<AiServiceConfig> = emptyList(),
    val analysis: AiModelSelection? = null,
    val edit: AiModelSelection? = null,
    val defaults: Map<AiModelUse, AiModelSelection> = emptyMap()
) {
    fun defaultFor(use: AiModelUse): AiModelSelection? {
        val type = use.modelType
        val candidates = if (type == AiModelType.TEXT)
            listOf(defaults[AiModelUse.ANALYSIS], analysis, defaults[AiModelUse.RETOUCH_PROMPT], defaults[AiModelUse.GENERATION_PROMPT])
        else listOf(defaults[AiModelUse.GENERATE], defaults[AiModelUse.EDIT], edit)
        fun available(selection: AiModelSelection): Boolean = services.any { service ->
            service.id == selection.serviceId && service.enabled && service.models.any { it.id == selection.modelId && it.enabled && it.modelType == type }
        }
        return candidates.filterNotNull().firstOrNull(::available) ?: services.filter { it.enabled }.firstNotNullOfOrNull { service ->
            service.models.firstOrNull { it.enabled && it.modelType == type }?.let { AiModelSelection(service.id, it.id) }
        }
    }
}

@Serializable
data class AiImageParameters(
    val size: String? = null,
    val quality: String? = null,
    val outputFormat: String? = null,
    val background: String? = null,
    val aspectRatio: String? = null,
    val negativePrompt: String? = null,
    val seed: Long? = null
) {
    fun fields(): Set<String> = buildSet {
        if (this@AiImageParameters.size != null) add("size")
        if (quality != null) add("quality")
        if (outputFormat != null) add("output_format")
        if (background != null) add("background")
        if (aspectRatio != null) add("aspectRatio")
        if (negativePrompt != null) add("negative_prompt")
        if (seed != null) add("seed")
    }
    fun validate() {
        if (size != null && size !in setOf("auto", "1024x1024", "1536x1024", "1024x1536", "256x256", "512x512", "1792x1024", "1024x1792", "1K", "2K", "4K")) throw AiFailure("INVALID_PARAMETERS")
        if (quality != null && quality !in setOf("auto", "low", "medium", "high", "standard", "hd")) throw AiFailure("INVALID_PARAMETERS")
        if (outputFormat != null && outputFormat !in setOf("png", "jpeg", "webp")) throw AiFailure("INVALID_PARAMETERS")
        if (background != null && background !in setOf("auto", "opaque", "transparent")) throw AiFailure("INVALID_PARAMETERS")
        if (aspectRatio != null && aspectRatio !in setOf("1:1", "2:3", "3:2", "3:4", "4:3", "4:5", "5:4", "9:16", "16:9", "21:9")) throw AiFailure("INVALID_PARAMETERS")
        if (negativePrompt != null && (negativePrompt.isBlank() || negativePrompt.length > 8000)) throw AiFailure("INVALID_PARAMETERS")
        if (seed != null && seed !in 0..4294967295L) throw AiFailure("INVALID_PARAMETERS")
    }
}

class AiFailure(val code: String) : Exception(code)
internal data class AiImage(val bytes: ByteArray, val name: String, val mime: String)
internal data class AiAnalysis(val text: String, val prompt: String)
data class AiConnectionResult(val reachable: Boolean, val modelCount: Int)
data class AiCapabilityResult(val state: AiProof, val summary: String)
