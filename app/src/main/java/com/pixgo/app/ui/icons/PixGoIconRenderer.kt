package com.pixgo.app.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.R

object PixGoIconDefaults {
    private const val ROUNDED_SAFE_SCALE = 0.70f

    val DefaultSize: Dp = 25.dp

    fun roundedSafeContentSize(containerSize: Dp): Dp =
        containerSize * ROUNDED_SAFE_SCALE
}

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    allowPngTint: Boolean = true
) {
    val resolvedTint = if (tint == Color.Unspecified && imageVector.name !in BRAND_ASSET_NAMES) {
        MaterialTheme.colorScheme.primary
    } else {
        tint
    }
    val studioVector = studioIconFor(imageVector.name)
    if (studioVector != null) {
        androidx.compose.material3.Icon(studioVector, contentDescription, modifier, tint = resolvedTint)
        return
    }
    val pngIcon = pixGoPngResource(imageVector)
    if (pngIcon == null) {
        androidx.compose.material3.Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = resolvedTint
        )
    } else {
        Image(
            painter = painterResource(id = pngIcon.drawableRes),
            contentDescription = contentDescription,
            modifier = modifier.then(Modifier.size(PixGoIconDefaults.DefaultSize)),
            colorFilter = if (allowPngTint && resolvedTint != Color.Unspecified) {
                ColorFilter.tint(resolvedTint)
            } else {
                null
            }
        )
    }
}

private val BRAND_ASSET_NAMES = setOf("Logo", "LogoColor", "LogoMono", "Wordmark")

private data class PixGoPngIcon(
    @DrawableRes val drawableRes: Int
)

/**
 * Material 图标的名字带风格前缀（如 "Rounded.Home"、"AutoMirrored.Rounded.ArrowBack"），
 * 而下方映射表用裸名（如 "Home"）匹配。这里剥离前缀后再查表，使已打包的 PNG 图标真正生效。
 */
private fun pixGoPngResource(imageVector: ImageVector): PixGoPngIcon? {
    val bareName = imageVector.name
        .removePrefix("AutoMirrored.Rounded.")
        .removePrefix("Rounded.")
        .removePrefix("Filled.")
        .removePrefix("Outlined.")
    return when (bareName) {
        "Back", "ArrowBack" -> PixGoPngIcon(R.drawable.pixgo_png_back)
        "Home" -> PixGoPngIcon(R.drawable.pixgo_png_home)
        "Close" -> PixGoPngIcon(R.drawable.pixgo_png_close)
        "ChevronRight" -> PixGoPngIcon(R.drawable.pixgo_png_chevron_right)
        "ExpandMore" -> PixGoPngIcon(R.drawable.pixgo_png_expand_more)
        "Download" -> PixGoPngIcon(R.drawable.pixgo_png_download)
        "Delete", "DeleteSweep" -> PixGoPngIcon(R.drawable.pixgo_png_delete)
        "Refresh" -> PixGoPngIcon(R.drawable.pixgo_png_refresh)
        "Share" -> PixGoPngIcon(R.drawable.pixgo_png_share)
        "Copy", "ContentCopy" -> PixGoPngIcon(R.drawable.pixgo_png_copy)
        "SelectAll" -> PixGoPngIcon(R.drawable.pixgo_png_select_all)
        "Sort" -> PixGoPngIcon(R.drawable.pixgo_png_sort)
        "Filter", "FilterList" -> PixGoPngIcon(R.drawable.pixgo_png_filter)
        "Camera", "CameraDevice", "CameraAlt" -> PixGoPngIcon(R.drawable.pixgo_png_camera)
        "Photo" -> PixGoPngIcon(R.drawable.pixgo_png_photo)
        "PhotoLibrary" -> PixGoPngIcon(R.drawable.pixgo_png_photo_library)
        "Image" -> PixGoPngIcon(R.drawable.pixgo_png_image)
        "Video", "Videocam" -> PixGoPngIcon(R.drawable.pixgo_png_video)
        "Landscape" -> PixGoPngIcon(R.drawable.pixgo_png_landscape)
        "Folder" -> PixGoPngIcon(R.drawable.pixgo_png_folder)
        "FolderOpen" -> PixGoPngIcon(R.drawable.pixgo_png_folder_open)
        "Compress" -> PixGoPngIcon(R.drawable.pixgo_png_compress)
        "Check" -> PixGoPngIcon(R.drawable.pixgo_png_check)
        "CheckCircle" -> PixGoPngIcon(R.drawable.pixgo_png_check_circle)
        "Error" -> PixGoPngIcon(R.drawable.pixgo_png_error)
        "Warning" -> PixGoPngIcon(R.drawable.pixgo_png_warning)
        "Info" -> PixGoPngIcon(R.drawable.pixgo_png_info)
        "Usb" -> PixGoPngIcon(R.drawable.pixgo_png_usb)
        "Storage" -> PixGoPngIcon(R.drawable.pixgo_png_storage)
        "Battery", "BatteryStd" -> PixGoPngIcon(R.drawable.pixgo_png_battery)
        "Settings" -> PixGoPngIcon(R.drawable.pixgo_png_settings)
        "Security" -> PixGoPngIcon(R.drawable.pixgo_png_security)
        "Permission", "PermissionRequest" -> PixGoPngIcon(R.drawable.pixgo_png_permission)
        "Update", "SystemUpdate" -> PixGoPngIcon(R.drawable.pixgo_png_update)
        "Speed" -> PixGoPngIcon(R.drawable.pixgo_png_speed)
        "RotateLeft" -> PixGoPngIcon(R.drawable.pixgo_png_rotate_left)
        "RotateRight" -> PixGoPngIcon(R.drawable.pixgo_png_rotate_right)
        "Palette" -> PixGoPngIcon(R.drawable.pixgo_png_palette)
        "AppearanceSystem", "BrightnessAuto" -> PixGoPngIcon(R.drawable.pixgo_png_appearance_system)
        "AppearanceLight", "LightMode" -> PixGoPngIcon(R.drawable.pixgo_png_appearance_light)
        "AppearanceDark", "DarkMode" -> PixGoPngIcon(R.drawable.pixgo_png_appearance_dark)
        "Feedback", "Mail" -> PixGoPngIcon(R.drawable.pixgo_png_feedback)
        "Schedule" -> PixGoPngIcon(R.drawable.pixgo_png_schedule)
        "History" -> PixGoPngIcon(R.drawable.pixgo_png_history)
        "Event" -> PixGoPngIcon(R.drawable.pixgo_png_event)
        "List" -> PixGoPngIcon(R.drawable.pixgo_png_list)
        "Grid", "GridView" -> PixGoPngIcon(R.drawable.pixgo_png_grid)
        "Heart", "Favorite" -> PixGoPngIcon(R.drawable.pixgo_png_heart)
        "Acknowledgements" -> PixGoPngIcon(R.drawable.ic_pixgo_acknowledgements)
        "Sync" -> PixGoPngIcon(R.drawable.pixgo_png_sync)
        "Pause" -> PixGoPngIcon(R.drawable.pixgo_png_pause)
        "Play", "PlayArrow" -> PixGoPngIcon(R.drawable.pixgo_png_play)
        "Lock" -> PixGoPngIcon(R.drawable.pixgo_png_lock)
        "LockOpen" -> PixGoPngIcon(R.drawable.pixgo_png_lock_open)
        "Flight" -> PixGoPngIcon(R.drawable.pixgo_png_flight)
        "Logo", "LogoColor", "Wordmark" -> PixGoPngIcon(R.drawable.home_header_logo)
        "LogoMono" -> PixGoPngIcon(R.drawable.pixgo_png_logo_mono)
        else -> null
    }
}
