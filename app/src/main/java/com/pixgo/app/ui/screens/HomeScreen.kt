package com.pixgo.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import com.pixgo.app.core.connection.CameraInfo
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.data.AppSettings
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.PixGoWordmarkLogo
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    homeViewModel: HomeViewModel,
    onCameraSelect: (CameraInfo) -> Unit,
    onPermissionCheckClick: () -> Unit,
    onTutorialClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onPhotographyClick: () -> Unit = {},
    onTransferHistoryClick: () -> Unit,
    onFtpClick: () -> Unit = {},
    downloadedImages: List<CameraFile> = emptyList(),
    downloadedThumbnailBitmaps: Map<String, Bitmap> = emptyMap(),
    onDownloadedThumbnailVisible: (CameraFile, Int) -> Unit = { _, _ -> },
    onDownloadedImageClick: (CameraFile) -> Unit = {},
    settings: AppSettings
) {
    val cameras by homeViewModel.cameras.collectAsState()
    val isScanning by homeViewModel.isScanning.collectAsState()
    val connectionState by homeViewModel.connectionState.collectAsState()
    val dismissedConnectionErrorMessage by homeViewModel.dismissedConnectionErrorMessage.collectAsState()

    BackHandler(onBack = {})

    HomeScreenContent(
        cameras = cameras,
        isScanning = isScanning,
        connectionState = connectionState,
        dismissedConnectionErrorMessage = dismissedConnectionErrorMessage,
        settings = settings,
        onConnectUsb = homeViewModel::connectUsbCamera,
        onCancelScan = homeViewModel::cancelScan,
        onConnectCamera = homeViewModel::connectCamera,
        onCameraSelect = onCameraSelect,
        onPermissionCheckClick = onPermissionCheckClick,
        onTutorialClick = onTutorialClick,
        onSettingsClick = onSettingsClick,
        onPhotographyClick = onPhotographyClick,
        onTransferHistoryClick = onTransferHistoryClick,
        onFtpClick = onFtpClick,
        onDismissConnectionError = homeViewModel::dismissConnectionError,
        downloadedImages = downloadedImages,
        downloadedThumbnailBitmaps = downloadedThumbnailBitmaps,
        onDownloadedThumbnailVisible = onDownloadedThumbnailVisible,
        onDownloadedImageClick = onDownloadedImageClick
    )
}

@Composable
fun HomeScreenContent(
    cameras: List<CameraInfo>,
    isScanning: Boolean,
    connectionState: ConnectionState,
    dismissedConnectionErrorMessage: String? = null,
    settings: AppSettings,
    onConnectUsb: () -> Unit,
    onCancelScan: () -> Unit,
    onConnectCamera: (CameraInfo) -> Unit,
    onCameraSelect: (CameraInfo) -> Unit,
    onPermissionCheckClick: () -> Unit,
    onTutorialClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onPhotographyClick: () -> Unit = {},
    onTransferHistoryClick: () -> Unit,
    onFtpClick: () -> Unit = {},
    onDismissConnectionError: (String) -> Unit = {},
    downloadedImages: List<CameraFile> = emptyList(),
    downloadedThumbnailBitmaps: Map<String, Bitmap> = emptyMap(),
    onDownloadedThumbnailVisible: (CameraFile, Int) -> Unit = { _, _ -> },
    onDownloadedImageClick: (CameraFile) -> Unit = {}
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val snackbarHostState = remember { SnackbarHostState() }
    val showStatusBar = shouldShowHomeConnectionStatusBar(
        connectionState = connectionState,
        dismissedErrorMessage = dismissedConnectionErrorMessage
    )

    val errorMessage = (connectionState as? ConnectionState.Error)?.message
    val isNewError = errorMessage != null && errorMessage != dismissedConnectionErrorMessage
    val localizedErrorMsg = if (isNewError) localizedHomeConnectionErrorMessage(errorMessage) else null

    LaunchedEffect(isNewError, errorMessage) {
        if (isNewError) {
            val currentErrorMessage = errorMessage ?: return@LaunchedEffect
            val result = snackbarHostState.showSnackbar(
                message = localizedErrorMsg.orEmpty(),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.Dismissed) {
                onDismissConnectionError(currentErrorMessage)
            }
        }
    }

    PixGoScaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        },
        topBar = {
            PixGoTopAppBar(
                title = {
                    PixGoWordmarkLogo(
                        modifier = Modifier.testTag(PixGoTestTags.HOME_HEADER_LOGO),
                        contentDescription = localizedText("PixGo 标志", "PixGo logo", "PixGo ロゴ")
                    )
                },
                actions = {
                    PermissionStatusButton(
                        onClick = onPermissionCheckClick,
                        modifier = Modifier.testTag(PixGoTestTags.HOME_PERMISSION_CHECK)
                    )
                    TutorialStatusButton(
                        onClick = onTutorialClick,
                        modifier = Modifier.testTag(PixGoTestTags.HOME_TUTORIAL)
                    )
                    HapticIconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag(PixGoTestTags.HOME_SETTINGS)
                    ) {
                        Icon(
                            PixGoIcons.Settings,
                            contentDescription = localizedText("设置", "Settings", "設定")
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag(PixGoTestTags.HOME_ROOT)
                .pointerInput(connectionState) {
                    detectTapGestures {
                        if (connectionState is ConnectionState.Error) {
                            onDismissConnectionError(connectionState.message)
                        }
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = adaptiveLayout.pagePadding)
                    .padding(top = PixGoSpacing.large),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = showStatusBar,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                        ConnectionStatusBar(connectionState)
                        Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
                    }
                }
                when {
                    isScanning -> LoadingState(onCancel = onCancelScan)
                    connectionState is ConnectionState.Connected || cameras.isNotEmpty() -> ConnectedHomePanel(
                        connectedState = connectionState as? ConnectionState.Connected,
                        detectedCameras = cameras,
                        images = downloadedImages,
                        thumbnailBitmaps = downloadedThumbnailBitmaps,
                        onRequestThumbnail = onDownloadedThumbnailVisible,
                        onOpenImage = onDownloadedImageClick,
                        onConnectCamera = onConnectCamera,
                        onOpenCamera = onCameraSelect,
                        onTransferHistoryClick = onTransferHistoryClick,
                        modifier = Modifier
                            .pixgoContentWidth(PixGoLayout.galleryMaxWidth)
                            .weight(1f)
                    )
                    cameras.isEmpty() -> ConnectionGuide(
                        onTransferHistoryClick = onTransferHistoryClick,
                        onUsbClick = onConnectUsb,
                        onFtpClick = onFtpClick,
                        showUsbButton = settings.showUsbButton,
                        showFtpButton = settings.showFtpButton,
                        isConnecting = connectionState is ConnectionState.Connecting,
                        onPhotographyClick = onPhotographyClick,
                        images = downloadedImages,
                        thumbnails = downloadedThumbnailBitmaps,
                        onRequestThumbnail = onDownloadedThumbnailVisible,
                        onOpenImage = onDownloadedImageClick
                    )

                    else -> {
                        Text(
                            text = localizedText(
                                "已发现 ${cameras.size} 台相机",
                                "Detected ${cameras.size} camera(s)",
                                "${cameras.size} 台のカメラが見つかりました"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(PixGoSpacing.large))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag(PixGoTestTags.HOME_CAMERA_LIST),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
                        ) {
                            items(cameras, key = { it.address }) { camera ->
                                CameraCard(
                                    camera = camera,
                                    onClick = { onConnectCamera(camera) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

}
