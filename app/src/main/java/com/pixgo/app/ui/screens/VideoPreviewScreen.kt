package com.pixgo.app.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.TransferSourceResolver
import com.pixgo.app.ui.components.HapticIconButton
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.pixgoContentWidth
import com.pixgo.app.ui.components.rememberPixGoAdaptiveLayout
import com.pixgo.app.ui.icons.Icon
import com.pixgo.app.ui.icons.PixGoIcons
import com.pixgo.app.ui.localization.LocalAppLanguage
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.localization.resolveText
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPreviewScreen(
    sourcePath: String,
    sourceConnectionType: String,
    sourceCameraAddress: String,
    expectedSize: Long,
    onBackClick: () -> Unit
) {
    val appContext = LocalContext.current.applicationContext
    val entryPoint = remember(appContext) {
        EntryPointAccessors.fromApplication(
            appContext,
            VideoPreviewScreenEntryPoint::class.java
        )
    }
    val appLogger = entryPoint.appLogger()
    val transferSourceResolver = entryPoint.transferSourceResolver()
    val adaptiveLayout = rememberPixGoAdaptiveLayout()
    val isDirectSource = remember(sourcePath) { isDirectVideoSource(sourcePath) }
    var playableUri by remember(sourcePath) { mutableStateOf<String?>(null) }
    var temporaryFile by remember(sourcePath) { mutableStateOf<File?>(null) }
    var copiedBytes by remember(sourcePath) { mutableStateOf(0L) }
    var isPreparingSource by remember(sourcePath) { mutableStateOf(!isDirectSource) }
    var isPlaybackPreparing by remember(sourcePath) { mutableStateOf(true) }
    var errorMessage by remember(sourcePath) { mutableStateOf("") }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    val latestTemporaryFile by rememberUpdatedState(temporaryFile)
    val appLanguage = LocalAppLanguage.current
    val playbackFailedMessage = localizedText("视频播放失败", "Video playback failed", "動画再生失敗")

    BackHandler(onBack = onBackClick)

    LaunchedEffect(sourcePath, sourceConnectionType, sourceCameraAddress, expectedSize) {
        videoViewRef?.stopPlayback()
        playableUri = null
        temporaryFile = null
        copiedBytes = 0L
        errorMessage = ""
        isPlaybackPreparing = true
        isPreparingSource = !isDirectSource

        if (isDirectSource) {
            playableUri = directVideoUri(sourcePath)
            isPreparingSource = false
            return@LaunchedEffect
        }

        var createdFile: File? = null
        var handedOffToPlayer = false
        try {
            createdFile = withContext(Dispatchers.IO) {
                File.createTempFile(
                    "pixgo-video-",
                    videoFileSuffix(sourcePath),
                    appContext.cacheDir
                )
            }
            val copied = transferSourceResolver.copySourceToDestination(
                sourcePath = sourcePath,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress,
                destinationPath = createdFile.absolutePath,
                expectedSize = expectedSize,
                onBytesCopied = { copiedBytes = it }
            ) == true
            if (!copied || !createdFile.exists() || createdFile.length() <= 0L) {
                errorMessage = resolveText(appLanguage,
                    "无法读取视频文件",
                    "The video could not be read from the camera",
                    "カメラから動画を読み込めません"
                )
            } else {
                temporaryFile = createdFile
                playableUri = createdFile.toURI().toString()
                handedOffToPlayer = true
            }
        } catch (error: Exception) {
            appLogger.error("VideoPreview", "Failed to prepare remote video: ${error.message}")
            errorMessage = resolveText(appLanguage,
                "无法准备视频",
                "The video could not be prepared",
                "動画を準備できません"
            )
        } finally {
            isPreparingSource = false
            if (!handedOffToPlayer) {
                createdFile?.delete()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoViewRef?.stopPlayback()
            latestTemporaryFile?.delete()
        }
    }

    PixGoScaffold(
        topBar = {
            TopAppBar(
                title = { Text(localizedText("视频预览", "Video Preview", "動画プレビュー")) },
                navigationIcon = {
                    HapticIconButton(onClick = {
                        videoViewRef?.stopPlayback()
                        onBackClick()
                    }) {
                        Icon(PixGoIcons.Back, contentDescription = localizedText("返回", "Back", "戻る"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (playableUri != null && errorMessage.isEmpty()) {
                val currentUri = playableUri.orEmpty()
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val mediaController = MediaController(ctx)
                            mediaController.setAnchorView(this)
                            setMediaController(mediaController)
                            setOnPreparedListener {
                                isPlaybackPreparing = false
                                start()
                            }
                            setOnErrorListener { _, what, extra ->
                                appLogger.error("VideoPreview", "Video playback error: what=$what extra=$extra")
                                isPlaybackPreparing = false
                                errorMessage = playbackFailedMessage
                                true
                            }
                            videoViewRef = this
                        }
                    },
                    update = { view ->
                        if (view.tag != currentUri) {
                            view.tag = currentUri
                            isPlaybackPreparing = true
                            view.setVideoURI(Uri.parse(currentUri))
                            view.requestFocus()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (isPlaybackPreparing) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else if (isPreparingSource) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = adaptiveLayout.pagePadding)
                        .pixgoContentWidth(520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(color = Color.White)
                    Text(
                        text = videoPreparationText(copiedBytes, expectedSize),
                        color = Color.White
                    )
                }
            } else if (errorMessage.isNotEmpty()) {
                Text(
                    text = errorMessage,
                    color = Color.White,
                    modifier = Modifier
                        .padding(horizontal = adaptiveLayout.pagePadding)
                        .pixgoContentWidth(520.dp)
                )
            }
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VideoPreviewScreenEntryPoint {
    fun appLogger(): AppLogger
    fun transferSourceResolver(): TransferSourceResolver
}

private fun isDirectVideoSource(sourcePath: String): Boolean {
    return sourcePath.startsWith("http://", ignoreCase = true) ||
        sourcePath.startsWith("https://", ignoreCase = true) ||
        sourcePath.startsWith("content://", ignoreCase = true) ||
        sourcePath.startsWith("file://", ignoreCase = true) ||
        File(sourcePath).exists()
}

private fun directVideoUri(sourcePath: String): String {
    return if (sourcePath.startsWith("file://", ignoreCase = true) ||
        sourcePath.startsWith("content://", ignoreCase = true) ||
        sourcePath.startsWith("http://", ignoreCase = true) ||
        sourcePath.startsWith("https://", ignoreCase = true)
    ) {
        sourcePath
    } else {
        File(sourcePath).toURI().toString()
    }
}

private fun videoFileSuffix(sourcePath: String): String {
    val extension = sourcePath.substringAfterLast('/', "")
        .substringAfterLast('.', "")
        .take(8)
    return if (extension.isBlank()) ".mp4" else ".${extension.lowercase()}"
}

@Composable
private fun videoPreparationText(copiedBytes: Long, expectedSize: Long): String {
    if (expectedSize <= 0L) {
        return localizedText("正在准备视频...", "Preparing video...", "動画を準備中...")
    }
    val percent = (copiedBytes * 100L / expectedSize.coerceAtLeast(1L)).coerceIn(0L, 100L)
    return localizedText(
        "正在准备视频 $percent%",
        "Preparing video $percent%",
        "動画を準備中 $percent%"
    )
}
