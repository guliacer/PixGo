package com.pixgo.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.HistoryPreviewRequest
import com.pixgo.app.viewmodel.TransferHistoryViewModel

private val TransferHistoryNavigationIconSize = 22.dp
private val TransferHistoryCompactActionSize = 36.dp
private val TransferHistoryCompactActionIconSize = 20.dp
private val TransferHistoryCompactActionProgressSize = 16.dp
private val TransferHistoryTopControlsWidth = 198.dp
private val TransferHistoryTopBarActionEndPadding = 12.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferHistoryScreen(
    viewModel: TransferHistoryViewModel,
    onBackClick: () -> Unit,
    onPreviewOpen: (HistoryPreviewRequest) -> Unit = {}
) {
    val recentSavedImages by viewModel.recentSavedImages.collectAsState()
    val thumbnailBitmaps = viewModel.thumbnailBitmaps
    val galleryViewMode by viewModel.galleryViewMode.collectAsState()
    val gallerySortBy by viewModel.gallerySortBy.collectAsState()
    val selectedPaths by viewModel.selectedPaths.collectAsState()
    val thumbnailScale by viewModel.thumbnailScale.collectAsState()
    val imageRatings by viewModel.imageRatings.collectAsState()

    BackHandler(onBack = onBackClick)

    LaunchedEffect(Unit) {
        viewModel.refreshRecentSavedImages()
    }

    TransferHistoryScreenContent(
        recentSavedImages = recentSavedImages,
        thumbnailBitmaps = thumbnailBitmaps,
        galleryViewMode = galleryViewMode,
        gallerySortBy = gallerySortBy,
        selectedPaths = selectedPaths,
        thumbnailScale = thumbnailScale,
        imageRatings = imageRatings,
        onBackClick = onBackClick,
        onViewModeChange = viewModel::setGalleryViewMode,
        onSortChange = viewModel::setGallerySortBy,
        onThumbnailScaleChange = viewModel::updateThumbnailScale,
        onRequestThumbnail = viewModel::requestThumbnail,
        onOpen = { file ->
            viewModel.openRecentSavedImage(file.path)?.let(onPreviewOpen)
        },
        onToggleSelection = viewModel::toggleSelection,
        onSelectAll = viewModel::toggleSelectAll,
        onInvertSelection = viewModel::invertSelection,
        onClearSelection = viewModel::clearSelection,
        onDeleteSelection = viewModel::deleteSelected,
        onClearRecords = viewModel::clearAllRecords
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferHistoryScreenContent(
    recentSavedImages: List<CameraFile>,
    thumbnailBitmaps: Map<String, Bitmap>,
    galleryViewMode: ViewMode,
    gallerySortBy: SortBy,
    selectedPaths: Set<String>,
    thumbnailScale: Float,
    imageRatings: Map<String, Int>,
    onBackClick: () -> Unit,
    onViewModeChange: (ViewMode) -> Unit,
    onSortChange: (SortBy) -> Unit,
    onThumbnailScaleChange: (Float) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit,
    onSelectAll: () -> Unit = {},
    onInvertSelection: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onClearRecords: () -> Unit = {}
) {
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showClearRecordsConfirmDialog by remember { mutableStateOf(false) }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    // BackHandler 只在 TransferHistoryScreen 注册一次，避免与系统返回连点叠加。

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = {
                    Text(localizedText("传输记录", "Transfer history", "転送履歴"))
                },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = PixGoIcons.Back,
                            contentDescription = localizedText("返回", "Back", "戻る"),
                            modifier = Modifier.size(TransferHistoryNavigationIconSize)
                        )
                    }
                },
                actions = {
                    TransferHistoryTopBarAction(
                        onClick = { showClearRecordsConfirmDialog = true },
                        label = localizedText("清空", "Clear", "クリア"),
                        contentDescription = localizedText("清空记录", "Clear records", "記録をクリア"),
                        icon = PixGoIcons.ClearRecords,
                        emphasis = TransferHistoryTopBarActionEmphasis.Destructive,
                        compact = adaptiveLayout.isCompact,
                        modifier = Modifier
                            .testTag(PixGoTestTags.TRANSFER_HISTORY_CLEAR_RECORDS)
                            .padding(end = TransferHistoryTopBarActionEndPadding)
                    )
                }
            )
        }
    ) { padding ->
        if (recentSavedImages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .testTag(PixGoTestTags.TRANSFER_HISTORY_EMPTY),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = localizedText("暂无传输照片", "No transferred photos", "転送済み写真はありません"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = adaptiveLayout.pagePadding),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = adaptiveLayout.pagePadding, vertical = 10.dp)
                    .testTag(PixGoTestTags.TRANSFER_HISTORY_ROOT),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
            ) {
                    TransferHistoryTopBarTitle(
                        showGalleryControls = recentSavedImages.isNotEmpty(),
                        galleryViewMode = galleryViewMode,
                        gallerySortBy = gallerySortBy,
                        onViewModeChange = onViewModeChange,
                        onSortChange = onSortChange
                    )
                TransferMediaGallery(
                    files = recentSavedImages,
                    viewMode = galleryViewMode,
                    sortBy = gallerySortBy,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = imageRatings,
                    selectedPaths = selectedPaths,
                    thumbnailScale = thumbnailScale,
                    onViewModeChange = onViewModeChange,
                    onSortChange = onSortChange,
                    onThumbnailScaleChange = onThumbnailScaleChange,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onSelectAll = onSelectAll,
                    onInvertSelection = onInvertSelection,
                    onClearSelection = onClearSelection,
                    onDeleteSelection = { showDeleteConfirmDialog = true },
                    modifier = Modifier
                        .pixgoContentWidth(PixGoLayout.galleryMaxWidth)
                        .weight(1f),
                    allowSelection = true,
                    showRatedSection = false,
                    showGalleryControls = false,
                    emptyText = localizedText(
                        "当前保存文件夹中无可预览的图像。",
                        "No previewable images in the current save folder.",
                        "現在の保存フォルダにプレビュー可能な画像はありません。"
                    )
                )
            }
        }
    }

    if (showDeleteConfirmDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            modifier = Modifier.testTag(PixGoTestTags.TRANSFER_HISTORY_DELETE_DIALOG),
            title = { Text(localizedText("删除所选照片", "Delete selected images", "選択した画像を削除")) },
            text = { Text(localizedText("删除所选照片？", "Delete the selected images?", "選択した画像を削除しますか？")) },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = localizedText("删除", "Delete", "削除"),
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteSelection()
                    },
                    modifier = Modifier.testTag(PixGoTestTags.TRANSFER_HISTORY_DELETE_CONFIRM)
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { showDeleteConfirmDialog = false }
                )
            }
        )
    }

    if (showClearRecordsConfirmDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showClearRecordsConfirmDialog = false },
            title = { Text(localizedText("清空记录", "Clear records", "記録をクリア")) },
            text = {
                Text(
                    localizedText(
                        "清空所有传输记录？这只会删除记录，不会删除照片文件。",
                        "Clear all transfer records? Photos stay untouched.",
                        "すべての転送記録をクリアしますか？記録のみ削除され、写真ファイルは削除されません。"
                    )
                )
            },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = localizedText("清空", "Clear", "クリア"),
                    onClick = {
                        showClearRecordsConfirmDialog = false
                        onClearRecords()
                    }
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { showClearRecordsConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
private fun TransferHistoryTopBarTitle(
    showGalleryControls: Boolean,
    galleryViewMode: ViewMode,
    gallerySortBy: SortBy,
    onViewModeChange: (ViewMode) -> Unit,
    onSortChange: (SortBy) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.weight(1f))
        if (showGalleryControls) {
            Spacer(modifier = Modifier.width(8.dp))
            TransferGalleryControls(
                selectedViewMode = galleryViewMode,
                selectedSortBy = gallerySortBy,
                allowedViewModes = setOf(ViewMode.GRID, ViewMode.LIST, ViewMode.WATERFALL),
                allowedSortOptions = setOf(SortBy.TIME, SortBy.SIZE, SortBy.NAME),
                onViewModeChange = onViewModeChange,
                onSortChange = onSortChange,
                modifier = Modifier.widthIn(max = TransferHistoryTopControlsWidth),
                compact = true
            )
        }
    }
}

private enum class TransferHistoryTopBarActionEmphasis {
    Neutral,
    Primary,
    Secondary,
    Destructive
}

@Composable
private fun TransferHistoryTopBarAction(
    label: String,
    contentDescription: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingLabel: String? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    emphasis: TransferHistoryTopBarActionEmphasis = TransferHistoryTopBarActionEmphasis.Neutral,
    compact: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(if (compact) 14.dp else 18.dp)
    val containerColor = when {
        !enabled -> colorScheme.surfaceVariant.copy(alpha = 0.38f)
        emphasis == TransferHistoryTopBarActionEmphasis.Primary -> colorScheme.primaryContainer.copy(alpha = 0.88f)
        emphasis == TransferHistoryTopBarActionEmphasis.Secondary -> colorScheme.tertiaryContainer.copy(alpha = 0.78f)
        emphasis == TransferHistoryTopBarActionEmphasis.Destructive -> colorScheme.errorContainer.copy(alpha = 0.86f)
        else -> colorScheme.surfaceVariant.copy(alpha = 0.58f)
    }
    val contentColor = when {
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.54f)
        emphasis == TransferHistoryTopBarActionEmphasis.Primary -> colorScheme.onPrimaryContainer
        emphasis == TransferHistoryTopBarActionEmphasis.Secondary -> colorScheme.onTertiaryContainer
        emphasis == TransferHistoryTopBarActionEmphasis.Destructive -> colorScheme.onErrorContainer
        else -> colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        !enabled -> colorScheme.outlineVariant.copy(alpha = 0.28f)
        emphasis == TransferHistoryTopBarActionEmphasis.Primary -> colorScheme.primary.copy(alpha = 0.22f)
        emphasis == TransferHistoryTopBarActionEmphasis.Secondary -> colorScheme.tertiary.copy(alpha = 0.20f)
        emphasis == TransferHistoryTopBarActionEmphasis.Destructive -> colorScheme.error.copy(alpha = 0.20f)
        else -> colorScheme.outlineVariant.copy(alpha = 0.42f)
    }
    val actionModifier = if (compact) {
        Modifier
            .width(TransferHistoryCompactActionSize)
            .height(TransferHistoryCompactActionSize)
    } else {
        Modifier
            .height(if (supportingLabel == null) 42.dp else 48.dp)
            .widthIn(
                min = if (supportingLabel == null) 76.dp else 112.dp,
                max = if (supportingLabel == null) 98.dp else 148.dp
            )
    }

    Surface(
        modifier = modifier
            .then(actionModifier)
            .clip(shape)
            .clickable(
                enabled = enabled,
                onClickLabel = contentDescription,
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (enabled) 1.dp else 0.dp,
        shadowElevation = if (enabled && !compact && emphasis != TransferHistoryTopBarActionEmphasis.Neutral) 1.dp else 0.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        if (compact) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(TransferHistoryCompactActionProgressSize),
                        strokeWidth = 2.dp,
                        color = contentColor
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        modifier = Modifier.size(TransferHistoryCompactActionIconSize)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = if (enabled) 0.12f else 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = contentColor
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    supportingLabel?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = if (enabled) 0.76f else 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
