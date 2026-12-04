package com.pixgo.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pixgo.app.R
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.core.permission.PermissionStatus
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoWordmarkLogo
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.localization.pixGoStringResource
import com.pixgo.app.ui.test.PixGoTestTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class PermissionScreenState(
    val mediaStatus: PermissionStatus,
    val fileAccessStatus: PermissionStatus,
    val notificationStatus: PermissionStatus,
    val usbStatus: PermissionStatus,
    val showNotificationPermission: Boolean,
    val showFileAccessPermission: Boolean = true
) {
    val allPermissionsGranted: Boolean
        get() = (mediaStatus == PermissionStatus.Granted || mediaStatus == PermissionStatus.ShouldShowRationale) &&
            (!showFileAccessPermission || fileAccessStatus == PermissionStatus.Granted) &&
            (!showNotificationPermission || notificationStatus == PermissionStatus.Granted)
}

private fun readPermissionScreenState(
    permissionManager: PermissionManager,
    usbStatus: PermissionStatus = PermissionStatus.NotConnected
) = PermissionScreenState(
    mediaStatus = permissionManager.checkMediaPermission(),
    fileAccessStatus = permissionManager.checkFileManagementPermission(),
    notificationStatus = permissionManager.checkNotificationPermission(),
    usbStatus = usbStatus,
    showNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    showFileAccessPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
)

@Composable
fun PermissionScreen(
    onPermissionsGranted: () -> Unit,
    permissionManager: PermissionManager
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    var state by remember(permissionManager) { mutableStateOf(readPermissionScreenState(permissionManager)) }
    var requestInFlight by remember { mutableStateOf(false) }
    var usbRefreshVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(permissionManager, usbRefreshVersion) {
        val usbStatus = withContext(Dispatchers.IO) { permissionManager.checkUsbPermission() }
        state = readPermissionScreenState(permissionManager, usbStatus)
    }

    BackHandler(onBack = {})

    fun refreshStatuses(): PermissionScreenState {
        usbRefreshVersion++
        return readPermissionScreenState(permissionManager, state.usbStatus).also { state = it }
    }

    // A window can regain focus without the navigation entry receiving another resume event.
    LaunchedEffect(isWindowFocused) {
        if (isWindowFocused) refreshStatuses()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        requestInFlight = false
        if (refreshStatuses().allPermissionsGranted) onPermissionsGranted()
    }
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        requestInFlight = false
        if (refreshStatuses().allPermissionsGranted) onPermissionsGranted()
    }

    DisposableEffect(context, lifecycleOwner, permissionManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshStatuses()
        }
        val usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                refreshStatuses()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED).apply {
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshStatuses()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(usbReceiver)
        }
    }

    fun requestPermissions(missing: Array<String>) {
        if (requestInFlight) return
        val current = refreshStatuses()
        if (missing.isEmpty()) {
            if (current.allPermissionsGranted) onPermissionsGranted()
            return
        }
        requestInFlight = true
        permissionLauncher.launch(missing)
    }

    fun requestFileAccess() {
        if (requestInFlight) return
        val current = refreshStatuses()
        if (current.fileAccessStatus == PermissionStatus.Granted) return
        permissionManager.createManageAllFilesAccessIntent()?.let { intent ->
            requestInFlight = true
            allFilesAccessLauncher.launch(intent)
        }
    }

    PermissionScreenContent(
        state = state,
        requestInFlight = requestInFlight,
        onRequestMediaPermission = { requestPermissions(permissionManager.getMissingMediaPermissions()) },
        onRequestFileAccess = ::requestFileAccess,
        onRequestNotificationPermission = { requestPermissions(permissionManager.getMissingNotificationPermissions()) },
        onGrantAllClick = {
            if (!requestInFlight) {
                val current = refreshStatuses()
                val missing = permissionManager.getMissingRuntimePermissions()
                when {
                    current.allPermissionsGranted -> onPermissionsGranted()
                    missing.isNotEmpty() -> requestPermissions(missing)
                    current.fileAccessStatus != PermissionStatus.Granted -> requestFileAccess()
                }
            }
        },
        onContinueClick = { if (!requestInFlight) onPermissionsGranted() }
    )
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun PermissionScreenContent(
    state: PermissionScreenState,
    onRequestMediaPermission: () -> Unit,
    onRequestFileAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onGrantAllClick: () -> Unit,
    onContinueClick: () -> Unit,
    requestInFlight: Boolean = false
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    PixGoScaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag(PixGoTestTags.PERMISSION_ROOT)
            .semantics { testTagsAsResourceId = true }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = adaptiveLayout.pagePadding, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                space = 16.dp,
                alignment = Alignment.Top
            )
        ) {
            PixGoWordmarkLogo(contentDescription = null)
            Text(pixGoStringResource(R.string.permission_audit_title), style = MaterialTheme.typography.headlineSmall)

            Text(
                text = pixGoStringResource(
                    if (state.allPermissionsGranted) R.string.permission_audit_ready
                    else R.string.permission_audit_needed
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(PixGoSpacing.small))

            PermissionCard(
                icon = PixGoIcons.PhotoLibrary,
                title = localizedText("媒体访问", "Media access", "メディアアクセス"),
                description = localizedText("用于浏览设备上已导入的照片和视频。", "Needed to browse imported photos/videos.", "デバイスにインポートされた写真と動画を閲覧するために必要です。"),
                status = state.mediaStatus,
                testTag = PixGoTestTags.permissionCard("media"),
                onClick = onRequestMediaPermission
            )

            if (state.showFileAccessPermission) {
                PermissionCard(
                    icon = PixGoIcons.FolderOpen,
                    title = localizedText("所有文件访问", "All files access", "すべてのファイルアクセス"),
                    description = localizedText("用于直接导入到自定义文件夹，并保持 FTP 接收稳定。", "Needed for custom folders and reliable FTP receive.", "カスタムフォルダへの直接インポートやFTP受信の安定性を保つために必要です。"),
                    status = state.fileAccessStatus,
                    testTag = PixGoTestTags.permissionCard("files"),
                    onClick = onRequestFileAccess
                )
            }

            if (state.showNotificationPermission) {
                PermissionCard(
                    icon = PixGoIcons.Info,
                    title = localizedText("通知", "Notifications", "通知"),
                    description = localizedText("用于显示传输进度和后台状态更新。", "Needed for transfer progress and background status.", "転送進捗とバックグラウンドステータスの更新を表示するために必要です。"),
                    status = state.notificationStatus,
                    testTag = PixGoTestTags.permissionCard("notifications"),
                    onClick = onRequestNotificationPermission
                )
            }

            PermissionCard(
                icon = PixGoIcons.Usb,
                title = localizedText("USB 访问", "USB access", "USBアクセス"),
                description = pixGoStringResource(R.string.permission_audit_usb_description),
                status = state.usbStatus,
                testTag = PixGoTestTags.permissionCard("usb"),
                onClick = null
            )

            Spacer(modifier = Modifier.height(PixGoSpacing.small))

            HapticButton(
                onClick = onGrantAllClick,
                enabled = !requestInFlight,
                modifier = Modifier
                    .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                    .height(48.dp)
                    .testTag(PixGoTestTags.PERMISSION_GRANT_ALL),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(
                    imageVector = PixGoIcons.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                )
                Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
                Text(
                    pixGoStringResource(
                        if (state.allPermissionsGranted) R.string.permission_audit_done
                        else R.string.permission_audit_grant_missing
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (!state.allPermissionsGranted) {
                Spacer(modifier = Modifier.height(PixGoSpacing.extraSmall))

                HapticTextButton(
                    onClick = onContinueClick,
                    modifier = Modifier
                        .pixgoContentWidth(PixGoLayout.cardMaxWidth)
                        .testTag(PixGoTestTags.PERMISSION_CONTINUE)
                ) {
                    Text(
                        localizedText("暂时继续", "Continue for now", "後で続行"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    status: PermissionStatus,
    testTag: String,
    onClick: (() -> Unit)?
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    Card(
        modifier = Modifier
            .pixgoContentWidth(PixGoLayout.cardMaxWidth)
            .testTag(testTag),
        onClick = onClick ?: {},
        enabled = onClick != null && status != PermissionStatus.Granted,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
        ),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        val iconBlock: @Composable () -> Unit = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.primary.copy(
                    alpha = if (status == PermissionStatus.Granted) 1f else 0.72f
                )
            )
        }
        val textBlock: @Composable (Modifier) -> Unit = { textModifier ->
            Column(
                modifier = textModifier,
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.tiny)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (adaptiveLayout.isNarrowCompact) 4 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val actionBlock: @Composable () -> Unit = {
            when (status) {
                PermissionStatus.NotConnected -> PermissionStatusPill(
                    text = pixGoStringResource(R.string.permission_audit_usb_waiting),
                    icon = PixGoIcons.Usb,
                    emphasized = false
                )

                PermissionStatus.Granted -> PermissionStatusPill(
                    text = pixGoStringResource(R.string.permission_audit_granted),
                    icon = PixGoIcons.CheckCircle,
                    emphasized = true
                )

                PermissionStatus.ShouldShowRationale -> PermissionActionPill(
                    text = pixGoStringResource(R.string.permission_audit_partial),
                    onClick = onClick
                )

                PermissionStatus.Denied -> PermissionActionPill(
                    text = if (onClick != null) localizedText("授权", "Grant", "許可") else pixGoStringResource(R.string.permission_audit_usb_grant_when_connected),
                    onClick = onClick
                )
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)),
                contentAlignment = Alignment.Center
            ) {
                iconBlock()
            }
            Spacer(modifier = Modifier.width(if (adaptiveLayout.isNarrowCompact) PixGoSpacing.medium else PixGoSpacing.mediumLarge))
            textBlock(Modifier.weight(1f))
            Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
            actionBlock()
        }
    }
}

@Composable
private fun PermissionActionPill(
    text: String,
    onClick: (() -> Unit)?
) {
    val shape = RoundedCornerShape(999.dp)
    val enabled = onClick != null
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 68.dp)
            .clip(shape)
            .background(
                if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.76f)
            )
            .border(
                BorderStroke(
                    width = 1.dp,
                    color = if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                ),
                shape
            )
            .then(if (enabled) Modifier.clickable { onClick?.invoke() } else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PermissionStatusPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    emphasized: Boolean
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 78.dp)
            .clip(shape)
            .background(
                if (emphasized) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.76f)
            )
            .border(
                BorderStroke(
                    width = 1.dp,
                    color = if (emphasized) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                ),
                shape
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(PixGoIconDefaults.DefaultSize),
            tint = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(PixGoSpacing.extraSmall))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
