package com.pixgo.app.ui.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String
) {
    CHINESE("zh", "简体中文", "Chinese"),
    ENGLISH("en", "English", "English"),
    JAPANESE("ja", "日本語", "Japanese");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: CHINESE
        }

        fun normalizeCode(code: String?): String {
            return fromCode(code).code
        }
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.CHINESE }

@Composable
fun ProvideAppLanguage(
    languageCode: String,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalAppLanguage provides AppLanguage.fromCode(languageCode),
        content = content
    )
}

@Composable
@ReadOnlyComposable
fun localizedText(chinese: String, english: String, japanese: String = chinese): String {
    return when (LocalAppLanguage.current) {
        AppLanguage.ENGLISH -> english
        AppLanguage.JAPANESE -> japanese
        AppLanguage.CHINESE -> chinese
    }
}

fun resolveText(language: AppLanguage, chinese: String, english: String, japanese: String = chinese): String {
    return when (language) {
        AppLanguage.ENGLISH -> english
        AppLanguage.JAPANESE -> japanese
        AppLanguage.CHINESE -> chinese
    }
}

@Composable
@ReadOnlyComposable
fun t(key: AppStringKey, vararg args: Any): String {
    return resolveString(LocalAppLanguage.current, key, *args)
}

fun resolveString(language: AppLanguage, key: AppStringKey, vararg args: Any): String {
    return AppStrings.resolve(language, key, *args)
}
