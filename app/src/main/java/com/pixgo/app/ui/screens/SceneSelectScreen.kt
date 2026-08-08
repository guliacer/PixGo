package com.pixgo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.pixgo.app.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.SettingsViewModel

private data class ScenePreset(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val subtitleZh: String,
    val subtitleEn: String
)

@Composable
fun SceneSelectScreen(
    settingsViewModel: SettingsViewModel,
    currentSceneId: String,
    onBackClick: () -> Unit
) {
    var pendingPreset by remember { mutableStateOf<ScenePreset?>(null) }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val presets = remember {
        listOf(
            ScenePreset(
                id = "daily",
                titleZh = "日常",
                titleEn = "Daily",
                subtitleZh = "均衡的浏览、预览和传输设置。",
                subtitleEn = "Balanced browsing, preview, and transfer settings."
            ),
            ScenePreset(
                id = "travel",
                titleZh = "旅行",
                titleEn = "Travel",
                subtitleZh = "适合旅行拍摄的快速排序和批量导入。",
                subtitleEn = "Fast sorting and batch import for travel shoots."
            )
        )
    }

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("场景预设", "Scene Presets", "シーンプリセット")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = PixGoIcons.Back,
                            contentDescription = localizedText("返回", "Back", "戻る")
                        )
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
                .padding(horizontal = adaptiveLayout.pagePadding, vertical = PixGoSpacing.medium)
                .testTag(PixGoTestTags.SCENE_SELECT_ROOT),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
        ) {
            presets.forEach { preset ->
                ScenePresetCard(
                    preset = preset,
                    selected = preset.id == currentSceneId,
                    onClick = { pendingPreset = preset }
                )
            }
        }
    }

    pendingPreset?.let { preset ->
        PixGoAlertDialog(
            onDismissRequest = { pendingPreset = null },
            modifier = Modifier.testTag(PixGoTestTags.SCENE_SELECT_CONFIRM_DIALOG),
            title = { Text(localizedText("应用场景预设", "Apply Scene Preset", "シーンプリセットを適用")) },
            text = {
                Text(
                    localizedText("应用 ${preset.titleZh} 预设？", "Apply the ${preset.titleEn} preset?", "${preset.titleEn}プリセットを適用しますか？")
                )
            },
            confirmButton = {
                PixGoDialogPrimaryAction(
                    text = localizedText("应用", "Apply", "適用"),
                    onClick = {
                        settingsViewModel.applyScenePreset(preset.id) {
                            pendingPreset = null
                            onBackClick()
                        }
                    },
                    modifier = Modifier.testTag(PixGoTestTags.SCENE_SELECT_APPLY)
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { pendingPreset = null }
                )
            }
        )
    }
}

@Composable
private fun ScenePresetCard(
    preset: ScenePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.scenePresetCard(preset.id)),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(PixGoSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Text(
                text = localizedText(preset.titleZh, preset.titleEn, when (preset.id) { "daily" -> "日常"; "travel" -> "旅行"; else -> preset.titleEn }),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = localizedText(preset.subtitleZh, preset.subtitleEn, when (preset.id) { "travel" -> "旅行撮影向けの高速ソートとバッチインポート。"; else -> "バランスの取れたブラウジング、プレビュー、転送設定。" }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

