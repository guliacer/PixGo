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
            _selectedPaths.value = emptySet()
            // 只清除传输记录元数据，不删除已落盘照片。
            transferTaskRepository.clearAllHistory()
            // 列表以历史记录为唯一数据源；清空后立即置空，避免扫描保存目录“复活”记录。
            _recentSavedImages.value = emptyList()
            appLogger.info(
                "TransferHistoryViewModel",
                "Cleared all transfer history records; saved media files were left untouched"
            )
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
                    val historyMetadataByPath = loadHistoryMetadataByPath()
                    if (historyMetadataByPath.isEmpty()) {
                        // 历史为空时不再扫描保存目录，避免“清空后又自动恢复”。
                        emptyList()
                    } else {
                        val saveDirectory = runCatching { fileSaveHelper.getSaveDirectory() }.getOrNull()
                        // 仅用扫描结果做“历史路径已移动/重命名”的解析辅助，不把目录内全部文件当成历史。
                        val scannedFiles = runCatching {
                            scanSavedMediaFiles(saveDirectory, maxDepth = 4)
                        }.getOrElse { error ->
                            appLogger.error(
                                "TransferHistoryViewModel",
                                "Failed to scan saved images for history resolve: ${error.message}"
                            )
                            emptyList()
                        }
                        buildExistingHistoryCameraFiles(
                            historyMetadataByPath = historyMetadataByPath,
                            saveDirectory = saveDirectory,
                            scannedFiles = scannedFiles
                        ).map { file ->
                            val metadata = historyMetadataByPath[file.path.normalizedHistoryPath()]
                                ?: historyMetadataByPath.entries
                                    .firstOrNull { (key, _) ->
                                        File(key).name.equals(file.name, ignoreCase = true)
                                    }
                                    ?.value
                            file.copy(
                                modifiedTime = metadata?.transferTime ?: file.modifiedTime,
                                size = metadata?.fileSize?.takeIf { it > 0L } ?: file.size
                            )
                        }.sortedByDescending { it.modifiedTime }
                    }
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

    private fun supportsThumbnail(file: CameraFile): Boolean {
        return file.type in PreviewableImageFileTypes || file.type == FileType.VIDEO
    }

}

/**
 * 历史页仅展示“传输记录中仍存在于磁盘的文件”。
 * 目录扫描结果只用于补齐历史路径解析，不得单独成为列表数据源，
 * 否则清空记录后会因保存目录仍有照片而自动恢复。
 */
internal fun historyOnlyPreviewFiles(
    historyFiles: List<CameraFile>
): List<CameraFile> = historyFiles
    .distinctBy { it.path.normalizedHistoryPath() }
    .sortedByDescending { it.modifiedTime }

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
    // 优先直接拼路径探测：scoped storage 下 listFiles 可能为空，但 app 通过 MediaStore
    // 写出的已知路径 File.exists() 通常仍可用（例如 Photo → Pictures/Photo）。
    resolveHistoryFileByDirectCandidates(fileName, saveDirectory)?.let { return it }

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
    scannedFilesByName[fileName.lowercase()]
        ?.takeIf { it.exists() && it.isFile }
        ?.let { return it }

    // 扫描可能因 scoped storage 列不出 Pictures/Photo；再尝试直接路径。
    return resolveHistoryFileByDirectCandidates(fileName, saveDirectory)
}

/**
 * 在保存目录及其 MediaStore 归一化变体下，用「目录 + 文件名」直接探测，
 * 不依赖 listFiles（规避 Android 11+ 公共目录列举限制）。
 */
internal fun resolveHistoryFileByDirectCandidates(fileName: String, saveDirectory: File): File? {
    if (fileName.isBlank()) return null
    return buildHistorySearchDirectories(saveDirectory)
        .asSequence()
        .distinctBy { directory ->
            runCatching { directory.canonicalPath }
                .getOrDefault(directory.absolutePath)
                .lowercase()
        }
        .map { directory -> File(directory, fileName) }
        .firstOrNull { candidate -> candidate.exists() && candidate.isFile }
}

private fun canSearchHistorySaveDirectory(
    path: String,
    recordedFile: File,
    saveDirectory: File
): Boolean {
    if (path.contains("transfer-staging", ignoreCase = true) ||
        path.contains("ftp-inbox", ignoreCase = true)
    ) {
        return true
    }

    val recordedPath = runCatching { recordedFile.canonicalPath }
        .getOrDefault(recordedFile.absolutePath)
    val recordedParent = runCatching { recordedFile.parentFile?.canonicalPath }
        .getOrNull()
        ?: recordedFile.parent
        ?: return false

    // 允许在保存目录及其 Pictures/DCIM/Movies 变体下做文件名回退
    // （MediaStore 常把 `Photo` 归一化到 `Pictures/Photo`）。
    return buildHistorySearchDirectories(saveDirectory).any { variant ->
        val variantPath = runCatching { variant.canonicalPath }
            .getOrDefault(variant.absolutePath)
        recordedPath == variantPath ||
            recordedPath.startsWith("$variantPath${File.separator}") ||
            recordedParent.equals(variantPath, ignoreCase = true) ||
            isMediaStoreNormalizedSibling(recordedParent, variantPath)
    }
}

/**
 * 判断历史记录父目录与搜索目录是否为 MediaStore 归一化前后的兄弟关系，
 * 例如 `/storage/emulated/0/Photo` ↔ `/storage/emulated/0/Pictures/Photo`。
 */
internal fun isMediaStoreNormalizedSibling(recordedParentPath: String, searchDirectoryPath: String): Boolean {
    val recorded = recordedParentPath.replace('\\', '/').trimEnd('/')
    val search = searchDirectoryPath.replace('\\', '/').trimEnd('/')
    if (recorded.isBlank() || search.isBlank()) return false
    if (recorded.equals(search, ignoreCase = true)) return true

    val recordedRelative = stripPublicMediaRoot(volumeRelativePath(recorded))
    val searchRelative = stripPublicMediaRoot(volumeRelativePath(search))
    return recordedRelative.isNotBlank() &&
        recordedRelative.equals(searchRelative, ignoreCase = true)
}

/** `/storage/emulated/0/Photo` → `Photo`；`/storage/XXXX-XXXX/DCIM` → `DCIM`。 */
internal fun volumeRelativePath(absolutePath: String): String {
    val normalized = absolutePath.replace('\\', '/').trimEnd('/')
    val primaryMatch = Regex("""^/storage/[^/]+/\d+/(.*)$""").find(normalized)
    if (primaryMatch != null) {
        return primaryMatch.groupValues[1]
    }
    val secondaryMatch = Regex("""^/storage/[^/]+/(.*)$""").find(normalized)
    if (secondaryMatch != null) {
        return secondaryMatch.groupValues[1]
    }
    return normalized.trim('/')
}

private fun stripPublicMediaRoot(relativePath: String): String {
    val trimmed = relativePath.trim('/')
    if (trimmed.isBlank()) return ""
    val mediaRoots = setOf("pictures", "dcim", "movies", "download", "documents")
    val first = trimmed.substringBefore('/').lowercase()
    return if (first in mediaRoots) {
        trimmed.substringAfter('/', missingDelimiterValue = "")
    } else {
        trimmed
    }
}

internal fun buildHistorySearchDirectories(saveDirectory: File): List<File> {
    val externalRoot = runCatching {
        Environment.getExternalStorageDirectory().absolutePath
    }.getOrNull()
    return buildHistorySearchDirectories(saveDirectory, externalRoot)
}

/**
 * @param externalStorageRoot 可注入，便于 JVM 单测；为 null 时按 `/storage/...` 路径启发式解析。
 */
internal fun buildHistorySearchDirectories(
    saveDirectory: File,
    externalStorageRoot: String?
): List<File> {
    val directories = mutableListOf(saveDirectory)
    val normalizedPath = saveDirectory.absoluteFile.path.replace('\\', '/').trimEnd('/')
    val (rootPath, relativePath) = resolveExternalRootAndRelative(normalizedPath, externalStorageRoot)
        ?: return directories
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

private fun resolveExternalRootAndRelative(
    normalizedPath: String,
    externalStorageRoot: String?
): Pair<String, String>? {
    val configuredRoot = externalStorageRoot
        ?.replace('\\', '/')
        ?.trimEnd('/')
        ?.takeIf { it.isNotBlank() }
    if (configuredRoot != null) {
        val marker = "$configuredRoot/"
        val markerStart = normalizedPath.indexOf(marker, ignoreCase = true)
        if (markerStart >= 0) {
            val rootPath = normalizedPath.substring(0, markerStart + marker.length).trimEnd('/')
            val relativePath = normalizedPath.substring(markerStart + marker.length).trim('/')
            return rootPath to relativePath
        }
    }

    // JVM/无 Environment 时：/storage/emulated/0/Photo → root=/storage/emulated/0, rel=Photo
    val primaryMatch = Regex("""^(/storage/[^/]+/\d+)/(.*)$""").find(normalizedPath)
    if (primaryMatch != null) {
        return primaryMatch.groupValues[1] to primaryMatch.groupValues[2]
    }
    val secondaryMatch = Regex("""^(/storage/[^/]+)/(.*)$""").find(normalizedPath)
    if (secondaryMatch != null) {
        return secondaryMatch.groupValues[1] to secondaryMatch.groupValues[2]
    }
    return null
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
