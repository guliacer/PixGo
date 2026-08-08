package com.pixgo.app.core.transfer

import com.pixgo.app.data.TransferTaskRecord
import java.io.File

enum class TransferTaskKind {
    MANUAL_TRANSFER,
    FTP_RECEIVE,
    GENERIC
}

data class TransferRetryEligibility(
    val available: Boolean,
    val reason: String? = null
)

data class TransferResumeEligibility(
    val available: Boolean,
    val reason: String? = null
)

fun resolveTransferTaskKind(record: TransferTaskRecord): TransferTaskKind {
    val normalizedLabel = record.taskLabel.trim()
    val normalizedSourceType = record.sourceConnectionType.trim().uppercase()

    return when {
        normalizedSourceType == "FTP" -> TransferTaskKind.FTP_RECEIVE
        normalizedLabel.contains("Batch file transfer", ignoreCase = true) ||
            normalizedLabel.contains("Manual transfer", ignoreCase = true) -> TransferTaskKind.MANUAL_TRANSFER
        else -> TransferTaskKind.GENERIC
    }
}

fun resolveTransferDisplayTitle(record: TransferTaskRecord): String {
    val title = record.taskLabel.trim()
    val taskKind = resolveTransferTaskKind(record)
    if (title.isBlank() && taskKind != TransferTaskKind.GENERIC) {
        return defaultTransferDisplayTitle(taskKind)
    }
    if (
        title.isNotBlank() &&
        !title.equals("Batch file transfer", ignoreCase = true) &&
        !title.equals("Manual transfer", ignoreCase = true) &&
        !title.isLegacyOneShotImportLabel()
    ) {
        return title
    }

    val preferredPaths = record.destinationPaths.ifEmpty { record.filePaths }
        .map { it.trim() }
        .filter { it.isNotBlank() }
    if (preferredPaths.isNotEmpty()) {
        val firstName = File(preferredPaths.first()).name.ifBlank { preferredPaths.first() }
        return if (preferredPaths.size == 1) firstName else "$firstName +${preferredPaths.size - 1}"
    }

    return defaultTransferDisplayTitle(taskKind)
}

fun resolveTransferRetryEligibility(record: TransferTaskRecord): TransferRetryEligibility {
    if (!record.recoverable) {
        return TransferRetryEligibility(
            available = false,
            reason = "This transfer was recorded as non-recoverable."
        )
    }

    if (record.status !in setOf("failed", "paused")) {
        return TransferRetryEligibility(
            available = false,
            reason = "Only failed or paused transfers can be retried."
        )
    }

    if (resolveTransferTaskKind(record) == TransferTaskKind.FTP_RECEIVE) {
        return TransferRetryEligibility(
            available = false,
            reason = "FTP receive sessions cannot be retried from transfer history."
        )
    }

    if (record.filePaths.isEmpty()) {
        return TransferRetryEligibility(
            available = false,
            reason = "This transfer snapshot is missing source files and cannot be retried."
        )
    }

    if (record.destinationPaths.isEmpty() || record.destinationPaths.size < record.filePaths.size) {
        return TransferRetryEligibility(
            available = false,
            reason = "This transfer snapshot is incomplete and cannot be retried safely."
        )
    }

    return TransferRetryEligibility(available = true)
}

fun resolveTransferResumeEligibility(record: TransferTaskRecord): TransferResumeEligibility {
    if (!record.recoverable) {
        return TransferResumeEligibility(
            available = false,
            reason = "This transfer was recorded as non-recoverable."
        )
    }

    if (record.status !in setOf("pending", "in_progress", "paused")) {
        return TransferResumeEligibility(
            available = false,
            reason = "Only pending, in-progress, or paused transfers can resume automatically."
        )
    }

    if (resolveTransferTaskKind(record) == TransferTaskKind.FTP_RECEIVE) {
        return TransferResumeEligibility(
            available = false,
            reason = "FTP receive sessions cannot resume automatically from transfer history."
        )
    }

    if (record.filePaths.isEmpty()) {
        return TransferResumeEligibility(
            available = false,
            reason = "This transfer snapshot is missing source files and cannot resume."
        )
    }

    if (record.destinationPaths.isEmpty() || record.destinationPaths.size < record.filePaths.size) {
        return TransferResumeEligibility(
            available = false,
            reason = "This transfer snapshot is incomplete and cannot resume safely."
        )
    }

    return TransferResumeEligibility(available = true)
}

private fun defaultTransferDisplayTitle(taskKind: TransferTaskKind): String {
    return when (taskKind) {
        TransferTaskKind.FTP_RECEIVE -> "FTP receive import"
        TransferTaskKind.MANUAL_TRANSFER -> "Manual transfer"
        TransferTaskKind.GENERIC -> "Transfer task"
    }
}

private fun String.isLegacyOneShotImportLabel(): Boolean {
    val normalized = trim()
    return listOf("capture", "auto", "import").all { token ->
        normalized.contains(token, ignoreCase = true)
    }
}
