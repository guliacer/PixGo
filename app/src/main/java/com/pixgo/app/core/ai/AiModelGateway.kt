package com.pixgo.app.core.ai

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn

/** Shared boundary for future Settings/Retouch/Generation ViewModels; no Android UI types. */
@Singleton
class AiModelGateway @Inject constructor(private val services: AiServiceRepository, private val api: AiApiClient) {
    suspend fun discover(serviceId: String): List<String> {
        val service = service(serviceId)
        return api.discover(service, services.keyFor(service))
    }
    suspend fun testConnection(serviceId: String): AiConnectionResult {
        val service = service(serviceId)
        return api.testConnection(service, services.keyFor(service))
    }
    suspend fun verify(selection: AiModelSelection, capability: AiCapability,
        parameters: AiImageParameters = AiImageParameters()): AiCapabilityResult {
        val (service, model) = services.resolve(services.current(), selection)
        try {
            val proof = api.verify(service, services.keyFor(service), model.id, capability, parameters)
            services.recordProof(selection, service.revision, capability, proof.state, proof.summary, parameters.fields())
            return proof
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            val code = (error as? AiFailure)?.code ?: "OPERATION_FAILED"
            services.recordProof(selection, service.revision, capability, if (code == "UNSUPPORTED") AiProof.UNSUPPORTED else AiProof.FAILED, code)
            throw AiFailure(code)
        }
    }
    suspend fun verifyParameters(selection: AiModelSelection, use: AiModelUse, parameters: AiImageParameters): AiCapabilityResult {
        val capability = when (use) {
            AiModelUse.EDIT -> AiCapability.EDIT_PARAMETERS
            AiModelUse.GENERATE -> AiCapability.GENERATE_PARAMETERS
            else -> throw AiFailure("INVALID_PARAMETERS")
        }
        return verify(selection, capability, parameters)
    }
    /** Low-level live text stream. Persist a prompt task separately when a saved version is needed. */
    fun streamText(selection: AiModelSelection, instruction: String): Flow<String> = channelFlow {
        val (service, model) = services.resolve(services.current(), selection)
        if (model.modelType != AiModelType.TEXT) throw AiFailure("MODEL_REQUIRED")
        api.text(service, services.keyFor(service), model.id, emptyList(), instruction) { delta ->
            if (!trySend(delta).isSuccess) throw AiFailure("STREAM_CONSUMER_SLOW")
        }
    }.flowOn(Dispatchers.IO)
    private suspend fun service(id: String) = services.current().services.firstOrNull { it.id == id && it.enabled } ?: throw AiFailure("SERVICE_REQUIRED")
}
