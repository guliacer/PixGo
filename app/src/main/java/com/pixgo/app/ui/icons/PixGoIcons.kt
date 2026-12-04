package com.pixgo.app.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object PixGoIcons {
    val Visibility = namedIcon("Visibility")
    val VisibilityOff = namedIcon("VisibilityOff")
    val MoreHoriz = namedIcon("MoreHoriz")
    val TextModel = namedIcon("TextModel")
    val Home = Icons.Rounded.Home
    val Settings = Icons.Rounded.Settings
    val Refresh = Icons.Rounded.Refresh
    val Close = Icons.Rounded.Close
    val Back = namedIcon("ArrowBack")
    val ArrowBack = namedIcon("ArrowBack")

    val Usb = namedIcon("Usb")
    val Camera = namedIcon("CameraAlt")
    val CameraDevice = namedIcon("CameraAlt")
    val Photo = namedIcon("Photo")
    val PhotoLibrary = namedIcon("PhotoLibrary")
    val Video = namedIcon("Videocam")
    val Videocam = namedIcon("Videocam")
    val Image = namedIcon("Image")
    val Raw = namedIcon("CameraAlt")

    val Download = namedIcon("Download")
    val Compress = namedIcon("Compress")
    val Sync = namedIcon("Sync")
    val Pause = namedIcon("Pause")
    val Play = Icons.Rounded.PlayArrow
    val PlayArrow = Icons.Rounded.PlayArrow
    val CheckCircle = Icons.Rounded.CheckCircle
    val Error = namedIcon("Error")

    val Folder = namedIcon("Folder")
    val FolderOpen = namedIcon("FolderOpen")
    val Delete = Icons.Outlined.Delete
    val ClearRecords = namedIcon("DeleteSweep")
    val SelectAll = namedIcon("SelectAll")
    val AddCircle = Icons.Rounded.AddCircle
    val Sort = namedIcon("Sort")
    val Filter = namedIcon("Filter")

    val Storage = namedIcon("Storage")
    val Speed = namedIcon("Speed")
    val Battery = namedIcon("Battery")
    val Security = namedIcon("Security")
    val Permission: ImageVector = ImageVector.Builder(
        name = "PermissionRequest",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.65f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(6.2f, 3.2f)
            horizontalLineTo(14.3f)
            lineTo(18.8f, 7.7f)
            verticalLineTo(19.7f)
            horizontalLineTo(6.2f)
            close()
        }
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.65f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(14.3f, 3.4f)
            verticalLineTo(7.8f)
            horizontalLineTo(18.7f)
        }
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.45f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(8.8f, 10.3f)
            horizontalLineTo(12.2f)
            moveTo(8.8f, 13.5f)
            horizontalLineTo(11.4f)
        }
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.55f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(16.2f, 13.4f)
            curveTo(17.3f, 13.4f, 18.2f, 12.5f, 18.2f, 11.4f)
            curveTo(18.2f, 10.3f, 17.3f, 9.4f, 16.2f, 9.4f)
            curveTo(15.1f, 9.4f, 14.2f, 10.3f, 14.2f, 11.4f)
            curveTo(14.2f, 12.5f, 15.1f, 13.4f, 16.2f, 13.4f)
            close()
            moveTo(12.8f, 20.6f)
            verticalLineTo(18.8f)
            curveTo(12.8f, 16.9f, 14.3f, 15.5f, 16.2f, 15.5f)
            curveTo(18.1f, 15.5f, 19.6f, 16.9f, 19.6f, 18.8f)
            verticalLineTo(20.6f)
        }
    }.build()
    val Info = Icons.Rounded.Info
    val Star = Icons.Rounded.Star
    val StarBorder = starBorderVector()
    val Share = Icons.Rounded.Share
    val RotateLeft = namedIcon("RotateLeft")
    val RotateRight = namedIcon("RotateRight")

    val Check = Icons.Rounded.Check
    val ChevronRight = namedIcon("ChevronRight")
    val ExpandMore = namedIcon("ExpandMore")
    val Schedule = namedIcon("Schedule")
    val Landscape = namedIcon("Landscape")
    val Event = namedIcon("Event")
    val Flight = namedIcon("Flight")
    val CameraAlt = namedIcon("CameraAlt")
    val List = namedIcon("List")
    val Grid = namedIcon("GridView")
    val GridView = namedIcon("GridView")
    val ArrowUpward = arrowUpwardVector()
    val ArrowDownward = arrowDownwardVector()
    val Lock = Icons.Rounded.Lock
    val LockOpen = namedIcon("LockOpen")
    val Warning = Icons.Rounded.Warning
    val Edit = Icons.Rounded.Edit
    val Palette = namedIcon("Palette")
    val DarkMode = namedIcon("DarkMode")
    val LightMode = namedIcon("LightMode")
    val BrightnessAuto = namedIcon("BrightnessAuto")
    val History = namedIcon("History")
    val ContentCopy = namedIcon("ContentCopy")
    val Copy = namedIcon("ContentCopy")
    val Email = namedIcon("Mail")
    val Feedback = namedIcon("Mail")
    val Update = namedIcon("SystemUpdate")
    val Heart = Icons.Rounded.Favorite
    val Acknowledgements: ImageVector = namedIcon("Acknowledgements")
    val Duplicate = namedIcon("ContentCopy")

    val AppearanceSystem: ImageVector = BrightnessAuto
    val AppearanceLight: ImageVector = LightMode
    val AppearanceDark: ImageVector = DarkMode

    val GitHub: ImageVector = ImageVector.Builder(
        name = "GitHub",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(12f, 0.297f)
            curveTo(5.37f, 0.297f, 0f, 5.67f, 0f, 12.297f)
            curveTo(0f, 17.6f, 3.438f, 22.097f, 8.205f, 23.682f)
            curveToRelative(0.6f, 0.113f, 0.82f, -0.258f, 0.82f, -0.577f)
            curveToRelative(0f, -0.285f, -0.01f, -1.04f, -0.015f, -2.04f)
            curveToRelative(-3.338f, 0.724f, -4.042f, -1.61f, -4.042f, -1.61f)
            curveToRelative(-0.546f, -1.385f, -1.335f, -1.755f, -1.335f, -1.755f)
            curveToRelative(-1.087f, -0.744f, 0.084f, -0.729f, 0.084f, -0.729f)
            curveToRelative(1.205f, 0.084f, 1.838f, 1.236f, 1.838f, 1.236f)
            curveToRelative(1.07f, 1.835f, 2.809f, 1.305f, 3.495f, 0.998f)
            curveToRelative(0.108f, -0.776f, 0.418f, -1.305f, 0.762f, -1.605f)
            curveToRelative(-2.665f, -0.3f, -5.466f, -1.332f, -5.466f, -5.93f)
            curveToRelative(0f, -1.31f, 0.465f, -2.38f, 1.235f, -3.22f)
            curveToRelative(-0.135f, -0.303f, -0.54f, -1.523f, 0.105f, -3.176f)
            curveToRelative(0f, 0f, 1.005f, -0.322f, 3.3f, 1.23f)
            curveToRelative(0.96f, -0.267f, 1.98f, -0.399f, 3f, -0.405f)
            curveToRelative(1.02f, 0.006f, 2.04f, 0.138f, 3f, 0.405f)
            curveToRelative(2.28f, -1.552f, 3.285f, -1.23f, 3.285f, -1.23f)
            curveToRelative(0.645f, 1.653f, 0.24f, 2.873f, 0.12f, 3.176f)
            curveToRelative(0.765f, 0.84f, 1.23f, 1.91f, 1.23f, 3.22f)
            curveToRelative(0f, 4.61f, -2.805f, 5.625f, -5.475f, 5.92f)
            curveToRelative(0.42f, 0.36f, 0.81f, 1.096f, 0.81f, 2.22f)
            curveToRelative(0f, 1.606f, -0.015f, 2.896f, -0.015f, 3.286f)
            curveToRelative(0f, 0.315f, 0.21f, 0.69f, 0.825f, 0.57f)
            curveTo(20.565f, 22.092f, 24f, 17.592f, 24f, 12.297f)
            curveTo(24f, 5.67f, 18.627f, 0.297f, 12f, 0.297f)
            close()
        }
    }.build()

    // These names are rendered by PixGoIconRenderer with the existing brand assets.
    val Logo: ImageVector = namedIcon("Logo")
    val LogoColor: ImageVector = namedIcon("LogoColor")
    val LogoMono: ImageVector = namedIcon("LogoMono")
    val Wordmark: ImageVector = namedIcon("Wordmark")
}

// 以下三个图标原本来自 material-icons-extended（core 不包含）。移除 extended 依赖后，
// 用官方 Material 图标的路径数据内联为 ImageVector，保证外观与之前完全一致。
// 路径数据取自 androidx material-icons-extended:1.7.8 字节码反编译，未改动参数。
private fun arrowUpwardVector(): ImageVector = ImageVector.Builder(
    name = "Rounded.ArrowUpward",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.NonZero
    ) {
        moveTo(13f, 19f)
        verticalLineTo(7.83f)
        lineToRelative(4.88f, 4.88f)
        curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0f)
        curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
        lineToRelative(-6.59f, -6.59f)
        curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
        lineToRelative(-6.6f, 6.58f)
        curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
        curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
        lineTo(11f, 7.83f)
        verticalLineTo(19f)
        curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
        reflectiveCurveToRelative(1f, -0.45f, 1f, -1f)
        close()
    }
}.build()

private fun arrowDownwardVector(): ImageVector = ImageVector.Builder(
    name = "Rounded.ArrowDownward",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.NonZero
    ) {
        moveTo(11f, 5f)
        verticalLineToRelative(11.17f)
        lineToRelative(-4.88f, -4.88f)
        curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.42f, 0f)
        curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
        lineToRelative(6.59f, 6.59f)
        curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
        lineToRelative(6.59f, -6.59f)
        curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
        curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
        lineTo(13f, 16.17f)
        verticalLineTo(5f)
        curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
        reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
        close()
    }
}.build()

private fun starBorderVector(): ImageVector = ImageVector.Builder(
    name = "Rounded.StarBorder",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.NonZero
    ) {
        moveTo(19.65f, 9.04f)
        lineToRelative(-4.84f, -0.42f)
        lineToRelative(-1.89f, -4.45f)
        curveToRelative(-0.34f, -0.81f, -1.5f, -0.81f, -1.84f, 0f)
        lineTo(9.19f, 8.63f)
        lineToRelative(-4.83f, 0.41f)
        curveToRelative(-0.88f, 0.07f, -1.24f, 1.17f, -0.57f, 1.75f)
        lineToRelative(3.67f, 3.18f)
        lineToRelative(-1.1f, 4.72f)
        curveToRelative(-0.2f, 0.86f, 0.73f, 1.54f, 1.49f, 1.08f)
        lineToRelative(4.15f, -2.5f)
        lineToRelative(4.15f, 2.51f)
        curveToRelative(0.76f, 0.46f, 1.69f, -0.22f, 1.49f, -1.08f)
        lineToRelative(-1.1f, -4.73f)
        lineToRelative(3.67f, -3.18f)
        curveToRelative(0.67f, -0.58f, 0.32f, -1.68f, -0.56f, -1.75f)
        close()
        moveTo(12f, 15.4f)
        lineToRelative(-3.76f, 2.27f)
        lineToRelative(1f, -4.28f)
        lineToRelative(-3.32f, -2.88f)
        lineToRelative(4.38f, -0.38f)
        lineTo(12f, 6.1f)
        lineToRelative(1.71f, 4.04f)
        lineToRelative(4.38f, 0.38f)
        lineToRelative(-3.32f, 2.88f)
        lineToRelative(1f, 4.28f)
        lineTo(12f, 15.4f)
        close()
    }
}.build()

private fun namedIcon(name: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).build()
