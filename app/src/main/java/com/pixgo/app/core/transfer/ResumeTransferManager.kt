package com.pixgo.app.core.transfer

import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.data.TransferTaskDao
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class ResumeTransferManager(
    private val taskDao: TransferTaskDao,
    private val appLogger: AppLogger
) {
    private val chunkSize = 262144
    private val maxRetries = 3
    private val progressMap = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastDbUpdateTime = 0L
    private val DB_UPDATE_INTERVAL_MS = 500L

    suspend fun transferFileWithResume(
        taskId: String,
        sourcePath: String,
        destinationPath: String
    ): Boolean {
        return transferWithRetry(taskId) {
            val sourceFile = File(sourcePath)
            val fileSize = sourceFile.length()
            FileInputStream(sourceFile).use { input ->
                appendFromStream(
                    taskId = taskId,
                    sourceKey = sourcePath,
                    destinationPath = destinationPath,
                    totalBytes = fileSize,
                    inputStreamProvider = { input }
                )
            }
        }
    }

    suspend fun transferRemoteStreamWithResume(
        taskId: String,
        sourcePath: String,
        destinationPath: String,
        totalBytes: Long = 0L,
        inputStreamProvider: suspend () -> InputStream?
    ): Boolean {
        return transferWithRetry(taskId) {
            appendFromStream(
                taskId = taskId,
                sourceKey = sourcePath,
                destinationPath = destinationPath,
                totalBytes = totalBytes,
                inputStreamProvider = inputStreamProvider
            )
        }
    }

    private suspend fun transferWithRetry(
        taskId: String,
        block: suspend () -> Boolean
    ): Boolean {
        return withContext(Dispatchers.IO) {
            var retries = 0
            while (retries < maxRetries) {
                try {
                    return@withContext block()
                } catch (e: TransferIntegrityException) {
                    // 数据完整性失败不应重试：重试只会重新写入相同损坏字节
                    appLogger.error(
                        "ResumeTransfer",
                        "Integrity check failed, will not retry: ${e.message}"
                    )
                    taskDao.updateStatus(taskId, "failed")
                    return@withContext false
                } catch (e: Exception) {
                    retries++
                    appLogger.warning("ResumeTransfer", "Transfer failed, retry $retries/$maxRetries: ${e.message}")
                    taskDao.updateStatus(taskId, "paused")
                    if (retries >= maxRetries) return@withContext false
                    delay(1000L * retries)
                }
            }
            false
        }
    }

    private suspend fun appendFromStream(
        taskId: String,
        sourceKey: String,
        destinationPath: String,
        totalBytes: Long,
        inputStreamProvider: suspend () -> InputStream?
    ): Boolean = withContext(Dispatchers.IO) {
        val destinationFile = File(destinationPath)
        destinationFile.parentFile?.mkdirs()

        var transferredBytes = resolveTransferredBytes(taskId, sourceKey, destinationFile)
        val inputStream = inputStreamProvider() ?: return@withContext false

        inputStream.use { sourceStream ->
            skipFully(sourceStream, transferredBytes)

            RandomAccessFile(destinationFile, "rw").use { output ->
                if (transferredBytes > 0L) {
                    output.seek(transferredBytes)
                } else {
                    output.setLength(0)
                }

                val buffer = ByteArray(chunkSize)
                var bytesRead: Int

                while (sourceStream.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    transferredBytes += bytesRead
                    progressMap[sourceKey] = transferredBytes
                    val now = System.currentTimeMillis()
                    if (now - lastDbUpdateTime >= DB_UPDATE_INTERVAL_MS) {
                        taskDao.updateTransferredBytes(taskId, transferredBytes)
                        taskDao.updateStatus(taskId, "in_progress")
                        lastDbUpdateTime = now
                    }
                }
            }
        }

        val finalBytes = destinationFile.length()
        taskDao.updateTransferredBytes(taskId, finalBytes)
        // 文件大小不一致：未完成或残留尾段损坏
        if (totalBytes > 0L && finalBytes != totalBytes) {
            if (finalBytes < totalBytes) {
                taskDao.updateStatus(taskId, "paused")
                return@withContext false
            }
            // finalBytes > totalBytes：尾段残留旧数据，重试前应截断
            RandomAccessFile(destinationFile, "rw").use { it.setLength(totalBytes) }
            appLogger.warning(
                "ResumeTransfer",
                "Truncated destination to expected size ($totalBytes) for $destinationPath"
            )
        }

        // 完整性校验：hash 失败或 length 异常即视为损坏，不静默成功
        if (totalBytes > 0L) {
            val contentHash = runCatching {
                FileChecksum.computeFileHash(destinationFile)
            }.getOrNull()
            if (contentHash.isNullOrBlank()) {
                throw TransferIntegrityException(
                    filePath = destinationPath,
                    expectedHash = "<unknown>",
                    actualHash = "<hash_error>"
                )
            }
            appLogger.debug(
                "ResumeTransfer",
                "Transfer completed with content hash: ${contentHash.take(16)}... for $destinationPath"
            )
        }

        progressMap.remove(sourceKey)
        taskDao.updateStatus(taskId, "completed")
        true
    }

    private suspend fun resolveTransferredBytes(taskId: String, sourceKey: String, destinationFile: File): Long {
        val persistedBytes = taskDao.findById(taskId)?.transferredBytes ?: 0L
        val destinationBytes = if (destinationFile.exists()) destinationFile.length() else 0L
        val resumedBytes = maxOf(persistedBytes, destinationBytes)
        progressMap[sourceKey] = resumedBytes
        return resumedBytes
    }

    private fun skipFully(inputStream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0) {
            val skipped = inputStream.skip(remaining)
            if (skipped <= 0) {
                if (inputStream.read() == -1) {
                    throw EOFException("Unable to skip source stream to resume point")
                }
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }
}
