package com.pixgo.app.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext

@Composable
fun PixGoTheme(
    themePresetId: String = "sage",
    customPrimaryHue: Float = 120f,
    customPrimarySat: Float = 0.25f,
    customSecondaryHue: Float = 30f,
    customSecondarySat: Float = 0.20f,
    customTertiaryHue: Float = 15f,
    customTertiarySat: Float = 0.18f,
    customAccentStrength: Float = 1.0f,
    customSurfaceHue: Float = 32f,
    customSurfaceWarmth: Float = 0.08f,
    customToneDepth: Float = 0.18f,
    customSurfaceLift: Float = 0.80f,
    themeShape: String = "soft",
    darkMode: String = "system",
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (darkMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val colorScheme = resolveColorScheme(
        themePresetId = themePresetId,
        customPrimaryHue = customPrimaryHue,
        customPrimarySat = customPrimarySat,
        customSecondaryHue = customSecondaryHue,
        customSecondarySat = customSecondarySat,
        customTertiaryHue = customTertiaryHue,
        customTertiarySat = customTertiarySat,
        customAccentStrength = customAccentStrength,
        customSurfaceHue = customSurfaceHue,
        customSurfaceWarmth = customSurfaceWarmth,
        customToneDepth = customToneDepth,
        customSurfaceLift = customSurfaceLift,
        useDarkTheme = useDarkTheme,
        useDynamicColor = useDynamicColor,
        context = context
    )

    val extendedColors = (if (useDarkTheme) darkExtendedColors else lightExtendedColors).copy(
        ftpAccent = colorScheme.primary,
        ftpOnAccent = colorScheme.onPrimary,
        ftpPageBackground = colorScheme.background,
        ftpPageBackgroundEnd = colorScheme.background,
        ftpCardContainer = colorScheme.surface,
        ftpStatusContainer = colorScheme.surfaceContainerLow,
        ftpGalleryContainer = colorScheme.surface,
        ftpWaterDropProgress = colorScheme.primary
    )

    SideEffect {
        context.findComponentActivity()?.syncWithColorScheme(
            backgroundColor = colorScheme.background,
            useLightSystemBars = colorScheme.background.luminance() > 0.5f
        )
    }

    CompositionLocalProvider(LocalPixGoExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PixGoTypography,
            shapes = pixgoShapes(themeShape),
            content = content
        )
    }
}

@Composable
private fun resolveColorScheme(
    themePresetId: String,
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
    useDarkTheme: Boolean,
    useDynamicColor: Boolean,
    context: Context
): androidx.compose.material3.ColorScheme {
    if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }

    return if (themePresetId == "custom") {
        if (useDarkTheme) {
            buildCustomDarkColorScheme(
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
                surfaceLift = customSurfaceLift
            )
        } else {
            buildCustomLightColorScheme(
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
                surfaceLift = customSurfaceLift
            )
        }
    } else {
        val preset = findPresetById(themePresetId)
        if (useDarkTheme) presetToDarkColorScheme(preset) else presetToLightColorScheme(preset)
    }
}

private fun presetToLightColorScheme(preset: MorandiThemePreset) = androidx.compose.material3.lightColorScheme(
    primary = preset.primary,
    onPrimary = if (contrastRatio(preset.primary, preset.surfaceBright) >= 4.5) preset.surfaceBright else preset.ink,
    primaryContainer = preset.primarySoft,
    onPrimaryContainer = preset.ink,
    secondary = preset.secondary,
    onSecondary = if (contrastRatio(preset.secondary, preset.surfaceBright) >= 4.5) preset.surfaceBright else preset.ink,
    secondaryContainer = preset.secondarySoft,
    onSecondaryContainer = preset.ink,
    tertiary = preset.tertiary,
    onTertiary = if (contrastRatio(preset.tertiary, preset.surfaceBright) >= 4.5) preset.surfaceBright else preset.ink,
    tertiaryContainer = preset.tertiarySoft,
    onTertiaryContainer = preset.ink,
    error = preset.error,
    onError = preset.surfaceBright,
    errorContainer = preset.errorSoft,
    onErrorContainer = preset.ink,
    background = preset.surface,
    onBackground = preset.ink,
    surface = preset.surfaceBright,
    surfaceContainerLowest = preset.surfaceBright,
    surfaceContainerLow = lerp(preset.surfaceBright, preset.surface, 0.45f),
    surfaceContainer = preset.surfaceBright,
    surfaceContainerHigh = lerp(preset.surfaceBright, preset.surfaceMuted, 0.40f),
    surfaceContainerHighest = preset.surfaceMuted,
    onSurface = preset.ink,
    surfaceVariant = preset.surfaceMuted,
    onSurfaceVariant = preset.inkSoft,
    outline = preset.outline,
    outlineVariant = preset.surfaceMuted,
    inverseSurface = preset.ink,
    inverseOnSurface = preset.surfaceBright,
    inversePrimary = preset.primarySoft
)

private fun presetToDarkColorScheme(preset: MorandiThemePreset) = darkColorScheme(
    primary = preset.primarySoft,
    onPrimary = preset.ink,
    primaryContainer = darken(preset.primary, 0.35f),
    onPrimaryContainer = preset.surfaceBright,
    secondary = preset.secondarySoft,
    onSecondary = preset.ink,
    secondaryContainer = darken(preset.secondary, 0.35f),
    onSecondaryContainer = preset.surfaceBright,
    tertiary = preset.tertiarySoft,
    onTertiary = preset.ink,
    tertiaryContainer = darken(preset.tertiary, 0.35f),
    onTertiaryContainer = preset.surfaceBright,
    error = preset.errorSoft,
    onError = preset.ink,
    errorContainer = darken(preset.error, 0.35f),
    onErrorContainer = preset.surfaceBright,
    background = darken(preset.surface, 0.85f),
    onBackground = preset.surfaceBright,
    surface = darken(preset.surface, 0.80f),
    surfaceContainerLowest = darken(preset.surface, 0.88f),
    surfaceContainerLow = darken(preset.surface, 0.82f),
    surfaceContainer = darken(preset.surface, 0.80f),
    surfaceContainerHigh = darken(preset.surface, 0.76f),
    surfaceContainerHighest = darken(preset.surface, 0.72f),
    onSurface = preset.surfaceBright,
    surfaceVariant = darken(preset.surfaceMuted, 0.70f),
    onSurfaceVariant = preset.outline,
    outline = preset.inkSoft,
    outlineVariant = darken(preset.surfaceMuted, 0.70f),
    inverseSurface = preset.surfaceBright,
    inverseOnSurface = preset.ink,
    inversePrimary = preset.primary
)

private fun buildCustomLightColorScheme(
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
): androidx.compose.material3.ColorScheme {
    val accentScale = accentStrength.coerceIn(0.65f, 1.45f)
    val primaryAccentSat = (primarySat * accentScale).coerceIn(0f, 0.78f)
    val secondaryAccentSat = (secondarySat * accentScale).coerceIn(0f, 0.78f)
    val tertiaryAccentSat = (tertiarySat * accentScale).coerceIn(0f, 0.78f)
    val cardLift = surfaceLift.coerceIn(0f, 1f)
    val primaryColor = hsvColor(primaryHue, primaryAccentSat, (0.55f + accentScale * 0.04f).coerceIn(0.54f, 0.66f))
    val secondaryColor = hsvColor(secondaryHue, secondaryAccentSat, (0.60f + accentScale * 0.04f).coerceIn(0.58f, 0.70f))
    val tertiaryColor = hsvColor(tertiaryHue, tertiaryAccentSat, (0.63f + accentScale * 0.04f).coerceIn(0.60f, 0.72f))
    val surface = hsvColor(
        surfaceHue,
        surfaceWarmth,
        (0.92f + cardLift * 0.06f - toneDepth * 0.06f).coerceIn(0.88f, 0.98f)
    )
    val surfaceBright = hsvColor(surfaceHue, surfaceWarmth * 0.45f, (0.965f + cardLift * 0.03f).coerceIn(0.96f, 0.998f))
    val surfaceMuted = hsvColor(
        surfaceHue,
        (surfaceWarmth + toneDepth * 0.18f).coerceIn(0f, 0.32f),
        (0.90f + cardLift * 0.04f - toneDepth * 0.16f).coerceIn(0.82f, 0.95f)
    )
    val ink = hsvColor(surfaceHue, 0.14f, 0.24f)
    val inkSoft = hsvColor(surfaceHue, 0.10f, 0.42f)
    val outline = hsvColor(surfaceHue, 0.10f, 0.68f)
    val onPrimary = if (contrastRatio(primaryColor, surfaceBright) >= 4.5) surfaceBright else ink
    val onSecondary = if (contrastRatio(secondaryColor, surfaceBright) >= 4.5) surfaceBright else ink
    val onTertiary = if (contrastRatio(tertiaryColor, surfaceBright) >= 4.5) surfaceBright else ink

    return androidx.compose.material3.lightColorScheme(
        primary = primaryColor,
        onPrimary = onPrimary,
        primaryContainer = hsvColor(primaryHue, primaryAccentSat * 0.5f, 0.93f),
        onPrimaryContainer = ink,
        secondary = secondaryColor,
        onSecondary = onSecondary,
        secondaryContainer = hsvColor(secondaryHue, secondaryAccentSat * 0.55f, 0.93f),
        onSecondaryContainer = ink,
        tertiary = tertiaryColor,
        onTertiary = onTertiary,
        tertiaryContainer = hsvColor(tertiaryHue, tertiaryAccentSat * 0.55f, 0.94f),
        onTertiaryContainer = ink,
        error = Color(0xFFB17A74),
        onError = surfaceBright,
        errorContainer = Color(0xFFF8DEDA),
        onErrorContainer = ink,
        background = surface,
        onBackground = ink,
        surface = surfaceBright,
        onSurface = ink,
        surfaceVariant = surfaceMuted,
        onSurfaceVariant = inkSoft,
        outline = outline,
        outlineVariant = surfaceMuted,
        inverseSurface = ink,
        inverseOnSurface = surfaceBright,
        inversePrimary = hsvColor(primaryHue, primaryAccentSat * 0.5f, 0.93f)
    )
}

private fun buildCustomDarkColorScheme(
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
): androidx.compose.material3.ColorScheme {
    val accentScale = accentStrength.coerceIn(0.65f, 1.45f)
    val cardLift = surfaceLift.coerceIn(0f, 1f)
    val primaryAccentSat = (primarySat * accentScale).coerceIn(0f, 0.78f)
    val secondaryAccentSat = (secondarySat * accentScale).coerceIn(0f, 0.78f)
    val tertiaryAccentSat = (tertiarySat * accentScale).coerceIn(0f, 0.78f)
    val surfaceSat = (surfaceWarmth * 0.55f).coerceIn(0f, 0.18f)
    val background = hsvColor(surfaceHue, surfaceSat, (0.08f + cardLift * 0.04f + toneDepth * 0.03f).coerceIn(0.08f, 0.17f))
    val surface = hsvColor(surfaceHue, surfaceSat, (0.11f + cardLift * 0.06f + toneDepth * 0.04f).coerceIn(0.11f, 0.24f))
    val surfaceVariant = hsvColor(surfaceHue, (surfaceSat + toneDepth * 0.12f).coerceIn(0f, 0.28f), (0.18f + cardLift * 0.07f + toneDepth * 0.05f).coerceIn(0.18f, 0.35f))
    val onSurface = hsvColor(surfaceHue, surfaceWarmth * 0.35f, 0.96f)
    val onSurfaceVariant = hsvColor(surfaceHue, surfaceWarmth * 0.40f, 0.72f)

    return darkColorScheme(
        primary = hsvColor(primaryHue, primaryAccentSat * 0.5f, 0.93f),
        onPrimary = Color(0xFF3F3B37),
        primaryContainer = hsvColor(primaryHue, primaryAccentSat, 0.35f),
        onPrimaryContainer = onSurface,
        secondary = hsvColor(secondaryHue, secondaryAccentSat * 0.55f, 0.93f),
        onSecondary = Color(0xFF3F3B37),
        secondaryContainer = hsvColor(secondaryHue, secondaryAccentSat, 0.35f),
        onSecondaryContainer = onSurface,
        tertiary = hsvColor(tertiaryHue, tertiaryAccentSat * 0.55f, 0.94f),
        onTertiary = Color(0xFF3F3B37),
        tertiaryContainer = hsvColor(tertiaryHue, tertiaryAccentSat, 0.35f),
        onTertiaryContainer = onSurface,
        error = Color(0xFFF8DEDA),
        onError = Color(0xFF3F3B37),
        errorContainer = Color(0xFFB17A74),
        onErrorContainer = onSurface,
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = hsvColor(surfaceHue, surfaceWarmth * 0.35f, 0.46f),
        outlineVariant = surfaceVariant,
        inverseSurface = onSurface,
        inverseOnSurface = Color(0xFF3F3B37),
        inversePrimary = hsvColor(primaryHue, primaryAccentSat, 0.6f)
    )
}

private fun hsvColor(h: Float, s: Float, v: Float): Color {
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
}

private fun darken(color: Color, factor: Float): Color {
    val r = (color.red * (1f - factor)).coerceIn(0f, 1f)
    val g = (color.green * (1f - factor)).coerceIn(0f, 1f)
    val b = (color.blue * (1f - factor)).coerceIn(0f, 1f)
    return Color(r, g, b, color.alpha)
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? {
    return when (this) {
        is ComponentActivity -> this
        is ContextWrapper -> baseContext.findComponentActivity()
        else -> null
    }
}

private fun ComponentActivity.syncWithColorScheme(
    backgroundColor: Color,
    useLightSystemBars: Boolean
) {
    window.decorView.setBackgroundColor(backgroundColor.toArgb())
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(
            lightScrim = Color.Transparent.toArgb(),
            darkScrim = Color.Transparent.toArgb(),
            detectDarkMode = { !useLightSystemBars }
        ),
        navigationBarStyle = SystemBarStyle.auto(
            lightScrim = Color.Transparent.toArgb(),
            darkScrim = Color.Transparent.toArgb(),
            detectDarkMode = { !useLightSystemBars }
        )
    )
    window.isNavigationBarContrastEnforced = false
}

private fun luminance(color: Color): Float {
    val r = if (color.red <= 0.03928f) color.red / 12.92f else ((color.red + 0.055f) / 1.055f).let { it * it * it }
    val g = if (color.green <= 0.03928f) color.green / 12.92f else ((color.green + 0.055f) / 1.055f).let { it * it * it }
    val b = if (color.blue <= 0.03928f) color.blue / 12.92f else ((color.blue + 0.055f) / 1.055f).let { it * it * it }
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

private fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = luminance(foreground)
    val l2 = luminance(background)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}
