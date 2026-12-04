package com.pixgo.app.ui.screens

import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import com.pixgo.app.R
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.ui.components.StudioActionTile
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource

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
    isConnecting: Boolean = false,
    onPhotographyClick: () -> Unit = {},
    images: List<CameraFile> = emptyList(),
    thumbnails: Map<String, Bitmap> = emptyMap(),
    onRequestThumbnail: (CameraFile, Int) -> Unit = { _, _ -> },
    onOpenImage: (CameraFile) -> Unit = {}
) {
    var tipsExpanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pixgoContentWidth(PixGoLayout.pageMaxWidth),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.studio_home_title).replace('\n', ' '), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.studio_home_subtitle), style = MaterialTheme.typography.bodySmall)
                Text(if (isConnecting) localizedText("正在连接相机…", "Connecting to camera…", "カメラに接続中…") else stringResource(R.string.studio_not_connected),
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Text(stringResource(R.string.studio_import), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showUsbButton) StudioActionTile(stringResource(R.string.studio_usb), stringResource(R.string.studio_usb_hint),
                PixGoIcons.Usb, onUsbClick, Modifier.weight(1f).testTag(PixGoTestTags.HOME_USB_CONNECT), enabled = !isConnecting)
            if (showFtpButton) StudioActionTile(stringResource(R.string.studio_ftp), stringResource(R.string.studio_ftp_hint),
                PixGoIcons.Storage, onFtpClick, Modifier.weight(1f).testTag(PixGoTestTags.HOME_FTP_RECEIVE))
        }
        Surface(onClick = onPhotographyClick, modifier = Modifier.testTag(PixGoTestTags.HOME_PHOTOGRAPHY), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(PixGoIcons.PhotoLibrary, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.studio_library_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.studio_library_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(PixGoIcons.ChevronRight, null, Modifier.size(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.studio_recent), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onTransferHistoryClick, modifier = Modifier.testTag(PixGoTestTags.HOME_TRANSFERRED_PHOTOS)) { Text(stringResource(R.string.studio_view_all)) }
        }
        if (images.isEmpty()) {
            Text(stringResource(R.string.studio_no_recent), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(images.take(8), key = { _, file -> file.path }) { index, file ->
                    LaunchedEffect(file.path) { onRequestThumbnail(file, index) }
                    Surface(onClick = { onOpenImage(file) }, modifier = Modifier.size(108.dp), shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        val bitmap = thumbnails[file.path]
                        if (bitmap != null && !bitmap.isRecycled) Image(bitmap.asImageBitmap(), file.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Box(contentAlignment = Alignment.Center) { Icon(PixGoIcons.Photo, null, Modifier.size(26.dp)) }
                    }
                }
            }
        }
        HomeConnectionTips(tipsExpanded, if (tipsExpanded) 180f else 0f, { tipsExpanded = !tipsExpanded }, showUsbButton, showFtpButton)
        Spacer(Modifier.height(12.dp))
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
