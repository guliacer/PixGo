package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.BatteryOptimizationGuide
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryOptimizationScreen(
    guide: BatteryOptimizationGuide,
    onBackClick: () -> Unit
) {
    val appLanguage = LocalAppLanguage.current
    val guideInfo = remember(guide, appLanguage) { guide.getCurrentManufacturerGuide(appLanguage) }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    BackHandler(onBack = onBackClick)

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("电池优化", "Battery Optimization", "バッテリー最適化")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = adaptiveLayout.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraLarge)
        ) {
            Spacer(modifier = Modifier.height(PixGoSpacing.small))

            Card(
                modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = PixGoIcons.Battery,
                        contentDescription = null,
                        modifier = Modifier.size(if (adaptiveLayout.isCompact) 28.dp else 34.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.extraLarge))
                    Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)) {
                        Text(
                            text = localizedText(
                                "${guideInfo.displayName} 后台保护",
                                "${guideInfo.displayName} background protection",
                                "${guideInfo.displayName} バックグラウンド保護"
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = localizedText(
                                "在长时间导入、预览生成和传输过程中，尽量保持 PixGo 持续运行。",
                                "Keep PixGo alive during long imports, previews, and transfers.",
                                "長時間のインポート、プレビュー生成、転送中はPixGoを可能な限りバックグラウンドで実行してください。"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
            ) {
                Text(localizedText("推荐步骤", "Recommended steps", "推奨ステップ"), style = MaterialTheme.typography.titleMedium)
                guideInfo.steps.forEachIndexed { index, step ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Text(
                            text = "${index + 1}. $step",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            HapticButton(
                onClick = { guide.openBatterySettings() },
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Icon(
                    imageVector = PixGoIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(
                    text = localizedText("打开 ${guideInfo.displayName} 设置", "Open ${guideInfo.displayName} settings", "${guideInfo.displayName}設定を開く"),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            HapticOutlinedButton(
                onClick = { guide.openSystemBatterySettings() },
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Icon(
                    imageVector = PixGoIcons.Security,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                Text(
                    text = localizedText("打开系统电池设置", "Open system battery settings", "システムバッテリー設定を開く"),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
        }
    }
}

