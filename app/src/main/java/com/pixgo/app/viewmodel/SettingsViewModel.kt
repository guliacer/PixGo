package com.pixgo.app.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.asStateFlow
import com.pixgo.app.core.backup.BackupManager
import com.pixgo.app.core.backup.BackupResult
import com.pixgo.app.core.logging.AppLogger

import com.pixgo.app.core.data.AppSettings
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

enum class VersionStatus {
    LOADING,
    LATEST,
    OUTDATED,
    NO_RELEASE,
    ERROR
}

@Serializable
data class GithubRelease(
    val tag_name: String,
    val name: String? = null,
    val body: String? = null,
    val html_url: String? = null,
    val assets: List<GithubReleaseAsset> = emptyList()
)

@Serializable
data class GithubReleaseAsset(
    val name: String,
    val browser_download_url: String,
    val size: Long = 0L
)

data class UpdateDownloadCandidate(
    val sourceName: String,
    val url: String
)

data class AppUpdateInfo(
    val version: String,
    val title: String,
    val releaseNotes: String,
    val downloadCandidates: List<UpdateDownloadCandidate>
)

private fun defaultFeedbackBody(language: AppLanguage = AppLanguage.CHINESE): String = AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_BODY_PROMPT)
private const val pixgo_PROJECT_URL = "https://github.com/guliacer/PixGo"
private const val pixgo_NEW_ISSUE_URL = "$pixgo_PROJECT_URL/issues/new"
private const val pixgo_LATEST_RELEASE_API = "https://api.github.com/repos/guliacer/PixGo/releases/latest"
private const val pixgo_LATEST_RELEASE_PAGE = "$pixgo_PROJECT_URL/releases/latest"
private const val FEEDBACK_LOG_ARCHIVE_PREFIX = "pixgo-feedback-logs"
internal const val FEEDBACK_EMAIL_ADDRESS = "guliacer556@gmail.com"
private val releaseJson = Json { ignoreUnknownKeys = true }

private sealed interface LatestReleaseResult {
    data class Found(val release: GithubRelease) : LatestReleaseResult
    data object NoRelease : LatestReleaseResult
    data object Failed : LatestReleaseResult
}

private val githubDownloadMirrors = listOf(
    "ghfast.top" to "https://ghfast.top/",
    "gh-proxy.com" to "https://gh-proxy.com/",
    "ghproxy.net" to "https://ghproxy.net/"
)

internal fun buildFeedbackBody(feedbackText: String, logArchiveName: String? = null, language: AppLanguage = AppLanguage.CHINESE): String {
    val body = feedbackText.trim().ifBlank { defaultFeedbackBody(language) }
    val archiveName = logArchiveName?.takeIf { it.isNotBlank() } ?: return body
    return buildString {
        append(body)
        append("\n\n---\n")
        append(AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_GENERATED))
        append(archiveName)
        append('\n')
        append(AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_ATTACH_ZIP))
    }
}

internal fun buildFeedbackEmailText(feedbackText: String, logArchiveName: String? = null, language: AppLanguage = AppLanguage.CHINESE): String {
    return "${AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_TITLE)}\n${AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_PROJECT_URL_LABEL)} $pixgo_PROJECT_URL\n\n${buildFeedbackBody(feedbackText, logArchiveName, language)}"
}

internal fun buildGithubIssueUrl(feedbackText: String, logArchiveName: String? = null, language: AppLanguage = AppLanguage.CHINESE): String {
    val encodedBody = URLEncoder.encode(
        buildFeedbackBody(feedbackText, logArchiveName, language),
        StandardCharsets.UTF_8.name()
    )
    return "$pixgo_NEW_ISSUE_URL?body=$encodedBody"
}

internal fun compareVersionNames(v1: String, v2: String): Int {
    val v1Parts = v1.normalizedVersionName().split(".")
    val v2Parts = v2.normalizedVersionName().split(".")
    val maxLength = maxOf(v1Parts.size, v2Parts.size)

    for (i in 0 until maxLength) {
        val p1 = if (i < v1Parts.size) v1Parts[i].toIntOrNull() ?: 0 else 0
        val p2 = if (i < v2Parts.size) v2Parts[i].toIntOrNull() ?: 0 else 0
        if (p1 != p2) return p1.compareTo(p2)
    }
    return 0
}

internal fun resolveVersionStatus(currentVersion: String, latestVersion: String?): VersionStatus {
    val version = latestVersion ?: return VersionStatus.NO_RELEASE
    return when {
        version.isBlank() -> VersionStatus.ERROR
        compareVersionNames(currentVersion, version) >= 0 -> VersionStatus.LATEST
        else -> VersionStatus.OUTDATED
    }
}

private fun String.normalizedVersionName(): String {
    return trim().let { value ->
        if (value.startsWith("v", ignoreCase = true)) value.drop(1) else value
    }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager,
    private val appLogger: AppLogger? = null
) : ViewModel() {

    private val _currentLanguage = MutableStateFlow(AppLanguage.CHINESE)
    private val currentLanguage: AppLanguage get() = _currentLanguage.value

    init {
        viewModelScope.launch {
            settingsRepository.language.collect { _currentLanguage.value = AppLanguage.fromCode(it) }
        }
    }

    private data class SettingsCore(
        val autoConnect: Boolean,
        val autoIncremental: Boolean,
        val autoSyncGallery: Boolean,
        val keepScreenOn: Boolean
    )

    private data class SettingsMedia(
        val rawPreviewFirst: Boolean,
        val savePath: String,
        val language: String
    )

    private data class SettingsDisplay(
        val maxBandwidthKbps: Int,
        val showUsbButton: Boolean,
        val showFtpButton: Boolean,
        val photoViewerMode: String,
        val selectedSceneId: String
    )

    private data class SettingsSafety(
        val verifyTransferIntegrity: Boolean,
        val themePreset: String,
        val customPrimaryHue: Float,
        val customPrimarySat: Float,
        val customSecondaryHue: Float
    )

    private data class SettingsTheme(
        val customSecondarySat: Float,
        val customTertiaryHue: Float,
        val customTertiarySat: Float,
        val customAccentStrength: Float,
        val customSurfaceHue: Float,
        val customSurfaceWarmth: Float,
        val customToneDepth: Float,
        val customSurfaceLift: Float,
        val themeShape: String,
        val darkMode: String,
        val useDynamicColor: Boolean
    )

    private data class ThemeAccentSettings(
        val customSecondarySat: Float,
        val customTertiaryHue: Float,
        val customTertiarySat: Float,
        val customAccentStrength: Float
    )

    private data class ThemeSurfaceSettings(
        val customSurfaceHue: Float,
        val customSurfaceWarmth: Float,
        val customToneDepth: Float,
        val customSurfaceLift: Float
    )

    private val coreSettings = combine(
        settingsRepository.autoConnect,
        settingsRepository.autoIncremental,
        settingsRepository.autoSyncGallery,
        settingsRepository.keepScreenOn
    ) { autoConnect,
        autoIncremental,
        autoSyncGallery,
        keepScreenOn ->
        SettingsCore(
            autoConnect = autoConnect,
            autoIncremental = autoIncremental,
            autoSyncGallery = autoSyncGallery,
            keepScreenOn = keepScreenOn
        )
    }

    private val mediaSettings = combine(
        settingsRepository.rawPreviewFirst,
        settingsRepository.savePath,
        settingsRepository.language
    ) {
        rawPreviewFirst,
        savePath,
        language ->
        SettingsMedia(
            rawPreviewFirst = rawPreviewFirst,
            savePath = savePath,
            language = language
        )
    }

    private val displaySettings = combine(
        combine(
            settingsRepository.showUsbButton,
            settingsRepository.showFtpButton
        ) { usb, ftp -> usb to ftp },
        settingsRepository.maxBandwidthKbps,
        settingsRepository.photoViewerMode,
        settingsRepository.selectedSceneId
    ) { buttonToggles, maxBandwidthKbps, photoViewerMode, selectedSceneId ->
        SettingsDisplay(
            maxBandwidthKbps = maxBandwidthKbps,
            showUsbButton = buttonToggles.first,
            showFtpButton = buttonToggles.second,
            photoViewerMode = photoViewerMode,
            selectedSceneId = selectedSceneId
        )
    }

    private val safetySettings = combine(
        settingsRepository.verifyTransferIntegrity,
        settingsRepository.themePreset,
        settingsRepository.customPrimaryHue,
        settingsRepository.customPrimarySat,
        settingsRepository.customSecondaryHue
    ) { verifyTransferIntegrity,
        themePreset,
        customPrimaryHue,
        customPrimarySat,
        customSecondaryHue ->
        SettingsSafety(
            verifyTransferIntegrity = verifyTransferIntegrity,
            themePreset = themePreset,
            customPrimaryHue = customPrimaryHue,
            customPrimarySat = customPrimarySat,
            customSecondaryHue = customSecondaryHue
        )
    }

    private val themeAccentSettings = combine(
        settingsRepository.customSecondarySat,
        settingsRepository.customTertiaryHue,
        settingsRepository.customTertiarySat,
        settingsRepository.customAccentStrength
    ) { customSecondarySat, customTertiaryHue, customTertiarySat, customAccentStrength ->
        ThemeAccentSettings(
            customSecondarySat = customSecondarySat,
            customTertiaryHue = customTertiaryHue,
            customTertiarySat = customTertiarySat,
            customAccentStrength = customAccentStrength
        )
    }

    private val themeSurfaceSettings = combine(
        settingsRepository.customSurfaceHue,
        settingsRepository.customSurfaceWarmth,
        settingsRepository.customToneDepth,
        settingsRepository.customSurfaceLift
    ) { customSurfaceHue, customSurfaceWarmth, customToneDepth, customSurfaceLift ->
        ThemeSurfaceSettings(
            customSurfaceHue = customSurfaceHue,
            customSurfaceWarmth = customSurfaceWarmth,
            customToneDepth = customToneDepth,
            customSurfaceLift = customSurfaceLift
        )
    }

    private val themeSettings = combine(
        themeAccentSettings,
        themeSurfaceSettings,
        settingsRepository.darkMode,
        settingsRepository.useDynamicColor,
        settingsRepository.themeShape
    ) { accent, surface, darkMode, useDynamicColor, themeShape ->
        SettingsTheme(
            customSecondarySat = accent.customSecondarySat,
            customTertiaryHue = accent.customTertiaryHue,
            customTertiarySat = accent.customTertiarySat,
            customAccentStrength = accent.customAccentStrength,
            customSurfaceHue = surface.customSurfaceHue,
            customSurfaceWarmth = surface.customSurfaceWarmth,
            customToneDepth = surface.customToneDepth,
            customSurfaceLift = surface.customSurfaceLift,
            themeShape = themeShape,
            darkMode = darkMode,
            useDynamicColor = useDynamicColor
        )
    }
    val settings: StateFlow<AppSettings> = combine(
        coreSettings,
        mediaSettings,
        displaySettings,
        safetySettings,
        themeSettings
    ) { core, media, display, safety, theme ->
        AppSettings(
            autoConnect = core.autoConnect,
            autoIncremental = core.autoIncremental,
            autoSyncGallery = core.autoSyncGallery,
            keepScreenOn = core.keepScreenOn,
            rawPreviewFirst = media.rawPreviewFirst,
            savePath = media.savePath,
            language = media.language,
            maxBandwidthKbps = display.maxBandwidthKbps,
            showUsbButton = display.showUsbButton,
            showFtpButton = display.showFtpButton,
            photoViewerMode = display.photoViewerMode,
            verifyTransferIntegrity = safety.verifyTransferIntegrity,
            themePreset = safety.themePreset,
            customPrimaryHue = safety.customPrimaryHue,
            customPrimarySat = safety.customPrimarySat,
            customSecondaryHue = safety.customSecondaryHue,
            customSecondarySat = theme.customSecondarySat,
            customTertiaryHue = theme.customTertiaryHue,
            customTertiarySat = theme.customTertiarySat,
            customAccentStrength = theme.customAccentStrength,
            customSurfaceHue = theme.customSurfaceHue,
            customSurfaceWarmth = theme.customSurfaceWarmth,
            customToneDepth = theme.customToneDepth,
            customSurfaceLift = theme.customSurfaceLift,
            themeShape = theme.themeShape,
            darkMode = theme.darkMode,
            useDynamicColor = theme.useDynamicColor,
            selectedSceneId = display.selectedSceneId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _latestVersion = MutableStateFlow("")
    val latestVersion = _latestVersion.asStateFlow()

    private val _latestUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val latestUpdateInfo = _latestUpdateInfo.asStateFlow()

    private val _versionStatus = MutableStateFlow(VersionStatus.LOADING)
    val versionStatus = _versionStatus.asStateFlow()

    val selectedSceneId: StateFlow<String> = settingsRepository.selectedSceneId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "daily")

    init {
        preloadLatestRelease()
    }

    private fun preloadLatestRelease() {
        viewModelScope.launch {
            when (val result = fetchLatestRelease()) {
                is LatestReleaseResult.Found -> publishLatestRelease(result.release)
                LatestReleaseResult.NoRelease -> clearLatestRelease()
                LatestReleaseResult.Failed -> Unit
            }
        }
    }

    private fun publishLatestRelease(release: GithubRelease) {
        val updateInfo = release.toUpdateInfo()
        _latestVersion.value = updateInfo.version
        _latestUpdateInfo.value = updateInfo
    }

    private fun clearLatestRelease() {
        _latestVersion.value = ""
        _latestUpdateInfo.value = null
    }

    private suspend fun fetchLatestRelease(): LatestReleaseResult = withContext(Dispatchers.IO) {
        val connection = try {
            (URL(pixgo_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "PixGo")
                connectTimeout = 5000
                readTimeout = 10000
            }
        } catch (_: Exception) {
            return@withContext LatestReleaseResult.Failed
        }

        try {
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val release = releaseJson.decodeFromString<GithubRelease>(response)
                    if (release.tag_name.isBlank()) {
                        LatestReleaseResult.Failed
                    } else {
                        LatestReleaseResult.Found(release)
                    }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> LatestReleaseResult.NoRelease
                else -> LatestReleaseResult.Failed
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            LatestReleaseResult.Failed
        } finally {
            connection.disconnect()
        }
    }

    fun checkVersionStatus(currentVersion: String) {
        _versionStatus.value = VersionStatus.LOADING
        viewModelScope.launch {
            when (val result = fetchLatestRelease()) {
                is LatestReleaseResult.Found -> {
                    publishLatestRelease(result.release)
                    _versionStatus.value = resolveVersionStatus(currentVersion, result.release.tag_name)
                }
                LatestReleaseResult.NoRelease -> {
                    clearLatestRelease()
                    _versionStatus.value = VersionStatus.NO_RELEASE
                }
                LatestReleaseResult.Failed -> {
                    _versionStatus.value = VersionStatus.ERROR
                }
            }
        }
    }

    suspend fun createUpdateDownloadIntent(): Intent? = withContext(Dispatchers.IO) {
        val candidates = _latestUpdateInfo.value?.downloadCandidates.orEmpty()
        val selectedUrl = candidates.firstOrNull { isDownloadCandidateReachable(it.url) }?.url
            ?: candidates.lastOrNull { it.sourceName == "GitHub" }?.url
            ?: candidates.firstOrNull()?.url
            ?: return@withContext null

        Intent(Intent.ACTION_VIEW, Uri.parse(selectedUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun GithubRelease.toUpdateInfo(): AppUpdateInfo {
        val apkAsset = assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true)
        }
        val fallbackAsset = apkAsset ?: assets.firstOrNull()
        val originalDownloadUrl = fallbackAsset?.browser_download_url
            ?: html_url
            ?: pixgo_LATEST_RELEASE_PAGE
        val title = name?.takeIf { it.isNotBlank() } ?: tag_name
        val releaseNotes = body
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
            ?: AppStrings.resolve(currentLanguage, AppStringKey.SETTINGS_DEFAULT_RELEASE_NOTES)

        return AppUpdateInfo(
            version = tag_name,
            title = title,
            releaseNotes = releaseNotes,
            downloadCandidates = buildDownloadCandidates(originalDownloadUrl)
        )
    }

    private fun buildDownloadCandidates(originalUrl: String): List<UpdateDownloadCandidate> {
        val candidates = mutableListOf<UpdateDownloadCandidate>()
        if (originalUrl.isGithubDownloadUrl()) {
            githubDownloadMirrors.forEach { (sourceName, prefix) ->
                candidates += UpdateDownloadCandidate(
                    sourceName = sourceName,
                    url = prefix + originalUrl
                )
            }
        }
        candidates += UpdateDownloadCandidate(
            sourceName = "GitHub",
            url = originalUrl
        )
        return candidates.distinctBy { it.url }
    }

    private fun String.isGithubDownloadUrl(): Boolean {
        val parsedUrl = runCatching { URL(this) }.getOrNull() ?: return false
        val host = parsedUrl.host.lowercase(Locale.US)
        val path = parsedUrl.path.lowercase(Locale.US)
        return host.endsWith(".githubusercontent.com") ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            (host == "github.com" && (
                "/releases/download/" in path ||
                    "/archive/" in path ||
                    "/raw/" in path
                ))
    }

    private fun isDownloadCandidateReachable(urlString: String): Boolean {
        return runCatching {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("User-Agent", "PixGo")
            }
            try {
                val response = connection.responseCode
                when {
                    response in 200..399 -> true
                    response == HttpURLConnection.HTTP_BAD_METHOD -> {
                        isDownloadCandidateReachableByRangeGet(urlString)
                    }
                    else -> false
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun isDownloadCandidateReachableByRangeGet(urlString: String): Boolean {
        return runCatching {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("User-Agent", "PixGo")
                setRequestProperty("Range", "bytes=0-0")
            }
            try {
                val response = connection.responseCode
                if (response in 200..399) {
                    connection.inputStream.use { input ->
                        input.read(ByteArray(1))
                    }
                    true
                } else {
                    false
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(false)
    }

    fun setAutoConnect(value: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoConnect(value) }
    }

    fun setAutoIncremental(value: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoIncremental(value) }
    }

    fun setAutoSyncGallery(value: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSyncGallery(value) }
    }

    fun setKeepScreenOn(value: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(value) }
    }

    fun setRawPreviewFirst(value: Boolean) {
        viewModelScope.launch { settingsRepository.setRawPreviewFirst(value) }
    }

    fun setVerifyTransferIntegrity(value: Boolean) {
        viewModelScope.launch { settingsRepository.setVerifyTransferIntegrity(value) }
    }

    fun setSavePath(path: String) {
        viewModelScope.launch { settingsRepository.setSavePath(path) }
    }

    fun setLanguage(language: String) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setPhotoViewerMode(value: String) {
        viewModelScope.launch { settingsRepository.setPhotoViewerMode(value) }
    }

    fun setShowUsbButton(value: Boolean) {
        viewModelScope.launch { settingsRepository.setShowUsbButton(value) }
    }

    fun setShowFtpButton(value: Boolean) {
        viewModelScope.launch { settingsRepository.setShowFtpButton(value) }
    }

    fun setThemePreset(value: String) {
        viewModelScope.launch { settingsRepository.setThemePreset(value) }
    }

    fun setSelectedSceneId(value: String) {
        viewModelScope.launch { settingsRepository.setSelectedSceneId(value) }
    }

    fun applyScenePreset(value: String, onApplied: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.setSelectedSceneId(value)
            onApplied()
        }
    }

    fun setCustomPrimaryHue(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomPrimaryHue(value) }
    }

    fun setCustomPrimarySat(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomPrimarySat(value) }
    }

    fun setCustomSecondaryHue(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomSecondaryHue(value) }
    }

    fun setCustomSecondarySat(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomSecondarySat(value) }
    }

    fun setCustomTertiaryHue(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomTertiaryHue(value) }
    }

    fun setCustomTertiarySat(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomTertiarySat(value) }
    }

    fun setCustomAccentStrength(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomAccentStrength(value) }
    }

    fun setCustomSurfaceHue(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomSurfaceHue(value) }
    }

    fun setCustomSurfaceWarmth(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomSurfaceWarmth(value) }
    }

    fun setCustomToneDepth(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomToneDepth(value) }
    }

    fun setCustomSurfaceLift(value: Float) {
        viewModelScope.launch { settingsRepository.setCustomSurfaceLift(value) }
    }

    fun setThemeShape(value: String) {
        viewModelScope.launch { settingsRepository.setThemeShape(value) }
    }

    fun setDarkMode(value: String) {
        viewModelScope.launch { settingsRepository.setDarkMode(value) }
    }

    fun setUseDynamicColor(value: Boolean) {
        viewModelScope.launch { settingsRepository.setUseDynamicColor(value) }
    }

    suspend fun clearCache() {
        withContext(Dispatchers.IO) {
            settingsRepository.clearCache()
        }
    }

    fun getCacheSize(): Long {
        return settingsRepository.getCacheSize()
    }

    suspend fun createFeedbackLogArchive(context: Context): File? = withContext(Dispatchers.IO) {
        val logFiles = appLogger
            ?.getLogFilePaths()
            .orEmpty()
            .map(::File)
            .filter { it.exists() && it.isFile && it.length() > 0L }
        if (logFiles.isEmpty()) return@withContext null

        val logDir = File(context.filesDir, "logs").apply { mkdirs() }
        logDir.listFiles { file ->
            file.name.startsWith(FEEDBACK_LOG_ARCHIVE_PREFIX) && file.extension.equals("zip", ignoreCase = true)
        }?.forEach { oldArchive ->
            runCatching { oldArchive.delete() }
        }

        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val archive = File(logDir, "$FEEDBACK_LOG_ARCHIVE_PREFIX-$timestamp.zip")
        runCatching {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(archive))).use { zip ->
                logFiles.forEach { file ->
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }

                zip.putNextEntry(ZipEntry("feedback-meta.txt"))
                zip.write(buildFeedbackLogMetadata(context, logFiles).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            archive.takeIf { it.exists() && it.length() > 0L }
        }.getOrElse { error ->
            appLogger?.warning("SettingsViewModel", "Failed to create feedback log archive: ${error.message}")
            runCatching { archive.delete() }
            null
        }
    }

    private fun buildFeedbackLogMetadata(context: Context, logFiles: List<File>): String {
        return buildString {
            appendLine("PixGo feedback log archive")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("Package: ${context.packageName}")
            appendLine("Files:")
            logFiles.forEach { file ->
                appendLine("- ${file.name}: ${file.length()} bytes")
            }
        }
    }

    private fun feedbackArchiveUri(context: Context, archive: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archive)
    }

    fun createFeedbackShareIntent(context: Context, feedbackText: String = "", logArchive: File? = null, language: AppLanguage = currentLanguage): Intent? {
        val archiveUri = logArchive?.let { feedbackArchiveUri(context, it) }
        if (archiveUri == null && buildFeedbackBody(feedbackText, language = language).isBlank()) return null
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (archiveUri != null) "application/zip" else "text/plain"
            archiveUri?.let { uri ->
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            putExtra(Intent.EXTRA_SUBJECT, "PixGo Feedback")
            putExtra(
                Intent.EXTRA_TEXT,
                buildFeedbackEmailText(feedbackText, logArchive?.name, language)
            )
        }
        return Intent.createChooser(intent, AppStrings.resolve(language, AppStringKey.SETTINGS_SHARE_FEEDBACK_LOGS))
    }

    fun createFeedbackLogShareIntent(context: Context, logArchive: File, language: AppLanguage = currentLanguage): Intent? {
        if (!logArchive.exists() || logArchive.length() <= 0L) return null
        val archiveUri = feedbackArchiveUri(context, logArchive)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, archiveUri)
            putExtra(Intent.EXTRA_SUBJECT, AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_TITLE))
            putExtra(
                Intent.EXTRA_TEXT,
                AppStrings.resolve(language, AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_WITH_NAME, logArchive.name)
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, AppStrings.resolve(language, AppStringKey.SETTINGS_SHARE_OR_SAVE_LOG_ZIP))
    }

    fun createFeedbackEmailIntent(context: Context, feedbackText: String = "", logArchive: File? = null, language: AppLanguage = currentLanguage): Intent {
        val archiveUri = logArchive?.let { feedbackArchiveUri(context, it) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            setDataAndType(Uri.parse("mailto:$FEEDBACK_EMAIL_ADDRESS"), "message/rfc822")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL_ADDRESS))
            putExtra(Intent.EXTRA_SUBJECT, AppStrings.resolve(language, AppStringKey.SETTINGS_RUNTIME_LOG_FEEDBACK_SUBJECT))
            putExtra(
                Intent.EXTRA_TEXT,
                buildFeedbackEmailText(feedbackText, logArchive?.name, language)
            )
            archiveUri?.let { uri ->
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return intent
    }

    fun hasLogs(): Boolean = appLogger?.getLogFilePaths().orEmpty().isNotEmpty()

    fun createGithubIntent(feedbackText: String = "", logArchive: File? = null, language: AppLanguage = currentLanguage): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(buildGithubIssueUrl(feedbackText, logArchive?.name, language)))
    }



    suspend fun exportBackup(): BackupResult {
        return backupManager.exportBackup()
    }



    suspend fun importBackup(uri: Uri): BackupResult {
        return backupManager.importBackup(uri)
    }



    suspend fun validateBackup(uri: Uri) = backupManager.validateBackup(uri)
}
