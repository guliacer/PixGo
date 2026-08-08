@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixgo.app.ui.components.CustomThemeDialog
import com.pixgo.app.ui.components.CustomThemeRecipe
import com.pixgo.app.ui.components.CustomThemeSwatch
import com.pixgo.app.ui.components.HapticSwitch
import com.pixgo.app.ui.components.ThemeSwatch
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.theme.MorandiThemePresets
import com.pixgo.app.ui.theme.PixGoSpacing

@Composable
internal fun ThemePresetSelector(
    currentPresetId: String,
    onPresetSelect: (String) -> Unit,
    customPrimaryHue: Float,
    customPrimarySat: Float,
    customSecondaryHue: Float,
    customSecondarySat: Float,
    customTertiaryHue: Float,
    customTertiarySat: Float,
    customAccentStrength: Float,
    customSurfaceHue: Float,
    customSurfaceWarmth: Float,
    customToneDepth: Float,
    customSurfaceLift: Float,
    themeShape: String,
    onCustomPrimaryHueChange: (Float) -> Unit,
    onCustomPrimarySatChange: (Float) -> Unit,
    onCustomSecondaryHueChange: (Float) -> Unit,
    onCustomSecondarySatChange: (Float) -> Unit,
    onCustomTertiaryHueChange: (Float) -> Unit,
    onCustomTertiarySatChange: (Float) -> Unit,
    onCustomAccentStrengthChange: (Float) -> Unit,
    onCustomSurfaceHueChange: (Float) -> Unit,
    onCustomSurfaceWarmthChange: (Float) -> Unit,
    onCustomToneDepthChange: (Float) -> Unit,
    onCustomSurfaceLiftChange: (Float) -> Unit,
    onThemeShapeChange: (String) -> Unit
) {
    val isEnglish = LocalAppLanguage.current == AppLanguage.ENGLISH
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val presetAccentDotSize = if (adaptiveLayout.isTabletTheme) 12.dp else 10.dp


    var showCustomDialog by remember { mutableStateOf(false) }

    val customRecipes = remember {
        listOf(
            CustomThemeRecipe(
                labelZh = "森林胶片",
                labelEn = "Forest film",
                labelJa = "フォレストフィルム",
                primaryHue = 118f,
                primarySat = 0.28f,
                secondaryHue = 32f,
                secondarySat = 0.18f,
                tertiaryHue = 190f,
                tertiarySat = 0.15f,
                surfaceHue = 42f,
                surfaceWarmth = 0.10f,
                toneDepth = 0.22f,
                accentStrength = 1.08f,
                surfaceLift = 0.78f
            ),
            CustomThemeRecipe(
                labelZh = "雾面器材",
                labelEn = "Misty gear",
                labelJa = "ミスティギア",
                primaryHue = 205f,
                primarySat = 0.24f,
                secondaryHue = 30f,
                secondarySat = 0.16f,
                tertiaryHue = 275f,
                tertiarySat = 0.14f,
                surfaceHue = 205f,
                surfaceWarmth = 0.05f,
                toneDepth = 0.16f,
                accentStrength = 0.95f,
                surfaceLift = 0.86f
            ),
            CustomThemeRecipe(
                labelZh = "暖白暗房",
                labelEn = "Warm darkroom",
                labelJa = "ウォームダークルーム",
                primaryHue = 16f,
                primarySat = 0.24f,
                secondaryHue = 85f,
                secondarySat = 0.16f,
                tertiaryHue = 205f,
                tertiarySat = 0.13f,
                surfaceHue = 34f,
                surfaceWarmth = 0.13f,
                toneDepth = 0.28f,
                accentStrength = 1.15f,
                surfaceLift = 0.72f
            )
        )
    }
    val applyRecipe: (CustomThemeRecipe) -> Unit = { recipe ->
        onPresetSelect("custom")
        onCustomPrimaryHueChange(recipe.primaryHue)
        onCustomPrimarySatChange(recipe.primarySat)
        onCustomSecondaryHueChange(recipe.secondaryHue)
        onCustomSecondarySatChange(recipe.secondarySat)
        onCustomTertiaryHueChange(recipe.tertiaryHue)
        onCustomTertiarySatChange(recipe.tertiarySat)
        onCustomSurfaceHueChange(recipe.surfaceHue)
        onCustomSurfaceWarmthChange(recipe.surfaceWarmth)
        onCustomToneDepthChange(recipe.toneDepth)
        onCustomAccentStrengthChange(recipe.accentStrength)
        onCustomSurfaceLiftChange(recipe.surfaceLift)
    }

    Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
        Text(
            localizedText("色彩主题", "Color theme", "カラーテーマ"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {

            CustomThemeSwatch(
                isSelected = currentPresetId == "custom",
                onClick = {
                    onPresetSelect("custom")
                    showCustomDialog = true
                },
                swatchSize = adaptiveTheme.themeSwatchSize
            )


            MorandiThemePresets.forEach { preset ->
                ThemeSwatch(
                    preset = preset,
                    isSelected = preset.id == currentPresetId,
                    onClick = { onPresetSelect(preset.id) },
                    swatchSize = adaptiveTheme.themeSwatchSize
                )
            }
        }
    }

    ThemeShapeSelector(
        currentShape = themeShape,
        onShapeChange = onThemeShapeChange
    )


    CustomThemeDialog(
        visible = showCustomDialog,
        onDismiss = { showCustomDialog = false },
        primaryHue = customPrimaryHue,
        primarySat = customPrimarySat,
        secondaryHue = customSecondaryHue,
        secondarySat = customSecondarySat,
        tertiaryHue = customTertiaryHue,
        tertiarySat = customTertiarySat,
        accentStrength = customAccentStrength,
        surfaceHue = customSurfaceHue,
        surfaceWarmth = customSurfaceWarmth,
        toneDepth = customToneDepth,
        surfaceLift = customSurfaceLift,
        onSave = { primaryHue, primarySat, secondaryHue, secondarySat,
                   tertiaryHue, tertiarySat, accentStrength,
                   surfaceHue, surfaceWarmth, toneDepth, surfaceLift ->
            onCustomPrimaryHueChange(primaryHue)
            onCustomPrimarySatChange(primarySat)
            onCustomSecondaryHueChange(secondaryHue)
            onCustomSecondarySatChange(secondarySat)
            onCustomTertiaryHueChange(tertiaryHue)
            onCustomTertiarySatChange(tertiarySat)
            onCustomAccentStrengthChange(accentStrength)
            onCustomSurfaceHueChange(surfaceHue)
            onCustomSurfaceWarmthChange(surfaceWarmth)
            onCustomToneDepthChange(toneDepth)
            onCustomSurfaceLiftChange(surfaceLift)
            showCustomDialog = false
        },
        recipes = customRecipes,
        onRecipeSelect = { recipe ->

        }
    )
}

@Composable
private fun CustomColorAdjustment(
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
    onPrimaryHueChange: (Float) -> Unit,
    onPrimarySatChange: (Float) -> Unit,
    onSecondaryHueChange: (Float) -> Unit,
    onSecondarySatChange: (Float) -> Unit,
    onTertiaryHueChange: (Float) -> Unit,
    onTertiarySatChange: (Float) -> Unit,
    onAccentStrengthChange: (Float) -> Unit,
    onSurfaceHueChange: (Float) -> Unit,
    onSurfaceWarmthChange: (Float) -> Unit,
    onToneDepthChange: (Float) -> Unit,
    onSurfaceLiftChange: (Float) -> Unit,
    recipes: List<CustomThemeRecipe>,
    onRecipeSelect: (CustomThemeRecipe) -> Unit,
    isEnglish: Boolean
) {
    val accentScale = accentStrength.coerceIn(0.65f, 1.45f)
    val customPrimary = Color(android.graphics.Color.HSVToColor(floatArrayOf(primaryHue, (primarySat * accentScale).coerceIn(0f, 0.78f), 0.6f)))
    val customSecondary = Color(android.graphics.Color.HSVToColor(floatArrayOf(secondaryHue, (secondarySat * accentScale).coerceIn(0f, 0.78f), 0.65f)))
    val customTertiary = Color(android.graphics.Color.HSVToColor(floatArrayOf(tertiaryHue, (tertiarySat * accentScale).coerceIn(0f, 0.78f), 0.68f)))
    val customSurface = Color(android.graphics.Color.HSVToColor(floatArrayOf(surfaceHue, surfaceWarmth, (0.92f + surfaceLift * 0.06f).coerceIn(0.88f, 0.98f))))
    val customMuted = Color(
        android.graphics.Color.HSVToColor(
            floatArrayOf(
                surfaceHue,
                (surfaceWarmth + toneDepth * 0.18f).coerceIn(0f, 0.32f),
                (0.90f + surfaceLift * 0.04f - toneDepth * 0.16f).coerceIn(0.82f, 0.95f)
            )
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            .padding(horizontal = PixGoSpacing.smallMedium, vertical = PixGoSpacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
    ) {
        CustomThemeRecipeRail(
            recipes = recipes,
            onRecipeSelect = onRecipeSelect,
            isEnglish = isEnglish
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            ColorSwatchBox(color = customPrimary, label = localizedText("主色", "Pri", "原色"))
            ColorSwatchBox(color = customSecondary, label = localizedText("辅色", "Sec", "副色"))
            ColorSwatchBox(color = customTertiary, label = localizedText("第三色", "Ter", "第三色"))
            ColorSwatchBox(color = customSurface, label = localizedText("底色", "Paper", "地色"))
            ColorSwatchBox(color = customMuted, label = localizedText("深度", "Depth", "深度"))
        }

        ColorSliderRow(
            label = localizedText("主色色相", "Primary hue", "原色色相"),
            value = primaryHue,
            onValueChange = onPrimaryHueChange,
            valueRange = 0f..360f
        )
        ColorSliderRow(
            label = localizedText("主色饱和度", "Primary saturation", "原色彩度"),
            value = primarySat,
            onValueChange = onPrimarySatChange,
            valueRange = 0f..0.6f
        )
        ColorSliderRow(
            label = localizedText("辅色色相", "Secondary hue", "副色色相"),
            value = secondaryHue,
            onValueChange = onSecondaryHueChange,
            valueRange = 0f..360f
        )
        ColorSliderRow(
            label = localizedText("辅色饱和度", "Secondary saturation", "副色彩度"),
            value = secondarySat,
            onValueChange = onSecondarySatChange,
            valueRange = 0f..0.6f
        )
        ColorSliderRow(
            label = localizedText("第三色色相", "Tertiary hue", "第三色色相"),
            value = tertiaryHue,
            onValueChange = onTertiaryHueChange,
            valueRange = 0f..360f
        )
        ColorSliderRow(
            label = localizedText("第三色饱和度", "Tertiary saturation", "第三色彩度"),
            value = tertiarySat,
            onValueChange = onTertiarySatChange,
            valueRange = 0f..0.6f
        )
        ColorSliderRow(
            label = localizedText("强调强度", "Accent strength", "アクセント強度"),
            value = accentStrength,
            onValueChange = onAccentStrengthChange,
            valueRange = 0.65f..1.45f
        )
        ColorSliderRow(
            label = localizedText("底色色相", "Paper hue", "地色色相"),
            value = surfaceHue,
            onValueChange = onSurfaceHueChange,
            valueRange = 0f..360f
        )
        ColorSliderRow(
            label = localizedText("底色暖度", "Paper warmth", "地色暖度"),
            value = surfaceWarmth,
            onValueChange = onSurfaceWarmthChange,
            valueRange = 0f..0.22f
        )
        ColorSliderRow(
            label = localizedText("色调深度", "Tone depth", "トーン深度"),
            value = toneDepth,
            onValueChange = onToneDepthChange,
            valueRange = 0f..0.45f
        )
        ColorSliderRow(
            label = localizedText("卡片亮度", "Card brightness", "カード明度"),
            value = surfaceLift,
            onValueChange = onSurfaceLiftChange,
            valueRange = 0f..1f
        )
    }
}

@Composable
private fun ThemeShapeSelector(
    currentShape: String,
    onShapeChange: (String) -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val optionShape = MaterialTheme.shapes.small
    val options = listOf(
        Triple("crisp", localizedText("利落", "Crisp", "シャープ"), localizedText("更紧凑的卡片边缘", "Tighter card edges", "よりタイトなカードエッジ")),
        Triple("soft", localizedText("柔和", "Soft", "ソフト"), localizedText("当前平衡圆角", "Current balanced radius", "バランスの取れた角丸")),
        Triple("round", localizedText("圆润", "Round", "ラウンド"), localizedText("更友好的触感", "Friendlier touch feel", "よりフレンドリーなタッチ感"))
    )

    Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
        Text(
            localizedText("界面圆角", "Interface corners", "インターフェースの角丸"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (value, label, helper) ->
                    val selected = currentShape == value
                    Column(
                        modifier = Modifier
                        .weight(1f)
                        .heightIn(min = adaptiveTheme.controlHeight)
                        .clip(optionShape)
                        .clickable { onShapeChange(value) }
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                        )
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                            shape = optionShape
                        )
                        .padding(
                            horizontal = adaptiveTheme.rowHorizontalPadding,
                            vertical = adaptiveTheme.rowVerticalPadding
                        ),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(PixGoSpacing.extraSmall))
                        Text(
                            text = helper,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.66f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
    }
}

@Composable
private fun CustomThemeRecipeRail(
    recipes: List<CustomThemeRecipe>,
    onRecipeSelect: (CustomThemeRecipe) -> Unit,
    isEnglish: Boolean
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.smallMedium)
    ) {
        recipes.forEach { recipe ->
            AssistChip(
                onClick = { onRecipeSelect(recipe) },
                label = { Text(when (LocalAppLanguage.current) {
                    AppLanguage.ENGLISH -> recipe.labelEn
                    AppLanguage.JAPANESE -> recipe.labelJa
                    AppLanguage.CHINESE -> recipe.labelZh
                }) },
                leadingIcon = {
                    Icon(
                        PixGoIcons.Palette,
                        contentDescription = null,
                        modifier = Modifier.size(PixGoIconDefaults.DefaultSize)
                    )
                }
            )
        }
    }
}

@Composable
private fun RowScope.ColorSwatchBox(color: Color, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(color)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()

    if (adaptiveLayout.isNarrowCompact) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CompactColorSlider(
                modifier = Modifier.fillMaxWidth(),
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = Modifier
                    .width(if (adaptiveLayout.isCompact) 82.dp else 112.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CompactColorSlider(
                modifier = Modifier.weight(1f),
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange
            )
        }
    }
}

@Composable
private fun CompactColorSlider(
    modifier: Modifier = Modifier,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>
) {
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val range = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((clampedValue - valueRange.start) / range).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val activeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
    val thumbColor = MaterialTheme.colorScheme.primary
    val thumbBorderColor = MaterialTheme.colorScheme.surface

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(18.dp)
            .pointerInput(valueRange) {
                fun valueFromPosition(x: Float): Float {
                    val dragFraction = (x / size.width.toFloat()).coerceIn(0f, 1f)
                    return valueRange.start + dragFraction * range
                }

                awaitEachGesture {
                    val down = awaitFirstDown()
                    onValueChange(valueFromPosition(down.position.x))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        onValueChange(valueFromPosition(change.position.x))
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbSize = 10.dp
        val trackHeight = 4.dp
        val thumbOffset = (maxWidth - thumbSize) * fraction

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(trackColor)
        )
        Box(
            modifier = Modifier
                .width(maxWidth * fraction)
                .height(trackHeight)
                .clip(CircleShape)
                .background(activeColor)
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor)
                .border(1.dp, thumbBorderColor, CircleShape)
        )
    }
}

@Composable
internal fun DarkModeAndDynamicColorPanel(
    darkMode: String,
    onDarkModeChange: (String) -> Unit,
    useDynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit
) {
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val adaptiveTheme = adaptiveLayout.resolutionTheme
    val settingIconSize = settingsFramedIconSize(adaptiveTheme.iconContainerSize)
    val panelShape = MaterialTheme.shapes.medium
    val optionShape = MaterialTheme.shapes.small
    val darkModeOptions = listOf(
        Triple("system", PixGoIcons.AppearanceSystem, localizedText("跟随系统", "System", "システム")),
        Triple("light", PixGoIcons.AppearanceLight, localizedText("浅色", "Light", "ライト")),
        Triple("dark", PixGoIcons.AppearanceDark, localizedText("深色", "Dark", "ダーク"))
    )

    Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
        Text(
            localizedText("外观模式", "Appearance mode", "外観モード"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(panelShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(adaptiveTheme.rowHorizontalPadding)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(adaptiveTheme.controlGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    darkModeOptions.forEach { (value, icon, label) ->
                            val isSelected = darkMode == value
                            val chipScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.03f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "dmChip_$value"
                            )
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface,
                                animationSpec = tween(250),
                                label = "dmBg_$value"
                            )
                            val contentColor by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.primary,
                                animationSpec = tween(250),
                                label = "dmFg_$value"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .scale(chipScale)
                                    .heightIn(min = adaptiveTheme.controlHeight)
                                    .clip(optionShape)
                                    .clickable { onDarkModeChange(value) }
                                    .background(bgColor)
                                    .then(
                                        if (!isSelected) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                                shape = optionShape
                                            )
                                        } else Modifier
                                    )
                                    .padding(
                                        horizontal = PixGoSpacing.extraSmall,
                                        vertical = adaptiveTheme.rowVerticalPadding
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(PixGoSpacing.extraSmall)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(adaptiveTheme.menuIconSize),
                                    tint = contentColor
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = contentColor
                                )
                            }
                        }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(optionShape)
                        .clickable { onDynamicColorChange(!useDynamicColor) }
                        .padding(
                            horizontal = adaptiveTheme.rowHorizontalPadding,
                            vertical = adaptiveTheme.rowVerticalPadding
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dynIconBgColor = MaterialTheme.colorScheme.surfaceVariant
                    Box(
                        modifier = Modifier
                            .size(adaptiveTheme.iconContainerSize)
                            .clip(optionShape)
                            .background(dynIconBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            PixGoIcons.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(settingIconSize),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(adaptiveTheme.rowGap))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = if (adaptiveLayout.isNarrowCompact) 180.dp else 220.dp)
                    ) {
                        Text(
                            localizedText("动态取色", "Dynamic color", "ダイナミックカラー"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (useDynamicColor) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Text(
                            localizedText("从壁纸颜色生成主题", "Theme from wallpaper colors", "壁紙の色からテーマを生成"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                    Spacer(modifier = Modifier.width(adaptiveTheme.controlGap))
                    HapticSwitch(
                        checked = useDynamicColor,
                        onCheckedChange = onDynamicColorChange
                    )
                }
            }
        }
    }
}
