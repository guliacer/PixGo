package com.pixgo.app.viewmodel

import androidx.compose.runtime.Immutable
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.data.ConnectionLogRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.data.ConnectionLog
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class LogViewerUiState(
    val textLogs: String = "",
    val connectionLogs: List<ConnectionLog> = emptyList(),
    val isRefreshing: Boolean = false
)

@HiltViewModel
class LogViewerViewModel @Inject constructor(
    private val appLogger: AppLogger,
    private val connectionLogRepository: ConnectionLogRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(LogViewerUiState())
    val uiState: StateFlow<LogViewerUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val textLogs = withContext(Dispatchers.IO) { appLogger.getLogContent() }
            val connectionLogs = connectionLogRepository.getRecent(
                System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
            )
            _uiState.value = LogViewerUiState(
                textLogs = textLogs,
                connectionLogs = connectionLogs,
                isRefreshing = false
            )
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            withContext(Dispatchers.IO) { appLogger.clearLogs() }
            val textLogs = withContext(Dispatchers.IO) { appLogger.getLogContent() }
            val connectionLogs = connectionLogRepository.getRecent(
                System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
            )
            _uiState.value = LogViewerUiState(
                textLogs = textLogs,
                connectionLogs = connectionLogs,
                isRefreshing = false
            )
        }
    }

    suspend fun exportLogsToDownloads(context: Context): String? = withContext(Dispatchers.IO) {
        val paths = appLogger.getLogFilePaths()
        if (paths.isEmpty()) return@withContext null
        val exportDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "pixgo-logs")
        if (!exportDir.exists()) exportDir.mkdirs()
        var lastExported: String? = null
        for (path in paths) {
            val source = File(path)
            if (!source.exists()) continue
            val dest = File(exportDir, source.name)
            source.inputStream().use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            lastExported = dest.absolutePath
        }
        lastExported
    }

    fun createLogShareIntent(context: Context): Intent? {
        val paths = appLogger.getLogFilePaths()
        if (paths.isEmpty()) return null
        val uris = paths.map { path ->
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (uris.size == 1) {
                putExtra(Intent.EXTRA_STREAM, uris[0])
            } else {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, "Share logs")
    }
}

internal fun formatConnectionLogForDisplay(log: ConnectionLog): String {
    val headline = listOfNotNull(
        log.level.takeIf { it.isNotBlank() },
        log.stage.takeIf { it.isNotBlank() },
        log.brand.takeIf { it.isNotBlank() },
        log.connectionType.takeIf { it.isNotBlank() }
    ).joinToString(" | ")

    val details = buildList {
        log.cameraName.takeIf { it.isNotBlank() }?.let { add("Camera: $it") }
        log.vendorId?.let { add("Vendor ID: $it") }
        log.firmwareVersion?.takeIf { it.isNotBlank() }?.let { add("Firmware: $it") }
        log.result?.takeIf { it.isNotBlank() }?.let { add("Result: $it") }
        log.durationMs?.let { add("Duration: ${it}ms") }
        log.input?.takeIf { it.isNotBlank() }?.let { add("Input: $it") }
        log.output?.takeIf { it.isNotBlank() }?.let { add("Output: $it") }
    }

    return buildString {
        append(headline.ifBlank { "Log entry" })
        append('\n')
        append(log.message)
        if (details.isNotEmpty()) {
            append('\n')
            append(details.joinToString("  "))
        }
    }
}
