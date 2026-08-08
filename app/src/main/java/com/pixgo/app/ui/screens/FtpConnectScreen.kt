package com.pixgo.app.ui.screens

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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.ClipData
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.core.transfer.FtpNetworkInterfaceType
import com.pixgo.app.core.transfer.FtpPerformanceIssue
import com.pixgo.app.core.transfer.FtpSessionUiState
import com.pixgo.app.core.transfer.FtpTransferStatus
import com.pixgo.app.core.util.formatReadableSize
import com.pixgo.app.core.util.formatReadableSpeed
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.HapticIconButton
import kotlinx.coroutines.launch
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.localization.t
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.LocalPixGoExtendedColors
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.FtpConnectViewModel
import kotlin.math.abs
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FtpConnectScreen(
    savePath: String,
    viewModel: FtpConnectViewModel,
    onBackClick: () -> Unit,
    onPreviewOpen: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val thumbnailScale by viewModel.thumbnailScale.collectAsState()
    val imageRatings by viewModel.imageRatings.collectAsState()
    val receivedMedia by viewModel.receivedMedia.collectAsState()
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val ftpColors = LocalPixGoExtendedColors.current
    val focusManager = LocalFocusManager.current
    val backgroundInteractionSource = remember { MutableInteractionSource() }
    val serverAddress = if (uiState.phoneIp == FtpConnectViewModel.UNKNOWN_IP_ADDRESS) {
        t(AppStringKey.COMMON_UNKNOWN)
    } else {
        "${uiState.phoneIp}:${uiState.ftpPort}"
    }

    LaunchedEffect(savePath) {
        viewModel.syncSavePath(savePath)
    }

    BackHandler(onBack = onBackClick)

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(t(AppStringKey.FTP_RECEIVE_TITLE)) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = PixGoIcons.Back,
                            contentDescription = t(AppStringKey.COMMON_BACK),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    HapticIconButton(
                        onClick = { showClearConfirmDialog = true },
                        modifier = Modifier.testTag(PixGoTestTags.FTP_CLEAR_RECORDS)
                    ) {
                        Icon(
                            PixGoIcons.ClearRecords,
                            contentDescription = t(AppStringKey.FTP_CLEAR_RECORDS_TITLE),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(ftpColors.ftpPageBackground, ftpColors.ftpPageBackgroundEnd)
                    )
                )
                .clickable(
                    interactionSource = backgroundInteractionSource,
                    indication = null
                ) {
                    focusManager.clearFocus()
                    if (!uiState.isServerStarted) {
                        viewModel.saveCurrentConfiguration()
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = adaptiveLayout.pagePadding, vertical = PixGoSpacing.smallMedium)
                    .verticalScroll(rememberScrollState())
                    .testTag(PixGoTestTags.FTP_ROOT),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
            ) {
                if (uiState.phoneIp == FtpConnectViewModel.UNKNOWN_IP_ADDRESS) {
                    ErrorCard(t(AppStringKey.FTP_UNABLE_NETWORK_ADDRESS))
                }

                if (uiState.isServerStarted) {
                    RunningReceiverCard(
                        serverAddress = serverAddress,
                        username = uiState.username,
                        password = uiState.password,
                        passivePorts = uiState.passivePorts,
                        networkSummary = uiState.networkSummaryLabel(),
                        serverTuningSummary = uiState.serverTuningSummary(),
                        saveDirectoryPath = uiState.saveDirectoryPath,
                        receivedCount = receivedMedia.size,
                        onRefreshAddressClick = viewModel::refreshNetworkAddress,
                        onStopClick = { viewModel.stopReceiver() },
                        onResetCredentials = viewModel::resetCredentials
                    )
                } else {
                    SetupReceiverCard(
                        ftpPort = uiState.ftpPort,
                        serverAddress = serverAddress,
                        username = uiState.username,
                        password = uiState.password,
                        credentialsLoaded = uiState.credentialsLoaded,
                        passivePorts = uiState.passivePorts,
                        networkSummary = uiState.networkSummaryLabel(),
                        serverTuningSummary = uiState.serverTuningSummary(),
                        saveDirectoryPath = uiState.saveDirectoryPath,
                        configErrors = uiState.configErrors,
                        setupHint = t(AppStringKey.FTP_CONFIG_HINT),
                        onPortChange = viewModel::updatePort,
                        onUsernameChange = viewModel::updateUsername,
                        onPasswordChange = viewModel::updatePassword,
                        onRefreshAddressClick = viewModel::refreshNetworkAddress,
                        onSaveConfigClick = viewModel::saveCurrentConfiguration,
                        onStartClick = viewModel::startReceiver,
                        onResetCredentials = viewModel::resetCredentials
                    )
                }

                uiState.activeTransfer?.let { transfer ->
                    FtpTransferSummary(transfer = transfer)
                }
                uiState.serverError?.let { message -> ErrorCard(message) }
                uiState.importNotice
                    ?.takeIf { uiState.activeTransfer == null }
                    ?.let { message -> NoticeCard(message) }

                TransferMediaGallery(
                    files = receivedMedia,
                    viewMode = ViewMode.GRID,
                    sortBy = SortBy.TIME,
                    thumbnailBitmaps = viewModel.thumbnailBitmaps,
                    ratings = imageRatings,
                    thumbnailScale = thumbnailScale,
                    onViewModeChange = {},
                    onSortChange = {},
                    onThumbnailScaleChange = viewModel::updateThumbnailScale,
                    onRequestThumbnail = viewModel::requestThumbnail,
                    onOpen = { file ->
                        viewModel.preparePreview(file.path)?.let(onPreviewOpen)
                    },
                    modifier = Modifier
                        .pixgoContentWidth(PixGoLayout.cardMaxWidth),
                    allowViewModeChange = false,
                    allowSortChange = false,
                    allowSelection = false,
                    useInternalScrolling = false,
                    allowedViewModes = setOf(ViewMode.GRID),
                    allowedSortOptions = setOf(SortBy.TIME),
                    layoutSpec = FtpTransferGalleryLayoutSpec,
                    emptyText = t(AppStringKey.FTP_NO_RECEIVED_IMAGES)
                )
            }
        }
    }

    if (showClearConfirmDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(t(AppStringKey.FTP_CLEAR_RECORDS_TITLE)) },
            text = { Text(t(AppStringKey.FTP_CLEAR_RECORDS_BODY)) },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = t(AppStringKey.COMMON_CLEAR),
                    onClick = {
                        showClearConfirmDialog = false
                        viewModel.clearTransferRecords()
                    }
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = t(AppStringKey.COMMON_CANCEL),
                    onClick = { showClearConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
internal fun RunningReceiverCard(
    serverAddress: String,
    username: String,
    password: String,
    passivePorts: String,
    networkSummary: String,
    serverTuningSummary: String,
    saveDirectoryPath: String,
    receivedCount: Int,
    onRefreshAddressClick: () -> Unit,
    onStopClick: () -> Unit,
    onResetCredentials: () -> Unit
) {
    var cardExpanded by remember { mutableStateOf(true) }
    var detailExpanded by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val ftpColors = LocalPixGoExtendedColors.current

    Card(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.FTP_RUNNING_CARD),
        colors = CardDefaults.cardColors(
            containerColor = ftpColors.ftpCardContainer
        ),
        border = BorderStroke(1.dp, ftpColors.ftpAccent.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
        ) {
            ExpandableCardHeader(
                title = t(AppStringKey.FTP_RECEIVE_TITLE),
                subtitle = "${localizedText("运行中", "Running", "稼働中")} · ${t(AppStringKey.FTP_RECEIVED)} $receivedCount",
                expanded = cardExpanded,
                onToggle = { cardExpanded = !cardExpanded },
                modifier = Modifier.testTag(PixGoTestTags.FTP_RUNNING_TOGGLE)
            )
            if (cardExpanded) {
                EffectiveConfigStrip(
                    serverAddress = serverAddress,
                    saveDirectoryPath = saveDirectoryPath,
                    running = true,
                    detailExpanded = detailExpanded,
                    onRefreshAddressClick = onRefreshAddressClick,
                    onDetailToggle = { detailExpanded = !detailExpanded }
                )
            }
            if (cardExpanded && detailExpanded) {
                MetaInfoLine(t(AppStringKey.FTP_RECEIVED), receivedCount.toString())
                MetaInfoLine(t(AppStringKey.FTP_USER), username)
                MetaInfoLine(t(AppStringKey.FTP_PASSWORD), password)
                MetaInfoLine(t(AppStringKey.FTP_NETWORK), networkSummary)
                MetaInfoLine(t(AppStringKey.FTP_MODE), localizedText("被动模式", "Passive", "パッシブ"))
                MetaInfoLine(t(AppStringKey.FTP_DATA_PORTS), passivePorts)
                MetaInfoLine(t(AppStringKey.FTP_CONCURRENCY), serverTuningSummary)
                MetaInfoLine(t(AppStringKey.FTP_SAVE_FOLDER), saveDirectoryPath)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    HapticOutlinedButton(
                        onClick = {
                            val credentials = "Server: $serverAddress\nUser: $username\nPassword: $password"
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("FTP Credentials", credentials)))
                            }
                        },
                        modifier = Modifier
                            .width(112.dp)
                            .height(40.dp)
                            .testTag(PixGoTestTags.FTP_COPY),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        lifted = false
                    ) {
                        Icon(
                            PixGoIcons.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(t(AppStringKey.COMMON_COPY), modifier = Modifier.padding(start = 6.dp))
                    }
                    HapticOutlinedButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier
                            .width(112.dp)
                            .height(40.dp)
                            .testTag(PixGoTestTags.FTP_RESET),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        lifted = false
                    ) {
                        Icon(
                            PixGoIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(t(AppStringKey.COMMON_RESET), modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            if (cardExpanded) {
                HapticButton(
                    onClick = onStopClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag(PixGoTestTags.FTP_STOP),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        PixGoIcons.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onError
                    )
                    Text(t(AppStringKey.FTP_STOP), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }

    if (showResetDialog) {
        ResetCredentialsDialog(
            onDismiss = { showResetDialog = false },
            onResetCredentials = onResetCredentials,
            restartRequired = true
        )
    }
}

@Composable
internal fun SetupReceiverCard(
    ftpPort: String,
    serverAddress: String,
    username: String,
    password: String,
    credentialsLoaded: Boolean,
    passivePorts: String,
    networkSummary: String,
    serverTuningSummary: String,
    saveDirectoryPath: String,
    configErrors: List<String> = emptyList(),
    setupHint: String,
    onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRefreshAddressClick: () -> Unit,
    onSaveConfigClick: () -> Unit,
    onStartClick: () -> Unit,
    onResetCredentials: () -> Unit
) {
    var cardExpanded by remember { mutableStateOf(false) }
    var detailExpanded by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val ftpColors = LocalPixGoExtendedColors.current
    val focusManager = LocalFocusManager.current
    val portNumber = ftpPort.toIntOrNull()
    val canStart = credentialsLoaded &&
        username.isNotBlank() &&
        portNumber != null &&
        portNumber in 1..65535 &&
        saveDirectoryPath.isNotBlank()
    val commitConfiguration = {
        focusManager.clearFocus()
        onSaveConfigClick()
    }

    Column(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.FTP_SETUP_CARD),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = ftpColors.ftpCardContainer
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
            ) {
                ExpandableCardHeader(
                    title = localizedText("连接配置", "Connection setup", "接続設定"),
                    subtitle = if (cardExpanded) {
                        localizedText("点其它区域自动保存", "Tap elsewhere to save", "他の場所をタップして保存")
                    } else {
                        "$username · ${passwordStrengthLabel(password)} · $ftpPort"
                    },
                    expanded = cardExpanded,
                    onToggle = {
                        if (cardExpanded) {
                            commitConfiguration()
                        }
                        cardExpanded = !cardExpanded
                    },
                    modifier = Modifier.testTag(PixGoTestTags.FTP_SETUP_TOGGLE)
                )
                if (cardExpanded) {
                    Text(
                        text = setupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    ConnectionConfigFields(
                        ftpPort = ftpPort,
                        username = username,
                        password = password,
                        onPortChange = onPortChange,
                        onUsernameChange = onUsernameChange,
                        onPasswordChange = onPasswordChange,
                        onCommit = onSaveConfigClick
                    )
                    configErrors.forEach { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        EffectiveConfigStrip(
            serverAddress = serverAddress,
            saveDirectoryPath = saveDirectoryPath,
            running = false,
            detailExpanded = detailExpanded,
            onRefreshAddressClick = {
                commitConfiguration()
                onRefreshAddressClick()
            },
            onDetailToggle = {
                commitConfiguration()
                detailExpanded = !detailExpanded
            },
            modifier = Modifier.testTag(PixGoTestTags.FTP_CONFIG_PREVIEW)
        )
        if (detailExpanded) {
            MetaInfoLine(t(AppStringKey.FTP_USER), username)
            MetaInfoLine(t(AppStringKey.FTP_PASSWORD), password)
            MetaInfoLine(t(AppStringKey.FTP_NETWORK), networkSummary)
            MetaInfoLine(t(AppStringKey.FTP_MODE), localizedText("被动模式", "Passive", "パッシブ"))
            MetaInfoLine(t(AppStringKey.FTP_DATA_PORTS), passivePorts)
            MetaInfoLine(t(AppStringKey.FTP_CONCURRENCY), serverTuningSummary)
            MetaInfoLine(t(AppStringKey.FTP_SAVE_FOLDER), saveDirectoryPath)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                HapticOutlinedButton(
                    onClick = {
                        val credentials = "Server: $serverAddress\nUser: $username\nPassword: $password"
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("FTP Credentials", credentials)))
                        }
                    },
                    modifier = Modifier
                        .width(112.dp)
                        .height(40.dp)
                        .testTag(PixGoTestTags.FTP_COPY),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    lifted = false
                ) {
                    Icon(
                        PixGoIcons.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(t(AppStringKey.COMMON_COPY), modifier = Modifier.padding(start = 6.dp))
                }
                HapticOutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier
                        .width(112.dp)
                        .height(40.dp)
                        .testTag(PixGoTestTags.FTP_RESET),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    lifted = false
                ) {
                    Icon(
                        PixGoIcons.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(t(AppStringKey.COMMON_RESET), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        HapticButton(
            onClick = {
                commitConfiguration()
                onStartClick()
            },
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag(PixGoTestTags.FTP_START),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                PixGoIcons.Play,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (canStart) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = t(AppStringKey.FTP_START),
                modifier = Modifier.padding(start = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showResetDialog) {
        ResetCredentialsDialog(
            onDismiss = { showResetDialog = false },
            onResetCredentials = onResetCredentials,
            restartRequired = false
        )
    }
}

@Composable
private fun ExpandableCardHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.46f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = PixGoIcons.ExpandMore,
                contentDescription = if (expanded) t(AppStringKey.COMMON_LESS) else t(AppStringKey.COMMON_DETAILS),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer(rotationZ = if (expanded) 180f else 0f),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ResetCredentialsDialog(
    onDismiss: () -> Unit,
    onResetCredentials: () -> Unit,
    restartRequired: Boolean
) {
    PixGoAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t(AppStringKey.FTP_RESET_TITLE)) },
        text = {
            Text(
                if (restartRequired) {
                    t(AppStringKey.FTP_RESET_BODY_RESTART_REQUIRED)
                } else {
                    t(AppStringKey.FTP_RESET_BODY_NEXT_START)
                }
            )
        },
        confirmButton = {
            PixGoDialogDestructiveAction(
                text = t(AppStringKey.COMMON_RESET),
                onClick = {
                    onResetCredentials()
                    onDismiss()
                }
            )
        },
        dismissButton = {
            PixGoDialogSecondaryAction(
                text = t(AppStringKey.COMMON_CANCEL),
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun ConnectionConfigFields(
    ftpPort: String,
    username: String,
    password: String,
    onPortChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onCommit: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.46f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    PixGoIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = localizedText("连接配置", "Connection setup", "接続設定"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactConfigField(
                    label = t(AppStringKey.FTP_USER),
                    value = username,
                    onValueChange = onUsernameChange,
                    onCommit = onCommit,
                    testTag = PixGoTestTags.FTP_USERNAME_FIELD,
                    modifier = Modifier.weight(1f)
                )
                CompactConfigField(
                    label = t(AppStringKey.FTP_PASSWORD),
                    value = password,
                    onValueChange = onPasswordChange,
                    onCommit = onCommit,
                    testTag = PixGoTestTags.FTP_PASSWORD_FIELD,
                    modifier = Modifier.weight(1f)
                )
                CompactPortField(
                    value = ftpPort,
                    onValueChange = onPortChange,
                    onCommit = onCommit,
                    modifier = Modifier.width(90.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactConfigField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onCommit: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    CompactConfigInput(
        label = label,
        value = value,
        onValueChange = onValueChange,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        onCommit = onCommit,
        testTag = testTag,
        modifier = modifier
    )
}

@Composable
private fun CompactConfigInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardOptions: KeyboardOptions,
    onCommit: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    var hadFocus by remember { mutableStateOf(false) }
    val ftpColors = LocalPixGoExtendedColors.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .height(50.dp)
            .onFocusChanged { focusState ->
                if (hadFocus && !focusState.isFocused) {
                    onCommit()
                }
                hadFocus = focusState.isFocused
            }
            .semantics {
                editableText = AnnotatedString(value)
                setText { text ->
                    onValueChange(text.text)
                    true
                }
            }
            .testTag(testTag),
        decorationBox = { innerTextField ->
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.54f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ftpColors.ftpAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        innerTextField()
                    }
                }
            }
        }
    )
}

@Composable
private fun FtpConfigPreview(
    serverAddress: String,
    username: String,
    password: String,
    saveDirectoryPath: String,
    configErrors: List<String>
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PixGoTestTags.FTP_CONFIG_PREVIEW),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MetaInfoLine(t(AppStringKey.FTP_CONFIG_PREVIEW_SERVER), serverAddress)
            MetaInfoLine(t(AppStringKey.FTP_CONFIG_PREVIEW_USER), username.ifBlank { "-" })
            MetaInfoLine(t(AppStringKey.FTP_CONFIG_PREVIEW_PASSWORD), passwordStrengthLabel(password))
            MetaInfoLine(t(AppStringKey.FTP_CONFIG_PREVIEW_SAVE), saveDirectoryPath.ifBlank { "-" })
            configErrors.forEach { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun passwordStrengthLabel(password: String): String {
    if (password.isBlank()) return "-"
    val hasLetter = password.any(Char::isLetter)
    val hasDigit = password.any(Char::isDigit)
    val key = when {
        password.length >= 12 && hasLetter && hasDigit -> AppStringKey.FTP_PASSWORD_STRENGTH_STRONG
        password.length >= 8 && hasLetter && hasDigit -> AppStringKey.FTP_PASSWORD_STRENGTH_VALID
        else -> AppStringKey.FTP_PASSWORD_STRENGTH_WEAK
    }
    return t(key, password.length)
}

@Composable
internal fun CompactPortField(
    value: String,
    onValueChange: (String) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier
) {
    CompactConfigInput(
        label = t(AppStringKey.FTP_PORT),
        value = value,
        onValueChange = { next -> onValueChange(next.filter { it.isDigit() }.take(5)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        onCommit = onCommit,
        testTag = PixGoTestTags.FTP_PORT_FIELD,
        modifier = modifier
    )
}

@Composable
private fun EffectiveConfigStrip(
    serverAddress: String,
    saveDirectoryPath: String,
    running: Boolean,
    detailExpanded: Boolean,
    onRefreshAddressClick: () -> Unit,
    onDetailToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ftpColors = LocalPixGoExtendedColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ftpColors.ftpStatusContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ftpColors.ftpAccent.copy(alpha = if (running) 0.32f else 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(10.dp),
                color = if (running) ftpColors.ftpStatusDot else MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.small
            ) {}
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (running) {
                        localizedText("当前生效配置", "Active configuration", "有効な設定")
                    } else {
                        t(AppStringKey.FTP_NETWORK)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (running) "$serverAddress · $saveDirectoryPath" else serverAddress,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HapticIconButton(
                onClick = onRefreshAddressClick,
                modifier = Modifier.testTag(PixGoTestTags.FTP_REFRESH_ADDRESS)
            ) {
                Icon(
                    PixGoIcons.Refresh,
                    contentDescription = t(AppStringKey.COMMON_REFRESH),
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (running) {
                HapticOutlinedButton(
                    onClick = onDetailToggle,
                    modifier = Modifier
                        .height(40.dp)
                        .testTag(PixGoTestTags.FTP_DETAILS),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    lifted = false
                ) {
                    Icon(
                        PixGoIcons.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer(rotationZ = if (detailExpanded) 180f else 0f),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (detailExpanded) t(AppStringKey.COMMON_LESS) else t(AppStringKey.COMMON_DETAILS),
                        modifier = Modifier.padding(start = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun MetaInfoLine(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(if (adaptiveLayout.isNarrowCompact) 76.dp else 96.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ErrorCard(message: String) {
    Surface(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.FTP_ERROR),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

@Composable
internal fun NoticeCard(message: String) {
    Surface(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.FTP_NOTICE),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
internal fun FtpTransferSummary(transfer: FtpTransferStatus) {
    var expanded by remember { mutableStateOf(true) }
    val cameraTotalFiles = transfer.cameraTotalFilesForDisplay()
    val progress = transfer.progressForDisplay()
    val percent = (progress * 100).toInt().coerceIn(0, 100)
    val recognizedFiles = transfer.totalFilesForDisplay()
        .coerceAtLeast(transfer.completedFiles)
        .coerceAtLeast(if (transfer.fileName.isNotBlank()) 1 else 0)
    val completedFiles = if (cameraTotalFiles != null) {
        transfer.completedFiles.coerceIn(0, cameraTotalFiles)
    } else {
        transfer.completedFiles.coerceAtLeast(0)
    }
    val title = if (transfer.isActive) t(AppStringKey.FTP_RECEIVING) else t(AppStringKey.FTP_TRANSFER_DONE)
    val displayFileName = transfer.fileName.ifBlank { t(AppStringKey.FTP_UNTITLED_FILE) }
    val cameraTotalStatus = cameraTotalFiles?.let { "$it ${localizedText("个", "files", "件")}" }
        ?: localizedText("等待相机总数", "Waiting for camera total", "カメラ総数待機")

    Card(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(PixGoTestTags.FTP_TRANSFER_SUMMARY),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.46f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExpandableCardHeader(
                title = title,
                subtitle = "$displayFileName · $cameraTotalStatus",
                expanded = expanded,
                onToggle = { expanded = !expanded },
                modifier = Modifier.testTag(PixGoTestTags.FTP_TRANSFER_SUMMARY_TOGGLE)
            )
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FtpTotalProgressIndicator(
                        completedFiles = completedFiles,
                        totalFiles = cameraTotalFiles,
                        colorSeed = transfer.startedAt,
                        modifier = Modifier.testTag(PixGoTestTags.FTP_TOTAL_PROGRESS)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaInfoLine(t(AppStringKey.FTP_FILE), displayFileName)
                        MetaInfoLine(t(AppStringKey.FTP_BYTES), transfer.bytesReceived.formatReadableSize())
                        MetaInfoLine(
                            t(AppStringKey.FTP_PROGRESS),
                            cameraTotalFiles?.let { "$percent%" }
                                ?: localizedText("等待相机总数", "Waiting for camera total", "カメラ総数待機")
                        )
                        MetaInfoLine(t(AppStringKey.FTP_SPEED), transfer.instantSpeedBytesPerSecond.toSpeedLabel())
                        MetaInfoLine(t(AppStringKey.FTP_AVERAGE_SPEED), transfer.averageSpeedBytesPerSecond.toSpeedLabel())
                        MetaInfoLine(t(AppStringKey.FTP_PEAK_SPEED), transfer.peakSpeedBytesPerSecond.toSpeedLabel())
                        MetaInfoLine(t(AppStringKey.FTP_STABILITY), "${transfer.stabilityPercent}%")
                        MetaInfoLine(
                            localizedText("相机总数", "Camera total", "カメラ総数"),
                            cameraTotalFiles?.let { "$it ${localizedText("个", "files", "件")}" }
                                ?: localizedText("等待相机发送", "Waiting for camera", "カメラ待機"),
                            modifier = Modifier.testTag(PixGoTestTags.FTP_CAMERA_TOTAL_COUNT)
                        )
                        MetaInfoLine(
                            localizedText("已完成", "Completed", "完了"),
                            cameraTotalFiles?.let { "$completedFiles/$it" } ?: completedFiles.toString()
                        )
                        if (cameraTotalFiles == null && recognizedFiles > 0) {
                            MetaInfoLine(localizedText("已识别", "Seen", "検出"), recognizedFiles.toString())
                        }
                        if (transfer.performanceIssue != FtpPerformanceIssue.NONE) {
                            MetaInfoLine(t(AppStringKey.FTP_STATUS), transfer.performanceIssue.performanceIssueLabel())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FtpTotalProgressIndicator(
    completedFiles: Int,
    totalFiles: Int?,
    colorSeed: Long,
    modifier: Modifier = Modifier
) {
    val segmentState = remember(completedFiles, totalFiles) {
        ftpWaterSegmentState(completedFiles, totalFiles)
    }
    val defaultSegmentColor = LocalPixGoExtendedColors.current.ftpWaterDropProgress
    val fillColor = remember(segmentState.segmentIndex, colorSeed) {
        ftpWaterSegmentColor(segmentState.segmentIndex, colorSeed, defaultSegmentColor)
    }
    val animatedFill by key(segmentState.segmentIndex) {
        animateFloatAsState(
            targetValue = segmentState.progress,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            label = "ftpWaterFill"
        )
    }
    val infiniteTransition = rememberInfiniteTransition(label = "ftpWaterDrop")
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
        label = "ftpDropPhase"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ftpWavePhase"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularWaterDropCanvas(
            fillProgress = animatedFill,
            dropPhase = dropPhase,
            wavePhase = wavePhase,
            fillColor = fillColor,
            trackColor = trackColor,
            borderColor = borderColor,
            modifier = Modifier.fillMaxSize()
        )
        totalFiles?.let { total ->
            Text(
                text = "$total ${localizedText("个", "files", "件")}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal data class FtpWaterSegmentState(
    val segmentIndex: Int,
    val completedInSegment: Int,
    val segmentSize: Int,
    val progress: Float
)

internal fun ftpWaterSegmentState(
    completedFiles: Int,
    totalFiles: Int?
): FtpWaterSegmentState {
    val safeCompleted = completedFiles.coerceAtLeast(0)
    val segmentIndex = if (safeCompleted > 0) (safeCompleted - 1) / FTP_WATER_SEGMENT_SIZE else 0
    val segmentStart = segmentIndex * FTP_WATER_SEGMENT_SIZE
    val completedInSegment = (safeCompleted - segmentStart).coerceIn(0, FTP_WATER_SEGMENT_SIZE)
    val segmentSize = totalFiles
        ?.coerceAtLeast(0)
        ?.let { total ->
            if (total <= segmentStart) {
                FTP_WATER_SEGMENT_SIZE
            } else {
                (total - segmentStart).coerceIn(1, FTP_WATER_SEGMENT_SIZE)
            }
        }
        ?: FTP_WATER_SEGMENT_SIZE
    return FtpWaterSegmentState(
        segmentIndex = segmentIndex,
        completedInSegment = completedInSegment.coerceAtMost(segmentSize),
        segmentSize = segmentSize,
        progress = (completedInSegment.toFloat() / segmentSize.toFloat()).coerceIn(0f, 1f)
    )
}

// defaultColor matches ftpWaterDropProgress token
internal fun ftpWaterSegmentColor(segmentIndex: Int, seed: Long, defaultColor: Color = Color(0xFF4F8F62)): Color {
    if (segmentIndex <= 0) return defaultColor
    val mixed = mixSegmentSeed(segmentIndex, seed)
    var hue = (mixed and 0xFFFF) / 65535f * 360f
    val previousHue = if (segmentIndex == 1) 134f else {
        val previous = mixSegmentSeed(segmentIndex - 1, seed)
        (previous and 0xFFFF) / 65535f * 360f
    }
    if (hueDistance(hue, previousHue) < 58f) {
        hue = (hue + 92f) % 360f
    }
    val saturation = 0.58f + ((mixed ushr 16) and 0xF) / 100f
    val value = 0.72f + ((mixed ushr 24) and 0xF) / 140f
    return Color.hsv(hue, saturation.coerceIn(0.58f, 0.74f), value.coerceIn(0.72f, 0.83f))
}

private fun mixSegmentSeed(segmentIndex: Int, seed: Long): Int {
    var value = seed.toInt() xor (segmentIndex * 0x45d9f3b)
    value = (value xor (value ushr 16)) * 0x45d9f3b
    value = (value xor (value ushr 16)) * 0x45d9f3b
    return value xor (value ushr 16)
}

private fun hueDistance(first: Float, second: Float): Float {
    val raw = abs(first - second) % 360f
    return min(raw, 360f - raw)
}

private const val FTP_WATER_SEGMENT_SIZE = 100

@Composable
private fun FtpSessionUiState.networkSummaryLabel(): String {
    val typeLabel = networkInterfaceType.networkTypeLabel()
    val iface = networkInterfaceName.ifBlank { localizedText("未知接口", "unknown", "不明") }
    return "$phoneIp · $typeLabel · $iface"
}

@Composable
private fun FtpSessionUiState.serverTuningSummary(): String {
    return localizedText(
        "$maxConcurrentSessions 会话 / 单 IP $maxConcurrentSessionsPerIp / $maxTransferThreads 线程 / ${dataIdleTimeoutSeconds} 秒",
        "$maxConcurrentSessions sessions / $maxConcurrentSessionsPerIp per IP / $maxTransferThreads threads / ${dataIdleTimeoutSeconds}s",
        "$maxConcurrentSessions セッション / IP ごと $maxConcurrentSessionsPerIp / $maxTransferThreads スレッド / ${dataIdleTimeoutSeconds} 秒"
    )
}

@Composable
private fun FtpNetworkInterfaceType.networkTypeLabel(): String {
    return when (this) {
        FtpNetworkInterfaceType.WIFI -> "Wi-Fi"
        FtpNetworkInterfaceType.HOTSPOT -> localizedText("热点", "Hotspot", "ホットスポット")
        FtpNetworkInterfaceType.CELLULAR -> localizedText("移动网络", "Cellular", "モバイル通信")
        FtpNetworkInterfaceType.ETHERNET -> localizedText("以太网", "Ethernet", "イーサネット")
        FtpNetworkInterfaceType.UNKNOWN -> t(AppStringKey.FTP_NETWORK)
    }
}

@Composable
private fun FtpPerformanceIssue.performanceIssueLabel(): String {
    return when (this) {
        FtpPerformanceIssue.NONE -> t(AppStringKey.FTP_NORMAL)
        FtpPerformanceIssue.WAITING_FOR_DATA -> t(AppStringKey.FTP_WAITING_FOR_DATA)
        FtpPerformanceIssue.LOW_THROUGHPUT -> t(AppStringKey.FTP_LOW_THROUGHPUT)
        FtpPerformanceIssue.UNSTABLE_THROUGHPUT -> t(AppStringKey.FTP_UNSTABLE_THROUGHPUT)
        FtpPerformanceIssue.STALLED -> t(AppStringKey.FTP_STALLED)
    }
}

internal fun FtpTransferStatus.totalFilesForDisplay(): Int {
    return cameraTotalFilesForDisplay()
        ?: totalFiles.coerceAtLeast(if (fileName.isNotBlank()) 1 else 0)
}

internal fun FtpTransferStatus.cameraTotalFilesForDisplay(): Int? {
    return cameraTotalFiles.takeIf { it > 0 }
}

internal fun FtpTransferStatus.progressForDisplay(): Float {
    val total = totalFilesForDisplay()
    if (total <= 0) return 0f
    val completed = completedFiles.coerceIn(0, total)
    return completed.toFloat() / total.toFloat()
}

private fun Long.toSpeedLabel(): String = formatReadableSpeed()
