package com.pixgo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun PixGoActionLabel(
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val adaptiveTheme = rememberPixGoAdaptiveLayout().resolutionTheme
    val labelShape = MaterialTheme.shapes.small

    Box(
        modifier = modifier
            .height(adaptiveTheme.controlHeight)
            .widthIn(min = adaptiveTheme.actionLabelMinWidth)
            .clip(labelShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            .clickable { onClick() }
            .padding(horizontal = adaptiveTheme.actionLabelHorizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            actionLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
