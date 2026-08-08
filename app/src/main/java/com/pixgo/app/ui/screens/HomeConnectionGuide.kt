package com.pixgo.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import kotlinx.coroutines.delay

@Composable
internal fun ConnectionGuide(
    onTransferHistoryClick: () -> Unit,
    onUsbClick: () -> Unit,
    onFtpClick: () -> Unit,
    showUsbButton: Boolean,
    showFtpButton: Boolean,
    isConnecting: Boolean = false
) {
    var tipsExpanded by remember { mutableStateOf(false) }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val heroLogoSize = when {
        adaptiveLayout.isShortScreen -> 64.dp
        adaptiveLayout.isExpanded -> 104.dp
        adaptiveLayout.isSmallScreen -> 76.dp
        else -> 86.dp
    }
    val actionButtonHeight = if (adaptiveLayout.isShortScreen) 42.dp else adaptiveTheme.actionButtonHeight
    val actionButtonMinWidth = if (adaptiveLayout.isTabletTheme) 260.dp else 0.dp
    val actionGroupMaxWidth = when {
        adaptiveLayout.isSmallScreen -> 210.dp
        adaptiveLayout.isMainstreamPhone -> 220.dp
        adaptiveLayout.isTabletTheme -> 280.dp
        else -> 300.dp
    }
    val useTwoPaneLayout = adaptiveLayout.isTabletTheme && !adaptiveLayout.isShortScreen

    var animationReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(600)
        animationReady = true
    }

    val infiniteTransition = rememberInfiniteTransition(label = "breathing")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (animationReady) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "iconScale"
    )
    val expandRotation by animateFloatAsState(
        targetValue = if (tipsExpanded) 180f else 0f,
        animationSpec = tween(300),
        label = "expandRotation"
    )

    val guideModifier = Modifier
        .fillMaxSize()
        .then(
            if (adaptiveLayout.isShortScreen) {
                Modifier.verticalScroll(rememberScrollState())
            } else {
                Modifier
            }
        )
        .padding(vertical = if (adaptiveLayout.isShortScreen) PixGoSpacing.small else PixGoSpacing.none)

    Box(
        modifier = guideModifier,
        contentAlignment = if (adaptiveLayout.isShortScreen) Alignment.TopCenter else Alignment.Center
    ) {
        if (useTwoPaneLayout) {
            Row(
                modifier = Modifier
                    .padding(horizontal = PixGoSpacing.large)
                    .widthIn(max = adaptiveLayout.resolutionTheme.galleryMaxWidth)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.doubleExtraLarge),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HomeConnectionHero(
                    heroLogoSize = heroLogoSize,
                    scale = scale,
                    modifier = Modifier.weight(1f)
                )
                HomeConnectionControls(
                    onTransferHistoryClick = onTransferHistoryClick,
                    onUsbClick = onUsbClick,
                    onFtpClick = onFtpClick,
                    showUsbButton = showUsbButton,
                    showFtpButton = showFtpButton,
                    isConnecting = isConnecting,
                    actionButtonHeight = actionButtonHeight,
                    actionButtonMinWidth = actionButtonMinWidth,
                    actionButtonMaxWidth = actionGroupMaxWidth,
                    tipsMaxWidth = adaptiveTheme.actionButtonMaxWidth,
                    controlGap = adaptiveTheme.controlGap,
                    tipsExpanded = tipsExpanded,
                    expandRotation = expandRotation,
                    onToggleTips = { tipsExpanded = !tipsExpanded },
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = adaptiveTheme.actionButtonMaxWidth)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(horizontal = PixGoSpacing.small)
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HomeConnectionHero(
                    heroLogoSize = heroLogoSize,
                    scale = scale
                )
                Spacer(modifier = Modifier.height(PixGoSpacing.large))
                HomeConnectionControls(
                    onTransferHistoryClick = onTransferHistoryClick,
                    onUsbClick = onUsbClick,
                    onFtpClick = onFtpClick,
                    showUsbButton = showUsbButton,
                    showFtpButton = showFtpButton,
                    isConnecting = isConnecting,
                    actionButtonHeight = actionButtonHeight,
                    actionButtonMinWidth = actionButtonMinWidth,
                    actionButtonMaxWidth = actionGroupMaxWidth,
                    tipsMaxWidth = adaptiveTheme.actionButtonMaxWidth,
                    controlGap = adaptiveTheme.controlGap,
                    tipsExpanded = tipsExpanded,
                    expandRotation = expandRotation,
                    onToggleTips = { tipsExpanded = !tipsExpanded },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
internal fun HomeConnectionHero(
    heroLogoSize: Dp,
    scale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HomeLogoImage(
            size = heroLogoSize,
            modifier = Modifier.scale(scale),
            contentDescription = localizedText("PixGo 标志", "PixGo logo", "PixGo ロゴ")
        )
        Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
        Text(
            text = localizedText("连接你的相机", "Connect your camera", "カメラを接続する"),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(PixGoSpacing.small))
        Text(
            text = localizedText(
                "USB 有线导入 · FTP 无线接收",
                "USB wired import · FTP wireless receive",
                "USB 有線取り込み · FTP 無線受信"
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun HomeConnectionControls(
    onTransferHistoryClick: () -> Unit,
    onUsbClick: () -> Unit,
    onFtpClick: () -> Unit,
    showUsbButton: Boolean,
    showFtpButton: Boolean,
    isConnecting: Boolean,
    actionButtonHeight: Dp,
    actionButtonMinWidth: Dp,
    actionButtonMaxWidth: Dp,
    tipsMaxWidth: Dp,
    controlGap: Dp,
    tipsExpanded: Boolean,
    expandRotation: Float,
    onToggleTips: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            if (rememberPixGoAdaptiveLayout().isShortScreen) {
                PixGoSpacing.mediumLarge
            } else {
                PixGoSpacing.extraLarge
            }
        )
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = actionButtonMinWidth, max = actionButtonMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = PixGoSpacing.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(controlGap)
        ) {
            if (showUsbButton) {
                HapticButton(
                    onClick = onUsbClick,
                    enabled = !isConnecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(actionButtonHeight)
                        .testTag(PixGoTestTags.HOME_USB_CONNECT),
                    colors = homeActionButtonColors(
                        lightContainerColor = MaterialTheme.colorScheme.primary,
                        lightContentColor = MaterialTheme.colorScheme.onPrimary,
                        darkContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        darkContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        disabledContainerAlpha = 1f,
                        disabledContentAlpha = 1f
                    ),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    disabledAlpha = 1f
                ) {
                    val buttonContentColor = LocalContentColor.current
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = buttonContentColor
                        )
                    } else {
                        Icon(
                            PixGoIcons.Usb,
                            contentDescription = null,
                            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                            tint = buttonContentColor,
                            allowPngTint = true
                        )
                    }
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(
                        if (isConnecting) localizedText("正在连接...", "Connecting...", "接続中…")
                        else localizedText("USB 连接", "Connect with USB", "USB で接続"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (showFtpButton) {
                HapticFilledTonalButton(
                    onClick = onFtpClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(actionButtonHeight)
                        .testTag(PixGoTestTags.HOME_FTP_RECEIVE),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        PixGoIcons.Storage,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                        tint = MaterialTheme.colorScheme.primary,
                        allowPngTint = true
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(
                        localizedText("FTP 接收", "Receive with FTP", "FTP で受信"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            HapticOutlinedButton(
                onClick = onTransferHistoryClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(actionButtonHeight)
                    .testTag(PixGoTestTags.HOME_TRANSFERRED_PHOTOS),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                ),
                lifted = false,
                shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(
                    PixGoIcons.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                    tint = MaterialTheme.colorScheme.primary,
                    allowPngTint = true
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(
                    localizedText("已传输照片", "Transferred Photos", "転送済み写真"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HomeConnectionTips(
            tipsExpanded = tipsExpanded,
            expandRotation = expandRotation,
            onToggleTips = onToggleTips,
            showUsbButton = showUsbButton,
            showFtpButton = showFtpButton,
            modifier = Modifier.widthIn(max = tipsMaxWidth)
        )
    }
}

@Composable
internal fun HomeConnectionTips(
    tipsExpanded: Boolean,
    expandRotation: Float,
    onToggleTips: () -> Unit,
    showUsbButton: Boolean,
    showFtpButton: Boolean,
    modifier: Modifier = Modifier
) {
    val tipsToggleInteractionSource = remember { MutableInteractionSource() }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        ),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(PixGoSpacing.mediumLarge),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = tipsToggleInteractionSource,
                        indication = null,
                        onClick = onToggleTips
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeTransparentTipIcon(
                        icon = PixGoIcons.Info,
                        size = 28.dp
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(
                        text = localizedText("连接提示", "Connection tips", "接続のヒント"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    imageVector = PixGoIcons.ExpandMore,
                    contentDescription = if (tipsExpanded) localizedText("收起", "Collapse", "折りたたむ") else localizedText("展开", "Expand", "展開"),
                    modifier = Modifier
                        .rotate(expandRotation)
                        .size(PixGoIconDefaults.DefaultSize),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = tipsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                    if (showUsbButton) {
                        TipRow(
                            icon = PixGoIcons.Usb,
                            label = localizedText("USB 连接", "USB connection", "USB 接続"),
                            tip = localizedText(
                                "用数据线连接；若弹出授权请允许。",
                                "Use a data cable and allow USB access if prompted.",
                                "データケーブルで接続し、携帯電話に許可ダイアログが表示されたらアクセスを許可してください。"
                            )
                        )
                    }
                    if (showFtpButton) {
                        TipRow(
                            icon = PixGoIcons.Storage,
                            label = localizedText("FTP 接收", "FTP receive", "FTP 受信"),
                            tip = localizedText(
                                "1. 先让相机和手机连接到同一网络，也可以由手机开启热点后让相机连接；\n2. 在 PixGo 中打开 FTP 接收模式，查看显示的 IP、端口、用户名和密码；\n3. 按这些参数在相机 FTP 设置中完成配置，即可连接并传输照片。",
                                "1. First put the camera and phone on the same network, or start a phone hotspot and connect the camera to it;\n2. Enable FTP receive mode in PixGo and check the shown IP, port, username, and password;\n3. Enter these parameters in the camera FTP settings to connect and transfer photos.",
                                "1. まずカメラとスマートフォンを同じネットワークに接続します。スマートフォンのテザリングにカメラを接続しても構いません。\n2. PixGo で FTP 受信モードを開き、表示された IP、ポート、ユーザー名、パスワードを確認します。\n3. これらの情報をカメラの FTP 設定に入力すると、接続して写真を転送できます。"
                            )
                        )
                    }
                }
            }
        }
    }
}

internal fun connectionTypeLabel(type: ConnectionType): String {
    return when (type) {
        ConnectionType.USB -> "USB"
        ConnectionType.FTP -> "FTP"
    }
}
