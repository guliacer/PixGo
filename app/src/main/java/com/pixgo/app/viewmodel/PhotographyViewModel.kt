package com.pixgo.app.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.BuildConfig
import com.pixgo.app.core.gallery.GalleryAlbum
import com.pixgo.app.core.gallery.GalleryApi
import com.pixgo.app.core.gallery.GalleryApiException
import com.pixgo.app.core.gallery.GalleryAuthException
import com.pixgo.app.core.gallery.GalleryCloudSyncRepository
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionState

import com.pixgo.app.core.gallery.GalleryIdentityProfile
import com.pixgo.app.core.gallery.GalleryNetworkMonitor
import com.pixgo.app.core.gallery.GalleryNetworkState
import com.pixgo.app.core.gallery.GalleryOidcManager
import com.pixgo.app.core.gallery.GalleryProject
import com.pixgo.app.core.gallery.GallerySyncSettingsRepository
import com.pixgo.app.core.gallery.GalleryTarget
import com.pixgo.app.core.gallery.GalleryUploadMode
import com.pixgo.app.core.transfer.FtpSessionManager
import com.pixgo.app.data.GalleryUploadTaskRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

 data class PhotographyUiState(
    val isBusy: Boolean = false,
    val isSignedIn: Boolean = false,
    val profile: GalleryIdentityProfile? = null,
    val projects: List<GalleryProject> = emptyList(),
    val albums: List<GalleryAlbum> = emptyList(),
    val selectedProjectId: String? = null,
    val selectedTarget: GalleryTarget? = null,
    val uploadTasks: List<GalleryUploadTaskRecord> = emptyList(),
    val uploadMode: GalleryUploadMode = GalleryUploadMode.MANUAL,
    val allowMobileUploads: Boolean = false,
    val rawUploadEnabled: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val ftpServerStarted: Boolean = false,
    val ftpReceivedFileCount: Int = 0,
    val networkState: GalleryNetworkState = GalleryNetworkState(),
    val apiConfigured: Boolean = BuildConfig.GALLERY_API_BASE_URL.isNotBlank(),
    val oidcConfigured: Boolean = BuildConfig.GALLERY_OIDC_CLIENT_ID.trim().isNotBlank() && BuildConfig.GALLERY_OIDC_REDIRECT_URI.trim().isNotBlank(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class PhotographyViewModel @Inject constructor(
    private val oidcManager: GalleryOidcManager,
    private val api: GalleryApi,
    private val settings: GallerySyncSettingsRepository,
    private val cloudSyncRepository: GalleryCloudSyncRepository,
    private val connectionManager: ConnectionManager,
    private val ftpSessionManager: FtpSessionManager,
    private val networkMonitor: GalleryNetworkMonitor
) : ViewModel() {
    private val _state = MutableStateFlow(PhotographyUiState())
    val state: StateFlow<PhotographyUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val liveState = combine(
                settings.hasSavedSession,
                settings.selectedTarget,
                settings.uploadMode,
                settings.allowMobileUploads,
                settings.rawUploadEnabled
            ) { signedIn, target, mode, allowMobile, allowRaw ->
                listOf(signedIn, target, mode, allowMobile, allowRaw)
            }
            combine(
                liveState,
                cloudSyncRepository.tasks,
                connectionManager.connectionState,
                ftpSessionManager.uiState,
                networkMonitor.state
            ) { values, tasks, connection, ftp, network ->
                _state.value = _state.value.copy(
                    isSignedIn = values[0] as Boolean,
                    selectedTarget = values[1] as GalleryTarget?,
                    uploadMode = values[2] as GalleryUploadMode,
                    allowMobileUploads = values[3] as Boolean,
                    rawUploadEnabled = values[4] as Boolean,
                    uploadTasks = tasks,
                    connectionState = connection,
                    ftpServerStarted = ftp.isServerStarted,
                    ftpReceivedFileCount = ftp.receivedFiles.size,
                    networkState = network
                )
            }.collect {}
        }
        refreshAccount()
    }

    suspend fun createAuthorizationIntent(): Intent {
        _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = "Connecting to Guli Identity…")
        return try {
            oidcManager.createAuthorizationIntent()
        } catch (error: Exception) {
            _state.value = _state.value.copy(isBusy = false, statusMessage = null, errorMessage = error.message ?: "OIDC setup failed")
            throw error
        }
    }

    fun completeAuthorization(resultIntent: Intent?) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = "Completing secure sign-in…")
            try {
                val profile = oidcManager.completeAuthorization(resultIntent)
                _state.value = _state.value.copy(profile = profile, isSignedIn = true, statusMessage = "Signed in as ${profile.displayName.ifBlank { profile.email }}")
                runCatching {
                    val clientDeviceId = settings.getOrCreateClientDeviceId()
                    val galleryDeviceId = api.registerNativeDevice(clientDeviceId)
                    settings.saveRegisteredDeviceId(galleryDeviceId)
                }.onFailure { error ->
                    _state.value = _state.value.copy(statusMessage = "Identity sign-in succeeded; Gallery API connection needs configuration", errorMessage = safeMessage(error))
                }
                refreshProjectsInternal()
            } catch (error: Exception) {
                _state.value = _state.value.copy(errorMessage = safeMessage(error), statusMessage = null)
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }
    fun refreshAccount() {
        viewModelScope.launch {
            if (!settings.hasSavedSession.first()) return@launch
            _state.value = _state.value.copy(isBusy = true)
            try {
                val profile = oidcManager.restoreProfile()
                _state.value = _state.value.copy(profile = profile, isSignedIn = true, errorMessage = null)
                refreshProjectsInternal()
            } catch (error: Exception) {
                _state.value = _state.value.copy(isSignedIn = false, profile = null, errorMessage = safeMessage(error))
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    fun refreshProjects() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isBusy = true, errorMessage = null)
            try {
                refreshProjectsInternal()
                _state.value = _state.value.copy(statusMessage = "Gallery projects refreshed")
            } catch (error: Exception) {
                _state.value = _state.value.copy(errorMessage = safeMessage(error))
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    fun selectProject(project: GalleryProject) {
        viewModelScope.launch {
            _state.value = _state.value.copy(selectedProjectId = project.id, albums = emptyList(), errorMessage = null)
            try {
                val albums = api.listAlbums(project.id).filter { it.status == "active" }
                _state.value = _state.value.copy(albums = albums)
            } catch (error: Exception) {
                _state.value = _state.value.copy(errorMessage = safeMessage(error))
            }
        }
    }

    fun selectAlbum(project: GalleryProject, album: GalleryAlbum) {
        viewModelScope.launch {
            val accountSubjectHash = settings.currentAccountSubjectHash()
            if (accountSubjectHash.isNullOrBlank()) {
                _state.value = _state.value.copy(errorMessage = "Reconnect the Gallery account before selecting an upload target")
                return@launch
            }
            val target = GalleryTarget(project.id, project.name, album.id, album.name, accountSubjectHash)
            settings.setSelectedTarget(target)
            cloudSyncRepository.assignWaitingTasks(target)
            _state.value = _state.value.copy(statusMessage = "Default target set: ${project.name} / ${album.name}")
        }
    }

    fun setUploadMode(mode: GalleryUploadMode) {
        viewModelScope.launch {
            settings.setUploadMode(mode)
            if (mode != GalleryUploadMode.MANUAL) cloudSyncRepository.schedulePending()
        }
    }

    fun setAllowMobileUploads(enabled: Boolean) {
        viewModelScope.launch {
            settings.setAllowMobileUploads(enabled)
            if (_state.value.uploadMode != GalleryUploadMode.MANUAL) cloudSyncRepository.schedulePending()
        }
    }

    fun setRawUploadEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setRawUploadEnabled(enabled) }
    }

    fun retry(task: GalleryUploadTaskRecord) {
        viewModelScope.launch { cloudSyncRepository.retry(task.localImportId) }
    }

    fun retryAll() {
        viewModelScope.launch { cloudSyncRepository.retryFailed() }
    }

    fun pause(task: GalleryUploadTaskRecord) {
        viewModelScope.launch { cloudSyncRepository.pause(task.localImportId) }
    }

    fun resume(task: GalleryUploadTaskRecord) {
        viewModelScope.launch { cloudSyncRepository.retry(task.localImportId) }
    }

    fun cancel(task: GalleryUploadTaskRecord) {
        viewModelScope.launch { cloudSyncRepository.cancel(task.localImportId) }
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { cloudSyncRepository.pauseAllForLogout() }
            settings.clearSelectedTarget()
            oidcManager.logout()
            _state.value = _state.value.copy(isSignedIn = false, profile = null, projects = emptyList(), albums = emptyList(), selectedProjectId = null, selectedTarget = null, statusMessage = "Gallery account disconnected")
        }
    }

    private suspend fun refreshProjectsInternal() {
        if (!_state.value.apiConfigured) return
        val projects = api.listProjects().filter { it.status == "active" }
        _state.value = _state.value.copy(projects = projects, errorMessage = null)
    }

    private fun safeMessage(error: Throwable): String = when (error) {
        is GalleryApiException -> "${error.errorCode}: ${error.userMessage}"
        is GalleryAuthException -> error.message ?: "Reconnect the Gallery account"
        else -> error.message?.take(240) ?: "Gallery request failed"
    }

}
