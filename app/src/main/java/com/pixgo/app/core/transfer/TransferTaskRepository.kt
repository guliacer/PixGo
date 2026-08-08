package com.pixgo.app.core.transfer

import com.pixgo.app.data.TransferTaskDao
import com.pixgo.app.data.TransferTaskRecord
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class TransferTaskRepository @Inject constructor(
    private val transferTaskDao: TransferTaskDao
) {
    fun observeHistory(): Flow<List<TransferTaskRecord>> = transferTaskDao.observeAll()

    suspend fun getHistorySnapshot(): List<TransferTaskRecord> = transferTaskDao.getAll()

    suspend fun createTask(
        taskId: String,
        taskLabel: String,
        filePaths: List<String>,
        destinationPaths: List<String>,
        fileSizes: List<Long>,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        totalFiles: Int,
        totalBytes: Long,
        recoverable: Boolean
    ) {
        transferTaskDao.insert(
            TransferTaskRecord(
                taskId = taskId,
                taskLabel = taskLabel,
                filePaths = filePaths,
                destinationPaths = destinationPaths,
                fileSizes = fileSizes,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress,
                totalFiles = totalFiles,
                totalBytes = totalBytes,
                status = "pending",
                recoverable = recoverable
            )
        )
    }

    suspend fun findById(taskId: String): TransferTaskRecord? = transferTaskDao.findById(taskId)

    suspend fun updateDestinationPaths(taskId: String, destinationPaths: List<String>) {
        transferTaskDao.updateDestinationPaths(taskId, destinationPaths)
    }

    suspend fun updateFromUiState(taskId: String, uiState: TransferUiState) {
        transferTaskDao.updateSnapshot(
            taskId = taskId,
            completedFiles = uiState.completedFiles,
            transferredBytes = uiState.transferredBytes,
            currentFile = uiState.currentFile,
            status = uiState.status.toDbStatus(),
            lastError = (uiState.status as? TransferStatus.Failed)?.error
        )
    }

    suspend fun markCompleted(taskId: String, uiState: TransferUiState) {
        transferTaskDao.updateSnapshot(
            taskId = taskId,
            completedFiles = uiState.totalFiles.coerceAtLeast(uiState.completedFiles),
            transferredBytes = uiState.totalBytes.coerceAtLeast(uiState.transferredBytes),
            currentFile = uiState.currentFile,
            status = "completed",
            lastError = null
        )
    }

    suspend fun markFailed(taskId: String, uiState: TransferUiState, errorMessage: String?) {
        transferTaskDao.updateSnapshot(
            taskId = taskId,
            completedFiles = uiState.completedFiles,
            transferredBytes = uiState.transferredBytes,
            currentFile = uiState.currentFile,
            status = "failed",
            lastError = errorMessage
        )
    }

    suspend fun markPaused(taskId: String, uiState: TransferUiState) {
        transferTaskDao.updateSnapshot(
            taskId = taskId,
            completedFiles = uiState.completedFiles,
            transferredBytes = uiState.transferredBytes,
            currentFile = uiState.currentFile,
            status = "paused",
            lastError = null
        )
    }

    suspend fun getRecoverableTasks(): List<TransferTaskRecord> {
        return transferTaskDao.getRecoverableTasks()
    }

    suspend fun clearAllHistory(): Int = transferTaskDao.deleteAll()

    suspend fun seedCompletedHistoryEntry(
        taskId: String,
        taskLabel: String,
        destinationPath: String,
        fileSize: Long,
        completedAt: Long,
        sourceConnectionType: String = "saved_media"
    ) {
        transferTaskDao.insert(
            TransferTaskRecord(
                taskId = taskId,
                taskLabel = taskLabel,
                filePaths = listOf(destinationPath),
                destinationPaths = listOf(destinationPath),
                fileSizes = listOf(fileSize),
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = "",
                totalFiles = 1,
                completedFiles = 1,
                totalBytes = fileSize,
                transferredBytes = fileSize,
                currentFile = taskLabel,
                lastError = null,
                status = "completed",
                recoverable = false,
                createdAt = completedAt,
                updatedAt = completedAt
            )
        )
    }

    private fun TransferStatus.toDbStatus(): String {
        return when (this) {
            TransferStatus.Pending -> "pending"
            TransferStatus.Completed -> "completed"
            is TransferStatus.InProgress -> "in_progress"
            is TransferStatus.Failed -> "failed"
            is TransferStatus.Paused -> "paused"
        }
    }
}
