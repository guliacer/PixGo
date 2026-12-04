package com.pixgo.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.connection.CameraInfo
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.defaultUsbCameraName
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger
) : ViewModel() {

    private val _currentLanguage = MutableStateFlow(AppLanguage.CHINESE)
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()
    private val language: AppLanguage get() = _currentLanguage.value

    private val _cameras = MutableStateFlow<List<CameraInfo>>(emptyList())
    val cameras: StateFlow<List<CameraInfo>> = _cameras.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _dismissedConnectionErrorMessage = MutableStateFlow<String?>(null)
    val dismissedConnectionErrorMessage: StateFlow<String?> =
        _dismissedConnectionErrorMessage.asStateFlow()

    private var usbConnectJob: Job? = null
    private var timeoutJob: Job? = null

    init {
        appLogger.info("HomeViewModel", "Initializing HomeViewModel")
        viewModelScope.launch {
            settingsRepository.language.collect { _currentLanguage.value = AppLanguage.fromCode(it) }
        }
        viewModelScope.launch {
            connectionManager.connectionState.collect { state ->
                _connectionState.value = state
                appLogger.info("HomeViewModel", "Connection state changed: ${state::class.simpleName}")
                timeoutJob?.cancel()
                timeoutJob = null
                if (state is ConnectionState.Connecting) {
                    val timeoutMs = 15_000L
                    timeoutJob = viewModelScope.launch {
                        delay(timeoutMs)
                        if (_connectionState.value is ConnectionState.Connecting) {
                            onConnectionTimeout()
                        }
                    }
                }
            }
        }
    }

    fun discoverCameras() {
        appLogger.info("HomeViewModel", "Starting camera discovery")
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val discoveredCameras = connectionManager.discoverCameras()
                _cameras.value = discoveredCameras
                appLogger.info(
                    "HomeViewModel",
                    "Camera discovery completed: ${discoveredCameras.size} cameras found"
                )
            } catch (e: Exception) {
                appLogger.error("HomeViewModel", "discoverCameras failed: ${e.message}")
                _cameras.value = emptyList()
                _connectionState.value = ConnectionState.Error(
                    message = AppStrings.resolve(
                        language,
                        AppStringKey.HOME_CAMERA_SCAN_FAILED
                    ),
                    troubleshootResult = null
                )
            }
            _isScanning.value = false
            appLogger.info("HomeViewModel", "Camera discovery stopped")
        }
    }

    fun connectCamera(camera: CameraInfo) {
        appLogger.info("HomeViewModel", "Connecting to camera: ${camera.name}, type: ${camera.type}")
        _dismissedConnectionErrorMessage.value = null
        viewModelScope.launch {
            try {
                connectionManager.connect(camera)
                appLogger.info("HomeViewModel", "Camera connection initiated: ${camera.name}")
            } catch (e: Exception) {
                appLogger.error("HomeViewModel", "connectCamera failed: ${e.message}")
                _connectionState.value = ConnectionState.Error(
                    message = AppStrings.resolve(
                        language,
                        AppStringKey.HOME_CONNECT_CAMERA_FAILED
                    ),
                    troubleshootResult = null
                )
            }
        }
    }

    fun connectUsbCamera() {
        if (usbConnectJob?.isActive == true || connectionManager.connectionState.value is ConnectionState.Connecting) {
            appLogger.debug("HomeViewModel", "USB connection is already in progress")
            return
        }
        appLogger.info("HomeViewModel", "Connecting to USB camera")
        _dismissedConnectionErrorMessage.value = null
        usbConnectJob?.cancel()
        usbConnectJob = null
        _isScanning.value = false
        _cameras.value = emptyList()
        connectionManager.disconnect()
        _connectionState.value = ConnectionState.Disconnected
        usbConnectJob = viewModelScope.launch {
            try {
                val usbCamera = CameraInfo(defaultUsbCameraName(language), "", ConnectionType.USB)
                connectionManager.connect(usbCamera)
                appLogger.info("HomeViewModel", "USB camera connection initiated")
            } catch (e: kotlinx.coroutines.CancellationException) {
                appLogger.info("HomeViewModel", "USB camera connection was cancelled")
                _connectionState.value = ConnectionState.Disconnected
            } catch (e: Exception) {
                appLogger.error("HomeViewModel", "connectUsbCamera failed: ${e.message}")
                _connectionState.value = ConnectionState.Error(
                    message = AppStrings.resolve(
                        language,
                        AppStringKey.HOME_USB_CONNECT_FAILED
                    ),
                    troubleshootResult = null
                )
            }
        }
    }

    fun cancelScan() {
        appLogger.info("HomeViewModel", "Cancelling camera scan")
        usbConnectJob?.cancel()
        usbConnectJob = null
        _isScanning.value = false
        connectionManager.disconnect()
        _connectionState.value = ConnectionState.Disconnected
    }

    fun dismissConnectionError(message: String) {
        if (message.isNotBlank()) {
            _dismissedConnectionErrorMessage.value = message
        }
    }

    fun onConnectionTimeout() {
        val current = _connectionState.value
        if (current is ConnectionState.Connecting) {
            appLogger.warning("HomeViewModel", "Connection timed out")
            _connectionState.value = ConnectionState.Error(
                message = localizedTimeoutMessage(current.type),
                troubleshootResult = null
            )
            connectionManager.disconnect()
        }
    }

    private fun localizedTimeoutMessage(type: ConnectionType): String {
        return when (type) {
            ConnectionType.USB -> AppStrings.resolve(language, AppStringKey.HOME_USB_CONNECTION_TIMEOUT)
            ConnectionType.FTP -> AppStrings.resolve(language, AppStringKey.HOME_FTP_CONNECTION_TIMEOUT)
        }
    }
}
