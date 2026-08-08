package com.pixgo.app.core.transfer

import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class FtpImportResult(
    val success: Boolean,
    val finalizedFile: File? = null,
    val message: String? = null
)

@Singleton
class FtpImportCoordinator @Inject constructor(
    private val transferImportFinalizer: TransferImportFinalizer,
    private val transferTaskRepository: TransferTaskRepository,
    private val appLogger: AppLogger
) {
    private val sessionLock = Any()
    private val activeSources = mutableSetOf<String>()
    private val processedSnapshots = mutableMapOf<String, String>()

    suspend fun finalizeUploadedFile(
        localFile: File,
        remotePath: String,
        sourceCameraAddress: String = "",
        language: AppLanguage = AppLanguage.CHINESE
    ): FtpImportResult {
        val normalizedSourcePath = buildSourcePath(remotePath, localFile)

        if (!localFile.exists() || !localFile.isFile) {
            val message = "${AppStrings.resolve(language, AppStringKey.FTP_IMPORT_UPLOAD_COMPLETED_BUT_FILE_MISSING)}: ${localFile.absolutePath}"
            appLogger.warning("FtpImportCoordinator", message)
            return FtpImportResult(success = false, message = message)
        }

        if (localFile.extension.lowercase() !in FtpServer.supportedExtensions || FtpServer.isTransientUploadFile(localFile.name)) {
            appLogger.debug(
                "FtpImportCoordinator",
                "Skipping unsupported FTP upload ${localFile.absolutePath}"
            )
            return FtpImportResult(success = false, message = "Ignored temporary or unsupported FTP file: ${localFile.name}")
        }

        val snapshot = buildSnapshot(localFile)
        val shouldProcess = synchronized(sessionLock) {
            if (processedSnapshots[normalizedSourcePath] == snapshot || activeSources.contains(normalizedSourcePath)) {
                false
            } else {
                activeSources.add(normalizedSourcePath)
                true
            }
        }

        if (!shouldProcess) {
            appLogger.debug(
                "FtpImportCoordinator",
                "Skipping duplicate FTP finalization for $normalizedSourcePath"
            )
            return FtpImportResult(success = true, finalizedFile = localFile)
        }

        return try {
            val historyTaskId = buildHistoryTaskId()
            transferTaskRepository.createTask(
                taskId = historyTaskId,
                taskLabel = localFile.name,
                filePaths = listOf(normalizedSourcePath),
                destinationPaths = listOf(localFile.absolutePath),
                fileSizes = listOf(localFile.length()),
                sourceConnectionType = ConnectionType.FTP.toStorageValue(),
                sourceCameraAddress = sourceCameraAddress,
                totalFiles = 1,
                totalBytes = localFile.length(),
                recoverable = false
            )

            val contentHash = runCatching { FileChecksum.computeFileHash(localFile) }.getOrDefault("")
            val result = transferImportFinalizer.finalizeTransfer(
                listOf(
                    CompletedTransferFile(
                        sourcePath = normalizedSourcePath,
                        localPath = localFile.absolutePath,
                        sourceSize = localFile.length(),
                        sourceConnectionType = ConnectionType.FTP.toStorageValue(),
                        sourceCameraAddress = sourceCameraAddress,
                        contentHash = contentHash
                    )
                )
            )

            if (result.success) {
                synchronized(sessionLock) {
                    processedSnapshots[normalizedSourcePath] = snapshot
                    if (processedSnapshots.size > 1000) {
                        processedSnapshots.keys.take(500).forEach { processedSnapshots.remove(it) }
                    }
                }
            }

            val finalizedLocalFile = result.finalizedFiles
                .firstOrNull()
                ?.let { File(it.localPath) }
                ?: localFile

            result.warningMessage?.let { warning ->
                appLogger.warning("FtpImportCoordinator", warning)
            }

            appLogger.info(
                "FtpImportCoordinator",
                "Finalized FTP upload $normalizedSourcePath -> ${finalizedLocalFile.absolutePath}"
            )

            if (result.success) {
                val finalizedPaths = result.finalizedFiles
                    .map { it.localPath }
                    .filter { it.isNotBlank() }
                if (finalizedPaths.isNotEmpty()) {
                    transferTaskRepository.updateDestinationPaths(historyTaskId, finalizedPaths)
                }
                val finalizedLength = finalizedLocalFile.takeIf(File::exists)?.length() ?: localFile.length()
                transferTaskRepository.markCompleted(
                    historyTaskId,
                    TransferUiState(
                        progress = 100,
                        currentFile = finalizedLocalFile.name,
                        totalFiles = 1,
                        completedFiles = 1,
                        transferredBytes = finalizedLength,
                        totalBytes = finalizedLength,
                        status = TransferStatus.Completed
                    )
                )
            } else {
                val errorMessage = result.warningMessage ?: AppStrings.resolve(language, AppStringKey.FTP_IMPORT_FINALIZATION_FAILED)
                transferTaskRepository.markFailed(
                    historyTaskId,
                    TransferUiState(
                        progress = 0,
                        currentFile = localFile.name,
                        totalFiles = 1,
                        completedFiles = 0,
                        transferredBytes = 0,
                        totalBytes = localFile.length(),
                        status = TransferStatus.Failed(errorMessage)
                    ),
                    errorMessage
                )
            }

            FtpImportResult(
                success = result.success,
                finalizedFile = finalizedLocalFile,
                message = result.warningMessage
            )
        } catch (error: Exception) {
            val message = "${AppStrings.resolve(language, AppStringKey.FTP_IMPORT_UPLOAD_FINALIZATION_FAILED)}: $normalizedSourcePath，${error.message}"
            appLogger.error("FtpImportCoordinator", message)
            FtpImportResult(success = false, message = message)
        } finally {
            synchronized(sessionLock) {
                activeSources.remove(normalizedSourcePath)
            }
        }
    }

    fun resetSession() {
        synchronized(sessionLock) {
            processedSnapshots.clear()
            activeSources.clear()
        }
    }

    private fun buildSourcePath(remotePath: String, localFile: File): String {
        val normalizedRemotePath = remotePath
            .trim()
            .replace('\\', '/')
            .trimStart('/')
            .ifBlank { localFile.name }
        return "ftp://$normalizedRemotePath"
    }

    private fun buildSnapshot(file: File): String {
        return "${file.absolutePath}:${file.length()}:${file.lastModified()}"
    }

    private fun buildHistoryTaskId(): String {
        return "ftp-${System.currentTimeMillis()}-${UUID.randomUUID()}"
    }
}
