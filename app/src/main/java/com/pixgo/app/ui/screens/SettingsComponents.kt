@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.data.DEFAULT_SAVE_PATH
import com.pixgo.app.ui.components.HapticSwitch
import com.pixgo.app.ui.components.HapticTextButton
import com.pixgo.app.ui.components.PixGoActionLabel
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme

    Card(
        modifier = Modifier
            .pixgoContentWidth(adaptiveTheme.cardMaxWidth)
            .padding(horizontal = adaptiveLayout.pagePadding),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        val accentBrush = Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
            )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = accentBrush,
                        size = Size(width = 4.dp.toPx(), height = size.height)
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp)
                    .padding(
                        horizontal = adaptiveTheme.sectionHorizontalPadding,
                        vertical = adaptiveTheme.sectionVerticalPadding
                    ),
                verticalArrangement = Arrangement.spacedBy(adaptiveTheme.sectionGap)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                content()
            }
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val settingIconSize = settingsFramedIconSize(adaptiveTheme.iconContainerSize)
    val rowShape = MaterialTheme.shapes.small
    val iconBgColor = MaterialTheme.colorScheme.surfaceVariant
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(rowShape)
        .clickable { onCheckedChange(!checked) }
        .padding(
            vertical = adaptiveTheme.rowVerticalPadding,
            horizontal = adaptiveTheme.rowHorizontalPadding
        )

    val iconBlock: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(adaptiveTheme.iconContainerSize)
                .clip(rowShape)
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(settingIconSize)
            )
        }
    }
    val textBlock: @Composable (Modifier) -> Unit = { textModifier ->
        Column(modifier = textModifier) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (checked) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = if (adaptiveLayout.isNarrowCompact) 3 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    val switchBlock: @Composable () -> Unit = {
        HapticSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        iconBlock()
        Spacer(modifier = Modifier.width(adaptiveTheme.rowGap))
        textBlock(Modifier.weight(1f))
        Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
        switchBlock()
    }
}

@Composable
internal fun SettingActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String? = null,
    iconTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val settingIconSize = settingsFramedIconSize(adaptiveTheme.iconContainerSize)
    val rowShape = MaterialTheme.shapes.small
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .clip(rowShape)
        .clickable { onClick() }
        .padding(
            vertical = adaptiveTheme.rowVerticalPadding,
            horizontal = adaptiveTheme.rowHorizontalPadding
        )

    val iconBlock: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(adaptiveTheme.iconContainerSize)
                .clip(rowShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (iconTint == androidx.compose.ui.graphics.Color.Unspecified) {
                    MaterialTheme.colorScheme.primary
                } else {
                    iconTint
                },
                modifier = Modifier.size(settingIconSize)
            )
        }
    }
    val textBlock: @Composable (Modifier) -> Unit = { textModifier ->
        Column(modifier = textModifier) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = if (adaptiveLayout.isNarrowCompact) 3 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        iconBlock()
        Spacer(modifier = Modifier.width(adaptiveTheme.rowGap))
        textBlock(Modifier.weight(1f))
        Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
        PixGoActionLabel(actionLabel = actionLabel, onClick = onClick)
    }
}

@Composable
internal fun <T> ChoiceChipGroup(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    horizontal: Boolean = false
) {
    val adaptiveTheme = rememberPixGoAdaptiveLayout().resolutionTheme
    val chipShape = MaterialTheme.shapes.small

    Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
        if (label.isNotBlank()) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (horizontal) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)
            ) {
                options.forEach { option ->
                    val isSelected = option == selected
                    val chipScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.02f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "chipScale"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .scale(chipScale)
                            .heightIn(min = adaptiveTheme.controlHeight)
                            .clip(chipShape)
                            .clickable { onSelect(option) }
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .then(
                                if (!isSelected) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                                        shape = chipShape
                                    )
                                } else Modifier
                            )
                            .padding(vertical = adaptiveTheme.rowVerticalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = optionLabel(option),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
                options.forEach { option ->
                    val isSelected = option == selected
                    val chipScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.01f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "chipScale"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(chipScale)
                            .heightIn(min = adaptiveTheme.controlHeight)
                            .clip(chipShape)
                            .clickable { onSelect(option) }
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else Color.Transparent
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                        shape = chipShape
                                    )
                                } else {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                        shape = chipShape
                                    )
                                }
                            )
                            .padding(
                                vertical = adaptiveTheme.rowVerticalPadding,
                                horizontal = adaptiveTheme.sectionHorizontalPadding
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                        }
                        Text(
                            text = optionLabel(option),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    dismissButtonTestTag: String? = null,
    testTag: String? = null
) {
    PixGoAlertDialog(
        onDismissRequest = onDismiss,
        modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.small)) {
                options.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) }
                        )
                        HapticTextButton(
                            onClick = { onSelect(option) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = optionLabel(option),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            PixGoDialogPrimaryAction(
                text = localizedText("关闭", "Close", "閉じる"),
                onClick = onDismiss,
                modifier = if (dismissButtonTestTag != null) {
                    Modifier.testTag(dismissButtonTestTag)
                } else {
                    Modifier
                }
            )
        }
    )
}

internal fun formatSavePathDisplay(
    path: String,
    internalStorageLabel: String,
    documentTreeLabel: String
): String {
    val normalizedPath = path.trim().ifBlank { DEFAULT_SAVE_PATH }
    if (!normalizedPath.startsWith("content://", ignoreCase = true)) {
        // 相对路径在 Android 上实际落到公共媒体目录（如 Pictures/Photo）
        val displayRelative = com.pixgo.app.core.file.FileSaveHelper.normalizePublicRelativeSavePath(
            normalizedPath.trimStart('/')
        )
        return if (normalizedPath.startsWith("/")) {
            normalizedPath
        } else {
            displayRelative
        }
    }

    val uri = Uri.parse(normalizedPath)
    val treeId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
    if (treeId.isNotBlank()) {
        val readableTreeId = treeId
            .removePrefix("primary:")
            .replace(':', '/')
            .trim('/')

        return if (treeId.startsWith("primary:")) {
            if (readableTreeId.isBlank()) internalStorageLabel else "$internalStorageLabel/$readableTreeId"
        } else {
            "$documentTreeLabel/$readableTreeId"
        }
    }

    return Uri.decode(uri.lastPathSegment ?: normalizedPath)
}
