package com.pixgo.app.core.util

import java.util.Locale

private const val BYTE_UNITS = 1024L

fun Long.formatReadableSize(): String {
    val bytes = this
    if (bytes < BYTE_UNITS) return "$bytes B"
    val kb = bytes / BYTE_UNITS.toDouble()
    if (kb < BYTE_UNITS) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / BYTE_UNITS
    if (mb < BYTE_UNITS) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / BYTE_UNITS
    return String.format(Locale.US, "%.1f GB", gb)
}

fun Long.formatReadableSpeed(): String = "${this.formatReadableSize()}/s"
