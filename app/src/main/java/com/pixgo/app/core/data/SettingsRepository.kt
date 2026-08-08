package com.pixgo.app.core.data

import androidx.compose.runtime.Immutable
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pixgo.app.ui.localization.AppLanguage

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pixgo_settings")

@Immutable
data class AppSettings(
    val autoConnect: Boolean = true,
    val autoIncremental: Boolean = true,
    val autoSyncGallery: Boolean = true,
    val keepScreenOn: Boolean = false,
    val rawPreviewFirst: Boolean = true,
    val savePath: String = DEFAULT_SAVE_PATH,
    val language: String = DEFAULT_APP_LANGUAGE,
    val maxBandwidthKbps: Int = 0,
    val showUsbButton: Boolean = true,
    val showFtpButton: Boolean = true,
    val photoViewerMode: String = "CLASSIC",
    val verifyTransferIntegrity: Boolean = true,
    val themePreset: String = "sage",
    val customPrimaryHue: Float = 120f,
    val customPrimarySat: Float = 0.25f,
    val customSecondaryHue: Float = 30f,
    val customSecondarySat: Float = 0.20f,
    val customTertiaryHue: Float = 15f,
    val customTertiarySat: Float = 0.18f,
    val customAccentStrength: Float = 1.0f,
    val customSurfaceHue: Float = 32f,
    val customSurfaceWarmth: Float = 0.08f,
    val customToneDepth: Float = 0.18f,
    val customSurfaceLift: Float = 0.80f,
    val themeShape: String = "soft",
    val darkMode: String = "system",
    val useDynamicColor: Boolean = false,
    val selectedSceneId: String = "daily",
    val onboardingCompleted: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val AUTO_INCREMENTAL = booleanPreferencesKey("auto_incremental")
        val AUTO_SYNC_GALLERY = booleanPreferencesKey("auto_sync_gallery")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val RAW_PREVIEW_FIRST = booleanPreferencesKey("raw_preview_first")
        val SAVE_PATH = stringPreferencesKey("save_path")
        val LANGUAGE = stringPreferencesKey("language")
        val MAX_BANDWIDTH_KBPS = intPreferencesKey("max_bandwidth_kbps")
        val SHOW_USB_BUTTON = booleanPreferencesKey("show_usb_button")
        val SHOW_FTP_BUTTON = booleanPreferencesKey("show_ftp_button")
        val BROWSER_VIEW_MODE = stringPreferencesKey("browser_view_mode")
        val BROWSER_FILE_TYPE_FILTER = stringPreferencesKey("browser_file_type_filter")
        val BROWSER_SORT_BY = stringPreferencesKey("browser_sort_by")
        val BROWSER_SORT_ASCENDING = booleanPreferencesKey("browser_sort_ascending")
        val BROWSER_THUMBNAIL_SIZE = intPreferencesKey("browser_thumbnail_size")
        val TRANSFER_GALLERY_VIEW_MODE = stringPreferencesKey("transfer_gallery_view_mode")
        val TRANSFER_GALLERY_SORT_BY = stringPreferencesKey("transfer_gallery_sort_by")
        val TRANSFER_GALLERY_THUMBNAIL_SCALE_PERCENT = intPreferencesKey("transfer_gallery_thumbnail_scale_percent")
        val PHOTO_VIEWER_MODE = stringPreferencesKey("photo_viewer_mode")
        val VERIFY_TRANSFER_INTEGRITY = booleanPreferencesKey("verify_transfer_integrity")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_PRIMARY_HUE = stringPreferencesKey("custom_primary_hue")
        val CUSTOM_PRIMARY_SAT = stringPreferencesKey("custom_primary_sat")
        val CUSTOM_SECONDARY_HUE = stringPreferencesKey("custom_secondary_hue")
        val CUSTOM_SECONDARY_SAT = stringPreferencesKey("custom_secondary_sat")
        val CUSTOM_TERTIARY_HUE = stringPreferencesKey("custom_tertiary_hue")
        val CUSTOM_TERTIARY_SAT = stringPreferencesKey("custom_tertiary_sat")
        val CUSTOM_ACCENT_STRENGTH = stringPreferencesKey("custom_accent_strength")
        val CUSTOM_SURFACE_HUE = stringPreferencesKey("custom_surface_hue")
        val CUSTOM_SURFACE_WARMTH = stringPreferencesKey("custom_surface_warmth")
        val CUSTOM_TONE_DEPTH = stringPreferencesKey("custom_tone_depth")
        val CUSTOM_SURFACE_LIFT = stringPreferencesKey("custom_surface_lift")
        val THEME_SHAPE = stringPreferencesKey("theme_shape")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val SELECTED_SCENE_ID = stringPreferencesKey("selected_scene_id")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val FAVORITE_IMAGE_PATHS = stringSetPreferencesKey("favorite_image_paths")
        val IMAGE_RATINGS = stringSetPreferencesKey("image_ratings")
    }

    val appSettings: Flow<AppSettings> = context.dataStore.data.map { preferences ->
        preferences.toAppSettings()
    }

    val autoConnect: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUTO_CONNECT] ?: true }
    val autoIncremental: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUTO_INCREMENTAL] ?: true }
    val autoSyncGallery: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUTO_SYNC_GALLERY] ?: true }
    val keepScreenOn: Flow<Boolean> = context.dataStore.data.map { it[Keys.KEEP_SCREEN_ON] ?: false }
    val rawPreviewFirst: Flow<Boolean> = context.dataStore.data.map { it[Keys.RAW_PREVIEW_FIRST] ?: true }
    val savePath: Flow<String> = context.dataStore.data.map { preferences ->
        normalizeConfiguredSavePath(preferences[Keys.SAVE_PATH])
    }
    val language: Flow<String> = context.dataStore.data.map { normalizeLanguageCode(it[Keys.LANGUAGE]) }
    val maxBandwidthKbps: Flow<Int> = context.dataStore.data.map { DEFAULT_MAX_BANDWIDTH_KBPS }
    val showUsbButton: Flow<Boolean> = context.dataStore.data.map { it[Keys.SHOW_USB_BUTTON] ?: true }
    val showFtpButton: Flow<Boolean> = context.dataStore.data.map { it[Keys.SHOW_FTP_BUTTON] ?: true }
    val browserViewMode: Flow<String> = context.dataStore.data.map { it[Keys.BROWSER_VIEW_MODE] ?: "GRID" }
    val browserFileTypeFilter: Flow<String> = context.dataStore.data.map { it[Keys.BROWSER_FILE_TYPE_FILTER] ?: "JPEG" }
    val browserSortBy: Flow<String> = context.dataStore.data.map { it[Keys.BROWSER_SORT_BY] ?: "TIME" }
    val browserSortAscending: Flow<Boolean> = context.dataStore.data.map { it[Keys.BROWSER_SORT_ASCENDING] ?: false }
    val browserThumbnailSize: Flow<Int> = context.dataStore.data.map {
        (it[Keys.BROWSER_THUMBNAIL_SIZE] ?: 100).coerceIn(48, 200)
    }
    val transferGalleryViewMode: Flow<String> = context.dataStore.data.map { it[Keys.TRANSFER_GALLERY_VIEW_MODE] ?: "GRID" }
    val transferGallerySortBy: Flow<String> = context.dataStore.data.map { it[Keys.TRANSFER_GALLERY_SORT_BY] ?: "TIME" }
    val transferGalleryThumbnailScale: Flow<Float> = context.dataStore.data.map {
        ((it[Keys.TRANSFER_GALLERY_THUMBNAIL_SCALE_PERCENT] ?: 100) / 100f).coerceIn(0.4f, 1.7f)
    }
    val photoViewerMode: Flow<String> = context.dataStore.data.map {
        normalizePhotoViewerMode(it[Keys.PHOTO_VIEWER_MODE])
    }
    val verifyTransferIntegrity: Flow<Boolean> = context.dataStore.data.map { it[Keys.VERIFY_TRANSFER_INTEGRITY] ?: true }
    val themePreset: Flow<String> = context.dataStore.data.map { it[Keys.THEME_PRESET] ?: "sage" }
    val customPrimaryHue: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_PRIMARY_HUE]?.toFloatOrNull() ?: 120f }
    val customPrimarySat: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_PRIMARY_SAT]?.toFloatOrNull() ?: 0.25f }
    val customSecondaryHue: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_SECONDARY_HUE]?.toFloatOrNull() ?: 30f }
    val customSecondarySat: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_SECONDARY_SAT]?.toFloatOrNull() ?: 0.20f }
    val customTertiaryHue: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_TERTIARY_HUE]?.toFloatOrNull() ?: 15f }
    val customTertiarySat: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_TERTIARY_SAT]?.toFloatOrNull() ?: 0.18f }
    val customAccentStrength: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_ACCENT_STRENGTH]?.toFloatOrNull() ?: 1.0f }
    val customSurfaceHue: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_SURFACE_HUE]?.toFloatOrNull() ?: 32f }
    val customSurfaceWarmth: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_SURFACE_WARMTH]?.toFloatOrNull() ?: 0.08f }
    val customToneDepth: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_TONE_DEPTH]?.toFloatOrNull() ?: 0.18f }
    val customSurfaceLift: Flow<Float> = context.dataStore.data.map { it[Keys.CUSTOM_SURFACE_LIFT]?.toFloatOrNull() ?: 0.80f }
    val themeShape: Flow<String> = context.dataStore.data.map { normalizeThemeShape(it[Keys.THEME_SHAPE]) }
    val darkMode: Flow<String> = context.dataStore.data.map { it[Keys.DARK_MODE] ?: "system" }
    val useDynamicColor: Flow<Boolean> = context.dataStore.data.map { it[Keys.USE_DYNAMIC_COLOR] ?: false }
    val selectedSceneId: Flow<String> = context.dataStore.data.map { it[Keys.SELECTED_SCENE_ID] ?: "daily" }
    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { it[Keys.ONBOARDING_COMPLETED] ?: false }
    val imageRatings: Flow<Map<String, Int>> = context.dataStore.data.map { preferences ->
        parseImageRatings(
            serialized = preferences[Keys.IMAGE_RATINGS].orEmpty(),
            legacyFavorites = preferences[Keys.FAVORITE_IMAGE_PATHS].orEmpty()
        )
    }

    suspend fun setAutoConnect(value: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CONNECT] = value }
    }

    suspend fun setAutoIncremental(value: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_INCREMENTAL] = value }
    }

    suspend fun setAutoSyncGallery(value: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_GALLERY] = value }
    }

    suspend fun setKeepScreenOn(value: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = value }
    }

    suspend fun setRawPreviewFirst(value: Boolean) {
        context.dataStore.edit { it[Keys.RAW_PREVIEW_FIRST] = value }
    }

    suspend fun setSavePath(path: String) {
        context.dataStore.edit { it[Keys.SAVE_PATH] = normalizeConfiguredSavePath(path) }
    }

    suspend fun setLanguage(value: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = normalizeLanguageCode(value) }
    }

    suspend fun migrateLegacySavePath() {
        val currentValue = context.dataStore.data.first()[Keys.SAVE_PATH]
        val normalizedValue = normalizeConfiguredSavePath(currentValue)
        if (currentValue != normalizedValue) {
            context.dataStore.edit { it[Keys.SAVE_PATH] = normalizedValue }
        }
    }

    suspend fun migrateLegacyImageRatings() {
        val preferences = context.dataStore.data.first()
        val legacyFavorites = preferences[Keys.FAVORITE_IMAGE_PATHS].orEmpty()
        if (legacyFavorites.isEmpty()) return

        val mergedRatings = parseImageRatings(
            serialized = preferences[Keys.IMAGE_RATINGS].orEmpty(),
            legacyFavorites = legacyFavorites
        )

        context.dataStore.edit {
            it[Keys.IMAGE_RATINGS] = serializeImageRatings(mergedRatings)
            it.remove(Keys.FAVORITE_IMAGE_PATHS)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun setMaxBandwidthKbps(kbps: Int) {
        context.dataStore.edit { it.remove(Keys.MAX_BANDWIDTH_KBPS) }
    }

    suspend fun setShowUsbButton(value: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_USB_BUTTON] = value }
    }

    suspend fun setShowFtpButton(value: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_FTP_BUTTON] = value }
    }


    suspend fun setBrowserViewMode(value: String) {
        context.dataStore.edit { it[Keys.BROWSER_VIEW_MODE] = value }
    }

    suspend fun setBrowserFileTypeFilter(value: String) {
        context.dataStore.edit { it[Keys.BROWSER_FILE_TYPE_FILTER] = value }
    }

    suspend fun setBrowserSortBy(value: String) {
        context.dataStore.edit { it[Keys.BROWSER_SORT_BY] = value }
    }

    suspend fun setBrowserSortAscending(value: Boolean) {
        context.dataStore.edit { it[Keys.BROWSER_SORT_ASCENDING] = value }
    }

    suspend fun setBrowserSort(sortBy: String, ascending: Boolean) {
        context.dataStore.edit {
            it[Keys.BROWSER_SORT_BY] = sortBy
            it[Keys.BROWSER_SORT_ASCENDING] = ascending
        }
    }

    suspend fun setBrowserThumbnailSize(value: Int) {
        context.dataStore.edit { it[Keys.BROWSER_THUMBNAIL_SIZE] = value.coerceIn(48, 200) }
    }

    suspend fun setTransferGalleryViewMode(value: String) {
        context.dataStore.edit { it[Keys.TRANSFER_GALLERY_VIEW_MODE] = value }
    }

    suspend fun setTransferGallerySortBy(value: String) {
        context.dataStore.edit { it[Keys.TRANSFER_GALLERY_SORT_BY] = value }
    }

    suspend fun setTransferGalleryThumbnailScale(value: Float) {
        context.dataStore.edit {
            it[Keys.TRANSFER_GALLERY_THUMBNAIL_SCALE_PERCENT] =
                (value.coerceIn(0.4f, 1.7f) * 100).toInt()
        }
    }

    suspend fun setPhotoViewerMode(value: String) {
        context.dataStore.edit { it[Keys.PHOTO_VIEWER_MODE] = normalizePhotoViewerMode(value) }
    }

    suspend fun setVerifyTransferIntegrity(value: Boolean) {
        context.dataStore.edit { it[Keys.VERIFY_TRANSFER_INTEGRITY] = value }
    }

    suspend fun setThemePreset(value: String) {
        context.dataStore.edit { it[Keys.THEME_PRESET] = value }
    }

    suspend fun setCustomPrimaryHue(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_PRIMARY_HUE] = value.coerceIn(0f, 360f).toString() }
    }

    suspend fun setCustomPrimarySat(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_PRIMARY_SAT] = value.coerceIn(0f, 0.6f).toString() }
    }

    suspend fun setCustomSecondaryHue(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_SECONDARY_HUE] = value.coerceIn(0f, 360f).toString() }
    }

    suspend fun setCustomSecondarySat(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_SECONDARY_SAT] = value.coerceIn(0f, 0.6f).toString() }
    }

    suspend fun setCustomTertiaryHue(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_TERTIARY_HUE] = value.coerceIn(0f, 360f).toString() }
    }

    suspend fun setCustomTertiarySat(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_TERTIARY_SAT] = value.coerceIn(0f, 0.6f).toString() }
    }

    suspend fun setCustomAccentStrength(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_ACCENT_STRENGTH] = value.coerceIn(0.65f, 1.45f).toString() }
    }

    suspend fun setCustomSurfaceHue(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_SURFACE_HUE] = value.coerceIn(0f, 360f).toString() }
    }

    suspend fun setCustomSurfaceWarmth(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_SURFACE_WARMTH] = value.coerceIn(0f, 0.22f).toString() }
    }

    suspend fun setCustomToneDepth(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_TONE_DEPTH] = value.coerceIn(0f, 0.45f).toString() }
    }

    suspend fun setCustomSurfaceLift(value: Float) {
        context.dataStore.edit { it[Keys.CUSTOM_SURFACE_LIFT] = value.coerceIn(0f, 1f).toString() }
    }

    suspend fun setThemeShape(value: String) {
        context.dataStore.edit { it[Keys.THEME_SHAPE] = normalizeThemeShape(value) }
    }

    suspend fun setDarkMode(value: String) {
        context.dataStore.edit { it[Keys.DARK_MODE] = value }
    }

    suspend fun setUseDynamicColor(value: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = value }
    }

    suspend fun setSelectedSceneId(value: String) {
        context.dataStore.edit { it[Keys.SELECTED_SCENE_ID] = value.ifBlank { "daily" } }
    }

    suspend fun setOnboardingCompleted(value: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = value }
    }

    suspend fun setImageRating(path: String, rating: Int) {
        val normalizedPath = path.trim()
        if (normalizedPath.isBlank()) return
        val normalizedRating = rating.coerceIn(0, 5)
        context.dataStore.edit { preferences ->
            val currentRatings = parseImageRatings(
                serialized = preferences[Keys.IMAGE_RATINGS].orEmpty(),
                legacyFavorites = preferences[Keys.FAVORITE_IMAGE_PATHS].orEmpty()
            ).toMutableMap()

            if (normalizedRating == 0) {
                currentRatings.remove(normalizedPath)
            } else {
                currentRatings[normalizedPath] = normalizedRating
            }

            preferences[Keys.IMAGE_RATINGS] = serializeImageRatings(currentRatings)
            preferences.remove(Keys.FAVORITE_IMAGE_PATHS)
        }
    }

    suspend fun clearCache() {
        val cacheDir = context.cacheDir
        cacheDir?.walkBottomUp()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".tmp") || file.name.endsWith(".thumb"))) {
                file.delete()
            }
        }
        val thumbDir = File(cacheDir, "thumbnails")
        thumbDir.deleteRecursively()
    }

    fun getCacheSize(): Long {
        var totalSize = 0L
        val cacheDir = context.cacheDir
        cacheDir?.walkBottomUp()?.forEach { file ->
            if (file.isFile) {
                totalSize += file.length()
            }
        }
        return totalSize
    }

    private fun Preferences.toAppSettings(): AppSettings {
        return AppSettings(
            autoConnect = this[Keys.AUTO_CONNECT] ?: true,
            autoIncremental = this[Keys.AUTO_INCREMENTAL] ?: true,
            autoSyncGallery = this[Keys.AUTO_SYNC_GALLERY] ?: true,
            keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: false,
            rawPreviewFirst = this[Keys.RAW_PREVIEW_FIRST] ?: true,
            savePath = normalizeConfiguredSavePath(this[Keys.SAVE_PATH]),
            language = normalizeLanguageCode(this[Keys.LANGUAGE]),
            maxBandwidthKbps = DEFAULT_MAX_BANDWIDTH_KBPS,
            showUsbButton = this[Keys.SHOW_USB_BUTTON] ?: true,
            showFtpButton = this[Keys.SHOW_FTP_BUTTON] ?: true,
            photoViewerMode = normalizePhotoViewerMode(this[Keys.PHOTO_VIEWER_MODE]),
            verifyTransferIntegrity = this[Keys.VERIFY_TRANSFER_INTEGRITY] ?: true,
            themePreset = this[Keys.THEME_PRESET] ?: "sage",
            customPrimaryHue = this[Keys.CUSTOM_PRIMARY_HUE]?.toFloatOrNull() ?: 120f,
            customPrimarySat = this[Keys.CUSTOM_PRIMARY_SAT]?.toFloatOrNull() ?: 0.25f,
            customSecondaryHue = this[Keys.CUSTOM_SECONDARY_HUE]?.toFloatOrNull() ?: 30f,
            customSecondarySat = this[Keys.CUSTOM_SECONDARY_SAT]?.toFloatOrNull() ?: 0.20f,
            customTertiaryHue = this[Keys.CUSTOM_TERTIARY_HUE]?.toFloatOrNull() ?: 15f,
            customTertiarySat = this[Keys.CUSTOM_TERTIARY_SAT]?.toFloatOrNull() ?: 0.18f,
            customAccentStrength = this[Keys.CUSTOM_ACCENT_STRENGTH]?.toFloatOrNull() ?: 1.0f,
            customSurfaceHue = this[Keys.CUSTOM_SURFACE_HUE]?.toFloatOrNull() ?: 32f,
            customSurfaceWarmth = this[Keys.CUSTOM_SURFACE_WARMTH]?.toFloatOrNull() ?: 0.08f,
            customToneDepth = this[Keys.CUSTOM_TONE_DEPTH]?.toFloatOrNull() ?: 0.18f,
            customSurfaceLift = this[Keys.CUSTOM_SURFACE_LIFT]?.toFloatOrNull() ?: 0.80f,
            themeShape = normalizeThemeShape(this[Keys.THEME_SHAPE]),
            darkMode = this[Keys.DARK_MODE] ?: "system",
            useDynamicColor = this[Keys.USE_DYNAMIC_COLOR] ?: false,
            selectedSceneId = this[Keys.SELECTED_SCENE_ID] ?: "daily",
            onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    private fun normalizeConfiguredSavePath(path: String?): String {
        val normalizedPath = path?.trim().orEmpty().ifBlank { DEFAULT_SAVE_PATH }
        return if (isLegacyDefaultSavePath(normalizedPath)) DEFAULT_SAVE_PATH else normalizedPath
    }

    private fun normalizeThemeShape(value: String?): String {
        return when (value) {
            "crisp", "soft", "round" -> value
            else -> "soft"
        }
    }

    private fun isLegacyDefaultSavePath(path: String): Boolean {
        val normalizedPath = path.trim().removePrefix("/").removeSuffix("/")
        if (
            normalizedPath.equals("DCIM/PixGo", ignoreCase = true) ||
            normalizedPath.equals("Pictures", ignoreCase = true) ||
            normalizedPath.equals("Pictures/PixGo", ignoreCase = true)
        ) {
            return true
        }

        if (!normalizedPath.startsWith("content://", ignoreCase = true)) {
            return false
        }

        val treeId = runCatching {
            DocumentsContract.getTreeDocumentId(Uri.parse(normalizedPath))
        }.getOrNull().orEmpty()

        return treeId.equals("primary:Pictures", ignoreCase = true) ||
            treeId.equals("primary:Pictures/PixGo", ignoreCase = true) ||
            treeId.equals("primary:DCIM/PixGo", ignoreCase = true)
    }

    private fun parseImageRatings(
        serialized: Set<String>,
        legacyFavorites: Set<String>
    ): Map<String, Int> {
        val decodedRatings = serialized.mapNotNull { entry ->
            val separatorIndex = entry.lastIndexOf('|')
            if (separatorIndex <= 0 || separatorIndex >= entry.lastIndex) {
                return@mapNotNull null
            }
            val encodedPath = entry.substring(0, separatorIndex)
            val rating = entry.substring(separatorIndex + 1).toIntOrNull()?.coerceIn(1, 5)
                ?: return@mapNotNull null
            Uri.decode(encodedPath) to rating
        }.toMap()

        if (legacyFavorites.isEmpty()) {
            return decodedRatings
        }

        return buildMap {
            putAll(decodedRatings)
            legacyFavorites.forEach { legacyPath ->
                putIfAbsent(legacyPath, 5)
            }
        }
    }

    private fun serializeImageRatings(ratings: Map<String, Int>): Set<String> {
        return ratings.map { (path, rating) ->
            "${Uri.encode(path)}|${rating.coerceIn(1, 5)}"
        }.toSet()
    }

    private fun normalizePhotoViewerMode(value: String?): String {
        return when (value?.trim()?.uppercase()) {
            "STACK" -> "STACK"
            else -> "CLASSIC"
        }
    }

    private fun normalizeLanguageCode(value: String?): String {
        return AppLanguage.normalizeCode(value ?: DEFAULT_APP_LANGUAGE)
    }
}
