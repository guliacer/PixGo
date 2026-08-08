package com.pixgo.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
fun CustomThemeDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    primaryHue: Float,
    primarySat: Float,
    secondaryHue: Float,
    secondarySat: Float,
    tertiaryHue: Float,
    tertiarySat: Float,
    accentStrength: Float,
    surfaceHue: Float,
    surfaceWarmth: Float,
    toneDepth: Float,
    surfaceLift: Float,
    onSave: (
        primaryHue: Float,
        primarySat: Float,
        secondaryHue: Float,
        secondarySat: Float,
        tertiaryHue: Float,
        tertiarySat: Float,
        accentStrength: Float,
        surfaceHue: Float,
        surfaceWarmth: Float,
        toneDepth: Float,
        surfaceLift: Float
    ) -> Unit,
    recipes: List<CustomThemeRecipe> = emptyList(),
    onRecipeSelect: (CustomThemeRecipe) -> Unit = {}
) {

    var tempPrimaryHue by remember(visible) { mutableStateOf(primaryHue) }
    var tempPrimarySat by remember(visible) { mutableStateOf(primarySat) }
    var tempSecondaryHue by remember(visible) { mutableStateOf(secondaryHue) }
    var tempSecondarySat by remember(visible) { mutableStateOf(secondarySat) }
    var tempTertiaryHue by remember(visible) { mutableStateOf(tertiaryHue) }
    var tempTertiarySat by remember(visible) { mutableStateOf(tertiarySat) }
    var tempAccentStrength by remember(visible) { mutableStateOf(accentStrength) }
    var tempSurfaceHue by remember(visible) { mutableStateOf(surfaceHue) }
    var tempSurfaceWarmth by remember(visible) { mutableStateOf(surfaceWarmth) }
    var tempToneDepth by remember(visible) { mutableStateOf(toneDepth) }
    var tempSurfaceLift by remember(visible) { mutableStateOf(surfaceLift) }


    val previewColors = remember(
        tempPrimaryHue, tempPrimarySat, tempSecondaryHue, tempSecondarySat,
        tempTertiaryHue, tempTertiarySat, tempAccentStrength,
        tempSurfaceHue, tempSurfaceWarmth, tempToneDepth, tempSurfaceLift
    ) {
        calculatePreviewColors(
            tempPrimaryHue, tempPrimarySat,
            tempSecondaryHue, tempSecondarySat,
            tempTertiaryHue, tempTertiarySat,
            tempAccentStrength,
            tempSurfaceHue, tempSurfaceWarmth,
            tempToneDepth, tempSurfaceLift
        )
    }
    val adjustmentScrollState = rememberScrollState()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessHigh)) +
                scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessHigh)) +
               scaleOut(targetScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    ) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.85f)
                    .testTag(PixGoTestTags.SETTINGS_CUSTOM_THEME_DIALOG),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {

                    DialogHeader(
                        onDismiss = onDismiss
                    )

                    ThemePreviewButtons(
                        primary = previewColors.primary,
                        secondary = previewColors.secondary,
                        tertiary = previewColors.tertiary,
                        surface = previewColors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                            .testTag(PixGoTestTags.SETTINGS_CUSTOM_THEME_PREVIEW)
                    )


                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag(PixGoTestTags.SETTINGS_CUSTOM_THEME_SCROLL)
                                .verticalScroll(adjustmentScrollState)
                                .padding(end = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {

                            if (recipes.isNotEmpty()) {
                                ThemeRecipeChips(
                                    recipes = recipes,
                                    onRecipeSelect = { recipe ->
                                        tempPrimaryHue = recipe.primaryHue
                                        tempPrimarySat = recipe.primarySat
                                        tempSecondaryHue = recipe.secondaryHue
                                        tempSecondarySat = recipe.secondarySat
                                        tempTertiaryHue = recipe.tertiaryHue
                                        tempTertiarySat = recipe.tertiarySat
                                        tempSurfaceHue = recipe.surfaceHue
                                        tempSurfaceWarmth = recipe.surfaceWarmth
                                        tempToneDepth = recipe.toneDepth
                                        tempAccentStrength = recipe.accentStrength
                                        tempSurfaceLift = recipe.surfaceLift
                                        onRecipeSelect(recipe)
                                    }
                                )
                            }


                            ThemeAdjustmentSection(
                                title = localizedText("主色调", "Primary", "プライマリ")
                            ) {
                                ColorSlider(
                                    label = localizedText("色相", "Hue", "色相"),
                                    value = tempPrimaryHue,
                                    onValueChange = { tempPrimaryHue = it },
                                    valueRange = 0f..360f,
                                    color = previewColors.primary,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("饱和度", "Saturation", "彩度"),
                                    value = tempPrimarySat,
                                    onValueChange = { tempPrimarySat = it },
                                    valueRange = 0f..1f,
                                    color = previewColors.primary,
                                    sliderColor = previewColors.primary
                                )
                            }


                            ThemeAdjustmentSection(
                                title = localizedText("次要色", "Secondary", "セカンダリ")
                            ) {
                                ColorSlider(
                                    label = localizedText("色相", "Hue", "色相"),
                                    value = tempSecondaryHue,
                                    onValueChange = { tempSecondaryHue = it },
                                    valueRange = 0f..360f,
                                    color = previewColors.secondary,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("饱和度", "Saturation", "彩度"),
                                    value = tempSecondarySat,
                                    onValueChange = { tempSecondarySat = it },
                                    valueRange = 0f..1f,
                                    color = previewColors.secondary,
                                    sliderColor = previewColors.primary
                                )
                            }


                            ThemeAdjustmentSection(
                                title = localizedText("第三色", "Tertiary", "ターシャリ")
                            ) {
                                ColorSlider(
                                    label = localizedText("色相", "Hue", "色相"),
                                    value = tempTertiaryHue,
                                    onValueChange = { tempTertiaryHue = it },
                                    valueRange = 0f..360f,
                                    color = previewColors.tertiary,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("饱和度", "Saturation", "彩度"),
                                    value = tempTertiarySat,
                                    onValueChange = { tempTertiarySat = it },
                                    valueRange = 0f..1f,
                                    color = previewColors.tertiary,
                                    sliderColor = previewColors.primary
                                )
                            }


                            ThemeAdjustmentSection(
                                title = localizedText("表面与氛围", "Surface & Tone", "サーフェスとトーン")
                            ) {
                                ColorSlider(
                                    label = localizedText("表面色相", "Surface Hue", "サーフェス色相"),
                                    value = tempSurfaceHue,
                                    onValueChange = { tempSurfaceHue = it },
                                    valueRange = 0f..360f,
                                    color = previewColors.surface,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("暖度", "Warmth", "暖かさ"),
                                    value = tempSurfaceWarmth,
                                    onValueChange = { tempSurfaceWarmth = it },
                                    valueRange = 0f..0.3f,
                                    color = previewColors.surface,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("色调深度", "Tone Depth", "トーン深度"),
                                    value = tempToneDepth,
                                    onValueChange = { tempToneDepth = it },
                                    valueRange = 0f..0.5f,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    sliderColor = previewColors.primary
                                )
                            }


                            ThemeAdjustmentSection(
                                title = localizedText("高级选项", "Advanced", "高度な設定")
                            ) {
                                ColorSlider(
                                    label = localizedText("强度", "Accent Strength", "アクセント強度"),
                                    value = tempAccentStrength,
                                    onValueChange = { tempAccentStrength = it },
                                    valueRange = 0.65f..1.45f,
                                    color = MaterialTheme.colorScheme.primary,
                                    sliderColor = previewColors.primary
                                )
                                ColorSlider(
                                    label = localizedText("亮度提升", "Surface Lift", "サーフェス上昇"),
                                    value = tempSurfaceLift,
                                    onValueChange = { tempSurfaceLift = it },
                                    valueRange = 0f..1f,
                                    color = MaterialTheme.colorScheme.surfaceTint,
                                    sliderColor = previewColors.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        DialogSliderPositionIndicator(
                            scrollState = adjustmentScrollState,
                            color = previewColors.primary,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .padding(vertical = 8.dp)
                        )
                    }


                    DialogActions(
                        onCancel = onDismiss,
                        onSave = {
                            onSave(
                                tempPrimaryHue, tempPrimarySat,
                                tempSecondaryHue, tempSecondarySat,
                                tempTertiaryHue, tempTertiarySat,
                                tempAccentStrength,
                                tempSurfaceHue, tempSurfaceWarmth,
                                tempToneDepth, tempSurfaceLift
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = localizedText("自定义主题", "Custom Theme", "カスタムテーマ"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = localizedText("调整颜色创建专属主题", "Adjust colors to create your theme", "色を調整して独自のテーマを作成"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThemePreviewButtons(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    surface: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText("预览效果", "Preview", "プレビュー"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            PreviewButton(
                modifier = Modifier.weight(1f),
                color = primary,
                label = localizedText("主色", "Primary", "主")
            )

            PreviewButton(
                modifier = Modifier.weight(1f),
                color = secondary,
                label = localizedText("次要", "Secondary", "次")
            )

            PreviewButton(
                modifier = Modifier.weight(1f),
                color = tertiary,
                label = localizedText("第三", "Tertiary", "三")
            )
        }
    }
}

@Composable
private fun PreviewButton(
    modifier: Modifier = Modifier,
    color: Color,
    label: String
) {
    Button(
        onClick = { },
        modifier = modifier.height(56.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color.White
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ThemeRecipeChips(
    recipes: List<CustomThemeRecipe>,
    onRecipeSelect: (CustomThemeRecipe) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = localizedText("快捷配方", "Quick Presets", "クイックプリセット"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            recipes.forEach { recipe ->
                RecipeChipButton(
                    label = recipe.labelZh,
                    onClick = { onRecipeSelect(recipe) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.RecipeChipButton(
    label: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .weight(1f)
            .height(34.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.48f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.52f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ThemeAdjustmentSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    color: Color,
    sliderColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.widthIn(min = 82.dp, max = 104.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        TransparentHslSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            color = sliderColor,
            modifier = Modifier.weight(1f)
        )

        Row(
            modifier = Modifier.width(60.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f), CircleShape)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = formatSliderValue(value, valueRange),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun TransparentHslSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val range = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((clampedValue - valueRange.start) / range).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.16f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "HslSliderThumbScale"
    )
    val thumbSize = 14.dp
    val visualThumbSize = thumbSize * thumbScale
    val thumbBorderColor = MaterialTheme.colorScheme.surface
    val thumbOutlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    val trackColor = themeProgressTrackColor(color)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clampedValue, valueRange)
                setProgress { targetValue ->
                    onValueChange(targetValue.coerceIn(valueRange.start, valueRange.endInclusive))
                    true
                }
            }
            .pointerInput(valueRange) {
                fun valueFromPosition(x: Float): Float {
                    val dragFraction = (x / size.width.toFloat()).coerceIn(0f, 1f)
                    return valueRange.start + dragFraction * range
                }

                awaitEachGesture {
                    val down = awaitFirstDown()
                    isDragging = true
                    onValueChange(valueFromPosition(down.position.x))

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            onValueChange(valueFromPosition(change.position.x))
                            change.consume()
                        }
                    } finally {
                        isDragging = false
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbOffset = (maxWidth - thumbSize) * fraction - (visualThumbSize - thumbSize) / 2

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(trackColor)
                .align(Alignment.CenterStart)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .clip(CircleShape)
                .background(color)
                .align(Alignment.CenterStart)
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(visualThumbSize)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, thumbBorderColor, CircleShape)
                .border(1.dp, thumbOutlineColor, CircleShape)
            )
    }
}

private fun formatSliderValue(value: Float, valueRange: ClosedFloatingPointRange<Float>): String {
    val range = valueRange.endInclusive - valueRange.start
    val pattern = if (range > 10f) "%.0f" else "%.2f"
    return java.lang.String.format(java.util.Locale.US, pattern, value)
}

@Composable
private fun DialogSliderPositionIndicator(
    scrollState: ScrollState,
    color: Color,
    modifier: Modifier = Modifier
) {
    val scrollFraction = if (scrollState.maxValue == 0) {
        0f
    } else {
        (scrollState.value / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
    }
    val trackColor = themeProgressTrackColor(color)
    val positionText = localizedText(
        "弹窗内滑条位置指示",
        "Dialog slider position indicator",
        "ダイアログ内スライダー位置インジケーター"
    )
    val stateText = localizedText(
        "当前位置 ${(scrollFraction * 100).toInt()}%",
        "Current position ${(scrollFraction * 100).toInt()}%",
        "現在位置 ${(scrollFraction * 100).toInt()}%"
    )

    BoxWithConstraints(
        modifier = modifier
            .width(28.dp)
            .height(176.dp)
            .testTag(PixGoTestTags.SETTINGS_CUSTOM_THEME_VERTICAL_PROGRESS)
            .semantics {
                contentDescription = positionText
                stateDescription = stateText
                progressBarRangeInfo = ProgressBarRangeInfo(scrollFraction, 0f..1f)
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val indicatorHeight = if (scrollState.maxValue == 0) maxHeight else 42.dp
        val indicatorOffset = (maxHeight - indicatorHeight) * scrollFraction

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(6.dp)
                .clip(CircleShape)
                .background(trackColor)
        )

        Box(
            modifier = Modifier
                .offset(y = indicatorOffset)
                .height(indicatorHeight)
                .width(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun DialogActions(
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = onSave,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = localizedText("保存", "Save", "保存"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun calculatePreviewColors(
    primaryHue: Float,
    primarySat: Float,
    secondaryHue: Float,
    secondarySat: Float,
    tertiaryHue: Float,
    tertiarySat: Float,
    accentStrength: Float,
    surfaceHue: Float,
    surfaceWarmth: Float,
    toneDepth: Float,
    surfaceLift: Float
): PreviewColors {
    val accentScale = accentStrength.coerceIn(0.65f, 1.45f)

    return PreviewColors(
        primary = Color(android.graphics.Color.HSVToColor(
            floatArrayOf(primaryHue, (primarySat * accentScale).coerceIn(0f, 0.78f), 0.6f)
        )),
        secondary = Color(android.graphics.Color.HSVToColor(
            floatArrayOf(secondaryHue, (secondarySat * accentScale).coerceIn(0f, 0.78f), 0.65f)
        )),
        tertiary = Color(android.graphics.Color.HSVToColor(
            floatArrayOf(tertiaryHue, (tertiarySat * accentScale).coerceIn(0f, 0.78f), 0.68f)
        )),
        surface = Color(android.graphics.Color.HSVToColor(
            floatArrayOf(surfaceHue, surfaceWarmth, (0.92f + surfaceLift * 0.06f).coerceIn(0.88f, 0.98f))
        ))
    )
}

private data class PreviewColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val surface: Color
)

@Composable
private fun themeProgressTrackColor(color: Color): Color {
    return color
        .copy(alpha = 0.14f)
        .compositeOver(MaterialTheme.colorScheme.surface)
}

data class CustomThemeRecipe(
    val labelZh: String,
    val labelEn: String,
    val labelJa: String = labelZh,
    val primaryHue: Float,
    val primarySat: Float,
    val secondaryHue: Float,
    val secondarySat: Float,
    val tertiaryHue: Float,
    val tertiarySat: Float,
    val surfaceHue: Float,
    val surfaceWarmth: Float,
    val toneDepth: Float,
    val accentStrength: Float,
    val surfaceLift: Float
)
