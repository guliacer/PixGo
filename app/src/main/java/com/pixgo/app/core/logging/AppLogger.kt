package com.pixgo.app.core.logging

import com.pixgo.app.core.connection.CameraCapability
import com.pixgo.app.core.connection.ConnectionFailure
import com.pixgo.app.core.data.ConnectionLogRepository
import com.pixgo.app.data.ConnectionLog
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Singleton
class AppLogger @Inject constructor(
    private val logManager: LogManager,
    private val connectionLogRepository: ConnectionLogRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun debug(tag: String, message: String) = logManager.debug(tag, message)
    fun info(tag: String, message: String) = logManager.info(tag, message)
    fun warning(tag: String, message: String) = logManager.warning(tag, message)
    fun error(tag: String, message: String) = logManager.error(tag, message)
    fun critical(tag: String, message: String) = logManager.critical(tag, message)

    fun getLogContent(): String = logManager.getLogContent()

    fun getLogFilePaths(): List<String> = logManager.getLogFilePaths()

    fun clearLogs() {
        logManager.clearLogs()
        scope.launch {
            connectionLogRepository.deleteAll()
        }
    }

    fun logConnectionStage(
        stage: String,
        level: LogManager.LogLevel,
        message: String,
        failure: ConnectionFailure? = null,
        capability: CameraCapability? = null,
        input: String? = null,
        output: String? = null,
        durationMs: Long? = null,
        result: String? = null
    ) {
        logManager.log(level, stage, message)
        scope.launch {
            connectionLogRepository.insert(
                ConnectionLog(
                    stage = stage,
                    level = level.name,
                    cameraName = failure?.cameraName ?: capability?.model.orEmpty(),
                    brand = failure?.brandType?.name ?: capability?.brandType?.name.orEmpty(),
                    connectionType = failure?.connectionType?.javaClass?.simpleName.orEmpty(),
                    vendorId = failure?.vendorId,
                    firmwareVersion = capability?.firmwareVersion,
                    input = input,
                    output = output,
                    durationMs = durationMs,
                    result = result,
                    message = message
                )
            )
        }
    }
}
