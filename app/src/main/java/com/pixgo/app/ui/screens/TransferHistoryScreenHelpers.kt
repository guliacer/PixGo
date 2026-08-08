package com.pixgo.app.ui.screens

import com.pixgo.app.core.transfer.TransferTaskKind
import com.pixgo.app.data.TransferTaskRecord

internal fun buildTransferHistorySourceSummary(record: TransferTaskRecord): String {
    val sourceType = record.sourceConnectionType.toHistoryConnectionLabel()
    val sourceAddress = record.sourceCameraAddress.trim()

    return when {
        sourceType.isNotBlank() && sourceAddress.isNotBlank() -> "Source: $sourceType | $sourceAddress"
        sourceType.isNotBlank() -> "Source: $sourceType"
        sourceAddress.isNotBlank() -> sourceAddress
        else -> ""
    }
}

internal fun TransferTaskKind.toHistoryLabel(): String {
    return when (this) {
        TransferTaskKind.MANUAL_TRANSFER -> "Manual transfer"
        TransferTaskKind.FTP_RECEIVE -> "FTP receive import"
        TransferTaskKind.GENERIC -> "Transfer task"
    }
}

private fun String.toHistoryConnectionLabel(): String {
    val normalized = trim()
    return when (normalized.uppercase()) {
        "USB" -> "USB"
        "FTP" -> "FTP"
        else -> normalized
    }
}
