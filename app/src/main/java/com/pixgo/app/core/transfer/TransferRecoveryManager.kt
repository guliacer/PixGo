package com.pixgo.app.core.transfer

import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.network.NetworkOptimizer
import com.pixgo.app.data.TransferTaskRecord
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferRecoveryManager @Inject constructor(
    private val resumeTransferManager: ResumeTransferManager,
    private val transferTaskRepository: TransferTaskRepository,
    private val transferSourceResolver: TransferSourceResolver,
    private val networkOptimizer: NetworkOptimizer,
    private val appLogger: AppLogger
) {
    private fun retryFailureMessage(language: AppLanguage): String {
        return AppStrings.resolve(language, AppStringKey.TRANSFER_RECOVERY_FAILED)
    }

    suspend fun retryTask(record: TransferTaskRecord, language: AppLanguage = AppLanguage.CHINESE): Boolean {
        val retryEligibility = resolveTransferRetryEligibility(record)
        if (!retryEligibility.available) {
            val message = retryEligibility.reason ?: retryFailureMessage(language)
            markRetryFailed(record, message)
            appLogger.warning("TransferRecoveryManager", "Cannot retry task ${record.taskId}: $message")
            return false
        }

        val sourceValidationError = validateRetrySource(record)
        if (sourceValidationError != null) {
            markRetryFailed(record, sourceValidationError)
            appLogger.warning(
                "TransferRecoveryManager",
                "Cannot retry task ${record.taskId}: $sourceValidationError"
            )
            return false
        }

        return try {
            transferTaskRepository.updateFromUiState(
                record.taskId,
                TransferUiState(
                    totalFiles = record.totalFiles,
                    completedFiles = record.completedFiles,
                    transferredBytes = record.transferredBytes,
                    totalBytes = record.totalBytes,
                    currentFile = record.currentFile,
                    status = TransferStatus.InProgress(0, record.currentFile)
                )
            )

            val success = runCatching {
                record.filePaths.indices.all { index ->
                    val sourcePath = record.filePaths[index]
                    val destinationPath = record.destinationPaths.getOrNull(index)
                    if (destinationPath.isNullOrBlank()) {
                        appLogger.warning(
                            "TransferRecoveryManager",
                            "Task ${record.taskId} is missing destination path for source $sourcePath"
                        )
                        return@all false
                    }

                    val fileSize = record.fileSizes.getOrNull(index) ?: 0L
                    retrySingleFile(
                        taskId = record.taskId,
                        sourcePath = sourcePath,
                        destinationPath = destinationPath,
                        fileSize = fileSize,
                        sourceConnectionType = record.sourceConnectionType,
                        sourceCameraAddress = record.sourceCameraAddress
                    )
                }
            }.getOrElse { error ->
                appLogger.error(
                    "TransferRecoveryManager",
                    "Retry task ${record.taskId} crashed: ${error.message}"
                )
                false
            }

            if (success) {
                transferTaskRepository.markCompleted(
                    record.taskId,
                    TransferUiState(
                        progress = 100,
                        totalFiles = record.totalFiles,
                        completedFiles = record.totalFiles,
                        transferredBytes = record.totalBytes.coerceAtLeast(record.transferredBytes),
                        totalBytes = record.totalBytes.coerceAtLeast(record.transferredBytes),
                        currentFile = record.currentFile,
                        status = TransferStatus.Completed
                    )
                )
            } else {
                markRetryFailed(record, retryFailureMessage(language))
            }
            success
        } finally {

        }
    }

    private suspend fun retrySingleFile(
        taskId: String,
        sourcePath: String,
        destinationPath: String,
        fileSize: Long,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Boolean {
        appLogger.info("TransferRecoveryManager", "Retrying $sourcePath -> $destinationPath")

        val destinationFile = File(destinationPath)
        if (destinationFile.exists() && destinationFile.isFile && fileSize > 0L && destinationFile.length() >= fileSize) {
            val contentHash = runCatching { FileChecksum.computeFileHash(destinationFile) }.getOrDefault("")
            if (contentHash.isNotBlank()) {
                appLogger.info("TransferRecoveryManager", "Destination file already complete with hash: ${contentHash.take(16)}... for $destinationPath")
                return true
            }
            if (destinationFile.length() == fileSize) {
                appLogger.info("TransferRecoveryManager", "Destination file size matches ($fileSize bytes), accepting without hash: $destinationPath")
                return true
            }
        }

        val succeeded = if (File(sourcePath).exists()) {
            resumeTransferManager.transferFileWithResume(
                taskId = taskId,
                sourcePath = sourcePath,
                destinationPath = destinationPath
            )
        } else {
            resumeTransferManager.transferRemoteStreamWithResume(
                taskId = taskId,
                sourcePath = sourcePath,
                destinationPath = destinationPath,
                totalBytes = fileSize,
                inputStreamProvider = {
                    transferSourceResolver.openInputStream(
                        sourcePath = sourcePath,
                        sourceConnectionType = sourceConnectionType,
                        sourceCameraAddress = sourceCameraAddress
                    )
                }
            )
        }

        if (!succeeded) {
            appLogger.warning(
                "TransferRecoveryManager",
                "Retry failed for $sourcePath -> $destinationPath"
            )
        }
        return succeeded
    }

    private suspend fun validateRetrySource(record: TransferTaskRecord): String? {
        val currentSourceContext = transferSourceResolver.currentSourceContext()
        val availability = validateQueuedTransferSourceAvailability(
            filePaths = record.filePaths,
            requiredSourceConnectionType = record.sourceConnectionType,
            requiredSourceCameraAddress = record.sourceCameraAddress,
            currentSourceConnectionType = currentSourceContext.connectionTypeLabel,
            currentSourceCameraAddress = currentSourceContext.sourceCameraAddress
        )
        return availability.errorMessage?.takeIf { !availability.available }
    }

    private suspend fun markRetryFailed(record: TransferTaskRecord, message: String) {
        transferTaskRepository.markFailed(
            record.taskId,
            TransferUiState(
                totalFiles = record.totalFiles,
                completedFiles = record.completedFiles,
                transferredBytes = record.transferredBytes,
                totalBytes = record.totalBytes,
                currentFile = record.currentFile,
                status = TransferStatus.Failed(message)
            ),
            message
        )
    }
}
