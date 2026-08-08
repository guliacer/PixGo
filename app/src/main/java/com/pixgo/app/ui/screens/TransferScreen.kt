@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.file.StorageWarningLevel
import com.pixgo.app.core.transfer.QueuedTransferTask
import com.pixgo.app.core.transfer.TransferStatus
import com.pixgo.app.core.transfer.TransferUiState
import com.pixgo.app.core.transfer.TransferVerificationStatus
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.HapticFilledTonalButton
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.StatCard
import com.pixgo.app.ui.components.AnimatedEmptyState
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.components.PixGoInlineSpinner
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.viewmodel.TransferViewModel
import kotlin.math.sin

@Composable
fun TransferScreen(
    viewModel: TransferViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val queueState by viewModel.queueState.collectAsState()
    val activeTask by viewModel.activeTask.collectAsState()
    val viewModelStorageInfo by viewModel.storageInfo.collectAsState()
    val storageInfo = uiState.storageInfo ?: viewModelStorageInfo
    val hasTransferContent = shouldShowTransferContent(
        uiState = uiState,
        queueState = queueState,
        activeTask = activeTask
    )
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val transferProgressSize = when {
        adaptiveLayout.isShortScreen -> 132.dp
        adaptiveLayout.isCompact -> 168.dp
        else -> 200.dp
    }
    val transferTopSpacing = if (adaptiveLayout.isShortScreen) {
        PixGoSpacing.smallMedium
    } else {
        PixGoSpacing.large
    }
    val transferCardPadding = if (adaptiveLayout.isShortScreen) 12.dp else 16.dp

    BackHandler(onBack = onBackClick)

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("传输", "Transfer", "転送")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(
                            PixGoIcons.Back,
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
                .padding(horizontal = adaptiveLayout.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(transferTopSpacing))

            if (storageInfo != null && storageInfo.warningLevel != StorageWarningLevel.OK) {
                StorageWarningBanner(storageInfo)
                Spacer(modifier = Modifier.height(PixGoSpacing.medium))
            }

            if (hasTransferContent) {
                WaterDropProgressIndicator(
                    progress = uiState.progress / 100f,
                    completedFiles = uiState.completedFiles,
                    totalFiles = uiState.totalFiles,
                    isPaused = uiState.status is TransferStatus.Paused,
                    modifier = Modifier.size(transferProgressSize)
                )

                Spacer(
                    modifier = Modifier.height(
                        if (adaptiveLayout.isShortScreen) PixGoSpacing.medium else PixGoSpacing.extraLarge
                    )
                )

                Card(
                    modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier.padding(transferCardPadding),
                        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
                    ) {
                        if (uiState.currentFile.isNotEmpty()) {
                            Column {
                                Text(
                                    text = localizedText("当前文件", "Current file", "現在のファイル"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(PixGoSpacing.small))
                                Text(uiState.currentFile, style = MaterialTheme.typography.titleSmall)
                            }
                        }

                        (uiState.status as? TransferStatus.Failed)?.error?.takeIf { it.isNotBlank() }?.let { error ->
                            Column {
                                Text(
                                    text = localizedText("失败原因", "Failure reason", "失敗原因"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(PixGoSpacing.small))
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (uiState.isEncrypted) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = PixGoIcons.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(PixGoSpacing.small))
                                Text(
                                    text = localizedText("已启用加密传输", "Encrypted transfer enabled", "暗号化転送が有効です"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        VerificationStatusRow(uiState.verificationStatus)

                        if (storageInfo != null) {
                            StorageInfoRow(storageInfo)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatCard(
                                icon = PixGoIcons.Speed,
                                label = localizedText("速度", "Speed", "速度"),
                                value = uiState.speed
                            )
                            StatCard(
                                icon = PixGoIcons.Schedule,
                                label = "ETA",
                                value = uiState.remainingTime
                            )
                        }

                        TransferStatusNote(status = uiState.status)
                    }
                }

                if (uiState.status is TransferStatus.Completed) {
                    Spacer(modifier = Modifier.height(PixGoSpacing.medium))
                    TransferSummaryCard(uiState)
                }
            } else {
                EmptyTransferState(modifier = Modifier.fillMaxWidth())
            }

            if (queueState.isNotEmpty() || activeTask != null) {
                Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
                Text(
                    text = localizedText("队列", "Queue", "キュー"),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth)
                )
                Spacer(modifier = Modifier.height(PixGoSpacing.medium))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
                ) {
                    activeTask?.let { task ->
                        item {
                            QueueItem(
                                task = task,
                                isActive = true,
                                onMoveUp = {},
                                onMoveDown = {},
                                onRemove = {}
                            )
                        }
                    }

                    items(queueState, key = { it.id }) { task ->
                        QueueItem(
                            task = task,
                            isActive = false,
                            onMoveUp = { viewModel.moveTaskUp(task.id) },
                            onMoveDown = { viewModel.moveTaskDown(task.id) },
                            onRemove = { viewModel.removeTask(task.id) }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            TransferBottomActions(
                status = uiState.status,
                onPause = viewModel::pauseTransfer,
                onResume = viewModel::resumeTransfer,
                onRetry = viewModel::retryTransfer,
                onBackClick = onBackClick,
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun TransferBottomActions(
    status: TransferStatus,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val hasStatusAction = status is TransferStatus.InProgress ||
        status is TransferStatus.Paused ||
        status is TransferStatus.Completed ||
        status is TransferStatus.Failed
    val showBackAction = status !is TransferStatus.Completed

    @Composable
    fun StatusActionButton(buttonModifier: Modifier) {
        when (status) {
            is TransferStatus.InProgress -> {
                HapticOutlinedButton(
                    onClick = onPause,
                    modifier = buttonModifier,
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(PixGoIcons.Pause, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(localizedText("暂停", "Pause", "一時停止"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            is TransferStatus.Paused -> {
                HapticFilledTonalButton(
                    onClick = onResume,
                    modifier = buttonModifier,
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(PixGoIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(localizedText("继续", "Resume", "再開"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            is TransferStatus.Completed -> {
                HapticButton(
                    onClick = onBackClick,
                    modifier = buttonModifier,
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(PixGoIcons.CheckCircle, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(localizedText("完成", "Done", "完了"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            is TransferStatus.Failed -> {
                HapticOutlinedButton(
                    onClick = onRetry,
                    modifier = buttonModifier,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(PixGoIcons.Refresh, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                    Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                    Text(localizedText("重试", "Retry", "リトライ"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            else -> Unit
        }
    }

    @Composable
    fun BackActionButton(buttonModifier: Modifier) {
        HapticOutlinedButton(
            onClick = onBackClick,
            modifier = buttonModifier,
            shape = MaterialTheme.shapes.large
        ) {
            Icon(PixGoIcons.Close, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
            Spacer(modifier = Modifier.width(PixGoSpacing.medium))
            Text(localizedText("返回", "Back", "戻る"), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (adaptiveLayout.isNarrowCompact) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
        ) {
            if (hasStatusAction) {
                StatusActionButton(Modifier.fillMaxWidth().height(48.dp))
            }
            if (showBackAction) {
                BackActionButton(Modifier.fillMaxWidth().height(48.dp))
            }
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
        ) {
            if (hasStatusAction) {
                StatusActionButton(Modifier.weight(1f).height(48.dp))
            }
            if (showBackAction) {
                BackActionButton(Modifier.weight(1f).height(48.dp))
            }
        }
    }
}

@Composable
internal fun WaterDropProgressIndicator(
    progress: Float,
    completedFiles: Int,
    totalFiles: Int,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
    isIndeterminate: Boolean = false
) {
    val safeTotal = totalFiles.takeIf { it > 0 }
    val colorSeed = remember(totalFiles, safeTotal == null) { System.currentTimeMillis() }
    val segmentState = remember(completedFiles, safeTotal) {
        ftpWaterSegmentState(completedFiles, safeTotal)
    }
    val segmentFillColor = remember(segmentState.segmentIndex, colorSeed) {
        ftpWaterSegmentColor(segmentState.segmentIndex, colorSeed)
    }
    val targetFill = if (isIndeterminate || safeTotal == null) {
        progress.coerceIn(0f, 1f)
    } else {
        segmentState.progress
    }
    val animatedProgress by key(segmentState.segmentIndex, safeTotal) {
        animateFloatAsState(
            targetValue = targetFill,
            animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing),
            label = "transferWaterFill"
        )
    }
    val infiniteTransition = rememberInfiniteTransition(label = "transferWaterDrop")
    val dropPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1180,
                easing = CubicBezierEasing(0.22f, 0.0f, 0.28f, 1.0f)
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "transferDropPhase"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "transferWavePhase"
    )

    CircularWaterDropCanvas(
        fillProgress = animatedProgress,
        dropPhase = dropPhase,
        wavePhase = wavePhase,
        fillColor = if (isPaused) PixGoTheme.extendedColors.warning else segmentFillColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        borderColor = if (isPaused) PixGoTheme.extendedColors.warning else MaterialTheme.colorScheme.outlineVariant,
        modifier = modifier
    )
}
@Composable
private fun VerificationStatusRow(verificationStatus: TransferVerificationStatus) {
    val extendedColors = PixGoTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (verificationStatus) {
            is TransferVerificationStatus.Verified -> {
                Icon(
                    imageVector = PixGoIcons.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                    tint = extendedColors.success
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.small))
                Text(
                    text = localizedText("完整性校验通过", "Integrity verified", "整合性検証済み"),
                    style = MaterialTheme.typography.labelSmall,
                    color = extendedColors.success,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            is TransferVerificationStatus.Verifying -> {
                PixGoInlineSpinner(size = 16.dp, strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(PixGoSpacing.small))
                Text(
                    text = localizedText("正在校验: ${verificationStatus.currentFile}", "Verifying: ${verificationStatus.currentFile}", "検証中: ${verificationStatus.currentFile}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            is TransferVerificationStatus.Failed -> {
                Icon(
                    imageVector = PixGoIcons.Close,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.small))
                Text(
                    text = localizedText("校验失败: ${verificationStatus.reason}", "Verification failed: ${verificationStatus.reason}", "検証失敗: ${verificationStatus.reason}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TransferVerificationStatus.NotVerified -> Unit
        }
    }
}

@Composable
private fun StorageInfoRow(storageInfo: com.pixgo.app.core.file.StorageInfo) {
    val extendedColors = PixGoTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconTint = when (storageInfo.warningLevel) {
            StorageWarningLevel.CRITICAL -> MaterialTheme.colorScheme.error
            StorageWarningLevel.LOW -> extendedColors.warning
            StorageWarningLevel.OK -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Icon(
            imageVector = PixGoIcons.Storage,
            contentDescription = null,
            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
            tint = iconTint
        )
        Spacer(modifier = Modifier.width(PixGoSpacing.small))
        Text(
            text = localizedText(
                "可用空间: ${StorageChecker.formatBytes(storageInfo.availableBytes)} / ${StorageChecker.formatBytes(storageInfo.totalBytes)}",
                "Available: ${StorageChecker.formatBytes(storageInfo.availableBytes)} / ${StorageChecker.formatBytes(storageInfo.totalBytes)}",
                "利用可能: ${StorageChecker.formatBytes(storageInfo.availableBytes)} / ${StorageChecker.formatBytes(storageInfo.totalBytes)}"
            ),
            style = MaterialTheme.typography.labelSmall,
            color = iconTint,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StorageWarningBanner(storageInfo: com.pixgo.app.core.file.StorageInfo) {
    val extendedColors = PixGoTheme.extendedColors
    val backgroundColor = when (storageInfo.warningLevel) {
        StorageWarningLevel.CRITICAL -> MaterialTheme.colorScheme.errorContainer
        StorageWarningLevel.LOW -> extendedColors.warningContainer
        StorageWarningLevel.OK -> return
    }
    val contentColor = when (storageInfo.warningLevel) {
        StorageWarningLevel.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
        StorageWarningLevel.LOW -> extendedColors.onWarningContainer
        StorageWarningLevel.OK -> return
    }
    Card(
        modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
        colors = CardDefaults.cardColors(containerColor = backgroundColor)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = PixGoIcons.Warning,
                contentDescription = null,
                modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                tint = contentColor
            )
            Spacer(modifier = Modifier.width(PixGoSpacing.medium))
            Text(
                text = localizedText(
                    "存储空间不足（可用 ${StorageChecker.formatBytes(storageInfo.availableBytes)}），传输可能中途失败",
                    "Low storage (${StorageChecker.formatBytes(storageInfo.availableBytes)} available), transfer may fail",
                    "ストレージ容量不足（利用可能: ${StorageChecker.formatBytes(storageInfo.availableBytes)}）、転送が途中で失敗する可能性があります"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor
            )
        }
    }
}

@Composable
private fun TransferSummaryCard(uiState: TransferUiState) {
    val extendedColors = PixGoTheme.extendedColors
    Card(
        modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
        colors = CardDefaults.cardColors(containerColor = extendedColors.successContainer)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
        ) {
            Text(
                text = localizedText("传输完成摘要", "Transfer Summary", "転送完了サマリー"),
                style = MaterialTheme.typography.titleSmall,
                color = extendedColors.onSuccessContainer
            )
            Text(
                text = localizedText(
                    "${uiState.completedFiles} 个文件，共 ${StorageChecker.formatBytes(uiState.transferredBytes)}",
                    "${uiState.completedFiles} files, ${StorageChecker.formatBytes(uiState.transferredBytes)} total",
                    "${uiState.completedFiles} 件のファイル、合計 ${StorageChecker.formatBytes(uiState.transferredBytes)}"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = extendedColors.success
            )
            if (uiState.speed.isNotBlank() && uiState.speed != "0 MB/s") {
                Text(
                    text = localizedText("平均速度: ${uiState.speed}", "Average speed: ${uiState.speed}", "平均速度: ${uiState.speed}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.success
                )
            }
            val verificationText = when (uiState.verificationStatus) {
                TransferVerificationStatus.Verified -> localizedText("完整性校验: 通过", "Integrity: Verified", "整合性検証: 合格")
                is TransferVerificationStatus.Failed -> localizedText("完整性校验: 失败", "Integrity: Failed", "整合性検証: 不合格")
                else -> localizedText("完整性校验: 未执行", "Integrity: Not verified", "整合性検証: 未実行")
            }
            Text(
                text = verificationText,
                style = MaterialTheme.typography.bodySmall,
                color = extendedColors.success
            )
        }
    }
}

@Composable
private fun EmptyTransferState(modifier: Modifier = Modifier) {
    AnimatedEmptyState(
        icon = PixGoIcons.Download,
        title = localizedText("暂无待传输任务", "No transfer queued", "転送待機タスクなし"),
        subtitle = localizedText(
            "请先在文件浏览器中选择文件，再进入传输页面。",
            "Select files in the browser before opening transfer.",
            "ファイルブラウザでファイルを選択してから、転送ページを開いてください。"
        ),
        modifier = modifier
    )
}

internal fun shouldShowTransferContent(
    uiState: TransferUiState,
    queueState: List<QueuedTransferTask>,
    activeTask: QueuedTransferTask?
): Boolean {
    return activeTask != null ||
        queueState.isNotEmpty() ||
        uiState.totalFiles > 0 ||
        uiState.completedFiles > 0 ||
        uiState.currentFile.isNotBlank() ||
        uiState.status !is TransferStatus.Pending
}

@Composable
private fun TransferStatusNote(status: TransferStatus) {
    val text = when (status) {
        is TransferStatus.Pending -> localizedText("等待队列启动。", "Waiting for the queue to start.", "キューの開始を待っています。")
        is TransferStatus.InProgress -> localizedText("传输正在进行中。", "Transfer is currently running.", "転送を実行中です。")
        is TransferStatus.Paused -> localizedText(
            "传输已暂停。点击继续按钮恢复传输。",
            "Transfer is paused. Tap Resume to continue.",
            "転送が一時停止中です。再開ボタンをタップして続行してください。"
        )
        is TransferStatus.Completed -> localizedText("传输已成功完成。", "Transfer finished successfully.", "転送が正常に完了しました。")
        is TransferStatus.Failed -> localizedText("传输因错误而中止。", "Transfer stopped because of an error.", "エラーにより転送が中断されました。")
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun QueueItem(
    task: QueuedTransferTask,
    isActive: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
text = if (isActive) {
                        localizedText("当前传输", "Active transfer", "転送中")
                    } else {
                        localizedText("排队任务", "Queued task", "キュー済みタスク")
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = localizedText(
                        "${task.files.size} 个文件 | ${task.priority.name}",
                        "${task.files.size} files | ${task.priority.name}",
                        "${task.files.size} 件のファイル | ${task.priority.name}"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = task.id,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isActive) {
                    LinearProgressIndicator(
                        progress = { task.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                }
            }

            if (!isActive) {
                HapticIconButton(onClick = onMoveUp) {
                    Icon(
                        PixGoIcons.ArrowUpward,
                        contentDescription = localizedText("上移", "Move up", "上に移動"),
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                }
                HapticIconButton(onClick = onMoveDown) {
                    Icon(
                        PixGoIcons.ArrowDownward,
                        contentDescription = localizedText("下移", "Move down", "下に移動"),
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                }
                HapticIconButton(onClick = onRemove) {
                    Icon(
                        PixGoIcons.Close,
                        contentDescription = localizedText("移除", "Remove", "削除"),
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                }
            }
        }
    }
}
