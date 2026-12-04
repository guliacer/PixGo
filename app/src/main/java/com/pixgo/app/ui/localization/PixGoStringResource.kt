package com.pixgo.app.ui.localization

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Android resources resolved using PixGo's existing in-app language preference. */
@Composable
fun pixGoStringResource(@StringRes id: Int, vararg args: Any): String {
    val context = LocalContext.current
    val deviceConfiguration = LocalConfiguration.current
    val language = LocalAppLanguage.current
    val resources = remember(context, deviceConfiguration, language) {
        val localized = Configuration(deviceConfiguration).apply { setLocale(Locale.forLanguageTag(language.code)) }
        context.createConfigurationContext(localized).resources
    }
    return resources.getString(id, *args)
}
