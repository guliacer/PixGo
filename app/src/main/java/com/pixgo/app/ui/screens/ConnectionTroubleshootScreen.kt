package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.pixgo.app.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.TroubleshootResult
import com.pixgo.app.core.connection.TroubleshootStep
import com.pixgo.app.core.connection.TroubleshootStepStatus
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.ConnectionTroubleshootViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionTroubleshootScreen(
    initialResult: TroubleshootResult,
    viewModel: ConnectionTroubleshootViewModel,
    onBackClick: () -> Unit,
    onViewLogsClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val result = uiState.result ?: initialResult
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    BackHandler(onBack = onBackClick)

    LaunchedEffect(initialResult) {
        viewModel.setInitialResult(initialResult)
    }

    val isBusy = uiState.isDiagnosing || uiState.isRetrying || uiState.isAutoFixing

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("连接排查", "Connection Troubleshooting", "接続トラブルシューティング")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = adaptiveLayout.pagePadding)
                .testTag(PixGoTestTags.TROUBLESHOOT_ROOT),
            contentPadding = PaddingValues(
                top = PixGoSpacing.medium,
                bottom = PixGoSpacing.doubleExtraLarge
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            item {
                TroubleshootDetailsCard(
                    result = result,
                    useStackedFacts = adaptiveLayout.isNarrowCompact,
                    modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth)
                )
            }

            item {
                TroubleshootBottomActions(
                    autoFixAvailable = result.autoFixAvailable,
                    isBusy = isBusy,
                    isAutoFixing = uiState.isAutoFixing,
                    isDiagnosing = uiState.isDiagnosing,
                    isRetrying = uiState.isRetrying,
                    useStackedLayout = adaptiveLayout.isCompact,
                    modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
                    onAutoFix = viewModel::autoFix,
                    onViewLogsClick = onViewLogsClick,
                    onRediagnose = viewModel::rediagnose,
                    onRetry = viewModel::retryConnection
                )
            }

            uiState.statusMessage?.let { message ->
                item {
                    TroubleshootStatusMessageCard(
                        message = message,
                        issueResolved = result.issueResolved,
                        modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
                    )
                }
            }
        }
    }
}

@Composable
private fun TroubleshootDetailsCard(
    result: TroubleshootResult,
    useStackedFacts: Boolean,
    modifier: Modifier = Modifier
) {
    val actionSteps = result.steps
        .filter { it.status == TroubleshootStepStatus.ACTION_REQUIRED }
        .ifEmpty { result.steps }
        .take(3)
    val contextRows = troubleshootContextRows(result)

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(if (useStackedFacts) 14.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)
        ) {
            TroubleshootHeader(result = result, useStackedFacts = useStackedFacts)

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (actionSteps.isNotEmpty()) {
                TroubleshootSectionTitle(localizedText("建议：", "Suggestions:", "提案："))
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)) {
                    actionSteps.forEachIndexed { index, step ->
                        TroubleshootStepRow(index = index, step = step)
                    }
                }
            }

            if (contextRows.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                    contextRows.forEach { (label, value) ->
                        ContextRow(label = label, value = value, stacked = useStackedFacts)
                    }
                }
            }

            if (result.usbTransportDetails.isNotEmpty()) {
                TroubleshootSectionTitle(localizedText("USB 诊断数据", "USB diagnostic data", "USB診断データ"))
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                    result.usbTransportDetails.forEach { detail ->
                        DiagnosticBullet(
                            text = detail,
                            icon = PixGoIcons.Info,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TroubleshootHeader(result: TroubleshootResult, useStackedFacts: Boolean) {
    val icon = when (result.connectionType) {
        ConnectionType.USB -> PixGoIcons.Usb
        ConnectionType.FTP -> PixGoIcons.Storage
        null -> PixGoIcons.Info
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(if (useStackedFacts) 28.dp else 32.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = localizedText("诊断结果", "Diagnosis", "診断結果"),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
                TroubleshootStatusPill(issueResolved = result.issueResolved)
            }
            Text(
                text = localizedText("来自最近一次连接失败", "From the latest failed attempt", "直近の接続失敗から生成"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TroubleshootStatusPill(issueResolved: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (issueResolved) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text = if (issueResolved) {
                localizedText("可重试", "Ready to retry", "再試行可能")
            } else {
                localizedText("待处理", "Needs action", "対応待ち")
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (issueResolved) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

@Composable
private fun troubleshootContextRows(result: TroubleshootResult): List<Pair<String, String>> {
    return buildList {
        val connectionType = connectionTypeText(result.connectionType)
        val recommendedMode = result.recommendedMode?.takeIf { it.isNotBlank() }
        val connectionValue = recommendedMode?.let { mode -> "$connectionType / $mode" } ?: connectionType

        add(localizedText("连接方式", "Connection type", "接続方式") to connectionValue)
        add(localizedText("品牌识别", "Detected brand", "検出ブランド") to result.brandType.name)
        result.cameraName?.takeIf { it.isNotBlank() }?.let { cameraName ->
            add(localizedText("相机", "Camera", "カメラ") to cameraName)
        }
        result.cameraAddress?.takeIf { it.isNotBlank() }?.let { cameraAddress ->
            add(localizedText("设备地址", "Device address", "デバイスアドレス") to cameraAddress)
        }
        result.vendorId?.let { vendorId ->
            add(localizedText("厂商 ID", "Vendor ID", "ベンダーID") to formatVendorId(vendorId))
        }
        result.failureReason?.takeIf { it.isNotBlank() }?.let { reason ->
            add(localizedText("失败原因", "Failure reason", "失敗原因") to reason)
        }
        result.throwableMessage?.takeIf { it.isNotBlank() }?.let { throwable ->
            add(localizedText("系统返回", "System detail", "システム詳細") to throwable)
        }
    }
}

@Composable
private fun connectionTypeText(type: ConnectionType?): String {
    return when (type) {
        ConnectionType.USB -> "USB"
        ConnectionType.FTP -> "FTP"
        null -> localizedText("未记录", "Not recorded", "記録なし")
    }
}

@Composable
private fun TroubleshootSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun DiagnosticBullet(
    text: String,
    icon: ImageVector,
    tint: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = tint
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TroubleshootStepRow(index: Int, step: TroubleshootStep) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
        verticalAlignment = Alignment.Top
    ) {
        StepStatusIcon(step.status)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Text(
                text = "${index + 1}. ${step.title}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = step.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            step.actionLabel?.takeIf { it.isNotBlank() }?.let { action ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = action,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun StepStatusIcon(status: TroubleshootStepStatus) {
    val (icon, tint) = when (status) {
        TroubleshootStepStatus.COMPLETED -> PixGoIcons.CheckCircle to MaterialTheme.colorScheme.primary
        TroubleshootStepStatus.ACTION_REQUIRED -> PixGoIcons.Warning to MaterialTheme.colorScheme.error
        TroubleshootStepStatus.INFO -> PixGoIcons.Info to MaterialTheme.colorScheme.primary
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = tint
    )
}

@Composable
private fun TroubleshootStatusMessageCard(
    message: String,
    issueResolved: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (issueResolved) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (issueResolved) PixGoIcons.CheckCircle else PixGoIcons.Info,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (issueResolved) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
            )
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (issueResolved) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun TroubleshootBottomActions(
    autoFixAvailable: Boolean,
    isBusy: Boolean,
    isAutoFixing: Boolean,
    isDiagnosing: Boolean,
    isRetrying: Boolean,
    useStackedLayout: Boolean,
    modifier: Modifier = Modifier,
    onAutoFix: () -> Unit,
    onViewLogsClick: () -> Unit,
    onRediagnose: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.medium)
    ) {
        if (autoFixAvailable) {
            HapticButton(
                onClick = onAutoFix,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(PixGoTestTags.TROUBLESHOOT_AUTO_FIX)
            ) {
                if (isAutoFixing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    ActionButtonContent(PixGoIcons.Settings, localizedText("自动修复", "Auto repair", "自動修復"))
                }
            }
        }

        if (useStackedLayout) {
            Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)) {
                HapticFilledTonalButton(
                    onClick = onViewLogsClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_VIEW_LOGS)
                ) {
                    ActionButtonContent(PixGoIcons.List, localizedText("查看日志", "View logs", "ログを表示"))
                }
                HapticOutlinedButton(
                    onClick = onRediagnose,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_REDIAGNOSE)
                ) {
                    if (isDiagnosing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        ActionButtonContent(PixGoIcons.Refresh, localizedText("重新诊断", "Run diagnosis", "再診断"))
                    }
                }
                HapticButton(
                    onClick = onRetry,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_RETRY)
                ) {
                    if (isRetrying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        ActionButtonContent(PixGoIcons.Sync, localizedText("重试连接", "Retry connect", "再接続"))
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
            ) {
                HapticFilledTonalButton(
                    onClick = onViewLogsClick,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_VIEW_LOGS)
                ) {
                    ActionButtonContent(PixGoIcons.List, localizedText("查看日志", "View logs", "ログを表示"))
                }
                HapticOutlinedButton(
                    onClick = onRediagnose,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_REDIAGNOSE)
                ) {
                    if (isDiagnosing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        ActionButtonContent(PixGoIcons.Refresh, localizedText("重新诊断", "Run diagnosis", "再診断"))
                    }
                }
                HapticButton(
                    onClick = onRetry,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(PixGoTestTags.TROUBLESHOOT_RETRY)
                ) {
                    if (isRetrying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        ActionButtonContent(PixGoIcons.Sync, localizedText("重试连接", "Retry connect", "再接続"))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionButtonContent(icon: ImageVector, label: String) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
    )
    Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
    Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun ContextRow(label: String, value: String, stacked: Boolean) {
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                modifier = Modifier.width(104.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatVendorId(vendorId: Int): String {
    return "0x${vendorId.toString(16).uppercase().padStart(4, '0')} ($vendorId)"
}
