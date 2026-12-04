package com.pixgo.app.viewmodel

import android.graphics.Bitmap
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.asset.AssetLibraryRepository
import com.pixgo.app.core.asset.AssetSummary
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.PhotoPreviewLoader
import com.pixgo.app.core.file.PhotoViewerSessionRepository
import com.pixgo.app.data.PhotographyProjectRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private const val FILTER_ALL = "ALL"
private const val FILTER_IMAGE = "IMAGE"
private const val FILTER_RAW = "RAW"
private const val FILTER_VIDEO = "VIDEO"
private const val UNASSIGNED_PROJECT = "__unassigned__"

enum class AssetViewMode { GRID, LIST }

enum class AssetLibraryStatus { PROJECT_READY, PROJECT_NAME_REQUIRED, PROJECT_ASSIGNED, PROJECT_UNASSIGNED, INDEX_FAILED, INDEX_PARTIAL }

data class AssetLibraryUiState(
    val assets: List<AssetSummary> = emptyList(),
    val projects: List<PhotographyProjectRecord> = emptyList(),
    val query: String = "",
    val mediaFilter: String = FILTER_ALL,
    val favoritesOnly: Boolean = false,
    val selectedProjectId: String? = null,
    val viewMode: AssetViewMode = AssetViewMode.GRID,
    val gridColumns: Int = 2,
    val selectedAsset: AssetSummary? = null,
    val isIndexing: Boolean = false,
    val indexedCount: Int = 0,
    val hasMoreToIndex: Boolean = false,
    val statusMessage: AssetLibraryStatus? = null
)

@HiltViewModel
class AssetLibraryViewModel @Inject constructor(
    private val repository: AssetLibraryRepository,
    private val photoPreviewLoader: PhotoPreviewLoader,
    private val photoViewerSessionRepository: PhotoViewerSessionRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val _state = MutableStateFlow(AssetLibraryUiState(
        viewMode = AssetViewMode.entries.firstOrNull { it.name == savedStateHandle.get<String>("asset_view_mode") }
            ?: AssetViewMode.GRID,
        gridColumns = (savedStateHandle.get<Int>("asset_grid_columns") ?: 2).coerceIn(2, 6)
    ))
    val state: StateFlow<AssetLibraryUiState> = _state.asStateFlow()

    private var allAssets: List<AssetSummary> = emptyList()
    private var allProjects: List<PhotographyProjectRecord> = emptyList()
    private val thumbnailSemaphore = Semaphore(4)

    init {
        viewModelScope.launch {
            repository.assets.collect { assets ->
                allAssets = assets
                rebuildState()
            }
        }
        viewModelScope.launch {
            repository.projects.collect { projects ->
                allProjects = projects
                rebuildState()
            }
        }
        indexSavedFiles()
    }

    fun setQuery(value: String) {
        _state.value = _state.value.copy(query = value)
        rebuildState()
    }

    fun setMediaFilter(value: String) {
        _state.value = _state.value.copy(mediaFilter = value)
        rebuildState()
    }

    fun setFavoritesOnly(value: Boolean) {
        _state.value = _state.value.copy(favoritesOnly = value)
        rebuildState()
    }

    fun setProjectFilter(projectId: String?) {
        _state.value = _state.value.copy(selectedProjectId = projectId)
        rebuildState()
    }

    fun setViewMode(mode: AssetViewMode) {
        savedStateHandle["asset_view_mode"] = mode.name
        _state.value = _state.value.copy(viewMode = mode)
    }

    fun setGridColumns(columns: Int) {
        val count = columns.coerceIn(2, 6)
        savedStateHandle["asset_grid_columns"] = count
        savedStateHandle["asset_view_mode"] = AssetViewMode.GRID.name
        _state.value = _state.value.copy(gridColumns = count, viewMode = AssetViewMode.GRID)
    }

    fun openAsset(asset: AssetSummary) {
        _state.value = _state.value.copy(
            selectedAsset = allAssets.firstOrNull { it.asset.assetId == asset.asset.assetId } ?: asset
        )
    }

    fun prepareOriginalPreview(asset: AssetSummary) {
        val file = asset.primaryFile ?: return
        photoViewerSessionRepository.updateSession(
            listOf(
                CameraFile(
                    name = asset.asset.displayName,
                    path = file.filePath,
                    size = file.byteSize,
                    type = FileManager.determineFileType(asset.asset.displayName),
                    modifiedTime = asset.asset.captureTime ?: 0L,
                    contentHash = file.contentHash
                )
            )
        )
    }

    // 位图仅由可见卡片及 PhotoPreviewLoader 的有界缓存持有，离屏卡片会释放引用。
    suspend fun loadThumbnail(asset: AssetSummary): Bitmap? {
        val path = asset.primaryFile?.filePath ?: return null
        val version = asset.primaryFile?.let { "${it.contentHash}|${it.byteSize}" }.orEmpty()
        return thumbnailSemaphore.withPermit {
            try {
                withContext(Dispatchers.IO) {
                    photoPreviewLoader.loadThumbnail(path, minEdgePx = 960, sourceVersionKey = version)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Bounded, orientation-aware preview; the grid thumbnail is not used for inspection. */
    suspend fun loadPreview(asset: AssetSummary): com.pixgo.app.core.file.PhotoPreviewResult? {
        val path = asset.primaryFile?.filePath ?: return null
        return photoPreviewLoader.loadPreview(path)
    }

    fun indexSavedFiles() {
        if (_state.value.isIndexing) return
        val restart = !_state.value.hasMoreToIndex
        _state.value = _state.value.copy(isIndexing = true, statusMessage = null)
        viewModelScope.launch {
            try {
                val result = repository.indexExistingSaveDirectory(restart)
                _state.value = _state.value.copy(
                    indexedCount = (if (restart) 0 else _state.value.indexedCount) + result.indexedCount,
                    hasMoreToIndex = result.hasMore,
                    statusMessage = if (result.failureCount > 0) AssetLibraryStatus.INDEX_PARTIAL else null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(statusMessage = AssetLibraryStatus.INDEX_FAILED)
            } finally {
                _state.value = _state.value.copy(isIndexing = false)
            }
        }
    }

    fun closeAsset() {
        _state.value = _state.value.copy(selectedAsset = null)
    }

    fun toggleFavorite(asset: AssetSummary) {
        viewModelScope.launch {
            repository.setFavorite(asset.asset.assetId, !asset.asset.isFavorite)
        }
    }

    fun createProject(name: String) {
        viewModelScope.launch {
            val project = repository.createProject(name)
            _state.value = _state.value.copy(
                statusMessage = if (project == null) AssetLibraryStatus.PROJECT_NAME_REQUIRED else AssetLibraryStatus.PROJECT_READY
            )
        }
    }

    fun assignProject(asset: AssetSummary, projectId: String?) {
        viewModelScope.launch {
            repository.setProject(asset.asset.assetId, projectId)
            _state.value = _state.value.copy(
                statusMessage = if (projectId == null) AssetLibraryStatus.PROJECT_UNASSIGNED else AssetLibraryStatus.PROJECT_ASSIGNED
            )
        }
    }

    private fun rebuildState() {
        val current = _state.value
        val normalizedQuery = current.query.trim().lowercase()
        val filtered = allAssets.filter { summary ->
            val asset = summary.asset
            val matchesQuery = normalizedQuery.isBlank() ||
                asset.displayName.lowercase().contains(normalizedQuery) ||
                asset.mimeType.lowercase().contains(normalizedQuery)
            val matchesType = current.mediaFilter == FILTER_ALL || asset.mediaType == current.mediaFilter
            val matchesFavorite = !current.favoritesOnly || asset.isFavorite
            val matchesProject = when (current.selectedProjectId) {
                null -> true
                UNASSIGNED_PROJECT -> summary.projectIds.isEmpty()
                else -> current.selectedProjectId in summary.projectIds
            }
            matchesQuery && matchesType && matchesFavorite && matchesProject
        }
        val selectedId = current.selectedAsset?.asset?.assetId
        val selectedAsset = filtered.firstOrNull { it.asset.assetId == selectedId }
            ?: allAssets.firstOrNull { it.asset.assetId == selectedId }
        _state.value = current.copy(
            assets = filtered,
            projects = allProjects,
            selectedAsset = selectedAsset
        )
    }
}
