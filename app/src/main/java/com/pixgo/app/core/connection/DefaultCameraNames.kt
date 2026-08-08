package com.pixgo.app.core.connection

import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings

fun defaultUsbCameraName(language: AppLanguage): String =
    AppStrings.resolve(language, AppStringKey.CONNECTION_DEFAULT_USB_CAMERA_NAME)

internal const val SONY_VENDOR_ID = 0x054C
internal const val CANON_VENDOR_ID = 0x04A9
internal const val NIKON_VENDOR_ID = 0x04B0
internal const val FUJIFILM_VENDOR_ID = 0x04CB
internal const val DJI_VENDOR_ID = 0x2CA3

internal fun buildFallbackUsbCameraName(vendorId: Int, language: AppLanguage): String {
    return when (vendorId) {
        SONY_VENDOR_ID -> AppStrings.resolve(language, AppStringKey.CONNECTION_FALLBACK_SONY)
        CANON_VENDOR_ID -> AppStrings.resolve(language, AppStringKey.CONNECTION_FALLBACK_CANON)
        NIKON_VENDOR_ID -> AppStrings.resolve(language, AppStringKey.CONNECTION_FALLBACK_NIKON)
        FUJIFILM_VENDOR_ID -> AppStrings.resolve(language, AppStringKey.CONNECTION_FALLBACK_FUJIFILM)
        DJI_VENDOR_ID -> "DJI USB Camera"
        else -> defaultUsbCameraName(language)
    }
}
