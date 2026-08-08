package com.pixgo.app.core.transfer

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.file.StorageInfo
import com.pixgo.app.core.logging.LogManager
import com.pixgo.app.core.util.formatReadableSpeed
import com.pixgo.app.core.network.NetworkOptimizer
import com.pixgo.app.core.security.EncryptionManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import okio.HashingSink
import okio.blackholeSink
import okio.buffer
import okio.sink
import okio.source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

@Stable
sealed class TransferStatus {
    data object Pending : TransferStatus()
    data class InProgress(val progress: Int, val currentFile: String = "") : TransferStatus()
    data object Completed : TransferStatus()
    data class Failed(val error: String, val partialProgress: Int = 0) : TransferStatus()
    data class Paused(val progress: Int) : TransferStatus()
}

@Stable
sealed class TransferVerificationStatus {
    data object NotVerified : TransferVerificationStatus()
    data class Verifying(val currentFile: String) : TransferVerificationStatus()
    data object Verified : TransferVerificationStatus()
    data class Failed(val file: String, val reason: String) : TransferVerificationStatus()
}

data class TransferCopyResult(
    val bytesCopied: Long,
    val contentHash: String
)

data class TransferTask(
    val id: String,
    val files: List<String>,
    val destinationPaths: List<String> = emptyList(),
    val fileSizes: List<Long> = emptyList(),
    val totalBytes: Long = 0,
    var status: TransferStatus = TransferStatus.Pending
)

data class StreamTransferRequest(
    val sourcePath: String,
    val destinationPath: String,
    val fileSize: Long = 0L,
    val inputStreamProvider: suspend () -> InputStream?,
    val directTransferProvider: DirectTransferProvider? = null,
    val galleryOutputStreamProvider: (suspend () -> java.io.OutputStream?)? = null
)

class DirectTransferProvider(
    private val block: suspend ((Long) -> Unit, () -> Boolean) -> Boolean
) {
    suspend operator fun invoke(
        onBytesCopied: (Long) -> Unit,
        shouldCancel: () -> Boolean
    ): Boolean = block(onBytesCopied, shouldCancel)
}

fun directTransferProvider(
    block: suspend ((Long) -> Unit, () -> Boolean) -> Boolean
): DirectTransferProvider = DirectTransferProvider(block)

fun directTransferProvider(
    block: suspend ((Long) -> Unit) -> Boolean
): DirectTransferProvider = DirectTransferProvider { onBytesCopied, shouldCancel ->
    if (shouldCancel()) {
        false
    } else {
        block(onBytesCopied)
    }
}

fun directTransferProvider(
    block: suspend () -> Boolean
): DirectTransferProvider = DirectTransferProvider { _, shouldCancel ->
    if (shouldCancel()) {
        false
    } else {
        block()
    }
}

@Immutable
data class TransferUiState(
    val progress: Int = 0,
    val currentFile: String = "",
    val totalFiles: Int = 0,
    val completedFiles: Int = 0,
    val transferredBytes: Long = 0,
    val totalBytes: Long = 0,
    val speed: String = "0 MB/s",
    val remainingTime: String = "--:--",
    val status: TransferStatus = TransferStatus.Pending,
    val isEncrypted: Boolean = false,
    val verificationStatus: TransferVerificationStatus = TransferVerificationStatus.NotVerified,
    val storageInfo: StorageInfo? = null,
    val fileContentHashes: Map<String, String> = emptyMap()
)

class TransferManager(
    private val networkOptimizer: NetworkOptimizer? = null,
    private val fileSaveHelper: FileSaveHelper? = null,
    private val encryptionManager: EncryptionManager? = null,
    private val bandwidthLimiter: BandwidthLimiter? = null,
    private val logManager: LogManager? = null,
    private val storageChecker: StorageChecker? = null
) {

    private data class TransferExecutionItem(
        val sourcePath: String,
        val destinationPath: String,
        val displayName: String,
        val fileSize: Long,
        val transferBlock: suspend ((Long) -> Unit) -> Boolean
    )

    @Volatile private var chunkSize = 262144
    @Volatile private var cancelRequested = false
    @Volatile private var lastSettingsUpdateTime = 0L
    @Volatile
    var language: AppLanguage = AppLanguage.CHINESE
    private val settingsUpdateIntervalMs = 10_000L
    private val emaSpeedBytes = AtomicLong(0)
    @Volatile private var lastSpeedSampleTime = 0L
    @Volatile private var lastSpeedSampleBytes = 0L
    private val speedAlpha = 0.3
    private val maxRetries = 3
    private val consecutiveFailures = AtomicLong(0)
    @Volatile private var circuitBreakerOpenUntil = 0L
    private val circuitBreakerThreshold = 3L
    private val circuitBreakerCooldownMs = 15_000L
    private val activeTasks = ConcurrentHashMap<String, TransferTask>()

    private val _uiState = MutableStateFlow(TransferUiState())
    val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()

    private val transferStartTime = AtomicLong(0L)
    private val totalTransferredBytes = AtomicLong(0)
    private val contentHashes = ConcurrentHashMap<String, String>()

    fun updateTransferSettings() {
        val settings = networkOptimizer?.getOptimalTransferSettings()
        if (settings != null) {
            chunkSize = settings.chunkSize
            logManager?.info("TransferManager", "Updated chunk size to $chunkSize bytes")
        }
    }

    fun getFileContentHash(destinationPath: String): String? = contentHashes[destinationPath]

    suspend fun transferFiles(task: TransferTask): TransferStatus {
        if (System.currentTimeMillis() < circuitBreakerOpenUntil) {
            val delayMs = (circuitBreakerOpenUntil - System.currentTimeMillis()).coerceAtLeast(0L)
            logManager?.warning("TransferManager", "Circuit breaker open, delaying transfer ${delayMs}ms")
            kotlinx.coroutines.delay(delayMs)
        }

        val items = task.files.mapIndexed { index, sourcePath ->
            val destinationPath = task.destinationPaths.getOrNull(index)
                ?: fileSaveHelper?.buildDestinationFile(File(sourcePath).name)?.absolutePath
                ?: File(sourcePath).name
            val fileSize = task.fileSizes.getOrNull(index)
                ?: File(sourcePath).takeIf { it.exists() }?.length()
                ?: 0L

            TransferExecutionItem(
                sourcePath = sourcePath,
                destinationPath = destinationPath,
                displayName = File(destinationPath).name,
                fileSize = fileSize,
                transferBlock = { onBytesCopied ->
                    transferFileWithRetry(
                        sourcePath = sourcePath,
                        destinationPath = destinationPath,
                        fileSize = fileSize,
                        onBytesCopied = onBytesCopied
                    )
                }
            )
        }

        return executeTransferTask(
            task = task.copy(
                destinationPaths = items.map { it.destinationPath },
                fileSizes = items.map { it.fileSize }
            ),
            items = items
        )
    }

    suspend fun transferStreams(taskId: String, requests: List<StreamTransferRequest>): TransferStatus {
        val task = TransferTask(
            id = taskId,
            files = requests.map { it.sourcePath },
            destinationPaths = requests.map { it.destinationPath },
            fileSizes = requests.map { it.fileSize },
            totalBytes = requests.sumOf { it.fileSize.coerceAtLeast(0L) }
        )

        val items = requests.map { request ->
            TransferExecutionItem(
                sourcePath = request.sourcePath,
                destinationPath = request.destinationPath,
                displayName = File(request.destinationPath).name,
                fileSize = request.fileSize,
                transferBlock = { onBytesCopied ->
                    transferStreamWithRetry(
                        sourcePath = request.sourcePath,
                        destinationPath = request.destinationPath,
                        fileSize = request.fileSize,
                        inputStreamProvider = request.inputStreamProvider,
                        directTransferProvider = request.directTransferProvider,
                        galleryOutputStreamProvider = request.galleryOutputStreamProvider,
                        onBytesCopied = onBytesCopied
                    )
                }
            )
        }

        return executeTransferTask(task, items)
    }

    suspend fun transferFromStream(
        inputStream: InputStream,
        destinationPath: String,
        fileSize: Long,
        onProgress: (Int) -> Unit = {}
    ): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                cancelRequested = false
                transferStartTime.set(System.currentTimeMillis())
                totalTransferredBytes.set(0)
                val displayName = File(destinationPath).name
                var lastReportedPercent = -1

                _uiState.value = TransferUiState(
                    progress = 0,
                    currentFile = displayName,
                    totalFiles = 1,
                    completedFiles = 0,
                    transferredBytes = 0,
                    totalBytes = fileSize.coerceAtLeast(0L),
                    status = TransferStatus.InProgress(0, displayName),
                    isEncrypted = encryptionManager?.isInitialized() == true
                )

                var copyResult: TransferCopyResult
                inputStream.use { stream ->
                    copyResult = copyInputStreamToDestination(
                        inputStream = stream,
                        destinationPath = destinationPath
                    ) { transferredBytes ->
                        totalTransferredBytes.set(transferredBytes)
                        val progress = computeProgress(transferredBytes, fileSize, 0, 1)
                        val speedBytes = sampleSpeedEMA(transferredBytes)
                        val remainingSeconds = if (fileSize > 0 && speedBytes > 0) {
                            ((fileSize - transferredBytes).coerceAtLeast(0L) / speedBytes).toLong()
                        } else {
                            0L
                        }

                        _uiState.value = TransferUiState(
                            progress = progress,
                            currentFile = displayName,
                            totalFiles = 1,
                            completedFiles = 0,
                            transferredBytes = transferredBytes,
                            totalBytes = fileSize.coerceAtLeast(transferredBytes),
                            speed = formatSpeed(speedBytes),
                            remainingTime = formatTime(remainingSeconds),
                            status = TransferStatus.InProgress(progress, displayName),
                            isEncrypted = encryptionManager?.isInitialized() == true
                        )

                        if (fileSize > 0) {
                            if (progress != lastReportedPercent && progress % 5 == 0) {
                                lastReportedPercent = progress
                                onProgress(progress)
                            }
                        }
                    }
                }

                contentHashes[destinationPath] = copyResult.contentHash

                val finalBytes = resolveCompletedBytes(fileSize, destinationPath, totalTransferredBytes.get())
                val postWriteHash = if (verifyIntegrityEnabled.get() && copyResult.contentHash.isNotBlank()) {
                    runCatching { FileChecksum.computeFileHash(File(destinationPath)) }.getOrDefault("")
                } else {
                    copyResult.contentHash
                }
                val verificationStatus = if (!verifyIntegrityEnabled.get()) {
                    TransferVerificationStatus.NotVerified
                } else if (postWriteHash.isNotBlank() && postWriteHash != copyResult.contentHash) {
                    TransferVerificationStatus.Failed(File(destinationPath).name, "Content hash mismatch after write")
                } else {
                    TransferVerificationStatus.Verified
                }
                _uiState.value = TransferUiState(
                    progress = 100,
                    currentFile = displayName,
                    totalFiles = 1,
                    completedFiles = 1,
                    transferredBytes = finalBytes,
                    totalBytes = finalBytes,
                    speed = _uiState.value.speed,
                    remainingTime = "00:00",
                    status = TransferStatus.Completed,
                    isEncrypted = encryptionManager?.isInitialized() == true,
                    verificationStatus = verificationStatus,
                    fileContentHashes = mapOf(destinationPath to copyResult.contentHash)
                )
                onProgress(100)
                logManager?.info("TransferManager", "Stream transfer completed: $destinationPath (hash: ${copyResult.contentHash.take(16)}...)")
                true
            } catch (e: Exception) {
                val error = localizeTransferError(e, AppLanguage.CHINESE)
                _uiState.update {
                    it.copy(
                        status = TransferStatus.Failed(error),
                        currentFile = File(destinationPath).name
                    )
                }
                logManager?.error("TransferManager", "Stream transfer failed: ${e.message}")
                false
            }
        }
    }

    fun cancelTransfer(taskId: String, language: AppLanguage = AppLanguage.CHINESE) {
        logManager?.info("TransferManager", "Cancelling transfer task $taskId")
        cancelRequested = true
        activeTasks.remove(taskId)
        _uiState.update {
            it.copy(
                status = TransferStatus.Failed(AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED)),
                currentFile = it.currentFile
            )
        }
    }

    fun pauseTransfer(taskId: String) {
        logManager?.info("TransferManager", "Pausing transfer task $taskId")
        activeTasks.remove(taskId)
    }

    fun resumeTransfer(taskId: String, task: TransferTask) {
        logManager?.info("TransferManager", "Resuming transfer task $taskId")
        cancelRequested = false
        activeTasks[taskId] = task
    }

    fun reportFailureState(
        errorMessage: String,
        totalFiles: Int = 0,
        totalBytes: Long = 0L,
        completedFiles: Int = 0,
        transferredBytes: Long = 0L,
        currentFile: String = "",
        progress: Int = 0
    ) {
        val resolvedProgress = progress.coerceIn(0, 100)
        _uiState.value = TransferUiState(
            progress = resolvedProgress,
            currentFile = currentFile,
            totalFiles = totalFiles,
            completedFiles = completedFiles,
            transferredBytes = transferredBytes,
            totalBytes = totalBytes.coerceAtLeast(transferredBytes),
            status = TransferStatus.Failed(errorMessage, resolvedProgress),
            isEncrypted = encryptionManager?.isInitialized() == true
        )
        logManager?.warning("TransferManager", "Transfer failed before execution: $errorMessage")
    }

    private suspend fun executeTransferTask(
        task: TransferTask,
        items: List<TransferExecutionItem>
    ): TransferStatus {
        logManager?.info("TransferManager", "Starting transfer task ${task.id}")
        cancelRequested = false
        updateTransferSettings()

        activeTasks[task.id] = task
        task.status = TransferStatus.InProgress(0)
        transferStartTime.set(System.currentTimeMillis())
        totalTransferredBytes.set(0)
        contentHashes.clear()

        val computedTotalBytes = resolveTaskTotalBytes(task, items)
        val initialStorageInfo = resolveStorageInfo(items)

        _uiState.value = TransferUiState(
            totalFiles = items.size,
            completedFiles = 0,
            totalBytes = computedTotalBytes,
            transferredBytes = 0,
            status = TransferStatus.InProgress(0),
            isEncrypted = encryptionManager?.isInitialized() == true,
            storageInfo = initialStorageInfo
        )

        try {
            val concurrentTransfers = resolveConcurrentTransfers(items)
            val completedFilesCount = AtomicLong(0)
            val completedBytesCount = AtomicLong(0)

            var failedItem: TransferExecutionItem? = null

            if (concurrentTransfers > 1 && items.size > 1) {
                coroutineScope {
                    val deferredResults = items.map { item ->
                        async(Dispatchers.IO) {
                            if (!activeTasks.containsKey(task.id)) {
                                false
                            } else {
                                transferSingleItem(
                                    item = item,
                                    taskId = task.id,
                                    completedFiles = completedFilesCount,
                                    completedBytes = completedBytesCount,
                                    totalFiles = items.size,
                                    computedTotalBytes = computedTotalBytes
                                )
                            }
                        }
                    }
                    val results = deferredResults.awaitAll()
                    val failedIndex = results.indexOf(false)
                    if (failedIndex >= 0) {
                        failedItem = items[failedIndex]
                    }
                }
            } else {
                for (item in items) {
                    if (!activeTasks.containsKey(task.id)) {
                        val progress = computeProgress(completedBytesCount.get(), computedTotalBytes, completedFilesCount.get().toInt(), items.size)
                        task.status = TransferStatus.Paused(progress)
                        _uiState.update {
                            it.copy(
                                progress = progress,
                                completedFiles = completedFilesCount.get().toInt(),
                                transferredBytes = completedBytesCount.get(),
                                status = task.status
                            )
                        }
                        return task.status
                    }

                    val success = transferSingleItem(
                        item = item,
                        taskId = task.id,
                        completedFiles = completedFilesCount,
                        completedBytes = completedBytesCount,
                        totalFiles = items.size,
                        computedTotalBytes = computedTotalBytes
                    )

                    if (!success) {
                        failedItem = item
                        break
                    }
                }
            }

            if (failedItem != null) {
                val progress = computeProgress(
                    transferredBytes = completedBytesCount.get(),
                    totalBytes = computedTotalBytes,
                    completedFiles = completedFilesCount.get().toInt(),
                    totalFiles = items.size
                )
                val errorStatus = TransferStatus.Failed(
                    error = buildTransferFailureMessage(failedItem!!, language),
                    partialProgress = progress
                )
                task.status = errorStatus
                _uiState.update {
                    it.copy(
                        progress = progress,
                        completedFiles = completedFilesCount.get().toInt(),
                        transferredBytes = completedBytesCount.get(),
                        currentFile = failedItem!!.displayName,
                        status = errorStatus
                    )
                }
                return errorStatus
            }

            val verificationResult = verifyTransferredFiles(items)
            if (verificationResult is TransferVerificationStatus.Failed) {
                val progress = computeProgress(
                    transferredBytes = totalTransferredBytes.get(),
                    totalBytes = computedTotalBytes,
                    completedFiles = _uiState.value.completedFiles,
                    totalFiles = items.size
                )
                val errorStatus = TransferStatus.Failed(
                    localizeTransferError(verificationResult.reason, language),
                    progress
                )
                task.status = errorStatus
                _uiState.update {
                    it.copy(
                        status = errorStatus,
                        progress = progress,
                        verificationStatus = verificationResult,
                        fileContentHashes = contentHashes.toMap()
                    )
                }
                logManager?.error(
                    "TransferManager",
                    "Transfer task ${task.id} failed verification: ${verificationResult.file} - ${verificationResult.reason}"
                )
                val failures = consecutiveFailures.incrementAndGet()
                if (failures >= circuitBreakerThreshold) {
                    circuitBreakerOpenUntil = System.currentTimeMillis() + circuitBreakerCooldownMs
                    logManager?.warning("TransferManager", "Circuit breaker opened after $failures consecutive verification failures, cooldown ${circuitBreakerCooldownMs}ms")
                }
                return errorStatus
            }

            task.status = TransferStatus.Completed
            val finalBytes = if (computedTotalBytes > 0) computedTotalBytes else completedBytesCount.get()
            val finalStorageInfo = resolveStorageInfo(items)

            _uiState.update {
                it.copy(
                    progress = 100,
                    completedFiles = items.size,
                    transferredBytes = finalBytes,
                    totalBytes = finalBytes,
                    status = TransferStatus.Completed,
                    remainingTime = "00:00",
                    verificationStatus = verificationResult,
                    storageInfo = finalStorageInfo,
                    fileContentHashes = contentHashes.toMap()
                )
            }
            logManager?.info("TransferManager", "Transfer task ${task.id} completed successfully with ${contentHashes.size} file hashes, verification: $verificationResult")
            consecutiveFailures.set(0)
            return TransferStatus.Completed
        } catch (e: InsufficientStorageException) {
            val progress = computeProgress(
                transferredBytes = totalTransferredBytes.get(),
                totalBytes = computedTotalBytes,
                completedFiles = _uiState.value.completedFiles,
                totalFiles = items.size
            )
            val errorStatus = TransferStatus.Failed(localizeTransferError(e.message ?: "Insufficient storage", language), progress)
            task.status = errorStatus
            _uiState.update { it.copy(status = errorStatus, progress = progress) }
            logManager?.error("TransferManager", "Transfer failed due to insufficient storage: ${e.message}")
            return errorStatus
        } catch (e: Exception) {
            val progress = computeProgress(
                transferredBytes = totalTransferredBytes.get(),
                totalBytes = computedTotalBytes,
                completedFiles = _uiState.value.completedFiles,
                totalFiles = items.size
            )
            val errorStatus = TransferStatus.Failed(localizeTransferError(e.message ?: "Unknown error", language), progress)
            task.status = errorStatus
            _uiState.update { it.copy(status = errorStatus, progress = progress) }
            logManager?.error("TransferManager", "Transfer failed: ${e.message}")
            val failures = consecutiveFailures.incrementAndGet()
            if (failures >= circuitBreakerThreshold) {
                circuitBreakerOpenUntil = System.currentTimeMillis() + circuitBreakerCooldownMs
                logManager?.warning("TransferManager", "Circuit breaker opened after $failures consecutive failures, cooldown ${circuitBreakerCooldownMs}ms")
            }
            return errorStatus
        } finally {
            activeTasks.remove(task.id)
        }
    }

    private suspend fun transferFileWithRetry(
        sourcePath: String,
        destinationPath: String,
        fileSize: Long,
        onBytesCopied: (Long) -> Unit
    ): Boolean {
        var retries = 0
        while (retries < maxRetries) {
            try {
                val sourceFile = File(sourcePath)
                if (!sourceFile.exists()) {
                    return false
                }

                var copyResult: TransferCopyResult
                FileInputStream(sourceFile).use { inputStream ->
                    copyResult = copyInputStreamToDestination(
                        inputStream = inputStream,
                        destinationPath = destinationPath,
                        onBytesCopied = onBytesCopied
                    )
                }

                contentHashes[destinationPath] = copyResult.contentHash

                val expectedBytes = if (fileSize > 0) fileSize else sourceFile.length()
                val actualBytes = File(destinationPath).length()
                if (expectedBytes > 0 && actualBytes < expectedBytes) {
                    logManager?.warning("TransferManager", "File size mismatch after transfer: expected $expectedBytes, got $actualBytes for $destinationPath")
                    return false
                }

                logManager?.info("TransferManager", "File transfer completed: $destinationPath (hash: ${copyResult.contentHash.take(16)}...)")
                return true
            } catch (e: Exception) {
                retries++
                logManager?.warning("TransferManager", "Transfer failed, retry $retries/$maxRetries: ${e.message}")
                if (retries >= maxRetries) return false
                if (isNonRetryableError(e)) return false
                delay(resolveRetryDelay(retries, e))
            }
        }
        return false
    }

    private suspend fun transferStreamWithRetry(
        sourcePath: String,
        destinationPath: String,
        fileSize: Long,
        inputStreamProvider: suspend () -> InputStream?,
        directTransferProvider: DirectTransferProvider?,
        galleryOutputStreamProvider: (suspend () -> java.io.OutputStream?)?,
        onBytesCopied: (Long) -> Unit
    ): Boolean {
        var retries = 0
        while (retries < maxRetries) {
            try {
                if (cancelRequested) {
                    logManager?.info("TransferManager", "Transfer cancelled before attempt for $sourcePath")
                    return false
                }
                if (directTransferProvider != null) {
                    var directCopiedBytes = 0L
                    val directSuccess = directTransferProvider({ copiedBytes ->
                        if (cancelRequested) {
                            throw java.io.IOException(AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED))
                        }
                        directCopiedBytes = copiedBytes.coerceAtLeast(0L)
                        onBytesCopied(directCopiedBytes)
                    }, { cancelRequested })
                    if (directSuccess) {
                        val destinationFile = File(destinationPath)
                        val actualBytes = destinationFile.takeIf { it.exists() }?.length() ?: 0L
                        if (actualBytes > 0L) {
                            onBytesCopied(actualBytes)
                        }
                        val completedBytes = actualBytes.coerceAtLeast(directCopiedBytes)
                        if (fileSize <= 0 || completedBytes >= fileSize) {
                            val hash = if (destinationFile.exists() && destinationFile.length() > 0L) {
                                FileChecksum.computeFileHash(destinationFile)
                            } else {
                                ""
                            }
                            contentHashes[destinationPath] = hash
                            logManager?.info(
                                "TransferManager",
                                "Direct transfer completed: $destinationPath (bytes=$completedBytes, hash=${hash.take(16)})"
                            )
                            return true
                        }
                    }
                    logManager?.warning(
                        "TransferManager",
                        "Direct remote transfer failed for $sourcePath; falling back to streamed copy"
                    )
                }

                if (cancelRequested) {
                    logManager?.info("TransferManager", "Transfer cancelled after direct transfer for $sourcePath")
                    return false
                }

                val inputStream = inputStreamProvider() ?: return false
                var copyResult: TransferCopyResult
                inputStream.use { stream ->
                    copyResult = if (directTransferProvider == null && galleryOutputStreamProvider != null) {
                        copyInputStreamToGalleryUri(
                            inputStream = stream,
                            outputStreamProvider = galleryOutputStreamProvider,
                            onBytesCopied = onBytesCopied
                        )
                    } else {
                        copyInputStreamToDestination(
                            inputStream = stream,
                            destinationPath = destinationPath,
                            onBytesCopied = onBytesCopied
                        )
                    }
                }

                contentHashes[destinationPath] = copyResult.contentHash

                if (galleryOutputStreamProvider == null) {
                    val actualBytes = File(destinationPath).length()
                    if (fileSize > 0 && actualBytes < fileSize) {
                        logManager?.warning("TransferManager", "Stream transfer size mismatch: expected $fileSize, got $actualBytes for $destinationPath")
                        return false
                    }
                } else {
                    if (fileSize > 0 && copyResult.bytesCopied < fileSize) {
                        logManager?.warning("TransferManager", "Gallery URI transfer size mismatch: expected $fileSize, got ${copyResult.bytesCopied} for $sourcePath")
                        return false
                    }
                }

                logManager?.info("TransferManager", "Stream transfer completed: $destinationPath (hash: ${copyResult.contentHash.take(16)}...)")
                return true
            } catch (e: Exception) {
                if (e.message?.contains("cancelled", ignoreCase = true) == true) {
                    logManager?.info("TransferManager", "Transfer cancelled during stream for $sourcePath")
                    return false
                }
                retries++
                logManager?.warning(
                    "TransferManager",
                    "Remote transfer failed for $sourcePath, retry $retries/$maxRetries: ${e.message}"
                )
                if (retries >= maxRetries) return false
                if (isNonRetryableError(e)) return false
                delay(resolveRetryDelay(retries, e))
            }
        }
        return false
    }

    private fun isNonRetryableError(e: Exception): Boolean {
        val msg = e.message?.lowercase() ?: ""
        return e is InsufficientStorageException ||
            e is java.io.FileNotFoundException ||
            msg.contains("no such file") ||
            msg.contains("permission denied") ||
            msg.contains("enoent") ||
            msg.contains("disk full") ||
            msg.contains("out of space")
    }

    private fun resolveRetryDelay(retries: Int, e: Exception): Long {
        val msg = e.message?.lowercase() ?: ""
        if (msg.contains("timeout") || msg.contains("timed out") || msg.contains("connection reset")) {
            val base = 1000L * retries
            val jitter = (1.0 + Math.random()).toLong()
            return (base * jitter).coerceIn(500L, 30_000L)
        }
        return (1000L * retries * retries).coerceAtMost(30_000L)
    }

    private suspend fun copyInputStreamToDestination(
        inputStream: InputStream,
        destinationPath: String,
        onBytesCopied: (Long) -> Unit
    ): TransferCopyResult {
        val destinationFile = File(destinationPath)
        destinationFile.parentFile?.mkdirs()

        var bytesSinceLastStorageCheck = 0L
        val storageCheckInterval = 1 * 1024 * 1024
        var totalBytesRead = 0L

        val hashingSink = HashingSink.sha256(destinationFile.sink())
        hashingSink.buffer().use { bufferedSink ->
            val source = inputStream.source().buffer()
            while (!source.exhausted()) {
                val read = source.read(bufferedSink.buffer, chunkSize.toLong())
                if (read == -1L) break

                bandwidthLimiter?.acquire(read.toInt())
                bufferedSink.emit()
                totalBytesRead += read
                bytesSinceLastStorageCheck += read
                onBytesCopied(totalBytesRead)

                if (cancelRequested) {
                    throw java.io.IOException("Transfer cancelled")
                }

                if (bytesSinceLastStorageCheck >= storageCheckInterval) {
                    bytesSinceLastStorageCheck = 0L
                    checkStorageSpace(destinationFile, totalBytesRead)
                }

                val now = System.currentTimeMillis()
                if (now - lastSettingsUpdateTime >= settingsUpdateIntervalMs) {
                    lastSettingsUpdateTime = now
                    updateTransferSettings()
                }
            }
            bufferedSink.flush()
        }

        val contentHash = hashingSink.hash.hex()
        return TransferCopyResult(bytesCopied = totalBytesRead, contentHash = contentHash)
    }

    private suspend fun copyInputStreamToGalleryUri(
        inputStream: InputStream,
        outputStreamProvider: suspend () -> java.io.OutputStream?,
        onBytesCopied: (Long) -> Unit
    ): TransferCopyResult {
        var totalBytesRead = 0L
        val outputStream = outputStreamProvider() ?: throw java.io.IOException("Failed to open gallery output stream")
        outputStream.use { stream ->
            val hashingSink = HashingSink.sha256(stream.sink())
            hashingSink.buffer().use { bufferedSink ->
                val source = inputStream.source().buffer()
                while (!source.exhausted()) {
                    val read = source.read(bufferedSink.buffer, chunkSize.toLong())
                    if (read == -1L) break

                    bandwidthLimiter?.acquire(read.toInt())
                    bufferedSink.emit()
                    totalBytesRead += read
                    onBytesCopied(totalBytesRead)

                    if (cancelRequested) {
                        throw java.io.IOException("Transfer cancelled")
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastSettingsUpdateTime >= settingsUpdateIntervalMs) {
                        lastSettingsUpdateTime = now
                        updateTransferSettings()
                    }
                }
                bufferedSink.flush()
            }
            stream.flush()
            val contentHash = hashingSink.hash.hex()
            return TransferCopyResult(bytesCopied = totalBytesRead, contentHash = contentHash)
        }
    }

    private fun checkStorageSpace(destinationFile: File, bytesWrittenSoFar: Long) {
        val checker = storageChecker ?: return
        val parentDir = destinationFile.parentFile ?: return
        val availableBytes = checker.getAvailableBytes(parentDir)
        if (availableBytes < 10 * 1024 * 1024) {
            throw InsufficientStorageException(
                requiredBytes = bytesWrittenSoFar + 10 * 1024 * 1024,
                availableBytes = availableBytes
            )
        }
    }

    private fun resolveConcurrentTransfers(items: List<TransferExecutionItem>): Int {
        if (items.any { item -> item.sourcePath.startsWith("mtp/", ignoreCase = true) || item.sourcePath.startsWith("usbms/", ignoreCase = true) }) {
            return 1
        }
        val settings = networkOptimizer?.getOptimalTransferSettings()
        val concurrent = settings?.concurrentTransfers ?: 1
        return concurrent.coerceIn(1, 4)
    }

    private val verifyIntegrityEnabled = AtomicBoolean(true)

    fun setVerifyIntegrity(enabled: Boolean) {
        verifyIntegrityEnabled.set(enabled)
    }

    private fun verifyTransferredFiles(items: List<TransferExecutionItem>): TransferVerificationStatus {
        if (!verifyIntegrityEnabled.get()) {
            return TransferVerificationStatus.NotVerified
        }

        var failedFile: String? = null
        var failedReason: String? = null

        for (item in items) {
            val destinationFile = File(item.destinationPath)
            if (!destinationFile.exists()) {
                failedFile = item.displayName
                failedReason = "File does not exist after transfer"
                break
            }

            val expectedSize = item.fileSize
            if (expectedSize > 0 && destinationFile.length() < expectedSize) {
                failedFile = item.displayName
                failedReason = "File size mismatch: expected $expectedSize bytes, got ${destinationFile.length()} bytes"
                break
            }

            val writeTimeHash = contentHashes[item.destinationPath]
            if (writeTimeHash != null && writeTimeHash.isNotBlank()) {
                val postWriteHash = runCatching { FileChecksum.computeFileHash(destinationFile) }.getOrDefault("")
                if (postWriteHash.isNotBlank() && postWriteHash != writeTimeHash) {
                    failedFile = item.displayName
                    failedReason = "Content hash mismatch: file may be corrupted"
                    logManager?.error("TransferManager", "Verification failed for ${item.destinationPath}: write-time hash ${writeTimeHash.take(16)}... != post-write hash ${postWriteHash.take(16)}...")
                    break
                }
            }
        }

        return if (failedFile != null) {
            TransferVerificationStatus.Failed(failedFile, failedReason ?: "Unknown verification error")
        } else {
            TransferVerificationStatus.Verified
        }
    }

    private suspend fun transferSingleItem(
        item: TransferExecutionItem,
        @Suppress("UNUSED_PARAMETER") taskId: String,
        completedFiles: AtomicLong,
        completedBytes: AtomicLong,
        totalFiles: Int,
        computedTotalBytes: Long
    ): Boolean {
        val destFile = File(item.destinationPath)
        if (destFile.exists() && destFile.length() > 0L && item.fileSize > 0L && destFile.length() == item.fileSize) {
            logManager?.info("TransferManager", "Skipping already transferred file: ${item.destinationPath}")
            completedBytes.addAndGet(item.fileSize)
            completedFiles.incrementAndGet()
            totalTransferredBytes.set(completedBytes.get())
            updateBatchUiState(
                totalFiles = totalFiles,
                completedFiles = completedFiles.get().toInt(),
                transferredBytes = completedBytes.get(),
                totalBytes = computedTotalBytes,
                currentFile = item.displayName
            )
            return true
        }

        var currentFileTransferred = 0L
        val success = item.transferBlock { transferredForFile ->
            currentFileTransferred = transferredForFile.coerceAtLeast(0L)
            val aggregateTransferred = completedBytes.get() + currentFileTransferred
            totalTransferredBytes.set(aggregateTransferred)
            updateBatchUiState(
                totalFiles = totalFiles,
                completedFiles = completedFiles.get().toInt(),
                transferredBytes = aggregateTransferred,
                totalBytes = computedTotalBytes,
                currentFile = item.displayName
            )
        }

        if (success) {
            val fileBytes = resolveCompletedBytes(
                expectedBytes = item.fileSize,
                destinationPath = item.destinationPath,
                fallbackBytes = currentFileTransferred
            )
            completedBytes.addAndGet(fileBytes)
            completedFiles.incrementAndGet()
            totalTransferredBytes.set(completedBytes.get())
            updateBatchUiState(
                totalFiles = totalFiles,
                completedFiles = completedFiles.get().toInt(),
                transferredBytes = completedBytes.get(),
                totalBytes = computedTotalBytes,
                currentFile = item.displayName
            )
        }

        return success
    }

    private fun resolveStorageInfo(items: List<TransferExecutionItem>): StorageInfo? {
        val checker = storageChecker ?: return null
        val firstDestination = items.firstOrNull()?.destinationPath ?: return null
        val directory = File(firstDestination).parentFile ?: return null
        val requiredBytes = items.sumOf { it.fileSize.coerceAtLeast(0L) }
        return checker.getStorageInfo(directory, requiredBytes)
    }

    private fun resolveTaskTotalBytes(task: TransferTask, items: List<TransferExecutionItem>): Long {
        if (task.totalBytes > 0) {
            return task.totalBytes
        }

        val declaredBytes = items.sumOf { it.fileSize.coerceAtLeast(0L) }
        if (declaredBytes > 0) {
            return declaredBytes
        }

        return task.files.sumOf { path ->
            File(path).takeIf { it.exists() }?.length() ?: 0L
        }
    }

    private fun resolveCompletedBytes(
        expectedBytes: Long,
        destinationPath: String,
        fallbackBytes: Long
    ): Long {
        val actualBytes = File(destinationPath).takeIf { it.exists() }?.length() ?: 0L
        return when {
            actualBytes > 0 -> actualBytes
            expectedBytes > 0 -> expectedBytes
            else -> fallbackBytes
        }
    }

    private fun updateBatchUiState(
        totalFiles: Int,
        completedFiles: Int,
        transferredBytes: Long,
        totalBytes: Long,
        currentFile: String
    ) {
        val progress = computeProgress(transferredBytes, totalBytes, completedFiles, totalFiles)
        val speedBytes = sampleSpeedEMA(transferredBytes)
        val remainingSeconds = if (totalBytes > 0 && speedBytes > 0) {
            ((totalBytes - transferredBytes).coerceAtLeast(0L) / speedBytes).toLong()
        } else {
            0L
        }
        val status = TransferStatus.InProgress(progress, currentFile)

        _uiState.value = TransferUiState(
            progress = progress,
            currentFile = currentFile,
            totalFiles = totalFiles,
            completedFiles = completedFiles,
            transferredBytes = transferredBytes,
            totalBytes = totalBytes.coerceAtLeast(transferredBytes),
            speed = formatSpeed(speedBytes),
            remainingTime = formatTime(remainingSeconds),
            status = status,
            isEncrypted = encryptionManager?.isInitialized() == true,
            verificationStatus = _uiState.value.verificationStatus,
            storageInfo = _uiState.value.storageInfo,
            fileContentHashes = _uiState.value.fileContentHashes
        )
    }

    private fun sampleSpeedEMA(transferredBytes: Long): Double {
        val now = System.currentTimeMillis()
        val prevTime = lastSpeedSampleTime
        val prevBytes = lastSpeedSampleBytes
        lastSpeedSampleTime = now
        lastSpeedSampleBytes = transferredBytes

        if (prevTime <= 0L || now - prevTime < 200L) {
            val current = emaSpeedBytes.get()
            return if (current > 0) current.toDouble() else 0.0
        }

        val elapsedSec = (now - prevTime) / 1000.0
        val instantSpeed = (transferredBytes - prevBytes) / elapsedSec
        val prevEma = emaSpeedBytes.get().toDouble()
        val newEma = speedAlpha * instantSpeed + (1.0 - speedAlpha) * prevEma
        emaSpeedBytes.set(newEma.toLong())
        return newEma.coerceAtLeast(0.0)
    }

    private fun computeProgress(
        transferredBytes: Long,
        totalBytes: Long,
        completedFiles: Int,
        totalFiles: Int
    ): Int {
        if (totalBytes > 0) {
            return ((transferredBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
        }
        if (totalFiles > 0) {
            return ((completedFiles * 100) / totalFiles).coerceIn(0, 100)
        }
        return 0
    }

    private fun buildTransferFailureMessage(item: TransferExecutionItem, language: AppLanguage): String {
        val fileName = item.displayName.ifBlank { File(item.sourcePath).name.ifBlank { AppStrings.resolve(language, AppStringKey.TRANSFER_CURRENT_FILE) } }
        return when {
            cancelRequested -> AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED)
            item.sourcePath.startsWith("mtp/", ignoreCase = true) ->
                AppStrings.resolve(language, AppStringKey.TRANSFER_USB_READ_FAILED, fileName)
            item.sourcePath.startsWith("usbms/", ignoreCase = true) ->
                AppStrings.resolve(language, AppStringKey.TRANSFER_USB_STORAGE_READ_FAILED, fileName)
            else -> AppStrings.resolve(language, AppStringKey.TRANSFER_COPY_FAILED, fileName)
        }
    }

    private fun localizeTransferError(error: Throwable, language: AppLanguage): String {

        return when (error) {
            is InsufficientStorageException -> AppStrings.resolve(language, AppStringKey.TRANSFER_INSUFFICIENT_STORAGE)
            is TransferIntegrityException -> AppStrings.resolve(language, AppStringKey.TRANSFER_INTEGRITY_CHECK_FAILED)
            is java.io.IOException -> {


                val message = error.message.orEmpty()
                if (message.contains("cancel", ignoreCase = true)) {
                    AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED)
                } else {
                    val fallback = message.ifBlank { AppStrings.resolve(language, AppStringKey.COMMON_UNKNOWN_ERROR) }
                    AppStrings.resolve(language, AppStringKey.TRANSFER_FAILED_WITH_MESSAGE, fallback)
                }
            }
            else -> {
                val message = error.message.orEmpty()
                message.takeIf { containsCjk(it) } ?: run {
                    val fallback = message.ifBlank { AppStrings.resolve(language, AppStringKey.COMMON_UNKNOWN_ERROR) }
                    AppStrings.resolve(language, AppStringKey.TRANSFER_FAILED_WITH_MESSAGE, fallback)
                }
            }
        }
    }

    private fun localizeTransferError(message: String, language: AppLanguage): String {

        return when {
            message.contains("cancel", ignoreCase = true) -> AppStrings.resolve(language, AppStringKey.TRANSFER_CANCELLED)
            message.contains("Insufficient storage", ignoreCase = true) -> AppStrings.resolve(language, AppStringKey.TRANSFER_INSUFFICIENT_STORAGE)
            message.contains("hash", ignoreCase = true) -> AppStrings.resolve(language, AppStringKey.TRANSFER_INTEGRITY_CHECK_FAILED)
            else -> message.takeIf { containsCjk(it) } ?: run {
                val fallback = message.ifBlank { AppStrings.resolve(language, AppStringKey.COMMON_UNKNOWN_ERROR) }
                AppStrings.resolve(language, AppStringKey.TRANSFER_FAILED_WITH_MESSAGE, fallback)
            }
        }
    }

    private fun containsCjk(text: String): Boolean {
        return text.any { char -> char.code in 0x4E00..0x9FFF }
    }

    private fun formatSpeed(bytesPerSecond: Double): String {
        return bytesPerSecond.toLong().formatReadableSpeed()
    }

    private fun formatTime(seconds: Long): String {
        if (seconds <= 0) return "--:--"
        val min = seconds / 60
        val sec = seconds % 60
        return "%02d:%02d".format(min, sec)
    }
}
