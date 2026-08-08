package com.pixgo.app.ui.theme

import androidx.compose.ui.graphics.Color

data class MorandiThemePreset(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val nameJa: String = nameZh,
    val primary: Color,
    val primarySoft: Color,
    val secondary: Color,
    val secondarySoft: Color,
    val tertiary: Color,
    val tertiarySoft: Color,
    val surface: Color,
    val surfaceBright: Color,
    val surfaceMuted: Color,
    val ink: Color,
    val inkSoft: Color,
    val outline: Color,
    val error: Color,
    val errorSoft: Color
)

val MorandiThemePresets = listOf(

    MorandiThemePreset(
        id = "amber",
        nameZh = "琥珀",
        nameEn = "Amber",
        nameJa = "アンバー",
        primary = Color(0xFFB5A27A),
        primarySoft = Color(0xFFF5EDDB),
        secondary = Color(0xFF9E8B7A),
        secondarySoft = Color(0xFFEDE4D8),
        tertiary = Color(0xFF8A9488),
        tertiarySoft = Color(0xFFE3ECE2),
        surface = Color(0xFFF5F0E6),
        surfaceBright = Color(0xFFFDFBF4),
        surfaceMuted = Color(0xFFE6DCD0),
        ink = Color(0xFF3E3A32),
        inkSoft = Color(0xFF6B6458),
        outline = Color(0xFFAEA590),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "fog_blue",
        nameZh = "雾蓝",
        nameEn = "Fog Blue",
        nameJa = "フォッグブルー",
        primary = Color(0xFF8A9BAE),
        primarySoft = Color(0xFFE4EBF2),
        secondary = Color(0xFFA5998E),
        secondarySoft = Color(0xFFF0E8E0),
        tertiary = Color(0xFF9E8B9E),
        tertiarySoft = Color(0xFFEDE4ED),
        surface = Color(0xFFF0F1F4),
        surfaceBright = Color(0xFFF9FAFB),
        surfaceMuted = Color(0xFFDDE1E6),
        ink = Color(0xFF363B40),
        inkSoft = Color(0xFF5F666E),
        outline = Color(0xFF9EA6B0),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "rose",
        nameZh = "玫瑰",
        nameEn = "Rose",
        nameJa = "ローズ",
        primary = Color(0xFFB6938D),
        primarySoft = Color(0xFFF6E2DE),
        secondary = Color(0xFFC4A882),
        secondarySoft = Color(0xFFF5E8D4),
        tertiary = Color(0xFF9E8B9E),
        tertiarySoft = Color(0xFFEDE4ED),
        surface = Color(0xFFF6F0EE),
        surfaceBright = Color(0xFFFDF9F8),
        surfaceMuted = Color(0xFFE9DFDB),
        ink = Color(0xFF3F3837),
        inkSoft = Color(0xFF6A5F5D),
        outline = Color(0xFFAC9E9C),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "sage",
        nameZh = "鼠尾草",
        nameEn = "Sage",
        nameJa = "セージ",
        primary = Color(0xFF7E9480),
        primarySoft = Color(0xFFE7EFE5),
        secondary = Color(0xFFA58F82),
        secondarySoft = Color(0xFFF0E3DB),
        tertiary = Color(0xFFB6938D),
        tertiarySoft = Color(0xFFF6E2DE),
        surface = Color(0xFFF6F1EA),
        surfaceBright = Color(0xFFFDF9F4),
        surfaceMuted = Color(0xFFE9E1D8),
        ink = Color(0xFF3F3B37),
        inkSoft = Color(0xFF6A655F),
        outline = Color(0xFFACA59C),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "lavender",
        nameZh = "薰衣草",
        nameEn = "Lavender",
        nameJa = "ラベンダー",
        primary = Color(0xFF9E8B9E),
        primarySoft = Color(0xFFEDE4ED),
        secondary = Color(0xFF8A9BAE),
        secondarySoft = Color(0xFFE4EBF2),
        tertiary = Color(0xFFB6938D),
        tertiarySoft = Color(0xFFF6E2DE),
        surface = Color(0xFFF2F0F4),
        surfaceBright = Color(0xFFFBF9FC),
        surfaceMuted = Color(0xFFE0DCE4),
        ink = Color(0xFF3A3640),
        inkSoft = Color(0xFF645E6E),
        outline = Color(0xFFA49EB0),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "slate",
        nameZh = "石板",
        nameEn = "Slate",
        nameJa = "スレート",
        primary = Color(0xFF788892),
        primarySoft = Color(0xFFE0E7EA),
        secondary = Color(0xFF9A8F84),
        secondarySoft = Color(0xFFEDE5DD),
        tertiary = Color(0xFF8D849B),
        tertiarySoft = Color(0xFFE6E1ED),
        surface = Color(0xFFF0F2F2),
        surfaceBright = Color(0xFFFAFBFB),
        surfaceMuted = Color(0xFFDCE2E3),
        ink = Color(0xFF343B3E),
        inkSoft = Color(0xFF5D666A),
        outline = Color(0xFF9AA5A8),
        error = Color(0xFFB17A74),
        errorSoft = Color(0xFFF8DEDA)
    ),


    MorandiThemePreset(
        id = "clay",
        nameZh = "陶土",
        nameEn = "Clay",
        nameJa = "クレイ",
        primary = Color(0xFFA98275),
        primarySoft = Color(0xFFF0DED8),
        secondary = Color(0xFF8D8F7A),
        secondarySoft = Color(0xFFE5E6D8),
        tertiary = Color(0xFF8F9AA3),
        tertiarySoft = Color(0xFFE2E8EB),
        surface = Color(0xFFF4EEE9),
        surfaceBright = Color(0xFFFCF8F5),
        surfaceMuted = Color(0xFFE4D9D1),
        ink = Color(0xFF403833),
        inkSoft = Color(0xFF6C6059),
        outline = Color(0xFFA99B93),
        error = Color(0xFFB16F6A),
        errorSoft = Color(0xFFF7DCD8)
    )
)

fun findPresetById(id: String): MorandiThemePreset {
    return MorandiThemePresets.find { it.id == id } ?: MorandiThemePresets.first()
}

enum class ThemeCategory {
    WARM,
    COOL,
    NEUTRAL,
}

fun MorandiThemePreset.getCategory(): ThemeCategory {
    return when (id) {
        "amber", "rose", "clay" -> ThemeCategory.WARM
        "fog_blue", "slate" -> ThemeCategory.COOL
        else -> ThemeCategory.NEUTRAL
    }
}
