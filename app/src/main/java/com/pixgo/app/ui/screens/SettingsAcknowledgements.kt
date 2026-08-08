@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.components.PixGoDialogSurface
import com.pixgo.app.ui.components.dialogMaxHeight
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

private data class AcknowledgementGroup(
    val title: String,
    val entries: List<AcknowledgementEntry>
)

private data class AcknowledgementEntry(
    val name: String,
    val detail: String = ""
)

private val readmeAcknowledgementGroups = listOf(
    AcknowledgementGroup(
        title = "公益站与开发支持",
        entries = listOf(
            AcknowledgementEntry("l0veyou 公益站", "提供 Logo 绘画"),
            AcknowledgementEntry("Joverna 公益站", "提供 Logo 绘画"),
            AcknowledgementEntry("君の公益", "提供 Claude Coding 支持"),
            AcknowledgementEntry("Any Router", "提供 Codex Coding 支持"),
            AcknowledgementEntry("辛佬 / Nexus Studio", "提供 Vibe Coding 开发思路"),
            AcknowledgementEntry("DC 社区", "不定时分享免费 API"),
            AcknowledgementEntry("Sharedchat 公益站", "每天固定额度 API")
        )
    ),
    AcknowledgementGroup(
        title = "开源项目",
        entries = listOf(
            AcknowledgementEntry("libaums", "USB Mass Storage 支持"),
            AcknowledgementEntry("Apache FTP Server", "嵌入式 FTP 服务器"),
            AcknowledgementEntry("Jetpack Compose", "现代 Android UI"),
            AcknowledgementEntry("komi-store", "参考了主题系统设计")
        )
    ),
    AcknowledgementGroup(
        title = "灵感来源",
        entries = listOf(
            AcknowledgementEntry("Sony Imaging Edge Mobile"),
            AcknowledgementEntry("Canon Camera Connect"),
            AcknowledgementEntry("PhotoSync")
        )
    )
)

@Composable
internal fun AcknowledgementsDialog(
    onDismiss: () -> Unit
) {
    val layout = rememberPixGoAdaptiveLayout()
    val horizontalPadding = if (layout.isCompact) PixGoSpacing.large else PixGoSpacing.extraLarge
    val verticalPadding = if (layout.isCompact) PixGoSpacing.extraLarge else PixGoSpacing.doubleExtraLarge

    PixGoDialogSurface(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(PixGoTestTags.SETTINGS_ACKNOWLEDGEMENTS_DIALOG)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = layout.dialogMaxHeight())
                .clickable { onDismiss() }
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = horizontalPadding,
                    vertical = verticalPadding
                ),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        PixGoIcons.Acknowledgements,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localizedText("致谢", "Acknowledgements", "謝辞"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText("感谢以下渠道的技术支持与灵感。", "Thanks for technical support and inspiration.", "本プロジェクトに技術支援や着想をもたらしてくれた以下の情報源に感謝します。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }

            readmeAcknowledgementGroups.forEach { group ->
                AcknowledgementGroupCard(group = group)
            }
        }
    }
}

@Composable
private fun AcknowledgementGroupCard(group: AcknowledgementGroup) {
    val shape = MaterialTheme.shapes.medium
    val accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accentColor,
                        size = Size(width = 4.dp.toPx(), height = size.height)
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp)
                    .padding(
                        horizontal = PixGoSpacing.large,
                        vertical = PixGoSpacing.mediumLarge
                    ),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                    group.entries.forEach { entry ->
                        AcknowledgementEntryRow(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun AcknowledgementEntryRow(entry: AcknowledgementEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = entry.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (entry.detail.isNotBlank()) {
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                lineHeight = MaterialTheme.typography.bodySmall.lineHeight
            )
        }
    }
}
