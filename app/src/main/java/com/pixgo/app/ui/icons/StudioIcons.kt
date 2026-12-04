package com.pixgo.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** A consistent vector toolset. Brand illustrations retain their existing assets. */
private val studioVectors: Map<String, ImageVector> = mapOf(
    "Visibility" to "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
    "VisibilityOff" to "m3 3 18 18 M10 5.2a12 12 0 0 1 2-.2c6.5 0 10 7 10 7a20 20 0 0 1-3 4 M6 6a22 22 0 0 0-4 6s3.5 7 10 7a13 13 0 0 0 5-1 M9.9 9.9a3 3 0 0 0 4.2 4.2",
    "MoreHoriz" to "M5 12h.01M12 12h.01M19 12h.01",
    "TextModel" to "M4 4h16M12 4v16M8 20h8",
    "Home" to "M3 10.5 12 3l9 7.5 M5 9.5V21h5v-7h4v7h5V9.5",
    "Settings" to "M9.5 3h5l.7 3 2 .9 2.8-.8 2.5 4.3-2.1 2.2v2.3l2.1 2.1-2.5 4.3-2.8-.8-2 .9-.7 3h-5l-.7-3-2-.9-2.8.8L1.5 17l2.1-2.1v-2.3l-2.1-2.2L4 6.1l2.8.8 2-.9z M15.5 13.5a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0",
    "PhotoLibrary" to "M6 3h15v15H6z M3 6v15h15 M7 15l4-4 3 3 2-2 4 5 M15 7h.01",
    "Landscape" to "M3 3h18v18H3z M3 17l6-6 4 4 3-3 5 5 M16 7h.01",
    "Image" to "M3 3h18v18H3z M3 17l6-6 4 4 3-3 5 5 M16 7h.01",
    "Photo" to "M3 3h18v18H3z M3 17l6-6 4 4 3-3 5 5 M16 7h.01",
    "CameraAlt" to "M3 7h4l2-3h6l2 3h4v14H3z M16 13a4 4 0 1 1-8 0 4 4 0 0 1 8 0",
    "Usb" to "M12 22V3m0 0L9 6m3-3 3 3 M12 17l-5-4V9m5 6 5-4V8 M5 7h4v3H5z M15 5h4v3h-4z",
    "Folder" to "M3 6V4h6l2 3h10v13H3V6z",
    "FolderOpen" to "M3 9V5h6l2 2h10v3 M3 9h19l-4 11H3z",
    "ArrowBack" to "M19 12H5m6-6-6 6 6 6",
    "ChevronRight" to "m9 5 7 7-7 7",
    "ExpandMore" to "m5 9 7 7 7-7",
    "Close" to "m6 6 12 12M6 18 18 6",
    "Download" to "M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5",
    "Share" to "M17 5 7 11m0 2 10 6 M8 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0 M22 4a3 3 0 1 1-6 0 3 3 0 0 1 6 0 M22 20a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
    "Edit" to "m4 16 12-12 4 4L8 20H4v-4z M13 7l4 4",
    "Palette" to "M21 12a9 9 0 1 0-9 9h2a2 2 0 0 0 1-3l-1-1a2 2 0 0 1 1-3h3a3 3 0 0 0 3-2z M7 10h.01 M10 6h.01 M15 7h.01",
    "GridView" to "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z",
    "List" to "M8 5h13M8 12h13M8 19h13 M3 5h.01M3 12h.01M3 19h.01",
    "History" to "M3 10V4m0 6h6 M3.4 9a9 9 0 1 1 1.2 9 M12 7v5l3 2",
    "Search" to "M16 10a6 6 0 1 1-12 0 6 6 0 0 1 12 0 m-2 4 7 7",
    "Refresh" to "M20 8a8 8 0 1 0 0 8 M20 3v5h-5",
    "Filter" to "M3 6h18M6 12h12M9 18h6",
    "Sort" to "M4 5h16M4 12h11M4 19h6",
    "Check" to "m4 12 5 5L20 6",
    "AddCircle" to "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0 M12 7v10M7 12h10",
    "Storage" to "M3 4h18v6H3z M3 14h18v6H3z M17 7h.01M17 17h.01",
    "Info" to "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0 M12 11v6M12 7h.01",
    "Star" to "m12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2-5.6-3-5.6 3 1.1-6.2L3 9.6l6.2-.9z",
    "Favorite" to "M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8z",
    "Delete" to "M3 6h18M8 6V3h8v3 M5 6l1 15h12l1-15 M10 10v7M14 10v7",
    "ContentCopy" to "M8 8h13v13H8z M16 4V2H2v14h2"
).mapValues { (name, data) ->
    ImageVector.Builder(name = "Studio.$name", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = PathParser().parsePathString(data).toNodes(), fill = null,
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
}

internal fun studioIconFor(name: String): ImageVector? = studioVectors[name.substringAfterLast('.')]
