@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.pixgo.app.R
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.SettingsViewModel
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FeedbackScreen(
    navController: NavController,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    var isExtractingLogs by remember { mutableStateOf(false) }
    var preparedLogArchive by remember { mutableStateOf<File?>(null) }
    var logArchiveStatus by remember { mutableStateOf<String?>(null) }
    var feedbackText by remember { mutableStateOf("") }
    val wechatNumber = "1504481883"
    val selectEmailAppText = localizedText("选择邮件应用", "Select email app", "メールアプリを選択")
    val logArchiveReadyText = localizedText("日志 ZIP 已生成", "Log ZIP ready", "ログZIPの準備ができました")
    val logArchiveEmptyText = localizedText("暂无可提取的日志", "No logs available to export", "抽出できるログがありません")
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val copyWechat: () -> Unit = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = android.content.ClipData.newPlainText("WeChat", wechatNumber)
        clipboard.setPrimaryClip(clip)
        copied = true
        scope.launch {
            delay(2000)
            copied = false
        }
    }

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("问题反馈", "Feedback", "フィードバック")) },
                navigationIcon = {
                    HapticIconButton(onClick = { navController.popBackStack() }) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                }
            )
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = adaptiveLayout.pagePadding)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.pageMaxWidth)
                    .padding(top = PixGoSpacing.large, bottom = PixGoSpacing.doubleExtraLarge),
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
                ) {
                    FeedbackHeroCard()
                    FeedbackMessageSection(
                        feedbackText = feedbackText,
                        onFeedbackTextChange = { feedbackText = it }
                    )
                    FeedbackLogArchiveSection(
                        archive = preparedLogArchive,
                        statusText = logArchiveStatus,
                        isExtracting = isExtractingLogs,
                        onExtractLogs = {
                            scope.launch {
                                isExtractingLogs = true
                                try {
                                    val archive = viewModel.createFeedbackLogArchive(context)
                                    preparedLogArchive = archive
                                    logArchiveStatus = archive?.let { "${logArchiveReadyText}: ${it.name}" } ?: logArchiveEmptyText
                                } finally {
                                    isExtractingLogs = false
                                }
                            }
                        },
                        onShareLogs = {
                            preparedLogArchive
                                ?.let { viewModel.createFeedbackLogShareIntent(context, it) }
                                ?.let(context::startActivity)
                        }
                    )
                    FeedbackChannelsSection(
                        copied = copied,
                        wechatNumber = wechatNumber,
                        canSubmit = !isExtractingLogs,
                        onCopyWechat = copyWechat,
                        onOpenGithub = {
                            context.startActivity(viewModel.createGithubIntent(feedbackText, preparedLogArchive))
                        },
                        onOpenEmail = {
                            val intent = viewModel.createFeedbackEmailIntent(context, feedbackText, preparedLogArchive)
                            context.startActivity(Intent.createChooser(intent, selectEmailAppText))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackHeroCard() {
    FeedbackSurface {
        Column(
            modifier = Modifier.padding(PixGoSpacing.large),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
            ) {
                FeedbackIconBox(
                    icon = PixGoIcons.Info,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
                ) {
                    Text(
                        text = localizedText(
                            "把问题讲清楚，我们就能更快定位",
                            "A clear report helps us find the issue faster",
                            "内容が明確だと、原因をより早く特定できます"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "先按这三个步骤复刻问题：确认现象，记录环境，必要时附上日志。",
                            "Reproduce in 3 steps: what happened, environment, then logs if needed.",
                            "3つの手順で問題を再現します。現象を確認し、環境を記録して、必要に応じてログを添付します。"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.tiny)) {
                FeedbackPrepRow(
                    stepNumber = 1,
                    title = localizedText("复刻问题现象", "Reproduce the symptom", "現象を再現"),
                    description = localizedText(
                        "重新执行触发操作，记录闪退、连接失败、传输卡住或其他异常。",
                        "Repeat the action; note crashes, disconnects, stuck transfers, or other errors.",
                        "発生手順をもう一度行い、クラッシュ、接続失敗、転送停止、その他の異常を記録します。"
                    )
                )
                FeedbackPrepRow(
                    stepNumber = 2,
                    title = localizedText("记录发生环境", "Record the environment", "環境を記録"),
                    description = localizedText(
                        "记录手机型号、Android 版本、相机型号和当时使用的连接方式。",
                        "Record phone model, Android version, camera, and connection method.",
                        "端末機種、Android バージョン、カメラ機種、その時の接続方法を記録します。"
                    )
                )
                FeedbackPrepRow(
                    stepNumber = 3,
                    isLast = true,
                    title = localizedText("附上诊断日志", "Attach diagnostic logs", "診断ログを添付"),
                    description = localizedText(
                        "异常类问题建议先生成 ZIP，邮件会自动附加，GitHub 需手动上传。",
                        "For errors, generate a ZIP first. Email auto-attaches; GitHub needs manual upload.",
                        "エラーの場合は ZIP を生成してください。メールには自動添付され、GitHub では手動アップロードが必要です。"
                    )
                )
            }
        }
    }
}

@Composable
private fun FeedbackMessageSection(
    feedbackText: String,
    onFeedbackTextChange: (String) -> Unit
) {
    FeedbackSurface {
        Column(
            modifier = Modifier.padding(PixGoSpacing.large),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            SectionHeader(
                icon = PixGoIcons.Edit,
                title = localizedText("描述问题或建议", "Describe the issue or suggestion", "問題や提案を記入"),
                subtitle = localizedText(
                    "这段内容会自动带到 GitHub Issue 或邮件正文。",
                    "This text is added to the GitHub issue or email body.",
                    "この内容は GitHub Issue またはメール本文に自動で入ります。"
                )
            )
            OutlinedTextField(
                value = feedbackText,
                onValueChange = onFeedbackTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 138.dp),
                placeholder = {
                    Text(
                        localizedText(
                            "例如：使用 USB 连接 Sony A7C 后，点击开始传输会停在 0%。手机是 Pixel 8，Android 15。",
                            "Example: Sony A7C over USB, start transfer stays at 0%. Pixel 8, Android 15.",
                            "例：Sony A7C を USB 接続後、転送開始を押すと 0% のまま止まります。端末は Pixel 8、Android 15 です。"
                        )
                    )
                },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp)
            )
            Text(
                text = if (feedbackText.isBlank()) {
                    localizedText(
                        "选填。留空时会使用默认反馈模板。",
                        "Optional. A default template is used if empty.",
                        "任意です。空欄の場合は既定のテンプレートを使用します。"
                    )
                } else {
                    localizedText(
                        "已填写 ${feedbackText.length} 个字符",
                        "${feedbackText.length} characters written",
                        "${feedbackText.length} 文字入力済み"
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun FeedbackLogArchiveSection(
    archive: File?,
    statusText: String?,
    isExtracting: Boolean,
    onExtractLogs: () -> Unit,
    onShareLogs: () -> Unit
) {
    FeedbackSurface(
        modifier = Modifier.testTag(PixGoTestTags.FEEDBACK_LOG_ARCHIVE)
    ) {
        Column(
            modifier = Modifier.padding(PixGoSpacing.large),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            SectionHeader(
                icon = PixGoIcons.Compress,
                title = localizedText("诊断日志 ZIP（可选）", "Diagnostic log ZIP (optional)", "診断ログZIP（任意）"),
                subtitle = localizedText(
                    "用于排查闪退、连接失败和传输异常。",
                    "Useful for crashes, disconnects, and transfer errors.",
                    "クラッシュ、接続失敗、転送エラーの調査に役立ちます。"
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                    .padding(PixGoSpacing.mediumLarge),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
            ) {
                CompactInfoLine(
                    text = localizedText(
                        "包含 PixGo 运行日志和 feedback-meta.txt。",
                        "Includes PixGo runtime logs and feedback-meta.txt.",
                        "PixGo の実行ログと feedback-meta.txt を含みます。"
                    )
                )
                CompactInfoLine(
                    text = localizedText(
                        "不会打包照片或视频原文件；日志中可能包含文件名和连接状态。",
                        "Does not package photos/videos. Logs may include names and connection status.",
                        "写真や動画の原本は含みません。ログにはファイル名や接続状態が含まれる場合があります。"
                    )
                )
            }

            if (!statusText.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (archive != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .padding(horizontal = PixGoSpacing.mediumLarge, vertical = PixGoSpacing.smallMedium)
                        .testTag(PixGoTestTags.FEEDBACK_LOG_ARCHIVE_STATUS),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (archive != null) PixGoIcons.CheckCircle else PixGoIcons.Info,
                        contentDescription = null,
                        tint = if (archive != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.small))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (archive != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HapticFilledTonalButton(
                onClick = onExtractLogs,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(PixGoTestTags.FEEDBACK_EXTRACT_LOGS),
                enabled = !isExtracting,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    PixGoIcons.Compress,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
                Text(
                    text = if (isExtracting) {
                        localizedText("正在提取日志", "Exporting logs", "ログを抽出中")
                    } else {
                        localizedText("提取日志 ZIP", "Export log ZIP", "ログZIPを抽出")
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (archive != null) {
                HapticOutlinedButton(
                    onClick = onShareLogs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .testTag(PixGoTestTags.FEEDBACK_SHARE_LOGS),
                    shape = RoundedCornerShape(14.dp),
                    lifted = false,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        PixGoIcons.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                    Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
                    Text(
                        text = localizedText("分享 / 保存 ZIP", "Share / save ZIP", "ZIPを共有 / 保存"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackChannelsSection(
    copied: Boolean,
    wechatNumber: String,
    canSubmit: Boolean,
    onCopyWechat: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenEmail: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
    ) {
        Text(
            text = localizedText("选择提交方式", "Choose a feedback channel", "送信方法を選択"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = localizedText(
                "公开跟进用 GitHub，不方便登录时用邮件，紧急阻塞再联系微信。",
                "GitHub for public tracking; email if login is hard; WeChat for urgent blocks.",
                "公開で追跡する場合は GitHub、ログインしづらい場合はメール、緊急時は WeChat を利用してください。"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ChannelRow(
            iconRes = R.drawable.feedback_github_issues,
            title = localizedText("GitHub Issues", "GitHub Issues", "GitHub Issues"),
            subtitle = localizedText(
                "适合公开跟进、补充截图或手动上传日志 ZIP，需要 GitHub 账号。",
                "Best for public follow-up and log ZIP upload. Needs a GitHub account.",
                "公開での追跡、スクリーンショット、ログ ZIP の手動アップロードに適しています。GitHub アカウントが必要です。"
            ),
            enabled = canSubmit,
            modifier = Modifier.testTag(PixGoTestTags.FEEDBACK_GITHUB),
            onClick = onOpenGithub
        )
        ChannelRow(
            iconRes = R.drawable.feedback_email,
            title = localizedText("邮件", "Email", "メール"),
            subtitle = localizedText(
                "适合私下说明情况；已生成的日志 ZIP 会自动附加到邮件。",
                "Best for private context. Log ZIP auto-attached.",
                "個別に状況を説明する場合に適しています。生成済みのログ ZIP は自動添付されます。"
            ),
            enabled = canSubmit,
            modifier = Modifier.testTag(PixGoTestTags.FEEDBACK_EMAIL),
            onClick = onOpenEmail
        )
        WeChatContactRow(
            copied = copied,
            wechatNumber = wechatNumber,
            onCopyWechat = onCopyWechat
        )
    }
}

@Composable
private fun ChannelRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = PixGoSpacing.mediumLarge, vertical = PixGoSpacing.mediumLarge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            if (iconRes != null) {
                FeedbackImageIconBox(
                    iconRes = iconRes,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                )
            } else if (icon != null) {
                FeedbackIconBox(
                    icon = icon,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 0.82f else 0.45f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Image(
                painter = painterResource(id = R.drawable.feedback_click),
                contentDescription = null,
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
            )
        }
    }
}

@Composable
private fun FeedbackImageIconBox(
    @DrawableRes iconRes: Int,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(PixGoIconDefaults.roundedSafeContentSize(40.dp))
        )
    }
}

@Composable
private fun WeChatContactRow(
    copied: Boolean,
    wechatNumber: String,
    onCopyWechat: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = PixGoSpacing.mediumLarge, vertical = PixGoSpacing.mediumLarge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            FeedbackImageIconBox(
                iconRes = R.drawable.feedback_wechat,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
            ) {
                Text(
                    text = localizedText("紧急问题：开发者微信", "Urgent issue: developer WeChat", "緊急: 開発者 WeChat"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SelectionContainer {
                    Text(
                        text = wechatNumber,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = if (copied) {
                        localizedText("已复制微信号", "WeChat number copied", "WeChat 番号をコピーしました")
                    } else {
                        localizedText(
                            "影响使用时可直接联系，添加时请注明原因。",
                            "Use for workflow blockers. Include the reason when adding contact.",
                            "利用に支障がある場合に使用してください。追加時に理由を記入してください。"
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HapticIconButton(
                onClick = onCopyWechat,
                modifier = Modifier.size(44.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.feedback_click),
                    contentDescription = localizedText("复制", "Copy", "コピー"),
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
    ) {
        FeedbackIconBox(
            icon = icon,
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
            contentColor = MaterialTheme.colorScheme.primary
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FeedbackPrepRow(
    stepNumber: Int,
    title: String,
    description: String,
    isLast: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PixGoSpacing.extraSmall),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
    ) {
        Column(
            modifier = Modifier.width(34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stepNumber.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .padding(top = PixGoSpacing.tiny)
                        .width(2.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 1.dp, bottom = if (isLast) 0.dp else PixGoSpacing.tiny),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.tiny)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactInfoLine(
    text: String
) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun FeedbackIconBox(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    )
    {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(PixGoIconDefaults.roundedSafeContentSize(40.dp))
        )
    }
}

@Composable
private fun FeedbackSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        content = content
    )
}
