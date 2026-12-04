package com.pixgo.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.platform.LocalDensity
import com.pixgo.app.ui.components.StudioEmptyState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontFamily
import com.pixgo.app.R
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.ClipData
import com.pixgo.app.core.transfer.FtpTransferStatus
import com.pixgo.app.core.util.formatReadableSpeed
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticTextButton
import kotlinx.coroutines.launch
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.t
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.LocalPixGoExtendedColors
import com.pixgo.app.viewmodel.FtpConnectViewModel
import kotlin.math.abs
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun FtpConnectScreen(
    savePath: String,
    viewModel: FtpConnectViewModel,
    onBackClick: () -> Unit,
    onSavePathChange: (String) -> Unit,
    onPreviewOpen: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveLocationUpdated = stringResource(R.string.ftp_save_location_updated)
    val saveLocationFailed = stringResource(R.string.ftp_save_location_failed)
    val openDirectoryLauncher = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                onSavePathChange(uri.toString())
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar(saveLocationUpdated) }
            }.onFailure { error ->
                Log.w("FtpSaveLocation", "Could not retain save folder access", error)
                scope.launch { snackbarHostState.showSnackbar(saveLocationFailed) }
            }
        }
    }
    val onChangeSaveLocationClick: () -> Unit = {
        runCatching {
            openDirectoryLauncher.launch(savePath.takeIf { it.startsWith("content://") }?.let(Uri::parse))
        }.onFailure { error ->
            Log.w("FtpSaveLocation", "Could not open save folder picker", error)
            scope.launch { snackbarHostState.showSnackbar(saveLocationFailed) }
        }
    }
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
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .semantics { testTagsAsResourceId = true }
                .testTag(PixGoTestTags.FTP_ROOT)
                .background(MaterialTheme.colorScheme.background)
                .clickable(
                    interactionSource = backgroundInteractionSource,
                    indication = null
                ) {
                    focusManager.clearFocus()
                    if (!uiState.isServerStarted) {
                        viewModel.saveCurrentConfiguration()
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            var pinchInProgress by remember { mutableStateOf(false) }
            val density = LocalDensity.current.density
            val tileWidth = (132.dp * thumbnailScale).coerceIn(72.dp, 264.dp)
            val requestEdge = (tileWidth.value * density).toInt().coerceIn(320, 1440)
            val galleryFiles = remember(receivedMedia) { receivedMedia.sortedByDescending { it.modifiedTime } }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(tileWidth),
                modifier = Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth).fillMaxSize()
                    .testTag(PixGoTestTags.GALLERY_ROOT)
                    .rememberTransferZoomModifier(galleryFiles.size, thumbnailScale, viewModel::updateThumbnailScale) { pinchInProgress = it },
                contentPadding = PaddingValues(start = adaptiveLayout.pagePadding, end = adaptiveLayout.pagePadding, top = 12.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "connection", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uiState.phoneIp == FtpConnectViewModel.UNKNOWN_IP_ADDRESS) {
                    ErrorCard(t(AppStringKey.FTP_UNABLE_NETWORK_ADDRESS))
                }

                if (uiState.isServerStarted) {
                    RunningReceiverCard(
                        serverAddress = serverAddress,
                        username = uiState.username,
                        password = uiState.password,
                        saveDirectoryPath = uiState.saveDirectoryPath,
                        onRefreshAddressClick = viewModel::refreshNetworkAddress,
                        onStopClick = { viewModel.stopReceiver() },
                        onChangeSaveLocationClick = onChangeSaveLocationClick
                    )
                } else {
                    SetupReceiverCard(
                        ftpPort = uiState.ftpPort,
                        serverAddress = serverAddress,
                        username = uiState.username,
                        password = uiState.password,
                        credentialsLoaded = uiState.credentialsLoaded,
                        saveDirectoryPath = uiState.saveDirectoryPath,
                        configErrors = uiState.configErrors,
                        onPortChange = viewModel::updatePort,
                        onUsernameChange = viewModel::updateUsername,
                        onPasswordChange = viewModel::updatePassword,
                        onRefreshAddressClick = viewModel::refreshNetworkAddress,
                        onSaveConfigClick = viewModel::saveCurrentConfiguration,
                        onStartClick = viewModel::startReceiver,
                        onResetCredentials = viewModel::resetCredentials,
                        onChangeSaveLocationClick = onChangeSaveLocationClick
                    )
                }


                        uiState.activeTransfer?.takeIf { it.isActive }?.let { FtpTransferSummary(it) }
                        uiState.serverError?.let { ErrorCard(it) }
                    }
                }
                item(key = "received_heading", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t(AppStringKey.FTP_RECEIVED), style = MaterialTheme.typography.titleMedium)
                        Text(galleryFiles.size.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (galleryFiles.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    StudioEmptyState(t(AppStringKey.FTP_NO_RECEIVED_IMAGES), stringResource(R.string.studio_ftp_empty_hint),
                        Modifier.fillMaxWidth().testTag(PixGoTestTags.GALLERY_EMPTY))
                }
                items(galleryFiles, key = { it.path }, contentType = { "received_photo" }) { file ->
                    TransferThumbnailRequestEffect(file, requestEdge, viewModel::requestThumbnail)
                    TransferThumbnailCard(file, viewModel.thumbnailBitmaps[file.path], imageRatings[file.path] ?: 0,
                        selected = false, selectionMode = false, clickTogglesSelection = false, fixedAspectRatio = 1f,
                        onOpen = { viewModel.preparePreview(file.path)?.let(onPreviewOpen) }, onLongPress = null,
                        onSelectionToggle = {}, modifier = Modifier.fillMaxWidth(), interactionEnabled = !pinchInProgress)
                }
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
    serverAddress: String, username: String, password: String, saveDirectoryPath: String,
    onRefreshAddressClick: () -> Unit, onStopClick: () -> Unit, onChangeSaveLocationClick: () -> Unit
) {
    ReceiverConnectionCard(serverAddress, username, password, saveDirectoryPath, true,
        onRefreshAddressClick = onRefreshAddressClick, onChangeSaveLocationClick = onChangeSaveLocationClick,
        modifier = Modifier.testTag(PixGoTestTags.FTP_RUNNING_CARD)) {
        OutlinedButton(onClick = onStopClick, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(PixGoTestTags.FTP_STOP),
            shape = MaterialTheme.shapes.medium) { Text(t(AppStringKey.FTP_STOP)) }
    }
}

@Composable
internal fun SetupReceiverCard(
    ftpPort: String, serverAddress: String, username: String, password: String,
    credentialsLoaded: Boolean, saveDirectoryPath: String, configErrors: List<String> = emptyList(),
    onPortChange: (String) -> Unit, onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit, onRefreshAddressClick: () -> Unit,
    onSaveConfigClick: () -> Unit, onStartClick: () -> Unit, onResetCredentials: () -> Unit,
    onChangeSaveLocationClick: () -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    val canStart = credentialsLoaded && username.isNotBlank() && password.isNotBlank() &&
        ftpPort.toIntOrNull()?.let { it in 1..65535 } == true && saveDirectoryPath.isNotBlank()
    ReceiverConnectionCard(serverAddress, username, password, saveDirectoryPath, false,
        onRefreshAddressClick = onRefreshAddressClick, onChangeSaveLocationClick = onChangeSaveLocationClick,
        onEdit = { editing = true },
        modifier = Modifier.testTag(PixGoTestTags.FTP_SETUP_CARD)) {
        Button(onClick = { onSaveConfigClick(); onStartClick() }, enabled = canStart,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(PixGoTestTags.FTP_START),
            shape = MaterialTheme.shapes.medium) { Text(t(AppStringKey.FTP_START)) }
    }
    if (configErrors.isNotEmpty()) ErrorCard(configErrors.joinToString("\n"))
    if (editing) {
        PixGoAlertDialog(onDismissRequest = { onSaveConfigClick(); editing = false },
            title = { Text(stringResource(R.string.studio_ftp_edit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = username, onValueChange = onUsernameChange,
                        label = { Text(t(AppStringKey.FTP_USER)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.FTP_USERNAME_FIELD))
                    OutlinedTextField(value = password, onValueChange = onPasswordChange,
                        label = { Text(t(AppStringKey.FTP_PASSWORD)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.FTP_PASSWORD_FIELD))
                    OutlinedTextField(value = ftpPort, onValueChange = { onPortChange(it.filter(Char::isDigit).take(5)) },
                        label = { Text(t(AppStringKey.FTP_PORT)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.FTP_PORT_FIELD))
                    configErrors.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = { showReset = true }, modifier = Modifier.testTag(PixGoTestTags.FTP_RESET)) {
                        Text(stringResource(R.string.studio_ftp_regenerate))
                    }
                }
            },
            confirmButton = { PixGoDialogSecondaryAction(text = t(AppStringKey.COMMON_SAVE), onClick = { onSaveConfigClick(); editing = false }) })
    }
    if (showReset) ResetCredentialsDialog({ showReset = false }, onResetCredentials, false)
}

@Composable
private fun ReceiverConnectionCard(
    serverAddress: String, username: String, password: String, saveDirectoryPath: String, running: Boolean,
    onRefreshAddressClick: () -> Unit, onChangeSaveLocationClick: () -> Unit,
    modifier: Modifier = Modifier, onEdit: (() -> Unit)? = null,
    action: @Composable RowScope.() -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val changeSaveLocationLabel = stringResource(R.string.ftp_save_location_change)
    Card(modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
                Text(stringResource(if (running) R.string.studio_ftp_running else R.string.studio_ftp_idle),
                    modifier = Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onEdit != null) TextButton(onClick = onEdit, modifier = Modifier.testTag(PixGoTestTags.FTP_SETUP_TOGGLE)) {
                    Text(stringResource(R.string.studio_ftp_edit))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t(AppStringKey.FTP_SERVER), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(serverAddress, modifier = Modifier.weight(1f).testTag(PixGoTestTags.FTP_CONFIG_PREVIEW),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace), maxLines = 2)
                    IconButton(onRefreshAddressClick) { Icon(PixGoIcons.Refresh, t(AppStringKey.COMMON_REFRESH), Modifier.size(20.dp)) }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ReceiverValue(t(AppStringKey.FTP_USER), username)
                ReceiverValue(t(AppStringKey.FTP_PASSWORD), password)
            }
            HapticTextButton(
                onClick = onChangeSaveLocationClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag(PixGoTestTags.FTP_SAVE_LOCATION)
                    .semantics { contentDescription = changeSaveLocationLabel },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
            ) {
                Icon(PixGoIcons.Folder, null, Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(saveDirectoryPath, style = MaterialTheme.typography.bodySmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Icon(PixGoIcons.ChevronRight, null, Modifier.size(16.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val text = "Server: $serverAddress\nUser: $username\nPassword: $password"
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("FTP", text))) }
            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(PixGoTestTags.FTP_COPY)) {
                Icon(PixGoIcons.ContentCopy, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.studio_ftp_copy))
            }
            action()
            }
        }
    }
}

@Composable
private fun ReceiverValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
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
    val total = transfer.cameraTotalFilesForDisplay()
    Card(Modifier.pixgoContentWidth(PixGoLayout.cardMaxWidth).testTag(PixGoTestTags.FTP_TRANSFER_SUMMARY),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t(if (transfer.isActive) AppStringKey.FTP_RECEIVING else AppStringKey.FTP_TRANSFER_DONE), style = MaterialTheme.typography.titleSmall)
                Text(if (total != null) "${transfer.completedFiles}/$total" else transfer.completedFiles.toString(),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(transfer.fileName.ifBlank { t(AppStringKey.FTP_UNTITLED_FILE) }, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (total != null) LinearProgressIndicator(progress = { transfer.progressForDisplay() }, modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.FTP_TOTAL_PROGRESS))
            else if (transfer.isActive) LinearProgressIndicator(Modifier.fillMaxWidth().testTag(PixGoTestTags.FTP_TOTAL_PROGRESS))
            if (transfer.isActive) Text(transfer.instantSpeedBytesPerSecond.formatReadableSpeed(), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
