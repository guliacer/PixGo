@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.AssetPhoto
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import com.pixgo.app.ui.components.StudioPageHeading
import com.pixgo.app.ui.components.StudioEmptyState
import com.pixgo.app.ui.components.StudioBackButton
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.data.PhotographyProjectRecord
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.R
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.AssetLibraryViewModel
import com.pixgo.app.viewmodel.AssetLibraryStatus
import com.pixgo.app.viewmodel.AssetViewMode

@Composable
fun AssetLibraryScreen(
    viewModel: AssetLibraryViewModel,
    onBack: () -> Unit,
    onOpenFile: (AssetSummary) -> Unit,
    onOpenDirectory: (AssetSummary) -> Boolean,
    onOpenGallerySync: () -> Unit,
    onOpenAi: () -> Unit,
    onRetouch: (AssetSummary) -> Unit,
    worksOnly: Boolean = false
) {
    val state by viewModel.state.collectAsState()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val filterScrollState = rememberScrollState()
    var showCreateProject by rememberSaveable { mutableStateOf(false) }
    var showProjectMenu by rememberSaveable { mutableStateOf(false) }
    var showProjectPicker by rememberSaveable { mutableStateOf(false) }
    var projectName by rememberSaveable { mutableStateOf("") }

    var showManage by rememberSaveable { mutableStateOf(false) }
    val visibleAssets = remember(state.assets, worksOnly) { if (worksOnly) state.assets.filter { it.asset.sourceType.startsWith("AI_") } else state.assets }
    PixGoScaffold(topBar = {
        PixGoTopAppBar(title = { Text(stringResource(if (worksOnly) R.string.studio_works_title else R.string.studio_nav_assets)) },
            navigationIcon = { StudioBackButton(onBack, localizedText("返回", "Back", "戻る")) },
            actions = {
                IconButton(onClick = onOpenAi, modifier = Modifier.testTag(PixGoTestTags.AI_OPEN)) { Icon(PixGoIcons.Edit, stringResource(R.string.ai_entry)) }
                Box {
                    IconButton(onClick = { showManage = true }) { Icon(PixGoIcons.Filter, stringResource(R.string.studio_manage)) }
                    DropdownMenu(expanded = showManage, onDismissRequest = { showManage = false }) {
                        DropdownMenuItem(text = { Text(localizedText("新建项目", "New project", "新規プロジェクト")) }, onClick = { showManage = false; showCreateProject = true })
                        DropdownMenuItem(text = { Text(localizedText("Gallery 同步", "Gallery sync", "Gallery 同期")) }, onClick = { showManage = false; onOpenGallerySync() })
                        DropdownMenuItem(text = { Text(if (state.hasMoreToIndex) localizedText("继续索引下一批", "Index next batch", "次のバッチを索引") else localizedText("重新扫描保存目录", "Rescan save folder", "保存先を再スキャン")) },
                            enabled = !state.isIndexing, modifier = Modifier.testTag(PixGoTestTags.ASSET_LIBRARY_RESCAN), onClick = { showManage = false; viewModel.indexSavedFiles() })
                    }
                }
            })
    }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp).semantics { testTagsAsResourceId = true }.testTag(PixGoTestTags.ASSET_LIBRARY_ROOT)) {
        val compactHeight = maxHeight < 480.dp
        val filterModifier = if (compactHeight) Modifier.heightIn(max = maxHeight * 0.5f).verticalScroll(filterScrollState) else Modifier
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(filterModifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!compactHeight) Text(stringResource(if (worksOnly) R.string.studio_works_hint else R.string.studio_library_hint),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            OutlinedTextField(state.query, viewModel::setQuery, modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_LIBRARY_SEARCH),
                singleLine = true, shape = MaterialTheme.shapes.large,
                placeholder = { Text(stringResource(R.string.studio_search), style = MaterialTheme.typography.bodyMedium) })
            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { MediaFilterChip(state.mediaFilter == FILTER_ALL, localizedText("全部", "All", "すべて")) { viewModel.setMediaFilter(FILTER_ALL) } }
                item { FilterChip(state.favoritesOnly, { viewModel.setFavoritesOnly(!state.favoritesOnly) }, label = { Text(localizedText("收藏", "Favorites", "お気に入り")) }, modifier = Modifier.testTag(PixGoTestTags.ASSET_LIBRARY_FAVORITES)) }
                if (!worksOnly) {
                    item { MediaFilterChip(state.mediaFilter == FILTER_IMAGE, localizedText("照片", "Photos", "写真")) { viewModel.setMediaFilter(FILTER_IMAGE) } }
                    item { MediaFilterChip(state.mediaFilter == FILTER_RAW, "RAW") { viewModel.setMediaFilter(FILTER_RAW) } }
                    item { MediaFilterChip(state.mediaFilter == FILTER_VIDEO, localizedText("视频", "Videos", "動画")) { viewModel.setMediaFilter(FILTER_VIDEO) } }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { showProjectMenu = true }) { Text(projectLabel(state.selectedProjectId, state.projects), maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(PixGoIcons.ExpandMore, null, Modifier.size(18.dp)) }
                    DropdownMenu(showProjectMenu, { showProjectMenu = false }) {
                        DropdownMenuItem(text = { Text(localizedText("全部项目", "All projects", "すべてのプロジェクト")) }, onClick = { viewModel.setProjectFilter(null); showProjectMenu = false })
                        DropdownMenuItem(text = { Text(localizedText("未归档", "Unassigned", "未整理")) }, onClick = { viewModel.setProjectFilter(UNASSIGNED_PROJECT); showProjectMenu = false })
                        state.projects.forEach { project -> DropdownMenuItem(text = { Text(project.name) }, onClick = { viewModel.setProjectFilter(project.projectId); showProjectMenu = false }) }
                    }
                }
                Text(visibleAssets.size.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AssetGridColumnPicker(state.gridColumns, state.viewMode == AssetViewMode.GRID) { columns ->
                    if (state.viewMode != AssetViewMode.GRID || state.gridColumns != columns) {
                        val index = if (state.viewMode == AssetViewMode.LIST) listState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
                        gridState.requestScrollToItem(index.coerceAtMost((visibleAssets.size - 1).coerceAtLeast(0)))
                        viewModel.setGridColumns(columns)
                    }
                }
                IconButton(onClick = {
                    if (state.viewMode != AssetViewMode.LIST) {
                        listState.requestScrollToItem(gridState.firstVisibleItemIndex.coerceAtMost((visibleAssets.size - 1).coerceAtLeast(0)))
                        viewModel.setViewMode(AssetViewMode.LIST)
                    }
                }, modifier = Modifier.testTag(PixGoTestTags.ASSET_LIBRARY_LIST_MODE)) { Icon(PixGoIcons.List, localizedText("列表视图", "List view", "リスト表示"), tint = if (state.viewMode == AssetViewMode.LIST) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (state.isIndexing) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.statusMessage?.let { status ->
                Text(when (status) {
                    AssetLibraryStatus.PROJECT_READY -> localizedText("项目已创建", "Project created", "プロジェクトを作成しました")
                    AssetLibraryStatus.PROJECT_NAME_REQUIRED -> localizedText("请输入项目名称", "Enter a project name", "プロジェクト名を入力してください")
                    AssetLibraryStatus.PROJECT_ASSIGNED -> localizedText("已归档到项目", "Assigned to project", "プロジェクトに整理しました")
                    AssetLibraryStatus.PROJECT_UNASSIGNED -> localizedText("已移出项目", "Removed from project", "プロジェクトから削除しました")
                    AssetLibraryStatus.INDEX_FAILED -> localizedText("索引失败，请检查保存目录后重试", "Indexing failed. Check the save folder and retry", "索引できませんでした。保存先を確認して再試行してください")
                    AssetLibraryStatus.INDEX_PARTIAL -> localizedText("部分素材索引失败，可重新扫描重试", "Some assets could not be indexed. Rescan to retry", "一部の素材を索引できませんでした。再スキャンしてください")
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            }
            if (visibleAssets.isEmpty() && !state.isIndexing) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    StudioEmptyState(stringResource(if (worksOnly) R.string.studio_works_empty else R.string.studio_no_recent),
                        stringResource(if (worksOnly) R.string.studio_works_empty_hint else R.string.studio_library_hint)) {
                        Button(onClick = if (worksOnly) onOpenAi else onOpenGallerySync) { Text(stringResource(if (worksOnly) R.string.ai_entry else R.string.studio_import_sync)) }
                    }
                }
            } else when (state.viewMode) {
                AssetViewMode.GRID -> AssetGrid(Modifier.weight(1f), visibleAssets, viewModel::openAsset, viewModel::toggleFavorite, viewModel::loadThumbnail, gridState, state.gridColumns)
                AssetViewMode.LIST -> AssetList(Modifier.weight(1f), visibleAssets, viewModel::openAsset, viewModel::toggleFavorite, viewModel::loadThumbnail, listState)
            }
        }
        }
    }

    if (showCreateProject) {
        AlertDialog(
            onDismissRequest = { showCreateProject = false },
            title = { Text(localizedText("新建摄影项目", "New photography project", "新規撮影プロジェクト")) },
            text = {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    singleLine = true,
                    label = { Text(localizedText("项目名称", "Project name", "プロジェクト名")) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createProject(projectName)
                        projectName = ""
                        showCreateProject = false
                    }
                ) { Text(localizedText("创建", "Create", "作成")) }
            },
            dismissButton = { TextButton(onClick = { showCreateProject = false }) { Text(localizedText("取消", "Cancel", "キャンセル")) } }
        )
    }

    state.selectedAsset?.let { asset ->
        AssetPhotoViewer(
            asset = asset,
            assets = visibleAssets,
            projects = state.projects,
            onSelect = viewModel::openAsset,
            onOpenDirectory = onOpenDirectory,
            onDismiss = viewModel::closeAsset,
            onFavorite = viewModel::toggleFavorite,
            onOpen = { selected -> viewModel.closeAsset(); onOpenFile(selected) },
            onAssignProject = { showProjectPicker = true },
            onRetouch = { selected -> viewModel.closeAsset(); onRetouch(selected) },
            onLoadThumbnail = viewModel::loadThumbnail,
            onLoadPreview = viewModel::loadPreview
        )
        if (showProjectPicker) {
            ProjectPickerDialog(
                projects = state.projects,
                selectedProjectId = asset.projectIds.firstOrNull(),
                onDismiss = { showProjectPicker = false },
                onSelect = { projectId ->
                    viewModel.assignProject(asset, projectId)
                    showProjectPicker = false
                }
            )
        }
    }
}

@Composable
private fun MediaFilterChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun AssetGridColumnPicker(columns: Int, gridActive: Boolean, onSelect: (Int) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(R.string.asset_grid_choose_columns, columns)
    val currentColumnsLabel = stringResource(R.string.asset_grid_columns, columns)
    val tint = if (gridActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        TextButton(
            onClick = {
                if (!gridActive) onSelect(columns)
                expanded = true
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag(PixGoTestTags.ASSET_LIBRARY_GRID_MODE).semantics {
                contentDescription = description
                stateDescription = currentColumnsLabel
                selected = gridActive
            },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Icon(PixGoIcons.GridView, null, Modifier.size(20.dp), tint = tint)
            Spacer(Modifier.width(4.dp))
            Icon(PixGoIcons.ExpandMore, null, Modifier.size(16.dp), tint = tint)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(224.dp).semantics { testTagsAsResourceId = true }
                .testTag(PixGoTestTags.ASSET_LIBRARY_GRID_COLUMNS_MENU),
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            AssetGridDensitySlider(columns, onSelect)
        }
    }
}

@Composable
private fun AssetGridDensitySlider(columns: Int, onSelect: (Int) -> Unit) {
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val currentLabel = stringResource(R.string.asset_grid_columns_short, columns)
    val controlLabel = stringResource(R.string.asset_grid_columns_control)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.asset_grid_columns_short, 2), Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.asset_grid_columns_short, 4), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.asset_grid_columns_short, 6), Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = columns.toFloat(),
            onValueChange = { onSelect(it.roundToInt().coerceIn(2, 6)) },
            valueRange = 2f..6f,
            steps = 3,
            modifier = Modifier.fillMaxWidth().height(40.dp)
                .testTag(PixGoTestTags.ASSET_LIBRARY_GRID_COLUMNS_SLIDER)
                .semantics { contentDescription = controlLabel; stateDescription = currentLabel },
            thumb = {
                Surface(Modifier.size(20.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp) {
                    Box(Modifier.padding(3.dp).background(activeColor, CircleShape))
                }
            },
            track = { sliderState ->
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2f
                    drawLine(trackColor, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height, cap = StrokeCap.Round)
                    val fraction = ((sliderState.value - 2f) / 4f).coerceIn(0f, 1f)
                    drawLine(activeColor.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width * fraction, y),
                        strokeWidth = size.height, cap = StrokeCap.Round)
                }
            }
        )
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(6.dp)) {
            (2..6).forEach { count ->
                val x = size.width * (count - 2) / 4f
                drawLine(if (count == columns) activeColor else trackColor, Offset(x, 0f),
                    Offset(x, if (count == columns) 4.dp.toPx() else 2.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun AssetGrid(
    modifier: Modifier,
    assets: List<AssetSummary>,
    onOpen: (AssetSummary) -> Unit,
    onFavorite: (AssetSummary) -> Unit,
    onLoadThumbnail: suspend (AssetSummary) -> Bitmap?,
    gridState: LazyGridState,
    columns: Int
) {
    val spacing = if (columns >= 4) 4.dp else 8.dp
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_LIBRARY_GRID),
        verticalArrangement = Arrangement.spacedBy(spacing),
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        items(assets, key = { it.asset.assetId }) { asset ->
            AssetCard(asset, onOpen, onFavorite, onLoadThumbnail, gridColumns = columns)
        }
    }
}

@Composable
private fun AssetList(
    modifier: Modifier,
    assets: List<AssetSummary>,
    onOpen: (AssetSummary) -> Unit,
    onFavorite: (AssetSummary) -> Unit,
    onLoadThumbnail: suspend (AssetSummary) -> Bitmap?,
    listState: LazyListState
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_LIBRARY_LIST),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(assets, key = { it.asset.assetId }) { asset ->
            AssetCard(asset, onOpen, onFavorite, onLoadThumbnail)
        }
    }
}

@Composable
private fun AssetCard(
    summary: AssetSummary,
    onOpen: (AssetSummary) -> Unit,
    onFavorite: (AssetSummary) -> Unit,
    onLoadThumbnail: suspend (AssetSummary) -> Bitmap?,
    gridColumns: Int? = null
) {
    val asset = summary.asset
    val dense = gridColumns != null && gridColumns >= 4
    Card(onClick = { onOpen(summary) }, modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.assetCard(asset.assetId)),
        shape = if (gridColumns != null && gridColumns >= 3) MaterialTheme.shapes.small else MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))) {
        if (gridColumns != null) {
            Box {
                AssetPhoto(summary, onLoadThumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
                if (gridColumns == 2 || asset.mediaType != "IMAGE") {
                    Surface(
                        Modifier.align(if (gridColumns >= 3) Alignment.BottomStart else Alignment.TopStart).padding(if (gridColumns == 2) 8.dp else 4.dp),
                        shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    ) {
                        Text(if (asset.mediaType == "IMAGE") localizedText("照片", "Photo", "写真") else asset.mediaType,
                            Modifier.padding(horizontal = if (dense) 4.dp else 7.dp, vertical = if (dense) 2.dp else 4.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (!dense) {
                    IconButton(onClick = { onFavorite(summary) }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                            Icon(if (asset.isFavorite) PixGoIcons.Heart else PixGoIcons.StarBorder,
                                localizedText("切换收藏", "Toggle favorite", "お気に入りを切り替え"), Modifier.padding(7.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else if (asset.isFavorite) {
                    Surface(Modifier.align(Alignment.TopEnd).padding(4.dp), shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                        Icon(PixGoIcons.Heart, stringResource(R.string.asset_viewer_favorited),
                            Modifier.padding(4.dp).size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (!dense) {
                Column(Modifier.padding(if (gridColumns == 2) 12.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(asset.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = if (gridColumns == 2) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium)
                    if (gridColumns == 2) Text(assetMeta(asset), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AssetPhoto(summary, onLoadThumbnail, Modifier.size(68.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(asset.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(assetMeta(asset), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onFavorite(summary) }) { Icon(if (asset.isFavorite) PixGoIcons.Heart else PixGoIcons.StarBorder, localizedText("切换收藏", "Toggle favorite", "お気に入りを切り替え"), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

@Composable
private fun AssetTypeBadge(type: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
        Text(type, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EmptyAssetState(modifier: Modifier, onOpenGallerySync: () -> Unit) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(localizedText("还没有素材", "No assets yet", "素材がありません"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(localizedText("导入照片、RAW 或视频后会自动出现在这里。", "Imported photos, RAW files, and videos appear here automatically.", "写真、RAW、動画を取り込むとここに表示されます。"), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onOpenGallerySync) { Text(localizedText("打开导入与同步", "Open import and sync", "取り込みと同期を開く")) }
    }
}

@Composable
private fun ProjectPickerDialog(
    projects: List<PhotographyProjectRecord>,
    selectedProjectId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("归档到项目", "Assign to project", "プロジェクトに整理")) },
        text = {
            Column {
                TextButton(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(localizedText("未归档", "Unassigned", "未整理"))
                }
                projects.forEach { project ->
                    TextButton(onClick = { onSelect(project.projectId) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (project.projectId == selectedProjectId) "✓ ${project.name}" else project.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(localizedText("关闭", "Close", "閉じる")) } }
    )
}

@Composable
private fun projectLabel(projectId: String?, projects: List<PhotographyProjectRecord>): String = when {
    projectId == null -> localizedText("全部项目", "All projects", "すべてのプロジェクト")
    projectId == UNASSIGNED_PROJECT -> localizedText("未归档", "Unassigned", "未整理")
    else -> projects.firstOrNull { it.projectId == projectId }?.name ?: localizedText("项目", "Project", "プロジェクト")
}

private fun assetMeta(asset: com.pixgo.app.data.MediaAssetRecord): String {
    val size = when {
        asset.byteSize >= 1024L * 1024L -> "%.1f MB".format(asset.byteSize / (1024f * 1024f))
        asset.byteSize >= 1024L -> "%.1f KB".format(asset.byteSize / 1024f)
        else -> "${asset.byteSize} B"
    }
    return if (asset.width > 0 && asset.height > 0) "$size · ${asset.width}×${asset.height}" else size
}

private const val FILTER_ALL = "ALL"
private const val FILTER_IMAGE = "IMAGE"
private const val FILTER_RAW = "RAW"
private const val FILTER_VIDEO = "VIDEO"
private const val UNASSIGNED_PROJECT = "__unassigned__"
