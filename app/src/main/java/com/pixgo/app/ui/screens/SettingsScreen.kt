@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.pixgo.app.ui.screens

import com.pixgo.app.ui.components.StudioPageHeading
import com.pixgo.app.ui.localization.pixGoStringResource
import com.pixgo.app.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixgo.app.core.data.DEFAULT_SAVE_PATH
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.HapticOutlinedButton
import com.pixgo.app.ui.components.PixGoAlertDialog
import com.pixgo.app.ui.components.PixGoDialogDestructiveAction
import com.pixgo.app.ui.components.PixGoDialogPrimaryAction
import com.pixgo.app.ui.components.PixGoDialogSecondaryAction
import com.pixgo.app.ui.components.PixGoDialogSurface
import com.pixgo.app.ui.components.dialogMaxHeight
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIconDefaults
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.ui.theme.PixGoSpacing
import com.pixgo.app.viewmodel.SettingsViewModel
import com.pixgo.app.viewmodel.VersionStatus
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal fun settingsFramedIconSize(containerSize: Dp): Dp =
    PixGoIconDefaults.roundedSafeContentSize(containerSize)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onBatteryOptimizationClick: () -> Unit,
    onCacheClearClick: (() -> Unit)? = null,
    onFeedbackClick: () -> Unit = {},
    onAiSettingsClick: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsState()
    val latestUpdateInfo by viewModel.latestUpdateInfo.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val appLanguage = LocalAppLanguage.current
    val isEnglish = appLanguage == AppLanguage.ENGLISH
    val photoViewerModeLabels = mapOf(
        "CLASSIC" to localizedText("经典全屏", "Classic full screen", "クラシック全画面"),
        "STACK" to localizedText("堆叠预览", "Stacked preview", "スタックプレビュー")
    )

    val saveFolderUpdatedText = localizedText("保存目录已更新", "Save folder updated", "保存フォルダが更新されました")
    val projectLinkCopiedText = localizedText(
        "项目链接已复制",
        "Project link copied",
        "プロジェクトリンクをコピーしました"
    )
    val latestVersionText = localizedText("已是最新版", "Up to date", "最新バージョンです")
    val updateCheckFailedText = localizedText("检查更新失败", "Failed to check update", "アップデートの確認に失敗しました")
    val noPublishedReleaseText = localizedText(
        "GitHub 项目暂无正式 Release，发布版本后即可检测。",
        "No GitHub release is published yet. Publish one to enable update checks.",
        "GitHub に公開リリースがまだありません。リリースを公開すると更新を確認できます。"
    )
    val updateDownloadFailedText = localizedText("无法打开下载链接，请稍后重试。", "Cannot open download link. Try again later.", "ダウンロードリンクを開けませんでした。後でもう一度お試しください。")
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var isResolvingUpdateDownload by rememberSaveable { mutableStateOf(false) }
    val checkForUpdates = {
        viewModel.checkVersionStatus(resolveAppVersion(context))
        scope.launch {
            val status = viewModel.versionStatus
                .filter { it != VersionStatus.LOADING }
                .first()
            when (status) {
                VersionStatus.LATEST -> {
                    snackbarHostState.showSnackbar(latestVersionText)
                }
                VersionStatus.OUTDATED -> {
                    showUpdateDialog = true
                }
                VersionStatus.ERROR -> {
                    snackbarHostState.showSnackbar(updateCheckFailedText)
                }
                VersionStatus.NO_RELEASE -> {
                    snackbarHostState.showSnackbar(noPublishedReleaseText)
                }
                else -> {}
            }
        }
    }

    BackHandler(onBack = onBackClick)

    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPersonalProjectsDialog by rememberSaveable { mutableStateOf(false) }
    var showAcknowledgementsDialog by rememberSaveable { mutableStateOf(false) }
    var showSupportDialog by rememberSaveable { mutableStateOf(false) }
    var showSavePathDialog by rememberSaveable { mutableStateOf(false) }
    var showClearCacheDialog by rememberSaveable { mutableStateOf(false) }
    var manualSavePath by rememberSaveable { mutableStateOf(settings.savePath) }

    LaunchedEffect(settings.savePath) {
        manualSavePath = settings.savePath
    }

    val openDirectoryLauncher = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setSavePath(uri.toString())
            scope.launch { snackbarHostState.showSnackbar(saveFolderUpdatedText) }
        }
    }

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("设置", "Settings", "設定")) },
                navigationIcon = {
                    HapticIconButton(onClick = onBackClick) {
                        Icon(
                            PixGoIcons.Back,
                            contentDescription = localizedText("返回", "Back", "戻る")
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag(PixGoTestTags.SETTINGS_ROOT),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large),
            contentPadding = PaddingValues(vertical = PixGoSpacing.medium)
        ) {
            item(key = "spacer_top") { Spacer(modifier = Modifier.height(PixGoSpacing.small)) }

            item(key = "studio_intro") {
                StudioPageHeading(localizedText("偏好与连接", "Preferences & connections", "環境設定と接続"), pixGoStringResource(R.string.studio_settings_hint), Modifier.padding(horizontal = 24.dp))
            }

            item(key = "ai_models") {
                SectionCard(title = com.pixgo.app.ui.localization.pixGoStringResource(com.pixgo.app.R.string.ai_services_title),
                    subtitle = com.pixgo.app.ui.localization.pixGoStringResource(com.pixgo.app.R.string.ai_title)) {
                    androidx.compose.material3.TextButton(onClick = onAiSettingsClick,
                        modifier = Modifier.testTag(PixGoTestTags.AI_CONFIGURE)) {
                        Text(com.pixgo.app.ui.localization.pixGoStringResource(com.pixgo.app.R.string.ai_configure))
                    }
                }
            }

            item(key = "connection") {
                SectionCard(
                    title = localizedText("连接方式", "Connection methods", "接続方式"),
                    subtitle = localizedText("选择首页连接方式。", "Choose home-screen connection methods.", "ホームに表示する接続方式を選択。")
                ) {
                    SettingSwitchRow(
                        icon = PixGoIcons.Usb,
                        title = localizedText("显示 USB 连接", "Show USB connect", "USB接続を表示"),
                        subtitle = localizedText("首页保留有线导入入口。", "Keep wired import on the home screen.", "ホーム画面で有線インポートを利用可能にします。"),
                        checked = settings.showUsbButton,
                        onCheckedChange = viewModel::setShowUsbButton,
                        testTag = PixGoTestTags.SETTINGS_SHOW_USB
                    )
                    SettingSwitchRow(
                        icon = PixGoIcons.Storage,
                        title = localizedText("显示 FTP 接收", "Show FTP receive", "FTP受信を表示"),
                        subtitle = localizedText("为可上传的相机开启手机端 FTP 接收。", "Enable phone FTP receive for cameras that upload to PixGo.", "PixGoにアップロードするカメラ向けにFTP受信を有効にします。"),
                        checked = settings.showFtpButton,
                        onCheckedChange = viewModel::setShowFtpButton,
                        testTag = PixGoTestTags.SETTINGS_SHOW_FTP
                    )
                }
            }

            item(key = "transfer") {
                SectionCard(
                    title = localizedText("传输行为", "Transfer behavior", "転送動作"),
                    subtitle = localizedText("控制连接与导入默认行为。", "Control connection/import defaults.", "接続とインポートのデフォルト動作を設定します。")
                ) {
                    SettingSwitchRow(
                        icon = PixGoIcons.Sync,
                        title = localizedText("自动连接", "Auto connect", "自動接続"),
                        subtitle = localizedText("相机可达时自动重连。", "Auto-reconnect when the camera is reachable.", "カメラが接続可能になったら自動的に再接続します。"),
                        checked = settings.autoConnect,
                        onCheckedChange = viewModel::setAutoConnect,
                        testTag = PixGoTestTags.SETTINGS_AUTO_CONNECT
                    )
                    SettingSwitchRow(
                        icon = PixGoIcons.Download,
                        title = localizedText("自动增量导入", "Auto incremental import", "自動増分インポート"),
                        subtitle = localizedText("默认仅导入新文件。", "Import only new files by default.", "デフォルトで新規検出ファイルのみインポートします。"),
                        checked = settings.autoIncremental,
                        onCheckedChange = viewModel::setAutoIncremental
                    )
                    SettingSwitchRow(
                        icon = PixGoIcons.PhotoLibrary,
                        title = localizedText("自动同步到相册", "Auto sync to gallery", "ギャラリーに自動同期"),
                        subtitle = localizedText(
                            "仅控制是否出现在系统相册；文件仍会保存到下方保存目录。",
                            "Only controls gallery visibility; files still save to the folder below.",
                            "システムギャラリーへの公開のみ制御します。ファイルは下の保存フォルダに保存されます。"
                        ),
                        checked = settings.autoSyncGallery,
                        onCheckedChange = viewModel::setAutoSyncGallery,
                        testTag = PixGoTestTags.SETTINGS_AUTO_SYNC_GALLERY
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Folder,
                        title = localizedText("保存目录", "Save folder", "保存フォルダ"),
                        subtitle = formatSavePathDisplay(
                            path = settings.savePath,
                            internalStorageLabel = localizedText("内部存储", "Internal storage", "内部ストレージ"),
                            documentTreeLabel = localizedText("文档目录", "Document tree", "ドキュメントツリー")
                        ),
                        actionLabel = localizedText("编辑", "Edit", "編集"),
                        onClick = { showSavePathDialog = true },
                        testTag = PixGoTestTags.SETTINGS_SAVE_PATH
                    )
                }
            }

            item(key = "preview") {
                SectionCard(
                    title = localizedText("预览与设备", "Preview & device", "プレビューとデバイス"),
                    subtitle = localizedText("调整显示与运行行为。", "Tune display and runtime behavior.", "レンダリングとランタイム動作を調整します。")
                ) {
                    SettingSwitchRow(
                        icon = PixGoIcons.LockOpen,
                        title = localizedText("保持屏幕常亮", "Keep screen awake", "画面を点灯したままにする"),
                        subtitle = localizedText("长时间操作时保持亮屏。", "Keep screen on during long sessions.", "長時間の操作中に画面がスリープするのを防ぎます。"),
                        checked = settings.keepScreenOn,
                        onCheckedChange = viewModel::setKeepScreenOn
                    )
                    SettingSwitchRow(
                        icon = PixGoIcons.CameraAlt,
                        title = localizedText("优先 RAW 预览", "Prefer RAW preview", "RAWプレビューを優先"),
                        subtitle = localizedText("优先加载嵌入的 RAW 预览。", "Load embedded RAW previews before JPEG.", "JPEGフォールバックの前に埋め込みRAWプレビューを読み込みます。"),
                        checked = settings.rawPreviewFirst,
                        onCheckedChange = viewModel::setRawPreviewFirst
                    )
                    SettingSwitchRow(
                        icon = PixGoIcons.Security,
                        title = localizedText("传输完整性校验", "Transfer integrity check", "転送整合性チェック"),
                        subtitle = localizedText("传输后校验完整性（略增耗时）。", "Verify integrity after transfer (slightly slower).", "転送後にファイル内容の整合性を検証します（転送時間がわずかに増加します）。"),
                        checked = settings.verifyTransferIntegrity,
                        onCheckedChange = viewModel::setVerifyTransferIntegrity
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Battery,
                        title = localizedText("电池优化", "Battery optimization", "バッテリー最適化"),
                        subtitle = localizedText("打开厂商后台保护指引。", "Open manufacturer background-protection guide.", "メーカー別のバックグラウンド保護ガイドを開きます。"),
                        actionLabel = localizedText("打开", "Open", "開く"),
                        onClick = onBatteryOptimizationClick
                    )
                }
            }

            item(key = "language_ui") {
                SectionCard(
                    title = localizedText("语言与界面", "Language & Interface", "言語とインターフェース"),
                    subtitle = localizedText("管理语言、预览与界面外观。", "Manage language, previews, and appearance.", "言語、写真プレビュー、インターフェース外観をまとめて管理します。")
                ) {
                    ChoiceChipGroup(
                        label = localizedText("应用语言", "App language", "アプリ言語"),
                        options = listOf(AppLanguage.CHINESE, AppLanguage.ENGLISH, AppLanguage.JAPANESE),
                        selected = appLanguage,
                        optionLabel = { it.nativeName },
                        onSelect = { viewModel.setLanguage(it.code) },
                        horizontal = true
                    )

                    Spacer(modifier = Modifier.height(PixGoSpacing.mediumLarge))

                    ChoiceChipGroup(
                        label = localizedText("照片查看模式", "Photo viewer mode", "写真ビューアモード"),
                        options = listOf("CLASSIC", "STACK"),
                        selected = settings.photoViewerMode,
                        optionLabel = { photoViewerModeLabels[it].orEmpty() },
                        onSelect = viewModel::setPhotoViewerMode,
                        horizontal = true
                    )

                    Spacer(modifier = Modifier.height(PixGoSpacing.mediumLarge))

                    ThemePresetSelector(
                        currentPresetId = settings.themePreset,
                        onPresetSelect = viewModel::setThemePreset,
                        customPrimaryHue = settings.customPrimaryHue,
                        customPrimarySat = settings.customPrimarySat,
                        customSecondaryHue = settings.customSecondaryHue,
                        customSecondarySat = settings.customSecondarySat,
                        customTertiaryHue = settings.customTertiaryHue,
                        customTertiarySat = settings.customTertiarySat,
                        customAccentStrength = settings.customAccentStrength,
                        customSurfaceHue = settings.customSurfaceHue,
                        customSurfaceWarmth = settings.customSurfaceWarmth,
                        customToneDepth = settings.customToneDepth,
                        customSurfaceLift = settings.customSurfaceLift,
                        themeShape = settings.themeShape,
                        onCustomPrimaryHueChange = viewModel::setCustomPrimaryHue,
                        onCustomPrimarySatChange = viewModel::setCustomPrimarySat,
                        onCustomSecondaryHueChange = viewModel::setCustomSecondaryHue,
                        onCustomSecondarySatChange = viewModel::setCustomSecondarySat,
                        onCustomTertiaryHueChange = viewModel::setCustomTertiaryHue,
                        onCustomTertiarySatChange = viewModel::setCustomTertiarySat,
                        onCustomAccentStrengthChange = viewModel::setCustomAccentStrength,
                        onCustomSurfaceHueChange = viewModel::setCustomSurfaceHue,
                        onCustomSurfaceWarmthChange = viewModel::setCustomSurfaceWarmth,
                        onCustomToneDepthChange = viewModel::setCustomToneDepth,
                        onCustomSurfaceLiftChange = viewModel::setCustomSurfaceLift,
                        onThemeShapeChange = viewModel::setThemeShape
                    )

                    Spacer(modifier = Modifier.height(PixGoSpacing.mediumLarge))

                    DarkModeAndDynamicColorPanel(
                        darkMode = settings.darkMode,
                        onDarkModeChange = viewModel::setDarkMode,
                        useDynamicColor = settings.useDynamicColor,
                        onDynamicColorChange = viewModel::setUseDynamicColor
                    )
                }
            }

            item(key = "about_app") {
                SectionCard(
                    title = localizedText("关于与应用", "About & App", "アプリについて"),
                    subtitle = localizedText("查看应用信息、缓存与版本。", "View app info, cache, and version.", "アプリ情報の確認、キャッシュの管理、バージョン詳細のチェック。")
                ) {
                    SettingActionRow(
                        icon = PixGoIcons.Delete,
                        title = localizedText("清理缓存", "Clear cache", "キャッシュをクリア"),
                        subtitle = localizedText("删除临时文件与缩略图。", "Remove temp files and thumbnails.", "一時ファイルと生成されたサムネイルを削除します。"),
                        actionLabel = localizedText("查看", "View", "表示"),
                        onClick = {
                            onCacheClearClick?.invoke() ?: run {
                                showClearCacheDialog = true
                            }
                        },
                        testTag = PixGoTestTags.SETTINGS_CLEAR_CACHE
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Feedback,
                        title = localizedText("快速反馈", "Quick feedback", "クイックフィードバック"),
                        subtitle = localizedText("通过 GitHub Issues 或邮件反馈。", "Send feedback via GitHub Issues or email.", "GitHub Issuesまたはメールで問題や提案をお送りください。"),
                        actionLabel = localizedText("反馈", "Feedback", "フィードバック"),
                        onClick = onFeedbackClick,
                        testTag = PixGoTestTags.SETTINGS_FEEDBACK
                    )
                    SettingActionRow(
                        icon = PixGoIcons.GitHub,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = localizedText("个人项目", "Personal projects", "個人プロジェクト"),
                        subtitle = localizedText(
                            "自研节点、脚本和小工具。",
                            "Independent nodes, scripts, and small tools.",
                            "自作ノード、スクリプト、小さなツールを紹介します。"
                        ),
                        actionLabel = localizedText("查看", "View", "表示"),
                        onClick = { showPersonalProjectsDialog = true },
                        testTag = PixGoTestTags.SETTINGS_PERSONAL_PROJECTS
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Acknowledgements,
                        title = localizedText("致谢", "Acknowledgements", "謝辞"),
                        subtitle = localizedText("感谢以下渠道的技术支持与灵感。", "Thanks for technical support and inspiration.", "本プロジェクトに技術支援や着想をもたらしてくれた以下の情報源に感謝します。"),
                        actionLabel = localizedText("查看", "View", "表示"),
                        onClick = { showAcknowledgementsDialog = true },
                        testTag = PixGoTestTags.SETTINGS_ACKNOWLEDGEMENTS
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Heart,
                        title = localizedText("支持项目", "Support project", "プロジェクトを支援"),
                        subtitle = localizedText("社区驱动。喜欢的话可以请开发者喝杯咖啡。", "Community-driven. Buy the developer a coffee if you like it.", "コミュニティ駆動。このアプリが気に入ったら、開発者にコーヒーをおごってみてください。"),
                        actionLabel = localizedText("支持", "Support", "支援"),
                        onClick = { showSupportDialog = true },
                        testTag = PixGoTestTags.SETTINGS_SUPPORT
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Update,
                        title = localizedText("检查更新", "Check for updates", "アップデートを確認"),
                        subtitle = localizedText("在线检查 GitHub Releases 更新。", "Check GitHub Releases for updates.", "GitHub Releasesで利用可能なアップデートをオンライン確認します。"),
                        actionLabel = localizedText("检查", "Check", "確認"),
                        onClick = { checkForUpdates() },
                        testTag = PixGoTestTags.SETTINGS_VERSION
                    )
                    SettingActionRow(
                        icon = PixGoIcons.Info,
                        title = localizedText("关于 PixGo", "About PixGo", "PixGoについて"),
                        subtitle = localizedText("连接、浏览、传输与接收一体化。", "Integrated connect, browse, transfer, and receive flow.", "カメラ接続、閲覧、転送、受信の統合ワークフロー。"),
                        actionLabel = localizedText("查看", "View", "表示"),
                        onClick = { showAboutDialog = true },
                        testTag = PixGoTestTags.SETTINGS_ABOUT
                    )
                }
            }

            item(key = "spacer_bottom") { Spacer(modifier = Modifier.height(PixGoSpacing.medium)) }
        }
    }

    if (showSavePathDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showSavePathDialog = false },
            modifier = Modifier.testTag(PixGoTestTags.SETTINGS_SAVE_PATH_DIALOG),
            title = { Text(localizedText("保存目录", "Save folder", "保存フォルダ")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PixGoSpacing.large)) {
                    Text(
                        localizedText("可用相对路径（默认 $DEFAULT_SAVE_PATH）、绝对路径或文档目录。", "Use relative (default $DEFAULT_SAVE_PATH), absolute, or a document tree.", "相対パス（デフォルト $DEFAULT_SAVE_PATH）、絶対パス、またはドキュメントツリーを選択できます。")
                    )
                    OutlinedTextField(
                        value = manualSavePath,
                        onValueChange = { manualSavePath = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(localizedText("路径", "Path", "パス")) },
                        singleLine = true
                    )
                    HapticOutlinedButton(
                        onClick = { openDirectoryLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(PixGoIcons.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(PixGoSpacing.medium))
                        Text(localizedText("选择目录", "Choose folder", "フォルダを選択"))
                    }
                }
            },
            confirmButton = {
                PixGoDialogPrimaryAction(
                    text = localizedText("保存", "Save", "保存"),
                    onClick = {
                        viewModel.setSavePath(manualSavePath.trim())
                        showSavePathDialog = false
                        scope.launch { snackbarHostState.showSnackbar(saveFolderUpdatedText) }
                    }
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { showSavePathDialog = false },
                    modifier = Modifier.testTag(PixGoTestTags.SETTINGS_SAVE_PATH_CANCEL)
                )
            }
        )
    }

    if (showClearCacheDialog) {
        PixGoAlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            modifier = Modifier.testTag(PixGoTestTags.SETTINGS_CLEAR_CACHE_DIALOG),
            title = { Text(localizedText("清理缓存", "Clear cache", "キャッシュをクリア")) },
            text = {
                Text(
                    localizedText("删除临时文件与缩略图？", "Delete temp files and thumbnails?", "一時ファイルと生成されたサムネイルを削除しますか？")
                )
            },
            confirmButton = {
                PixGoDialogDestructiveAction(
                    text = localizedText("清理", "Clear", "クリア"),
                    onClick = {
                        scope.launch { viewModel.clearCache() }
                        showClearCacheDialog = false
                    },
                    modifier = Modifier.widthIn(max = 128.dp)
                )
            },
            dismissButton = {
                PixGoDialogSecondaryAction(
                    text = localizedText("取消", "Cancel", "キャンセル"),
                    onClick = { showClearCacheDialog = false },
                    modifier = Modifier.testTag(PixGoTestTags.SETTINGS_CLEAR_CACHE_CANCEL)
                )
            }
        )
    }

    if (showAboutDialog) {
        val aboutLayout = rememberPixGoAdaptiveLayout()
        val aboutHorizontalPadding = if (aboutLayout.isCompact) PixGoSpacing.large else PixGoSpacing.extraLarge
        val aboutVerticalPadding = if (aboutLayout.isCompact) PixGoSpacing.extraLarge else PixGoSpacing.doubleExtraLarge
        PixGoDialogSurface(
            onDismissRequest = { showAboutDialog = false },
            modifier = Modifier.testTag(PixGoTestTags.SETTINGS_ABOUT_DIALOG)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = aboutLayout.dialogMaxHeight())
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = aboutHorizontalPadding,
                        vertical = aboutVerticalPadding
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AboutDialogContent(
                    appVersion = resolveAppVersion(context),
                    isCompact = aboutLayout.isCompact
                )
            }
        }
    }

    if (showAcknowledgementsDialog) {
        AcknowledgementsDialog(
            onDismiss = { showAcknowledgementsDialog = false }
        )
    }

    if (showPersonalProjectsDialog) {
        PersonalProjectsDialog(
            onDismiss = { showPersonalProjectsDialog = false },
            onOpenProject = { project ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(project.url)))
                }.isSuccess
            },
            onCopyProject = { project ->
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                    ClipData.newPlainText("GitHub project link", project.url)
                )
                Toast.makeText(context, projectLinkCopiedText, Toast.LENGTH_SHORT).show()
            }
        )
    }

    latestUpdateInfo?.let { updateInfo ->
        if (showUpdateDialog) {
            UpdateAvailableDialog(
                updateInfo = updateInfo,
                currentVersion = resolveAppVersion(context),
                isResolvingDownload = isResolvingUpdateDownload,
                networkTip = resolveUpgradeNetworkTip(context),
                onDismiss = { showUpdateDialog = false },
                onUpgradeClick = {
                    scope.launch {
                        isResolvingUpdateDownload = true
                        val intent = runCatching {
                            viewModel.createUpdateDownloadIntent()
                        }.getOrNull()
                        isResolvingUpdateDownload = false

                        if (intent == null) {
                            snackbarHostState.showSnackbar(updateDownloadFailedText)
                            return@launch
                        }

                        runCatching {
                            context.startActivity(intent)
                        }.onSuccess {
                            showUpdateDialog = false
                        }.onFailure {
                            snackbarHostState.showSnackbar(updateDownloadFailedText)
                        }
                    }
                }
            )
        }
    }

    if (showSupportDialog) {
        val supportLayout = rememberPixGoAdaptiveLayout()
        val useWideSupportLayout = supportLayout.isTabletTheme
        PixGoDialogSurface(
            onDismissRequest = { showSupportDialog = false },
            modifier = Modifier.testTag(PixGoTestTags.SETTINGS_SUPPORT_DIALOG)
        ) {
            if (useWideSupportLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSupportDialog = false }
                        .padding(
                            horizontal = PixGoSpacing.doubleExtraLarge,
                            vertical = PixGoSpacing.extraLarge
                        ),
                    horizontalArrangement = Arrangement.spacedBy(PixGoSpacing.doubleExtraLarge),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SupportDialogCopy(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    )
                    Box(
                        modifier = Modifier.weight(0.9f),
                        contentAlignment = Alignment.Center
                    ) {
                        SupportDialogQrImage(
                            modifier = Modifier
                                .widthIn(max = 300.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSupportDialog = false }
                        .padding(
                            horizontal = PixGoSpacing.extraLarge,
                            vertical = PixGoSpacing.extraLarge
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SupportDialogCopy(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    )
                    SupportDialogQrImage(
                        modifier = Modifier
                            .padding(top = PixGoSpacing.medium)
                            .fillMaxWidth(0.88f)
                            .widthIn(max = 280.dp)
                    )
                }
            }
        }
    }


}
