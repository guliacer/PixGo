package com.pixgo.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.file.StorageInfo
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.QueuedTransferTask
import com.pixgo.app.core.transfer.TransferManager
import com.pixgo.app.core.transfer.TransferOrchestrator
import com.pixgo.app.core.transfer.TransferPriority
import com.pixgo.app.core.transfer.TransferQueue
import com.pixgo.app.core.transfer.TransferStatus
import com.pixgo.app.core.transfer.TransferUiState
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val transferManager: TransferManager,
    private val transferOrchestrator: TransferOrchestrator,
    private val transferQueue: TransferQueue,
    private val fileSaveHelper: FileSaveHelper,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger
) : ViewModel() {

    private val _currentLanguage = MutableStateFlow(AppLanguage.CHINESE)
    private val currentLanguage: AppLanguage get() = _currentLanguage.value

    private val _uiState = MutableStateFlow(TransferUiState())
    val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()

    val queueState: StateFlow<List<QueuedTransferTask>> = transferQueue.queueState
    val activeTask: StateFlow<QueuedTransferTask?> = transferQueue.activeTask

    private val _storageInfo = MutableStateFlow<StorageInfo?>(null)
    val storageInfo: StateFlow<StorageInfo?> = _storageInfo.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.language.collect { _currentLanguage.value = AppLanguage.fromCode(it) }
        }

        appLogger.info("TransferViewModel", "Initializing TransferViewModel")
        viewModelScope.launch {
            transferManager.uiState.collect { state ->
                _uiState.value = state
                if (state.storageInfo != null) {
                    _storageInfo.value = state.storageInfo
                }
                if (state.status is TransferStatus.Completed || state.status is TransferStatus.Failed) {
                    refreshStorageInfo()
                }
            }
        }
        viewModelScope.launch {
            refreshStorageInfo()
        }
    }

    fun startTransfer(files: List<CameraFile>, priority: TransferPriority = TransferPriority.NORMAL) {
        if (files.isEmpty()) return
        _uiState.value = TransferUiState(
            status = TransferStatus.Pending,
            totalFiles = files.size,
            totalBytes = files.sumOf { it.size.coerceAtLeast(0L) }
        )
        viewModelScope.launch {
            val result = transferOrchestrator.enqueueTransfer(files, priority)
            if (result.success && result.taskId.isNotBlank()) {
                appLogger.info(
                    "TransferViewModel",
                    "Transfer requested: ${result.taskId}, ${files.size} files, priority: $priority"
                )
                refreshStorageInfo()
            } else {
                val message = result.message ?: AppStrings.resolve(currentLanguage, AppStringKey.TRANSFER_VM_UNABLE_TO_START)
                _uiState.value = TransferUiState(
                    status = TransferStatus.Failed(message),
                    currentFile = "",
                    totalFiles = files.size,
                    completedFiles = 0,
                    transferredBytes = 0,
                    totalBytes = files.sumOf { it.size },
                    progress = 0
                )
                appLogger.warning("TransferViewModel", message)
            }
        }
    }

    fun moveTaskUp(taskId: String) {
        appLogger.info("TransferViewModel", "Moving task up: $taskId")
        transferQueue.moveUp(taskId)
    }

    fun moveTaskDown(taskId: String) {
        appLogger.info("TransferViewModel", "Moving task down: $taskId")
        transferQueue.moveDown(taskId)
    }

    fun removeTask(taskId: String) {
        appLogger.info("TransferViewModel", "Removing task: $taskId")
        transferQueue.remove(taskId)
    }

    fun cancelTransfer() {
        appLogger.info("TransferViewModel", "Cancelling active transfer")
        transferOrchestrator.cancelActiveTransfer()
    }

    fun pauseTransfer() {
        appLogger.info("TransferViewModel", "Pausing active transfer")
        transferOrchestrator.pauseActiveTransfer()
    }

    fun resumeTransfer() {
        appLogger.info("TransferViewModel", "Resuming active transfer")
        transferOrchestrator.resumeActiveTransfer()
    }

    fun retryTransfer() {
        appLogger.info("TransferViewModel", "Retrying transfer")
        val currentState = _uiState.value
        if (currentState.status is TransferStatus.Failed) {
            transferOrchestrator.resumeActiveTransfer()
        }
    }

    private suspend fun refreshStorageInfo() {
        runCatching {
            val directory = fileSaveHelper.getSaveDirectory()
            _storageInfo.value = StorageChecker.getStorageInfo(directory)
        }
    }
}
