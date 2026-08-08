package com.pixgo.app.viewmodel

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.TransferTaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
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
import java.util.LinkedList

data class HistoryPreviewRequest(
    val filePath: String
)

private data class HistoryFileMetadata(
    val recordedPath: String,
    val transferTime: Long,
    val fileSize: Long
)

private data class ThumbnailFailureSignature(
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
class TransferHistoryViewModel @Inject constructor(
    private val transferTaskRepository: TransferTaskRepository,
    private val photoViewerSessionRepository: PhotoViewerSessionRepository,
    private val photoPreviewLoader: PhotoPreviewLoader,
    private val settingsRepository: SettingsRepository,
    private val fileSaveHelper: FileSaveHelper,
    private val appLogger: AppLogger
) : ViewModel() {

    private val _recentSavedImages = MutableStateFlow<List<CameraFile>>(emptyList())
    val recentSavedImages: StateFlow<List<CameraFile>> = _recentSavedImages.asStateFlow()

    private val _thumbnailBitmaps = mutableStateMapOf<String, Bitmap>()
    val thumbnailBitmaps: Map<String, Bitmap> get() = _thumbnailBitmaps

    private val _galleryViewMode = MutableStateFlow(ViewMode.GRID)
    val galleryViewMode: StateFlow<ViewMode> = _galleryViewMode.asStateFlow()

    private val _gallerySortBy = MutableStateFlow(SortBy.TIME)
    val gallerySortBy: StateFlow<SortBy> = _gallerySortBy.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _thumbnailScale = MutableStateFlow(1f)
    val thumbnailScale: StateFlow<Float> = _thumbnailScale.asStateFlow()

    private val _imageRatings = MutableStateFlow<Map<String, Int>>(emptyMap())
    val imageRatings: StateFlow<Map<String, Int>> = _imageRatings.asStateFlow()

    private val thumbnailLoadJobs = mutableMapOf<String, Job>()
    private val thumbnailRequestEdges = mutableMapOf<String, Int>()
    private val loadedThumbnailEdges = mutableMapOf<String, Int>()
    private val thumbnailRequestTokens = mutableMapOf<String, Long>()
    private val thumbnailFailures = mutableMapOf<String, ThumbnailFailureSignature>()
    private var nextThumbnailRequestToken = 0L
    private var refreshRecentImagesJob: Job? = null

    private val thumbnailAccessOrder = LinkedList<String>()

    private companion object {
        private const val MAX_THUMBNAIL_CACHE_SIZE = 180
    }

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.transferGalleryViewMode,
                settingsRepository.transferGallerySortBy,
                settingsRepository.transferGalleryThumbnailScale
            ) { viewMode, sortBy, thumbnailScale ->
                Triple(
                    viewMode.toTransferGalleryViewMode(),
                    sortBy.toTransferGallerySortBy(),
                    thumbnailScale
                )
            }.collectLatest { (viewMode, sortBy, thumbnailScale) ->
                _galleryViewMode.value = viewMode
                _gallerySortBy.value = sortBy
                _thumbnailScale.value = thumbnailScale
            }
        }

        viewModelScope.launch {
            settingsRepository.imageRatings.collectLatest { ratings ->
                _imageRatings.value = ratings
            }
        }

        viewModelScope.launch {
            transferTaskRepository.observeHistory().collectLatest {
                refreshRecentSavedImages()
            }
        }

        refreshRecentSavedImages()
    }

    fun openRecentSavedImage(path: String): HistoryPreviewRequest? {
        val currentFiles = _recentSavedImages.value
        if (currentFiles.isEmpty()) {
            return null
        }
        photoViewerSessionRepository.updateSession(currentFiles)
        val targetFile = currentFiles.firstOrNull { it.path == path } ?: currentFiles.first()
        return HistoryPreviewRequest(filePath = targetFile.path)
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
                        thumbnailFailures[file.path] = file.toThumbnailFailureSignature(requestEdge)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (thumbnailRequestTokens[file.path] == requestToken) {
                    thumbnailFailures[file.path] = file.toThumbnailFailureSignature(requestEdge)
                    appLogger.error("TransferHistoryViewModel", "Failed to load thumbnail: ${error.message}")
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

    fun setGalleryViewMode(mode: ViewMode) {
        if (mode !in TRANSFER_SUPPORTED_VIEW_MODES) return
        _galleryViewMode.value = mode
        viewModelScope.launch {
            settingsRepository.setTransferGalleryViewMode(mode.name)
        }
    }

    fun setGallerySortBy(sortBy: SortBy) {
        if (sortBy !in TRANSFER_SUPPORTED_SORT_OPTIONS) return
        _gallerySortBy.value = sortBy
        viewModelScope.launch {
            settingsRepository.setTransferGallerySortBy(sortBy.name)
        }
    }

    fun updateThumbnailScale(scale: Float) {
        val normalizedScale = scale.coerceIn(0.4f, 1.7f)
        _thumbnailScale.value = normalizedScale
        viewModelScope.launch {
            settingsRepository.setTransferGalleryThumbnailScale(normalizedScale)
        }
    }

    fun toggleSelection(path: String) {
        _selectedPaths.value = _selectedPaths.value.toMutableSet().apply {
            if (contains(path)) remove(path) else add(path)
        }
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun toggleSelectAll() {
        val allPaths = _recentSavedImages.value.map { it.path }.toSet()
        _selectedPaths.value = if (allPaths.isNotEmpty() && allPaths.all { it in _selectedPaths.value }) {
            emptySet()
        } else {
            allPaths
        }
    }

    fun clearAllRecords() {
        viewModelScope.launch {
            thumbnailLoadJobs.values.forEach { it.cancel() }
            thumbnailLoadJobs.clear()
            _thumbnailBitmaps.clear()
            thumbnailAccessOrder.clear()
            thumbnailRequestEdges.clear()
            loadedThumbnailEdges.clear()
            thumbnailRequestTokens.clear()
            thumbnailFailures.clear()
            transferTaskRepository.clearAllHistory()
            refreshRecentSavedImages()
        }
    }

    fun invertSelection() {
        val allPaths = _recentSavedImages.value.map { it.path }.toSet()
        _selectedPaths.value = allPaths - _selectedPaths.value
    }

    fun deleteSelected() {
        val targetPaths = _selectedPaths.value
        if (targetPaths.isEmpty()) return

        val deletedPaths = targetPaths.filter { path ->
            runCatching { File(path).delete() }.getOrDefault(false)
        }.toSet()

        if (deletedPaths.isEmpty()) {
            return
        }

        viewModelScope.launch {
            deletedPaths.forEach { path ->
                settingsRepository.setImageRating(path, 0)
            }
        }

        _selectedPaths.value = _selectedPaths.value - deletedPaths
        deletedPaths.forEach(_thumbnailBitmaps::remove)
        deletedPaths.forEach(loadedThumbnailEdges::remove)
        deletedPaths.forEach(thumbnailRequestEdges::remove)
        deletedPaths.forEach(thumbnailRequestTokens::remove)
        deletedPaths.forEach(thumbnailFailures::remove)
        refreshRecentSavedImages()
    }

    fun refreshRecentSavedImages() {
        refreshRecentImagesJob?.cancel()
        refreshRecentImagesJob = viewModelScope.launch {
            val previewableFiles = runCatching {
                withContext(Dispatchers.IO) {
                    val saveDirectory = runCatching { fileSaveHelper.getSaveDirectory() }.getOrNull()
                    val historyMetadataByPath = loadHistoryMetadataByPath()
                    val scannedFiles = runCatching {
                        scanSavedMediaFiles(saveDirectory, maxDepth = 4)
                    }.getOrElse { error ->
                        appLogger.error("TransferHistoryViewModel", "Failed to scan saved images: ${error.message}")
                        emptyList()
                    }
                    val historyFiles = buildExistingHistoryCameraFiles(
                        historyMetadataByPath = historyMetadataByPath,
                        saveDirectory = saveDirectory,
                        scannedFiles = scannedFiles
                    )

                    mergeSavedAndHistoryFiles(scannedFiles, historyFiles)
                        .map { file ->
                            val metadata = historyMetadataByPath[file.path.normalizedHistoryPath()]
                            file.copy(
                                modifiedTime = metadata?.transferTime ?: file.modifiedTime,
                                size = metadata?.fileSize?.takeIf { it > 0L } ?: file.size
                            )
                        }
                        .sortedByDescending { it.modifiedTime }
                }
            }.getOrElse { error ->
                if (error is CancellationException) {
                    throw error
                }
                appLogger.error(
                    "TransferHistoryViewModel",
                    "Failed to refresh saved images: ${error.message}"
                )
                emptyList()
            }

            val validPaths = previewableFiles.map { it.path }.toSet()
            trimThumbnailCache(validPaths)
            _recentSavedImages.value = previewableFiles
            _selectedPaths.value = _selectedPaths.value.intersect(validPaths)
            runCatching {
                withContext(Dispatchers.IO) {
                    syncSavedImagesIntoHistory(previewableFiles)
                }
            }.onFailure { error ->
                if (error is CancellationException) {
                    throw error
                }
                appLogger.error(
                    "TransferHistoryViewModel",
                    "Failed to sync saved images into history: ${error.message}"
                )
            }
        }
    }

    private fun trimThumbnailCache(validPaths: Set<String>) {
        thumbnailLoadJobs
            .filterKeys { it !in validPaths }
            .forEach { (_, job) -> job.cancel() }
        thumbnailLoadJobs.keys.removeAll { it !in validPaths }
        thumbnailRequestEdges.keys.removeAll { it !in validPaths }
        loadedThumbnailEdges.keys.removeAll { it !in validPaths }
        thumbnailRequestTokens.keys.removeAll { it !in validPaths }
        thumbnailFailures.keys.retainAll(validPaths)
        (_thumbnailBitmaps.keys - validPaths).forEach { path ->
            _thumbnailBitmaps.remove(path)
        }
        _thumbnailBitmaps.entries.removeAll { it.value.isRecycled }
        thumbnailAccessOrder.retainAll(validPaths)
    }

    private fun evictOldestThumbnail() {
        while (_thumbnailBitmaps.size >= MAX_THUMBNAIL_CACHE_SIZE) {
            val oldestPath = thumbnailAccessOrder.pollFirst() ?: break
            _thumbnailBitmaps.remove(oldestPath)
            loadedThumbnailEdges.remove(oldestPath)
            thumbnailFailures.remove(oldestPath)
        }
    }

    private fun recordThumbnailAccess(path: String) {
        thumbnailAccessOrder.remove(path)
        thumbnailAccessOrder.addLast(path)
    }

    private fun CameraFile.toThumbnailFailureSignature(requestEdge: Int): ThumbnailFailureSignature {
        return ThumbnailFailureSignature(
            fileSize = size,
            modifiedTime = modifiedTime,
            requestEdge = requestEdge
        )
    }

    private suspend fun syncSavedImagesIntoHistory(savedImages: List<CameraFile>) {
        if (savedImages.isEmpty()) {
            return
        }

        val existingPaths = transferTaskRepository.getHistorySnapshot()
            .asSequence()
            .flatMap { record ->
                val paths = record.destinationPaths.ifEmpty { record.filePaths }
                paths.asSequence()
            }
            .map { path -> File(path).absolutePath.lowercase() }
            .toHashSet()

        savedImages
            .asSequence()
            .filter { image -> image.path.lowercase() !in existingPaths }
            .forEach { image ->
                transferTaskRepository.seedCompletedHistoryEntry(
                    taskId = buildSeedTaskId(image.path),
                    taskLabel = image.name,
                    destinationPath = image.path,
                    fileSize = image.size,
                    completedAt = System.currentTimeMillis()
                )
            }
    }

    private suspend fun loadHistoryMetadataByPath(): Map<String, HistoryFileMetadata> {
        return transferTaskRepository.getHistorySnapshot()
            .asSequence()
            .filter { record -> record.status == "completed" }
            .flatMap { record ->
                val paths = record.destinationPaths.ifEmpty { record.filePaths }
                val transferTime = record.updatedAt.takeIf { it > 0L } ?: record.createdAt
                paths.asSequence().mapIndexed { index, path ->
                    path.normalizedHistoryPath() to HistoryFileMetadata(
                        recordedPath = path,
                        transferTime = transferTime,
                        fileSize = record.fileSizes.getOrNull(index) ?: 0L
                    )
                }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, values) -> values.maxBy { it.transferTime } }
    }

    private fun buildExistingHistoryCameraFiles(
        historyMetadataByPath: Map<String, HistoryFileMetadata>,
        saveDirectory: File?,
        scannedFiles: List<CameraFile>
    ): List<CameraFile> {
        val scannedFilesByName = scannedFiles
            .asSequence()
            .map { File(it.path) }
            .filter { it.exists() && it.isFile }
            .groupBy { it.name.lowercase() }
            .mapValues { (_, files) -> files.maxBy { it.lastModified() } }

        return historyMetadataByPath.values
            .asSequence()
            .mapNotNull { metadata ->
                runCatching {
                    val file = resolveHistoryFileFromScannedFiles(
                        path = metadata.recordedPath,
                        saveDirectory = saveDirectory,
                        scannedFilesByName = scannedFilesByName
                    ) ?: return@runCatching null
                    if (!file.exists() || !file.isFile) return@runCatching null
                    file.toCameraFile().takeIf(CameraFile::isPreviewableLocalMedia)
                }.getOrNull()
            }
            .toList()
    }

    private fun buildSeedTaskId(path: String): String {
        val bytes = path.lowercase().toByteArray(StandardCharsets.UTF_8)
        return "saved-history-${UUID.nameUUIDFromBytes(bytes)}"
    }

    private fun supportsThumbnail(file: CameraFile): Boolean {
        return file.type in PreviewableImageFileTypes || file.type == FileType.VIDEO
    }

}

internal fun mergeSavedAndHistoryFiles(
    scannedFiles: List<CameraFile>,
    historyFiles: List<CameraFile>
): List<CameraFile> {
    val scannedPaths = scannedFiles
        .asSequence()
        .map { it.path.normalizedHistoryPath() }
        .toHashSet()

    return scannedFiles + historyFiles.filter { file ->
        file.path.normalizedHistoryPath() !in scannedPaths
    }
}

internal fun scanSavedMediaFiles(
    saveDirectory: File?,
    maxDepth: Int = 4
): List<CameraFile> {
    saveDirectory ?: return emptyList()
    return buildHistorySearchDirectories(saveDirectory)
        .asSequence()
        .distinctBy { directory ->
            runCatching { directory.canonicalPath }
                .getOrDefault(directory.absolutePath)
                .lowercase()
        }
        .filter { it.exists() && it.isDirectory }
        .flatMap { directory ->
            directory.walkTopDown()
                .maxDepth(maxDepth)
                .asSequence()
        }
        .filter { file ->
            file.isFile &&
                !file.isHidden &&
                !file.name.startsWith(".trashed-", ignoreCase = true)
        }
        .map(File::toCameraFile)
        .filter(CameraFile::isPreviewableLocalMedia)
        .distinctBy { it.path.normalizedHistoryPath() }
        .sortedByDescending { it.modifiedTime }
        .toList()
}

private fun String.normalizedHistoryPath(): String {
    return runCatching { File(this).absolutePath }.getOrDefault(this).lowercase()
}

internal fun resolveHistoryFile(path: String, saveDirectory: File?): File? {
    val recordedFile = File(path)
    if (recordedFile.exists() && recordedFile.isFile) return recordedFile

    saveDirectory ?: return null
    if (!canSearchHistorySaveDirectory(path, recordedFile, saveDirectory)) return null

    val fileName = recordedFile.name.takeIf { it.isNotBlank() } ?: return null
    return buildHistorySearchDirectories(saveDirectory)
        .asSequence()
        .distinctBy { directory ->
            runCatching { directory.canonicalPath }
                .getOrDefault(directory.absolutePath)
                .lowercase()
        }
        .filter { it.exists() && it.isDirectory }
        .flatMap { directory ->
            directory.walkTopDown()
                .maxDepth(4)
                .asSequence()
        }
        .firstOrNull { candidate ->
            candidate.isFile && candidate.name.equals(fileName, ignoreCase = true)
        }
}

private fun resolveHistoryFileFromScannedFiles(
    path: String,
    saveDirectory: File?,
    scannedFilesByName: Map<String, File>
): File? {
    val recordedFile = File(path)
    if (recordedFile.exists() && recordedFile.isFile) return recordedFile

    saveDirectory ?: return null
    if (!canSearchHistorySaveDirectory(path, recordedFile, saveDirectory)) return null

    val fileName = recordedFile.name.takeIf { it.isNotBlank() } ?: return null
    return scannedFilesByName[fileName.lowercase()]
        ?.takeIf { it.exists() && it.isFile }
}

private fun canSearchHistorySaveDirectory(
    path: String,
    recordedFile: File,
    saveDirectory: File
): Boolean {
    val saveDirectoryPath = runCatching { saveDirectory.canonicalPath }
        .getOrDefault(saveDirectory.absolutePath)
    val recordedPath = runCatching { recordedFile.canonicalPath }
        .getOrDefault(recordedFile.absolutePath)
    return path.contains("transfer-staging", ignoreCase = true) ||
        recordedPath == saveDirectoryPath ||
        recordedPath.startsWith("$saveDirectoryPath${File.separator}")
}

internal fun buildHistorySearchDirectories(saveDirectory: File): List<File> {
    val directories = mutableListOf(saveDirectory)
    val normalizedPath = saveDirectory.absoluteFile.path.replace('\\', '/').trimEnd('/')
    val externalStorageRoot = Environment.getExternalStorageDirectory().absolutePath.replace('\\', '/').trimEnd('/')
    val externalRootMarkers = listOf("$externalStorageRoot/")
    val marker = externalRootMarkers.firstOrNull { normalizedPath.contains(it, ignoreCase = true) }
        ?: return directories
    val markerStart = normalizedPath.indexOf(marker, ignoreCase = true)
    val rootPath = normalizedPath.substring(0, markerStart + marker.length).trimEnd('/')
    val relativePath = normalizedPath.substring(markerStart + marker.length).trim('/')
    if (rootPath.isBlank() || relativePath.isBlank()) return directories

    val firstSegment = relativePath.substringBefore('/').lowercase()
    if (firstSegment !in setOf("pictures", "dcim")) {
        directories += File(rootPath, "Pictures/$relativePath")
        directories += File(rootPath, "DCIM/$relativePath")
    }
    if (firstSegment !in setOf("movies", "dcim")) {
        directories += File(rootPath, "Movies/$relativePath")
    }
    return directories
}

private val TRANSFER_SUPPORTED_VIEW_MODES = setOf(
    ViewMode.GRID,
    ViewMode.LIST,
    ViewMode.WATERFALL
)

private val TRANSFER_SUPPORTED_SORT_OPTIONS = setOf(
    SortBy.TIME,
    SortBy.NAME,
    SortBy.SIZE
)

private fun String.toTransferGalleryViewMode(): ViewMode {
    return when (uppercase()) {
        "LIST" -> ViewMode.LIST
        "WATERFALL" -> ViewMode.WATERFALL
        else -> ViewMode.GRID
    }
}

private fun String.toTransferGallerySortBy(): SortBy {
    return when (uppercase()) {
        "NAME" -> SortBy.NAME
        "SIZE" -> SortBy.SIZE
        else -> SortBy.TIME
    }
}
