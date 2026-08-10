@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.file.FileType
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.PhotoViewerPageUiState

@Composable
internal fun UsbActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HapticIconButton(
            onClick = onClick,
            enabled = enabled
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) Color.White else Color.White.copy(alpha = 0.38f)
                )
            }
        }
        Text(
            text = label,
            color = if (enabled) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.42f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}

@Composable
internal fun OverlayActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    val canClick = enabled && !loading
    Column(
        modifier = modifier
            .widthIn(min = 52.dp)
            .clickable(enabled = canClick, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HapticIconButton(onClick = onClick, enabled = canClick) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (canClick) Color.White else Color.White.copy(alpha = 0.38f)
                )
            }
        }
        Text(
            text = label,
            color = if (canClick) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.42f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StarRatingRow(
    rating: Int,
    onSelect: (Int) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium, Alignment.CenterHorizontally)
    ) {
        repeat(5) { index ->
            val starValue = index + 1
            item {
                HapticIconButton(onClick = { onSelect(starValue) }) {
                    Icon(
                        imageVector = if (starValue <= rating) PixGoIcons.Star else PixGoIcons.StarBorder,
                        contentDescription = localizedText("$starValue 星", "$starValue stars", "${starValue}星"),
                        tint = if (starValue <= rating) PixGoTheme.extendedColors.starHighlight else Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }

        item {
            HapticTextButton(onClick = { onSelect(0) }) {
                Text(
                    text = localizedText("清除", "Clear", "クリア"),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
internal fun ThumbnailChip(
    item: PhotoViewerPageUiState,
    selected: Boolean,
    selectedForBatch: Boolean,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
        modifier = modifier
            .size(width = width, height = height)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) {
                    Color.White
                } else if (selectedForBatch) {
                    PixGoTheme.extendedColors.viewerBatchBorder
                } else {
                    Color.White.copy(alpha = 0.2f)
                },
                shape = MaterialTheme.shapes.medium
            )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                item.thumbnail != null && !item.thumbnail.isRecycled -> {
                    val thumbImageBitmap = rememberAsImageBitmap(item.thumbnail!!)
                    Image(
                        bitmap = thumbImageBitmap,
                        contentDescription = item.fileName,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                item.bitmap != null && !item.bitmap.isRecycled -> {
                    val bitmapImageBitmap = rememberAsImageBitmap(item.bitmap!!)
                    Image(
                        bitmap = bitmapImageBitmap,
                        contentDescription = item.fileName,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
                    ) {
                        Icon(
                            imageVector = when (item.fileType) {
                                FileType.RAW -> PixGoIcons.Raw
                                else -> PixGoIcons.Image
                            },
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = item.fileType.localizedDisplayName(),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreviewErrorPanel(
    state: PhotoViewerPageUiState,
    onRetry: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .padding(horizontal = adaptiveLayout.pagePadding)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = PixGoIcons.Image,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = state.errorMessage ?: localizedText("无法渲染此文件的预览。", "Unable to render a preview for this file.", "このファイルのプレビューをレンダリングできません。"),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )
            HapticFilledTonalButton(onClick = onRetry) {
                Icon(PixGoIcons.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.size(PixGoSpacing.medium))
                Text(localizedText("重新加载预览", "Reload Preview", "プレビューを再読み込み"))
            }
        }
    }
}

@Composable
internal fun EmptyViewerState(
    message: String,
    onBackClick: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                .padding(horizontal = adaptiveLayout.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraLarge)
        ) {
            Icon(
                imageVector = PixGoIcons.Image,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = Color.White.copy(alpha = 0.7f)
            )
            Text(
                text = message,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            HapticFilledTonalButton(onClick = onBackClick) {
                Icon(PixGoIcons.Back, contentDescription = null)
                Spacer(modifier = Modifier.size(PixGoSpacing.medium))
                Text(localizedText("返回", "Back", "戻る"))
            }
        }
    }
}
