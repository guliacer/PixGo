@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package com.pixgo.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.core.util.formatDate
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.core.util.toDateTimeText
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.components.PixGoDropdownMenu
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoTheme
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor
import kotlin.math.abs

private const val ThumbnailScaleMin = 0.4f
private const val ThumbnailScaleMax = 1.7f
private const val TransferPinchActivationThreshold = 0.03f
private const val DefaultThumbnailRequestEdgePx = 320

internal data class TransferGallerySection(
    val key: String,
    val title: String,
    val subtitle: String,
    val files: List<CameraFile>
)

private data class TransferViewModeItem(
    val mode: ViewMode,
    val label: String,
    val icon: ImageVector
)

private data class TransferSortOption(
    val sortBy: SortBy,
    val label: String,
    val icon: ImageVector
)

data class TransferGalleryLayoutSpec(
    val gridBaseWidth: Dp = 132.dp,
    val waterfallBaseWidth: Dp = 154.dp,
    val regularSpacing: Dp = 8.dp,
    val compactSpacing: Dp = 8.dp,
    val compactScaleThreshold: Float = 0f,
    val compactColumns: Int? = null,
    val thumbnailQualityMultiplier: Float = 1.5f,
    val minThumbnailEdgePx: Int = DefaultThumbnailRequestEdgePx,
    val maxThumbnailEdgePx: Int = 1280,
    val emptyMinHeight: Dp = 112.dp
)

internal data class TransferGalleryLayoutMetrics(
    val columns: Int,
    val spacing: Dp,
    val itemSize: Dp,
    val requestedThumbnailEdgePx: Int,
    val compactMode: Boolean
)

internal val DefaultTransferGalleryLayoutSpec = TransferGalleryLayoutSpec(
    gridBaseWidth = 110.dp,
    waterfallBaseWidth = 120.dp
)

internal val FtpTransferGalleryLayoutSpec = TransferGalleryLayoutSpec(
    gridBaseWidth = 118.dp,
    waterfallBaseWidth = 118.dp,
    regularSpacing = 6.dp,
    compactSpacing = 4.dp,
    compactScaleThreshold = 0.62f,
    compactColumns = 6,
    thumbnailQualityMultiplier = 1.5f,
    minThumbnailEdgePx = 320,
    maxThumbnailEdgePx = 1440,
    emptyMinHeight = 144.dp
)

@Composable
fun TransferMediaGallery(
    files: List<CameraFile>,
    viewMode: ViewMode,
    sortBy: SortBy,
    thumbnailBitmaps: Map<String, Bitmap>,
    ratings: Map<String, Int>,
    selectedPaths: Set<String> = emptySet(),
    thumbnailScale: Float = 1f,
    onViewModeChange: (ViewMode) -> Unit,
    onSortChange: (SortBy) -> Unit,
    onThumbnailScaleChange: (Float) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onInvertSelection: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onDeleteSelection: () -> Unit = {},
    allowViewModeChange: Boolean = true,
    allowSortChange: Boolean = true,
    allowSelection: Boolean = false,
    selectionModeActive: Boolean = false,
    showRatedSection: Boolean = false,
    showGalleryControls: Boolean = true,
    useInternalScrolling: Boolean = true,
    allowedViewModes: Set<ViewMode> = setOf(ViewMode.GRID, ViewMode.LIST, ViewMode.WATERFALL),
    allowedSortOptions: Set<SortBy> = setOf(SortBy.TIME, SortBy.SIZE, SortBy.NAME),
    layoutSpec: TransferGalleryLayoutSpec = DefaultTransferGalleryLayoutSpec,
    emptyText: String = localizedText("暂无图像", "No images yet", "画像なし"),
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val sections = remember(files, sortBy, language, ratings, showRatedSection) {
        buildTransferGallerySections(
            files = files,
            sortBy = sortBy,
            language = language,
            ratings = ratings,
            showRatedSection = showRatedSection
        )
    }
    var galleryCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    val latestSelectedPaths by rememberUpdatedState(selectedPaths)
    val latestToggleSelection by rememberUpdatedState(onToggleSelection)
    val selectionMode = allowSelection && (selectionModeActive || selectedPaths.isNotEmpty())
    val dragSelectionOrder = remember(sections) {
        sections.flatMap { it.files }.map { it.path }
    }
    LaunchedEffect(files) {
        val currentPaths = files.map { it.path }.toSet()
        itemBounds.keys
            .filterNot { it in currentPaths }
            .toList()
            .forEach(itemBounds::remove)
    }
    val dragSelectionModifier = if (allowSelection) {
        Modifier
            .onGloballyPositioned { galleryCoordinates = it }
            .verticalDirectionDragSelect(
                itemBounds = itemBounds,
                itemOrder = dragSelectionOrder,
                coordinatesProvider = { galleryCoordinates },
                onSelectionChange = { path, selected ->
                    if ((path in latestSelectedPaths) != selected) {
                        latestToggleSelection(path)
                    }
                }
            )
    } else {
        Modifier
    }

    Column(
        modifier = modifier.testTag(PixGoTestTags.GALLERY_ROOT),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (allowSelection && selectionMode) {
            TransferSelectionBar(
                selectedCount = selectedPaths.size,
                totalCount = files.size,
                onSelectAll = onSelectAll,
                onInvertSelection = onInvertSelection,
                onClearSelection = onClearSelection,
                onDeleteSelection = onDeleteSelection
            )
        }

        if (showGalleryControls && (allowViewModeChange || allowSortChange)) {
            TransferGalleryControls(
                selectedViewMode = viewMode,
                selectedSortBy = sortBy,
                allowedViewModes = if (allowViewModeChange) allowedViewModes else emptySet(),
                allowedSortOptions = if (allowSortChange) allowedSortOptions else emptySet(),
                onViewModeChange = onViewModeChange,
                onSortChange = onSortChange
            )
        }

        if (sections.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = layoutSpec.emptyMinHeight)
                    .testTag(PixGoTestTags.GALLERY_EMPTY),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = layoutSpec.emptyMinHeight)
                        .padding(
                            horizontal = if (adaptiveLayout.isCompact) 12.dp else 16.dp,
                            vertical = if (adaptiveLayout.isCompact) 24.dp else 32.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyText,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (useInternalScrolling) {
            when (viewMode) {
                ViewMode.GRID -> TransferLazyGridGallery(
                    sections = sections,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = ratings,
                    selectedPaths = selectedPaths,
                    thumbnailScale = thumbnailScale,
                    allowSelection = allowSelection,
                    selectionMode = selectionMode,
                    onThumbnailScaleChange = onThumbnailScaleChange,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                    layoutSpec = layoutSpec,
                    modifier = Modifier
                        .pixgoContentWidth(maxWidth = adaptiveLayout.resolutionTheme.galleryMaxWidth)
                        .fillMaxWidth()
                        .weight(1f)
                        .then(dragSelectionModifier)
                )

                ViewMode.WATERFALL -> TransferLazyWaterfallGallery(
                    sections = sections,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = ratings,
                    selectedPaths = selectedPaths,
                    thumbnailScale = thumbnailScale,
                    allowSelection = allowSelection,
                    selectionMode = selectionMode,
                    onThumbnailScaleChange = onThumbnailScaleChange,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                    layoutSpec = layoutSpec,
                    modifier = Modifier
                        .pixgoContentWidth(maxWidth = adaptiveLayout.resolutionTheme.galleryMaxWidth)
                        .fillMaxWidth()
                        .weight(1f)
                        .then(dragSelectionModifier)
                )

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(dragSelectionModifier),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        sections.forEach { section ->
                            item(
                                key = "section-${section.key}",
                                contentType = "section_header"
                            ) {
                                TransferGallerySectionHeader(section = section)
                            }
                            columnItems(
                                items = section.files,
                                key = { it.path },
                                contentType = { "media_list_item" }
                            ) { file ->
                                TransferThumbnailRequestEffect(
                                    file = file,
                                    requestedEdgePx = layoutSpec.minThumbnailEdgePx,
                                    onRequestThumbnail = onRequestThumbnail
                                )
                                TransferListItem(
                                    file = file,
                                    thumbnailBitmap = thumbnailBitmaps[file.path],
                                    rating = ratings[file.path] ?: 0,
                                    selected = file.path in selectedPaths,
                                    selectionMode = selectionMode,
                                    clickTogglesSelection = allowSelection && selectionMode,
                                    modifier = Modifier.onGloballyPositioned {
                                        itemBounds[file.path] = it.boundsInRoot()
                                    },
                                    onOpen = { onOpen(file) },
                                    onLongPress = null,
                                    onSelectionToggle = { onToggleSelection(file.path) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            when (viewMode) {
                ViewMode.GRID -> TransferFlowGridGallery(
                    sections = sections,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = ratings,
                    selectedPaths = selectedPaths,
                    thumbnailScale = thumbnailScale,
                    allowSelection = allowSelection,
                    selectionMode = selectionMode,
                    onThumbnailScaleChange = onThumbnailScaleChange,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                    layoutSpec = layoutSpec,
                    baseTargetWidth = layoutSpec.gridBaseWidth,
                    fixedAspectRatioResolver = { 1f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragSelectionModifier)
                )

                ViewMode.WATERFALL -> TransferFlowGridGallery(
                    sections = sections,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = ratings,
                    selectedPaths = selectedPaths,
                    thumbnailScale = thumbnailScale,
                    allowSelection = allowSelection,
                    selectionMode = selectionMode,
                    onThumbnailScaleChange = onThumbnailScaleChange,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                    layoutSpec = layoutSpec,
                    baseTargetWidth = layoutSpec.waterfallBaseWidth,
                    fixedAspectRatioResolver = { metrics ->
                        if (metrics.compactMode) 1f else null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragSelectionModifier)
                )

                else -> TransferFlowListGallery(
                    sections = sections,
                    thumbnailBitmaps = thumbnailBitmaps,
                    ratings = ratings,
                    selectedPaths = selectedPaths,
                    allowSelection = allowSelection,
                    selectionMode = selectionMode,
                    onRequestThumbnail = onRequestThumbnail,
                    onOpen = onOpen,
                    onToggleSelection = onToggleSelection,
                    onFileBoundsChanged = { path, bounds -> itemBounds[path] = bounds },
                    layoutSpec = layoutSpec,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dragSelectionModifier)
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun TransferSelectionBar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelection: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PixGoTestTags.GALLERY_SELECTION_BAR),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (adaptiveLayout.isCompact) 10.dp else 14.dp,
                vertical = if (adaptiveLayout.isCompact) 10.dp else 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) 8.dp else 10.dp)
        ) {
            Text(
                text = localizedText("已选择 $selectedCount 项", "$selectedCount selected", "${selectedCount}件選択済み"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (adaptiveLayout.isCompact) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionActionButton(
                    label = localizedText("全选", "All", "全選択"),
                    icon = PixGoIcons.SelectAll,
                    selected = selectedCount == totalCount && totalCount > 0,
                    onClick = onSelectAll,
                    enabled = totalCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PixGoTestTags.GALLERY_SELECT_ALL)
                )
                SelectionActionButton(
                    label = localizedText("反选", "Invert", "反転"),
                    icon = PixGoIcons.Refresh,
                    onClick = onInvertSelection,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PixGoTestTags.GALLERY_INVERT)
                )
                SelectionActionButton(
                    label = localizedText("清空", "Clear", "クリア"),
                    icon = PixGoIcons.Close,
                    onClick = onClearSelection,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PixGoTestTags.GALLERY_CLEAR)
                )
                SelectionActionButton(
                    label = localizedText("删除", "Del", "削除"),
                    icon = PixGoIcons.Delete,
                    onClick = onDeleteSelection,
                    emphasis = SelectionActionEmphasis.Destructive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(PixGoTestTags.GALLERY_DELETE)
                )
            }
        }
    }
}

private enum class SelectionActionEmphasis {
    Neutral,
    Primary,
    Destructive
}

@Composable
private fun SelectionActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    emphasis: SelectionActionEmphasis = SelectionActionEmphasis.Neutral,
    iconContent: @Composable (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        !enabled -> colorScheme.surfaceVariant.copy(alpha = 0.40f)
        emphasis == SelectionActionEmphasis.Primary -> colorScheme.primary
        emphasis == SelectionActionEmphasis.Destructive -> colorScheme.errorContainer.copy(alpha = 0.92f)
        selected -> colorScheme.primaryContainer
        else -> colorScheme.surface.copy(alpha = 0.88f)
    }
    val contentColor = when {
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.50f)
        emphasis == SelectionActionEmphasis.Primary -> colorScheme.onPrimary
        emphasis == SelectionActionEmphasis.Destructive -> colorScheme.onErrorContainer
        selected -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSurfaceVariant
    }
    val shape = RoundedCornerShape(15.dp)

    Surface(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            ),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (emphasis == SelectionActionEmphasis.Primary && enabled) 2.dp else 0.dp,
        shadowElevation = if (emphasis == SelectionActionEmphasis.Primary && enabled) 1.dp else 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center
            ) {
                if (iconContent != null) {
                    iconContent()
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                }
            }
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TransferGalleryControls(
    selectedViewMode: ViewMode,
    selectedSortBy: SortBy,
    allowedViewModes: Set<ViewMode>,
    allowedSortOptions: Set<SortBy>,
    onViewModeChange: (ViewMode) -> Unit,
    onSortChange: (SortBy) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val language = LocalAppLanguage.current
    val viewModeItems = remember(language, allowedViewModes) {
        transferViewModes(language).filter { it.mode in allowedViewModes }
    }
    val sortItems = remember(language, allowedSortOptions) {
        transferSortOptions(language).filter { it.sortBy in allowedSortOptions }
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        maxItemsInEachRow = 2
    ) {
        if (viewModeItems.isNotEmpty()) {
            val selectedItem = viewModeItems.firstOrNull { it.mode == selectedViewMode }
                ?: viewModeItems.first()
            TransferViewModeMenu(
                label = localizedText("显示", "Display", "表示"),
                selectedItem = selectedItem,
                items = viewModeItems,
                onViewModeChange = onViewModeChange,
                compact = compact
            )
        }

        if (sortItems.isNotEmpty()) {
            val selectedItem = sortItems.firstOrNull { it.sortBy == selectedSortBy }
                ?: sortItems.first()
            TransferSortMenu(
                label = localizedText("排序", "Sort", "並べ替え"),
                selectedItem = selectedItem,
                items = sortItems,
                onSortChange = onSortChange,
                compact = compact
            )
        }
    }
}

@Composable
private fun TransferViewModeMenu(
    label: String,
    selectedItem: TransferViewModeItem,
    items: List<TransferViewModeItem>,
    onViewModeChange: (ViewMode) -> Unit,
    compact: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    val selectionText = localizedControlSelectionText(label, selectedItem.label)

    Box(
        modifier = Modifier
            .widthIn(
                min = if (compact) 90.dp else 112.dp,
                max = if (compact) 96.dp else 184.dp
            )
            .testTag(PixGoTestTags.GALLERY_VIEW_MODE)
    ) {
        SubtleGalleryControlChip(
            expanded = expanded,
            contentDescription = selectionText,
            text = selectionText,
            onClick = { expanded = true },
            compact = compact
        )
        PixGoDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            minWidth = if (compact) 136.dp else 152.dp
        ) {
            items.forEach { item ->
                CompactGalleryDropdownItem(
                    label = item.label,
                    icon = item.icon,
                    selected = selectedItem.mode == item.mode,
                    onClick = {
                        onViewModeChange(item.mode)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun TransferSortMenu(
    label: String,
    selectedItem: TransferSortOption,
    items: List<TransferSortOption>,
    onSortChange: (SortBy) -> Unit,
    compact: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    val selectionText = localizedControlSelectionText(label, selectedItem.label)

    Box(
        modifier = Modifier
            .widthIn(
                min = if (compact) 90.dp else 112.dp,
                max = if (compact) 96.dp else 184.dp
            )
            .testTag(PixGoTestTags.GALLERY_SORT)
    ) {
        SubtleGalleryControlChip(
            expanded = expanded,
            contentDescription = selectionText,
            text = selectionText,
            onClick = { expanded = true },
            compact = compact
        )
        PixGoDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            minWidth = if (compact) 136.dp else 152.dp
        ) {
            items.forEach { item ->
                CompactGalleryDropdownItem(
                    label = item.label,
                    icon = item.icon,
                    selected = selectedItem.sortBy == item.sortBy,
                    onClick = {
                        onSortChange(item.sortBy)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactGalleryDropdownItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clickable(
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = label,
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier.size(18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = PixGoIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun localizedControlSelectionText(label: String, selectedLabel: String): String {
    return localizedText(
        "$label：$selectedLabel",
        "$label: $selectedLabel",
        "$label：$selectedLabel"
    )
}

@Composable
private fun SubtleGalleryControlChip(
    expanded: Boolean,
    contentDescription: String,
    text: String,
    onClick: () -> Unit,
    compact: Boolean
) {
    val shape = RoundedCornerShape(if (compact) 15.dp else 17.dp)
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (expanded) 0.94f else 0.82f
    )
    Box(
        modifier = Modifier
            .sizeIn(
                minWidth = if (compact) 90.dp else 112.dp,
                minHeight = if (compact) 30.dp else 34.dp
            )
            .clip(shape)
            .clickable(
                onClickLabel = contentDescription,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = if (expanded) 0.74f else 0.55f
            )
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = if (compact) 30.dp else 32.dp)
                    .padding(
                        horizontal = if (compact) 8.dp else 10.dp,
                        vertical = if (compact) 5.dp else 6.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = text,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = PixGoIcons.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp),
                    tint = contentColor.copy(alpha = 0.76f)
                )
            }
        }
    }
}

@Composable
internal fun Modifier.rememberTransferZoomModifier(
    gestureKey: Int,
    thumbnailScale: Float,
    onThumbnailScaleChange: (Float) -> Unit,
    onPinchStateChange: (Boolean) -> Unit
): Modifier {
    val latestThumbnailScale by rememberUpdatedState(thumbnailScale)
    return this.pointerInput(gestureKey) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var currentScale = latestThumbnailScale
            var pinchInteractionLocked = false
            var pinchActivated = false
            var accumulatedZoomDelta = 0f

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val pressedPointers = event.changes.count { it.pressed }

                if (pressedPointers >= 2) {
                    if (!pinchInteractionLocked) {
                        pinchInteractionLocked = true
                        onPinchStateChange(true)
                    }
                    val zoomChange = event.calculateZoom()
                    if (zoomChange.isFinite()) {
                        accumulatedZoomDelta += abs(zoomChange - 1f)
                        if (!pinchActivated && accumulatedZoomDelta >= TransferPinchActivationThreshold) {
                            pinchActivated = true
                        }
                        if (pinchActivated && abs(zoomChange - 1f) > 0.002f) {
                            val nextScale = (currentScale * zoomChange)
                                .coerceIn(ThumbnailScaleMin, ThumbnailScaleMax)
                            if (abs(nextScale - currentScale) > 0.001f) {
                                currentScale = nextScale
                                onThumbnailScaleChange(nextScale)
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                } else if (pinchInteractionLocked) {
                    pinchInteractionLocked = false
                    pinchActivated = false
                    accumulatedZoomDelta = 0f
                    onPinchStateChange(false)
                }

                if (event.changes.none { it.pressed }) {
                    if (pinchInteractionLocked) {
                        onPinchStateChange(false)
                    }
                    break
                }
            }
        }
    }
}

@Composable
private fun TransferGallerySectionHeader(
    section: TransferGallerySection
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
private fun TransferFlowGridGallery(
    sections: List<TransferGallerySection>,
    thumbnailBitmaps: Map<String, Bitmap>,
    ratings: Map<String, Int>,
    selectedPaths: Set<String>,
    thumbnailScale: Float,
    allowSelection: Boolean,
    selectionMode: Boolean,
    onThumbnailScaleChange: (Float) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit,
    onFileBoundsChanged: (String, Rect) -> Unit,
    layoutSpec: TransferGalleryLayoutSpec,
    baseTargetWidth: Dp,
    fixedAspectRatioResolver: (TransferGalleryLayoutMetrics) -> Float?,
    modifier: Modifier = Modifier
) {
    var pinchInProgress by remember(sections.size) { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = modifier.rememberTransferZoomModifier(
            gestureKey = sections.size * 17,
            thumbnailScale = thumbnailScale,
            onThumbnailScaleChange = onThumbnailScaleChange,
            onPinchStateChange = { pinchInProgress = it }
        )
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val layoutMetrics = remember(maxWidth, thumbnailScale, density, layoutSpec, baseTargetWidth) {
            resolveTransferGalleryLayoutMetrics(
                availableWidth = maxWidth,
                thumbnailScale = thumbnailScale,
                baseTargetWidth = baseTargetWidth,
                layoutSpec = layoutSpec,
                density = density.density
            )
        }
        val fixedAspectRatio = fixedAspectRatioResolver(layoutMetrics)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            sections.forEach { section ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(layoutMetrics.spacing)
                ) {
                    TransferGallerySectionHeader(section = section)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(layoutMetrics.spacing)
                    ) {
                        section.files.chunked(layoutMetrics.columns).forEach { rowFiles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(layoutMetrics.spacing)
                            ) {
                                rowFiles.forEach { file ->
                                    TransferThumbnailRequestEffect(
                                        file = file,
                                        requestedEdgePx = layoutMetrics.requestedThumbnailEdgePx,
                                        onRequestThumbnail = onRequestThumbnail
                                    )
                                    TransferThumbnailCard(
                                        file = file,
                                        thumbnailBitmap = thumbnailBitmaps[file.path],
                                        rating = ratings[file.path] ?: 0,
                                        selected = file.path in selectedPaths,
                                        selectionMode = selectionMode,
                                        clickTogglesSelection = allowSelection && selectionMode,
                                        interactionEnabled = !pinchInProgress,
                                        modifier = Modifier
                                            .weight(1f)
                                            .onGloballyPositioned {
                                                onFileBoundsChanged(file.path, it.boundsInRoot())
                                            },
                                        fixedAspectRatio = fixedAspectRatio,
                                        onOpen = { onOpen(file) },
                                        onLongPress = null,
                                        onSelectionToggle = { onToggleSelection(file.path) }
                                    )
                                }
                                repeat(layoutMetrics.columns - rowFiles.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferFlowListGallery(
    sections: List<TransferGallerySection>,
    thumbnailBitmaps: Map<String, Bitmap>,
    ratings: Map<String, Int>,
    selectedPaths: Set<String>,
    allowSelection: Boolean,
    selectionMode: Boolean,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit,
    onFileBoundsChanged: (String, Rect) -> Unit,
    layoutSpec: TransferGalleryLayoutSpec,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        sections.forEach { section ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TransferGallerySectionHeader(section = section)
                section.files.forEach { file ->
                    TransferThumbnailRequestEffect(
                        file = file,
                        requestedEdgePx = layoutSpec.minThumbnailEdgePx,
                        onRequestThumbnail = onRequestThumbnail
                    )
                    TransferListItem(
                        file = file,
                        thumbnailBitmap = thumbnailBitmaps[file.path],
                        rating = ratings[file.path] ?: 0,
                        selected = file.path in selectedPaths,
                        selectionMode = selectionMode,
                        clickTogglesSelection = allowSelection && selectionMode,
                        modifier = Modifier.onGloballyPositioned {
                            onFileBoundsChanged(file.path, it.boundsInRoot())
                        },
                        onOpen = { onOpen(file) },
                        onLongPress = null,
                        onSelectionToggle = { onToggleSelection(file.path) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferLazyGridGallery(
    sections: List<TransferGallerySection>,
    thumbnailBitmaps: Map<String, Bitmap>,
    ratings: Map<String, Int>,
    selectedPaths: Set<String>,
    thumbnailScale: Float,
    allowSelection: Boolean,
    selectionMode: Boolean,
    onThumbnailScaleChange: (Float) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit,
    onFileBoundsChanged: (String, Rect) -> Unit,
    layoutSpec: TransferGalleryLayoutSpec,
    modifier: Modifier = Modifier
) {
    var pinchInProgress by remember(sections.size) { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = modifier.rememberTransferZoomModifier(
            gestureKey = sections.size,
            thumbnailScale = thumbnailScale,
            onThumbnailScaleChange = onThumbnailScaleChange,
            onPinchStateChange = { pinchInProgress = it }
        )
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val layoutMetrics = remember(maxWidth, thumbnailScale, density, layoutSpec) {
            resolveTransferGalleryLayoutMetrics(
                availableWidth = maxWidth,
                thumbnailScale = thumbnailScale,
                baseTargetWidth = layoutSpec.gridBaseWidth,
                layoutSpec = layoutSpec,
                density = density.density
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(layoutMetrics.columns),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(layoutMetrics.spacing),
            verticalArrangement = Arrangement.spacedBy(layoutMetrics.spacing),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            sections.forEach { section ->
                item(
                    key = "section-${section.key}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "section_header" }
                ) {
                    TransferGallerySectionHeader(section = section)
                }
                gridItems(
                    items = section.files,
                    key = { it.path },
                    contentType = { "media_tile" }
                ) { file ->
                    TransferThumbnailRequestEffect(
                        file = file,
                        requestedEdgePx = layoutMetrics.requestedThumbnailEdgePx,
                        onRequestThumbnail = onRequestThumbnail
                    )
                    TransferThumbnailCard(
                        file = file,
                        thumbnailBitmap = thumbnailBitmaps[file.path],
                        rating = ratings[file.path] ?: 0,
                        selected = file.path in selectedPaths,
                        selectionMode = selectionMode,
                        clickTogglesSelection = allowSelection && selectionMode,
                        interactionEnabled = !pinchInProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                onFileBoundsChanged(file.path, it.boundsInRoot())
                            },
                        fixedAspectRatio = 1f,
                        onOpen = { onOpen(file) },
                        onLongPress = null,
                        onSelectionToggle = { onToggleSelection(file.path) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferLazyWaterfallGallery(
    sections: List<TransferGallerySection>,
    thumbnailBitmaps: Map<String, Bitmap>,
    ratings: Map<String, Int>,
    selectedPaths: Set<String>,
    thumbnailScale: Float,
    allowSelection: Boolean,
    selectionMode: Boolean,
    onThumbnailScaleChange: (Float) -> Unit,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpen: (CameraFile) -> Unit,
    onToggleSelection: (String) -> Unit,
    onFileBoundsChanged: (String, Rect) -> Unit,
    layoutSpec: TransferGalleryLayoutSpec,
    modifier: Modifier = Modifier
) {
    var pinchInProgress by remember(sections.size) { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = modifier.rememberTransferZoomModifier(
            gestureKey = sections.size * 31,
            thumbnailScale = thumbnailScale,
            onThumbnailScaleChange = onThumbnailScaleChange,
            onPinchStateChange = { pinchInProgress = it }
        )
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val layoutMetrics = remember(maxWidth, thumbnailScale, density, layoutSpec) {
            resolveTransferGalleryLayoutMetrics(
                availableWidth = maxWidth,
                thumbnailScale = thumbnailScale,
                baseTargetWidth = layoutSpec.waterfallBaseWidth,
                layoutSpec = layoutSpec,
                density = density.density
            )
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(layoutMetrics.columns),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(layoutMetrics.spacing),
            verticalItemSpacing = layoutMetrics.spacing,
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            sections.forEach { section ->
                item(
                    key = "section-${section.key}",
                    span = StaggeredGridItemSpan.FullLine,
                    contentType = "section_header"
                ) {
                    TransferGallerySectionHeader(section = section)
                }
                staggeredItems(
                    items = section.files,
                    key = { it.path },
                    contentType = { "media_tile" }
                ) { file ->
                    TransferThumbnailRequestEffect(
                        file = file,
                        requestedEdgePx = layoutMetrics.requestedThumbnailEdgePx,
                        onRequestThumbnail = onRequestThumbnail
                    )
                    TransferThumbnailCard(
                        file = file,
                        thumbnailBitmap = thumbnailBitmaps[file.path],
                        rating = ratings[file.path] ?: 0,
                        selected = file.path in selectedPaths,
                        selectionMode = selectionMode,
                        clickTogglesSelection = allowSelection && selectionMode,
                        interactionEnabled = !pinchInProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                onFileBoundsChanged(file.path, it.boundsInRoot())
                            },
                        fixedAspectRatio = if (layoutMetrics.compactMode) 1f else null,
                        onOpen = { onOpen(file) },
                        onLongPress = null,
                        onSelectionToggle = { onToggleSelection(file.path) }
                    )
                }
            }
        }
    }
}

internal fun resolveTransferGalleryLayoutMetrics(
    availableWidth: Dp,
    thumbnailScale: Float,
    baseTargetWidth: Dp,
    layoutSpec: TransferGalleryLayoutSpec,
    density: Float
): TransferGalleryLayoutMetrics {
    val compactMode = layoutSpec.compactColumns != null &&
        thumbnailScale <= layoutSpec.compactScaleThreshold
    val baseSpacing = if (compactMode) layoutSpec.compactSpacing else layoutSpec.regularSpacing
    val scaledTargetWidth = (baseTargetWidth * thumbnailScale).coerceAtLeast(1.dp)
    val estimatedColumns = floor(
        ((availableWidth + baseSpacing) / (scaledTargetWidth + baseSpacing)).toDouble()
    )
        .toInt()
        .coerceAtLeast(1)
    val initialColumns = if (compactMode) {
        layoutSpec.compactColumns?.coerceAtLeast(1) ?: estimatedColumns
    } else {
        estimatedColumns
    }
    val adaptiveSpacing = when {
        initialColumns >= 5 -> 4.dp
        initialColumns >= 3 -> 6.dp
        else -> 8.dp
    }
    val spacing = if (baseSpacing <= adaptiveSpacing) baseSpacing else adaptiveSpacing
    val computedColumns = floor(
        ((availableWidth + spacing) / (scaledTargetWidth + spacing)).toDouble()
    )
        .toInt()
        .coerceAtLeast(1)
    val columns = if (compactMode) {
        layoutSpec.compactColumns?.coerceAtLeast(1) ?: computedColumns
    } else {
        computedColumns
    }
    val totalSpacing = spacing * (columns - 1)
    val itemSize = ((availableWidth - totalSpacing) / columns).coerceAtLeast(1.dp)
    val requestedThumbnailEdgePx = ((itemSize.value * density) * layoutSpec.thumbnailQualityMultiplier)
        .toInt()
        .coerceIn(layoutSpec.minThumbnailEdgePx, layoutSpec.maxThumbnailEdgePx)
    return TransferGalleryLayoutMetrics(
        columns = columns,
        spacing = spacing,
        itemSize = itemSize,
        requestedThumbnailEdgePx = requestedThumbnailEdgePx,
        compactMode = compactMode
    )
}

@Composable
internal fun TransferThumbnailRequestEffect(
    file: CameraFile,
    requestedEdgePx: Int,
    onRequestThumbnail: (CameraFile, Int) -> Unit
) {
    LaunchedEffect(file.path, file.thumbnailUri, file.modifiedTime, requestedEdgePx) {
        onRequestThumbnail(file, requestedEdgePx)
    }
}

@Composable
internal fun TransferThumbnailCard(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    rating: Int,
    selected: Boolean,
    selectionMode: Boolean,
    clickTogglesSelection: Boolean,
    fixedAspectRatio: Float?,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)?,
    onSelectionToggle: () -> Unit,
    modifier: Modifier = Modifier,
    interactionEnabled: Boolean = true
) {
    Box(
        modifier = modifier
            .testTag(PixGoTestTags.galleryFileCard(file.path))
            .clip(RoundedCornerShape(4.dp))
            .background(PixGoTheme.extendedColors.outlineFaint)
            .then(
                if (selected) {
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
                onClick = {
                    if (clickTogglesSelection) onSelectionToggle() else onOpen()
                },
                onLongClick = onLongPress
            )
    ) {
        TransferThumbnailContent(
            file = file,
            thumbnailBitmap = thumbnailBitmap,
            rating = rating,
            selected = selected,
            fixedAspectRatio = fixedAspectRatio
        )
    }
}

@Composable
private fun TransferListItem(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    rating: Int,
    selected: Boolean,
    selectionMode: Boolean,
    clickTogglesSelection: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)?,
    onSelectionToggle: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val itemPadding = if (adaptiveLayout.isCompact) 10.dp else 12.dp
    val thumbnailWidth = if (adaptiveLayout.isCompact) 88.dp else 108.dp
    val itemSpacing = if (adaptiveLayout.isCompact) 10.dp else 12.dp

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PixGoTestTags.galleryFileCard(file.path))
            .combinedClickable(
                onClick = {
                    if (clickTogglesSelection) onSelectionToggle() else onOpen()
                },
                onLongClick = onLongPress
            ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            }
        )
        ) {
            val metaText = remember(file.path, file.modifiedTime, file.size, file.type) {
                buildTransferListMeta(file)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(itemPadding),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.width(thumbnailWidth),
                shape = RoundedCornerShape(18.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                }
            ) {
                TransferThumbnailContent(
                    file = file,
                    thumbnailBitmap = thumbnailBitmap,
                    rating = rating,
                    selected = selected,
                    fixedAspectRatio = 1.1f
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (rating > 0) {
                    Text(
                        text = localizedText("$rating 星", "$rating stars", "${rating}星"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferThumbnailContent(
    file: CameraFile,
    thumbnailBitmap: Bitmap?,
    rating: Int,
    selected: Boolean,
    fixedAspectRatio: Float?,
    modifier: Modifier = Modifier
) {
    val validBitmap = thumbnailBitmap?.takeIf { !it.isRecycled }
    val bitmapAspectRatio = validBitmap.aspectRatioOrNull()
    val adaptiveAspectRatio = remember(file.imageWidth, file.imageHeight, bitmapAspectRatio) {
        resolveTransferThumbnailAspectRatio(
            imageWidth = file.imageWidth,
            imageHeight = file.imageHeight,
            bitmapAspectRatio = bitmapAspectRatio
        )
    }
    val cardAspectRatio = fixedAspectRatio ?: adaptiveAspectRatio

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(cardAspectRatio)
            .background(PixGoTheme.extendedColors.outlineFaint)
    ) {
        if (validBitmap != null) {
            // asImageBitmap 在 Bitmap 被并发 recycle 时会抛异常，导致整页白屏；失败时回退占位。
            val imageBitmap = runCatching { validBitmap.asImageBitmap() }.getOrNull()
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PixGoTheme.extendedColors.outlineFaint)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f))
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = file.type.placeholderIcon(),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.54f)
                )
            }
        }

        if (rating > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PixGoIcons.Star,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                    tint = PixGoTheme.extendedColors.starHighlight
                )
            }
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PixGoIcons.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        )
                        .padding(6.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

private fun transferViewModes(language: AppLanguage): List<TransferViewModeItem> {
    return listOf(
        TransferViewModeItem(ViewMode.GRID, AppStrings.resolve(language, AppStringKey.VIEW_MODE_GRID), PixGoIcons.GridView),
        TransferViewModeItem(ViewMode.LIST, AppStrings.resolve(language, AppStringKey.VIEW_MODE_LIST), PixGoIcons.List),
        TransferViewModeItem(ViewMode.WATERFALL, AppStrings.resolve(language, AppStringKey.VIEW_MODE_WATERFALL), PixGoIcons.Landscape)
    )
}

private fun transferSortOptions(language: AppLanguage): List<TransferSortOption> {
    return listOf(
        TransferSortOption(SortBy.TIME, AppStrings.resolve(language, AppStringKey.SORT_BY_TIME), PixGoIcons.Schedule),
        TransferSortOption(SortBy.SIZE, AppStrings.resolve(language, AppStringKey.SORT_BY_SIZE), PixGoIcons.Storage),
        TransferSortOption(SortBy.NAME, AppStrings.resolve(language, AppStringKey.SORT_BY_NAME), PixGoIcons.Sort)
    )
}

internal fun buildTransferGallerySections(
    files: List<CameraFile>,
    sortBy: SortBy,
    language: AppLanguage,
    ratings: Map<String, Int>,
    showRatedSection: Boolean
): List<TransferGallerySection> {
    val ratedFiles = files
        .filter { (ratings[it.path] ?: 0) > 0 }
        .sortedWith(
            compareByDescending<CameraFile> { ratings[it.path] ?: 0 }
                .thenByDescending { it.modifiedTime }
                .thenBy { it.name.lowercase(Locale.getDefault()) }
        )
    val remainingFiles = if (showRatedSection) {
        val ratedPaths = ratedFiles.map { it.path }.toSet()
        files.filterNot { file -> file.path in ratedPaths }
    } else {
        files
    }

    val ratedSection = if (showRatedSection && ratedFiles.isNotEmpty()) {
        listOf(
            TransferGallerySection(
                key = "rated",
                title = when (language) {
                    AppLanguage.ENGLISH -> "Rated"
                    AppLanguage.JAPANESE -> "星評価"
                    else -> "星级"
                },
                subtitle = when (language) {
                    AppLanguage.ENGLISH -> "Sorted by stars"
                    AppLanguage.JAPANESE -> "星順に並べ替え"
                    else -> "按评分由高到低排列"
                },
                files = ratedFiles
            )
        )
    } else {
        emptyList()
    }

    val groupedSections = when (sortBy) {
        SortBy.TIME -> buildTransferTimelineSections(remainingFiles, language)
        SortBy.SIZE -> buildTransferSizeSections(remainingFiles, language)
        SortBy.NAME -> buildTransferNameSections(remainingFiles, language)
        else -> buildTransferTimelineSections(remainingFiles, language)
    }

    return ratedSection + groupedSections
}

private fun buildTransferTimelineSections(
    files: List<CameraFile>,
    language: AppLanguage
): List<TransferGallerySection> {
    val sortedFiles = files.sortedByDescending { it.modifiedTime }
    return sortedFiles
        .groupBy { file -> transferTimelineTitle(file.modifiedTime, language) }
        .map { (title, dayFiles) ->
            TransferGallerySection(
                key = "timeline-$title",
                title = title,
                subtitle = countLabel(dayFiles.size, language),
                files = dayFiles.sortedByDescending { it.modifiedTime }
            )
        }
}

private fun buildTransferSizeSections(
    files: List<CameraFile>,
    language: AppLanguage
): List<TransferGallerySection> {
    val buckets = listOf(
        Triple(when (language) {
            AppLanguage.ENGLISH -> "100 MB+"
            AppLanguage.JAPANESE -> "100 MB以上"
            else -> "100 MB 以上"
        }, 100L * 1024 * 1024, Long.MAX_VALUE),
        Triple("20 MB - 100 MB", 20L * 1024 * 1024, 100L * 1024 * 1024 - 1),
        Triple("5 MB - 20 MB", 5L * 1024 * 1024, 20L * 1024 * 1024 - 1),
        Triple("1 MB - 5 MB", 1L * 1024 * 1024, 5L * 1024 * 1024 - 1),
        Triple(when (language) {
            AppLanguage.ENGLISH -> "Under 1 MB"
            AppLanguage.JAPANESE -> "1 MB未満"
            else -> "1 MB 以下"
        }, 0L, 1L * 1024 * 1024 - 1)
    )

    return buckets.mapNotNull { (title, minBytes, maxBytes) ->
        val bucketFiles = files
            .filter { it.size in minBytes..maxBytes }
            .sortedByDescending { it.size }
        if (bucketFiles.isEmpty()) {
            null
        } else {
            TransferGallerySection(
                key = "size-$title",
                title = title,
                subtitle = countLabel(bucketFiles.size, language),
                files = bucketFiles
            )
        }
    }
}

private fun buildTransferNameSections(
    files: List<CameraFile>,
    language: AppLanguage
): List<TransferGallerySection> {
    return files
        .sortedBy { it.name.lowercase(Locale.getDefault()) }
        .groupBy { file ->
            file.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
        }
        .toSortedMap()
        .map { (title, groupedFiles) ->
            TransferGallerySection(
                key = "name-$title",
                title = title,
                subtitle = countLabel(groupedFiles.size, language),
                files = groupedFiles
            )
        }
}

private fun Bitmap?.aspectRatioOrNull(): Float? {
    if (this == null || width <= 0 || height <= 0) return null
    return width.toFloat() / height.toFloat()
}

internal fun resolveTransferThumbnailAspectRatio(
    imageWidth: Int,
    imageHeight: Int,
    bitmapAspectRatio: Float?
): Float {
    return bitmapAspectRatio
        ?.takeIf { it.isFinite() && it > 0f }
        ?.coerceIn(0.4f, 2.5f)
        ?: if (imageWidth > 0 && imageHeight > 0) {
            (imageWidth.toFloat() / imageHeight.toFloat()).coerceIn(0.4f, 2.5f)
        } else {
            1f
        }
}

private fun transferTimelineTitle(timestamp: Long, language: AppLanguage): String {
    if (timestamp <= 0L) {
        return when (language) {
            AppLanguage.ENGLISH -> "Earlier"
            AppLanguage.JAPANESE -> "それ以前"
            else -> "更早"
        }
    }

    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val todayKey = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
    val targetKey = target.get(Calendar.YEAR) * 1000 + target.get(Calendar.DAY_OF_YEAR)

    return when (todayKey - targetKey) {
        0 -> when (language) {
            AppLanguage.ENGLISH -> "Today"
            AppLanguage.JAPANESE -> "今日"
            else -> "今天"
        }
        1 -> when (language) {
            AppLanguage.ENGLISH -> "Yesterday"
            AppLanguage.JAPANESE -> "昨日"
            else -> "昨天"
        }
        else -> {
            val pattern = when (language) {
                AppLanguage.ENGLISH -> "MMM d"
                AppLanguage.JAPANESE -> "M月d日"
                else -> "M月d日"
            }
            formatDate(timestamp, pattern)
        }
    }
}

private fun buildTransferListMeta(file: CameraFile): String {
    val dateLabel = if (file.modifiedTime > 0L) {
        file.modifiedTime.toDateTimeText()
    } else {
        "--"
    }
    return "${file.type.displayName.uppercase(Locale.getDefault())}  |  ${file.size.formatReadableSize()}  |  $dateLabel"
}

private fun FileType.placeholderIcon(): ImageVector = when (this) {
    FileType.JPEG -> PixGoIcons.Photo
    FileType.RAW -> PixGoIcons.Camera
    FileType.VIDEO -> PixGoIcons.Video
    FileType.OTHER -> PixGoIcons.Image
}

private fun countLabel(count: Int, language: AppLanguage): String {
    return when (language) {
        AppLanguage.ENGLISH -> "$count items"
        AppLanguage.JAPANESE -> "${count}件"
        else -> "$count 项"
    }
}

