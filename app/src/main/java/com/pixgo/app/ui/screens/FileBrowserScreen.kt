@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoTopAppBar

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.core.util.toDateText
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoDropdownMenu
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.AnimatedEmptyState
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.components.PixGoLoadingState
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.FileBrowserViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FileBrowserThumbnailMinSize = 48f
private const val FileBrowserThumbnailMaxSize = 200f
private const val FileBrowserPinchActivationThreshold = 0.03f
private const val FileBrowserThumbnailQualityMultiplier = 0.55f
private const val FileBrowserThumbnailMinRequestEdgePx = 160
private const val FileBrowserThumbnailMaxRequestEdgePx = 320

private const val FileBrowserScrollSettleDebounceMs = 50L

private data class BrowserModeItem(
    val mode: ViewMode,
    val label: String,
    val icon: ImageVector
)

private data class FileSection(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val files: List<CameraFile>
)

private data class SortOptionItem(
    val label: String,
    val sortBy: SortBy
)

private data class TypeFilterOption(
    val label: String,
    val fileType: FileType?
)

@Composable
fun FileBrowserScreen(
    viewModel: FileBrowserViewModel,
    cameraId: String,
    connectionType: ConnectionType,
    isBrowseReady: Boolean,
    device: Any? = null,
    onFileSelect: (CameraFile) -> Unit,
    onTransferClick: (List<CameraFile>) -> Unit,
    onVideoPreview: (CameraFile) -> Unit,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onHomeClick: () -> Unit = {}
) {
    val files by viewModel.filteredFiles.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val browseError by viewModel.browseError.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val selectedType by viewModel.selectedType.collectAsState()
    val sortBy by viewModel.sortBy.collectAsState()
    val sortAscending by viewModel.sortAscending.collectAsState()
    val thumbnailBitmaps = viewModel.thumbnailBitmaps
    val thumbnailSize by viewModel.thumbnailSize.collectAsState()
    val showSizeSlider by viewModel.showSizeSlider.collectAsState()
    val browseSessionVersion by viewModel.browseSessionVersion.collectAsState()
    val browserModes = fileBrowserModes()
    val sortOptions = fileBrowserSortOptions()
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val supportsSizeAdjust = viewMode == ViewMode.GRID || viewMode == ViewMode.WATERFALL
    val currentMode = browserModes.firstOrNull { it.mode == viewMode } ?: browserModes.first()
    val isSelectionMode = isBrowseReady && selectedFiles.isNotEmpty()
    val downloadableFiles = files.filterNot { it.isDirectory }
    val showVisibleDownload = isBrowseReady && !isSelectionMode && downloadableFiles.isNotEmpty()
    BackHandler(onBack = onBackClick)

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = {
                    if (isSelectionMode) {
                        Text(localizedText("已选择 ${selectedFiles.size} 项", "Selected ${selectedFiles.size}", "選択中 ${selectedFiles.size} 項目"))
                    } else {
                        Column {
                            Text(localizedText("照片浏览器", "Photo Browser", "フォトブラウザ"))
                            Text(
                                text = currentMode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    HapticIconButton(onClick = {
                        if (isSelectionMode) {
                            viewModel.clearSelection()
                        } else {
                            onBackClick()
                        }
                    }) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                },
                actions = {
                    if (!isSelectionMode) {
                        HapticIconButton(
                            onClick = onHomeClick,
                            modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_HOME)
                        ) {
                            Icon(
                                PixGoIcons.Home,
                                contentDescription = localizedText("主页", "Home", "ホーム")
                            )
                        }
                        HapticIconButton(onClick = { showClearConfirmDialog = true }, modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_CLEAR_RECORDS)) {
                            Icon(PixGoIcons.Delete, contentDescription = localizedText("清除记录", "Clear Records", "記録をクリア"))
                        }
                        HapticIconButton(onClick = onSettingsClick) {
                            Icon(PixGoIcons.Settings, contentDescription = localizedText("设置", "Settings", "設定"))
                        }
                    } else {
                        HapticIconButton(
                            onClick = onHomeClick,
                            modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_HOME)
                        ) {
                            Icon(
                                PixGoIcons.Home,
                                contentDescription = localizedText("主页", "Home", "ホーム")
                            )
                        }
                        HapticIconButton(onClick = { viewModel.toggleAllVisibleFiles() }) {
                            Icon(PixGoIcons.SelectAll, contentDescription = localizedText("全选/取消全选", "Select all / clear all", "すべて選択/全解除"))
                        }
                        HapticIconButton(onClick = {
                            viewModel.invertVisibleFileSelection()
                        }) {
                            Icon(PixGoIcons.Refresh, contentDescription = localizedText("反选", "Invert selection", "選択を反転"))
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (isSelectionMode || showVisibleDownload) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        FileBrowserDownloadBar(
                            isSelectionMode = isSelectionMode,
                            selectedCount = selectedFiles.size,
                            visibleCount = downloadableFiles.size,
                            isLoading = isLoading,
                            onClearSelection = viewModel::clearSelection,
                            onDownloadSelected = {
                                viewModel.cancelThumbnailLoads()
                                val selected = viewModel.getSelectedCameraFiles()
                                    .filterNot { it.isDirectory }
                                onTransferClick(selected)
                            },
                            onDownloadVisible = {
                                viewModel.cancelThumbnailLoads()
                                onTransferClick(downloadableFiles)
                            }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag(PixGoTestTags.FILE_BROWSER_ROOT)
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isSelectionMode) {
                BrowserMenusRow(
                    items = browserModes,
                    selectedMode = viewMode,
                    sortOptions = sortOptions,
                    sortBy = sortBy,
                    sortAscending = sortAscending,
                    selectedType = selectedType,
                    supportsSizeAdjust = supportsSizeAdjust,
                    isBrowseReady = isBrowseReady,
                    onModeSelected = viewModel::setViewMode,
                    onSortSelected = viewModel::setSortBy,
                    onTypeSelected = viewModel::setSelectedType,
                    onToggleSizeSlider = viewModel::toggleSizeSlider
                )
            }

            AnimatedVisibility(visible = showSizeSlider && supportsSizeAdjust && !isSelectionMode) {
                Surface(
                    modifier = Modifier
                        .pixgoContentWidth(adaptiveTheme.galleryMaxWidth)
                        .padding(
                            horizontal = adaptiveLayout.pagePadding,
                            vertical = adaptiveTheme.rowVerticalPadding
                        ),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = adaptiveTheme.sectionHorizontalPadding,
                                vertical = adaptiveTheme.rowVerticalPadding
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            PixGoIcons.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = thumbnailSize.toFloat(),
                            onValueChange = { value -> viewModel.setThumbnailSize(value.toInt()) },
                            onValueChangeFinished = { viewModel.hideSizeSlider() },
                            valueRange = 48f..200f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = adaptiveTheme.controlGap)
                        )
                        Text(
                            text = "${thumbnailSize}dp",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            when {
                !isBrowseReady -> ConnectionRequiredState(onBackClick = onBackClick)
                browseError && files.isEmpty() -> BrowseErrorState(
                    onRetry = {
                        viewModel.browseFiles(
                            cameraId = cameraId,
                            connectionType = connectionType,
                            device = device,
                            forceRefresh = true
                        )
                    }
                )
                isLoading && files.isEmpty() -> PixGoLoadingState(message = localizedText("加载文件中...", "Loading files...", "ファイルを読み込み中..."))
                files.isEmpty() -> EmptyState(
                    selectedType = selectedType,
                    onRefresh = {
                        viewModel.browseFiles(
                            cameraId = cameraId,
                            connectionType = connectionType,
                            device = device,
                            forceRefresh = true
                        )
                    }
                )
                else -> FileBrowserContent(
                    files = files,
                    selectedFiles = selectedFiles,
                    thumbnailBitmaps = thumbnailBitmaps,
                    browseSessionVersion = browseSessionVersion,
                    viewMode = viewMode,
                    thumbnailSize = thumbnailSize,
                    onThumbnailSizeChange = viewModel::setThumbnailSize,
                    onRequestThumbnail = viewModel::requestThumbnail,
                    onCancelThumbnail = viewModel::cancelThumbnailRequest,
                    onFileClick = { file ->
                        if (isSelectionMode) {
                            if (!file.isDirectory) {
                                viewModel.toggleFileSelection(file.path)
                            }
                        } else if (file.type == FileType.VIDEO) {
                            onVideoPreview(file)
                        } else {
                            onFileSelect(file)
                        }
                    },
                    onFileSelectionChange = viewModel::setFileSelection
                )
            }
        }
    }

    if (showClearConfirmDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(localizedText("清空记录", "Clear Records", "記録をクリア")) },
            text = { Text(localizedText("清空所有传输记录？这只会删除记录，不会删除照片文件。", "Clear all transfer records? Photos stay untouched.", "すべての転送記録をクリアしますか？記録のみが削除され、写真ファイルは削除されません。")) },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = localizedText("清空", "Clear", "クリア"),
                    onClick = { showClearConfirmDialog = false; viewModel.clearTransferRecords() }
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { showClearConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
fun FileBrowserDownloadBar(
    isSelectionMode: Boolean,
    selectedCount: Int,
    visibleCount: Int,
    isLoading: Boolean,
    onClearSelection: () -> Unit,
    onDownloadSelected: () -> Unit,
    onDownloadVisible: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val barVerticalPadding = if (adaptiveLayout.isCompact) {
        adaptiveTheme.rowVerticalPadding + 4.dp
    } else {
        adaptiveTheme.rowVerticalPadding
    }
    val downloadButtonModifier = Modifier
        .heightIn(min = adaptiveTheme.actionButtonHeight)
        .widthIn(min = if (adaptiveLayout.isCompact) 0.dp else 168.dp)

    Row(
        modifier = Modifier
            .pixgoContentWidth(adaptiveTheme.galleryMaxWidth)
            .padding(
                horizontal = adaptiveLayout.pagePadding,
                vertical = barVerticalPadding
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (adaptiveLayout.isCompact) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)
            ) {
                if (isSelectionMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HapticTextButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_CLEAR_SELECTION)
                        ) {
                            Text(localizedText("清除", "Clear", "クリア"))
                        }
                        Text(
                            text = localizedText("已选择 $selectedCount 项", "$selectedCount selected", "${selectedCount} 選択中"),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HapticButton(
                        onClick = onDownloadSelected,
                         enabled = selectedCount > 0,
                        shape = MaterialTheme.shapes.large,
                        modifier = downloadButtonModifier
                            .fillMaxWidth()
                            .testTag(PixGoTestTags.FILE_BROWSER_DOWNLOAD_SELECTED)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(adaptiveTheme.menuIconSize),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                PixGoIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(adaptiveTheme.menuIconSize)
                            )
                        }
                        Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
                        Text(localizedText("下载所选", "Download selected", "選択をダウンロード"))
                    }
                } else {
                    Column {
                        Text(
                            text = if (isLoading) {
                                localizedText("正在加载全部文件 ? 已加载 $visibleCount 项", "Loading all files ? $visibleCount loaded", "すべてのファイルを読み込み中 ? $visibleCount 件読み込み済み")
                            } else {
                                localizedText("$visibleCount 个可见文件", "$visibleCount visible files", "${visibleCount} 個の表示ファイル")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isLoading) {
                                localizedText("已发现文件可立即下载", "Discovered files can download now", "見つかったファイルはすぐにダウンロードできます")
                            } else {
                                localizedText("保存到手机", "Save to phone", "スマホに保存")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HapticButton(
                        onClick = onDownloadVisible,
                 enabled = visibleCount > 0,
                        shape = MaterialTheme.shapes.large,
                        modifier = downloadButtonModifier
                            .fillMaxWidth()
                            .testTag(PixGoTestTags.FILE_BROWSER_DOWNLOAD_VISIBLE)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(adaptiveTheme.menuIconSize),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                PixGoIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(adaptiveTheme.menuIconSize)
                            )
                        }
                        Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
                        Text(
                            if (isLoading) {
                                localizedText("加载中", "Loading", "読み込み中")
                            } else {
                                localizedText("下载到手机", "Download to phone", "スマホにダウンロード")
                            }
                        )
                    }
                }
            }
            return@Row
        }

        if (isSelectionMode) {
            HapticTextButton(
                onClick = onClearSelection,
                modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_CLEAR_SELECTION)
            ) {
                Text(localizedText("清除", "Clear", "クリア"))
            }
            Text(
                text = localizedText("已选择 $selectedCount 项", "$selectedCount selected", "${selectedCount} 選択中"),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HapticButton(
                onClick = onDownloadSelected,
                enabled = selectedCount > 0,
                shape = MaterialTheme.shapes.large,
                modifier = downloadButtonModifier
                    .testTag(PixGoTestTags.FILE_BROWSER_DOWNLOAD_SELECTED)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(adaptiveTheme.menuIconSize),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        PixGoIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(adaptiveTheme.menuIconSize)
                    )
                }
                Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
                Text(localizedText("下载所选", "Download selected", "選択をダウンロード"))
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoading) {
                        localizedText("正在加载全部文件 ? 已加载 $visibleCount 项", "Loading all files ? $visibleCount loaded", "すべてのファイルを読み込み中 ? $visibleCount 件読み込み済み")
                    } else {
                        localizedText("$visibleCount 个可见文件", "$visibleCount visible files", "${visibleCount} 個の表示ファイル")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isLoading) {
                        localizedText("已发现文件可立即下载", "Discovered files can download now", "見つかったファイルはすぐにダウンロードできます")
                    } else {
                        localizedText("保存到手机", "Save to phone", "スマホに保存")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HapticButton(
                onClick = onDownloadVisible,
                 enabled = visibleCount > 0,
                shape = MaterialTheme.shapes.large,
                modifier = downloadButtonModifier
                    .testTag(PixGoTestTags.FILE_BROWSER_DOWNLOAD_VISIBLE)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(adaptiveTheme.menuIconSize),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        PixGoIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(adaptiveTheme.menuIconSize)
                    )
                }
                Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
                Text(
                    if (isLoading) {
                        localizedText("加载中", "Loading", "読み込み中")
                        } else {
                            localizedText("下载到手机", "Download to phone", "スマホにダウンロード")
                    }
                )
            }
        }
    }
}

@Composable
private fun BrowserMenusRow(
    items: List<BrowserModeItem>,
    selectedMode: ViewMode,
    sortOptions: List<SortOptionItem>,
    sortBy: SortBy,
    sortAscending: Boolean,
    selectedType: FileType?,
    supportsSizeAdjust: Boolean,
    isBrowseReady: Boolean,
    onModeSelected: (ViewMode) -> Unit,
    onSortSelected: (SortBy) -> Unit,
    onTypeSelected: (FileType?) -> Unit,
    onToggleSizeSlider: () -> Unit
) {
    val selectedModeItem = items.firstOrNull { it.mode == selectedMode } ?: items.first()
    val typeFilterOptions = fileBrowserTypeFilterOptions()
    val selectedTypeFilter = typeFilterOptions.firstOrNull { it.fileType == selectedType } ?: typeFilterOptions.first()
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    var viewMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var typeMenuExpanded by remember { mutableStateOf(false) }

    @Composable
    fun BrowserToolbarChip(
        label: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        val isTypeChip = label.contains("Refresh", ignoreCase = true) || label.contains("刷新")
        Box(modifier = modifier) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                onClick = onClick
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isTypeChip) selectedTypeFilter.label else label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isTypeChip) {
                PixGoDropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false },
                    minWidth = 184.dp
                ) {
                    typeFilterOptions.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label) },
                            leadingIcon = { Icon(PixGoIcons.Image, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize)) },
                            trailingIcon = {
                                if (item.fileType == selectedType) {
                                    Icon(PixGoIcons.Check, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                                }
                            },
                            onClick = {
                                onTypeSelected(item.fileType)
                                typeMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun ViewModeMenu() {
        Box {
            BrowserToolbarChip(
                label = localizedText("展示方式", "Display", "表示スタイル"),
                onClick = { viewMenuExpanded = true }
            )
            PixGoDropdownMenu(
                expanded = viewMenuExpanded,
                onDismissRequest = { viewMenuExpanded = false },
                minWidth = 184.dp
            ) {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        leadingIcon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize)) },
                        trailingIcon = {
                            if (item.mode == selectedMode) {
                                Icon(PixGoIcons.Check, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                            }
                        },
                        onClick = {
                            onModeSelected(item.mode)
                            viewMenuExpanded = false
                        }
                    )
                }
            }
        }
    }

    @Composable
    fun SortMenu() {
        Box(modifier = Modifier.testTag(PixGoTestTags.FILE_BROWSER_SORT_MENU)) {
            BrowserToolbarChip(
                label = localizedText("排序方式", "Sort", "並べ替え"),
                onClick = { sortMenuExpanded = true }
            )
            PixGoDropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
                minWidth = 184.dp
            ) {
                sortOptions.filterNot { it.sortBy == SortBy.TYPE }.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        leadingIcon = { Icon(PixGoIcons.Sort, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize)) },
                        trailingIcon = {
                            if (item.sortBy == sortBy) {
                                Icon(
                                    if (sortAscending) PixGoIcons.ArrowUpward else PixGoIcons.ArrowDownward,
                                    contentDescription = localizedText(
                                        if (sortAscending) "正序" else "倒序",
                                        if (sortAscending) "Ascending" else "Descending",
                                        if (sortAscending) "昇順" else "降順"
                                    ),
                                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                                )
                            }
                        },
                        onClick = {
                            onSortSelected(item.sortBy)
                            sortMenuExpanded = false
                        }
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .pixgoContentWidth(adaptiveTheme.galleryMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = adaptiveLayout.pagePadding, vertical = adaptiveTheme.rowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewModeMenu()
        SortMenu()
        if (supportsSizeAdjust) {
            BrowserToolbarChip(
                label = localizedText("展示尺寸", "Size", "サイズ"),
                onClick = onToggleSizeSlider
            )
        }
        if (isBrowseReady) {
            BrowserToolbarChip(
                label = localizedText("刷新", "Refresh", "再読み込み"),
                onClick = { typeMenuExpanded = true }
            )
        }
    }
}

@Composable
private fun BrowseErrorState(
    onRetry: () -> Unit
) {
    AnimatedEmptyState(
        icon = PixGoIcons.Error,
        title = localizedText("浏览失败", "Browse failed", "閲覧失敗"),
        subtitle = localizedText(
            "无法读取相机文件，请检查连接后重试。",
            "Cannot read camera files. Check connection and retry.",
            "カメラのファイルを読み取れません。接続を確認してリトライしてください。"
        ),
        action = {
            HapticOutlinedButton(onClick = onRetry) {
                Icon(PixGoIcons.Refresh, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(localizedText("重试", "Retry", "リトライ"))
            }
        }
    )
}

@Composable
private fun ConnectionRequiredState(
    onBackClick: () -> Unit
) {
    AnimatedEmptyState(
        icon = PixGoIcons.Error,
        title = localizedText("需要连接相机", "Camera connection required", "カメラ接続が必要です"),
        subtitle = localizedText("请先重新连接相机，然后浏览文件或刷新。", "Reconnect the camera, then browse or refresh.", "まずカメラを再接続してから、ファイルを閲覧または更新してください。"),
        action = {
            HapticOutlinedButton(onClick = onBackClick) {
                Icon(PixGoIcons.Back, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(localizedText("返回", "Back", "戻る"))
            }
        }
    )
}

@Composable
private fun EmptyState(
    selectedType: FileType?,
    onRefresh: () -> Unit
) {
    val icon = when (selectedType) {
        FileType.JPEG -> PixGoIcons.PhotoLibrary
        FileType.RAW -> PixGoIcons.Camera
        FileType.VIDEO -> PixGoIcons.Video
        FileType.OTHER -> PixGoIcons.Image
        null -> PixGoIcons.PhotoLibrary
    }
    val title = when (selectedType) {
        FileType.JPEG -> localizedText("未找到照片", "No photos found", "写真が見つかりません")
        FileType.RAW -> localizedText("未找到 RAW 文件", "No RAW files found", "RAWファイルが見つかりません")
        FileType.VIDEO -> localizedText("未找到视频文件", "No video files found", "動画ファイルが見つかりません")
        FileType.OTHER -> localizedText("未找到其他文件", "No other files found", "その他のファイルが見つかりません")
        null -> localizedText("未找到文件", "No files found", "ファイルが見つかりません")
    }
    val subtitle = when (selectedType) {
        FileType.JPEG -> localizedText(
            "当前筛选下没有照片。请检查相机连接并刷新，或确认相机的照片目录可访问。",
            "No photos match this filter. Check connection/refresh, or photo folder access.",
            "現在のフィルターに一致する写真がありません。カメラ接続を確認して更新するか、写真フォルダにアクセスできることを確認してください。"
        )
        FileType.RAW -> localizedText(
            "当前筛选下没有 RAW 文件。请刷新，或确认相机已允许浏览 RAW/存储卡目录。",
            "No RAW files match this filter. Refresh, or check RAW/card folders.",
            "現在のフィルターに一致するRAWファイルがありません。更新するか、カメラでRAWまたはカードフォルダを閲覧できることを確認してください。"
        )
        FileType.VIDEO -> localizedText(
            "当前筛选下没有视频文件。请刷新，或确认相机的视频目录和 USB 模式可访问。",
            "No videos match this filter. Refresh, or check video folder/USB mode.",
            "現在のフィルターに一致する動画ファイルがありません。更新するか、カメラの動画フォルダとUSBモードにアクセスできることを確認してください。"
        )
        FileType.OTHER -> localizedText(
            "当前筛选下没有其他文件。请切换文件类型或刷新相机内容。",
            "No other files match this filter. Switch type or refresh.",
            "現在のフィルターに一致するその他のファイルがありません。ファイル種類を切り替えるか、カメラ内容を更新してください。"
        )
        null -> localizedText(
            "请检查相机连接并刷新。如果 USB 模式下仍为空，请尝试重新插拔或切换相机的 USB 模式，然后重试。",
            "Check connection and refresh. If still empty, replug or switch USB mode.",
            "カメラ接続を確認して更新してください。USBモードで空のままの場合、再接続するか、カメラのUSBモードを切り替えてから再試行してください。"
        )
    }
    AnimatedEmptyState(
        icon = icon,
        title = title,
        subtitle = subtitle,
        action = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
            ) {
                HapticOutlinedButton(onClick = onRefresh) {
                    Icon(PixGoIcons.Refresh, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(localizedText("刷新", "Refresh", "再読み込み"))
                }
            }
        }
    )
}

@Composable
private fun FileBrowserContent(
    files: List<CameraFile>,
    selectedFiles: Set<String>,
    thumbnailBitmaps: Map<String, Bitmap>,
    browseSessionVersion: Long,
    viewMode: ViewMode,
    thumbnailSize: Int,
    onThumbnailSizeChange: (Int) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onCancelThumbnail: (String) -> Unit,
    onFileClick: (CameraFile) -> Unit,
    onFileSelectionChange: (String, Boolean) -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    var pinchInProgress by remember(viewMode) { mutableStateOf(false) }
    var galleryCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    val latestSelectionChange by rememberUpdatedState(onFileSelectionChange)
    val dragSelectionOrder = remember(files, viewMode) {
        buildDragSelectionOrder(files, viewMode)
    }
    LaunchedEffect(files) {
        val currentPaths = files.map { it.path }.toSet()
        itemBounds.keys
            .filterNot { it in currentPaths }
            .toList()
            .forEach(itemBounds::remove)
    }
    val dragSelectionModifier = Modifier
        .onGloballyPositioned { galleryCoordinates = it }
        .verticalDirectionDragSelect(
            itemBounds = itemBounds,
            itemOrder = dragSelectionOrder,
            coordinatesProvider = { galleryCoordinates },
            onSelectionChange = { path, selected -> latestSelectionChange(path, selected) }
        )
    val thumbnailRequestEdgePx = rememberBrowserThumbnailRequestEdge(thumbnailSize)
    val sizeAdjustModifier = if (viewMode == ViewMode.GRID || viewMode == ViewMode.WATERFALL) {
        Modifier.pointerInput(viewMode, thumbnailSize) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var currentSize = thumbnailSize.toFloat()
                var pinchInteractionLocked = false
                var pinchActivated = false
                var accumulatedZoomDelta = 0f

                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val pressedPointers = event.changes.count { it.pressed }

                    if (pressedPointers >= 2) {
                        if (!pinchInteractionLocked) {
                            pinchInteractionLocked = true
                            pinchInProgress = true
                        }
                        val zoomChange = event.calculateZoom()
                        if (zoomChange.isFinite()) {
                            accumulatedZoomDelta += abs(zoomChange - 1f)
                            if (!pinchActivated && accumulatedZoomDelta >= FileBrowserPinchActivationThreshold) {
                                pinchActivated = true
                            }
                        }
                        if (pinchActivated && zoomChange.isFinite() && abs(zoomChange - 1f) > 0.002f) {
                            val nextSize = (currentSize * zoomChange)
                                .coerceIn(FileBrowserThumbnailMinSize, FileBrowserThumbnailMaxSize)
                            if (abs(nextSize - currentSize) >= 0.5f) {
                                currentSize = nextSize
                                onThumbnailSizeChange(nextSize.roundToInt())
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } else if (pinchInteractionLocked) {
                        pinchInteractionLocked = false
                        pinchActivated = false
                        accumulatedZoomDelta = 0f
                        pinchInProgress = false
                    }

                    if (event.changes.none { it.pressed }) {
                        pinchInProgress = false
                        break
                    }
                }
            }
        }
    } else {
        Modifier
    }

    when (viewMode) {
        ViewMode.GRID -> {
            BoxWithConstraints(modifier = Modifier.pixgoContentWidth(maxWidth = adaptiveTheme.galleryMaxWidth).fillMaxSize().then(dragSelectionModifier).then(sizeAdjustModifier)) {
                val maxColumns = adaptiveTheme.browserGridMaxColumns
                val minColumns = adaptiveTheme.browserGridMinColumns
                val columns = (maxWidth.value / thumbnailSize.toFloat()).toInt().coerceIn(minColumns, maxColumns)
                val gridState = rememberLazyGridState()
                val scrollSettled = rememberScrollSettled(gridState.isScrollInProgress)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = PaddingValues(6.dp)
                    ) {
                        gridItems(files, key = { it.path }, contentType = { it.type }) { file ->
                            var layoutReady by remember(file.path, browseSessionVersion) { mutableStateOf(false) }
                            RequestThumbnailEffect(
                                file = file,
                                browseSessionVersion = browseSessionVersion,
                                requestedEdgePx = thumbnailRequestEdgePx,
                                onRequestThumbnail = onRequestThumbnail,
                                onCancelThumbnail = onCancelThumbnail,
                                layoutReady = layoutReady,
                                scrollSettled = scrollSettled
                            )
                            FileGridItem(
                                file = file,
                                thumbnailBitmap = thumbnailBitmaps[file.path],
                                isSelected = file.path in selectedFiles,
                                interactionEnabled = !pinchInProgress,
                                modifier = Modifier.onGloballyPositioned {
                                    itemBounds[file.path] = it.boundsInRoot()
                                    if (it.size.width > 0 && it.size.height > 0) {
                                        layoutReady = true
                                    }
                                },
                                onClick = { onFileClick(file) },
                                onLongClick = null
                            )
                        }
                    }
                }
            }
        }

        ViewMode.LIST -> {
            val listState = rememberLazyListState()
            val scrollSettled = rememberScrollSettled(listState.isScrollInProgress)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().then(dragSelectionModifier),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
                contentPadding = PaddingValues(12.dp)
            ) {
                columnItems(files, key = { it.path }, contentType = { it.type }) { file ->
                    var layoutReady by remember(file.path, browseSessionVersion) { mutableStateOf(false) }
                    RequestThumbnailEffect(
                        file = file,
                        browseSessionVersion = browseSessionVersion,
                        requestedEdgePx = FileBrowserThumbnailMinRequestEdgePx,
                        onRequestThumbnail = onRequestThumbnail,
                        onCancelThumbnail = onCancelThumbnail,
                        layoutReady = layoutReady,
                        scrollSettled = scrollSettled
                    )
                    FileListItem(
                        file = file,
                        thumbnailBitmap = thumbnailBitmaps[file.path],
                        isSelected = file.path in selectedFiles,
                        modifier = Modifier.onGloballyPositioned {
                            itemBounds[file.path] = it.boundsInRoot()
                            if (it.size.width > 0 && it.size.height > 0) {
                                layoutReady = true
                            }
                        },
                        onClick = { onFileClick(file) },
                        onLongClick = null
                    )
                }
            }
        }

        ViewMode.TIMELINE -> {
            SectionedFileList(
                sections = buildTimelineSections(files),
                selectedFiles = selectedFiles,
                thumbnailBitmaps = thumbnailBitmaps,
                browseSessionVersion = browseSessionVersion,
                onRequestThumbnail = onRequestThumbnail,
                onCancelThumbnail = onCancelThumbnail,
                onFileClick = onFileClick,
                onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                modifier = dragSelectionModifier
            )
        }

        ViewMode.SIZE_SORT -> {
            SectionedFileList(
                sections = buildSizeSections(files),
                selectedFiles = selectedFiles,
                thumbnailBitmaps = thumbnailBitmaps,
                browseSessionVersion = browseSessionVersion,
                onRequestThumbnail = onRequestThumbnail,
                onCancelThumbnail = onCancelThumbnail,
                onFileClick = onFileClick,
                onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                modifier = dragSelectionModifier
            )
        }

        ViewMode.WATERFALL -> {
            BoxWithConstraints(modifier = Modifier.pixgoContentWidth(maxWidth = adaptiveTheme.galleryMaxWidth).fillMaxSize().then(dragSelectionModifier).then(sizeAdjustModifier)) {
                val maxColumns = adaptiveTheme.browserWaterfallMaxColumns
                val columns = (maxWidth.value / (thumbnailSize * 1.05f)).toInt().coerceIn(2, maxColumns)
                val staggeredState = rememberLazyStaggeredGridState()
                val scrollSettled = rememberScrollSettled(staggeredState.isScrollInProgress)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
                ) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(columns),
                        state = staggeredState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium),
                        verticalItemSpacing = 6.dp,
                        contentPadding = PaddingValues(8.dp)
                    ) {
                        staggeredItems(files, key = { it.path }, contentType = { it.type }) { file ->
                            var layoutReady by remember(file.path, browseSessionVersion) { mutableStateOf(false) }
                            RequestThumbnailEffect(
                                file = file,
                                browseSessionVersion = browseSessionVersion,
                                requestedEdgePx = thumbnailRequestEdgePx,
                                onRequestThumbnail = onRequestThumbnail,
                                onCancelThumbnail = onCancelThumbnail,
                                layoutReady = layoutReady,
                                scrollSettled = scrollSettled
                            )
                            FileWaterfallItem(
                                file = file,
                                thumbnailBitmap = thumbnailBitmaps[file.path],
                                isSelected = file.path in selectedFiles,
                                interactionEnabled = !pinchInProgress,
                                modifier = Modifier.onGloballyPositioned {
                                    itemBounds[file.path] = it.boundsInRoot()
                                    if (it.size.width > 0 && it.size.height > 0) {
                                        layoutReady = true
                                    }
                                },
                                onClick = { onFileClick(file) },
                                onLongClick = null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionedFileList(
    sections: List<FileSection>,
    selectedFiles: Set<String>,
    thumbnailBitmaps: Map<String, Bitmap>,
    browseSessionVersion: Long,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onCancelThumbnail: (String) -> Unit,
    onFileClick: (CameraFile) -> Unit,
    onFileBoundsChanged: (String, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scrollSettled = rememberScrollSettled(listState.isScrollInProgress)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().then(modifier),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge),
        contentPadding = PaddingValues(12.dp)
    ) {
        sections.forEach { section ->
            item(key = "section-${section.key}") {
                SectionHeader(section = section)
            }
            columnItems(section.files, key = { it.path }) { file ->
                var layoutReady by remember(file.path, browseSessionVersion) { mutableStateOf(false) }
                RequestThumbnailEffect(
                    file = file,
                    browseSessionVersion = browseSessionVersion,
                    requestedEdgePx = FileBrowserThumbnailMinRequestEdgePx,
                    onRequestThumbnail = onRequestThumbnail,
                    onCancelThumbnail = onCancelThumbnail,
                    layoutReady = layoutReady,
                    scrollSettled = scrollSettled
                )
                FileListItem(
                    file = file,
                    thumbnailBitmap = thumbnailBitmaps[file.path],
                    isSelected = file.path in selectedFiles,
                    modifier = Modifier.onGloballyPositioned {
                        onFileBoundsChanged(file.path, it.boundsInRoot())
                        if (it.size.width > 0 && it.size.height > 0) {
                            layoutReady = true
                        }
                    },
                    onClick = { onFileClick(file) },
                    onLongClick = null
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(section: FileSection) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
    ) {
        Text(
            text = section.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = section.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RequestThumbnailEffect(
    file: CameraFile,
    browseSessionVersion: Long,
    requestedEdgePx: Int,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onCancelThumbnail: (String) -> Unit,
    layoutReady: Boolean,
    scrollSettled: Boolean
) {



    val latestRequest by rememberUpdatedState(onRequestThumbnail)
    LaunchedEffect(
        layoutReady,
        file.path,
        file.thumbnailUri,
        browseSessionVersion,
        requestedEdgePx
    ) {
        if (layoutReady) {
            latestRequest(file, requestedEdgePx)
        }
    }
}

@Composable
private fun rememberScrollSettled(isScrollInProgress: Boolean): Boolean {
    var settled by remember { mutableStateOf(true) }
    LaunchedEffect(isScrollInProgress) {
        if (isScrollInProgress) {
            settled = false
        } else {

            delay(FileBrowserScrollSettleDebounceMs)
            settled = true
        }
    }
    return settled
}

@Composable
private fun rememberBrowserThumbnailRequestEdge(thumbnailSize: Int): Int {
    val density = LocalDensity.current
    return remember(thumbnailSize, density) {
        val rawEdgePx = with(density) {
            (thumbnailSize.dp.toPx() * FileBrowserThumbnailQualityMultiplier).roundToInt()
        }
        quantizeThumbnailRequestEdge(rawEdgePx)
    }
}

internal fun quantizeThumbnailRequestEdge(rawEdgePx: Int): Int {
    val clamped = rawEdgePx.coerceIn(
        FileBrowserThumbnailMinRequestEdgePx,
        FileBrowserThumbnailMaxRequestEdgePx
    )
    return (((clamped + 127) / 128) * 128)
        .coerceIn(FileBrowserThumbnailMinRequestEdgePx, FileBrowserThumbnailMaxRequestEdgePx)
}

@Composable
private fun FileGridItem(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    interactionEnabled: Boolean = true
) {
    val adaptiveAspectRatio = thumbnailBitmap?.let { bitmap ->
        if (bitmap.height > 0) {
            (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.58f, 1.8f)
        } else {
            1f
        }
    } ?: 1f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(adaptiveAspectRatio)
            .clip(RoundedCornerShape(4.dp))
            .background(PixGoTheme.extendedColors.outlineFaint)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                enabled = interactionEnabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        FileThumbnail(
            file = file,
            thumbnailBitmap = thumbnailBitmap,
            modifier = Modifier.fillMaxSize(),
            placeholderTint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        FileCardBadges(file = file, isSelected = isSelected)
    }
}

@Composable
private fun FileWaterfallItem(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    interactionEnabled: Boolean = true
) {
    val aspectRatio = when {
        thumbnailBitmap != null && thumbnailBitmap.height > 0 ->
            (thumbnailBitmap.width.toFloat() / thumbnailBitmap.height.toFloat()).coerceIn(0.58f, 1.8f)
        file.type == FileType.RAW -> 0.75f
        file.type == FileType.VIDEO -> 1.3f
        else -> 1f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(PixGoTheme.extendedColors.primaryFaint)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                enabled = interactionEnabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
        ) {
            FileThumbnail(
                file = file,
                thumbnailBitmap = thumbnailBitmap,
                modifier = Modifier.fillMaxSize(),
                placeholderTint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            FileCardBadges(file = file, isSelected = isSelected)
        }
    }
}

@Composable
private fun FileListItem(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val thumbnailEdge = if (adaptiveLayout.isNarrowCompact) 68.dp else 88.dp

    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(thumbnailEdge)
                    .clip(MaterialTheme.shapes.small)
            ) {
                FileThumbnail(
                    file = file,
                    thumbnailBitmap = thumbnailBitmap,
                    modifier = Modifier.fillMaxSize(),
                    placeholderTint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                FileCardBadges(file = file, isSelected = isSelected)
            }
            Spacer(modifier = Modifier.width(if (adaptiveLayout.isNarrowCompact) PixGoSpacing.medium else PixGoSpacing.large))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isNarrowCompact) PixGoSpacing.extraSmall else PixGoSpacing.small)
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildListMeta(file),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Icon(
                        PixGoIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            } else {
                Icon(
                    PixGoIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun FileThumbnail(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    modifier: Modifier,
    placeholderTint: Color
) {
    if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled) {
        Image(
            bitmap = thumbnailBitmap.asImageBitmap(),
            contentDescription = file.name,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        val icon = when (file.type) {
            FileType.JPEG -> PixGoIcons.Photo
            FileType.RAW -> PixGoIcons.Camera
            FileType.VIDEO -> PixGoIcons.Video
            else -> PixGoIcons.Image
        }
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = placeholderTint
            )
        }
    }
}

@Composable
private fun BoxScope.FileCardBadges(
    file: CameraFile,
    isSelected: Boolean
) {
    if (isSelected) {
        Badge(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp),
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(
                PixGoIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
    }

    if (file.type == FileType.VIDEO) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            shape = MaterialTheme.shapes.extraSmall
        ) {
            Icon(
                PixGoIcons.PlayArrow,
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 3.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    } else if (file.type == FileType.RAW) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            shape = MaterialTheme.shapes.extraSmall
        ) {
            Text(
                text = "RAW",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun fileBrowserModes(): List<BrowserModeItem> {
    return listOf(
        BrowserModeItem(ViewMode.GRID, localizedText("网格", "Grid", "グリッド"), PixGoIcons.GridView),
        BrowserModeItem(ViewMode.LIST, localizedText("列表", "List", "リスト"), PixGoIcons.List),
        BrowserModeItem(ViewMode.WATERFALL, localizedText("瀑布流", "Waterfall", "ウォーターフォール"), PixGoIcons.Landscape)
    )
}

@Composable
private fun fileBrowserSortOptions(): List<SortOptionItem> {
    return listOf(
        SortOptionItem(localizedText("名称", "Name", "名前"), SortBy.NAME),
        SortOptionItem(localizedText("时间", "Time", "時間"), SortBy.TIME),
        SortOptionItem(localizedText("大小", "Size", "サイズ"), SortBy.SIZE)
    )
}

@Composable
private fun fileBrowserTypeFilterOptions(): List<TypeFilterOption> {
    return listOf(
        TypeFilterOption(localizedText("全部", "All", "すべて"), null),
        TypeFilterOption("JPEG", FileType.JPEG),
        TypeFilterOption("RAW", FileType.RAW),
        TypeFilterOption(localizedText("视频", "Video", "動画"), FileType.VIDEO),
        TypeFilterOption(localizedText("其他", "Other", "その他"), FileType.OTHER)
    )
}

private fun nextFileBrowserTypeFilter(
    selectedType: FileType?,
    options: List<TypeFilterOption>
): FileType? {
    val currentIndex = options.indexOfFirst { it.fileType == selectedType }.takeIf { it >= 0 } ?: 0
    return options[(currentIndex + 1) % options.size].fileType
}

@Composable
private fun buildTimelineSections(files: List<CameraFile>): List<FileSection> {
    val sortedFiles = files.sortedByDescending { it.modifiedTime }
    return sortedFiles
        .groupBy { file -> file.modifiedTime.toDateText() }
        .map { (dateLabel, dayFiles) ->
            FileSection(
                key = "timeline-$dateLabel",
                title = dateLabel,
                subtitle = "${dayFiles.size} ${localizedText("项目", "items", "項目")}",
                icon = PixGoIcons.Schedule,
                files = dayFiles.sortedByDescending { it.modifiedTime }
            )
        }
}

@Composable
private fun buildSizeSections(files: List<CameraFile>): List<FileSection> {
    val buckets = listOf(
        SizeBucket("huge", localizedText("100 MB 以上", "Above 100 MB", "100 MB以上"), 100L * 1024 * 1024, Long.MAX_VALUE),
        SizeBucket("large", localizedText("20 MB ~ 100 MB", "20 MB - 100 MB", "20 MB?100 MB"), 20L * 1024 * 1024, 100L * 1024 * 1024 - 1),
        SizeBucket("medium", localizedText("5 MB ~ 20 MB", "5 MB - 20 MB", "5 MB?20 MB"), 5L * 1024 * 1024, 20L * 1024 * 1024 - 1),
        SizeBucket("small", localizedText("1 MB ~ 5 MB", "1 MB - 5 MB", "1 MB?5 MB"), 1L * 1024 * 1024, 5L * 1024 * 1024 - 1),
        SizeBucket("tiny", localizedText("1 MB 以下", "Below 1 MB", "1 MB未満"), 0L, 1L * 1024 * 1024 - 1)
    )

    return buckets.mapNotNull { bucket ->
        val bucketFiles = files
            .filter { it.size in bucket.minBytes..bucket.maxBytes }
            .sortedByDescending { it.size }
        if (bucketFiles.isEmpty()) {
            null
        } else {
            FileSection(
                key = "size-${bucket.key}",
                title = bucket.title,
                subtitle = "${bucketFiles.size} ${localizedText("项目", "items", "項目")}",
                icon = PixGoIcons.Sort,
                files = bucketFiles
            )
        }
    }
}

private data class SizeBucket(
    val key: String,
    val title: String,
    val minBytes: Long,
    val maxBytes: Long
)

private fun buildDragSelectionOrder(files: List<CameraFile>, viewMode: ViewMode): List<String> {
    return when (viewMode) {
        ViewMode.TIMELINE -> timelineOrderedFiles(files)
        ViewMode.SIZE_SORT -> sizeOrderedFiles(files)
        else -> files
    }.filterNot { it.isDirectory }.map { it.path }
}

private fun timelineOrderedFiles(files: List<CameraFile>): List<CameraFile> {
    return files
        .sortedByDescending { it.modifiedTime }
        .groupBy { file -> file.modifiedTime.toDateText() }
        .values
        .flatMap { dayFiles -> dayFiles.sortedByDescending { it.modifiedTime } }
}

private fun sizeOrderedFiles(files: List<CameraFile>): List<CameraFile> {
    val buckets = listOf(
        100L * 1024 * 1024..Long.MAX_VALUE,
        20L * 1024 * 1024 until 100L * 1024 * 1024,
        5L * 1024 * 1024 until 20L * 1024 * 1024,
        1L * 1024 * 1024 until 5L * 1024 * 1024,
        0L until 1L * 1024 * 1024
    )

    return buckets.flatMap { bucket ->
        files
            .filter { it.size in bucket }
            .sortedByDescending { it.size }
    }
}

@Composable
private fun buildListMeta(file: CameraFile): String {
    val segments = mutableListOf<String>()
    segments += when (file.type) {
        FileType.JPEG -> "JPEG"
        FileType.RAW -> "RAW"
        FileType.VIDEO -> localizedText("视频", "Video", "動画")
        FileType.OTHER -> localizedText("文件", "File", "ファイル")
    }
    segments += file.size.formatReadableSize()
    if (file.directory.isNotBlank()) {
        segments += file.directory
    }
    return segments.joinToString("  |  ")
}
