package com.pixgo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun UsbAccessDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    PixGoAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(PixGoTestTags.HOME_USB_ACCESS_DIALOG),
        title = {
            Text(localizedText("允许访问相机", "Allow PixGo to access the camera", "PixGo にカメラへのアクセスを許可"))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.mediumLarge)) {
                TipRow(
                    icon = PixGoIcons.Usb,
                    label = localizedText("USB 授权", "USB access", "USB アクセス"),
                    tip = localizedText(
                        "下一步将弹出 USB 授权。勾选后可自动打开 PixGo。",
                        "Android will ask for USB access next. Tick the box to auto-open PixGo later.",
                        "次に USB 許可が出ます。チェックすると次回から自動起動できます。"
                    )
                )
                TipRow(
                    icon = PixGoIcons.PhotoLibrary,
                    label = localizedText("只读取相机文件", "Camera files only", "カメラ内のファイルのみ"),
                    tip = localizedText(
                        "PixGo 只会在你连接相机后浏览和导入照片，不会更改手机上的其他内容。",
                        "PixGo only browses/imports after a camera is connected; other phone content is untouched.",
                        "PixGo はカメラ接続後に写真を閲覧・取り込みするだけで、スマホ内の他の内容は変更しません。"
                    )
                )
            }
        },
        confirmButton = {
            PixGoDialogPrimaryAction(
                text = localizedText("继续", "Continue", "続行"),
                onClick = onConfirm,
                modifier = Modifier.testTag(PixGoTestTags.HOME_USB_ACCESS_CONTINUE)
            )
        },
        dismissButton = {
            PixGoDialogSecondaryAction(
                text = localizedText("取消", "Cancel", "キャンセル"),
                onClick = onDismiss,
                modifier = Modifier.testTag(PixGoTestTags.HOME_USB_ACCESS_CANCEL)
            )
        }
    )
}

@Composable
internal fun LoadingState(onCancel: () -> Unit = {}) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(PixGoSpacing.extraLarge))
            Text(
                localizedText("正在搜索相机...", "Scanning for cameras...", "カメラを検索中…"),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(PixGoSpacing.large))
            HapticOutlinedButton(
                onClick = onCancel,
                shape = MaterialTheme.shapes.medium,
                border = null,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(PixGoIcons.Close, contentDescription = null, modifier = Modifier.size(PixGoIconDefaults.DefaultSize))
                Spacer(modifier = Modifier.width(PixGoSpacing.smallMedium))
                Text(localizedText("取消搜索", "Cancel scan", "検索をキャンセル"))
            }
        }
    }
}
