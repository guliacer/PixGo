@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.PhotoViewerPageUiState
import com.pixgo.app.viewmodel.PhotoViewerUiState

@Composable
internal fun StackedTopOverlay(
    currentItem: PhotoViewerPageUiState,
    currentIndex: Int,
    totalCount: Int,
    isSelected: Boolean,
    selectedCount: Int,
    onBackClick: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(PixGoTheme.extendedColors.viewerOverlay, Color.Transparent)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = adaptiveLayout.pagePadding, vertical = if (adaptiveLayout.isCompact) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HapticIconButton(onClick = onBackClick) {
            Icon(
                imageVector = PixGoIcons.Back,
                contentDescription = localizedText("返回", "Back", "戻る"),
                tint = Color.White
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (selectedCount > 0) {
                    localizedText("已选 $selectedCount 项", "$selectedCount selected", "${selectedCount}件選択中")
                } else {
                    currentItem.fileName
                },
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append("${currentIndex + 1}/$totalCount")
                    if (currentItem.starRating > 0) {
                        append("  |  ")
                        append(localizedText("${currentItem.starRating} 星", "${currentItem.starRating} stars", "${currentItem.starRating}星"))
                    }
                    if (isSelected) {
                        append("  |  ")
                        append(localizedText("已选择", "Selected", "選択済み"))
                    }
                },
                color = Color.White.copy(alpha = 0.68f),
                style = MaterialTheme.typography.labelSmall
            )
        }
        Spacer(modifier = Modifier.size(48.dp))
    }
}

@Composable
internal fun StackedBottomOverlay(
    currentItem: PhotoViewerPageUiState,
    onRotate: () -> Unit,
    onShare: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit,
    onToggleRatingPanel: () -> Unit,
    onSetRating: (Int) -> Unit,
    showRatingPanel: Boolean,
    isShareRequestInFlight: Boolean = false
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val actionSpacing = if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.large

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, PixGoTheme.extendedColors.viewerScrim)
                )
            )
            .padding(
                horizontal = adaptiveLayout.pagePadding,
                vertical = if (adaptiveLayout.isCompact) 12.dp else 18.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.mediumLarge),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(actionSpacing, Alignment.CenterHorizontally)
        ) {
            item {
                OverlayActionButton(
                    icon = PixGoIcons.RotateRight,
                    label = localizedText("旋转", "Rotate", "回転"),
                    onClick = onRotate
                )
            }
            item {
                OverlayActionButton(
                    icon = PixGoIcons.Share,
                    label = localizedText("分享", "Share", "共有"),
                    loading = isShareRequestInFlight,
                    enabled = !isShareRequestInFlight,
                    modifier = Modifier.testTag(PixGoTestTags.PHOTO_VIEWER_SHARE_CURRENT),
                    onClick = onShare
                )
            }
            item {
                OverlayActionButton(
                    icon = if (currentItem.starRating > 0) PixGoIcons.Star else PixGoIcons.StarBorder,
                    label = localizedText("评分", "Rate", "評価"),
                    onClick = onToggleRatingPanel
                )
            }
            item {
                OverlayActionButton(
                    icon = PixGoIcons.Info,
                    label = localizedText("信息", "Info", "詳細"),
                    onClick = onShowInfo
                )
            }
            item {
                OverlayActionButton(
                    icon = PixGoIcons.Delete,
                    label = localizedText("删除", "Delete", "削除"),
                    onClick = onDelete
                )
            }
        }

        if (showRatingPanel) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.White.copy(alpha = 0.10f)
            ) {
                LazyRow(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small, Alignment.CenterHorizontally)
                ) {
                    repeat(5) { index ->
                        val starValue = index + 1
                        item {
                            HapticIconButton(onClick = { onSetRating(starValue) }) {
                                Icon(
                                    imageVector = if (starValue <= currentItem.starRating) PixGoIcons.Star else PixGoIcons.StarBorder,
                                    contentDescription = localizedText("$starValue 星", "$starValue stars", "${starValue}星"),
                                    tint = if (starValue <= currentItem.starRating) PixGoTheme.extendedColors.starHighlight else Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                                )
                            }
                        }
                    }
                    item {
                        HapticTextButton(onClick = { onSetRating(0) }) {
                            Text(
                                text = localizedText("清除", "Clear", "クリア"),
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopOverlay(
    state: PhotoViewerUiState,
    currentItem: PhotoViewerPageUiState,
    currentIndex: Int,
    isSelected: Boolean,
    isUsbViewer: Boolean,
    isDownloadRequestInFlight: Boolean,
    downloadMessage: String?,
    isDownloadMessageError: Boolean,
    showRatingPanel: Boolean,
    onBackClick: () -> Unit,
    onResetZoom: () -> Unit,
    onDownloadCurrent: () -> Unit,
    onShare: () -> Unit = {},
    onRotate: () -> Unit,
    onToggleRatingPanel: () -> Unit,
    onSetRating: (Int) -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit,
    onInvertSelection: () -> Unit,
    onClearSelection: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val actionSpacing = if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.mediumLarge

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(PixGoTheme.extendedColors.viewerOverlay, Color.Transparent)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(
                horizontal = adaptiveLayout.pagePadding,
                vertical = if (adaptiveLayout.isCompact) 8.dp else 12.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.mediumLarge)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HapticIconButton(onClick = onBackClick) {
                Icon(
                    imageVector = PixGoIcons.Back,
                    contentDescription = localizedText("返回", "Back", "戻る"),
                    tint = Color.White
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            ) {
                Text(
                    text = if (!isUsbViewer && state.selectedPaths.isNotEmpty()) {
                        localizedText("已选 ${state.selectedPaths.size} 项", "${state.selectedPaths.size} selected", "${state.selectedPaths.size}件選択中")
                    } else {
                        currentItem.fileName
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("${currentIndex + 1}/${state.items.size}")
                        append("  |  ")
                        append(currentItem.fileType.localizedDisplayName())
                        if (!isUsbViewer && currentItem.starRating > 0) {
                            append("  |  ")
                            append(localizedText("${currentItem.starRating} 星", "${currentItem.starRating} stars", "${currentItem.starRating}星"))
                        }
                        if (isSelected) {
                            append("  |  ")
                            append(localizedText("已选择", "Selected", "選択済み"))
                        }
                    },
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (!isUsbViewer) {
                HapticIconButton(onClick = onResetZoom) {
                    Icon(
                        imageVector = PixGoIcons.Refresh,
                        contentDescription = localizedText("重置缩放", "Reset Zoom", "ズームをリセット"),
                        tint = Color.White
                    )
                }
            }
        }

        if (!isUsbViewer) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(actionSpacing, Alignment.CenterHorizontally)
            ) {
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.RotateRight,
                        label = localizedText("旋转", "Rotate", "回転"),
                        onClick = onRotate
                    )
                }
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.Share,
                        label = localizedText("分享", "Share", "共有"),
                        loading = state.isShareRequestInFlight,
                        enabled = !state.isShareRequestInFlight,
                        modifier = Modifier.testTag(PixGoTestTags.PHOTO_VIEWER_SHARE_CURRENT),
                        onClick = onShare
                    )
                }
                item {
                    OverlayActionButton(
                        icon = if (currentItem.starRating > 0) PixGoIcons.Star else PixGoIcons.StarBorder,
                        label = localizedText("评分", "Rate", "評価"),
                        onClick = onToggleRatingPanel
                    )
                }
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.Info,
                        label = localizedText("信息", "Info", "詳細"),
                        onClick = onShowInfo
                    )
                }
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.Delete,
                        label = localizedText("删除", "Delete", "削除"),
                        onClick = onDelete
                    )
                }
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.Refresh,
                        label = localizedText("反选", "Invert", "反転"),
                        onClick = onInvertSelection
                    )
                }
                item {
                    OverlayActionButton(
                        icon = PixGoIcons.Close,
                        label = localizedText("清除", "Clear", "クリア"),
                        onClick = onClearSelection
                    )
                }
            }
        }

        downloadMessage?.takeIf { it.isNotBlank() }?.let { message ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isDownloadMessageError) {
                    PixGoTheme.extendedColors.viewerErrorScrim
                } else {
                    PixGoTheme.extendedColors.viewerSuccessScrim
                },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag(PixGoTestTags.PHOTO_VIEWER_DOWNLOAD_MESSAGE)
            ) {
                Text(
                    text = message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        if (showRatingPanel && !isUsbViewer) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Color.White.copy(alpha = 0.12f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = PixGoLayout.cardMaxWidth)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.mediumLarge)
                ) {
                    Text(
                        text = localizedText("为这张照片评分", "Rate this photo", "この写真を評価"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                    StarRatingRow(
                        rating = currentItem.starRating,
                        onSelect = onSetRating
                    )
                }
            }
        }
    }
}

@Composable
internal fun UsbBottomOverlay(
    state: PhotoViewerUiState,
    item: PhotoViewerPageUiState,
    onLoadOriginal: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    showFlipOptionsMenu: Boolean,
    onFlipOptionsDismiss: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onFlip: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, PixGoTheme.extendedColors.viewerScrimHeavy)
                )
            )
            .padding(
                horizontal = adaptiveLayout.pagePadding,
                vertical = if (adaptiveLayout.isCompact) 12.dp else 18.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) 10.dp else 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (adaptiveLayout.isCompact) 1f else 0.82f)
                .widthIn(max = PixGoLayout.cardMaxWidth),
            shape = MaterialTheme.shapes.large,
            color = PixGoTheme.extendedColors.viewerControlSurfaceDeep,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = formatUsbOriginalLine(item),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = when {
                        item.isOriginalLoading -> localizedText("正在加载原图，请保持相机连接...", "Loading original image; keep the camera connected...", "オリジナル画像を読み込み中。カメラを接続したままにしてください...")
                        item.isOriginalLoaded -> localizedText("原图已加载，下载和分享将使用原图文件。", "Original loaded. Download/share use the original file.", "オリジナルが読み込まれました。ダウンロードと共有にはオリジナルファイルを使用します。")
                        else -> localizedText("这是快速预览，加载原图以确认细节。", "Fast preview. Load original to confirm details.", "これは高速プレビューです。詳細を確認するにはオリジナルを読み込んでください。")
                    },
                    color = Color.White.copy(alpha = 0.74f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                if (!item.isOriginalLoaded) {
                    HapticFilledTonalButton(
                        onClick = onLoadOriginal,
                        enabled = !item.isOriginalLoading,
                        modifier = Modifier.testTag(PixGoTestTags.PHOTO_VIEWER_LOAD_ORIGINAL),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = PixGoTheme.extendedColors.viewerControlDisabled.copy(alpha = 0.62f),
                            contentColor = Color.White,
                            disabledContainerColor = PixGoTheme.extendedColors.viewerControlDisabled.copy(alpha = 0.38f),
                            disabledContentColor = Color.White.copy(alpha = 0.64f)
                        ),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        if (item.isOriginalLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = PixGoIcons.Image,
                                contentDescription = null,
                                modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                            )
                        }
                        Spacer(modifier = Modifier.size(PixGoSpacing.medium))
                        Text(
                            text = localizedText("加载原图 (${item.size.formatReadableSize()})", "Load Original (${item.size.formatReadableSize()})", "オリジナルを読み込み (${item.size.formatReadableSize()})"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                item.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                    Text(
                        text = message,
                        color = PixGoTheme.extendedColors.viewerErrorText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium, Alignment.CenterHorizontally)
            ) {
                item {
                    UsbActionButton(
                        icon = PixGoIcons.Download,
                        label = localizedText("下载", "Download", "ダウンロード"),
                        loading = state.isDownloadRequestInFlight,
                        enabled = !state.isDownloadRequestInFlight,
                        modifier = Modifier
                            .widthIn(min = if (adaptiveLayout.isCompact) 88.dp else 96.dp)
                            .testTag(PixGoTestTags.PHOTO_VIEWER_DOWNLOAD_CURRENT),
                        onClick = onDownload
                    )
                }
                item {
                    UsbActionButton(
                        icon = PixGoIcons.Share,
                        label = localizedText("分享", "Share", "共有"),
                        loading = state.isShareRequestInFlight,
                        enabled = !state.isShareRequestInFlight,
                        modifier = Modifier
                            .widthIn(min = if (adaptiveLayout.isCompact) 88.dp else 96.dp)
                            .testTag(PixGoTestTags.PHOTO_VIEWER_SHARE_CURRENT),
                        onClick = onShare
                    )
                }
                item {
                    UsbActionButton(
                        icon = PixGoIcons.Delete,
                        label = localizedText("删除", "Delete", "削除"),
                        loading = state.isDeleteRequestInFlight,
                        enabled = !state.isDeleteRequestInFlight,
                        modifier = Modifier
                            .widthIn(min = if (adaptiveLayout.isCompact) 88.dp else 96.dp)
                            .testTag(PixGoTestTags.PHOTO_VIEWER_DELETE_CURRENT),
                        onClick = onDelete
                    )
                }
                item {
                    UsbActionButton(
                        icon = PixGoIcons.RotateRight,
                        label = localizedText("翻转", "Flip", "反転"),
                        modifier = Modifier
                            .widthIn(min = if (adaptiveLayout.isCompact) 88.dp else 96.dp)
                            .testTag(PixGoTestTags.PHOTO_VIEWER_FLIP_CURRENT),
                        onClick = onFlip
                    )
                }
            }

            if (showFlipOptionsMenu) {
                FlipOptionsPopup(
                    onDismiss = onFlipOptionsDismiss,
                    onRotateLeft = onRotateLeft,
                    onRotateRight = onRotateRight,
                    onFlipHorizontal = onFlipHorizontal,
                    onFlipVertical = onFlipVertical
                )
            }
        }
    }
}

@Composable
internal fun BottomOverlay(
    state: PhotoViewerUiState,
    currentItem: PhotoViewerPageUiState,
    currentIndex: Int,
    thumbnailListState: LazyListState,
    onThumbnailVisible: (Int) -> Unit,
    onThumbnailClick: (Int) -> Unit,
    onThumbnailSelectionChange: (String, Boolean) -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val thumbnailWidth = if (adaptiveLayout.isCompact) 76.dp else 92.dp
    val thumbnailHeight = if (adaptiveLayout.isCompact) 60.dp else 72.dp
    var stripCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val thumbnailBounds = remember { mutableStateMapOf<String, Rect>() }
    val latestSelectionChange by rememberUpdatedState(onThumbnailSelectionChange)
    val dragSelectionOrder = remember(state.items) {
        state.items.map { it.filePath }
    }
    LaunchedEffect(state.items) {
        val currentPaths = state.items.map { it.filePath }.toSet()
        thumbnailBounds.keys
            .filterNot { it in currentPaths }
            .toList()
            .forEach(thumbnailBounds::remove)
    }
    val dragSelectionModifier = Modifier
        .onGloballyPositioned { stripCoordinates = it }
        .verticalDirectionDragSelect(
            itemBounds = thumbnailBounds,
            itemOrder = dragSelectionOrder,
            coordinatesProvider = { stripCoordinates },
            onSelectionChange = { path, selected -> latestSelectionChange(path, selected) }
        )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, PixGoTheme.extendedColors.viewerScrim)
                )
            )
            .padding(
                horizontal = adaptiveLayout.pagePadding,
                vertical = if (adaptiveLayout.isCompact) 12.dp else 16.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) PixGoSpacing.medium else PixGoSpacing.large)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)) {
            Text(
                text = formatMetaLine(currentItem),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            currentItem.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    text = message,
                    color = PixGoTheme.extendedColors.viewerErrorText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (state.isSessionMode) {
            LazyRow(
                state = thumbnailListState,
                horizontalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) PixGoSpacing.small else PixGoSpacing.mediumLarge),
                modifier = dragSelectionModifier
            ) {
                itemsIndexed(
                    items = state.items,
                    key = { _, item -> item.filePath }
                ) { index, item ->
                    LaunchedEffect(index) {
                        onThumbnailVisible(index)
                    }
                    ThumbnailChip(
                        item = item,
                        selected = index == currentIndex,
                        selectedForBatch = item.filePath in state.selectedPaths,
                        width = thumbnailWidth,
                        height = thumbnailHeight,
                        modifier = Modifier.onGloballyPositioned {
                            thumbnailBounds[item.filePath] = it.boundsInRoot()
                        },
                        onClick = { onThumbnailClick(index) }
                    )
                }
            }
        }
    }
}
