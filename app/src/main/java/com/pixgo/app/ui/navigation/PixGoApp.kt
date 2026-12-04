package com.pixgo.app.ui.navigation

import com.pixgo.app.core.connection.BatteryOptimizationGuide
import com.pixgo.app.core.connection.CameraInfo
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toConnectionTypeOrNull
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.connection.TroubleshootResult
import com.pixgo.app.core.connection.usb.UsbConnectionInspector
import com.pixgo.app.core.connection.usb.supportsUsbFileTransferTransport
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.service.TransferService
import com.pixgo.app.ui.screens.AiRetouchScreen
import com.pixgo.app.ui.screens.AiSettingsScreen
import com.pixgo.app.viewmodel.AiRetouchViewModel
import com.pixgo.app.viewmodel.AiSettingsViewModel
import com.pixgo.app.ui.screens.AssetLibraryScreen
import com.pixgo.app.ui.screens.BatteryOptimizationScreen
import com.pixgo.app.ui.screens.CacheClearScreen
import com.pixgo.app.ui.screens.ConnectionTroubleshootScreen
import com.pixgo.app.ui.screens.FeedbackScreen
import com.pixgo.app.ui.screens.FileBrowserScreen
import com.pixgo.app.ui.screens.FtpConnectScreen
import com.pixgo.app.ui.screens.HomeScreen
import com.pixgo.app.ui.screens.OnboardingScreen
import com.pixgo.app.ui.screens.LogViewerScreen
import com.pixgo.app.ui.screens.PermissionScreen
import com.pixgo.app.ui.screens.PhotographyHomeScreen
import com.pixgo.app.ui.screens.PhotoViewerScreen
import com.pixgo.app.ui.screens.SceneSelectScreen
import com.pixgo.app.ui.screens.SettingsScreen
import com.pixgo.app.ui.screens.TransferHistoryScreen
import com.pixgo.app.ui.screens.TransferScreen
import com.pixgo.app.ui.screens.VideoPreviewScreen
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.viewmodel.FileBrowserViewModel
import com.pixgo.app.viewmodel.HomeViewModel
import com.pixgo.app.viewmodel.ConnectionTroubleshootViewModel
import com.pixgo.app.viewmodel.AssetLibraryViewModel
import com.pixgo.app.viewmodel.FtpConnectViewModel
import com.pixgo.app.viewmodel.LogViewerViewModel
import com.pixgo.app.viewmodel.SettingsViewModel
import com.pixgo.app.viewmodel.PhotoViewerViewModel
import com.pixgo.app.viewmodel.TransferHistoryViewModel
import com.pixgo.app.viewmodel.TransferViewModel
import com.pixgo.app.viewmodel.PhotographyViewModel
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.ui.components.LocalPixGoAdaptiveLayoutOverride
import com.pixgo.app.ui.components.resolvePixGoAdaptiveLayout
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavDestination.Companion.hasRoute
import com.pixgo.app.ui.components.PixGoNavigationShell
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlin.math.roundToInt

@Composable
fun PixGoApp(
    permissionManager: PermissionManager,
    batteryOptimizationGuide: BatteryOptimizationGuide,
    connectionManager: ConnectionManager,
    onNavControllerCreated: (NavController) -> Unit = {},
    appLogger: AppLogger,
    onboardingCompleted: Boolean = true,
    onOnboardingCompleted: () -> Unit = {},
    initialScreen: String? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val navController = rememberNavController()
    onNavControllerCreated(navController)
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val mainSection = when {
        destination?.hasRoute<HomeRoute>() == true -> 0
        destination?.hasRoute<AssetLibraryRoute>() == true -> 1
        destination?.hasRoute<AiRetouchRoute>() == true -> 2
        destination?.hasRoute<WorksRoute>() == true -> 3
        destination?.hasRoute<SettingsRoute>() == true -> 4
        else -> -1
    }
    val activeConnectionState by connectionManager.connectionState.collectAsState()
    var selectedCamera by remember { mutableStateOf<CameraInfo?>(null) }
    var pendingTroubleshootResult by remember { mutableStateOf<TroubleshootResult?>(null) }
    var lastTroubleshootMessage by rememberSaveable { mutableStateOf("") }
    var pendingTransferFiles by remember { mutableStateOf<List<CameraFile>>(emptyList()) }
    var hasNavigatedOnConnect by remember { mutableStateOf(false) }

    val startDestination = resolveStartDestination(
        hasAllPermissionsGranted = permissionManager.isAllPermissionsGranted(),
        onboardingCompleted = onboardingCompleted
    )

    LaunchedEffect(initialScreen) {
        val targetRoute = when (initialScreen) {
            TransferService.SCREEN_TRANSFER_HISTORY -> TransferHistoryRoute
            TransferService.SCREEN_FTP_RECEIVER -> FtpBrowserRoute
            else -> null
        }
        if (targetRoute != null) {
            navController.navigate(targetRoute) {
                popUpTo(startDestination) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(activeConnectionState) {
        selectedCamera = resolveNavigationSelectedCamera(
            currentSelection = selectedCamera,
            connectionState = activeConnectionState
        )
        appLogger.info("PixGoApp", "activeConnectionState changed: ${activeConnectionState::class.simpleName}, hasNavigated=$hasNavigatedOnConnect, currentRoute=${navController.currentDestination?.route}")
        when (activeConnectionState) {
            is ConnectionState.Connecting -> {
                hasNavigatedOnConnect = false
            }
            is ConnectionState.Connected -> {
                val state = activeConnectionState as ConnectionState.Connected
                selectedCamera = state.cameraInfo
                hasNavigatedOnConnect = false
            }
            is ConnectionState.Disconnected -> {
                hasNavigatedOnConnect = false
            }
            is ConnectionState.Error -> {
                hasNavigatedOnConnect = false
            }
        }
    }

    BoxWithConstraints(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
        val availableWidthDp = maxWidth.value.roundToInt().coerceAtLeast(1)
        val availableHeightDp = maxHeight.value.roundToInt().coerceAtLeast(1)
        val adaptiveLayout = resolvePixGoAdaptiveLayout(
            screenWidthDp = if (mainSection >= 0 && availableWidthDp >= 700) availableWidthDp - 96 else availableWidthDp,
            screenHeightDp = availableHeightDp
        )

        CompositionLocalProvider(
            LocalPixGoAdaptiveLayoutOverride provides adaptiveLayout
        ) {
            val navigateToPrimary: (Int) -> Unit = { section ->
                if (section != mainSection) {
                    val target: Any = when (section) { 0 -> HomeRoute; 1 -> AssetLibraryRoute; 2 -> AiRetouchRoute(); 3 -> WorksRoute; else -> SettingsRoute }
                    // Return to the visible parent without restoring its saved child screen.
                    val previous = navController.previousBackStackEntry?.destination
                    val isPreviousSection = when (section) {
                        0 -> previous?.hasRoute<HomeRoute>() == true
                        1 -> previous?.hasRoute<AssetLibraryRoute>() == true
                        2 -> previous?.hasRoute<AiRetouchRoute>() == true
                        3 -> previous?.hasRoute<WorksRoute>() == true
                        else -> previous?.hasRoute<SettingsRoute>() == true
                    }
                    if (isPreviousSection) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(target) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
            PixGoNavigationShell(selected = mainSection, expanded = maxWidth >= 700.dp, onNavigate = navigateToPrimary) {
            NavHost(
                navController = navController,
                startDestination = startDestination
            ) {
        composable<OnboardingRoute> {
            OnboardingScreen(
                onDone = {
                    navController.finishOnboarding(
                        permissionManager = permissionManager,
                        onOnboardingCompleted = onOnboardingCompleted
                    )
                },
                onSkip = {
                    navController.finishOnboarding(
                        permissionManager = permissionManager,
                        onOnboardingCompleted = onOnboardingCompleted
                    )
                }
            )
        }

        composable<PermissionRoute> {
            PermissionScreen(
                onPermissionsGranted = {
                    if (!navController.popBackStack()) {
                        navController.navigate(HomeRoute) {
                            popUpTo(PermissionRoute) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
                permissionManager = permissionManager
            )
        }

        composable<HomeRoute> {
            val homeViewModel: HomeViewModel = hiltViewModel()
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val transferHistoryViewModel: TransferHistoryViewModel = hiltViewModel()
            val settings by settingsViewModel.settings.collectAsState()
            val connectionState by homeViewModel.connectionState.collectAsState()
            val recentSavedImages by transferHistoryViewModel.recentSavedImages.collectAsState()
            val historyThumbnailBitmaps = transferHistoryViewModel.thumbnailBitmaps

            LaunchedEffect(Unit) {
                homeViewModel.discoverCameras()
                transferHistoryViewModel.refreshRecentSavedImages()
            }

            HomeScreen(
                homeViewModel = homeViewModel,
                onCameraSelect = { camera ->
                    selectedCamera = camera
                    try {
                        navController.navigateToConnectedDestination(
                            cameraAddress = resolveActiveCameraAddress(
                                selectedCamera = camera,
                                connectedState = connectionState as? ConnectionState.Connected
                            ),
                            connectionType = (connectionState as? ConnectionState.Connected)?.type ?: camera.type
                        )
                    } catch (e: Exception) {
                        appLogger.warning(
                            "PixGoApp",
                            "onCameraSelect navigate failed: ${e.message}"
                        )
                    }
                },
                onPermissionCheckClick = { navController.navigate(PermissionRoute) },
                onTutorialClick = { navController.navigate(OnboardingRoute) },
                onSettingsClick = { navigateToPrimary(4) },
                onPhotographyClick = { navigateToPrimary(1) },
                onTransferHistoryClick = {
                    navController.navigate(TransferHistoryRoute) {
                        launchSingleTop = true
                    }
                },
                onFtpClick = { navController.navigate(FtpBrowserRoute) },
                downloadedImages = recentSavedImages,
                downloadedThumbnailBitmaps = historyThumbnailBitmaps,
                onDownloadedThumbnailVisible = transferHistoryViewModel::requestThumbnail,
                onDownloadedImageClick = { file ->
                    transferHistoryViewModel.openRecentSavedImage(file.path)?.let { request ->
                        navController.navigate(PhotoViewerRoute(fileUri = request.filePath))
                    }
                },
                settings = settings
            )

            LaunchedEffect(connectionState) {
                val state = connectionState
                if (state is ConnectionState.Error && state.troubleshootResult != null && state.message != lastTroubleshootMessage) {
                    pendingTroubleshootResult = state.troubleshootResult
                    lastTroubleshootMessage = state.message
                    navController.navigate(ConnectionTroubleshootRoute)
                }
            }
        }

        composable<AssetLibraryRoute> {
            val assetLibraryViewModel: AssetLibraryViewModel = hiltViewModel()
            AssetLibraryScreen(
                viewModel = assetLibraryViewModel,
                onBack = { navController.safePopBackStack(appLogger, "AssetLibrary") },
                onOpenGallerySync = { navController.navigate(PhotographyRoute) },
                onOpenAi = { navigateToPrimary(2) },
                onRetouch = { summary -> navController.navigate(AiRetouchRoute(summary.asset.assetId)) },
                onOpenDirectory = { summary ->
                    com.pixgo.app.core.file.AssetFileLocation.open(context, summary.primaryFile?.filePath.orEmpty())
                },
                onOpenFile = { summary: AssetSummary ->
                    summary.primaryFile?.let { file ->
                        if (summary.asset.mediaType == "VIDEO") {
                            navController.navigate(
                                VideoPreviewRoute(
                                    videoUri = file.filePath,
                                    fileSize = file.byteSize
                                )
                            )
                        } else {
                            assetLibraryViewModel.prepareOriginalPreview(summary)
                            navController.navigate(PhotoViewerRoute(fileUri = file.filePath))
                        }
                    }
                }
            )
        }

        composable<WorksRoute> {
            val viewModel: AssetLibraryViewModel = hiltViewModel()
            AssetLibraryScreen(viewModel = viewModel, worksOnly = true,
                onBack = { navController.safeNavigateToHome(appLogger, "Works") },
                onOpenGallerySync = { navController.navigate(PhotographyRoute) },
                onOpenAi = { navigateToPrimary(2) },
                onRetouch = { navController.navigate(AiRetouchRoute(it.asset.assetId)) },
                onOpenDirectory = { summary ->
                    com.pixgo.app.core.file.AssetFileLocation.open(context, summary.primaryFile?.filePath.orEmpty())
                },
                onOpenFile = { summary -> summary.primaryFile?.let { file ->
                    viewModel.prepareOriginalPreview(summary)
                    navController.navigate(PhotoViewerRoute(fileUri = file.filePath))
                } })
        }

        composable<AiRetouchRoute> { entry ->
            val route = entry.toRoute<AiRetouchRoute>()
            val viewModel: AiRetouchViewModel = hiltViewModel()
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (viewModel.state.value.sourceId.isBlank() && route.sourceAssetId.isNotBlank()) viewModel.setSource(route.sourceAssetId)
            }
            AiRetouchScreen(viewModel, onBack = { navController.popBackStack() },
                onConfigure = { navController.navigate(AiSettingsRoute) },
                onViewImage = { filePath -> navController.navigate(PhotoViewerRoute(fileUri = filePath)) })
        }

        composable<AiSettingsRoute> {
            val viewModel: AiSettingsViewModel = hiltViewModel()
            AiSettingsScreen(viewModel, onBack = { navController.popBackStack() })
        }

        composable<PhotographyRoute> {
            val photographyViewModel: PhotographyViewModel = hiltViewModel()
            PhotographyHomeScreen(
                viewModel = photographyViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable<FileBrowserRoute> { entry ->
            val fileBrowserViewModel: FileBrowserViewModel = hiltViewModel()
            val connectionState by connectionManager.connectionState.collectAsState()
            val currentConnectionState = connectionState
            val connectedState = currentConnectionState as? ConnectionState.Connected
            val route = entry.toRoute<FileBrowserRoute>()
            val connType = resolveFileBrowserConnectionType(
                connectionState = currentConnectionState,
                routeConnectionType = route.connectionType
            )
            val device = connectedState?.device
            val routeCameraId = route.cameraId
                .let { if (it == EMPTY_CAMERA_ID) "" else it }
            val cameraId = resolveFileBrowserCameraId(
                selectedCamera = selectedCamera,
                connectedState = connectedState,
                routeCameraId = routeCameraId
            )
            val isBrowseReady = resolveFileBrowserAvailability(
                connectedState = connectedState,
                cameraId = cameraId
            )
            appLogger.info(
                "PixGoApp",
                "FileBrowser state: cameraId=$cameraId connType=$connType device=${device?.let { "${it::class.simpleName}@${(it as? android.hardware.usb.UsbDevice)?.deviceName}" } ?: "null"} isBrowseReady=$isBrowseReady connectedState=${connectedState?.let { "Connected(type=${it.type})" } ?: "null"}"
            )
            val previewSourceType = (connType ?: ConnectionType.USB).toStorageValue()
            val previewSourceCameraAddress = resolvePreviewSourceCameraAddress(
                connectionType = connType ?: ConnectionType.USB,
                connectedState = connectedState,
                cameraId = cameraId
            )

            FileBrowserScreen(
                viewModel = fileBrowserViewModel,
                cameraId = cameraId,
                connectionType = connType ?: ConnectionType.USB,
                isBrowseReady = isBrowseReady,
                device = device,
                onFileSelect = { file ->
                    fileBrowserViewModel.preparePhotoViewerSession()
                    navController.navigate(
                        PhotoViewerRoute(
                            fileUri = file.path,
                            sourceConnectionType = file.sourceConnectionType.ifBlank { previewSourceType },
                            sourceCameraAddress = file.sourceCameraAddress.ifBlank { previewSourceCameraAddress }
                        )
                    )
                },
                onTransferClick = { files ->
                    pendingTransferFiles = files
                    navController.navigate(TransferRoute)
                },
                onVideoPreview = { file ->
                    navController.navigate(
                        VideoPreviewRoute(
                            videoUri = file.path,
                            sourceConnectionType = file.sourceConnectionType.ifBlank { previewSourceType },
                            sourceCameraAddress = file.sourceCameraAddress.ifBlank { previewSourceCameraAddress },
                            fileSize = file.size
                        )
                    )
                },
                onBackClick = {
                    appLogger.info("PixGoApp", "FileBrowser onBackClick, currentRoute=${navController.currentDestination?.route}")
                    navController.safeNavigateToHome(appLogger, "FileBrowser")
                },
                onSettingsClick = { navigateToPrimary(4) },
                onHomeClick = {
                    navController.popBackStack(HomeRoute, inclusive = false)
                }
            )

            LaunchedEffect(cameraId, connType, device, isBrowseReady) {
                appLogger.info("PixGoApp", "FileBrowser LaunchedEffect: cameraId=$cameraId connType=$connType device=${device?.let { "${it::class.simpleName}" } ?: "null"} isBrowseReady=$isBrowseReady")
                if (isBrowseReady) {
                    fileBrowserViewModel.browseFiles(
                        cameraId = cameraId,
                        connectionType = connType ?: ConnectionType.USB,
                        device = device
                    )
                } else {
                    fileBrowserViewModel.clearBrowseState()
                }
            }
        }

        composable<TransferRoute> {
            val transferViewModel: TransferViewModel = hiltViewModel()

            LaunchedEffect(pendingTransferFiles) {
                if (pendingTransferFiles.isNotEmpty()) {
                    transferViewModel.startTransfer(pendingTransferFiles)
                    pendingTransferFiles = emptyList()
                }
            }

            TransferScreen(
                viewModel = transferViewModel,
                onBackClick = {
                    navController.safePopBackStackOrHome(appLogger, "Transfer")
                }
            )
        }

        composable<SettingsRoute> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "Settings")
                },
                onBatteryOptimizationClick = { navController.navigate(BatteryOptimizationRoute) },
                onCacheClearClick = { navController.navigate(CacheClearRoute) },
                onFeedbackClick = { navController.navigate(FeedbackRoute) },
                onAiSettingsClick = { navController.navigate(AiSettingsRoute) }
            )
        }

        composable<SceneSelectRoute> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val selectedSceneId by settingsViewModel.selectedSceneId.collectAsState()
            SceneSelectScreen(
                settingsViewModel = settingsViewModel,
                currentSceneId = selectedSceneId,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "SceneSelect")
                }
            )
        }

        composable<TransferHistoryRoute> {
            val transferHistoryViewModel: TransferHistoryViewModel = hiltViewModel()
            TransferHistoryScreen(
                viewModel = transferHistoryViewModel,
                onBackClick = {
                    // 始终安全回到首页，避免连点返回把起始目的地弹出后 NavHost 变空白（白屏）。
                    navController.safeNavigateToHome(appLogger, "TransferHistory")
                },
                onPreviewOpen = { request ->
                    navController.navigate(
                        PhotoViewerRoute(fileUri = request.filePath)
                    )
                }
            )
        }

        composable<PhotoViewerRoute> {
            val photoViewerViewModel: PhotoViewerViewModel = hiltViewModel()
            PhotoViewerScreen(
                viewModel = photoViewerViewModel,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "PhotoViewer")
                }
            )
        }

        composable<VideoPreviewRoute> { entry ->
            val route = entry.toRoute<VideoPreviewRoute>()
            VideoPreviewScreen(
                sourcePath = route.videoUri,
                sourceConnectionType = route.sourceConnectionType,
                sourceCameraAddress = route.sourceCameraAddress,
                expectedSize = route.fileSize,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "VideoPreview")
                }
            )
        }

        composable<BatteryOptimizationRoute> {
            BatteryOptimizationScreen(
                guide = batteryOptimizationGuide,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "BatteryOptimization")
                }
            )
        }

        composable<CacheClearRoute> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            CacheClearScreen(
                navController = navController,
                viewModel = settingsViewModel
            )
        }

        composable<FeedbackRoute> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            FeedbackScreen(
                navController = navController,
                viewModel = settingsViewModel
            )
        }

        composable<ConnectionTroubleshootRoute> {
            val troubleshootViewModel: ConnectionTroubleshootViewModel = hiltViewModel()
            val connectionState by connectionManager.connectionState.collectAsState()

            LaunchedEffect(connectionState) {
                val state = connectionState
                if (state is ConnectionState.Connected) {
                    pendingTroubleshootResult = null
                    navController.navigateToConnectedDestination(
                        cameraAddress = resolveActiveCameraAddress(
                            selectedCamera = state.cameraInfo,
                            connectedState = state
                        ),
                        connectionType = state.type,
                        popUpTo = ConnectionTroubleshootRoute
                    )
                } else if (state is ConnectionState.Error && state.troubleshootResult != null) {
                    pendingTroubleshootResult = state.troubleshootResult
                    lastTroubleshootMessage = state.message
                }
            }

            pendingTroubleshootResult?.let { result ->
                ConnectionTroubleshootScreen(
                    initialResult = result,
                    viewModel = troubleshootViewModel,
                    onBackClick = {
                        navController.safePopBackStack(appLogger, "ConnectionTroubleshoot")
                    },
                    onViewLogsClick = { navController.navigate(LogViewerRoute) }
                )
            }
        }

        composable<FtpBrowserRoute> {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val ftpConnectViewModel: FtpConnectViewModel = hiltViewModel()
            val settings by settingsViewModel.settings.collectAsState()

            FtpConnectScreen(
                savePath = settings.savePath,
                viewModel = ftpConnectViewModel,
                onSavePathChange = settingsViewModel::setSavePath,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "FtpConnect")
                },
                onPreviewOpen = { filePath ->
                    navController.navigate(PhotoViewerRoute(fileUri = filePath))
                }
            )
        }

        composable<LogViewerRoute> {
            val logViewerViewModel: LogViewerViewModel = hiltViewModel()
            LogViewerScreen(
                viewModel = logViewerViewModel,
                onBackClick = {
                    navController.safePopBackStack(appLogger, "LogViewer")
                },
                onFeedbackClick = { navController.navigate(FeedbackRoute) }
            )
        }

            }
            }
        }
    }
}

internal fun resolveActiveCameraAddress(
    selectedCamera: CameraInfo?,
    connectedState: ConnectionState.Connected?
): String {
    return connectedState?.cameraInfo?.address
        ?.takeIf { it.isNotBlank() }
        ?: selectedCamera?.address
            ?.takeIf { it.isNotBlank() }
        ?: (connectedState?.device as? android.hardware.usb.UsbDevice)?.deviceName
            .orEmpty()
}

internal fun resolveStartDestination(
    hasAllPermissionsGranted: Boolean,
    onboardingCompleted: Boolean = true
): Any {
    return resolvePostOnboardingDestination(hasAllPermissionsGranted)
}

internal fun resolvePostOnboardingDestination(hasAllPermissionsGranted: Boolean): Any {
    return if (hasAllPermissionsGranted) HomeRoute else PermissionRoute
}

private fun NavController.finishOnboarding(
    permissionManager: PermissionManager,
    onOnboardingCompleted: () -> Unit
) {
    onOnboardingCompleted()
    if (popBackStack()) return
    navigate(resolvePostOnboardingDestination(permissionManager.isAllPermissionsGranted())) {
        popUpTo(OnboardingRoute) { inclusive = true }
        launchSingleTop = true
    }
}

internal fun resolveFileBrowserCameraId(
    selectedCamera: CameraInfo?,
    connectedState: ConnectionState.Connected?,
    routeCameraId: String
): String {
    return resolveActiveCameraAddress(
        selectedCamera = selectedCamera,
        connectedState = connectedState
    ).ifBlank { routeCameraId }
}

internal fun resolveFileBrowserConnectionType(
    connectionState: ConnectionState,
    routeConnectionType: String
): ConnectionType? {
    return when (connectionState) {
        is ConnectionState.Connected -> connectionState.type
        is ConnectionState.Connecting -> connectionState.type
        ConnectionState.Disconnected,
        is ConnectionState.Error -> routeConnectionType.toConnectionTypeOrNull()
    }
}

internal fun resolvePreviewSourceCameraAddress(
    connectionType: ConnectionType,
    connectedState: ConnectionState.Connected?,
    cameraId: String
): String {
    if (connectionType != ConnectionType.USB) return cameraId.trim()
    return resolveActiveCameraAddress(
        selectedCamera = connectedState?.cameraInfo,
        connectedState = connectedState
    ).ifBlank { cameraId.trim() }
}

internal fun resolveFileBrowserAvailability(
    connectedState: ConnectionState.Connected?,
    cameraId: String
): Boolean {
    val connectionType = connectedState?.type ?: return false
    return when (connectionType) {
        ConnectionType.USB -> {
            val usbDevice = connectedState.device as? android.hardware.usb.UsbDevice
                ?: return true
            UsbConnectionInspector.inspect(
                device = usbDevice,
                permissionGranted = true
            ).supportsUsbFileTransferTransport()
        }
        else -> false
    }
}

internal fun resolveConnectedCameraSelection(connectionState: ConnectionState): CameraInfo? {
    return (connectionState as? ConnectionState.Connected)?.cameraInfo
}

internal fun resolveNavigationSelectedCamera(
    currentSelection: CameraInfo?,
    connectionState: ConnectionState
): CameraInfo? {
    return when (connectionState) {
        is ConnectionState.Connected -> connectionState.cameraInfo
        is ConnectionState.Connecting -> currentSelection
        ConnectionState.Disconnected -> null
        is ConnectionState.Error -> null
    }
}

internal fun NavController.safeNavigateToHome(appLogger: AppLogger, tag: String) {
    try {
        val alreadyOnHome = currentBackStackEntry?.destination?.route
            ?.contains("HomeRoute", ignoreCase = false) == true &&
            previousBackStackEntry == null
        if (alreadyOnHome) {
            return
        }
        if (popBackStack(HomeRoute, inclusive = false)) {
            return
        }
        try {
            navigate(HomeRoute) {
                // 清掉 Home 之上的全部路由，但绝不 inclusive 掉 Home 本身。
                popUpTo(graph.startDestinationId) { inclusive = false }
                launchSingleTop = true
            }
        } catch (error: Exception) {
            appLogger.warning(tag, "navigate to Home failed: ${error.message}")
        }
    } catch (error: Exception) {
        appLogger.warning(tag, "safeNavigateToHome exception: ${error.message}")
    }
}

internal fun NavController.safePopBackStack(appLogger: AppLogger, tag: String) {
    try {
        // 没有上一页时禁止 pop，否则会把起始目的地弹出，NavHost 变空白屏。
        if (previousBackStackEntry == null) {
            appLogger.warning(tag, "popBackStack skipped: no previous entry")
            return
        }
        if (!popBackStack()) {
            appLogger.warning(tag, "popBackStack returned false")
        }
    } catch (error: Exception) {
        appLogger.warning(tag, "popBackStack exception: ${error.message}")
    }
}

internal fun NavController.safePopBackStackOrHome(appLogger: AppLogger, tag: String) {
    try {
        if (previousBackStackEntry == null) {
            safeNavigateToHome(appLogger, tag)
            return
        }
        if (!popBackStack()) {
            safeNavigateToHome(appLogger, tag)
        }
    } catch (error: Exception) {
        appLogger.warning(tag, "popBackStack exception: ${error.message}")
        safeNavigateToHome(appLogger, tag)
    }
}

internal fun NavController.navigateToConnectedDestination(
 cameraAddress: String,
 connectionType: ConnectionType? = null,
 popUpTo: Any = HomeRoute
) {
  navigate(
      FileBrowserRoute(
          cameraId = cameraAddress,
          connectionType = connectionType.toStorageValue()
      )
  ) {
  popUpTo(popUpTo) { inclusive = popUpTo != HomeRoute }
  launchSingleTop = true
  }
}
