package com.pixgo.app.ui.screens

import android.Manifest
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.core.permission.PermissionStatus
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.HapticButton
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoLayout
import com.pixgo.app.ui.components.PixGoWordmarkLogo
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags

@Immutable
data class PermissionScreenState(
    val mediaStatus: PermissionStatus,
    val fileAccessStatus: PermissionStatus,
    val notificationStatus: PermissionStatus,
    val usbStatus: PermissionStatus,
    val showNotificationPermission: Boolean,
    val showFileAccessPermission: Boolean = true
)

@Composable
fun PermissionScreen(
    onPermissionsGranted: () -> Unit,
    permissionManager: PermissionManager
) {
    val context = LocalContext.current

    BackHandler(onBack = {})

    var mediaStatus by remember { mutableStateOf(permissionManager.checkMediaPermission()) }
    var fileAccessStatus by remember { mutableStateOf(permissionManager.checkFileManagementPermission()) }
    var notificationStatus by remember { mutableStateOf(permissionManager.checkNotificationPermission()) }
    val usbStatus = remember { permissionManager.checkUsbPermission() }
    var showMediaRationale by remember { mutableStateOf(false) }

    fun refreshStatuses() {
        mediaStatus = permissionManager.checkMediaPermission()
        fileAccessStatus = permissionManager.checkFileManagementPermission()
        notificationStatus = permissionManager.checkNotificationPermission()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStatuses()
        if (permissionManager.isAllPermissionsGranted()) {
            onPermissionsGranted()
        }
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshStatuses()
        if (permissionManager.isAllPermissionsGranted()) {
            onPermissionsGranted()
        }
    }

    if (showMediaRationale) {
        PermissionRationaleDialog(
            title = localizedText("媒体访问权限", "Media access permission", "メディアアクセス許可"),
            message = localizedText("PixGo 需要访问照片和视频才能浏览和导入相机中的媒体。如果选择了部分访问，则只有选中的照片可用。建议选择\"允许全部\"以获得完整体验。", "PixGo needs access to photos and videos to browse and import media from your camera. If you selected partial access, only chosen photos will be available. We recommend selecting \\\"Allow all\\\" for the full experience.", "PixGoはカメラからのメディアの閲覧とインポートにアクセス許可が必要です。部分的なアクセスを選択した場合、選択した写真のみが利用可能になります。フル機能を利用するには「すべて許可」を選択することをお勧めします。"),
            onConfirm = {
                showMediaRationale = false
                val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                permissionLauncher.launch(permissions)
            },
            onDismiss = { showMediaRationale = false }
        )
    }

    PermissionScreenContent(
        state = PermissionScreenState(
            mediaStatus = mediaStatus,
            fileAccessStatus = fileAccessStatus,
            notificationStatus = notificationStatus,
            usbStatus = usbStatus,
            showNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            // Android 13+ 不再需要 MANAGE_EXTERNAL_STORAGE，隐藏"所有文件访问"卡片
            showFileAccessPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ),
        onRequestMediaPermission = {
            val activity = context as? android.app.Activity
            if (activity != null && permissionManager.shouldShowRationaleForMedia(activity)) {
                showMediaRationale = true
            } else {
                val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                permissionLauncher.launch(permissions)
            }
        },
        onRequestFileAccess = {
            permissionManager.createManageAllFilesAccessIntent()?.let(allFilesAccessLauncher::launch)
        },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        },
        onGrantAllClick = {
            val runtimePermissions = mutableListOf<String>()
            if (mediaStatus != PermissionStatus.Granted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runtimePermissions += Manifest.permission.READ_MEDIA_IMAGES
                    runtimePermissions += Manifest.permission.READ_MEDIA_VIDEO
                    runtimePermissions += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runtimePermissions += Manifest.permission.READ_MEDIA_IMAGES
                    runtimePermissions += Manifest.permission.READ_MEDIA_VIDEO
                } else {
                    runtimePermissions += Manifest.permission.READ_EXTERNAL_STORAGE
                }
            }
            if (
                notificationStatus != PermissionStatus.Granted &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                runtimePermissions += Manifest.permission.POST_NOTIFICATIONS
            }

            when {
                runtimePermissions.isNotEmpty() -> permissionLauncher.launch(runtimePermissions.toTypedArray())
                fileAccessStatus != PermissionStatus.Granted -> {
                    permissionManager.createManageAllFilesAccessIntent()?.let(allFilesAccessLauncher::launch)
                }

                else -> onPermissionsGranted()
            }
        },
        onContinueClick = onPermissionsGranted
    )
}

@Composable
private fun PermissionRationaleDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    PixGoAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            PixGoDialogPrimaryAction(
                text = localizedText("继续", "Continue", "続行"),
                onClick = onConfirm
            )
        },
        dismissButton = {
            PixGoDialogSecondaryAction(
                text = localizedText("取消", "Cancel", "キャンセル"),
                onClick = onDismiss
            )
        }
    )
}

@Composable
fun PermissionScreenContent(
    state: PermissionScreenState,
    onRequestMediaPermission: () -> Unit,
    onRequestFileAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onGrantAllClick: () -> Unit,
    onContinueClick: () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    PixGoScaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag(PixGoTestTags.PERMISSION_ROOT)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = adaptiveLayout.pagePadding, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                space = PixGoSpacing.smallMedium,
                alignment = Alignment.CenterVertically
            )
        ) {
            PixGoWordmarkLogo(contentDescription = null)

            Text(
                text = localizedText("导入和通知需要一些权限。", "A few permissions are needed for import and notifications.", "インポートと通知にはいくつかの許可が必要です。"),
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
                description = localizedText("连接兼容的 USB 相机时自动请求。", "Requested automatically when a USB camera is connected.", "互換性のあるUSBカメラが接続されたときに自動的に要求されます。"),
                status = state.usbStatus,
                testTag = PixGoTestTags.permissionCard("usb"),
                onClick = null
            )

            Spacer(modifier = Modifier.height(PixGoSpacing.small))

            HapticButton(
                onClick = onGrantAllClick,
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
                    localizedText("授权", "Grant permissions", "許可を付与"),
                    style = MaterialTheme.typography.titleMedium
                )
            }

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
                PermissionStatus.Granted -> PermissionStatusPill(
                    text = localizedText("已完成", "Done", "完了"),
                    icon = PixGoIcons.CheckCircle,
                    emphasized = true
                )

                PermissionStatus.ShouldShowRationale -> PermissionActionPill(
                    text = localizedText("重新查看", "Review", "再確認"),
                    onClick = onClick
                )

                PermissionStatus.Denied -> PermissionActionPill(
                    text = if (onClick != null) localizedText("授权", "Grant", "許可") else localizedText("自动", "Auto", "自動"),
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
