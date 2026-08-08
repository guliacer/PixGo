package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import com.pixgo.app.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.components.PixGoLoadingIndicator
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.LogViewerUiState
import com.pixgo.app.viewmodel.LogViewerViewModel
import com.pixgo.app.viewmodel.formatConnectionLogForDisplay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogViewerScreen(
    viewModel: LogViewerViewModel,
    onBackClick: () -> Unit,
    onFeedbackClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    BackHandler(onBack = onBackClick)

    LogViewerScreenContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onClearLogs = viewModel::clearLogs,
        onRefresh = viewModel::refresh,
        onShareLogs = {
            val intent = viewModel.createLogShareIntent(context)
            if (intent != null) {
                context.startActivity(intent)
            }
        },
        onFeedbackClick = onFeedbackClick
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogViewerScreenContent(
    uiState: LogViewerUiState,
    onBackClick: () -> Unit,
    onClearLogs: () -> Unit,
    onRefresh: () -> Unit,
    onShareLogs: () -> Unit = {},
    onFeedbackClick: () -> Unit = {}
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    BackHandler(onBack = onBackClick)

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("日志", "Logs", "ログ")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                },
                actions = {
                    HapticIconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag(PixGoTestTags.LOG_VIEWER_CLEAR)
                    ) {
                        Icon(PixGoIcons.Delete, contentDescription = localizedText("清空日志", "Clear logs", "ログをクリア"))
                    }
                    HapticIconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag(PixGoTestTags.LOG_VIEWER_REFRESH)
                    ) {
                        Icon(PixGoIcons.Refresh, contentDescription = localizedText("刷新日志", "Refresh logs", "ログを更新"))
                    }
                    HapticIconButton(
                        onClick = onFeedbackClick,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag(PixGoTestTags.LOG_VIEWER_FEEDBACK)
                    ) {
                        Icon(PixGoIcons.Feedback, contentDescription = localizedText("反馈", "Feedback", "フィードバック"))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(adaptiveLayout.pagePadding)
                .testTag(PixGoTestTags.LOG_VIEWER_ROOT),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = localizedText("诊断与日志", "Diagnostics and logs", "診断とログ"),
                modifier = Modifier.pixgoContentWidth(PixGoLayout.pageMaxWidth),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(PixGoSpacing.medium))
            Text(
                text = localizedText(
                    "使用这个页面查看结构化连接诊断和原始操作日志。",
                    "Inspect connection diagnostics and the raw log here.",
                    "この画面で構造化された接続診断と生の操作ログを確認できます。"
                ),
                modifier = Modifier.pixgoContentWidth(PixGoLayout.pageMaxWidth),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
            FlowRow(
                modifier = Modifier.pixgoContentWidth(PixGoLayout.pageMaxWidth),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PixGoSpacing.medium),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PixGoSpacing.medium)
            ) {
                AssistChip(
                    onClick = onRefresh,
                    label = {
                        Text(
                            localizedText(
                                    "连接日志 ${uiState.connectionLogs.size}",
                                    "Connection logs ${uiState.connectionLogs.size}",
                                    "接続ログ ${uiState.connectionLogs.size}"
                            )
                        )
                    }
                )
                AssistChip(
                    onClick = onShareLogs,
                    label = {
                        Text(
                            if (uiState.textLogs.isBlank()) {
                                localizedText("原始日志为空", "Raw log empty", "生ログは空です")
                            } else {
                                localizedText("原始日志已就绪", "Raw log ready", "生ログの準備完了")
                            }
                        )
                    }
                )
                if (uiState.isRefreshing) {
                    AssistChip(
                        onClick = {},
                        label = { Text(localizedText("刷新中", "Refreshing", "更新中")) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))

            Box(
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.galleryMaxWidth)
                    .weight(1f)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium
                    )
                    .padding(12.dp)
            ) {
                if (uiState.isRefreshing) {
                    PixGoLoadingIndicator()
                } else {
                    SelectionContainer {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Text(
                                    text = localizedText("结构化连接日志", "Structured connection log", "構造化接続ログ"),
                                    modifier = Modifier.testTag(PixGoTestTags.LOG_VIEWER_STRUCTURED),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                            }
                            if (uiState.connectionLogs.isEmpty()) {
                                item {
                                    Text(
                                        text = localizedText("暂无连接诊断数据。", "No connection diagnostics available yet.", "接続診断データはまだありません。"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                items(uiState.connectionLogs, key = { it.id }) { log ->
                                    Text(
                                        text = formatConnectionLogForDisplay(log),
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(PixGoSpacing.large))
                                }
                            }
                            item {
                                Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                                Text(
                                    text = localizedText("原始操作日志", "Raw operation log", "生の操作ログ"),
                                    modifier = Modifier.testTag(PixGoTestTags.LOG_VIEWER_RAW),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                            }
                            item {
                                if (uiState.textLogs.isNotBlank()) {
                                    Text(
                                        text = uiState.textLogs,
                                        style = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                } else {
                                    Text(
                                        text = localizedText("暂无原始日志。", "No raw logs available yet.", "生ログはまだありません。"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

