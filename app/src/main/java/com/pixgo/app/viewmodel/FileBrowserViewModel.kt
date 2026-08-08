package com.pixgo.app.viewmodel

import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.connection.BrandType
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.core.file.SortBy
import com.pixgo.app.core.file.ViewMode
import com.pixgo.app.core.file.nextSortAscending
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.connection.usb.UsbMtpClient
import com.pixgo.app.core.connection.usb.mergeUsbBrowseFiles
import com.pixgo.app.core.transfer.TransferSourceResolver
import com.pixgo.app.core.transfer.TransferTaskRepository
import com.pixgo.app.core.transfer.incremental.IncrementalImportManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.LinkedList
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

data class PrefetchState(
    val isActive: Boolean = false,
    val current: Int = 0,
    val total: Int = 0
) {
    val progress: Float get() = if (total > 0) current.toFloat() / total else 0f
}

private data class PendingUsbThumbnailRequest(
    val file: CameraFile,
    val requestEdge: Int
)

@HiltViewModel
class FileBrowserViewModel @Inject constructor(
    private val fileManager: FileManager,
    private val photoPreviewLoader: PhotoPreviewLoader,
    private val settingsRepository: SettingsRepository,
    private val photoViewerSessionRepository: PhotoViewerSessionRepository,
    private val transferSourceResolver: TransferSourceResolver,
    private val transferTaskRepository: TransferTaskRepository,
    private val incrementalImportManager: IncrementalImportManager,
    private val usbMtpClient: UsbMtpClient,
    private val appLogger: AppLogger
) : ViewModel() {

    private val _files = MutableStateFlow<List<CameraFile>>(emptyList())
    val files: StateFlow<List<CameraFile>> = _files

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _selectedType = MutableStateFlow<FileType?>(FileType.JPEG)
    val selectedType: StateFlow<FileType?> = _selectedType

    private val _sortBy = MutableStateFlow(SortBy.TIME)
    val sortBy: StateFlow<SortBy> = _sortBy

    private val _sortAscending = MutableStateFlow(false)
    val sortAscending: StateFlow<Boolean> = _sortAscending

    private val _selectedFiles = MutableStateFlow<Set<String>>(emptySet())
    val selectedFiles: StateFlow<Set<String>> = _selectedFiles

    private val _viewMode = MutableStateFlow(ViewMode.GRID)
    val viewMode: StateFlow<ViewMode> = _viewMode

    private val _thumbnailSize = MutableStateFlow(100)
    val thumbnailSize: StateFlow<Int> = _thumbnailSize

    private val _showSizeSlider = MutableStateFlow(false)
    val showSizeSlider: StateFlow<Boolean> = _showSizeSlider

    private val _thumbnailBitmaps = mutableStateMapOf<String, Bitmap>()
    val thumbnailBitmaps: Map<String, Bitmap> get() = _thumbnailBitmaps

    private val _browseSessionVersion = MutableStateFlow(0L)
    val browseSessionVersion: StateFlow<Long> = _browseSessionVersion.asStateFlow()

    private val _hasAuthorizedUsbTree = MutableStateFlow(false)
    val hasAuthorizedUsbTree: StateFlow<Boolean> = _hasAuthorizedUsbTree.asStateFlow()


    private val _browseError = MutableStateFlow(false)
    val browseError: StateFlow<Boolean> = _browseError.asStateFlow()

    private val _prefetchState = MutableStateFlow(PrefetchState())
    val prefetchState: StateFlow<PrefetchState> = _prefetchState.asStateFlow()

    private val thumbnailLoadJobs = mutableMapOf<String, Job>()
    private val thumbnailRequestEdges = mutableMapOf<String, Int>()
    private val loadedThumbnailEdges = mutableMapOf<String, Int>()
    private val thumbnailRequestTokens = mutableMapOf<String, Long>()
    private val thumbnailFailures = mutableMapOf<String, Int>()
    private val thumbnailRetryNotBefore = mutableMapOf<String, Long>()
    private val pendingUsbThumbnailRequests = linkedMapOf<String, PendingUsbThumbnailRequest>()

    private val firstScreenSeedPaths = linkedSetOf<String>()
    private val thumbnailLoadSemaphore = Semaphore(1)
    private val thumbnailAccessOrder = LinkedList<String>()

    private var nextThumbnailRequestToken = 0L
    private var currentSourceConnectionType = ""
    private var currentSourceCameraAddress = ""
    private var currentBrowseKey = ""
    private var batchPrefetchJob: Job? = null
    private var postBrowseThumbnailJob: Job? = null
    private var nameResolutionJob: Job? = null
    private var currentUsbDevice: UsbDevice? = null

    @Volatile
    private var isBatchPrefetchRunning = false

    val filteredFiles: StateFlow<List<CameraFile>> = combine(
        _files,
        _selectedType,
        _sortBy,
        _sortAscending
    ) { files, type, sort, ascending ->
        fileManager.sortFiles(fileManager.filterFiles(files, type), sort, ascending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val imageFiles: StateFlow<List<CameraFile>> = combine(
        _files,
        _selectedType
    ) { files, type ->
        val base = if (type != null) files.filter { it.type == type } else files
        base.filter { it.type == FileType.JPEG || it.type == FileType.RAW }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.browserViewMode,
                settingsRepository.browserFileTypeFilter,
                settingsRepository.browserSortBy,
                settingsRepository.browserSortAscending,
                settingsRepository.browserThumbnailSize
            ) { browserViewMode, browserFileTypeFilter, browserSortBy, browserSortAscending, browserThumbnailSize ->
                Quintuple(
                    browserViewMode.toViewMode(),
                    browserFileTypeFilter.toFileTypeFilter(),
                    browserSortBy.toSortBy(),
                    browserSortAscending,
                    browserThumbnailSize
                )
            }.collectLatest { (viewMode, selectedType, sortBy, sortAscending, thumbnailSize) ->
                _viewMode.value = viewMode
                _selectedType.value = selectedType
                _sortBy.value = sortBy
                _sortAscending.value = sortAscending
                _thumbnailSize.value = thumbnailSize
            }
        }
    }

    fun browseFiles(
        cameraId: String,
        connectionType: ConnectionType,
        device: Any? = null,
        forceRefresh: Boolean = false
    ) {
        val sourceAddress = cameraId.ifBlank { (device as? UsbDevice)?.deviceName.orEmpty() }
        val nextBrowseKey = "${connectionType.toStorageValue()}:${sourceAddress.ifBlank { "unknown" }}"
        val browseKeyChanged = currentBrowseKey != nextBrowseKey
        currentBrowseKey = nextBrowseKey
        currentSourceConnectionType = connectionType.toStorageValue()
        currentSourceCameraAddress = sourceAddress
        currentUsbDevice = if (connectionType == ConnectionType.USB) device as? UsbDevice else null
        _isLoading.value = true
        _browseSessionVersion.value += 1

        appLogger.info(
            "FileBrowserViewModel",
            "browseFiles: cameraId=$cameraId connectionType=$connectionType forceRefresh=$forceRefresh browseKeyChanged=$browseKeyChanged"
        )

        viewModelScope.launch {
            clearThumbnailCache()
            if (browseKeyChanged) {
                clearSelection()
                _hasAuthorizedUsbTree.value = false
            }

            try {
                if (connectionType == ConnectionType.USB && device != null) {
                    delay(USB_BROWSE_SETTLE_DELAY_MS)
                }

                var browsedFiles = fileManager.browseFiles(
                    cameraId = cameraId,
                    connectionType = connectionType,
                    device = device,
                    // Keep the complete USB inventory so RAW previews can find a same-name JPEG.
                    fileTypeFilter = if (connectionType == ConnectionType.USB) null else _selectedType.value,
                    forceRefresh = forceRefresh,
                    onPartialResult = { partialFiles ->
                        publishBrowseFiles(connectionType, partialFiles)
                    }
                )
                publishBrowseFiles(connectionType, browsedFiles)

                if (connectionType == ConnectionType.USB && device != null && browsedFiles.isEmpty()) {
                    appLogger.info("FileBrowserViewModel", "USB browse returned empty; retrying after settle delay")
                    delay(USB_BROWSE_RETRY_DELAY_MS)
                    browsedFiles = fileManager.browseFiles(
                        cameraId = cameraId,
                        connectionType = connectionType,
                        device = device,
                        fileTypeFilter = if (connectionType == ConnectionType.USB) null else _selectedType.value,
                        forceRefresh = true,
                        onPartialResult = { partialFiles ->
                            publishBrowseFiles(connectionType, partialFiles)
                        }
                    )
                    publishBrowseFiles(connectionType, browsedFiles)
                }

                if (connectionType == ConnectionType.USB && browsedFiles.isNotEmpty()) {
                    startUsbThumbnailBatchPrefetch(browsedFiles)
                    maybeStartUsbNameResolution(browsedFiles)
                }
            } catch (error: Exception) {
                appLogger.error("FileBrowserViewModel", "Browse failed: ${error.message}")
                _browseError.value = true
            } finally {
                _isLoading.value = false
                if (connectionType == ConnectionType.USB && _files.value.isNotEmpty()) {
                    startPostBrowseUsbThumbnailRequests(_files.value)
                }
            }
        }
    }

    private fun publishBrowseFiles(connectionType: ConnectionType, files: List<CameraFile>) {
        val previousCount = _files.value.size
        _files.value = files
        _selectedFiles.value = _selectedFiles.value.intersect(files.map { it.path }.toSet())
        _browseError.value = false
        clearHiddenUsbTypeFilterIfNeeded(connectionType, files)



        if (
            connectionType == ConnectionType.USB &&
            files.size >= USB_EARLY_THUMBNAIL_MIN_FILES &&
            previousCount < USB_EARLY_THUMBNAIL_MIN_FILES
        ) {
            startPostBrowseUsbThumbnailRequests(files)
        }
    }

    private fun startUsbThumbnailBatchPrefetch(files: List<CameraFile>) {



        val usbDevice = currentUsbDevice ?: return
        batchPrefetchJob?.cancel()
        batchPrefetchJob = viewModelScope.launch {
            try {
                val mediaFiles = files.filter { supportsThumbnail(it) }
                if (mediaFiles.isEmpty()) return@launch
                appLogger.info(
                    "FileBrowserViewModel",
                    "Skipping background USB thumbnail warmup for ${mediaFiles.size} files; " +
                        "visible cells will load on-screen first (device=${usbDevice.deviceName})"
                )
            } finally {
                isBatchPrefetchRunning = false
                _prefetchState.value = PrefetchState(isActive = false)
            }
        }
    }

    private fun startPostBrowseUsbThumbnailRequests(files: List<CameraFile>) {
        if (currentUsbDevice == null || files.isEmpty()) return

        val requestSessionVersion = _browseSessionVersion.value
        postBrowseThumbnailJob?.cancel()
        postBrowseThumbnailJob = viewModelScope.launch {
            delay(USB_POST_BROWSE_THUMBNAIL_DELAY_MS)
            if (requestSessionVersion != _browseSessionVersion.value || currentUsbDevice == null) return@launch



            val sortedNewest = fileManager
                .sortFiles(fileManager.filterFiles(files, _selectedType.value), SortBy.TIME, ascending = false)
                .asSequence()
                .filter { supportsThumbnail(it) }
                .take(USB_FIRST_SCREEN_THUMBNAIL_COUNT)
                .toList()

            val requests = linkedMapOf<String, PendingUsbThumbnailRequest>()

            pendingUsbThumbnailRequests.values.forEach { pending ->
                addUsbThumbnailRequest(requests, pending.file, pending.requestEdge)
            }
            pendingUsbThumbnailRequests.clear()
            sortedNewest.forEach { file ->
                addUsbThumbnailRequest(requests, file, MIN_THUMBNAIL_REQUEST_EDGE_PX)
            }

            val ordered = requests.values
                .sortedByDescending { parseMtpObjectHandleFromPath(it.file.path) ?: Int.MIN_VALUE }
                .take(USB_FIRST_SCREEN_THUMBNAIL_COUNT)

            appLogger.info(
                "FileBrowserViewModel",
                "First-screen USB thumbnail fast path: seeding ${ordered.size} newest files"
            )

            firstScreenSeedPaths.clear()
            ordered.forEach { firstScreenSeedPaths.add(it.file.path) }

            ordered.forEach { pending ->

                if (_thumbnailBitmaps.containsKey(pending.file.path)) return@forEach
                requestThumbnail(pending.file, pending.requestEdge)
            }
        }
    }

    private fun addUsbThumbnailRequest(
        requests: MutableMap<String, PendingUsbThumbnailRequest>,
        file: CameraFile,
        requestEdge: Int
    ) {
        if (!supportsThumbnail(file)) return
        val existing = requests[file.path]
        if (existing == null || existing.requestEdge < requestEdge) {
            requests[file.path] = PendingUsbThumbnailRequest(file, requestEdge)
        }
    }

    private fun deferUsbThumbnailRequest(file: CameraFile, requestEdge: Int) {
        val existing = pendingUsbThumbnailRequests[file.path]
        if (existing == null || existing.requestEdge < requestEdge) {
            pendingUsbThumbnailRequests[file.path] = PendingUsbThumbnailRequest(file, requestEdge)
        }
    }



    private fun firstScreenSeedsSettled(): Boolean {
        if (firstScreenSeedPaths.isEmpty()) return true
        return firstScreenSeedPaths.all { path ->
            _thumbnailBitmaps.containsKey(path) || !thumbnailLoadJobs.containsKey(path)
        }
    }

    private fun maybeStartUsbNameResolution(files: List<CameraFile>) {
        val placeholderFiles = files.filter { isPlaceholderUsbFileName(it.name) }
        if (placeholderFiles.isEmpty()) return

        startUsbNameResolution(placeholderFiles)
    }

    private fun startUsbNameResolution(files: List<CameraFile>) {
        val usbDevice = currentUsbDevice ?: return
        nameResolutionJob?.cancel()
        nameResolutionJob = viewModelScope.launch {






            delay(USB_NAME_RESOLUTION_SEED_REGISTER_FLOOR_MS)
            val enrichDeadline = System.currentTimeMillis() + USB_NAME_RESOLUTION_START_DELAY_MS
            while (
                System.currentTimeMillis() < enrichDeadline &&
                !firstScreenSeedsSettled()
            ) {
                delay(USB_NAME_RESOLUTION_SEED_POLL_MS)
            }

            val placeholders = files
                .filter { isPlaceholderUsbFileName(it.name) }
                .sortedByDescending { parseMtpObjectHandleFromPath(it.path) ?: Int.MIN_VALUE }
                .take(USB_NAME_RESOLUTION_VISIBLE_COUNT)

            if (placeholders.isEmpty()) return@launch
            appLogger.info(
                "FileBrowserViewModel",
                "Resolving real names for ${placeholders.size} newest placeholder USB files"
            )

            var resolvedCount = 0
            for (file in placeholders) {

                if (_files.value.none { it.path == file.path }) continue

                if (thumbnailLoadJobs.isNotEmpty()) {
                    delay(USB_NAME_RESOLUTION_BUSY_BACKOFF_MS)

                    if (thumbnailLoadJobs.isNotEmpty()) {
                        delay(USB_NAME_RESOLUTION_BUSY_BACKOFF_MS)
                        if (thumbnailLoadJobs.isNotEmpty()) continue
                    }
                }
                try {
                    val resolvedName = thumbnailLoadSemaphore.withPermit {

                        if (thumbnailLoadJobs.isNotEmpty()) {
                            null
                        } else {
                            usbMtpClient.resolveDisplayName(usbDevice, file)
                        }
                    }
                    if (!resolvedName.isNullOrBlank() && resolvedName != file.name) {
                        _files.value = _files.value.map { current ->
                            if (current.path == file.path) {
                                current.copy(
                                    name = resolvedName,
                                    type = FileManager.determineFileType(resolvedName)
                                )
                            } else {
                                current
                            }
                        }
                        resolvedCount++
                    }
                } catch (error: Exception) {
                    appLogger.debug(
                        "FileBrowserViewModel",
                        "USB name resolution failed for ${file.name}: ${error.message}"
                    )
                }
                delay(USB_NAME_RESOLUTION_ITEM_PAUSE_MS)
            }
            appLogger.info(
                "FileBrowserViewModel",
                "USB name resolution finished: $resolvedCount/${placeholders.size}"
            )
        }
    }

    fun clearBrowseState() {
        cancelThumbnailLoads()
        _files.value = emptyList()
        _selectedFiles.value = emptySet()
        _hasAuthorizedUsbTree.value = false
        _prefetchState.value = PrefetchState()
        currentBrowseKey = ""
        currentSourceConnectionType = ""
        currentSourceCameraAddress = ""
        currentUsbDevice = null
        _browseSessionVersion.value += 1
        clearThumbnailCache()
    }

    fun browseAuthorizedUsbTree(treeUri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val authorizedFiles = usbMtpClient.browseFilesViaDocumentTreeUri(treeUri).map { file ->
                    file.copy(
                        sourceConnectionType = ConnectionType.USB.toStorageValue(),
                        sourceCameraAddress = currentSourceCameraAddress
                    )
                }
                val mergedFiles = mergeUsbBrowseFiles(_files.value, authorizedFiles)
                _files.value = mergedFiles
                _hasAuthorizedUsbTree.value = authorizedFiles.isNotEmpty()
                clearHiddenUsbTypeFilterIfNeeded(ConnectionType.USB, mergedFiles)
                appLogger.info(
                    "FileBrowserViewModel",
                    "Authorized USB tree merged ${authorizedFiles.size} files into browser: total=${mergedFiles.size}"
                )
            } catch (error: Exception) {
                appLogger.error("FileBrowserViewModel", "Authorized USB tree browse failed: ${error.message}")
            } finally {
                _isLoading.value = false
                if (currentUsbDevice != null && _files.value.isNotEmpty()) {
                    startPostBrowseUsbThumbnailRequests(_files.value)
                }
            }
        }
    }

    fun setSelectedType(type: FileType?) {
        _selectedType.value = type
        viewModelScope.launch {
            settingsRepository.setBrowserFileTypeFilter(type.toStorageValue())
        }
    }

    private fun clearHiddenUsbTypeFilterIfNeeded(connectionType: ConnectionType, files: List<CameraFile>) {
        val selectedType = _selectedType.value ?: return
        if (connectionType != ConnectionType.USB) return
        val mediaFiles = files.filterNot { it.isDirectory }
        if (mediaFiles.isEmpty()) return
        if (mediaFiles.any { it.type == selectedType }) return

        appLogger.info(
            "FileBrowserViewModel",
            "USB browse found ${mediaFiles.size} media files but filter ${selectedType.displayName} hides them; clearing filter"
        )
        setSelectedType(null)
        _selectedFiles.value = emptySet()
    }

    fun setSortBy(sortBy: SortBy) {
        val nextAscending = nextSortAscending(_sortBy.value, sortBy, _sortAscending.value)
        _sortBy.value = sortBy
        _sortAscending.value = nextAscending
        viewModelScope.launch {
            settingsRepository.setBrowserSort(sortBy.name, nextAscending)
        }
    }

    fun setViewMode(mode: ViewMode) {
        _viewMode.value = mode
        viewModelScope.launch {
            settingsRepository.setBrowserViewMode(mode.name)
        }
    }

    fun setThumbnailSize(size: Int) {
        val normalizedSize = size.coerceIn(48, 200)
        _thumbnailSize.value = normalizedSize
        viewModelScope.launch {
            settingsRepository.setBrowserThumbnailSize(normalizedSize)
        }
    }

    fun toggleSizeSlider() {
        _showSizeSlider.value = !_showSizeSlider.value
    }

    fun hideSizeSlider() {
        _showSizeSlider.value = false
    }

    fun toggleFileSelection(path: String) {
        _selectedFiles.value = if (path in _selectedFiles.value) {
            _selectedFiles.value - path
        } else {
            _selectedFiles.value + path
        }
    }

    fun setFileSelection(path: String, selected: Boolean) {
        _selectedFiles.value = if (selected) {
            _selectedFiles.value + path
        } else {
            _selectedFiles.value - path
        }
    }

    fun selectAll() {
        toggleAllVisibleFiles()
    }

    fun toggleAllVisibleFiles() {
        val currentFiltered = currentSelectableFiles()
        val visiblePaths = currentFiltered.map { it.path }.toSet()
        _selectedFiles.value = if (visiblePaths.isNotEmpty() && visiblePaths.all { it in _selectedFiles.value }) {
            _selectedFiles.value - visiblePaths
        } else {
            (_selectedFiles.value + visiblePaths).intersect(visiblePaths)
        }
    }

    fun invertVisibleFileSelection() {
        val visiblePaths = currentSelectableFiles().map { it.path }.toSet()
        if (visiblePaths.isEmpty()) return
        _selectedFiles.value = visiblePaths - _selectedFiles.value
    }

    private fun currentSelectableFiles(): List<CameraFile> {
        return fileManager.sortFiles(
            fileManager.filterFiles(_files.value, _selectedType.value),
            _sortBy.value,
            _sortAscending.value
        ).filterNot { it.isDirectory }
    }

    fun selectNewFilesOnly() {
        viewModelScope.launch {
            val currentFiltered = currentSelectableFiles()
            val newFiles = incrementalImportManager.getNewFiles(currentFiltered)
            _selectedFiles.value = newFiles.map { it.path }.toSet()
            appLogger.info(
                "FileBrowserViewModel",
                "Smart select: ${newFiles.size}/${currentFiltered.size} new files selected"
            )
        }
    }

    fun clearSelection() {
        _selectedFiles.value = emptySet()
    }

    fun clearTransferRecords() {
        viewModelScope.launch {
            cancelThumbnailLoads()
            _thumbnailBitmaps.clear()
            thumbnailAccessOrder.clear()
            thumbnailFailures.clear()
            loadedThumbnailEdges.clear()
            transferTaskRepository.clearAllHistory()
        }
    }

    fun getSelectedCameraFiles(): List<CameraFile> {
        return _files.value.filter { it.path in _selectedFiles.value }
    }

    fun requestThumbnail(file: CameraFile, minEdgePx: Int = 320) {
        if (!supportsThumbnail(file)) return

        val companionPreviewFile = if (file.type == FileType.RAW) {
            findCompanionJpegForRaw(file, _files.value)
        } else {
            null
        }
        val previewFile = companionPreviewFile ?: file
        val previewPath = previewFile.thumbnailUri ?: previewFile.path
        val thumbnailSourceConnectionType = previewFile.sourceConnectionType
            .ifBlank { file.sourceConnectionType }
            .ifBlank { currentSourceConnectionType }
        val thumbnailSourceCameraAddress = previewFile.sourceCameraAddress
            .ifBlank { file.sourceCameraAddress }
            .ifBlank { currentSourceCameraAddress }
        val isUsbSource = isUsbLikeThumbnailSource(previewPath, thumbnailSourceConnectionType)
        val requestEdge = if (isUsbSource) {
            minEdgePx.coerceIn(MIN_THUMBNAIL_REQUEST_EDGE_PX, MAX_USB_THUMBNAIL_REQUEST_EDGE_PX)
        } else {
            minEdgePx.coerceAtLeast(MIN_THUMBNAIL_REQUEST_EDGE_PX)
        }

        val loadedEdge = loadedThumbnailEdges[file.path] ?: 0
        if (_thumbnailBitmaps.containsKey(file.path) && loadedEdge >= requestEdge) return
        if (!isUsbSource && (thumbnailFailures[file.path] ?: 0) >= requestEdge) return


        if (isUsbSource && _isLoading.value) {
            deferUsbThumbnailRequest(file, requestEdge)
            return
        }
        if (isUsbSource && (thumbnailRetryNotBefore[file.path] ?: 0L) > System.currentTimeMillis()) return

        val activeRequestEdge = thumbnailRequestEdges[file.path] ?: 0
        if (thumbnailLoadJobs.containsKey(file.path) && activeRequestEdge >= requestEdge) return

        thumbnailLoadJobs.remove(file.path)?.cancel()
        thumbnailRequestEdges[file.path] = requestEdge
        val requestToken = ++nextThumbnailRequestToken
        thumbnailRequestTokens[file.path] = requestToken

        thumbnailLoadJobs[file.path] = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            try {
                if (isUsbSource) {
                    nameResolutionJob?.cancel()
                    nameResolutionJob = null
                    thumbnailFailures.remove(file.path)

                    val mtpHandle = parseMtpObjectHandleFromPath(previewPath)
                    var hasCachedMtpBytes = hasCachedUsbThumbnailBytes(mtpHandle)
                    if (!hasCachedMtpBytes && isBatchPrefetchRunning) {
                        val waitStartedAt = System.currentTimeMillis()
                        while (
                            !hasCachedMtpBytes &&
                            isBatchPrefetchRunning &&
                            System.currentTimeMillis() - waitStartedAt < USB_VISIBLE_THUMBNAIL_CACHE_WAIT_MS
                        ) {
                            delay(USB_VISIBLE_THUMBNAIL_CACHE_POLL_MS)
                            hasCachedMtpBytes = hasCachedUsbThumbnailBytes(mtpHandle)
                        }
                    }

                    if (!hasCachedMtpBytes) {
                        appLogger.debug(
                            "FileBrowserViewModel",
                            "USB thumbnail for ${file.name} has no warmed byte cache; using bounded quick path" +
                                (companionPreviewFile?.let { " via ${it.name}" } ?: "")
                        )
                    }

                    val bitmap = thumbnailLoadSemaphore.withPermit {
                        withTimeoutOrNull(USB_VISIBLE_THUMBNAIL_LOAD_TIMEOUT_MS) {
                            withContext(Dispatchers.Default) {
                                photoPreviewLoader.loadUsbQuickThumbnail(
                                    filePath = previewPath,
                                    minEdgePx = requestEdge,
                                    sourceConnectionType = thumbnailSourceConnectionType,
                                    sourceCameraAddress = thumbnailSourceCameraAddress,
                                    imageWidth = previewFile.imageWidth,
                                    imageHeight = previewFile.imageHeight,
                                    fileSize = previewFile.size,
                                    modifiedTime = previewFile.modifiedTime
                                )
                            }
                        }
                    }
                    if (bitmap == null && System.currentTimeMillis() - startedAt >= USB_VISIBLE_THUMBNAIL_LOAD_TIMEOUT_MS) {
                        appLogger.debug(
                            "FileBrowserViewModel",
                            "USB thumbnail quick load timed out for ${file.name} after ${System.currentTimeMillis() - startedAt}ms"
                        )
                    }
                    handleThumbnailResult(
                        file = file,
                        bitmap = bitmap,
                        requestEdge = requestEdge,
                        requestToken = requestToken,
                        isUsbSource = true,
                        elapsedMs = System.currentTimeMillis() - startedAt
                    )
                } else {
                    val bitmap = withContext(Dispatchers.Default) {
                        photoPreviewLoader.loadThumbnail(
                            filePath = previewPath,
                            minEdgePx = requestEdge,
                            sourceConnectionType = thumbnailSourceConnectionType,
                            sourceCameraAddress = thumbnailSourceCameraAddress
                        )
                    }
                    handleThumbnailResult(
                        file = file,
                        bitmap = bitmap,
                        requestEdge = requestEdge,
                        requestToken = requestToken,
                        isUsbSource = false,
                        elapsedMs = System.currentTimeMillis() - startedAt
                    )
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

    private fun handleThumbnailResult(
        file: CameraFile,
        bitmap: Bitmap?,
        requestEdge: Int,
        requestToken: Long,
        isUsbSource: Boolean,
        elapsedMs: Long
    ) {
        if (thumbnailRequestTokens[file.path] != requestToken) return

        if (bitmap != null) {
            evictOldestThumbnail()
            _thumbnailBitmaps[file.path] = bitmap
            loadedThumbnailEdges[file.path] = maxOf(bitmap.width, bitmap.height)
            recordThumbnailAccess(file.path)
            thumbnailFailures.remove(file.path)
            thumbnailRetryNotBefore.remove(file.path)
            if (isUsbSource) {
                appLogger.debug(
                    "FileBrowserViewModel",
                    "USB thumbnail loaded for ${file.name}: ${bitmap.width}x${bitmap.height} in ${elapsedMs}ms edge=$requestEdge"
                )
            }
            return
        }

        if (isUsbSource) {
            if (isBatchPrefetchRunning) {
                thumbnailRetryNotBefore.remove(file.path)
                viewModelScope.launch {
                    delay(USB_VISIBLE_THUMBNAIL_RETRY_DELAY_MS)
                    requestThumbnail(file, requestEdge)
                }
                appLogger.debug(
                    "FileBrowserViewModel",
                    "USB thumbnail for ${file.name} waiting for warmup cache; retry scheduled"
                )
            } else {
                thumbnailRetryNotBefore[file.path] = System.currentTimeMillis() + USB_THUMBNAIL_RETRY_COOLDOWN_MS
                appLogger.warning(
                    "FileBrowserViewModel",
                    "USB thumbnail load returned null for ${file.name}; retry delayed"
                )
            }
        } else {
            thumbnailFailures[file.path] = requestEdge
        }
    }

    private fun hasCachedUsbThumbnailBytes(mtpHandle: Int?): Boolean {
        val handle = mtpHandle ?: return false
        return usbMtpClient.hasCachedThumbnailBytes(currentUsbDevice, handle) ||
            usbMtpClient.hasCachedPartialObjectBytes(currentUsbDevice, handle)
    }

    private suspend fun resolveCameraDisplayNameIfNeeded(
        file: CameraFile,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ) {
        if (!isPlaceholderUsbFileName(file.name)) return
        val lookupFile = file.copy(
            sourceConnectionType = file.sourceConnectionType.ifBlank { sourceConnectionType },
            sourceCameraAddress = file.sourceCameraAddress.ifBlank { sourceCameraAddress }
        )
        val resolvedName = transferSourceResolver.resolvePreferredDisplayName(lookupFile)
            ?.takeIf { it.isNotBlank() && it != file.name }
            ?: return

        _files.value = _files.value.map { current ->
            if (current.path == file.path) {
                current.copy(
                    name = resolvedName,
                    type = FileManager.determineFileType(resolvedName)
                )
            } else {
                current
            }
        }
    }

    fun preparePhotoViewerSession() {
        cancelThumbnailLoads()
        val visibleFiles = fileManager.filterFiles(_files.value, _selectedType.value)
        val orderedFiles = fileManager.sortFiles(
            visibleFiles,
            _sortBy.value,
            _sortAscending.value
        )
        val sessionFiles = orderedFiles
            .filter(::supportsPhotoViewer)
            .map { file ->
                if (file.type == FileType.RAW) {
                    findCompanionJpegForRaw(file, _files.value)?.let { companion ->
                        file.copy(thumbnailUri = companion.path)
                    } ?: file
                } else {
                    file
                }
            }
        photoViewerSessionRepository.updateSession(
            sessionFiles
        )
        appLogger.debug(
            "FileBrowserViewModel",
            "Prepared photo viewer session from ${orderedFiles.size} visible files"
        )
    }

    fun cancelThumbnailLoads() {
        val jobs = thumbnailLoadJobs.values.toList()
        thumbnailLoadJobs.clear()
        thumbnailRequestEdges.clear()
        thumbnailRequestTokens.clear()
        thumbnailRetryNotBefore.clear()
        pendingUsbThumbnailRequests.clear()
        jobs.forEach { it.cancel() }
        batchPrefetchJob?.cancel()
        batchPrefetchJob = null
        postBrowseThumbnailJob?.cancel()
        postBrowseThumbnailJob = null
        nameResolutionJob?.cancel()
        nameResolutionJob = null
        isBatchPrefetchRunning = false
        _prefetchState.value = PrefetchState()
    }



    fun cancelThumbnailRequest(path: String) {
        val job = thumbnailLoadJobs.remove(path) ?: run {
            pendingUsbThumbnailRequests.remove(path)
            return
        }
        thumbnailRequestEdges.remove(path)
        thumbnailRequestTokens.remove(path)
        pendingUsbThumbnailRequests.remove(path)
        job.cancel()
        appLogger.debug("FileBrowserViewModel", "Cancelled off-screen USB thumbnail request for $path")
    }

    private fun clearThumbnailCache() {
        cancelThumbnailLoads()
        thumbnailFailures.clear()
        thumbnailRetryNotBefore.clear()
        loadedThumbnailEdges.clear()
        thumbnailAccessOrder.clear()
        photoPreviewLoader.clearMemoryCache()
        _thumbnailBitmaps.clear()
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

    private fun supportsThumbnail(file: CameraFile): Boolean {
        return file.type == FileType.JPEG ||
            file.type == FileType.RAW ||
            file.type == FileType.VIDEO
    }

    private fun supportsPhotoViewer(file: CameraFile): Boolean {
        return file.type == FileType.JPEG ||
            file.type == FileType.RAW
    }

    private fun calculateOptimalPrefetchCount(
        totalFiles: Int,
        deviceBrand: BrandType
    ): Int {
        val baseCount = when (deviceBrand) {
            BrandType.SONY -> 32
            BrandType.DJI -> 20
            BrandType.CANON -> 28
            BrandType.NIKON -> 28
            BrandType.FUJIFILM -> 24
            else -> 24
        }

        return when {
            totalFiles <= 16 -> totalFiles
            totalFiles <= 50 -> (totalFiles * 0.6f).toInt()
            totalFiles <= 100 -> baseCount
            else -> (baseCount * 1.25f).toInt()
        }.coerceAtLeast(MIN_PREFETCH_COUNT).coerceAtMost(MAX_PREFETCH_COUNT)
    }

    private companion object {
        private const val USB_BROWSE_SETTLE_DELAY_MS = 600L
        private const val USB_BROWSE_RETRY_DELAY_MS = 1500L
        private const val MIN_THUMBNAIL_REQUEST_EDGE_PX = 160
        private const val MAX_USB_THUMBNAIL_REQUEST_EDGE_PX = 320
        private const val MAX_THUMBNAIL_CACHE_SIZE = 256
        private const val USB_NAME_RESOLUTION_MAX_BACKGROUND_COUNT = 64

        private const val USB_NAME_RESOLUTION_VISIBLE_COUNT = 48

        private const val USB_NAME_RESOLUTION_START_DELAY_MS = 8_000L

        private const val USB_NAME_RESOLUTION_SEED_POLL_MS = 150L


        private const val USB_NAME_RESOLUTION_SEED_REGISTER_FLOOR_MS = 400L
        private const val USB_NAME_RESOLUTION_ITEM_PAUSE_MS = 120L
        private const val USB_NAME_RESOLUTION_BUSY_BACKOFF_MS = 400L
        private const val USB_PARTIAL_PREFETCH_PROBE_COUNT = 8
        private const val USB_PARTIAL_PREFETCH_CHUNK_SIZE = 4
        private const val USB_PREFETCH_CHUNK_PAUSE_MS = 80L
        private const val USB_THUMBNAIL_RETRY_COOLDOWN_MS = 4_000L
        private const val USB_VISIBLE_THUMBNAIL_CACHE_WAIT_MS = 120L
        private const val USB_VISIBLE_THUMBNAIL_CACHE_POLL_MS = 30L
        private const val USB_VISIBLE_THUMBNAIL_LOAD_TIMEOUT_MS = 5_000L
        private const val USB_VISIBLE_THUMBNAIL_RETRY_DELAY_MS = 400L
        private const val USB_PREFETCH_AFTER_BROWSE_PAUSE_MS = 100L
        private const val USB_POST_BROWSE_THUMBNAIL_DELAY_MS = 30L
        private const val USB_POST_BROWSE_THUMBNAIL_STAGGER_MS = 0L
        private const val USB_POST_BROWSE_VISIBLE_THUMBNAIL_COUNT = 12

        private const val USB_FIRST_SCREEN_THUMBNAIL_COUNT = 12

        private const val USB_EARLY_THUMBNAIL_MIN_FILES = 8
        private const val MIN_PREFETCH_COUNT = 6
        private const val MAX_PREFETCH_COUNT = 16
    }
}

private fun isPlaceholderUsbFileName(fileName: String): Boolean {
    return Regex("""object_\d+\.[A-Za-z0-9]+""").matches(fileName.trim())
}

/**
 * Resolves a RAW preview JPEG even while MTP is still returning placeholder names.
 * Exact names win; timestamp, dimensions, and nearby object handles are conservative
 * fallbacks for cameras that expose RAW/JPEG pairs as separate MTP objects.
 */
internal fun findCompanionJpegForRaw(
    rawFile: CameraFile,
    files: List<CameraFile>
): CameraFile? {
    if (rawFile.type != FileType.RAW) return null

    val rawStem = rawFile.name.substringBeforeLast('.', rawFile.name)
    val exactMatch = files.firstOrNull { candidate ->
        candidate.type == FileType.JPEG &&
            areCompatibleMediaDirectories(rawFile, candidate) &&
            candidate.name.substringBeforeLast('.', candidate.name)
                .equals(rawStem, ignoreCase = true)
    }
    if (exactMatch != null) return exactMatch

    val directoryMatches = files.asSequence()
        .filter { it.type == FileType.JPEG }
        .filter { areCompatibleMediaDirectories(rawFile, it) }
        .toList()
    if (directoryMatches.isEmpty()) return null

    val rawHandle = parseMtpObjectHandleFromPath(rawFile.path)
    val bestMatch = directoryMatches.minWithOrNull(
        compareBy<CameraFile>(
            { if (rawFile.modifiedTime > 0L && it.modifiedTime == rawFile.modifiedTime) 0 else 1 },
            {
                if (rawFile.imageWidth > 0 && rawFile.imageHeight > 0 &&
                    it.imageWidth == rawFile.imageWidth && it.imageHeight == rawFile.imageHeight
                ) 0 else 1
            },
            { handleDistance(rawHandle, parseMtpObjectHandleFromPath(it.path)) ?: Int.MAX_VALUE }
        )
    ) ?: return null

    val hasMatchingTimestamp = rawFile.modifiedTime > 0L &&
        bestMatch.modifiedTime == rawFile.modifiedTime
    val hasMatchingDimensions = rawFile.imageWidth > 0 && rawFile.imageHeight > 0 &&
        bestMatch.imageWidth == rawFile.imageWidth && bestMatch.imageHeight == rawFile.imageHeight
    val handleGap = handleDistance(rawHandle, parseMtpObjectHandleFromPath(bestMatch.path))

    return bestMatch.takeIf {
        hasMatchingTimestamp || hasMatchingDimensions || (handleGap != null && handleGap <= 8)
    }
}

private fun areCompatibleMediaDirectories(first: CameraFile, second: CameraFile): Boolean {
    val firstDirectory = logicalMediaDirectory(first)
    val secondDirectory = logicalMediaDirectory(second)
    return firstDirectory.isNullOrBlank() ||
        secondDirectory.isNullOrBlank() ||
        firstDirectory == secondDirectory
}

private fun logicalMediaDirectory(file: CameraFile): String? {
    val segments = file.path.substringBefore('?')
        .split('/')
        .filter { it.isNotBlank() }
    if (segments.size >= 3 &&
        (segments.first().equals("mtp", ignoreCase = true) ||
            segments.first().equals("ptp", ignoreCase = true))
    ) {
        return segments.drop(2).dropLast(1).joinToString("/").lowercase()
    }
    return file.directory.trim().takeIf { it.isNotBlank() }?.lowercase()
}

private fun handleDistance(first: Int?, second: Int?): Int? {
    if (first == null || second == null) return null
    return kotlin.math.abs(first - second)
}

private fun isUsbLikeThumbnailSource(filePath: String, sourceConnectionType: String): Boolean {
    if (filePath.startsWith("content://", ignoreCase = true)) return false
    return sourceConnectionType.equals("USB", ignoreCase = true) ||
        filePath.startsWith("mtp/", ignoreCase = true) ||
        filePath.startsWith("ptp/", ignoreCase = true) ||
        filePath.startsWith("usbms/", ignoreCase = true)
}

private fun parseMtpObjectHandleFromPath(path: String): Int? {
    val normalized = path.trim()
    if (!normalized.startsWith("mtp/")) return null
    val segments = normalized.split('/').filter { it.isNotBlank() }
    if (segments.size < 3) return null
    return segments.getOrNull(1)?.toIntOrNull()
}

private fun String.toViewMode(): ViewMode {
    return when (uppercase()) {
        "LIST" -> ViewMode.LIST
        "WATERFALL" -> ViewMode.WATERFALL
        else -> ViewMode.GRID
    }
}

private fun String.toFileTypeFilter(): FileType? {
    return when (uppercase()) {
        "JPEG" -> FileType.JPEG
        "RAW" -> FileType.RAW
        "VIDEO" -> FileType.VIDEO
        "OTHER" -> FileType.OTHER
        else -> null
    }
}

private fun String.toSortBy(): SortBy {
    return when (uppercase()) {
        "NAME" -> SortBy.NAME
        "SIZE" -> SortBy.SIZE
        else -> SortBy.TIME
    }
}

private fun FileType?.toStorageValue(): String {
    return when (this) {
        FileType.JPEG -> "JPEG"
        FileType.RAW -> "RAW"
        FileType.VIDEO -> "VIDEO"
        FileType.OTHER -> "OTHER"
        null -> "ALL"
    }
}
