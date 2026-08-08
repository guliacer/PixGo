package com.pixgo.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.CameraInfo
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.ui.components.GradientIconBox
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import kotlinx.coroutines.delay

@Composable
internal fun ConnectedHomePanel(
    connectedState: ConnectionState.Connected?,
    detectedCameras: List<CameraInfo>,
    images: List<CameraFile>,
    thumbnailBitmaps: Map<String, Bitmap>,
    onRequestThumbnail: (CameraFile, Int) -> Unit,
    onOpenImage: (CameraFile) -> Unit,
    onConnectCamera: (CameraInfo) -> Unit,
    onOpenCamera: (CameraInfo) -> Unit,
    onTransferHistoryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.testTag(PixGoTestTags.HOME_CONNECTED_PANEL),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
    ) {
        val cameraToOpen = connectedState?.cameraInfo ?: detectedCameras.firstOrNull()
        val cameraName = cameraToOpen?.name?.ifBlank { null }
        val isConnected = connectedState != null

        val title = if (cameraName != null) {
            localizedText(cameraName, cameraName, cameraName)
        } else {
            localizedText(
                "已发现 ${detectedCameras.size} 台相机",
                "Detected ${detectedCameras.size} camera(s)",
                "${detectedCameras.size} 台のカメラが見つかりました"
            )
        }
        val subtitle = if (isConnected) {
            localizedText(
                "选择要浏览的内容",
                "Choose what to browse",
                "閲覧する内容を選択してください"
            )
        } else if (cameraName != null) {
            localizedText(
                "$cameraName 已就绪，点击连接并传输照片。",
                "$cameraName is ready. Tap to connect and transfer.",
                "$cameraName の準備ができました。タップして接続・転送してください。"
            )
        } else {
            ""
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (cameraToOpen != null) {
            HapticButton(
                onClick = {
                    if (connectedState != null) {
                        onOpenCamera(connectedState.cameraInfo)
                    } else {
                        onConnectCamera(cameraToOpen)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(PixGoTestTags.HOME_CAMERA_PHOTOS),
                colors = homeActionButtonColors(
                    lightContainerColor = MaterialTheme.colorScheme.secondary,
                    lightContentColor = MaterialTheme.colorScheme.onSecondary,
                    darkContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    darkContentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(
                PixGoIcons.Camera,
                contentDescription = null,
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                tint = MaterialTheme.colorScheme.primary
            )
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(
                    if (connectedState != null) {
                        localizedText("查看相机照片", "View camera photos", "カメラの写真を見る")
                    } else {
                        localizedText("连接并传输", "Connect & Transfer", "接続して転送")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HapticButton(
            onClick = onTransferHistoryClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(PixGoTestTags.HOME_TRANSFERRED_PHOTOS_CONNECTED),
            colors = homeActionButtonColors(
                lightContainerColor = MaterialTheme.colorScheme.tertiary,
                lightContentColor = MaterialTheme.colorScheme.onTertiary,
                darkContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                darkContentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(
                PixGoIcons.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(PixGoSpacing.medium))
            Text(
                localizedText("已传输照片", "Transferred Photos", "転送済み写真"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
        }

        if (images.isEmpty()) {
            ConnectedEmptyHero(modifier = Modifier.fillMaxWidth().weight(1f))
        } else {
            TransferMediaGallery(
                files = images,
                viewMode = ViewMode.GRID,
                sortBy = SortBy.TIME,
                thumbnailBitmaps = thumbnailBitmaps,
                ratings = emptyMap(),
                thumbnailScale = 0.82f,
                onViewModeChange = {},
                onSortChange = {},
                onThumbnailScaleChange = {},
                onRequestThumbnail = onRequestThumbnail,
                onOpen = onOpenImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PixGoTestTags.HOME_DOWNLOADED_IMAGES)
                    .weight(1f),
                allowViewModeChange = false,
                allowSortChange = false,
                allowSelection = false,
                emptyText = localizedText("暂无已传输照片", "No transferred photos", "転送済み写真はありません")
            )
        }
    }
}

@Composable
internal fun ConnectedEmptyHero(modifier: Modifier = Modifier) {
    var animationReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(600)
        animationReady = true
    }

    val infiniteTransition = rememberInfiniteTransition(label = "connectedEmptyBreathing")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (animationReady) 1.06f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emptyIconScale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = if (animationReady) 0.5f else 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emptyGlowAlpha"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = glowAlpha
                    }
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                HomeLogoImage(
                    size = 56.dp,
                    contentDescription = localizedText("PixGo 标志", "PixGo logo", "PixGo ロゴ")
                )
            }

            Text(
                text = localizedText(
                    "暂无已传输照片",
                    "No transferred photos",
                    "転送済み写真はありません"
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Text(
                text = localizedText(
                    "连接相机后即可传输",
                    "Connect a camera to start transferring",
                    "カメラに接続すると転送を開始できます"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun CameraCard(camera: CameraInfo, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "cardScale"
    )

    Card(
        modifier = Modifier
            .scale(cardScale)
            .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; awaitRelease(); pressed = false }) }
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.homeCameraCard(camera.address)),
        onClick = onClick,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(PixGoSpacing.large),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientIconBox(
                icon = when (camera.type) {
                    ConnectionType.USB -> PixGoIcons.Usb
                    ConnectionType.FTP -> PixGoIcons.Storage
                },
                size = 44.dp,
                iconSize = 22.dp
            )
            Spacer(modifier = Modifier.width(PixGoSpacing.large))
            Column(modifier = Modifier.weight(1f)) {
                Text(camera.name, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(PixGoSpacing.extraSmall))
                Text(
                    text = camera.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = PixGoIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}
