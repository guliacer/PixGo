@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoDialogSurface
import com.pixgo.app.ui.components.dialogMaxHeight
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.LocalizedString
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

internal data class PersonalProject(
    val title: String,
    val domain: String,
    val url: String,
    val description: LocalizedString,
    val tags: List<LocalizedString>
)

private val personalProjectTag = LocalizedString(
    zh = "个人项目",
    en = "Personal project",
    ja = "個人プロジェクト"
)

private val personalProjects = listOf(
    PersonalProject(
        title = "SuYan 提示词管理",
        domain = "github.com",
        url = "https://github.com/guliacer/SuYan",
        description = LocalizedString(
            zh = "为 AI 创作者整理、复用和打磨提示词。",
            en = "Organizes, reuses, and refines prompts for AI creators.",
            ja = "AI クリエイター向けにプロンプトを整理・再利用・推敲します。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("桌面应用", "Desktop app", "デスクトップアプリ"),
            LocalizedString("提示词管理", "Prompt management", "プロンプト管理")
        )
    ),
    PersonalProject(
        title = "prompt-polish 提示词优化器",
        domain = "github.com",
        url = "https://github.com/guliacer/prompt-polish",
        description = LocalizedString(
            zh = "轻量级桌面提示词优化器，基于 lalake/prompt-polish 的完整功能整合版。",
            en = "A lightweight desktop prompt polisher based on lalake/prompt-polish with the full feature set integrated.",
            ja = "lalake/prompt-polish をベースに全機能を統合した、軽量なデスクトップ向けプロンプト最適化ツール。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("桌面应用", "Desktop app", "デスクトップアプリ"),
            LocalizedString("提示词优化", "Prompt polishing", "プロンプト最適化")
        )
    ),
    PersonalProject(
        title = "ComfyUI-GuliNodes",
        domain = "github.com",
        url = "https://github.com/guliacer/ComfyUI-GuliNodes",
        description = LocalizedString(
            zh = "面向中文用户的 ComfyUI 实用节点合集，覆盖排版、节点管理、图像处理、文本交互和模型加载。",
            en = "A practical ComfyUI node collection for layout, node management, image processing, text interaction, and model loading.",
            ja = "レイアウト、ノード管理、画像処理、テキスト操作、モデル読み込みに対応した実用的な ComfyUI ノード集。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("ComfyUI", "ComfyUI", "ComfyUI"),
            LocalizedString("节点扩展", "Node extensions", "ノード拡張")
        )
    ),
    PersonalProject(
        title = "PixGo",
        domain = "github.com",
        url = "https://github.com/guliacer/PixGo",
        description = LocalizedString(
            zh = "使用 AI 编写的照片传输应用，支持 FTP 和 USB 两种方式将相机照片传到安卓手机。",
            en = "An AI-assisted photo transfer app that brings camera photos to Android through FTP or USB.",
            ja = "AI を活用して開発した写真転送アプリ。FTP と USB でカメラの写真を Android に取り込めます。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("Android", "Android", "Android"),
            LocalizedString("照片传输", "Photo transfer", "写真転送")
        )
    ),
    PersonalProject(
        title = "GetPhoto 图像提取",
        domain = "github.com",
        url = "https://github.com/guliacer/GetPhoto",
        description = LocalizedString(
            zh = "网页图片提取插件，用于筛选、预览和下载高分辨率图片，适配小红书。",
            en = "A web image extractor for filtering, previewing, and downloading high-resolution images, including Xiaohongshu support.",
            ja = "高解像度画像の絞り込み、プレビュー、ダウンロードに対応した画像抽出プラグイン。小紅書にも対応。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("图像提取", "Image extraction", "画像抽出")
        )
    ),
    PersonalProject(
        title = "VeilReader 网页小说阅读器",
        domain = "github.com",
        url = "https://github.com/guliacer/VeilReader",
        description = LocalizedString(
            zh = "网页隐藏式 TXT 小说阅读器，支持章节识别、书架、书签、搜索和阅读进度。",
            en = "A discreet web TXT novel reader with chapter detection, bookshelf, bookmarks, search, and reading progress.",
            ja = "章認識、本棚、しおり、検索、読書進捗に対応した、ウェブ上の目立たない TXT 小説リーダー。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("小说阅读", "Novel reader", "小説リーダー")
        )
    ),
    PersonalProject(
        title = "ComfyUI-GuliNodes-Dependencies",
        domain = "github.com",
        url = "https://github.com/guliacer/ComfyUI-GuliNodes-Dependencies",
        description = LocalizedString(
            zh = "为 ComfyUI-GuliNodes 补充依赖的插件。",
            en = "A dependency plugin that complements ComfyUI-GuliNodes.",
            ja = "ComfyUI-GuliNodes を補完する依存プラグイン。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("ComfyUI", "ComfyUI", "ComfyUI"),
            LocalizedString("依赖插件", "Dependency plugin", "依存プラグイン")
        )
    ),
    PersonalProject(
        title = "cookclick",
        domain = "github.com",
        url = "https://github.com/guliacer/cookclick",
        description = LocalizedString(
            zh = "网页点击特效脚本，随机生成 emoji、爱心、闪光符号和颜文字。",
            en = "A web click-effects userscript that creates random emoji, hearts, sparkles, and kaomoji.",
            ja = "絵文字、ハート、きらめき、顔文字をランダムに表示するウェブクリック演出スクリプト。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("网页特效", "Web effects", "ウェブ演出")
        )
    ),
    PersonalProject(
        title = "LShot",
        domain = "github.com",
        url = "https://github.com/guliacer/LShot",
        description = LocalizedString(
            zh = "一键生成网页完整 PNG 长截图，并自动隐藏悬浮窗、弹窗和插件面板。",
            en = "Creates full-page PNG screenshots while hiding floating windows, dialogs, and plugin panels.",
            ja = "フローティングウィンドウ、ダイアログ、プラグインパネルを自動で隠してウェブページ全体を PNG 保存します。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("网页截图", "Web screenshots", "ウェブスクリーンショット")
        )
    ),
    PersonalProject(
        title = "新闻 HTML 日报",
        domain = "github.com",
        url = "https://github.com/guliacer/news-html-digest",
        description = LocalizedString(
            zh = "抓取多源新闻并生成北京时间 HTML 报告和长截图。",
            en = "Collects multi-source news into a Beijing-time HTML digest and long screenshot.",
            ja = "複数のニュースソースを集め、北京時間の HTML レポートと長いスクリーンショットを生成します。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("Skill", "Skill", "Skill"),
            LocalizedString("新闻抓取", "News aggregation", "ニュース収集")
        )
    ),
    PersonalProject(
        title = "PagePurifier 网页去广告",
        domain = "github.com",
        url = "https://github.com/guliacer/PagePurifier",
        description = LocalizedString(
            zh = "通用网页去广告用户脚本，清理广告容器、推广卡片、营销弹窗和悬浮广告。",
            en = "A general-purpose ad-blocking userscript that cleans ad containers, promotions, dialogs, and floating ads.",
            ja = "広告コンテナ、プロモーション、マーケティングダイアログ、フローティング広告を整理する汎用広告除去スクリプト。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("网页去广告", "Ad blocking", "広告除去")
        )
    ),
    PersonalProject(
        title = "preview 图片悬浮预览",
        domain = "github.com",
        url = "https://github.com/guliacer/preview",
        description = LocalizedString(
            zh = "图片悬浮预览脚本，鼠标悬停时显示更大预览图和真实尺寸。",
            en = "A hover preview userscript that shows larger images and their real dimensions.",
            ja = "マウスホバーで大きな画像プレビューと実寸を表示するスクリプト。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("油猴插件", "Userscript", "ユーザースクリプト"),
            LocalizedString("图像预览", "Image preview", "画像プレビュー")
        )
    ),
    PersonalProject(
        title = "world-cup-match-analysis",
        domain = "github.com",
        url = "https://github.com/guliacer/world-cup-match-analysis",
        description = LocalizedString(
            zh = "AI 数据分析与页面生成学习项目，仅供娱乐、技术研究和 AI 学习参考。",
            en = "An AI data analysis and page-generation learning project for entertainment and technical study.",
            ja = "エンターテインメントと技術研究、AI 学習向けの AI データ分析・ページ生成学習プロジェクト。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("数据分析", "Data analysis", "データ分析"),
            LocalizedString("学习项目", "Learning project", "学習プロジェクト")
        )
    ),
    PersonalProject(
        title = "resource-recommendations",
        domain = "github.com",
        url = "https://github.com/guliacer/resource-recommendations",
        description = LocalizedString(
            zh = "收集和推荐各类实用资源的列表。",
            en = "A curated list of useful resource recommendations.",
            ja = "役立つリソースを収集・紹介するリスト。"
        ),
        tags = listOf(
            personalProjectTag,
            LocalizedString("资源推荐", "Resource recommendations", "リソース紹介"),
            LocalizedString("精选列表", "Curated list", "キュレーションリスト")
        )
    )
)

@Composable
internal fun SupportDialogCopy(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal
) {
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment
    ) {
        Text(
            localizedText("支持项目", "Support project", "プロジェクトを支援"),
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            localizedText("社区驱动", "Community driven", "コミュニティ駆動"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = PixGoSpacing.doubleExtraLarge)
        )
        Text(
            localizedText("喜欢的话可以请开发者喝杯咖啡。", "Buy the developer a coffee if you like this app.", "このアプリが気に入ったら、開発者にコーヒーをおごってみてください。"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = PixGoSpacing.small)
        )
    }
}

@Composable
internal fun SupportDialogQrImage(
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.Image(
        painter = painterResource(id = R.drawable.support_wechat_qr),
        contentDescription = localizedText("微信二维码", "WeChat QR code", "WeChat QRコード"),
        modifier = modifier.aspectRatio(1240f / 1587f),
        contentScale = ContentScale.Fit
    )
}

@Composable
internal fun PersonalProjectsDialog(
    onDismiss: () -> Unit,
    onOpenProject: (PersonalProject) -> Boolean,
    onCopyProject: (PersonalProject) -> Unit
) {
    val layout = rememberPixGoAdaptiveLayout()
    val language = LocalAppLanguage.current
    var failedProjectTitle by rememberSaveable { mutableStateOf<String?>(null) }
    val horizontalPadding = if (layout.isCompact) PixGoSpacing.large else PixGoSpacing.extraLarge
    val verticalPadding = if (layout.isCompact) 8.dp else 12.dp
    PixGoDialogSurface(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(PixGoTestTags.SETTINGS_PERSONAL_PROJECTS_DIALOG)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = layout.dialogMaxHeight())
                .padding(
                    horizontal = horizontalPadding,
                    vertical = verticalPadding
                ),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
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
                        PixGoIcons.GitHub,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localizedText("个人项目", "Personal projects", "個人プロジェクト"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "自研节点、脚本和小工具，覆盖图像抓取、网页效率、传图与信息聚合。",
                            "Independent nodes, scripts, and small tools for image extraction, web productivity, photo transfer, and information aggregation.",
                            "画像取得、ウェブ効率化、画像転送、情報収集を支える自作ノード、スクリプト、小さなツール。"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }

            Text(
                text = localizedText(
                    "${personalProjects.size} 个项目 · 点击查看打开，右侧复制链接",
                    "${personalProjects.size} projects · View to open, copy on the right",
                    "${personalProjects.size} 件 · 「表示」で開き、右側からリンクをコピー"
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            failedProjectTitle?.let { projectTitle ->
                Text(
                    text = localizedText(
                        "无法打开 $projectTitle，请确认已安装浏览器后重试。",
                        "Could not open $projectTitle. Install a browser and try again.",
                        "$projectTitle を開けませんでした。ブラウザーを確認して再試行してください。"
                    ),
                    modifier = Modifier.testTag(PixGoTestTags.SETTINGS_PERSONAL_PROJECTS_ERROR),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag(PixGoTestTags.SETTINGS_PERSONAL_PROJECTS_LIST),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge),
                contentPadding = PaddingValues(bottom = PixGoSpacing.none)
            ) {
                items(
                    items = personalProjects,
                    key = PersonalProject::url
                ) { project ->
                    PersonalProjectCard(
                        project = project,
                        language = language,
                        onClick = {
                            failedProjectTitle = if (onOpenProject(project)) null else project.title
                        },
                        onCopyClick = { onCopyProject(project) }
                    )
                }
            }

            HapticTextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(40.dp)
                    .align(Alignment.CenterHorizontally)
                    .testTag(PixGoTestTags.SETTINGS_PERSONAL_PROJECTS_CLOSE),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                ),
                contentPadding = PaddingValues(horizontal = PixGoSpacing.mediumLarge, vertical = PixGoSpacing.none)
            ) {
                Text(localizedText("关闭", "Close", "閉じる"))
            }
        }
    }
}

@Composable
private fun PersonalProjectCard(
    project: PersonalProject,
    language: AppLanguage,
    onClick: () -> Unit,
    onCopyClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PixGoTestTags.settingsPersonalProject(project.title)),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f))
                .padding(
                    horizontal = PixGoSpacing.large,
                    vertical = PixGoSpacing.mediumLarge
                )
        ) {
            Text(
                text = project.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PixGoSpacing.large),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            Text(
                text = project.description.resolve(language),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
            ) {
                project.tags.forEach { tag ->
                    ProjectTag(text = tag.resolve(language))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HapticOutlinedButton(
                    onClick = onClick,
                    modifier = Modifier.testTag(
                        PixGoTestTags.settingsPersonalProjectView(project.title)
                    )
                ) {
                    Icon(
                        PixGoIcons.GitHub,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
                    Text(localizedText("查看", "View", "表示"))
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .border(
                            BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                            ),
                            MaterialTheme.shapes.small
                        )
                        .clickable(
                            role = Role.Button,
                            onClick = onCopyClick
                        )
                        .testTag(
                            PixGoTestTags.settingsPersonalProjectCopy(project.title)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        PixGoIcons.Copy,
                        contentDescription = localizedText(
                            "复制项目链接",
                            "Copy project link",
                            "プロジェクトリンクをコピー"
                        ),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectTag(text: String) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.56f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f),
                shape = MaterialTheme.shapes.extraSmall
            )
            .padding(
                horizontal = PixGoSpacing.smallMedium,
                vertical = PixGoSpacing.extraSmall
            )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}
