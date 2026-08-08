package com.pixgo.app.viewmodel

import androidx.compose.runtime.Immutable
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.TransferOrchestrator
import com.pixgo.app.core.transfer.TransferPriority
import com.pixgo.app.core.transfer.TransferSourceResolver
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Immutable
data class PhotoViewerPageUiState(
    val filePath: String,
    val fileName: String,
    val fileType: FileType,
    val sourceConnectionType: String,
    val sourceCameraAddress: String,
    val modifiedTime: Long,
    val size: Long,
    val thumbnailPath: String?,
    val sourceObjectId: String = "",
    val bitmap: @JvmSuppressWildcards Bitmap? = null,
    val thumbnail: @JvmSuppressWildcards Bitmap? = null,
    val isLoading: Boolean = false,
    val isOriginalLoading: Boolean = false,
    val isOriginalLoaded: Boolean = false,
    val isRawPreview: Boolean = false,
    val starRating: Int = 0,
    val rotationDegrees: Float = 0f,
    val isFlippedHorizontal: Boolean = false,
    val isFlippedVertical: Boolean = false,
    val captureTime: Long = 0L,
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val lensModel: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val focalLength: String? = null,
    val iso: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val errorMessage: String? = null
)

@Immutable
data class PhotoViewerUiState(
    val items: List<PhotoViewerPageUiState> = emptyList(),
    val currentIndex: Int = 0,
    val isChromeVisible: Boolean = true,
    val isSessionMode: Boolean = false,
    val viewerMode: String = "CLASSIC",
    val selectedPaths: Set<String> = emptySet(),
    val isDownloadRequestInFlight: Boolean = false,
    val isShareRequestInFlight: Boolean = false,
    val isDeleteRequestInFlight: Boolean = false,
    val downloadMessage: String? = null,
    val isDownloadMessageError: Boolean = false,
    val errorMessage: String? = null
) {
    val currentItem: PhotoViewerPageUiState?
        get() = items.getOrNull(currentIndex)
}

@HiltViewModel
class PhotoViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val photoPreviewLoader: PhotoPreviewLoader,
    private val photoViewerSessionRepository: PhotoViewerSessionRepository,
    private val settingsRepository: SettingsRepository,
    private val transferOrchestrator: TransferOrchestrator,
    private val transferSourceResolver: TransferSourceResolver,
    private val appLogger: AppLogger
) : ViewModel() {

    private val routeSourceConnectionType = savedStateHandle.get<String>("sourceConnectionType").orEmpty()
    private val routeSourceCameraAddress = savedStateHandle.get<String>("sourceCameraAddress").orEmpty()
    private val routeFilePath = savedStateHandle.get<String>("fileUri").orEmpty()

    private val _currentLanguage = MutableStateFlow(AppLanguage.CHINESE)
    private val currentLanguage: AppLanguage get() = _currentLanguage.value

    private val _uiState = MutableStateFlow(PhotoViewerUiState())
    val uiState: StateFlow<PhotoViewerUiState> = _uiState.asStateFlow()

    private val previewJobs = mutableMapOf<String, Job>()
    private val thumbnailJobs = mutableMapOf<String, Job>()
    private val thumbnailLoadSemaphore = Semaphore(2)

    init {
        viewModelScope.launch {
            settingsRepository.language.collect { _currentLanguage.value = AppLanguage.fromCode(it) }
        }
        if (routeFilePath.isBlank()) {
            _uiState.value = PhotoViewerUiState(errorMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_NO_PREVIEWABLE_FILES))
        } else {
            val sessionFiles = photoViewerSessionRepository
                .getSession()
                ?.files
                .takeIf { !it.isNullOrEmpty() && it.any { file -> file.path == routeFilePath } }
                ?: listOf(createFallbackFile(routeFilePath))

            val initialIndex = sessionFiles.indexOfFirst { it.path == routeFilePath }
                .takeIf { it >= 0 }
                ?: 0

            _uiState.value = PhotoViewerUiState(
                items = sessionFiles.map(::toPageState),
                currentIndex = initialIndex,
                isSessionMode = sessionFiles.size > 1
            )

            observeRatings()
            observeViewerMode()
            onPageChanged(initialIndex)
            appLogger.info(
                "PhotoViewerViewModel",
                "Opened viewer for ${sessionFiles.size} file(s), initial index=$initialIndex"
            )
        }
    }

    fun onPageChanged(index: Int) {
        val items = _uiState.value.items
        if (index !in items.indices) return

        val item = items[index]
        if (isUsbMtpSource(item)) {
            cancelUsbBackgroundLoadsExcept(item.filePath)
        }
        _uiState.update { it.copy(currentIndex = index, errorMessage = null) }
        trimPreviewCache(index)
        ensurePreviewLoaded(index)
        if (isUsbMtpSource(item)) {
            appLogger.debug(
                "PhotoViewerViewModel",
                "USB/MTP page changed to $index; loading current preview before any prefetch"
            )
        } else {
            prefetchAround(index)
        }
    }

    fun toggleChrome() {
        _uiState.update { it.copy(isChromeVisible = !it.isChromeVisible) }
    }

    fun hideChrome() {
        _uiState.update { state ->
            if (!state.isChromeVisible) state else state.copy(isChromeVisible = false)
        }
    }

    fun showChrome() {
        _uiState.update { state ->
            if (state.isChromeVisible) state else state.copy(isChromeVisible = true)
        }
    }

    fun retryCurrent() {
        ensurePreviewLoaded(_uiState.value.currentIndex, force = true)
    }

    fun requestThumbnail(index: Int) {
        val item = _uiState.value.items.getOrNull(index) ?: return
        if (item.thumbnail != null || thumbnailJobs.containsKey(item.filePath)) return
        if (isUsbMtpSource(item) && previewJobs.isNotEmpty()) {
            appLogger.debug(
                "PhotoViewerViewModel",
                "Deferring USB/MTP thumbnail while preview load is active: ${item.fileName}"
            )
            return
        }

        thumbnailJobs[item.filePath] = viewModelScope.launch {
            try {
                val thumbnail = thumbnailLoadSemaphore.withPermit {
                    photoPreviewLoader.loadThumbnail(
                        filePath = item.thumbnailPath ?: item.filePath,
                        sourceConnectionType = item.sourceConnectionType,
                        sourceCameraAddress = item.sourceCameraAddress
                    )
                }
                updateItem(index) { current ->
                    current.copy(thumbnail = thumbnail ?: current.thumbnail)
                }
            } finally {
                thumbnailJobs.remove(item.filePath)
            }
        }
    }

    fun rotateCurrent() {
        rotateAt(_uiState.value.currentIndex)
    }

    fun setCurrentRating(rating: Int) {
        val currentItem = _uiState.value.currentItem ?: return
        viewModelScope.launch {
            settingsRepository.setImageRating(currentItem.filePath, rating)
        }
    }

    fun downloadCurrentToPhone() {
        val currentItem = _uiState.value.currentItem ?: return
        if (_uiState.value.isDownloadRequestInFlight) return

        val file = toCameraFile(currentItem)
        _uiState.update {
            it.copy(
                isDownloadRequestInFlight = true,
                downloadMessage = null,
                isDownloadMessageError = false
            )
        }

        viewModelScope.launch {
            val result = transferOrchestrator.enqueueTransfer(
                files = listOf(file),
                priority = TransferPriority.HIGH
            )
            val message = if (result.success) AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_DOWNLOAD_STARTED)
            else result.message ?: AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_DOWNLOAD_CANNOT_START)

            _uiState.update {
                it.copy(
                    isDownloadRequestInFlight = false,
                    downloadMessage = message,
                    isDownloadMessageError = !result.success
                )
            }

            delay(3_500L)
            _uiState.update { state ->
                if (state.downloadMessage == message) {
                    state.copy(downloadMessage = null, isDownloadMessageError = false)
                } else {
                    state
                }
            }
        }
    }

    fun loadCurrentOriginal() {
        val currentItem = _uiState.value.currentItem ?: return
        if (currentItem.isOriginalLoaded || currentItem.isOriginalLoading) return
        ensurePreviewLoaded(_uiState.value.currentIndex, force = true, fullResolution = true)
    }

    fun shareCurrentOriginal(context: Context) {
        val currentItem = _uiState.value.currentItem ?: return
        if (_uiState.value.isShareRequestInFlight) return

        _uiState.update {
            it.copy(
                isShareRequestInFlight = true,
                downloadMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_PREPARING_SHARE),
                isDownloadMessageError = false
            )
        }

        viewModelScope.launch {
            val shareFile = copyCurrentOriginalToShareCache(context, currentItem)
            if (shareFile == null) {
                _uiState.update { it.copy(isShareRequestInFlight = false) }
                showTransientMessage(AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_CANNOT_PREPARE_SHARE), isError = true)
                return@launch
            }

            val shareStarted = runCatching {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeTypeForFile(shareFile.name)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_SHARE_ORIGINAL)).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }.isSuccess

            _uiState.update { it.copy(isShareRequestInFlight = false) }
            showTransientMessage(
                message = if (shareStarted) AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_SHARE_SHEET_OPENED) else AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_SHARE_SHEET_UNAVAILABLE),
                isError = !shareStarted
            )
        }
    }

    fun rotateCurrentLeft() {
        updateItem(_uiState.value.currentIndex) { current ->
            current.copy(rotationDegrees = (current.rotationDegrees - 90f + 360f) % 360f)
        }
    }

    fun rotateCurrentRight() {
        updateItem(_uiState.value.currentIndex) { current ->
            current.copy(rotationDegrees = (current.rotationDegrees + 90f) % 360f)
        }
    }

    fun flipCurrentHorizontal() {
        updateItem(_uiState.value.currentIndex) { current ->
            current.copy(isFlippedHorizontal = !current.isFlippedHorizontal)
        }
    }

    fun flipCurrentVertical() {
        updateItem(_uiState.value.currentIndex) { current ->
            current.copy(isFlippedVertical = !current.isFlippedVertical)
        }
    }

    fun toggleSelectionForCurrent() {
        toggleSelectionAt(_uiState.value.currentIndex)
    }

    fun toggleSelectionForPage(index: Int) {
        toggleSelectionAt(index)
    }

    fun setSelectionForPath(path: String, selected: Boolean) {
        if (path.isBlank()) return
        _uiState.update { state ->
            val updated = state.selectedPaths.toMutableSet()
            if (selected) {
                updated += path
            } else {
                updated -= path
            }
            state.copy(selectedPaths = updated)
        }
    }

    fun invertSelection() {
        _uiState.update { state ->
            val allPaths = state.items.map { it.filePath }.toSet()
            state.copy(selectedPaths = allPaths - state.selectedPaths)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun deleteCurrentOrSelected() {
        val state = _uiState.value
        val itemsToDelete = if (state.selectedPaths.isNotEmpty()) {
            state.items.filter { it.filePath in state.selectedPaths }
        } else {
            listOfNotNull(state.currentItem)
        }
        if (itemsToDelete.isEmpty() || state.isDeleteRequestInFlight) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDeleteRequestInFlight = true,
                    downloadMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_DELETING_IMAGES),
                    isDownloadMessageError = false
                )
            }

            val deletedPaths = itemsToDelete.filter { item ->
                val remoteDeleteResult = transferSourceResolver.deleteSource(toCameraFile(item))
                remoteDeleteResult ?: runCatching { File(item.filePath).delete() }.getOrDefault(false)
            }.map { it.filePath }.toSet()

            if (deletedPaths.isEmpty()) {
                _uiState.update { current ->
                    current.copy(
                        isDeleteRequestInFlight = false,
                        downloadMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_CANNOT_DELETE),
                        isDownloadMessageError = true,
                        errorMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_UNABLE_TO_DELETE)
                    )
                }
                delay(3_500L)
                _uiState.update { current ->
                    if (current.isDownloadMessageError) {
                        current.copy(downloadMessage = null, isDownloadMessageError = false)
                    } else {
                        current
                    }
                }
                return@launch
            }

            deletedPaths.forEach { path ->
                settingsRepository.setImageRating(path, 0)
            }

            _uiState.update { current ->
                val remainingItems = current.items.filterNot { it.filePath in deletedPaths }
                val nextIndex = current.currentIndex.coerceAtMost((remainingItems.lastIndex).coerceAtLeast(0))
                current.copy(
                    items = remainingItems,
                    currentIndex = nextIndex,
                    selectedPaths = current.selectedPaths - deletedPaths,
                    isSessionMode = remainingItems.size > 1,
                    isDeleteRequestInFlight = false,
                    downloadMessage = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_IMAGES_DELETED),
                    isDownloadMessageError = false,
                    errorMessage = null
                )
            }

            photoViewerSessionRepository.updateSession(_uiState.value.items.map(::toCameraFile))

            val nextIndex = _uiState.value.currentIndex
            if (_uiState.value.items.indices.contains(nextIndex)) {
                onPageChanged(nextIndex)
            }
            delay(3_500L)
            _uiState.update { current ->
                if (current.downloadMessage == AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_IMAGES_DELETED)) {
                    current.copy(downloadMessage = null)
                } else {
                    current
                }
            }
        }
    }

    private fun prefetchAround(index: Int) {
        listOf(index - 1, index + 1).forEach { neighbor ->
            ensurePreviewLoaded(neighbor)
        }
        for (thumbnailIndex in (index - 4)..(index + 4)) {
            requestThumbnail(thumbnailIndex)
        }
    }

    private fun ensurePreviewLoaded(index: Int, force: Boolean = false, fullResolution: Boolean = false) {
        val item = _uiState.value.items.getOrNull(index) ?: return
        if (!force && (item.bitmap != null || item.isLoading || item.isOriginalLoading || previewJobs.containsKey(item.filePath))) {
            return
        }

        previewJobs[item.filePath]?.cancel()
        appLogger.debug(
            "PhotoViewerViewModel",
            "Starting preview load index=$index file=${item.fileName} source=${item.sourceConnectionType} path=${item.filePath}"
        )
        updateItem(index) { current ->
            current.copy(
                isLoading = !fullResolution,
                isOriginalLoading = fullResolution,
                errorMessage = null
            )
        }

        previewJobs[item.filePath] = viewModelScope.launch {
            try {
                val resolvedDisplayName = resolveDisplayNameForItem(item)
                val previewPath = if (fullResolution) {
                    item.filePath
                } else {
                    item.thumbnailPath
                        ?.takeIf { it.isNotBlank() }
                        ?: item.filePath
                }
                val result = photoPreviewLoader.loadPreview(
                    filePath = previewPath,
                    sourceConnectionType = item.sourceConnectionType,
                    sourceCameraAddress = item.sourceCameraAddress,
                    fullResolution = fullResolution
                )
                updateItem(index) { current ->
                    val nextBitmap = result.bitmap ?: current.bitmap
                    val previewFailed = result.bitmap == null
                    val resolvedFileSize = if (!fullResolution && item.fileType == FileType.RAW) {
                        current.size
                    } else {
                        result.fileSize.takeIf { it > 0L } ?: current.size
                    }
                    current.copy(
                        fileName = resolvedDisplayName ?: current.fileName.ifBlank { result.fileName },
                        bitmap = nextBitmap,
                        isLoading = false,
                        isOriginalLoading = false,
                        isOriginalLoaded = current.isOriginalLoaded || (fullResolution && !previewFailed),
                        isRawPreview = item.fileType == FileType.RAW || result.isRawPreview,
                        captureTime = result.metadata?.captureTime ?: current.captureTime,
                        cameraMake = result.metadata?.cameraMake ?: current.cameraMake,
                        cameraModel = result.metadata?.cameraModel ?: current.cameraModel,
                        lensModel = result.metadata?.lensModel ?: current.lensModel,
                        aperture = result.metadata?.aperture ?: current.aperture,
                        shutterSpeed = result.metadata?.shutterSpeed ?: current.shutterSpeed,
                        focalLength = result.metadata?.focalLength ?: current.focalLength,
                        iso = result.metadata?.iso ?: current.iso,
                        size = resolvedFileSize,
                        width = result.metadata?.width ?: nextBitmap?.width ?: current.width,
                        height = result.metadata?.height ?: nextBitmap?.height ?: current.height,
                        errorMessage = result.errorMessage
                    )
                }
                appLogger.debug(
                    "PhotoViewerViewModel",
                    "Finished preview load index=$index file=${item.fileName} hasBitmap=${result.bitmap != null}"
                )
            } catch (e: OutOfMemoryError) {
                val message = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_VIEWER_OOM_PREVIEW)
                updateItem(index) { current ->
                    current.copy(
                        isLoading = false,
                        isOriginalLoading = false,
                        errorMessage = message
                    )
                }
                _uiState.update { state -> state.copy(errorMessage = message) }
                appLogger.error("PhotoViewerViewModel", "OOM loading preview: ${item.fileName}")
            } catch (error: Exception) {

                val message = AppStrings.resolve(currentLanguage, AppStringKey.PHOTO_PREVIEW_LOAD_FAILED_GENERIC)
                updateItem(index) { current ->
                    current.copy(
                        isLoading = false,
                        isOriginalLoading = false,
                        errorMessage = message
                    )
                }
                _uiState.update { state -> state.copy(errorMessage = message) }
                appLogger.error("PhotoViewerViewModel", "Failed to load preview: ${error.message}")
            } finally {
                previewJobs.remove(item.filePath)
            }
        }
    }

    private fun trimPreviewCache(centerIndex: Int) {
        _uiState.update { state ->
            val updatedItems = state.items.mapIndexed { index, item ->
                if (index in (centerIndex - 1)..(centerIndex + 1)) {
                    item
                } else {
                    item.copy(
                        bitmap = null,
                        isLoading = false,
                        isOriginalLoading = false,
                        isOriginalLoaded = false
                    )
                }
            }
            state.copy(items = updatedItems)
        }
    }

    private fun cancelUsbBackgroundLoadsExcept(currentPath: String) {
        thumbnailJobs.values.forEach(Job::cancel)
        thumbnailJobs.clear()

        val stalePreviewPaths = previewJobs.keys.filterNot { it == currentPath }
        stalePreviewPaths.forEach { path ->
            previewJobs.remove(path)?.cancel()
        }
    }

    private fun observeRatings() {
        viewModelScope.launch {
            settingsRepository.imageRatings.collectLatest { ratings ->
                _uiState.update { state ->
                    state.copy(
                        items = state.items.map { item ->
                            item.copy(starRating = ratings[item.filePath] ?: 0)
                        }
                    )
                }
            }
        }
    }

    private fun observeViewerMode() {
        viewModelScope.launch {
            settingsRepository.photoViewerMode.collectLatest { mode ->
                val normalized = normalizeViewerMode(mode)
                _uiState.update { state ->
                    state.copy(
                        viewerMode = normalized,
                        isChromeVisible = if (normalized == "STACK") false else state.isChromeVisible
                    )
                }
            }
        }
    }

    private fun rotateAt(index: Int) {
        updateItem(index) { current ->
            current.copy(rotationDegrees = (current.rotationDegrees + 90f) % 360f)
        }
    }

    private fun toggleSelectionAt(index: Int) {
        val item = _uiState.value.items.getOrNull(index) ?: return
        _uiState.update { state ->
            val updated = state.selectedPaths.toMutableSet()
            if (item.filePath in updated) {
                updated -= item.filePath
            } else {
                updated += item.filePath
            }
            state.copy(selectedPaths = updated)
        }
    }

    private fun updateItem(
        index: Int,
        transform: (PhotoViewerPageUiState) -> PhotoViewerPageUiState
    ) {
        _uiState.update { state ->
            if (index !in state.items.indices) {
                state
            } else {
                val updatedItems = state.items.toMutableList()
                updatedItems[index] = transform(updatedItems[index])
                state.copy(items = updatedItems)
            }
        }
    }

    private suspend fun resolveDisplayNameForItem(item: PhotoViewerPageUiState): String? {
        val resolvedName = transferSourceResolver.resolvePreferredDisplayName(toCameraFile(item))
            ?.takeIf { it.isNotBlank() }
            ?: return null
        if (resolvedName != item.fileName) {
            val itemIndex = _uiState.value.items.indexOfFirst { it.filePath == item.filePath }
            if (itemIndex >= 0) {
                updateItem(itemIndex) { current ->
                    current.copy(
                        fileName = resolvedName,
                        fileType = FileManager.determineFileType(resolvedName)
                    )
                }
            }
        }
        return resolvedName
    }

    private suspend fun copyCurrentOriginalToShareCache(
        context: Context,
        item: PhotoViewerPageUiState
    ): File? {
        val resolvedName = resolveDisplayNameForItem(item) ?: item.fileName
        val shareDirectory = File(context.cacheDir, "shared-originals")
        val shareFile = File(shareDirectory, sanitizeShareFileName(resolvedName))
        return withContext(Dispatchers.IO) {
            runCatching {
                if (!shareDirectory.exists()) {
                    shareDirectory.mkdirs()
                }
                shareFile.delete()

                val localSource = File(item.filePath)
                val copied = if (localSource.exists()) {
                    FileInputStream(localSource).use { input ->
                        FileOutputStream(shareFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                        }
                    }
                    true
                } else {
                    transferSourceResolver.copySourceToDestination(
                        sourcePath = item.filePath,
                        sourceConnectionType = item.sourceConnectionType,
                        sourceCameraAddress = item.sourceCameraAddress,
                        destinationPath = shareFile.absolutePath,
                        expectedSize = item.size
                    ) == true
                }

                if (copied && shareFile.exists() && shareFile.length() > 0L) shareFile else null
            }.onFailure { error ->
                appLogger.error("PhotoViewerViewModel", "Failed to prepare share file: ${error.message}")
            }.getOrNull()
        }
    }

    private fun showTransientMessage(message: String, isError: Boolean) {
        _uiState.update {
            it.copy(
                downloadMessage = message,
                isDownloadMessageError = isError
            )
        }
        viewModelScope.launch {
            delay(3_500L)
            _uiState.update { state ->
                if (state.downloadMessage == message) {
                    state.copy(downloadMessage = null, isDownloadMessageError = false)
                } else {
                    state
                }
            }
        }
    }

    private fun sanitizeShareFileName(name: String): String {
        val sanitized = name.trim()
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .trim('_', '.', ' ')
        return sanitized.ifBlank { "PixGo_original_${System.currentTimeMillis()}.jpg" }
    }

    private fun mimeTypeForFile(name: String): String {
        return FileSaveHelper.resolveMimeType(name)
    }

    private fun toPageState(file: CameraFile): PhotoViewerPageUiState {
        return PhotoViewerPageUiState(
            filePath = file.path,
            fileName = file.name.ifBlank { file.path.substringAfterLast('/').substringBefore('?') },
            fileType = file.type,
            sourceConnectionType = file.sourceConnectionType.ifBlank { routeSourceConnectionType },
            sourceCameraAddress = file.sourceCameraAddress.ifBlank { routeSourceCameraAddress },
            modifiedTime = file.modifiedTime,
            size = file.size,
            thumbnailPath = file.thumbnailUri,
            sourceObjectId = file.sourceObjectId,
            captureTime = file.modifiedTime
        )
    }

    private fun createFallbackFile(filePath: String): CameraFile {
        val fileName = filePath.substringAfterLast('/').substringBefore('?').ifBlank { "preview-file" }
        return CameraFile(
            name = fileName,
            path = filePath,
            size = 0L,
            type = FileManager.determineFileType(fileName),
            modifiedTime = 0L,
            thumbnailUri = filePath,
            sourceConnectionType = routeSourceConnectionType,
            sourceCameraAddress = routeSourceCameraAddress
        )
    }

    private fun toCameraFile(item: PhotoViewerPageUiState): CameraFile {
        return CameraFile(
            name = item.fileName,
            path = item.filePath,
            size = item.size,
            type = item.fileType,
            modifiedTime = item.modifiedTime,
            thumbnailUri = item.thumbnailPath,
            sourceConnectionType = item.sourceConnectionType,
            sourceCameraAddress = item.sourceCameraAddress,
            sourceObjectId = item.sourceObjectId
        )
    }

    private fun isUsbMtpSource(item: PhotoViewerPageUiState): Boolean {
        return item.filePath.startsWith("mtp/", ignoreCase = true) ||
            item.filePath.startsWith("ptp/", ignoreCase = true) ||
            item.filePath.startsWith("usbms/", ignoreCase = true) ||
            item.sourceConnectionType.equals("USB", ignoreCase = true)
    }

    override fun onCleared() {
        previewJobs.values.forEach(Job::cancel)
        thumbnailJobs.values.forEach(Job::cancel)
        super.onCleared()
    }
}

private fun normalizeViewerMode(value: String): String {
    return when (value.trim().uppercase()) {
        "STACK" -> "STACK"
        else -> "CLASSIC"
    }
}
