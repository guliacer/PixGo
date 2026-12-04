package com.pixgo.app.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixgo.app.core.connection.BrandType
import com.pixgo.app.core.connection.CameraInfo
import com.pixgo.app.core.connection.ConnectionFailure
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionTroubleshooter
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.TroubleshootResult
import com.pixgo.app.core.connection.TroubleshootStepStatus
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ConnectionTroubleshootUiState(
    val result: TroubleshootResult? = null,
    val isDiagnosing: Boolean = false,
    val isAutoFixing: Boolean = false,
    val isRetrying: Boolean = false,
    val statusMessage: String? = null
)

@HiltViewModel
class ConnectionTroubleshootViewModel @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val connectionTroubleshooter: ConnectionTroubleshooter,
    private val permissionManager: PermissionManager,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val _currentLanguage = MutableStateFlow(AppLanguage.CHINESE)
    private val currentLanguage: AppLanguage get() = _currentLanguage.value

    private val _uiState = MutableStateFlow(ConnectionTroubleshootUiState())
    val uiState: StateFlow<ConnectionTroubleshootUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.language.collect { _currentLanguage.value = AppLanguage.fromCode(it) }
        }
    }

    fun setInitialResult(result: TroubleshootResult) {
        if (_uiState.value.result == null) {
            _uiState.update { it.copy(result = result) }
        }
    }

    fun rediagnose() {
        viewModelScope.launch {
            val failure = connectionManager.getLastConnectionFailure()
            if (failure == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_NO_FAILURES_TO_DIAGNOSE)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isDiagnosing = true,
                    statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_RERUNNING_DIAGNOSTICS)
                )
            }
            val discoveredCameras = connectionManager.discoverCameras()
            val baseResult = diagnoseFailure(failure)
            _uiState.update {
                it.copy(
                    result = enrichResult(baseResult, failure, discoveredCameras),
                    isDiagnosing = false,
                    statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_DIAGNOSTICS_COMPLETED)
                )
            }
        }
    }

    fun autoFix() {
        viewModelScope.launch {
            val failure = connectionManager.getLastConnectionFailure()
            if (failure == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_NO_FAILURES_TO_AUTOFIX)
                    )
                }
                return@launch
            }

            if (failure.connectionType == ConnectionType.FTP) {
                _uiState.update {
                    it.copy(
                        statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_FTP_MANUAL_SETUP_REQUIRED)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isAutoFixing = true,
                    statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_ATTEMPTING_AUTOFIX)
                )
            }

            val discoveredCameras = connectionManager.discoverCameras()
            val retryCamera = selectAutoFixCamera(failure, discoveredCameras)
            if (retryCamera == null) {
                _uiState.update {
                    it.copy(
                        result = enrichResult(diagnoseFailure(failure), failure, discoveredCameras),
                        isAutoFixing = false,
                        statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_AUTOFIX_NO_COMPATIBLE_PATH)
                    )
                }
                return@launch
            }

            when (val result = connectionManager.connect(retryCamera)) {
                is ConnectionState.Connected -> {
                    _uiState.update {
                        it.copy(
                            isAutoFixing = false,
                            statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_AUTOFIX_RESTORED)
                        )
                    }
                }

                is ConnectionState.Error -> {
                    _uiState.update {
                        it.copy(
                            result = result.troubleshootResult
                                ?: enrichResult(diagnoseFailure(failure), failure, discoveredCameras),
                            isAutoFixing = false,
                            statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_AUTOFIX_RAN_MANUAL_CHECK)
                        )
                    }
                }

                else -> {
                    _uiState.update {
                        it.copy(
                            isAutoFixing = false,
                            statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_AUTOFIX_STARTED)
                        )
                    }
                }
            }
        }
    }

    fun retryConnection() {
        viewModelScope.launch {
            val failure = connectionManager.getLastConnectionFailure()
            val retryCamera = connectionManager.getLastAttemptedCamera() ?: failure?.toCameraInfo()
            if (retryCamera == null) {
                _uiState.update {
                    it.copy(
                        statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_MISSING_CAMERA_INFO)
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isRetrying = true,
                    statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_RETRYING_CONNECTION)
                )
            }
            when (val result = connectionManager.connect(retryCamera)) {
                is ConnectionState.Connected -> {
                    _uiState.update {
                        it.copy(
                            isRetrying = false,
                            statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_CONNECTION_RESTORED)
                        )
                    }
                }

                is ConnectionState.Error -> {
                    _uiState.update {
                        it.copy(
                            result = result.troubleshootResult ?: it.result,
                            isRetrying = false,
                            statusMessage = result.message
                        )
                    }
                }

                else -> {
                    _uiState.update {
                        it.copy(
                            isRetrying = false,
                            statusMessage = AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_CONNECTION_PENDING)
                        )
                    }
                }
            }
        }
    }

    private suspend fun diagnoseFailure(failure: ConnectionFailure): TroubleshootResult {
        return if (failure.brandType == BrandType.SONY) {
            connectionTroubleshooter.diagnoseAndFix(failure, currentLanguage)
        } else {
            connectionTroubleshooter.diagnoseOtherBrand(failure, failure.brandType, currentLanguage)
        }
    }

    private fun selectAutoFixCamera(
        failure: ConnectionFailure,
        discoveredCameras: List<CameraInfo>
    ): CameraInfo? {
        val lastAttempted = connectionManager.getLastAttemptedCamera()
        return when (failure.connectionType) {
            ConnectionType.USB ->
                lastAttempted?.takeIf { it.type == ConnectionType.USB }
                    ?: CameraInfo(AppStrings.resolve(currentLanguage, AppStringKey.CONNECTION_DEFAULT_USB_CAMERA_NAME), "", ConnectionType.USB)

            ConnectionType.FTP -> null
        }
    }

    private fun enrichResult(
        result: TroubleshootResult,
        failure: ConnectionFailure,
        discoveredCameras: List<CameraInfo>
    ): TroubleshootResult {
        val matchingCameraDetected = discoveredCameras.any { camera ->
            camera.type == failure.connectionType && (
                camera.address == failure.cameraAddress ||
                    (failure.cameraName.isNotBlank() && camera.name.contains(failure.cameraName, ignoreCase = true))
                )
        }
        val usbPermissionGranted = permissionManager.checkUsbPermission(failure.cameraAddress).isGranted()

        val updatedSteps = result.steps.mapIndexed { index, step ->
            when (failure.connectionType) {
                ConnectionType.USB -> when (index) {
                    0 -> step.copy(
                        status = if (usbPermissionGranted) TroubleshootStepStatus.COMPLETED else step.status,
                        actionLabel = if (usbPermissionGranted) AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_USB_PERMISSION_GRANTED_SHORT) else step.actionLabel
                    )

                    1 -> step.copy(
                        status = if (matchingCameraDetected) TroubleshootStepStatus.COMPLETED else step.status,
                        actionLabel = if (matchingCameraDetected) AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_USB_CAMERA_REDETECTED) else step.actionLabel
                    )

                    else -> step
                }

                else -> step
            }
        }

        val issueResolved = updatedSteps.none { it.status == TroubleshootStepStatus.ACTION_REQUIRED } ||
            matchingCameraDetected
        val updatedSummary = if (issueResolved) {
            AppStrings.resolve(currentLanguage, AppStringKey.TROUBLESHOOT_VM_DIAGNOSIS_READY_TO_RECONNECT)
        } else {
            result.summary
        }

        return result.copy(
            summary = updatedSummary,
            steps = updatedSteps,
            issueResolved = issueResolved
        )
    }

    private fun ConnectionFailure.toCameraInfo(): CameraInfo {
        return CameraInfo(
            name = cameraName,
            address = cameraAddress,
            type = connectionType
        )
    }

    private fun com.pixgo.app.core.permission.PermissionStatus.isGranted(): Boolean {
        return this is com.pixgo.app.core.permission.PermissionStatus.Granted
    }
}
