@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.PhotoViewerPageUiState

@Composable
internal fun FlipOptionsPopup(
    onDismiss: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit
) {
    val density = LocalDensity.current
    Popup(
        alignment = Alignment.BottomCenter,
        offset = with(density) {
            IntOffset(
                x = 0.dp.roundToPx(),
                y = (-96).dp.roundToPx()
            )
        },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            modifier = Modifier
                .width(236.dp)
                .testTag(PixGoTestTags.PHOTO_VIEWER_FLIP_MENU),
            shape = RoundedCornerShape(22.dp),
            color = PixGoTheme.extendedColors.viewerControlSurface,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            tonalElevation = 2.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.tiny)
            ) {
                FlipMenuOption(
                    icon = PixGoIcons.RotateLeft,
                    label = localizedText("向左旋转 90°", "Rotate 90° left", "左に90°回転"),
                    onClick = onRotateLeft
                )
                FlipMenuOption(
                    icon = PixGoIcons.RotateRight,
                    label = localizedText("向右旋转 90°", "Rotate 90° right", "右に90°回転"),
                    onClick = onRotateRight
                )
                FlipMenuOption(
                    icon = PixGoIcons.Refresh,
                    label = localizedText("水平翻转", "Flip horizontally", "水平に反転"),
                    onClick = onFlipHorizontal
                )
                FlipMenuOption(
                    icon = PixGoIcons.Refresh,
                    label = localizedText("垂直翻转", "Flip vertically", "垂直に反転"),
                    onClick = onFlipVertical
                )
            }
        }
    }
}

@Composable
private fun FlipMenuOption(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
            )
            Spacer(modifier = Modifier.size(PixGoSpacing.mediumLarge))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.94f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun PhotoInfoDialog(
    item: PhotoViewerPageUiState,
    onDismiss: () -> Unit
) {
    val captureTimestamp = item.captureTime.takeIf { it > 0L } ?: item.modifiedTime

    PixGoAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("图片详情", "Image Details", "画像詳細")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                InfoLine(localizedText("名称", "Name", "名前"), item.fileName)
                InfoLine(localizedText("类型", "Type", "種類"), item.fileType.localizedDisplayName())
                InfoLine(localizedText("大小", "Size", "サイズ"), item.size.formatReadableSize())
                InfoLine(localizedText("拍摄时间", "Captured", "撮影日時"), captureTimestamp.toReadableDate())
                if (item.cameraMake != null || item.cameraModel != null) {
                    InfoLine(
                        localizedText("相机", "Camera", "カメラ"),
                        listOfNotNull(item.cameraMake, item.cameraModel).joinToString(" ")
                    )
                }
                item.lensModel?.let { InfoLine(localizedText("镜头", "Lens", "レンズ"), it) }
                item.aperture?.let { InfoLine(localizedText("光圈", "Aperture", "絞り"), it) }
                item.shutterSpeed?.let { InfoLine(localizedText("快门", "Shutter", "シャッター"), it) }
                item.iso?.let { InfoLine(localizedText("ISO", "ISO", "ISO"), it) }
                item.focalLength?.let { InfoLine(localizedText("焦距", "Focal Length", "焦点距離"), it) }
                if (item.width > 0 && item.height > 0) {
                    InfoLine(localizedText("分辨率", "Resolution", "解像度"), "${item.width} x ${item.height}")
                }
                InfoLine(localizedText("旋转", "Rotation", "回転"), "${item.rotationDegrees.toInt()}°")
                if (item.starRating > 0) {
                    InfoLine(
                        localizedText("评分", "Rating", "評価"),
                        localizedText("${item.starRating} 星", "${item.starRating} stars", "${item.starRating}星")
                    )
                }
                InfoLine(localizedText("路径", "Path", "パス"), item.filePath)
            }
        },
        confirmButton = {
            PixGoDialogPrimaryAction(
                text = localizedText("关闭", "Close", "閉じる"),
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
