package com.pixgo.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.ui.theme.PixGoTheme

@Composable
fun PixGoDialogSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    compactMaxWidth: Dp = Dp.Unspecified,
    content: @Composable () -> Unit
) {
    val layout = rememberPixGoAdaptiveLayout()
    val isCompact = layout.isCompact
    val shape = pixgoDialogShape(isCompact)
    val resolvedMaxWidth = if (maxWidth == Dp.Unspecified) layout.resolutionTheme.cardMaxWidth else maxWidth
    val resolvedCompactMaxWidth = if (compactMaxWidth == Dp.Unspecified) layout.resolutionTheme.cardMaxWidth else compactMaxWidth

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PixGoTheme.extendedColors.surfaceScrim)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onDismissRequest() })
                    },
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = modifier
                        .pixgoSafeHorizontalInsets()
                        .padding(
                            start = if (isCompact) layout.pagePadding else PixGoSpacing.large,
                            end = if (isCompact) layout.pagePadding else PixGoSpacing.large
                        )
                        .widthIn(max = if (isCompact) resolvedCompactMaxWidth else resolvedMaxWidth)
                        .fillMaxWidth(),
                    shape = shape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isCompact) 0.dp else 12.dp)
                ) {
                    Box(modifier = Modifier.clip(shape)) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
fun PixGoAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    compactMaxWidth: Dp = Dp.Unspecified,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null
) {
    val layout = rememberPixGoAdaptiveLayout()
    val isCompact = layout.isCompact
    val resolvedMaxWidth = if (maxWidth == Dp.Unspecified) layout.resolutionTheme.cardMaxWidth else maxWidth
    val resolvedCompactMaxWidth = if (compactMaxWidth == Dp.Unspecified) layout.resolutionTheme.cardMaxWidth else compactMaxWidth

    PixGoDialogSurface(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        maxWidth = resolvedMaxWidth,
        compactMaxWidth = resolvedCompactMaxWidth
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DialogAccentBar()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isCompact) PixGoSpacing.extraLarge else PixGoSpacing.doubleExtraLarge,
                        vertical = PixGoSpacing.extraLarge
                    ),
                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)
            ) {
                title?.let {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(PixGoSpacing.mediumLarge))
                        ProvideTextStyle(MaterialTheme.typography.titleLarge) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                                Box(modifier = Modifier.weight(1f)) {
                                    it()
                                }
                            }
                        }
                    }
                }
                text?.let {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(
                                max = layout.dialogMaxHeight(
                                    fraction = if (isCompact) 0.42f else 0.48f,
                                    minHeight = if (isCompact) 168.dp else 200.dp,
                                    verticalMargin = 160.dp
                                )
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                            .border(
                                BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
                                ),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(
                                horizontal = PixGoSpacing.large,
                                vertical = PixGoSpacing.mediumLarge
                            )
                    ) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                                it()
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = PixGoSpacing.extraSmall),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        PixGoSpacing.smallMedium,
                        Alignment.CenterHorizontally
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

@Composable
fun PixGoDialogPrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    HapticFilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.widthIn(min = 96.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.36f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
        )
    ) {
        Text(text)
    }
}

@Composable
fun PixGoDialogSecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    HapticTextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.widthIn(min = 82.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
        )
    ) {
        Text(text)
    }
}

@Composable
fun PixGoDialogDestructiveAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    HapticFilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.widthIn(min = 96.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            disabledContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.44f),
            disabledContentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.68f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
        )
    ) {
        Text(text)
    }
}

@Composable
fun PixGoDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    minWidth: Dp = 176.dp,
    offset: DpOffset = DpOffset(0.dp, PixGoSpacing.smallMedium),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = minWidth),
        offset = offset,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
        ),
        content = content
    )
}

@Composable
private fun DialogAccentBar() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            )
    )
}

private fun pixgoDialogShape(isCompact: Boolean): RoundedCornerShape {
    return RoundedCornerShape(28.dp)
}
