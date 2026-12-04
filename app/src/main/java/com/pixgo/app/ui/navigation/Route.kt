package com.pixgo.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object PermissionRoute

@Serializable data object OnboardingRoute

@Serializable data object HomeRoute

@Serializable data object PhotographyRoute

@Serializable data class AiRetouchRoute(val sourceAssetId: String = "")

@Serializable data object AiSettingsRoute

@Serializable data object WorksRoute

@Serializable data object AssetLibraryRoute

@Serializable data class FileBrowserRoute(
    val cameraId: String,
    val connectionType: String = ""
)

@Serializable data object TransferRoute

@Serializable data object SettingsRoute

@Serializable data object TransferHistoryRoute

@Serializable data class PhotoViewerRoute(
    val fileUri: String,
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = ""
)

@Serializable data class VideoPreviewRoute(
    val videoUri: String,
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = "",
    val fileSize: Long = 0L
)

@Serializable data object BatteryOptimizationRoute

@Serializable data object SceneSelectRoute

@Serializable data object ConnectionTroubleshootRoute

@Serializable data object FtpBrowserRoute

@Serializable data object LogViewerRoute
@Serializable data object CacheClearRoute
@Serializable data object FeedbackRoute

internal const val EMPTY_CAMERA_ID = "__pixgo_camera__"
