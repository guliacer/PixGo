package com.pixgo.app.core.connection.usb

import android.hardware.usb.UsbDevice
import android.mtp.MtpConstants
import android.mtp.MtpObjectInfo
import com.pixgo.app.core.file.CameraFile
import java.util.Calendar
import java.util.TimeZone

internal fun buildMtpVirtualPath(
    objectHandle: Int,
    relativeSegments: List<String>
): String {
    return (listOf("mtp", objectHandle.toString()) + relativeSegments.filter { it.isNotBlank() })
        .joinToString("/")
}

internal fun parseMtpObjectHandle(path: String): Int? {
    val normalized = path.trim()
    if (!normalized.startsWith("mtp/")) return null
    val segments = normalized.split('/').filter { it.isNotBlank() }
    if (segments.size < 3) return null
    return segments.getOrNull(1)?.toIntOrNull()
}

internal fun buildUsbPtpVirtualPath(
    objectHandle: Int,
    relativeSegments: List<String>
): String {
    return (listOf("ptp", objectHandle.toString()) + relativeSegments.filter { it.isNotBlank() })
        .joinToString("/")
}

internal fun parseUsbPtpObjectHandle(path: String): Int? {
    val normalized = path.trim()
    if (!normalized.startsWith("ptp/")) return null
    val segments = normalized.split('/').filter { it.isNotBlank() }
    if (segments.size < 3) return null
    return segments.getOrNull(1)?.toIntOrNull()
}

internal fun mergeUsbBrowseFiles(
    primaryFiles: List<CameraFile>,
    supplementalFiles: List<CameraFile>
): List<CameraFile> {
    if (primaryFiles.isEmpty()) return supplementalFiles.sortedByDescending { it.modifiedTime }
    if (supplementalFiles.isEmpty()) return primaryFiles.sortedByDescending { it.modifiedTime }

    val merged = LinkedHashMap<String, CameraFile>()
    val aliases = mutableSetOf<String>()

    fun add(file: CameraFile) {
        val keys = usbBrowseFileKeys(file)
        if (keys.any { it in aliases }) return
        val primaryKey = keys.firstOrNull() ?: "identity:${System.identityHashCode(file)}"
        merged[primaryKey] = file
        aliases += keys
    }

    primaryFiles.forEach(::add)
    supplementalFiles.forEach(::add)

    return merged.values.sortedWith(
        compareByDescending<CameraFile> { it.modifiedTime }
            .thenBy { it.name.lowercase() }
            .thenBy { it.path.lowercase() }
    )
}

private fun usbBrowseFileKeys(file: CameraFile): List<String> {
    val normalizedPath = file.path.trim().trim('/').lowercase()
    val normalizedName = file.name.trim().lowercase()
    val keys = mutableListOf<String>()

    if (normalizedPath.isNotBlank()) {
        keys += "path:$normalizedPath"
    }
    parseMtpObjectHandle(file.path)?.let { keys += "mtp:$it" }
    parseUsbPtpObjectHandle(file.path)?.let { keys += "ptp:$it" }

    if (normalizedName.isNotBlank()) {
        val sizeKey = file.size.takeIf { it > 0L }?.toString() ?: "unknown"
        val modifiedKey = file.modifiedTime.takeIf { it > 0L }?.toString() ?: "unknown"
        val tailKey = normalizedPath.split('/').takeLast(3).joinToString("/")
        keys += "media:$normalizedName:$sizeKey:$modifiedKey"
        if (tailKey.isNotBlank()) {
            keys += "tail:$tailKey:$sizeKey"
        }
    }

    return keys.distinct()
}

internal fun normalizeMtpTimestamp(rawValue: Long): Long {
    if (rawValue <= 0L) return 0L
    return if (rawValue < 1_000_000_000_000L) rawValue * 1000L else rawValue
}

internal fun parseMtpDateTimeToMillis(rawValue: String): Long {
    val normalized = rawValue.trim().trimEnd('\u0000')
    val match = Regex("""^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})""")
        .find(normalized) ?: return 0L
    val year = match.groupValues[1].toIntOrNull() ?: return 0L
    val month = match.groupValues[2].toIntOrNull() ?: return 0L
    val day = match.groupValues[3].toIntOrNull() ?: return 0L
    val hour = match.groupValues[4].toIntOrNull() ?: return 0L
    val minute = match.groupValues[5].toIntOrNull() ?: return 0L
    val second = match.groupValues[6].toIntOrNull() ?: return 0L
    val timeZone = if (normalized.endsWith("Z", ignoreCase = true)) {
        TimeZone.getTimeZone("UTC")
    } else {
        TimeZone.getDefault()
    }
    return Calendar.getInstance(timeZone).run {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, second)
        timeInMillis
    }
}

internal fun isSupportedUsbMediaName(name: String): Boolean {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg",
        "arw", "srf", "sr2", "arq",
        "cr2", "cr3",
        "nef", "nrw",
        "orf", "raf",
        "pef", "rw2",
        "raw", "dng", "tiff", "tif",
        "heif", "heic",
        "mp4", "m4v", "mov", "avi", "mxf", "lrf", "lrv", "mts", "m2ts",
        "wmv", "3gp", "3g2", "mpg", "mpeg", "mkv", "webm", "flv", "ts", "vob" -> true
        else -> false
    }
}

internal fun hasAnyRealUsbFileName(files: List<CameraFile>): Boolean {
    return files.any { file -> !isPlaceholderUsbFileName(file.name) }
}

private fun isPlaceholderUsbFileName(fileName: String): Boolean {
    return PLACEHOLDER_USB_FILE_NAME.matches(fileName.trim())
}

internal fun buildDisplayDirectory(storageLabel: String, relativeDirectory: String): String {
    val normalizedStorage = storageLabel.trim()
    val normalizedDirectory = relativeDirectory.trim().trim('/')
    return when {
        normalizedStorage.isBlank() -> normalizedDirectory
        normalizedDirectory.isBlank() -> normalizedStorage
        else -> "$normalizedStorage/$normalizedDirectory"
    }
}

internal fun mtpBrowseDirectoryPriority(name: String): Int {
    val normalizedName = name.trim().uppercase()
    return when {
        mtpBrowseDirectoryDateKey(name) > 0 -> 1000
        normalizedName == "DCIM" -> 950
        Regex("""\d{3}[A-Z0-9_]{5}""").matches(normalizedName) -> 900
        normalizedName == "PRIVATE" || normalizedName == "MP_ROOT" ||
            normalizedName == "M4ROOT" || normalizedName == "CLIP" || normalizedName == "VIDEO" ||
            normalizedName == "MEDIA" || normalizedName == "DJI" ||
            normalizedName == "MOVIE" || normalizedName == "MOVIES" -> 700
        normalizedName == "MISC" || normalizedName == "AVF_INFO" -> 100
        normalizedName.isBlank() -> 0
        else -> 400
    }
}

internal fun mtpBrowseDirectoryDateKey(name: String): Int {
    val trimmedName = name.trim()
    val isoDateMatch = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(trimmedName)
    if (isoDateMatch != null) {
        return isoDateMatch.groupValues.drop(1).joinToString(separator = "").toIntOrNull() ?: 0
    }
    return Regex("""\d{8}""").matchEntire(trimmedName)?.value?.toIntOrNull() ?: 0
}

private fun sanitizeMtpPathSegment(rawValue: String): String {
    return rawValue.trim().replace('/', '_')
}

internal fun safeMtpObjectName(objectInfo: MtpObjectInfo, objectHandle: Int): String {
    return sanitizeMtpPathSegment(
        objectInfo.name.takeIf { it.isNotBlank() } ?: "object_$objectHandle"
    )
}

internal fun safeRawMtpObjectName(objectInfo: MtpRawObjectInfo, objectHandle: Int): String {
    return sanitizeMtpPathSegment(
        objectInfo.name.takeIf { it.isNotBlank() } ?: "object_$objectHandle"
    )
}

internal fun resolveMtpMediaFileName(
    objectInfo: MtpObjectInfo,
    objectName: String,
    objectHandle: Int,
    formatHint: Int = 0
): String? {
    val sanitizedName = sanitizeMtpPathSegment(
        objectName.takeIf { it.isNotBlank() } ?: "object_$objectHandle"
    )
    if (isSupportedUsbMediaName(sanitizedName)) {
        return sanitizedName
    }

    val inferredExtension = resolveMtpMediaExtension(
        objectFormat = objectInfo.format,
        formatHint = formatHint
    ) ?: if (formatHint != 0 && formatHint != MtpConstants.FORMAT_UNDEFINED) "BIN" else return null
    val baseName = sanitizedName
        .substringBeforeLast('.', sanitizedName)
        .ifBlank { "object_$objectHandle" }
    return "$baseName.$inferredExtension"
}

internal fun resolvePtpMediaFileName(
    objectName: String,
    objectHandle: Int,
    objectFormat: Int,
    formatHint: Int = 0
): String? {
    val sanitizedName = sanitizeMtpPathSegment(
        objectName.takeIf { it.isNotBlank() } ?: "object_$objectHandle"
    )
    if (isSupportedUsbMediaName(sanitizedName)) {
        return sanitizedName
    }

    val inferredExtension = resolveMtpMediaExtension(
        objectFormat = objectFormat,
        formatHint = formatHint
    ) ?: if (formatHint != 0 && formatHint != MtpConstants.FORMAT_UNDEFINED) "BIN" else return null
    val baseName = sanitizedName
        .substringBeforeLast('.', sanitizedName)
        .ifBlank { "object_$objectHandle" }
    return "$baseName.$inferredExtension"
}

internal fun buildMtpDeviceKey(device: UsbDevice): String {
    val serial = runCatching { device.serialNumber }.getOrNull().orEmpty()
    return listOf(
        device.vendorId.toString(),
        device.productId.toString(),
        serial.ifBlank { device.deviceName.orEmpty() }
    ).joinToString(":")
}

internal fun resolveMtpMediaExtension(
    objectFormat: Int,
    formatHint: Int = 0
): String? {
    return inferMtpMediaExtension(objectFormat) ?: inferMtpMediaExtension(formatHint)
}

internal fun inferMtpMediaExtension(format: Int): String? {
    return when (format) {
        MtpConstants.FORMAT_EXIF_JPEG,
        MtpConstants.FORMAT_JFIF -> "JPG"
        MtpConstants.FORMAT_TIFF_EP -> "ARW"
        MtpConstants.FORMAT_TIFF -> "TIF"
        MtpConstants.FORMAT_DNG -> "DNG"
        MtpConstants.FORMAT_DEFINED -> null
        0x3812 -> "HEIF"
        MtpConstants.FORMAT_MP4_CONTAINER -> "MP4"
        0x300D -> "MOV"
        MtpConstants.FORMAT_MPEG -> "MPG"
        MtpConstants.FORMAT_AVI -> "AVI"
        MtpConstants.FORMAT_WMV -> "WMV"
        MtpConstants.FORMAT_MP2 -> "MP2"
        MtpConstants.FORMAT_3GP_CONTAINER -> "3GP"
        MtpConstants.FORMAT_UNDEFINED_VIDEO -> "MP4"
        else -> null
    }
}

internal fun resolveZeroOffsetPartialCache(
    cachedBytes: ByteArray,
    maxBytes: Int,
    sourceSize: Long = 0L
): ByteArray? {
    if (maxBytes <= 0 || cachedBytes.isEmpty()) return null
    if (cachedBytes.size >= maxBytes) {
        return cachedBytes.copyOf(maxBytes)
    }
    val cacheCoversWholeSource = sourceSize > 0L && cachedBytes.size.toLong() >= sourceSize
    return if (cacheCoversWholeSource) cachedBytes else null
}

internal fun shouldReplacePartialObjectCache(
    existing: ByteArray?,
    candidate: ByteArray
): Boolean {
    return candidate.isNotEmpty() && (existing == null || candidate.size > existing.size)
}

internal fun shouldUseFullObjectPartialFallback(
    allowMtpDeviceFallback: Boolean,
    allowFullObjectFallback: Boolean,
    rawFirstDevice: Boolean
): Boolean {
    return allowMtpDeviceFallback && allowFullObjectFallback && !rawFirstDevice
}

private val PLACEHOLDER_USB_FILE_NAME = Regex("""object_\d+\.[A-Za-z0-9]+""")
