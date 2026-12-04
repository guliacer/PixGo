package com.pixgo.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.gallery.GalleryNetworkTransport
import com.pixgo.app.core.gallery.GalleryProject
import com.pixgo.app.core.gallery.GalleryUploadMode
import com.pixgo.app.data.GalleryUploadTaskRecord
import com.pixgo.app.ui.components.StudioBackButton
import com.pixgo.app.ui.components.PixGoScaffold
import com.pixgo.app.ui.components.PixGoTopAppBar
import com.pixgo.app.ui.localization.localizedText
import com.pixgo.app.ui.test.PixGoTestTags
import com.pixgo.app.viewmodel.PhotographyViewModel
import kotlinx.coroutines.launch

@Composable
fun PhotographyHomeScreen(
    viewModel: PhotographyViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.completeAuthorization(result.data)
    }

    PixGoScaffold(
        topBar = {
            PixGoTopAppBar(
                title = { Text(localizedText("导入与 Gallery", "Import & Gallery", "取り込みと Gallery")) },
                navigationIcon = {
                    StudioBackButton(onBack, localizedText("返回", "Back", "戻る"))
                },
                actions = {
                    TextButton(onClick = viewModel::refreshProjects, enabled = state.isSignedIn && !state.isBusy) {
                        Text(localizedText("刷新", "Refresh", "更新"))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
                .testTag(PixGoTestTags.PHOTOGRAPHY_ROOT),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.PHOTOGRAPHY_STATUS)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val connectionLabel = when (val connection = state.connectionState) {
                            ConnectionState.Disconnected -> localizedText("相机未连接", "Camera disconnected", "カメラ未接続")
                            is ConnectionState.Connecting -> localizedText(
                                "正在连接 ${if (connection.type == ConnectionType.USB) "USB" else "FTP"}",
                                "Connecting via ${if (connection.type == ConnectionType.USB) "USB" else "FTP"}",
                                "${if (connection.type == ConnectionType.USB) "USB" else "FTP"} 接続中"
                            )
                            is ConnectionState.Connected -> localizedText(
                                "已连接 ${connection.cameraInfo.name}（${if (connection.type == ConnectionType.USB) "USB" else "FTP"}）",
                                "Connected to ${connection.cameraInfo.name} (${if (connection.type == ConnectionType.USB) "USB" else "FTP"})",
                                "${connection.cameraInfo.name} に接続中（${if (connection.type == ConnectionType.USB) "USB" else "FTP"}）"
                            )
                            is ConnectionState.Error -> localizedText("相机连接异常", "Camera connection error", "カメラ接続エラー")
                        }
                        val networkLabel = if (!state.networkState.connected) {
                            localizedText("离线", "Offline", "オフライン")
                        } else {
                            val transport = when (state.networkState.transport) {
                                GalleryNetworkTransport.WIFI -> localizedText("Wi-Fi", "Wi-Fi", "Wi-Fi")
                                GalleryNetworkTransport.MOBILE -> localizedText("移动网络", "Mobile", "モバイル")
                                GalleryNetworkTransport.ETHERNET -> localizedText("以太网", "Ethernet", "イーサネット")
                                GalleryNetworkTransport.OTHER -> localizedText("网络已连接", "Connected", "接続済み")
                                GalleryNetworkTransport.OFFLINE -> localizedText("离线", "Offline", "オフライン")
                            }
                            "$transport · ${if (state.networkState.metered) localizedText("计费网络", "metered", "従量制") else localizedText("非计费网络", "unmetered", "非従量制")}"
                        }
                        Text(connectionLabel, style = MaterialTheme.typography.titleMedium)
                        Text(
                            localizedText(
                                "FTP 接收端：${if (state.ftpServerStarted) "运行中" else "已停止"} · 本次接收 ${state.ftpReceivedFileCount} 张",
                                "FTP receiver: ${if (state.ftpServerStarted) "running" else "stopped"} · ${state.ftpReceivedFileCount} received",
                                "FTP 受信：${if (state.ftpServerStarted) "稼働中" else "停止中"} · ${state.ftpReceivedFileCount} 枚受信"
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(localizedText("网络：$networkLabel", "Network: $networkLabel", "ネットワーク：$networkLabel"), style = MaterialTheme.typography.bodySmall)
                        val uploaded = state.uploadTasks.count { it.status == "COMPLETED" }
                        val pending = state.uploadTasks.count { it.status in setOf("WAITING", "RETRYING", "PREPARING", "UPLOADING", "VERIFYING") }
                        val failed = state.uploadTasks.count { it.status == "FAILED" }
                        Text(
                            localizedText(
                                "本地导入 ${state.uploadTasks.size} · 已上传 $uploaded · 待上传 $pending · 失败 $failed",
                                "Local imports ${state.uploadTasks.size} · uploaded $uploaded · pending $pending · failed $failed",
                                "ローカル取込 ${state.uploadTasks.size} · アップロード済み $uploaded · 待機中 $pending · 失敗 $failed"
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(localizedText("素言画廊账号", "SuYan Gallery account", "SuYan Gallery アカウント"), style = MaterialTheme.typography.titleMedium)
                        when {
                            state.isSignedIn -> {
                                val profile = state.profile
                                Text(profile?.displayName?.takeIf(String::isNotBlank) ?: profile?.email.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                                profile?.email?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                TextButton(onClick = viewModel::logout) { Text(localizedText("退出连接", "Disconnect", "接続を解除")) }
                            }
                            else -> {
                                Text(localizedText("使用 Guli Identity 原生 OIDC 登录；授权通过系统浏览器完成，PixGo 不会要求画廊密码。", "Sign in with Guli Identity using native OIDC in the system browser.", "Guli Identity のネイティブ OIDC でサインインします。"), style = MaterialTheme.typography.bodyMedium)
                                if (!state.oidcConfigured) {
                                    Text(localizedText("尚未配置 Identity public client_id。完成客户端登记后才能启动登录。", "The Identity public client_id is not configured yet.", "Identity public client_id が未設定です。"), color = MaterialTheme.colorScheme.error)
                                }
                                Button(
                                    modifier = Modifier.testTag(PixGoTestTags.PHOTOGRAPHY_LOGIN),
                                    enabled = !state.isBusy && state.oidcConfigured,
                                    onClick = {
                                        scope.launch {
                                            runCatching { viewModel.createAuthorizationIntent() }
                                                .onSuccess { intent -> loginLauncher.launch(intent) }
                                        }
                                    }
                                ) { Text(localizedText("连接画廊账号", "Connect Gallery account", "Gallery アカウントを接続")) }
                            }
                        }
                        if (!state.apiConfigured) {
                            Text(localizedText("Gallery API 地址尚未配置；登录与项目同步需在构建配置中设置 API 根地址。", "Gallery API base URL is not configured for this build.", "Gallery API の URL がこのビルドに設定されていません。"), color = MaterialTheme.colorScheme.error)
                        }
                        state.statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (state.isBusy) CircularProgressIndicator()
                    }
                }
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(localizedText("拍摄项目与相册", "Project and album", "プロジェクトとアルバム"), style = MaterialTheme.typography.titleMedium)
                        state.selectedTarget?.let { target ->
                            Text(localizedText("当前目标：", "Current target: ", "現在の保存先：") + "${target.projectName} / ${target.albumName}")
                        } ?: Text(localizedText("尚未选择项目与相册。选择后新导入照片会按当前策略进入云端队列。", "Choose a project and album to attach future imports to the cloud queue.", "プロジェクトとアルバムを選択してください。"))
                        if (state.isSignedIn && state.apiConfigured) {
                            state.projects.forEach { project ->
                                Button(
                                    modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.PHOTOGRAPHY_PROJECT),
                                    onClick = { viewModel.selectProject(project) }
                                ) {
                                    Text("${project.name}${if (state.selectedProjectId == project.id) "  ·  ✓" else ""}")
                                }
                            }
                            state.albums.forEach { album ->
                                val project = state.projects.firstOrNull { it.id == state.selectedProjectId } ?: return@forEach
                                TextButton(
                                    modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.PHOTOGRAPHY_ALBUM),
                                    onClick = { viewModel.selectAlbum(project, album) }
                                ) { Text(localizedText("设为默认相册：", "Set default album: ", "既定アルバム：") + album.name) }
                            }
                        }
                    }
                }
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(localizedText("云端上传策略", "Cloud upload policy", "クラウドアップロード設定"), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(GalleryUploadMode.AUTO, GalleryUploadMode.WIFI_ONLY, GalleryUploadMode.MANUAL).forEach { mode ->
                                FilterChip(
                                    selected = state.uploadMode == mode,
                                    onClick = { viewModel.setUploadMode(mode) },
                                    label = {
                                        Text(when (mode) {
                                            GalleryUploadMode.AUTO -> localizedText("自动", "Auto", "自動")
                                            GalleryUploadMode.WIFI_ONLY -> localizedText("Wi-Fi", "Wi-Fi", "Wi-Fi")
                                            GalleryUploadMode.MANUAL -> localizedText("手动", "Manual", "手動")
                                        })
                                    }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(localizedText("允许移动网络", "Allow mobile data", "モバイル通信を許可"))
                            Switch(checked = state.allowMobileUploads, onCheckedChange = viewModel::setAllowMobileUploads)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(localizedText("RAW 上传偏好", "RAW upload preference", "RAW アップロード設定"))
                            Switch(checked = state.rawUploadEnabled, onCheckedChange = viewModel::setRawUploadEnabled)
                        }
                        Text(localizedText("当前 Gallery API 1.1.0 只接受 JPEG、PNG、WebP，且单张不超过 32 MiB。RAW 原片保留本地；即使启用偏好，也不会发送当前契约不支持的 RAW。", "The current Gallery API accepts JPEG, PNG, and WebP up to 32 MiB. RAW remains local until the API contract supports it.", "現在の API は JPEG、PNG、WebP（最大 32 MiB）のみ対応。RAW はローカルに保持されます。"), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(localizedText("云端同步队列", "Cloud sync queue", "クラウド同期キュー"), style = MaterialTheme.typography.titleLarge)
                    val waiting = state.uploadTasks.count { it.status in setOf("WAITING", "RETRYING", "PREPARING", "UPLOADING", "VERIFYING") }
                    val completed = state.uploadTasks.count { it.status == "COMPLETED" }
                    val failed = state.uploadTasks.count { it.status == "FAILED" }
                    Text("$completed ✓  ·  $waiting …  ·  $failed !", style = MaterialTheme.typography.labelLarge)
                }
                if (state.uploadTasks.any { it.status == "FAILED" }) {
                    TextButton(onClick = viewModel::retryAll) { Text(localizedText("重试可恢复失败项", "Retry failed uploads", "失敗を再試行")) }
                }
            }
            if (state.uploadTasks.isEmpty()) {
                item { Text(localizedText("导入完成的照片会出现在这里；原始本地文件不会因云端上传而删除。", "Completed local imports appear here. Originals are never deleted after upload.", "ローカル取り込み済みの写真がここに表示されます。アップロード後も原本は削除されません。")) }
            }
            items(state.uploadTasks, key = { it.localImportId }) { task ->
                UploadTaskCard(task, viewModel)
            }
        }
    }
}

@Composable
private fun UploadTaskCard(task: GalleryUploadTaskRecord, viewModel: PhotographyViewModel) {
    Card(modifier = Modifier.fillMaxWidth().testTag(PixGoTestTags.PHOTOGRAPHY_QUEUE)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(task.originalFilename, style = MaterialTheme.typography.titleSmall)
            Text("${task.status} · ${task.fileSize} bytes", style = MaterialTheme.typography.bodySmall)
            if (task.status == "UPLOADING") {
                val progress = (task.uploadedBytes.toFloat() / task.fileSize.coerceAtLeast(1L)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(progress * 100).toInt()}% · ${task.uploadedBytes} / ${task.fileSize} bytes", style = MaterialTheme.typography.bodySmall)
            }
            if (!task.projectName.isNullOrBlank() && !task.albumName.isNullOrBlank()) {
                Text("${task.projectName} / ${task.albumName}", style = MaterialTheme.typography.bodySmall)
            }
            task.remotePhotoId?.let { Text("Gallery photo: $it", style = MaterialTheme.typography.bodySmall) }
            task.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (task.status) {
                    "PAUSED" -> TextButton(onClick = { viewModel.resume(task) }) { Text(localizedText("继续", "Resume", "再開")) }
                    "WAITING", "FAILED", "RETRYING" -> TextButton(onClick = { viewModel.retry(task) }) { Text(localizedText("重试 / 上传", "Retry / upload", "再試行 / アップロード")) }
                    "PREPARING", "UPLOADING", "VERIFYING" -> TextButton(onClick = { viewModel.pause(task) }) { Text(localizedText("暂停", "Pause", "一時停止")) }
                }
                if (task.status !in setOf("COMPLETED", "CANCELLED")) {
                    TextButton(onClick = { viewModel.cancel(task) }) { Text(localizedText("取消", "Cancel", "キャンセル")) }
                }
            }
        }
    }
}
