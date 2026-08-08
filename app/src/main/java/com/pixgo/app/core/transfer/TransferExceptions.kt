package com.pixgo.app.core.transfer

import com.pixgo.app.core.util.formatReadableSize

class InsufficientStorageException(
    val requiredBytes: Long,
    val availableBytes: Long
) : Exception(
    "Insufficient storage: required ${requiredBytes.formatReadableSize()}, available ${availableBytes.formatReadableSize()}"
)

class TransferIntegrityException(
    val filePath: String,
    val expectedHash: String,
    val actualHash: String
) : Exception(
    "Transfer integrity check failed for $filePath: expected hash ${expectedHash.take(16)}..., actual ${actualHash.take(16)}..."
)
