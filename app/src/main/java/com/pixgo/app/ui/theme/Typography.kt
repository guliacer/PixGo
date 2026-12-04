package com.pixgo.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Native multilingual type keeps Chinese/Japanese glyphs and user font scaling intact.
private fun studioType(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = weight, fontSize = size.sp,
    lineHeight = line.sp, letterSpacing = 0.sp
)

val PixGoTypography = Typography(
    displayLarge = studioType(48, 56, FontWeight.Bold),
    displayMedium = studioType(40, 48, FontWeight.Bold),
    displaySmall = studioType(34, 42, FontWeight.Bold),
    headlineLarge = studioType(32, 40, FontWeight.Bold),
    headlineMedium = studioType(26, 34, FontWeight.SemiBold),
    headlineSmall = studioType(22, 30, FontWeight.SemiBold),
    titleLarge = studioType(21, 28, FontWeight.SemiBold),
    titleMedium = studioType(16, 24, FontWeight.SemiBold),
    titleSmall = studioType(14, 21, FontWeight.Medium),
    bodyLarge = studioType(16, 25),
    bodyMedium = studioType(14, 22),
    bodySmall = studioType(12, 18),
    labelLarge = studioType(14, 20, FontWeight.Medium),
    labelMedium = studioType(12, 18, FontWeight.Medium),
    labelSmall = studioType(11, 16, FontWeight.Medium)
)
