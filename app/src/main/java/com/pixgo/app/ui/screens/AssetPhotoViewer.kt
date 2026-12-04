@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.pixgo.app.ui.screens

import android.content.ClipData
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowInsetsController
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pixgo.app.R
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.PhotoPreviewResult
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.data.PhotographyProjectRecord
import com.pixgo.app.ui.components.AssetPhoto
import com.pixgo.app.ui.components.photoContentKey
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.PhotoViewerPageUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Asset controls around the existing viewer renderer. Originals are never modified. */
@Composable
internal fun AssetPhotoViewer(
    asset: AssetSummary,
    assets: List<AssetSummary>,
    projects: List<PhotographyProjectRecord>,
    onSelect: (AssetSummary) -> Unit,
    onOpenDirectory: (AssetSummary) -> Boolean,
    onDismiss: () -> Unit,
    onFavorite: (AssetSummary) -> Unit,
    onOpen: (AssetSummary) -> Unit,
    onAssignProject: () -> Unit,
    onRetouch: (AssetSummary) -> Unit,
    onLoadThumbnail: suspend (AssetSummary) -> Bitmap?,
    onLoadPreview: suspend (AssetSummary) -> PhotoPreviewResult?
) {
    // Preserve this browsing session when favoriting/archiving changes the filtered grid.
    val session = remember { (assets + asset).distinctBy { it.asset.assetId } }
    val pager = rememberPagerState(
        initialPage = session.indexOfFirst { it.asset.assetId == asset.asset.assetId }.coerceAtLeast(0),
        pageCount = { session.size }
    )
    val filmstrip = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var chrome by rememberSaveable { mutableStateOf(true) }
    var details by rememberSaveable { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val page = session[pager.currentPage]
    val current = asset.takeIf { it.asset.assetId == page.asset.assetId }
        ?: assets.firstOrNull { it.asset.assetId == page.asset.assetId } ?: page
    val colors = PixGoTheme.extendedColors
    // Viewer chrome stays legible in both app themes without introducing a second palette.
    val ink = colors.viewerScrimLight.copy(alpha = 1f)
    val muted = ink.copy(alpha = 0.64f)
    val closeViewer: () -> Unit = {
        if (details) details = false
        else if (!chrome || scale > 1.05f) { chrome = true; scale = 1f; offset = Offset.Zero }
        else onDismiss()
    }

    LaunchedEffect(pager.currentPage) {
        scale = 1f
        offset = Offset.Zero
        if (asset.asset.assetId != page.asset.assetId) onSelect(page)
        filmstrip.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0))
    }

    Dialog(onDismissRequest = closeViewer,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = closeViewer)
        AssetViewerSystemBars()
        Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }
            .testTag(PixGoTestTags.ASSET_VIEWER), color = colors.viewerBackground) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val shortScreen = maxHeight < 420.dp
                val split = maxWidth >= 720.dp || (maxWidth >= 600.dp && maxWidth > maxHeight)
                val detailsWidth = (maxWidth * 0.36f).coerceIn(280.dp, 400.dp)
                val showFilmstrip = (!shortScreen || (split && maxHeight >= 360.dp)) && session.size > 1
                val detailsMaxHeight = maxHeight * (if (shortScreen) 0.56f else 0.52f)
                LaunchedEffect(split) {
                    if (split) details = true
                    scale = 1f
                    offset = Offset.Zero
                }
                Column(Modifier.fillMaxSize()) {
                    AnimatedVisibility(chrome) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag(PixGoTestTags.ASSET_VIEWER_CLOSE)) {
                                Icon(PixGoIcons.Back, stringResource(R.string.asset_viewer_close), tint = ink)
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.asset_viewer_title), color = ink,
                                    style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(if (scale > 1.05f) stringResource(R.string.asset_viewer_count_zoom,
                                    pager.currentPage + 1, session.size, (scale * 100).toInt())
                                    else stringResource(R.string.asset_viewer_count, pager.currentPage + 1, session.size),
                                    color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            IconButton(onClick = { details = true }, modifier = Modifier.testTag(PixGoTestTags.ASSET_VIEWER_INFO)) {
                                Icon(PixGoIcons.Info, stringResource(R.string.asset_viewer_details), tint = ink)
                            }
                        }
                    }
                    Row(Modifier.weight(1f).fillMaxWidth().then(
                        if (split) Modifier.testTag(PixGoTestTags.ASSET_VIEWER_SPLIT) else Modifier
                    )) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            HorizontalPager(state = pager, key = { session[it].asset.assetId },
                                userScrollEnabled = scale <= 1.05f,
                                modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
                                val item = if (index == pager.currentPage) current else session[index]
                                AssetViewerPage(item, onLoadPreview,
                                    scale = if (index == pager.currentPage) scale else 1f,
                                    offset = if (index == pager.currentPage) offset else Offset.Zero,
                                    onTap = { chrome = !chrome },
                                    onDoubleTap = { scale = if (scale > 1.05f) 1f else 2.5f; offset = Offset.Zero },
                                    onTransform = { nextScale, nextOffset -> scale = nextScale; offset = nextOffset },
                                    onOpen = { onOpen(item) })
                            }
                            if (details && !split) AssetViewerDetails(current, projects,
                                modifier = Modifier.fillMaxWidth().heightIn(max = detailsMaxHeight),
                                onDismiss = { details = false },
                                onProject = onAssignProject,
                                onOpenDirectory = { onOpenDirectory(current) }, onOpen = { onOpen(current) })
                            AnimatedVisibility(chrome && (!details || split)) {
                                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (showFilmstrip) {
                                        LazyRow(state = filmstrip,
                                            modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_VIEWER_FILMSTRIP),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            contentPadding = PaddingValues(horizontal = 20.dp)) {
                                            itemsIndexed(session, key = { _, item -> item.asset.assetId }) { index, item ->
                                                val active = index == pager.currentPage
                                                Surface(onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                                    modifier = Modifier.size(if (split && shortScreen) 36.dp else 46.dp).semantics { selected = active }
                                                        .testTag(PixGoTestTags.assetViewerThumbnail(item.asset.assetId)),
                                                    shape = MaterialTheme.shapes.small,
                                                    border = if (active) BorderStroke(2.dp, ink) else null,
                                                    color = colors.viewerControlBackground) {
                                                    AssetPhoto(item, onLoadThumbnail,
                                                        Modifier.fillMaxSize().padding(if (active) 3.dp else 0.dp))
                                                }
                                            }
                                        }
                                    }
                                    if (!shortScreen && !details) {
                                        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(current.asset.displayName, color = ink, style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(viewerMeta(current), color = muted, style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        ViewerAction(if (current.asset.isFavorite) PixGoIcons.Heart else PixGoIcons.StarBorder,
                                            stringResource(if (current.asset.isFavorite) R.string.asset_viewer_favorited else R.string.asset_viewer_favorite),
                                            Modifier.weight(1f).testTag(PixGoTestTags.ASSET_VIEWER_FAVORITE)
                                                .semantics { selected = current.asset.isFavorite },
                                            { onFavorite(current) })
                                        ViewerAction(PixGoIcons.Folder, stringResource(R.string.asset_viewer_project),
                                            Modifier.weight(1f).testTag(PixGoTestTags.ASSET_VIEWER_PROJECT), onAssignProject)
                                        if (current.asset.mimeType in listOf("image/jpeg", "image/png", "image/webp")) {
                                            Button(onClick = { onRetouch(current) },
                                                modifier = Modifier.weight(1.5f).heightIn(min = 48.dp)
                                                    .testTag(PixGoTestTags.ASSET_VIEWER_RETOUCH), shape = CircleShape) {
                                                Icon(PixGoIcons.Edit, null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.ai_title), maxLines = 1)
                                            }
                                        } else {
                                            ViewerAction(PixGoIcons.Share, stringResource(R.string.asset_viewer_open),
                                                Modifier.weight(1.5f), { onOpen(current) })
                                        }
                                    }
                                }
                            }
                        }
                        if (details && split) {
                            Spacer(Modifier.width(8.dp))
                            AssetViewerDetails(current, projects,
                                modifier = Modifier.width(detailsWidth).fillMaxHeight(), sidePanel = true,
                                onDismiss = { details = false }, onProject = onAssignProject,
                                onOpenDirectory = { onOpenDirectory(current) }, onOpen = { onOpen(current) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = PixGoTheme.extendedColors
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 56.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = colors.viewerScrimLight.copy(alpha = 1f)),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun AssetViewerPage(
    asset: AssetSummary,
    load: suspend (AssetSummary) -> PhotoPreviewResult?,
    scale: Float,
    offset: Offset,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onTransform: (Float, Offset) -> Unit,
    onOpen: () -> Unit
) {
    val key = asset.photoContentKey()
    var result by remember(key) { mutableStateOf<PhotoPreviewResult?>(null) }
    var loading by remember(key) { mutableStateOf(true) }
    var retry by remember(key) { mutableIntStateOf(0) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val failed = stringResource(R.string.ai_photo_load_failed)
    LaunchedEffect(key, retry) {
        loading = true
        try { result = withTimeoutOrNull(20000) { load(asset) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { result = null }
        finally { loading = false }
    }
    val zoomLabel = stringResource(R.string.asset_viewer_zoom, (scale * 100).toInt())
    val bitmap = result?.bitmap
    Box(Modifier.fillMaxSize().onSizeChanged { viewport = it }
        .testTag(PixGoTestTags.ASSET_VIEWER_IMAGE)
        .semantics { stateDescription = zoomLabel }) {
        val file = asset.primaryFile
        ViewerPage(item = PhotoViewerPageUiState(
            filePath = file?.filePath ?: asset.asset.assetId,
            fileName = asset.asset.displayName,
            fileType = when (asset.asset.mediaType) { "RAW" -> FileType.RAW; "VIDEO" -> FileType.VIDEO; else -> FileType.JPEG },
            sourceConnectionType = "", sourceCameraAddress = "", modifiedTime = asset.asset.captureTime ?: 0L,
            size = file?.byteSize ?: 0L, thumbnailPath = null,
            bitmap = bitmap, isLoading = loading, isRawPreview = result?.isRawPreview == true,
            rotationDegrees = result?.rotationDegrees ?: 0f,
            errorMessage = if (!loading && bitmap == null) failed else null),
            selected = false, scale = scale, offset = offset,
            autoRotateLandscape = false, stackedPreview = false, isCurrentStackedPage = false,
            onTap = onTap, onLongPress = {}, onDoubleTap = onDoubleTap,
            onTransform = { zoom, pan ->
                val next = (scale * zoom).coerceIn(1f, 5f)
                val fit = if (bitmap != null && viewport.width > 0 && viewport.height > 0)
                    minOf(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height) else 1f
                val maxX = ((bitmap?.width ?: 0) * fit * next - viewport.width).coerceAtLeast(0f) / 2f
                val maxY = ((bitmap?.height ?: 0) * fit * next - viewport.height).coerceAtLeast(0f) / 2f
                onTransform(next, if (next <= 1.05f) Offset.Zero else Offset(
                    (offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY)))
            }, onRetry = { retry++ })
        if (asset.asset.mediaType == "VIDEO" && !loading) {
            TextButton(onClick = onOpen, modifier = Modifier.align(Alignment.BottomCenter)) {
                Text(stringResource(R.string.asset_viewer_open))
            }
        }
    }
}

@Composable
private fun AssetViewerDetails(asset: AssetSummary, projects: List<PhotographyProjectRecord>,
    modifier: Modifier, sidePanel: Boolean = false, onDismiss: () -> Unit, onProject: () -> Unit,
    onOpenDirectory: () -> Boolean, onOpen: () -> Unit) {
    val record = asset.asset
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(record.assetId) { mutableStateOf(false) }
    var locationError by remember(record.assetId) { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1200); copied = false } }
    val colors = PixGoTheme.extendedColors
    val ink = colors.viewerScrimLight.copy(alpha = 1f)
    val muted = ink.copy(alpha = 0.62f)
    val project = projects.filter { it.projectId in asset.projectIds }.joinToString { it.name }
        .ifBlank { stringResource(R.string.asset_viewer_unassigned) }
    Surface(modifier.testTag(PixGoTestTags.ASSET_VIEWER_DETAILS),
        color = colors.viewerControlBackground.copy(alpha = 1f), contentColor = ink,
        shape = if (sidePanel) MaterialTheme.shapes.medium
            else androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.asset_viewer_details), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss) {
                    Icon(PixGoIcons.Close, stringResource(R.string.asset_viewer_close_details), Modifier.size(20.dp))
                }
            }
            Text(viewerMeta(asset), Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider(color = ink.copy(alpha = 0.08f))
            val filenameLabel = stringResource(R.string.asset_viewer_filename)
            Row(Modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_VIEWER_COPY_NAME)
                .clickable(onClickLabel = stringResource(R.string.asset_viewer_copy_name)) {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(filenameLabel, record.displayName)))
                        copied = true
                    }
                }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(if (copied) R.string.asset_viewer_copied else R.string.asset_viewer_filename),
                        style = MaterialTheme.typography.labelSmall, color = muted)
                    Text(record.displayName, style = MaterialTheme.typography.bodySmall)
                }
                Icon(if (copied) PixGoIcons.Check else PixGoIcons.ContentCopy, null, Modifier.size(18.dp), tint = muted)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                DetailValue(stringResource(R.string.asset_viewer_source),
                    if (record.sourceType == "LOCAL") stringResource(R.string.asset_viewer_local) else record.sourceType)
                record.captureTime?.let { time -> DetailValue(stringResource(R.string.asset_viewer_captured),
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))) }
            }
            asset.primaryFile?.let { file ->
                Row(Modifier.fillMaxWidth().testTag(PixGoTestTags.ASSET_VIEWER_OPEN_LOCATION)
                    .clickable(onClickLabel = stringResource(R.string.asset_viewer_open_location)) {
                        locationError = !onOpenDirectory()
                    }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.asset_viewer_location), style = MaterialTheme.typography.labelSmall, color = muted)
                        Text(file.filePath.substringBeforeLast('/', file.filePath), style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(PixGoIcons.FolderOpen, null, Modifier.size(18.dp), tint = muted)
                }
            }
            if (locationError) Text(stringResource(R.string.asset_viewer_location_failed),
                style = MaterialTheme.typography.bodySmall, color = colors.viewerErrorText)
            record.contentHash.takeIf { it.isNotBlank() }?.let { hash ->
                SelectionContainer { DetailValue("SHA-256", hash) }
            }
            HorizontalDivider(color = ink.copy(alpha = 0.08f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(PixGoIcons.Folder, null, Modifier.size(20.dp), tint = muted)
                Text(project, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = onProject,
                    colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                    Text(stringResource(R.string.asset_viewer_choose_project))
                }
            }
            FilledTonalButton(onClick = onOpen, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = ink.copy(alpha = 0.1f), contentColor = ink)) {
                Text(stringResource(R.string.asset_viewer_open), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun DetailValue(label: String, value: String) {
    val ink = PixGoTheme.extendedColors.viewerScrimLight.copy(alpha = 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.55f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = ink)
    }
}

/** Keep dialog, desktop caption and the underlying activity coherent; restore on exit. */
@Composable
private fun AssetViewerSystemBars() {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    DisposableEffect(view, activity) {
        val windows = listOfNotNull((view.parent as? DialogWindowProvider)?.window, activity?.window).distinct()
        val restorers = windows.map { window ->
            val decor = window.decorView
            val controller = WindowCompat.getInsetsController(window, decor)
            val lightStatus = controller.isAppearanceLightStatusBars
            val lightNav = controller.isAppearanceLightNavigationBars
            val behavior = controller.systemBarsBehavior
            val insets = ViewCompat.getRootWindowInsets(decor)
            val statusVisible = insets?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: true
            val navVisible = insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) ?: true
            val captionVisible = insets?.isVisible(WindowInsetsCompat.Type.captionBar()) ?: true
            val captionMask = if (Build.VERSION.SDK_INT >= 35)
                WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND or
                    WindowInsetsController.APPEARANCE_LIGHT_CAPTION_BARS else 0
            val previousAppearance = if (Build.VERSION.SDK_INT >= 35)
                window.insetsController?.systemBarsAppearance ?: 0 else 0
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (Build.VERSION.SDK_INT >= 35) window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_TRANSPARENT_CAPTION_BAR_BACKGROUND, captionMask)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            val restore: () -> Unit = {
                controller.isAppearanceLightStatusBars = lightStatus
                controller.isAppearanceLightNavigationBars = lightNav
                controller.systemBarsBehavior = behavior
                if (Build.VERSION.SDK_INT >= 35) window.insetsController?.setSystemBarsAppearance(previousAppearance, captionMask)
                if (statusVisible) controller.show(WindowInsetsCompat.Type.statusBars())
                else controller.hide(WindowInsetsCompat.Type.statusBars())
                if (navVisible) controller.show(WindowInsetsCompat.Type.navigationBars())
                else controller.hide(WindowInsetsCompat.Type.navigationBars())
                if (captionVisible) controller.show(WindowInsetsCompat.Type.captionBar())
                else controller.hide(WindowInsetsCompat.Type.captionBar())
            }
            restore
        }
        onDispose { restorers.asReversed().forEach { it() } }
    }
}

private fun viewerMeta(asset: AssetSummary): String = buildList {
    if (asset.asset.width > 0 && asset.asset.height > 0) add("${asset.asset.width} × ${asset.asset.height}")
    add(asset.asset.mimeType.substringAfter('/').uppercase())
    asset.primaryFile?.byteSize?.let { add(it.formatReadableSize()) }
}.joinToString("  ·  ")
