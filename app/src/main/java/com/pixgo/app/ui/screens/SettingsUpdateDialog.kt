@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.PixGoDialogSurface
import com.pixgo.app.ui.components.dialogMaxHeight
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.AppUpdateInfo

@Composable
internal fun UpdateAvailableDialog(
    updateInfo: AppUpdateInfo,
    currentVersion: String,
    isResolvingDownload: Boolean,
    networkTip: String,
    onDismiss: () -> Unit,
    onUpgradeClick: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    PixGoDialogSurface(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = adaptiveLayout.dialogMaxHeight())
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            UpdateHeroPattern(
                height = if (adaptiveLayout.isShortScreen) 128.dp else 172.dp
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PixGoSpacing.extraLarge)
                    .padding(top = PixGoSpacing.large, bottom = PixGoSpacing.extraLarge),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                    Text(
                        text = localizedText("有新版本", "Update available", "新バージョンがあります"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(PixGoSpacing.extraSmall))
                    Text(
                        text = updateInfo.version,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = localizedText("当前版本 $currentVersion", "Current $currentVersion", "現在のバージョン $currentVersion"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(PixGoSpacing.large))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(
                                min = if (adaptiveLayout.isShortScreen) 60.dp else 76.dp,
                                max = if (adaptiveLayout.isShortScreen) 104.dp else 156.dp
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                            .padding(
                                horizontal = PixGoSpacing.large,
                                vertical = PixGoSpacing.medium
                            )
                    ) {
                        Text(
                            text = updateInfo.releaseNotes,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                        )
                    }
                    Spacer(modifier = Modifier.height(PixGoSpacing.large))
                    HapticFilledTonalButton(
                        onClick = onUpgradeClick,
                        enabled = !isResolvingDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (adaptiveLayout.isShortScreen) 48.dp else 54.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.76f)
                        ),
                        contentPadding = PaddingValues(horizontal = PixGoSpacing.large)
                    ) {
                        if (isResolvingDownload) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(PixGoSpacing.small))
                            Text(localizedText("正在选择下载源", "Choosing source", "ダウンロードソースを選択中"))
                        } else {
                            Icon(PixGoIcons.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(PixGoSpacing.small))
                            Text(localizedText("立即升级", "Upgrade now", "今すぐアップグレード"))
                        }
                    }
                    Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                    Text(
                        text = networkTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
            }
        }
    }
}

@Composable
private fun UpdateHeroPattern(
    height: androidx.compose.ui.unit.Dp
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        colorScheme.primary,
                        colorScheme.tertiary.copy(alpha = 0.84f),
                        colorScheme.primaryContainer
                    )
                )
            )
            .drawBehind {
                val streak = colorScheme.onPrimary.copy(alpha = 0.32f)
                drawLine(
                    color = streak,
                    start = Offset(size.width * 0.20f, size.height * 0.64f),
                    end = Offset(size.width * 0.48f, size.height * 0.28f),
                    strokeWidth = 3.dp.toPx()
                )
                drawLine(
                    color = streak.copy(alpha = 0.24f),
                    start = Offset(size.width * 0.70f, size.height * 0.56f),
                    end = Offset(size.width * 0.96f, size.height * 0.18f),
                    strokeWidth = 3.dp.toPx()
                )
                drawCircle(
                    color = colorScheme.onPrimary.copy(alpha = 0.18f),
                    radius = 18.dp.toPx(),
                    center = Offset(size.width * 0.20f, size.height * 0.45f)
                )
                drawCircle(
                    color = colorScheme.onPrimary.copy(alpha = 0.20f),
                    radius = 9.dp.toPx(),
                    center = Offset(size.width * 0.50f, size.height * 0.61f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset(y = 2.dp)
                .size(88.dp)
                .clip(CircleShape)
                .background(colorScheme.surface.copy(alpha = 0.90f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PixGoIcons.Update,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = colorScheme.primary
            )
        }
        UpdateCloud(offsetX = (-132).dp, offsetY = 62.dp, size = 92.dp)
        UpdateCloud(offsetX = (-56).dp, offsetY = 74.dp, size = 116.dp)
        UpdateCloud(offsetX = 40.dp, offsetY = 76.dp, size = 126.dp)
        UpdateCloud(offsetX = 132.dp, offsetY = 64.dp, size = 98.dp)
    }
}

@Composable
private fun UpdateCloud(
    offsetX: androidx.compose.ui.unit.Dp,
    offsetY: androidx.compose.ui.unit.Dp,
    size: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .offset(x = offsetX, y = offsetY)
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
    )
}

@Composable
internal fun resolveUpgradeNetworkTip(context: Context): String {
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val network = connectivityManager?.activeNetwork
    val capabilities = network?.let(connectivityManager::getNetworkCapabilities)
    return when {
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> {
            localizedText("已连 Wi-Fi，可下载更新。", "Wi-Fi connected. Safe to download.", "Wi-Fiに接続済みです。安心してダウンロードできます。")
        }
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> {
            localizedText("当前为流量网络，升级可能耗流量。", "On mobile data. Update may use data.", "モバイルデータを使用中です。更新パケットでデータが消費される場合があります。")
        }
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> {
            localizedText("网络已连接，下载期间请保持网络稳定。", "Network connected. Keep it stable while downloading.", "ネットワークに接続済みです。ダウンロード中は接続を維持してください。")
        }
        else -> {
            localizedText("升级前请先连接 Wi-Fi 或流量网络。", "Connect to Wi-Fi or mobile data before upgrading.", "アップグレード前にWi-Fiまたはモバイルデータに接続してください。")
        }
    }
}
