@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.pixgo.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.viewmodel.PhotoViewerPageUiState
import com.pixgo.app.viewmodel.PhotoViewerUiState
import com.pixgo.app.viewmodel.PhotoViewerViewModel
import kotlinx.coroutines.launch

private const val IMAGE_BITMAP_CACHE_MAX_SIZE = 8

private val imageBitmapCache = object : LinkedHashMap<Bitmap, androidx.compose.ui.graphics.ImageBitmap>(
    IMAGE_BITMAP_CACHE_MAX_SIZE, 0.75f, true
) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Bitmap, androidx.compose.ui.graphics.ImageBitmap>?): Boolean {
        return size > IMAGE_BITMAP_CACHE_MAX_SIZE
    }
}

@Composable
internal fun rememberAsImageBitmap(bitmap: Bitmap): androidx.compose.ui.graphics.ImageBitmap {
    return remember(bitmap) {
        synchronized(imageBitmapCache) {
            imageBitmapCache.getOrPut(bitmap) { bitmap.asImageBitmap() }
        }
    }
}

@Composable
fun PhotoViewerScreen(
    viewModel: PhotoViewerViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    var largeImageRequested by remember { mutableStateOf(false) }

    fun handleBackClick() {
        if (largeImageRequested && state.viewerMode == "STACK") {
            largeImageRequested = false
            viewModel.showChrome()
        } else {
            onBackClick()
        }
    }

    BackHandler(onBack = ::handleBackClick)

    if (state.items.isEmpty()) {
        EmptyViewerState(
            message = state.errorMessage ?: localizedText("未找到可预览的文件。", "No previewable file was found.", "プレビュー可能なファイルが見つかりませんでした。"),
            onBackClick = onBackClick
        )
        return
    }

    val pagerState = rememberPagerState(
        initialPage = state.currentIndex,
        pageCount = { state.items.size }
    )
    val thumbnailListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showFlipOptionsMenu by remember { mutableStateOf(false) }
    var showRatingPanel by remember { mutableStateOf(false) }

    fun dismissTransientMenus() {
        showRatingPanel = false
        showFlipOptionsMenu = false
    }

    LaunchedEffect(pagerState.currentPage) {
        scale = 1f
        offset = Offset.Zero
        largeImageRequested = false
        showRatingPanel = false
        showFlipOptionsMenu = false
        viewModel.onPageChanged(pagerState.currentPage)
        thumbnailListState.animateScrollToItem((pagerState.currentPage - 1).coerceAtLeast(0))
    }

    LaunchedEffect(state.currentIndex, state.items.size) {
        if (state.items.isNotEmpty() && state.currentIndex != pagerState.currentPage) {
            pagerState.scrollToPage(state.currentIndex)
        }
    }

    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView)
                    ?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(activity, state.isChromeVisible) {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView)?.apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (state.isChromeVisible) {
                    show(WindowInsetsCompat.Type.systemBars())
                } else {
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    val currentItem = state.items.getOrNull(pagerState.currentPage) ?: state.currentItem
    val usesCameraActions = currentItem?.usesCameraActionOverlay() == true
    val currentSelected = !usesCameraActions && (currentItem?.filePath in state.selectedPaths)
    val stackedPreview = state.viewerMode == "STACK" && !largeImageRequested

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (stackedPreview) PixGoTheme.extendedColors.viewerStackedBackground else Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = if (stackedPreview) {
                Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp, bottom = 12.dp)
            } else {
                Modifier.fillMaxSize()
            },
            contentPadding = if (stackedPreview) {
                PaddingValues(horizontal = if (adaptiveLayout.isCompact) 28.dp else 48.dp)
            } else {
                PaddingValues(0.dp)
            },
            pageSpacing = if (stackedPreview) {
                if (adaptiveLayout.isCompact) (-56).dp else (-96).dp
            } else {
                0.dp
            },
            userScrollEnabled = scale <= 1.05f
        ) { page ->
            val pageItem = state.items[page]
            val isCurrentPage = page == pagerState.currentPage
            ViewerPage(
                item = pageItem,
                selected = !pageItem.usesCameraActionOverlay() && (pageItem.filePath in state.selectedPaths),
                scale = scale,
                offset = offset,
                autoRotateLandscape = largeImageRequested && pageItem.shouldAutoRotateTransferredHistoryImage(),
                stackedPreview = stackedPreview,
                isCurrentStackedPage = stackedPreview && isCurrentPage,
                onTap = {
                    scale = 1f
                    offset = Offset.Zero
                    dismissTransientMenus()
                    if (!largeImageRequested) {
                        largeImageRequested = true
                        viewModel.hideChrome()
                    } else if (state.isChromeVisible) {
                        viewModel.hideChrome()
                    } else {
                        viewModel.showChrome()
                    }
                },
                onLongPress = {
                    dismissTransientMenus()
                    if (!pageItem.usesCameraActionOverlay()) {
                        viewModel.setSelectionForPath(pageItem.filePath, true)
                    }
                },
                onTransform = { zoomChange, panChange ->
                    dismissTransientMenus()
                    val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
                    scale = nextScale
                    offset = if (nextScale <= 1.05f) {
                        Offset.Zero
                    } else {
                        Offset(
                            x = offset.x + panChange.x,
                            y = offset.y + panChange.y
                        )
                    }
                },
                onRetry = viewModel::retryCurrent
            )
        }

        if (!stackedPreview) {
            AnimatedVisibility(
                visible = state.isChromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                currentItem?.let { item ->
                    TopOverlay(
                        state = state,
                        currentItem = item,
                        currentIndex = pagerState.currentPage,
                        isSelected = currentSelected,
                        isUsbViewer = usesCameraActions,
                        isDownloadRequestInFlight = state.isDownloadRequestInFlight,
                        downloadMessage = state.downloadMessage,
                        isDownloadMessageError = state.isDownloadMessageError,
                        showRatingPanel = showRatingPanel,
                        onBackClick = {
                            dismissTransientMenus()
                            handleBackClick()
                        },
                        onResetZoom = {
                            dismissTransientMenus()
                            scale = 1f
                            offset = Offset.Zero
                        },
                        onDownloadCurrent = {
                            dismissTransientMenus()
                            viewModel.downloadCurrentToPhone()
                        },
                        onShare = {
                            dismissTransientMenus()
                            viewModel.shareCurrentOriginal(context)
                        },
                        onRotate = {
                            dismissTransientMenus()
                            viewModel.rotateCurrent()
                        },
                        onToggleRatingPanel = {
                            showFlipOptionsMenu = false
                            showRatingPanel = !showRatingPanel
                        },
                        onSetRating = { rating ->
                            viewModel.setCurrentRating(rating)
                            dismissTransientMenus()
                        },
                        onShowInfo = {
                            dismissTransientMenus()
                            showInfoDialog = true
                        },
                        onDelete = {
                            dismissTransientMenus()
                            showDeleteConfirmDialog = true
                        },
                        onInvertSelection = {
                            dismissTransientMenus()
                            viewModel.invertSelection()
                        },
                        onClearSelection = {
                            dismissTransientMenus()
                            viewModel.clearSelection()
                        }
                    )
                }
            }
        }

        if (stackedPreview) {
            AnimatedVisibility(
                visible = state.isChromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                currentItem?.let { item ->
                    StackedTopOverlay(
                        currentItem = item,
                        currentIndex = pagerState.currentPage,
                        totalCount = state.items.size,
                        isSelected = currentSelected,
                        selectedCount = state.selectedPaths.size,
                        onBackClick = {
                            dismissTransientMenus()
                            handleBackClick()
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = state.isChromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                currentItem?.let { item ->
                    StackedBottomOverlay(
                        currentItem = item,
                        onRotate = {
                            dismissTransientMenus()
                            viewModel.rotateCurrent()
                        },
                        onShare = {
                            dismissTransientMenus()
                            viewModel.shareCurrentOriginal(context)
                        },
                        onShowInfo = {
                            dismissTransientMenus()
                            showInfoDialog = true
                        },
                        onDelete = {
                            dismissTransientMenus()
                            showDeleteConfirmDialog = true
                        },
                        onToggleRatingPanel = {
                            showFlipOptionsMenu = false
                            showRatingPanel = !showRatingPanel
                        },
                        onSetRating = { rating ->
                            viewModel.setCurrentRating(rating)
                            dismissTransientMenus()
                        },
                        showRatingPanel = showRatingPanel,
                        isShareRequestInFlight = state.isShareRequestInFlight
                    )
                }
            }
        }

        currentItem?.let { item ->
            AnimatedVisibility(
                visible = state.isChromeVisible && !stackedPreview && usesCameraActions,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                UsbBottomOverlay(
                    state = state,
                    item = item,
                    onLoadOriginal = {
                        dismissTransientMenus()
                        viewModel.loadCurrentOriginal()
                    },
                    onDownload = {
                        dismissTransientMenus()
                        viewModel.downloadCurrentToPhone()
                    },
                    onShare = {
                        dismissTransientMenus()
                        viewModel.shareCurrentOriginal(context)
                    },
                    onDelete = {
                        dismissTransientMenus()
                        showDeleteConfirmDialog = true
                    },
                    showFlipOptionsMenu = showFlipOptionsMenu,
                    onFlipOptionsDismiss = { showFlipOptionsMenu = false },
                    onRotateLeft = {
                        dismissTransientMenus()
                        viewModel.rotateCurrentLeft()
                    },
                    onRotateRight = {
                        dismissTransientMenus()
                        viewModel.rotateCurrentRight()
                    },
                    onFlipHorizontal = {
                        dismissTransientMenus()
                        viewModel.flipCurrentHorizontal()
                    },
                    onFlipVertical = {
                        dismissTransientMenus()
                        viewModel.flipCurrentVertical()
                    },
                    onFlip = {
                        showRatingPanel = false
                        showFlipOptionsMenu = !showFlipOptionsMenu
                    }
                )
            }

            AnimatedVisibility(
                visible = state.isChromeVisible && !stackedPreview && !usesCameraActions,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                BottomOverlay(
                    state = state,
                    currentItem = item,
                    currentIndex = pagerState.currentPage,
                    thumbnailListState = thumbnailListState,
                    onThumbnailVisible = viewModel::requestThumbnail,
                    onThumbnailClick = { index ->
                        dismissTransientMenus()
                        scope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    onThumbnailSelectionChange = viewModel::setSelectionForPath
                )
            }
        }
    }

    if (showInfoDialog) {
        currentItem?.let { item ->
            PhotoInfoDialog(
                item = item,
                onDismiss = { showInfoDialog = false }
            )
        }
    }

    if (showDeleteConfirmDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(
                    if (currentItem?.usesCameraActionOverlay() == true) {
                        localizedText("删除相机照片", "Delete Camera Image", "カメラ画像を削除")
                    } else if (state.selectedPaths.isNotEmpty()) {
                        localizedText("删除所选照片", "Delete Selected Images", "選択した写真を削除")
                    } else {
                        localizedText("删除当前照片", "Delete Current Image", "現在の写真を削除")
                    }
                )
            },
            text = {
                Text(
                    if (currentItem?.usesCameraActionOverlay() == true) {
                        localizedText("这会直接从相机删除 ${currentItem?.fileName.orEmpty()}，且无法撤销。", "This will delete ${currentItem?.fileName.orEmpty()} directly from the camera and cannot be undone.", "カメラから${currentItem?.fileName.orEmpty()}を直接削除します。この操作は取り消せません。")
                    } else if (state.selectedPaths.isNotEmpty()) {
                        localizedText("删除所选照片？", "Delete the selected images?", "選択した写真を削除しますか？")
                    } else {
                        localizedText("删除当前照片？", "Delete the current image?", "現在の写真を削除しますか？")
                    }
                )
            },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = localizedText("删除", "Delete", "削除"),
                    onClick = {
                        showDeleteConfirmDialog = false
                        viewModel.deleteCurrentOrSelected()
                    }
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
}

@Composable
internal fun ViewerPage(
    item: PhotoViewerPageUiState,
    selected: Boolean,
    scale: Float,
    offset: Offset,
    autoRotateLandscape: Boolean,
    stackedPreview: Boolean,
    isCurrentStackedPage: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onTransform: (zoomChange: Float, panChange: Offset) -> Unit,
    onRetry: () -> Unit,
    onDoubleTap: (() -> Unit)? = null
) {
    val latestScale by rememberUpdatedState(scale)
    val latestOnTransform by rememberUpdatedState(onTransform)

    val stackedScale = if (stackedPreview && !isCurrentStackedPage) 0.78f else 1f
    val stackedAlpha = if (stackedPreview && !isCurrentStackedPage) 0.45f else 1f
    val stackedShape = MaterialTheme.shapes.medium

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .then(
                if (stackedPreview && isCurrentStackedPage) {
                    Modifier.zIndex(1f)
                } else {
                    Modifier
                }
            )
            .then(
                if (stackedPreview) {
                    Modifier
                        .graphicsLayer {
                            scaleX = stackedScale
                            scaleY = stackedScale
                            alpha = stackedAlpha
                            shadowElevation = if (isCurrentStackedPage) 16f else 0f
                            shape = stackedShape
                            clip = true
                        }
                } else {
                    Modifier
                }
            )
            .then(
                if (stackedPreview) {
                    Modifier.background(PixGoTheme.extendedColors.viewerBackground, stackedShape)
                } else {
                    Modifier
                }
            )
            .pointerInput(item.filePath) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                    onDoubleTap = onDoubleTap?.let { action -> { _: Offset -> action() } }
                )
            }
            .pointerInput(item.filePath) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var currentScale = latestScale
                    var handledByImage = currentScale > 1.05f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedPointers = event.changes.count { it.pressed }
                        if (pressedPointers == 0) {
                            break
                        }

                        val zoomChange = if (pressedPointers >= 2) event.calculateZoom() else 1f
                        val panChange = event.calculatePan()
                        val shouldHandleImageGesture =
                            handledByImage || pressedPointers >= 2 || currentScale > 1.05f

                        if (shouldHandleImageGesture) {
                            handledByImage = true
                            latestOnTransform(zoomChange, panChange)
                            currentScale = (currentScale * zoomChange).coerceIn(1f, 5f)

                            val zoomChanged = zoomChange < 0.999f || zoomChange > 1.001f
                            if (panChange != Offset.Zero || zoomChanged) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            item.isLoading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraLarge)
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = localizedText("加载预览中...", "Loading preview...", "プレビューを読み込み中..."),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            item.bitmap != null && !item.bitmap.isRecycled -> {
                val bitmap = item.bitmap
                val baseAspectRatio = if (bitmap.height > 0) {
                    bitmap.width.toFloat() / bitmap.height.toFloat()
                } else {
                    1f
                }
                val normalizedRotation = ((item.rotationDegrees % 360f) + 360f) % 360f

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    val viewportAspectRatio =
                        (maxWidth.value / maxHeight.value).takeIf { it > 0f } ?: 1f
                    val totalRotation = resolvePhotoViewerDisplayRotation(
                        manualRotationDegrees = normalizedRotation,
                        imageAspectRatio = baseAspectRatio,
                        viewportAspectRatio = viewportAspectRatio,
                        autoRotateLandscape = autoRotateLandscape
                    )
                    val isQuarterTurn = totalRotation.isQuarterTurn()
                    val displayAspectRatio = if (isQuarterTurn) {
                        1f / baseAspectRatio
                    } else {
                        baseAspectRatio
                    }
                    val displayWidth: Dp
                    val displayHeight: Dp
                    if (displayAspectRatio >= viewportAspectRatio) {
                        displayWidth = maxWidth
                        displayHeight = maxWidth / displayAspectRatio
                    } else {
                        displayHeight = maxHeight
                        displayWidth = maxHeight * displayAspectRatio
                    }
                    val fittedModifier = Modifier.size(
                        width = displayWidth,
                        height = displayHeight
                    )
                    val imageModifier = if (isQuarterTurn) {
                        Modifier.requiredSize(
                            width = displayHeight,
                            height = displayWidth
                        )
                    } else {
                        Modifier.fillMaxSize()
                    }

                    Box(
                        modifier = fittedModifier
                            .graphicsLayer {
                                scaleX = scale * if (item.isFlippedHorizontal) -1f else 1f
                                scaleY = scale * if (item.isFlippedVertical) -1f else 1f
                                translationX = offset.x
                                translationY = offset.y
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val imageBitmap = rememberAsImageBitmap(bitmap)
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = item.fileName,
                            modifier = imageModifier.rotate(totalRotation),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }

            else -> {
                PreviewErrorPanel(
                    state = item,
                    onRetry = onRetry
                )
            }
        }

        if (selected) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (stackedPreview) 12.dp else 24.dp),
                color = PixGoTheme.extendedColors.viewerScrimLight,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = PixGoIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.padding(8.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
