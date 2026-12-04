package com.pixgo.app.core.transfer

import android.content.Context
import com.pixgo.app.R
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toConnectionTypeOrNull
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.network.NetworkOptimizer
import com.pixgo.app.core.transfer.incremental.IncrementalImportManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class TransferOrchestrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transferManager: TransferManager,
    private val transferQueue: TransferQueue,
    private val foregroundMonitor: TransferForegroundMonitor,
    private val transferHeartbeatScheduler: TransferHeartbeatScheduler,
    private val transferTaskRepository: TransferTaskRepository,
    private val fileSaveHelper: FileSaveHelper,
    private val transferSourceResolver: TransferSourceResolver,
    private val transferImportFinalizer: TransferImportFinalizer,
    private val incrementalImportManager: IncrementalImportManager,
    private val settingsRepository: SettingsRepository,
    private val networkOptimizer: NetworkOptimizer,
    private val appLogger: AppLogger
) {
    data class EnqueueResult(
        val taskId: String = "",
        val success: Boolean,
        val message: String? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processMutex = Mutex()

    @Volatile
    private var activeProcessingTaskId: String? = null

    @Volatile
    private var pausedTask: QueuedTransferTask? = null

    private val hasRestoredPendingTasks = AtomicBoolean(false)

    init {
        scope.launch {
            runCatching { restorePendingTransfers() }.onFailure {
                appLogger.error("TransferOrchestrator", "Failed to restore pending transfers: ${it.message}")
            }
        }
        scope.launch {
            transferManager.uiState.collectLatest { state ->
                activeProcessingTaskId?.let { taskId ->
                    transferQueue.updateTaskProgress(taskId, state.progress, state.status)
                    runCatching { transferTaskRepository.updateFromUiState(taskId, state) }.onFailure { error ->
                        if (error is CancellationException) {
                            throw error
                        }
                        appLogger.warning("TransferOrchestrator", "Failed to update task UI state: ${error.message}")
                    }
                }
            }
        }
    }

    suspend fun enqueueTransfer(
        files: List<CameraFile>,
        priority: TransferPriority = TransferPriority.NORMAL
    ): EnqueueResult {
        if (files.isEmpty()) {
            return EnqueueResult(success = false, message = context.getString(R.string.transfer_error_no_files))
        }
        val retainedPaths = transferTaskRepository.getHistorySnapshot()
            .flatMap { it.destinationPaths }.toSet()
        FileSaveHelper.cleanupStagingDirectory(context, retainedPaths = retainedPaths)

        val autoIncrementalEnabled = settingsRepository.autoIncremental.first()
        val currentSourceContext = transferSourceResolver.currentSourceContext()

        val incrementalFiles = if (autoIncrementalEnabled) {
            incrementalImportManager.getNewFiles(files)
        } else {
            files
        }
        if (incrementalFiles.isEmpty()) {
            appLogger.info("TransferOrchestrator", "All selected files are already imported, skipped enqueue")
            return EnqueueResult(success = false, message = context.getString(R.string.transfer_error_already_imported))
        }

        val incrementalDestinationFileNames = transferSourceResolver.resolvePreferredDestinationFileNames(incrementalFiles)
        val pendingDestinationFiles = filterAlreadyDownloadedUsbFiles(
            files = incrementalFiles,
            preferredDestinationFileNames = incrementalDestinationFileNames
        )
        val queuedFiles = pendingDestinationFiles.map { it.file }
        val destinationFileNames = pendingDestinationFiles.map { it.preferredDestinationFileName }
        if (queuedFiles.isEmpty()) {
            appLogger.info("TransferOrchestrator", "All selected USB files already exist in the save directory, skipped enqueue")
            return EnqueueResult(success = false, message = context.getString(R.string.transfer_error_already_imported))
        }

        val taskId = "${System.currentTimeMillis()}-${(0..9999).random()}"
        val taskLabel = context.getString(R.string.transfer_batch_label)
        val autoSyncGalleryEnabled = runCatching { settingsRepository.autoSyncGallery.first() }.getOrDefault(false)
        val galleryEntries = mutableMapOf<Int, com.pixgo.app.core.file.GalleryPendingEntry>()
        val destinationPaths = mutableListOf<String>()
        queuedFiles.mapIndexed { index, file ->
            val preferredName = destinationFileNames.getOrNull(index).orEmpty().ifBlank { file.name }
            val uniqueName = fileSaveHelper.resolveUniqueDestinationFileName(preferredName)
            if (autoSyncGalleryEnabled) {
                val mimeType = fileSaveHelper.getMimeType(uniqueName)
                val entry = fileSaveHelper.preCreateGalleryEntry(uniqueName, mimeType, file.size)
                if (entry != null) {
                    galleryEntries[index] = entry
                }
            }
            destinationPaths.add(fileSaveHelper.buildTransferStagingFile(uniqueName).absolutePath)
        }
        val fileSizes = queuedFiles.map { it.size }
        val resolvedSourceMetadata = resolveQueuedTransferSourceMetadata(
            files = queuedFiles,
            fallbackSourceConnectionType = currentSourceContext.connectionTypeLabel,
            fallbackSourceCameraAddress = currentSourceContext.sourceCameraAddress
        )
        if (resolvedSourceMetadata.errorMessage != null) {
            appLogger.warning("TransferOrchestrator", resolvedSourceMetadata.errorMessage)
            return EnqueueResult(success = false, message = resolvedSourceMetadata.errorMessage)
        }

        val sourceConnectionType = resolvedSourceMetadata.sourceConnectionType
        val sourceCameraAddress = resolvedSourceMetadata.sourceCameraAddress
        val sourceAvailability = validateQueuedTransferSourceAvailability(
            filePaths = queuedFiles.map { it.path },
            requiredSourceConnectionType = sourceConnectionType,
            requiredSourceCameraAddress = sourceCameraAddress,
            currentSourceConnectionType = currentSourceContext.connectionTypeLabel,
            currentSourceCameraAddress = currentSourceContext.sourceCameraAddress
        )
        if (!sourceAvailability.available) {
            val message = sourceAvailability.errorMessage ?: context.getString(R.string.transfer_error_connect_camera)
            appLogger.warning("TransferOrchestrator", message)
            return EnqueueResult(success = false, message = message)
        }

        val requiredBytes = fileSizes.sumOf { it.coerceAtLeast(0L) }
        if (requiredBytes > 0) {
            val stagingDirectory = fileSaveHelper.buildTransferStagingFile("_check").parentFile
            val storageManager = context.getSystemService(android.os.storage.StorageManager::class.java)
            if (stagingDirectory != null && !StorageChecker.hasSufficientSpaceWithStorageManager(storageManager, stagingDirectory, requiredBytes)) {
                val allocatableBytes = StorageChecker.getAllocatableBytes(storageManager)
                val availableBytes = if (allocatableBytes >= 0) allocatableBytes else StorageChecker.getAvailableBytes(stagingDirectory)
                val message = context.getString(
                    R.string.transfer_error_storage_insufficient,
                    StorageChecker.formatBytes(requiredBytes),
                    StorageChecker.formatBytes(availableBytes)
                )
                appLogger.warning("TransferOrchestrator", message)
                return EnqueueResult(success = false, message = message)
            }
        }

        val queuedTask = QueuedTransferTask(
            id = taskId,
            files = queuedFiles.map { it.path },
            destinationPaths = destinationPaths,
            fileSizes = fileSizes,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            priority = priority,
            galleryEntries = galleryEntries
        )

        transferTaskRepository.createTask(
            taskId = taskId,
            taskLabel = taskLabel,
            filePaths = queuedTask.files,
            destinationPaths = destinationPaths,
            fileSizes = fileSizes,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            totalFiles = queuedFiles.size,
            totalBytes = fileSizes.sum(),
            recoverable = true
        )

        transferQueue.enqueue(queuedTask)
        appLogger.info("TransferOrchestrator", "Enqueued transfer $taskId with ${queuedFiles.size} files")
        ensureProcessing()
        return EnqueueResult(taskId = taskId, success = true)
    }

    fun cancelActiveTransfer(language: AppLanguage = AppLanguage.CHINESE) {
        activeProcessingTaskId?.let { taskId ->
            appLogger.info("TransferOrchestrator", "Cancelling active transfer: $taskId")
            transferManager.cancelTransfer(taskId, language)
            transferHeartbeatScheduler.cancel(taskId)
            val cancelledState = transferManager.uiState.value
            transferQueue.updateTaskProgress(taskId, cancelledState.progress, cancelledState.status)
            transferQueue.completeActiveTask()
            scope.launch {
                transferTaskRepository.markFailed(taskId, cancelledState, AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED))
            }
            activeProcessingTaskId = null
        }
    }

    fun pauseActiveTransfer() {
        activeProcessingTaskId?.let { taskId ->
            appLogger.info("TransferOrchestrator", "Pausing active transfer: $taskId")
            transferManager.pauseTransfer(taskId)
        }
    }

    fun resumeActiveTransfer() {
        val task = pausedTask
        if (task != null) {
            appLogger.info("TransferOrchestrator", "Resuming paused transfer: ${task.id}")
            pausedTask = null
            transferQueue.enqueue(task)
            ensureProcessing()
        } else {
            appLogger.info("TransferOrchestrator", "No paused transfer to resume")
        }
    }

    private fun ensureProcessing() {
        scope.launch {
            processMutex.withLock {
                try {
                    while (true) {
                        val queuedTask = transferQueue.dequeue() ?: break
                        val resolvedTask = resolveQueuedTask(queuedTask)
                        if (resolvedTask.files.isEmpty()) {
                            continue
                        }

                        val sourceAvailability = validateQueuedTransferSourceAvailability(
                            filePaths = resolvedTask.files,
                            requiredSourceConnectionType = resolvedTask.sourceConnectionType,
                            requiredSourceCameraAddress = resolvedTask.sourceCameraAddress,
                            currentSourceConnectionType = transferSourceResolver.currentSourceContext().connectionTypeLabel,
                            currentSourceCameraAddress = transferSourceResolver.currentSourceContext().sourceCameraAddress
                        )
                        if (!sourceAvailability.available) {
                            val message = sourceAvailability.errorMessage
                                ?: context.getString(R.string.transfer_error_queue_connect_camera)
                            val totalBytes = resolvedTask.fileSizes.sumOf { it.coerceAtLeast(0L) }
                            val failureState = TransferStatus.Failed(message)
                            transferManager.reportFailureState(
                                errorMessage = message,
                                totalFiles = resolvedTask.files.size,
                                totalBytes = totalBytes
                            )
                            transferQueue.updateTaskProgress(resolvedTask.id, 0, failureState)
                            transferTaskRepository.markFailed(
                                resolvedTask.id,
                                transferManager.uiState.value,
                                message
                            )
                            transferQueue.completeActiveTask()
                            appLogger.warning(
                                "TransferOrchestrator",
                                "Skipped queued transfer ${resolvedTask.id}: $message"
                            )
                            continue
                        }

                        activeProcessingTaskId = resolvedTask.id
                        val verifyIntegrity = runCatching {
                            settingsRepository.verifyTransferIntegrity.first()
                        }.getOrDefault(true)
                        transferManager.setVerifyIntegrity(verifyIntegrity)
                        foregroundMonitor.startTracking(
                            taskId = resolvedTask.id,
                            taskLabel = context.getString(R.string.transfer_batch_label)
                        )
                        transferHeartbeatScheduler.schedule(resolvedTask.id)
                        appLogger.info("TransferOrchestrator", "Processing task ${resolvedTask.id}")

                        val result = executeTask(resolvedTask)
                        val finalState = transferManager.uiState.value

                        transferQueue.updateTaskProgress(resolvedTask.id, finalState.progress, result)
                        transferHeartbeatScheduler.cancel(resolvedTask.id)
                        transferQueue.completeActiveTask()
                        activeProcessingTaskId = null

                        when (result) {
                            TransferStatus.Completed -> {
                                val completedFiles = resolvedTask.files.mapIndexed { index, sourcePath ->
                                    val destinationPath = resolvedTask.destinationPaths.getOrNull(index).orEmpty()
                                    CompletedTransferFile(
                                        sourcePath = sourcePath,
                                        localPath = destinationPath,
                                        sourceSize = resolvedTask.fileSizes.getOrNull(index) ?: 0L,
                                        sourceConnectionType = resolvedTask.sourceConnectionType,
                                        sourceCameraAddress = resolvedTask.sourceCameraAddress,
                                        contentHash = transferManager.getFileContentHash(destinationPath).orEmpty(),
                                        galleryEntry = resolvedTask.galleryEntries[index]
                                    )
                                }
                                val verifyForFinalizer = runCatching {
                                    settingsRepository.verifyTransferIntegrity.first()
                                }.getOrDefault(true)
                                val finalizationResult = runCatching {
                                    transferImportFinalizer.finalizeTransfer(completedFiles, verifyForFinalizer)
                                }.getOrElse { error ->
                                    val message = error.message ?: "Import finalization failed."
                                    appLogger.error("TransferOrchestrator", "Import finalization failed: $message")
                                    TransferImportFinalizationResult(
                                        success = false,
                                        importedCount = 0,
                                        galleryPublishedCount = 0,
                                        warningMessage = message
                                    )
                                }
                                val finalHistoryPaths = buildFinalHistoryDestinationPaths(resolvedTask, finalizationResult)
                                if (finalHistoryPaths.isNotEmpty()) {
                                    transferTaskRepository.updateDestinationPaths(resolvedTask.id, finalHistoryPaths)
                                }
                                if (finalizationResult.success) {
                                    transferTaskRepository.markCompleted(resolvedTask.id, finalState)
                                    finalizationResult.warningMessage?.let { warning ->
                                        appLogger.warning("TransferOrchestrator", warning)
                                    }
                                    cleanupStagingFiles(
                                        resolvedTask,
                                        retainedPaths = finalizationResult.finalizedFiles.map { it.localPath }.toSet()
                                    )
                                    val galleryPaths = finalizationResult.finalizedFiles.map { it.localPath }
                                        .filter { !it.contains("transfer-staging") }
                                    if (galleryPaths.isNotEmpty()) {
                                        fileSaveHelper.notifyMediaScanner(galleryPaths.toTypedArray())
                                    }
                                } else {
                                    transferTaskRepository.markFailed(
                                        resolvedTask.id,
                                        finalState,
                                        finalizationResult.warningMessage ?: context.getString(R.string.transfer_error_finalization_failed)
                                    )
                                }
                            }
                            is TransferStatus.Failed -> {
                                transferTaskRepository.markFailed(resolvedTask.id, finalState, result.error)
                                fileSaveHelper.rollbackGalleryEntries(resolvedTask.galleryEntries.values.toList())
                                cleanupStagingFiles(resolvedTask)
                            }
                            is TransferStatus.Paused -> {
                                pausedTask = resolvedTask
                                transferTaskRepository.markPaused(resolvedTask.id, finalState)
                            }
                            else -> transferTaskRepository.updateFromUiState(resolvedTask.id, finalState)
                        }

                        appLogger.info("TransferOrchestrator", "Completed task ${resolvedTask.id} with status $result")
                    }
                } finally {

                }
            }
        }
    }

    private suspend fun executeTask(task: QueuedTransferTask): TransferStatus {
        val destinationPaths = task.files.mapIndexed { index, sourcePath ->
            task.destinationPaths.getOrNull(index)
                ?: fileSaveHelper.buildTransferStagingFile(sourcePath.substringAfterLast('/')).absolutePath
        }
        val totalBytes = task.fileSizes.sumOf { it.coerceAtLeast(0L) }

        return if (task.files.all { transferSourceResolver.isLocalPath(it) }) {
            transferManager.transferFiles(
                TransferTask(
                    id = task.id,
                    files = task.files,
                    destinationPaths = destinationPaths,
                    fileSizes = task.fileSizes,
                    totalBytes = totalBytes
                )
            )
        } else {
            val requests = task.files.mapIndexed { index, sourcePath ->
                val destinationPath = destinationPaths[index]
                val fileSize = task.fileSizes.getOrNull(index) ?: 0L
                val galleryEntry = task.galleryEntries[index]
                val useDirectCopy = shouldUseDirectSourceCopy(sourcePath, task.sourceConnectionType)
                StreamTransferRequest(
                    sourcePath = sourcePath,
                    destinationPath = destinationPath,
                    fileSize = fileSize,
                    inputStreamProvider = {
                        transferSourceResolver.openInputStream(
                            sourcePath = sourcePath,
                            sourceConnectionType = task.sourceConnectionType,
                            sourceCameraAddress = task.sourceCameraAddress
                        )
                    },
                    directTransferProvider = if (useDirectCopy) {
                        directTransferProvider { onBytesCopied, shouldCancel ->
                            val copied = transferSourceResolver.copySourceToDestination(
                                sourcePath = sourcePath,
                                sourceConnectionType = task.sourceConnectionType,
                                sourceCameraAddress = task.sourceCameraAddress,
                                destinationPath = destinationPath,
                                expectedSize = fileSize,
                                onBytesCopied = onBytesCopied,
                                shouldCancel = shouldCancel
                            )
                            if (copied == true) {
                                val copiedBytes = File(destinationPath).takeIf { it.exists() }?.length() ?: 0L
                                onBytesCopied(copiedBytes)
                            }
                            copied == true
                        }
                    } else {
                        null
                    },
                    galleryOutputStreamProvider = if (!useDirectCopy && galleryEntry != null) {
                        {
                            fileSaveHelper.openGalleryOutputStream(galleryEntry)
                        }
                    } else {
                        null
                    }
                )
            }
            transferManager.transferStreams(task.id, requests)
        }
    }

    private suspend fun resolveQueuedTask(task: QueuedTransferTask): QueuedTransferTask {
        val record = transferTaskRepository.findById(task.id) ?: return task
        return task.copy(
            files = task.files.ifEmpty { record.filePaths },
            destinationPaths = task.destinationPaths.ifEmpty { record.destinationPaths },
            fileSizes = if (task.fileSizes.isNotEmpty()) task.fileSizes else record.fileSizes,
            sourceConnectionType = task.sourceConnectionType.ifBlank { record.sourceConnectionType },
            sourceCameraAddress = task.sourceCameraAddress.ifBlank { record.sourceCameraAddress }
        )
    }

    private suspend fun restorePendingTransfers() {
        if (hasRestoredPendingTasks.get()) return
        hasRestoredPendingTasks.set(true)

        val recoverableTasks = transferTaskRepository.getRecoverableTasks()
        if (recoverableTasks.isEmpty()) {
            return
        }

        recoverableTasks.forEach { record ->
            val resumeEligibility = resolveTransferResumeEligibility(record)
            if (!resumeEligibility.available) {
                val message = resumeEligibility.reason
                    ?: context.getString(R.string.transfer_error_unrecoverable)
                transferTaskRepository.markFailed(
                    record.taskId,
                    buildRestoreRejectedUiState(record, message),
                    message
                )
                appLogger.warning(
                    "TransferOrchestrator",
                    "Skipped legacy recoverable transfer ${record.taskId}: $message"
                )
                return@forEach
            }
            if (record.filePaths.isEmpty()) return@forEach
            val alreadyQueued = transferQueue.getAllTasks().any { it.id == record.taskId }
            if (!alreadyQueued) {
                transferQueue.enqueue(
                    QueuedTransferTask(
                        id = record.taskId,
                        files = record.filePaths,
                        destinationPaths = record.destinationPaths,
                        fileSizes = record.fileSizes,
                        sourceConnectionType = record.sourceConnectionType,
                        sourceCameraAddress = record.sourceCameraAddress,
                        priority = TransferPriority.HIGH,
                        status = TransferStatus.Pending
                    )
                )
                appLogger.info("TransferOrchestrator", "Restored pending transfer ${record.taskId}")
            }
        }

        ensureProcessing()
    }

    private suspend fun filterAlreadyDownloadedUsbFiles(
        files: List<CameraFile>,
        preferredDestinationFileNames: List<String>
    ): List<PendingTransferDestinationFile> {
        return files.mapIndexedNotNull { index, file ->
            val preferredName = preferredDestinationFileNames.getOrNull(index)
                .orEmpty()
                .ifBlank { file.name }
            val shouldSkip = isUsbTransferCandidate(file) &&
                isAlreadyDownloadedDestination(
                    destinationFile = fileSaveHelper.buildDestinationFile(preferredName),
                    sourceSize = file.size
                )
            if (shouldSkip) {
                appLogger.info(
                    "TransferOrchestrator",
                    "Skipping already downloaded USB file ${file.name} -> $preferredName"
                )
                null
            } else {
                PendingTransferDestinationFile(
                    file = file,
                    preferredDestinationFileName = preferredName
                )
            }
        }
    }
}

private data class PendingTransferDestinationFile(
    val file: CameraFile,
    val preferredDestinationFileName: String
)

internal fun buildRestoreRejectedUiState(
    record: com.pixgo.app.data.TransferTaskRecord,
    errorMessage: String
): TransferUiState {
    return TransferUiState(
        progress = when {
            record.totalBytes > 0L -> ((record.transferredBytes * 100) / record.totalBytes).toInt().coerceIn(0, 100)
            record.totalFiles > 0 -> ((record.completedFiles * 100) / record.totalFiles).coerceIn(0, 100)
            else -> 0
        },
        currentFile = record.currentFile,
        totalFiles = record.totalFiles,
        completedFiles = record.completedFiles,
        transferredBytes = record.transferredBytes,
        totalBytes = record.totalBytes.coerceAtLeast(record.transferredBytes),
        status = TransferStatus.Failed(errorMessage)
    )
}

internal data class QueuedTransferSourceMetadata(
    val sourceConnectionType: String,
    val sourceCameraAddress: String,
    val errorMessage: String? = null
)

internal data class TransferSourceAvailability(
    val available: Boolean,
    val errorMessage: String? = null
)

internal fun resolveQueuedTransferSourceMetadata(
    files: List<CameraFile>,
    fallbackSourceConnectionType: String,
    fallbackSourceCameraAddress: String
): QueuedTransferSourceMetadata {
    if (files.isEmpty()) {
        return QueuedTransferSourceMetadata(
            sourceConnectionType = fallbackSourceConnectionType,
            sourceCameraAddress = fallbackSourceCameraAddress
        )
    }

    val remoteFiles = files.filterNot { file -> File(file.path).exists() }
    if (remoteFiles.isEmpty()) {
        return QueuedTransferSourceMetadata(
            sourceConnectionType = fallbackSourceConnectionType,
            sourceCameraAddress = fallbackSourceCameraAddress
        )
    }

    val resolvedSourceTypes = remoteFiles
        .map { file -> file.sourceConnectionType.ifBlank { fallbackSourceConnectionType } }
        .filter { sourceType -> sourceType.isNotBlank() }
        .distinct()
    if (resolvedSourceTypes.size > 1) {
        return QueuedTransferSourceMetadata(
            sourceConnectionType = fallbackSourceConnectionType,
            sourceCameraAddress = fallbackSourceCameraAddress,
            errorMessage = "Files span different connection types. Transfer one source at a time."
        )
    }

    val resolvedSourceType = resolvedSourceTypes.firstOrNull().orEmpty().ifBlank { fallbackSourceConnectionType }
    val resolvedSourceAddresses = remoteFiles
        .map { file -> file.sourceCameraAddress.ifBlank { fallbackSourceCameraAddress } }
        .filter { sourceAddress -> sourceAddress.isNotBlank() }
        .distinct()
    if (resolvedSourceAddresses.size > 1) {
        return QueuedTransferSourceMetadata(
            sourceConnectionType = resolvedSourceType,
            sourceCameraAddress = fallbackSourceCameraAddress,
            errorMessage = "Files span different cameras. Transfer one camera at a time."
        )
    }

    return QueuedTransferSourceMetadata(
        sourceConnectionType = resolvedSourceType,
        sourceCameraAddress = resolvedSourceAddresses.firstOrNull().orEmpty().ifBlank {
            fallbackSourceCameraAddress
        }
    )
}

internal fun validateQueuedTransferSourceAvailability(
    filePaths: List<String>,
    requiredSourceConnectionType: String,
    requiredSourceCameraAddress: String,
    currentSourceConnectionType: String,
    currentSourceCameraAddress: String
): TransferSourceAvailability {
    if (filePaths.isEmpty() || filePaths.all { File(it).exists() }) {
        return TransferSourceAvailability(available = true)
    }

    val requiredType = requiredSourceConnectionType.toConnectionTypeOrNull()
    val currentType = currentSourceConnectionType.toConnectionTypeOrNull()

    if (requiredType == null && requiredSourceConnectionType.isNotBlank()) {
        return TransferSourceAvailability(
            available = false,
            errorMessage = "This transfer source is no longer supported."
        )
    }

    if (requiredType == ConnectionType.FTP) {
        return TransferSourceAvailability(
            available = false,
            errorMessage = "FTP files stay in the phone FTP flow and cannot continue from this queue."
        )
    }

    if (requiredType == null && currentType == null) {
        return TransferSourceAvailability(
            available = false,
            errorMessage = "Connect the source camera before transfer."
        )
    }

    return when (requiredType) {
        ConnectionType.USB -> {
            when {
                currentType != ConnectionType.USB -> TransferSourceAvailability(
                    available = false,
                    errorMessage = "Reconnect the original USB camera to continue transfer."
                )
                !matchesQueuedTransferCameraSource(
                    requiredSourceConnectionType = requiredSourceConnectionType,
                    requiredSourceCameraAddress = requiredSourceCameraAddress,
                    currentSourceCameraAddress = currentSourceCameraAddress
                ) -> TransferSourceAvailability(
                    available = false,
                    errorMessage = "Different USB camera. Reconnect the original and retry."
                )
                else -> TransferSourceAvailability(available = true)
            }
        }

        null -> {
            if (currentType == null) {
                TransferSourceAvailability(
                    available = false,
                    errorMessage = "Connect the source camera before starting transfer."
                )
            } else {
                TransferSourceAvailability(available = true)
            }
        }
        ConnectionType.FTP -> TransferSourceAvailability(
            available = false,
            errorMessage = "FTP files stay in the phone FTP flow and cannot continue from this queue."
        )
    }
}

internal fun matchesQueuedTransferCameraSource(
    requiredSourceConnectionType: String,
    requiredSourceCameraAddress: String,
    currentSourceCameraAddress: String
): Boolean {
    val trimmedRequiredAddress = requiredSourceCameraAddress.trim()
    val trimmedCurrentAddress = currentSourceCameraAddress.trim()
    if (trimmedRequiredAddress.isBlank() || trimmedCurrentAddress.isBlank()) {
        return true
    }

    val connectionType = requiredSourceConnectionType.toConnectionTypeOrNull()
    return when (connectionType) {
        else -> trimmedRequiredAddress.equals(trimmedCurrentAddress, ignoreCase = true)
    }
}

internal fun shouldUseDirectSourceCopy(
    sourcePath: String,
    sourceConnectionType: String
): Boolean {
    val type = sourceConnectionType.toConnectionTypeOrNull()
    return type == ConnectionType.USB ||
        sourcePath.startsWith("mtp/", ignoreCase = true) ||
        sourcePath.startsWith("ptp/", ignoreCase = true) ||
        sourcePath.startsWith("usbms/", ignoreCase = true)
}

internal fun isUsbTransferCandidate(file: CameraFile): Boolean {
    val type = file.sourceConnectionType.toConnectionTypeOrNull()
    return type == ConnectionType.USB ||
        file.path.startsWith("mtp/", ignoreCase = true) ||
        file.path.startsWith("ptp/", ignoreCase = true) ||
        file.path.startsWith("usbms/", ignoreCase = true)
}

internal fun isAlreadyDownloadedDestination(
    destinationFile: File,
    sourceSize: Long
): Boolean {
    if (!destinationFile.exists() || !destinationFile.isFile) return false
    if (destinationFile.length() <= 0L) return false
    return sourceSize <= 0L || destinationFile.length() == sourceSize
}

internal fun buildFinalHistoryDestinationPaths(
    task: QueuedTransferTask,
    finalizationResult: TransferImportFinalizationResult
): List<String> {
    if (task.files.isEmpty()) return emptyList()

    return task.files.mapIndexed { index, sourcePath ->
        val finalizedFile = finalizationResult.finalizedFiles.getOrNull(index)
            ?.takeIf { it.sourcePath == sourcePath }
            ?: finalizationResult.finalizedFiles.firstOrNull { it.sourcePath == sourcePath }

        selectFinalHistoryDestinationPath(
            galleryAbsolutePath = finalizedFile?.galleryEntry?.absolutePath,
            finalizedLocalPath = finalizedFile?.localPath,
            fallbackPath = task.destinationPaths.getOrNull(index).orEmpty()
        )
    }
}

internal fun selectFinalHistoryDestinationPath(
    galleryAbsolutePath: String?,
    finalizedLocalPath: String?,
    fallbackPath: String
): String {
    return finalizedLocalPath?.takeIf { it.isNotBlank() }
        ?: galleryAbsolutePath?.takeIf { it.isNotBlank() }
        ?: fallbackPath
}

internal fun cleanupStagingFiles(task: QueuedTransferTask, retainedPaths: Set<String> = emptySet()) {
    task.destinationPaths.forEach { destinationPath ->
        val file = File(destinationPath)
        if (file.exists() && file.absolutePath.contains("transfer-staging") && file.absolutePath !in retainedPaths) {
            runCatching { file.delete() }
        }
    }
}
