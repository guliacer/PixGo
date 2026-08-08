package com.pixgo.app.core.file

import androidx.compose.runtime.Immutable
import android.os.StatFs
import android.os.storage.StorageManager
import com.pixgo.app.core.util.formatReadableSize
import java.io.File

enum class StorageWarningLevel {
    OK,
    LOW,
    CRITICAL
}

@Immutable
data class StorageInfo(
    val availableBytes: Long,
    val totalBytes: Long,
    val requiredBytes: Long,
    val isSufficient: Boolean,
    val warningLevel: StorageWarningLevel
) {
    val availableGB: Double get() = availableBytes / (1024.0 * 1024.0 * 1024.0)
    val totalGB: Double get() = totalBytes / (1024.0 * 1024.0 * 1024.0)
    val usagePercent: Int get() = if (totalBytes > 0) ((totalBytes - availableBytes) * 100 / totalBytes).toInt() else 0
}

object StorageChecker {

    private const val LOW_THRESHOLD_RATIO = 0.20f
    private const val CRITICAL_THRESHOLD_RATIO = 0.05f
    private const val CRITICAL_ABSOLUTE_BYTES = 100L * 1024 * 1024

    fun getAvailableBytes(directory: File): Long {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val stat = StatFs(directory.absolutePath)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    fun getAllocatableBytes(storageManager: StorageManager?): Long {
        return try {
            storageManager?.getAllocatableBytes(StorageManager.UUID_DEFAULT) ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    fun getTotalBytes(directory: File): Long {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val stat = StatFs(directory.absolutePath)
        return stat.blockCountLong * stat.blockSizeLong
    }

    fun hasSufficientSpace(directory: File, requiredBytes: Long, bufferRatio: Float = 0.1f): Boolean {
        val availableBytes = getAvailableBytes(directory)
        val bufferedRequired = (requiredBytes * (1.0f + bufferRatio)).toLong()
        return availableBytes >= bufferedRequired
    }

    fun hasSufficientSpaceWithStorageManager(
        storageManager: StorageManager?,
        directory: File,
        requiredBytes: Long,
        bufferRatio: Float = 0.1f
    ): Boolean {
        val allocatable = getAllocatableBytes(storageManager)
        if (allocatable >= 0) {
            val bufferedRequired = (requiredBytes * (1.0f + bufferRatio)).toLong()
            return allocatable >= bufferedRequired
        }
        return hasSufficientSpace(directory, requiredBytes, bufferRatio)
    }

    fun getStorageInfo(directory: File, requiredBytes: Long = 0L): StorageInfo {
        val availableBytes = getAvailableBytes(directory)
        val totalBytes = getTotalBytes(directory)
        val isSufficient = if (requiredBytes > 0) {
            hasSufficientSpace(directory, requiredBytes)
        } else {
            true
        }
        val warningLevel = resolveWarningLevel(availableBytes, totalBytes)

        return StorageInfo(
            availableBytes = availableBytes,
            totalBytes = totalBytes,
            requiredBytes = requiredBytes,
            isSufficient = isSufficient,
            warningLevel = warningLevel
        )
    }

    private fun resolveWarningLevel(availableBytes: Long, totalBytes: Long): StorageWarningLevel {
        if (availableBytes <= CRITICAL_ABSOLUTE_BYTES) {
            return StorageWarningLevel.CRITICAL
        }
        if (totalBytes <= 0) return StorageWarningLevel.OK
        val ratio = availableBytes.toFloat() / totalBytes.toFloat()
        return when {
            ratio <= CRITICAL_THRESHOLD_RATIO -> StorageWarningLevel.CRITICAL
            ratio <= LOW_THRESHOLD_RATIO -> StorageWarningLevel.LOW
            else -> StorageWarningLevel.OK
        }
    }

    fun formatBytes(bytes: Long): String {
        return bytes.formatReadableSize()
    }
}
