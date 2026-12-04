package com.pixgo.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoWordmarkLogo
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.R
import com.pixgo.app.ui.localization.pixGoStringResource
import com.pixgo.app.ui.localization.localizedText

@Composable
internal fun HomeLogoImage(
    size: Dp,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    PixGoWordmarkLogo(
        modifier = modifier,
        contentDescription = contentDescription,
        width = size * 1.5f,
        height = size * 0.45f
    )
}

@Composable
internal fun PermissionStatusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HapticIconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            imageVector = PixGoIcons.Permission,
            contentDescription = pixGoStringResource(R.string.permission_audit_title)
        )
    }
}

@Composable
internal fun TutorialStatusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HapticIconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            imageVector = PixGoIcons.Info,
            contentDescription = localizedText("查看教程", "View guide", "ガイドを表示")
        )
    }
}
