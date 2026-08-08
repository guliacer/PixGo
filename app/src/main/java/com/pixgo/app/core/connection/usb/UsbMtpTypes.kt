package com.pixgo.app.core.connection.usb

internal data class MtpHandleCandidate(
    val handle: Int,
    val formatHint: Int = 0
)

internal data class MtpFastBrowseResult(
    val addedCount: Int = 0,
    val coveredAllObjects: Boolean = false
)
