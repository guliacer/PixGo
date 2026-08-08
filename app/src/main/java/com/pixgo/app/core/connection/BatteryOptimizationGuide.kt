package com.pixgo.app.core.connection

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings

internal enum class BatteryOptimizationGuideFamily {
    XIAOMI,
    OPPO,
    VIVO,
    HUAWEI,
    HONOR,
    SAMSUNG,
    MEIZU,
    LENOVO_MOTOROLA,
    PIXEL,
    SONY,
    ASUS,
    GENERIC
}

internal data class BatteryOptimizationBrand(
    val manufacturer: String,
    val displayName: String,
    val guideFamily: BatteryOptimizationGuideFamily
)

internal fun resolveBatteryOptimizationBrand(
    manufacturerName: String,
    language: AppLanguage
): BatteryOptimizationBrand {
    val manufacturer = manufacturerName.trim().lowercase()
    return when {
        manufacturer.contains("redmi") -> officialBrand("redmi", AppStringKey.BATTERY_BRAND_REDMI, BatteryOptimizationGuideFamily.XIAOMI, language)
        manufacturer.contains("xiaomi") || manufacturer == "mi" -> officialBrand("xiaomi", AppStringKey.BATTERY_BRAND_XIAOMI, BatteryOptimizationGuideFamily.XIAOMI, language)
        manufacturer.contains("realme") -> officialBrand("realme", AppStringKey.BATTERY_BRAND_REALME, BatteryOptimizationGuideFamily.OPPO, language)
        manufacturer.contains("oneplus") -> officialBrand("oneplus", AppStringKey.BATTERY_BRAND_ONEPLUS, BatteryOptimizationGuideFamily.OPPO, language)
        manufacturer.contains("oppo") -> officialBrand("oppo", AppStringKey.BATTERY_BRAND_OPPO, BatteryOptimizationGuideFamily.OPPO, language)
        manufacturer.contains("iqoo") -> officialBrand("iqoo", AppStringKey.BATTERY_BRAND_IQOO, BatteryOptimizationGuideFamily.VIVO, language)
        manufacturer.contains("vivo") -> officialBrand("vivo", AppStringKey.BATTERY_BRAND_VIVO, BatteryOptimizationGuideFamily.VIVO, language)
        manufacturer.contains("huawei") -> officialBrand("huawei", AppStringKey.BATTERY_BRAND_HUAWEI, BatteryOptimizationGuideFamily.HUAWEI, language)
        manufacturer.contains("honor") || manufacturer.contains("hihonor") -> officialBrand("honor", AppStringKey.BATTERY_BRAND_HONOR, BatteryOptimizationGuideFamily.HONOR, language)
        manufacturer.contains("samsung") -> officialBrand("samsung", AppStringKey.BATTERY_BRAND_SAMSUNG, BatteryOptimizationGuideFamily.SAMSUNG, language)
        manufacturer.contains("meizu") -> officialBrand("meizu", AppStringKey.BATTERY_BRAND_MEIZU, BatteryOptimizationGuideFamily.MEIZU, language)
        manufacturer.contains("lenovo") -> officialBrand("lenovo", AppStringKey.BATTERY_BRAND_LENOVO, BatteryOptimizationGuideFamily.LENOVO_MOTOROLA, language)
        manufacturer.contains("motorola") -> officialBrand("motorola", AppStringKey.BATTERY_BRAND_MOTOROLA, BatteryOptimizationGuideFamily.LENOVO_MOTOROLA, language)
        manufacturer.contains("google") || manufacturer.contains("pixel") -> officialBrand("google_pixel", AppStringKey.BATTERY_BRAND_GOOGLE_PIXEL, BatteryOptimizationGuideFamily.PIXEL, language)
        manufacturer.contains("sony") -> officialBrand("sony", AppStringKey.BATTERY_BRAND_SONY, BatteryOptimizationGuideFamily.SONY, language)
        manufacturer.contains("rog") -> officialBrand("rog", AppStringKey.BATTERY_BRAND_ROG, BatteryOptimizationGuideFamily.ASUS, language)
        manufacturer.contains("asus") -> officialBrand("asus", AppStringKey.BATTERY_BRAND_ASUS, BatteryOptimizationGuideFamily.ASUS, language)
        else -> officialBrand("generic", AppStringKey.BATTERY_BRAND_GENERIC, BatteryOptimizationGuideFamily.GENERIC, language)
    }
}

private fun officialBrand(
    manufacturer: String,
    displayNameKey: AppStringKey,
    guideFamily: BatteryOptimizationGuideFamily,
    language: AppLanguage
): BatteryOptimizationBrand {
    return BatteryOptimizationBrand(
        manufacturer = manufacturer,
        displayName = AppStrings.resolve(language, displayNameKey),
        guideFamily = guideFamily
    )
}

data class BatteryOptimizationInfo(
    val manufacturer: String,
    val displayName: String,
    val steps: List<String>,
    val settingsIntent: Intent?,
    val systemSettingsIntent: Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
)

class BatteryOptimizationGuide(
    private val context: Context,
    var language: AppLanguage = AppLanguage.CHINESE
) {

    fun getCurrentManufacturerGuide(language: AppLanguage = this.language): BatteryOptimizationInfo {
        val brand = resolveBatteryOptimizationBrand(Build.MANUFACTURER, language)
        return when (brand.guideFamily) {
            BatteryOptimizationGuideFamily.XIAOMI -> xiaomiGuide(brand, language)
            BatteryOptimizationGuideFamily.OPPO -> oppoGuide(brand, language)
            BatteryOptimizationGuideFamily.VIVO -> vivoGuide(brand, language)
            BatteryOptimizationGuideFamily.HUAWEI -> huaweiGuide(brand, language)
            BatteryOptimizationGuideFamily.HONOR -> honorGuide(brand, language)
            BatteryOptimizationGuideFamily.SAMSUNG -> samsungGuide(brand, language)
            BatteryOptimizationGuideFamily.MEIZU -> meizuGuide(brand, language)
            BatteryOptimizationGuideFamily.LENOVO_MOTOROLA -> lenovoMotoGuide(brand, language)
            BatteryOptimizationGuideFamily.PIXEL -> pixelGuide(brand, language)
            BatteryOptimizationGuideFamily.SONY -> sonyGuide(brand, language)
            BatteryOptimizationGuideFamily.ASUS -> asusGuide(brand, language)
            BatteryOptimizationGuideFamily.GENERIC -> genericGuide(brand, language)
        }
    }

    private fun xiaomiGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_XIAOMI_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_XIAOMI_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_XIAOMI_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_XIAOMI_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_XIAOMI_STEP_5)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenPowerConfigActivity"
            )
        }
    )

    private fun oppoGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_OPPO_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_OPPO_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_OPPO_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_OPPO_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_OPPO_STEP_5)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
            )
        }
    )

    private fun vivoGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_VIVO_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_VIVO_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_VIVO_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_VIVO_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_VIVO_STEP_5)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.vivo.abe",
                "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"
            )
        }
    )

    private fun huaweiGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_HUAWEI_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_HUAWEI_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_HUAWEI_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_HUAWEI_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_HUAWEI_STEP_5)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.optimize.process.ProtectActivity"
            )
        }
    )

    private fun samsungGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_SAMSUNG_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_SAMSUNG_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_SAMSUNG_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_SAMSUNG_STEP_4)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    private fun honorGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_HONOR_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_HONOR_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_HONOR_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_HONOR_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_HONOR_STEP_5)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.hihonor.systemmanager",
                "com.hihonor.systemmanager.optimize.process.ProtectActivity"
            )
        }
    )

    private fun meizuGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_MEIZU_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_MEIZU_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_MEIZU_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_MEIZU_STEP_4)
        ),
        settingsIntent = Intent().apply {
            component = ComponentName(
                "com.meizu.safe",
                "com.meizu.safe.powerui.PowerAppPermissionActivity"
            )
        }
    )

    private fun lenovoMotoGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_LENOVO_MOTO_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_LENOVO_MOTO_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_LENOVO_MOTO_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_LENOVO_MOTO_STEP_4)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    private fun pixelGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_PIXEL_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_PIXEL_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_PIXEL_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_PIXEL_STEP_4)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    private fun sonyGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_SONY_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_SONY_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_SONY_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_SONY_STEP_4)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    private fun asusGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_ASUS_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_ASUS_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_ASUS_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_ASUS_STEP_4)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    private fun genericGuide(brand: BatteryOptimizationBrand, language: AppLanguage) = BatteryOptimizationInfo(
        manufacturer = brand.manufacturer,
        displayName = brand.displayName,
        steps = listOf(
            AppStrings.resolve(language, AppStringKey.BATTERY_GENERIC_STEP_1),
            AppStrings.resolve(language, AppStringKey.BATTERY_GENERIC_STEP_2),
            AppStrings.resolve(language, AppStringKey.BATTERY_GENERIC_STEP_3),
            AppStrings.resolve(language, AppStringKey.BATTERY_GENERIC_STEP_4),
            AppStrings.resolve(language, AppStringKey.BATTERY_GENERIC_STEP_5)
        ),
        settingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )

    fun openBatterySettings(): Boolean {
        val guide = getCurrentManufacturerGuide()
        val intent = guide.settingsIntent ?: return false
        return openIntentWithFallback(intent)
    }

    fun openSystemBatterySettings(): Boolean {
        return openIntentWithFallback(getCurrentManufacturerGuide().systemSettingsIntent)
    }

    private fun openIntentWithFallback(intent: Intent): Boolean {
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun isManufacturerSpecific(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return manufacturer.contains("xiaomi") || manufacturer.contains("redmi") ||
            manufacturer.contains("mi") || manufacturer.contains("oppo") ||
            manufacturer.contains("realme") || manufacturer.contains("oneplus") ||
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") ||
            manufacturer.contains("huawei") || manufacturer.contains("honor") ||
            manufacturer.contains("samsung") || manufacturer.contains("meizu") ||
            manufacturer.contains("lenovo") || manufacturer.contains("motorola") ||
            manufacturer.contains("google") || manufacturer.contains("pixel") ||
            manufacturer.contains("sony") || manufacturer.contains("asus") ||
            manufacturer.contains("rog")
    }
}
