package com.pixgo.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun homeActionButtonColors(
    lightContainerColor: Color,
    lightContentColor: Color,
    darkContainerColor: Color,
    darkContentColor: Color,
    disabledContainerAlpha: Float? = null,
    disabledContentAlpha: Float? = null
): ButtonColors {
    val backgroundColor = MaterialTheme.colorScheme.background
    val isDarkSurface = remember(backgroundColor) {
        backgroundColor.luminance() < 0.5f
    }
    val containerColor = if (isDarkSurface) darkContainerColor else lightContainerColor
    val contentColor = if (isDarkSurface) darkContentColor else lightContentColor
    val resolvedDisabledContainerAlpha = disabledContainerAlpha ?: if (isDarkSurface) 0.48f else 0.60f
    val resolvedDisabledContentAlpha = disabledContentAlpha ?: if (isDarkSurface) 0.58f else 0.70f

    return ButtonDefaults.buttonColors(
        containerColor = containerColor,
        contentColor = contentColor,
        disabledContainerColor = containerColor.copy(alpha = resolvedDisabledContainerAlpha),
        disabledContentColor = contentColor.copy(alpha = resolvedDisabledContentAlpha)
    )
}

@Composable
internal fun TipRow(
    icon: ImageVector,
    label: String,
    tip: String
) {
    Row(verticalAlignment = Alignment.Top) {
        HomeTransparentTipIcon(
            icon = icon,
            size = 28.dp
        )
        Spacer(modifier = Modifier.width(PixGoSpacing.medium))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = tip,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun HomeTransparentTipIcon(
    icon: ImageVector,
    size: Dp
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(size),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}
