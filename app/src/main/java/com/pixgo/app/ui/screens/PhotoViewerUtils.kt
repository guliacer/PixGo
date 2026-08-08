@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pixgo.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.core.util.toDateTimeText
import com.pixgo.app.core.util.toFullDateTimeText
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.viewmodel.PhotoViewerPageUiState

@Composable
internal fun formatMetaLine(item: PhotoViewerPageUiState): String {
    val timestamp = item.captureTime.takeIf { it > 0L } ?: item.modifiedTime
    val formattedTime = if (timestamp > 0L) {
        timestamp.toDateTimeText()
    } else {
        localizedText("未知时间", "Unknown time", "不明な時間")
    }

    return buildString {
        append(item.size.formatReadableSize())
        if (item.width > 0 && item.height > 0) {
            append("  |  ")
            append("${item.width} x ${item.height}")
        }
        append("  |  ")
        append(formattedTime)
        if (item.isRawPreview) {
            append("  |  ")
            append(localizedText("RAW 预览", "RAW preview", "RAWプレビュー"))
        }
    }
}

@Composable
internal fun formatUsbOriginalLine(item: PhotoViewerPageUiState): String {
    val dimensions = if (item.width > 0 && item.height > 0) {
        "${item.width} x ${item.height}"
    } else {
        localizedText("尺寸待定", "Size pending", "サイズ保留中")
    }
    val fileSize = if (item.size > 0L) item.size.formatReadableSize() else localizedText("文件大小待定", "File size pending", "ファイルサイズ保留中")
    return localizedText("图像尺寸: $dimensions  |  文件大小: $fileSize", "Image size: $dimensions  |  File size: $fileSize", "画像サイズ: $dimensions  |  ファイルサイズ: $fileSize")
}

@Composable
internal fun FileType.localizedDisplayName(): String {
    return when (this) {
        FileType.JPEG -> "JPEG"
        FileType.RAW -> "RAW"
        FileType.VIDEO -> localizedText("视频", "Video", "動画")
        FileType.OTHER -> localizedText("文件", "File", "ファイル")
    }
}

internal fun Long.toReadableDate(): String {
    return if (this > 0L) {
        this.toFullDateTimeText()
    } else {
        "--"
    }
}

internal fun resolvePhotoViewerDisplayRotation(
    manualRotationDegrees: Float,
    imageAspectRatio: Float,
    viewportAspectRatio: Float,
    autoRotateLandscape: Boolean
): Float {
    val normalizedRotation = manualRotationDegrees.normalizeDegrees()
    val autoRotation = if (autoRotateLandscape && shouldAutoRotateLandscapeForLargePreview(imageAspectRatio, viewportAspectRatio)) {
        90f
    } else {
        0f
    }
    return (normalizedRotation + autoRotation).normalizeDegrees()
}

internal fun shouldAutoRotateLandscapeForLargePreview(
    imageAspectRatio: Float,
    viewportAspectRatio: Float
): Boolean {
    return imageAspectRatio > 1.05f && viewportAspectRatio < 0.95f
}

private fun Float.normalizeDegrees(): Float {
    return ((this % 360f) + 360f) % 360f
}

internal fun Float.isQuarterTurn(): Boolean {
    val normalized = ((this % 360f) + 360f) % 360f
    return normalized == 90f || normalized == 270f
}

internal fun PhotoViewerPageUiState.usesCameraActionOverlay(): Boolean {
    return sourceConnectionType.equals("USB", ignoreCase = true) ||
        filePath.startsWith("ptp/", ignoreCase = true) ||
        filePath.startsWith("mtp/", ignoreCase = true) ||
        filePath.startsWith("usbms/", ignoreCase = true)
}

internal fun PhotoViewerPageUiState.shouldAutoRotateTransferredHistoryImage(): Boolean {
    return !usesCameraActionOverlay() &&
        sourceConnectionType.isBlank() &&
        sourceCameraAddress.isBlank() &&
        sourceObjectId.isBlank() &&
        filePath.isLikelyLocalFilePath()
}

private fun String.isLikelyLocalFilePath(): Boolean {
    return startsWith("/") || length >= 3 && this[1] == ':' && (this[2] == '\\' || this[2] == '/')
}

internal fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
