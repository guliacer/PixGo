package com.pixgo.app.viewmodel

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.data.TransferTaskRecord
import com.pixgo.app.core.transfer.FtpServer
import com.pixgo.app.core.transfer.FtpSessionManager
import com.pixgo.app.core.transfer.FtpSessionUiState
import com.pixgo.app.core.transfer.FtpTransferStatus
import com.pixgo.app.core.transfer.TransferTaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.util.LinkedList
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FtpThumbnailFailureSignature(
    val fileSize: Long,
    val modifiedTime: Long,
    val requestEdge: Int
) {
    fun matches(file: CameraFile, requestEdge: Int): Boolean {
        return fileSize == file.size &&
            modifiedTime == file.modifiedTime &&
            this.requestEdge >= requestEdge
    }
}

@HiltViewModel
class FtpConnectViewModel @Inject constructor(
    private val ftpSessionManager: FtpSessionManager,
    private val photoPreviewLoader: PhotoPreviewLoader,
    private val photoViewerSessionRepository: PhotoViewerSessionRepository,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger,
    private val transferTaskRepository: TransferTaskRepository
) : ViewModel() {
    val uiState: StateFlow<FtpSessionUiState> = ftpSessionManager.uiState

    private val _thumbnailBitmaps = mutableStateMapOf<String, Bitmap>()
    val thumbnailBitmaps: Map<String, Bitmap> get() = _thumbnailBitmaps

    private val thumbnailAccessOrder = LinkedList<String>()

    private val _thumbnailScale = MutableStateFlow(1f)
    val thumbnailScale: StateFlow<Float> = _thumbnailScale.asStateFlow()

    private val _imageRatings = MutableStateFlow<Map<String, Int>>(emptyMap())
    val imageRatings: StateFlow<Map<String, Int>> = _imageRatings.asStateFlow()

    private val _receivedMedia = MutableStateFlow<List<CameraFile>>(emptyList())
    val receivedMedia: StateFlow<List<CameraFile>> = _receivedMedia.asStateFlow()

    private val thumbnailLoadJobs = mutableMapOf<String, Job>()
    private val thumbnailRequestEdges = mutableMapOf<String, Int>()
    private val loadedThumbnailEdges = mutableMapOf<String, Int>()
    private val thumbnailRequestTokens = mutableMapOf<String, Long>()
    private val thumbnailFailures = mutableMapOf<String, FtpThumbnailFailureSignature>()
    private var nextThumbnailRequestToken = 0L
    private val lastKnownFileSizes = mutableMapOf<String, Long>()
    private var mediaCleared = false

    init {
        viewModelScope.launch {
            combine(
                uiState,
                transferTaskRepository.observeHistory()
            ) { state, historyRecords -> state to historyRecords }
                .collectLatest { (state, historyRecords) ->
                    val (previewableFiles, currentFileSizes) =
                        if (mediaCleared && state.activeTransfer == null) {
                            emptyList<CameraFile>() to emptyMap<String, Long>()
                        } else {
                            mediaCleared = false
                            withContext(Dispatchers.IO) {
                                val media = buildReceivedMedia(
                                    files = state.receivedFiles,
                                    activeTransfer = state.activeTransfer,
                                    historyRecords = historyRecords,
                                    saveDirectory = File(state.saveDirectoryPath)
                                )
                                val fileSizes = media.associate { file ->
                                    val size = File(file.path)
                                        .takeIf { it.exists() }
                                        ?.length()
                                        ?: 0L
                                    file.path to size
                                }
                                media to fileSizes
                            }
                        }
                    val validPaths = previewableFiles.map { it.path }.toSet()
                    val activeTransferPath = state.activeTransfer?.remotePath

                    previewableFiles.forEach { file ->
                        val currentSize = currentFileSizes[file.path] ?: 0L
                        val previousSize = lastKnownFileSizes[file.path]
                        if (previousSize != null && currentSize != previousSize) {
                            _thumbnailBitmaps.remove(file.path)
                            loadedThumbnailEdges.remove(file.path)
                            thumbnailFailures.remove(file.path)
                            thumbnailRequestEdges.remove(file.path)
                            photoPreviewLoader.evictMemoryCache(file.path)
                        }
                        lastKnownFileSizes[file.path] = currentSize
                    }

                    val activeTransferFileName = activeTransferPath
                        ?.replace('\\', '/')
                        ?.substringAfterLast('/')
                        ?.ifBlank { null }

                    if (activeTransferFileName != null) {
                        val activePath = previewableFiles.firstOrNull {
                            it.name == activeTransferFileName || it.path.endsWith("/$activeTransferFileName")
                        }?.path
                        if (activePath != null && state.activeTransfer.isActive) {
                            _thumbnailBitmaps.remove(activePath)
                            loadedThumbnailEdges.remove(activePath)
                            thumbnailFailures.remove(activePath)
                            thumbnailRequestEdges.remove(activePath)
                            photoPreviewLoader.evictMemoryCache(activePath)
                        }
                    }

                    thumbnailLoadJobs
                        .filterKeys { it !in validPaths }
                        .forEach { (_, job) -> job.cancel() }
                    thumbnailLoadJobs.keys.removeAll { it !in validPaths }
                    thumbnailRequestEdges.keys.removeAll { it !in validPaths }
                    loadedThumbnailEdges.keys.removeAll { it !in validPaths }
                    thumbnailRequestTokens.keys.removeAll { it !in validPaths }
                    thumbnailFailures.keys.retainAll(validPaths)
                    lastKnownFileSizes.keys.retainAll(validPaths)
                    (_thumbnailBitmaps.keys - validPaths).forEach { path ->
                        _thumbnailBitmaps.remove(path)
                        thumbnailAccessOrder.remove(path)
                    }
                    _thumbnailBitmaps.entries.removeAll { it.value.isRecycled }
                    _receivedMedia.value = previewableFiles
                }
        }

        viewModelScope.launch {
            settingsRepository.imageRatings.collectLatest { ratings ->
                _imageRatings.value = ratings
            }
        }

        viewModelScope.launch {
            settingsRepository.transferGalleryThumbnailScale.collectLatest { thumbnailScale ->
                _thumbnailScale.value = thumbnailScale
            }
        }
    }

    fun syncSavePath(savePath: String) {
        ftpSessionManager.syncSavePath(savePath)
    }

    fun updatePort(value: String) {
        ftpSessionManager.updatePort(value)
    }

    fun updateUsername(value: String) {
        ftpSessionManager.updateUsername(value)
    }

    fun updatePassword(value: String) {
        ftpSessionManager.updatePassword(value)
    }

    fun startReceiver() {
        ftpSessionManager.startReceiver()
    }

    fun saveCurrentConfiguration() {
        ftpSessionManager.saveCurrentConfiguration()
    }

    fun refreshNetworkAddress() {
        ftpSessionManager.refreshNetworkAddress()
    }

    fun stopReceiver(preserveNotice: Boolean = false) {
        ftpSessionManager.stopReceiver(preserveNotice)
    }

    fun resetCredentials() {
        ftpSessionManager.resetCredentials()
    }

    fun requestThumbnail(file: CameraFile, minEdgePx: Int = 320) {
        if (!supportsThumbnail(file)) return
        val requestEdge = minEdgePx.coerceAtLeast(320)
        val loadedEdge = loadedThumbnailEdges[file.path] ?: 0
        if (_thumbnailBitmaps.containsKey(file.path) && !_thumbnailBitmaps[file.path]!!.isRecycled && loadedEdge >= requestEdge) return
        val previousFailure = thumbnailFailures[file.path]
        if (previousFailure?.matches(file, requestEdge) == true) return
        if (previousFailure != null) {
            thumbnailFailures.remove(file.path)
        }

        val activeRequestEdge = thumbnailRequestEdges[file.path] ?: 0
        if (thumbnailLoadJobs.containsKey(file.path) && activeRequestEdge >= requestEdge) return

        thumbnailLoadJobs.remove(file.path)?.cancel()
        thumbnailRequestEdges[file.path] = requestEdge
        val requestToken = ++nextThumbnailRequestToken
        thumbnailRequestTokens[file.path] = requestToken

        val previewPath = file.thumbnailUri ?: file.path
        thumbnailLoadJobs[file.path] = viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.Default) {
                    photoPreviewLoader.loadThumbnail(
                        filePath = previewPath,
                        minEdgePx = requestEdge
                    )
                }
                if (bitmap != null) {
                    if (thumbnailRequestTokens[file.path] == requestToken) {
                        evictOldestThumbnail()
                        _thumbnailBitmaps[file.path] = bitmap
                        loadedThumbnailEdges[file.path] = maxOf(bitmap.width, bitmap.height)
                        recordThumbnailAccess(file.path)
                    }
                } else {
                    if (thumbnailRequestTokens[file.path] == requestToken) {
                        thumbnailFailures[file.path] = file.toFtpThumbnailFailureSignature(requestEdge)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (thumbnailRequestTokens[file.path] == requestToken) {
                    thumbnailFailures[file.path] = file.toFtpThumbnailFailureSignature(requestEdge)
                    appLogger.error("FtpConnectViewModel", "Failed to load thumbnail: ${error.message}")
                }
            } finally {
                if (thumbnailRequestTokens[file.path] == requestToken) {
                    thumbnailLoadJobs.remove(file.path)
                    thumbnailRequestEdges.remove(file.path)
                    thumbnailRequestTokens.remove(file.path)
                }
            }
        }
    }

    fun updateThumbnailScale(scale: Float) {
        val normalizedScale = scale.coerceIn(0.4f, 1.7f)
        _thumbnailScale.value = normalizedScale
        viewModelScope.launch {
            settingsRepository.setTransferGalleryThumbnailScale(normalizedScale)
        }
    }

    fun preparePreview(path: String): String? {
        val previewableFiles = _receivedMedia.value
        if (previewableFiles.isEmpty()) {
            return null
        }
        photoViewerSessionRepository.updateSession(previewableFiles)
        return previewableFiles.firstOrNull { it.path == path }?.path ?: previewableFiles.first().path
    }

    private fun supportsThumbnail(file: CameraFile): Boolean {
        return file.type in PreviewableImageFileTypes
    }

    private fun evictOldestThumbnail() {
        while (_thumbnailBitmaps.size >= MAX_THUMBNAIL_CACHE_SIZE && thumbnailAccessOrder.isNotEmpty()) {
            val oldestPath = thumbnailAccessOrder.pollFirst() ?: break
            _thumbnailBitmaps.remove(oldestPath)
            loadedThumbnailEdges.remove(oldestPath)
        }
    }

    private fun recordThumbnailAccess(path: String) {
        thumbnailAccessOrder.remove(path)
        thumbnailAccessOrder.addLast(path)
    }

    private fun CameraFile.toFtpThumbnailFailureSignature(requestEdge: Int): FtpThumbnailFailureSignature {
        return FtpThumbnailFailureSignature(
            fileSize = size,
            modifiedTime = modifiedTime,
            requestEdge = requestEdge
        )
    }

    fun clearTransferRecords() {
        viewModelScope.launch {
            thumbnailLoadJobs.values.forEach { it.cancel() }
            thumbnailLoadJobs.clear()

            _thumbnailBitmaps.clear()
            thumbnailAccessOrder.clear()

            thumbnailRequestEdges.clear()
            loadedThumbnailEdges.clear()
            thumbnailRequestTokens.clear()
            thumbnailFailures.clear()
            lastKnownFileSizes.clear()

            mediaCleared = true
            _receivedMedia.value = emptyList()

            ftpSessionManager.clearReceivedFiles()

            transferTaskRepository.clearAllHistory()
        }
    }

    companion object {
        const val DEFAULT_FTP_PORT = FtpSessionManager.DEFAULT_FTP_PORT
        const val UNKNOWN_IP_ADDRESS = FtpSessionManager.UNKNOWN_IP_ADDRESS
        private const val MAX_THUMBNAIL_CACHE_SIZE = 180
    }
}

internal fun buildReceivedMedia(
    files: List<File>,
    activeTransfer: FtpTransferStatus?,
    historyRecords: List<TransferTaskRecord> = emptyList(),
    saveDirectory: File? = null
): List<CameraFile> {
    val cutoffTime = System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
    val activeFile = activeTransfer
        ?.localPath
        ?.takeIf { it.isNotBlank() }
        ?.let(::File)
        ?.takeIf { file ->
            file.exists() &&
                file.isFile &&
                file.extension.lowercase() in FtpServer.supportedExtensions &&
                !FtpServer.isTransientUploadFile(file.name)
        }
    val activePath = activeFile?.absolutePath
    val historyFiles = historyRecords
        .asSequence()
        .filter { record ->
            record.status == "completed" &&
                record.sourceConnectionType.equals("FTP", ignoreCase = true)
        }
        .flatMap { record ->
            record.destinationPaths.ifEmpty { record.filePaths }.asSequence()
        }
        .mapNotNull { path ->
            resolveHistoryFile(path, saveDirectory)
        }
        .toList()

    val historyPaths = historyFiles.map { it.absolutePath }.toSet()
    return (listOfNotNull(activeFile) + files + historyFiles)
        .distinctBy { it.absolutePath }
        .filter { file ->
            file.absolutePath in historyPaths ||
                file.absolutePath == activePath ||
                file.lastModified() >= cutoffTime
        }
        .toPreviewableCameraFiles()
        .map { file ->
            if (file.path == activePath) {
                file.copy(
                    size = activeTransfer?.bytesReceived?.takeIf { it > 0L } ?: file.size,
                    modifiedTime = activeTransfer?.updatedAt?.takeIf { it > 0L } ?: file.modifiedTime
                )
            } else {
                file
            }
        }
        .sortedByDescending { it.modifiedTime }
}
