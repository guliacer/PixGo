package com.pixgo.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.pixgo.app.R
import com.pixgo.app.core.connection.BrandType
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.TroubleshootResult
import com.pixgo.app.core.connection.TroubleshootStepStatus
import com.pixgo.app.ui.components.*
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.ConnectionTroubleshootViewModel

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun ConnectionTroubleshootScreen(
    initialResult: TroubleshootResult,
    viewModel: ConnectionTroubleshootViewModel,
    onBackClick: () -> Unit,
    onViewLogsClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val result = uiState.result ?: initialResult
    val layout = rememberPixGoAdaptiveLayout()
    val busy = uiState.isDiagnosing || uiState.isRetrying || uiState.isAutoFixing
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    val noUsbDevice = result.connectionType == ConnectionType.USB && result.cameraAddress.isNullOrBlank() && result.vendorId == null
    BackHandler(onBack = onBackClick)
    LaunchedEffect(initialResult) { viewModel.setInitialResult(initialResult) }

    PixGoScaffold(
        modifier = Modifier.testTag(PixGoTestTags.TROUBLESHOOT_ROOT).semantics { testTagsAsResourceId = true },
        topBar = {
            PixGoTopAppBar(title = { Text(stringResource(R.string.connection_help_title)) }, navigationIcon = {
                HapticIconButton(onClick = onBackClick) { Icon(PixGoIcons.Back, stringResource(R.string.ai_back)) }
            })
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = layout.pagePadding, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.pixgoContentWidth(720.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(viewModel::rediagnose, enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag(PixGoTestTags.TROUBLESHOOT_REDIAGNOSE)) {
                            Text(stringResource(R.string.connection_help_recheck))
                        }
                        HapticButton(viewModel::retryConnection, enabled = !busy,
                            modifier = Modifier.weight(1.7f).heightIn(min = 52.dp).testTag(PixGoTestTags.TROUBLESHOOT_RETRY)) {
                            if (uiState.isRetrying) CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            else Icon(PixGoIcons.Refresh, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.connection_help_retry))
                        }
                    }
                }
            }
        }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 720.dp
            val overview: @Composable () -> Unit = {
                ConnectionProblemSummary(result, noUsbDevice)
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(if (uiState.isRetrying) R.string.connection_help_connecting else R.string.connection_help_checking),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else uiState.statusMessage?.takeIf { it.isNotBlank() && it != result.failureReason && !result.issueResolved }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ConnectionNextSteps(result, noUsbDevice)
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = layout.pagePadding),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (wide) item {
                    Row(Modifier.pixgoContentWidth(1100.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(20.dp)) { overview() }
                        Column(Modifier.weight(1f)) {
                            ConnectionDiagnosticDetails(result, true, busy, uiState.isAutoFixing, {}, viewModel::autoFix, onViewLogsClick, collapsible = false)
                        }
                    }
                } else {
                    item { Column(Modifier.pixgoContentWidth(640.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) { overview() } }
                    item {
                        Column(Modifier.pixgoContentWidth(640.dp)) {
                            ConnectionDiagnosticDetails(result, detailsExpanded, busy, uiState.isAutoFixing,
                                { detailsExpanded = !detailsExpanded }, viewModel::autoFix, onViewLogsClick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionProblemSummary(result: TroubleshootResult, noUsbDevice: Boolean) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(if (result.issueResolved) PixGoIcons.CheckCircle else if (result.connectionType == ConnectionType.USB) PixGoIcons.Usb else PixGoIcons.Storage,
                    null, Modifier.padding(12.dp).size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(when { result.issueResolved -> R.string.connection_help_ready; noUsbDevice -> R.string.connection_help_no_camera; else -> R.string.connection_help_failed }),
                    style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(if (result.issueResolved) stringResource(R.string.connection_help_ready_hint)
                    else if (noUsbDevice) stringResource(R.string.connection_help_no_camera_hint)
                    else result.failureReason?.takeIf(String::isNotBlank) ?: stringResource(R.string.connection_help_failed_hint),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ConnectionNextSteps(result: TroubleshootResult, noUsbDevice: Boolean) {
    if (result.issueResolved) return
    val steps = if (noUsbDevice) listOf(stringResource(R.string.connection_help_cable),
        stringResource(R.string.connection_help_mode, result.recommendedMode?.takeIf(String::isNotBlank) ?: "MTP / PTP"))
    else result.steps.filter { it.status == TroubleshootStepStatus.ACTION_REQUIRED }.map { it.description.trim() }
        .filter(String::isNotBlank).distinct().take(3)
    if (steps.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.connection_help_next), style = MaterialTheme.typography.titleSmall)
        steps.forEachIndexed { index, text ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(text, Modifier.weight(1f).padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ConnectionDiagnosticDetails(result: TroubleshootResult, expanded: Boolean, busy: Boolean, fixing: Boolean,
    toggle: () -> Unit, autoFix: () -> Unit, logs: () -> Unit, collapsible: Boolean = true) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        if (!collapsible) Text(stringResource(R.string.connection_help_details), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleSmall)
        else TextButton(toggle, Modifier.fillMaxWidth().testTag(PixGoTestTags.TROUBLESHOOT_DETAILS)) {
            Text(stringResource(if (expanded) R.string.connection_help_hide_details else R.string.connection_help_details), Modifier.weight(1f))
            Icon(PixGoIcons.ExpandMore, null, Modifier.size(18.dp).rotate(if (expanded) 180f else 0f))
        }
        if (expanded) Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (result.connectionType != null) DiagnosticFact(stringResource(R.string.connection_help_type), if (result.connectionType == ConnectionType.USB) "USB" else "FTP")
                if (result.brandType != BrandType.OTHER) DiagnosticFact(stringResource(R.string.connection_help_brand), result.brandType.name)
                result.cameraName?.takeIf { it.isNotBlank() && (!result.cameraAddress.isNullOrBlank() || result.brandType != BrandType.OTHER) }?.let {
                    DiagnosticFact(stringResource(R.string.connection_help_camera), it)
                }
                result.recommendedMode?.takeIf(String::isNotBlank)?.let { DiagnosticFact(stringResource(R.string.connection_help_mode_label), it) }
                result.cameraAddress?.takeIf(String::isNotBlank)?.let { DiagnosticFact(stringResource(R.string.connection_help_address), it) }
                result.vendorId?.let { DiagnosticFact(stringResource(R.string.connection_help_vendor), "0x" + it.toString(16).uppercase().padStart(4, '0')) }
                result.throwableMessage?.takeIf { it.isNotBlank() && it != result.failureReason }?.let {
                    DiagnosticFact(stringResource(R.string.connection_help_system), it)
                }
                result.usbTransportDetails.distinct().forEach { Text(it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(logs, Modifier.testTag(PixGoTestTags.TROUBLESHOOT_VIEW_LOGS)) {
                        Icon(PixGoIcons.List, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.connection_help_logs))
                    }
                    if (result.autoFixAvailable && !result.issueResolved) TextButton(autoFix, enabled = !busy,
                        modifier = Modifier.testTag(PixGoTestTags.TROUBLESHOOT_AUTO_FIX)) {
                        if (fixing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.connection_help_autofix))
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticFact(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
