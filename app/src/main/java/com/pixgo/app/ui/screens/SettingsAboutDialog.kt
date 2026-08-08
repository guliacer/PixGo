@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pixgo.app.BuildConfig
import com.pixgo.app.ui.components.PixGoWordmarkLogo
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun AboutDialogContent(
    appVersion: String,
    isCompact: Boolean
) {
    val logoWidth = if (isCompact) 144.dp else 176.dp
    val logoHeight = logoWidth * (318f / 1052f)
    val sectionGap = if (isCompact) PixGoSpacing.large else PixGoSpacing.extraLarge
    val infoHorizontalPadding = if (isCompact) PixGoSpacing.large else PixGoSpacing.extraLarge

    PixGoWordmarkLogo(
        contentDescription = localizedText("PixGo 标志", "PixGo logo", "PixGo ロゴ"),
        width = logoWidth,
        height = logoHeight
    )
    Spacer(modifier = Modifier.height(sectionGap))
    Text(
        localizedText("关于 PixGo", "About PixGo", "PixGoについて"),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(PixGoSpacing.medium))
    Text(
        localizedText("版本：$appVersion", "Version: $appVersion", "バージョン：$appVersion"),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(PixGoSpacing.mediumLarge))
    Text(
        localizedText("相机素材管理与导入助手", "Camera import and media management companion", "カメラ素材の取り込みと管理をサポート"),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(sectionGap))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f))
    )
    Spacer(modifier = Modifier.height(sectionGap))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f))
            .padding(
                horizontal = infoHorizontalPadding,
                vertical = PixGoSpacing.largeExtra
            )
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)) {
            Text(
                localizedText("PixGo 聚焦相机到手机的导入流程，把连接、浏览、接收和记录管理整合到一个工作流中。", "PixGo focuses on camera-to-phone import: connect, browse, receive, and history in one flow.", "PixGoはカメラからスマホへの取り込みに集中し、接続、閲覧、受信、履歴管理をひとつの流れにまとめます。"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun resolveAppVersion(context: android.content.Context): String {
    val packageInfo = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }.getOrNull()
    return packageInfo?.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
}
