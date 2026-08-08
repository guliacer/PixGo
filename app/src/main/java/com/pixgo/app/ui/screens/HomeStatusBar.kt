package com.pixgo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun ConnectionStatusBar(
    state: ConnectionState
) {
    when (state) {
        is ConnectionState.Connecting -> {
            Card(
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .testTag(PixGoTestTags.HOME_STATUS_BAR),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(PixGoSpacing.mediumLarge),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(PixGoSpacing.large))
                    Text(
                        localizedText("正在连接...", "Connecting...", "接続中…"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        is ConnectionState.Connected -> {
            Column(
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .testTag(PixGoTestTags.HOME_STATUS_BAR),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = PixGoSpacing.large, vertical = PixGoSpacing.mediumLarge),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = PixGoIcons.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(PixGoSpacing.mediumLarge))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)) {
                            Text(
                                text = localizedText(
                                    "${connectionTypeLabel(state.type)} 已就绪",
                                    "${connectionTypeLabel(state.type)} is ready",
                                    "${connectionTypeLabel(state.type)} の準備ができました"
                                ),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = localizedText(
                                    "可查看相机照片或已传输内容",
                                    "View camera photos or transferred items below",
                                    "下からカメラ写真や転送済みを確認できます"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        is ConnectionState.Error -> Unit

        else -> Unit
    }
}

internal fun shouldShowHomeConnectionStatusBar(
    connectionState: ConnectionState,
    dismissedErrorMessage: String?
): Boolean {
    return when (connectionState) {
        is ConnectionState.Connecting,
        is ConnectionState.Connected -> true
        is ConnectionState.Error -> connectionState.message != dismissedErrorMessage
        ConnectionState.Disconnected -> false
    }
}

@Composable
internal fun localizedHomeConnectionErrorMessage(message: String): String {
    return when {
        message.contains("No USB device was detected", ignoreCase = true) -> localizedText(
            "未检测到 USB 设备，请用数据线/OTG 连接相机。",
            "No USB device was detected. Connect the camera with a data cable or OTG adapter.",
            "USB デバイスが検出されませんでした。データケーブルまたは OTG アダプターでカメラを接続してください。"
        )
        message.contains("No USB camera was detected", ignoreCase = true) -> localizedText(
            "未检测到 USB 相机。",
            "No USB camera was detected.",
            "USB カメラが検出されませんでした。"
        )
        message.contains("does not expose a camera/PTP interface", ignoreCase = true) -> localizedText(
            "检测到 USB 设备但无相机/PTP 接口，请切换 USB 模式后重试。",
            "USB device found, but no camera/PTP interface. Switch USB mode and retry.",
            "USB デバイスは検出されましたが、カメラまたは PTP インターフェースが見つかりません。カメラの USB モードを変更して再試行してください。"
        )
        else -> message
    }
}
