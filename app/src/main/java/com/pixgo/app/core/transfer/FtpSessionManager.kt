package com.pixgo.app.core.transfer

import androidx.compose.runtime.Immutable
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.logging.maskForLog
import com.pixgo.app.core.logging.maskPassword
import com.pixgo.app.core.security.FtpCredentials
import com.pixgo.app.core.security.FtpCredentialManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DEFAULT_FTP_PORT_VALUE = FtpCredentialManager.DEFAULT_PORT
private const val UNKNOWN_IP_ADDRESS_VALUE = "Unknown"

@Immutable
data class FtpTransferStatus(
    val fileName: String = "",
    val remotePath: String = "",
    val localPath: String = "",
    val clientAddress: String = "",
    val bytesReceived: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val instantSpeedBytesPerSecond: Long = 0L,
    val averageSpeedBytesPerSecond: Long = 0L,
    val peakSpeedBytesPerSecond: Long = 0L,
    val stabilityPercent: Int = 100,
    val stallMillis: Long = 0L,
    val lastByteProgressAt: Long = 0L,
    val speedSampleCount: Int = 0,
    val performanceIssue: FtpPerformanceIssue = FtpPerformanceIssue.NONE,
    val startedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val isActive: Boolean = false,
    val totalFiles: Int = 0,
    val completedFiles: Int = 0,
    val cameraTotalFiles: Int = 0,
    val cameraTotalSource: String = "",
    val totalBytes: Long = 0L
)

@Immutable
data class FtpSessionUiState(
    val ftpPort: String = DEFAULT_FTP_PORT_VALUE.toString(),
    val isServerStarted: Boolean = false,
    val serverError: String? = null,
    val importNotice: String? = null,
    val phoneIp: String = UNKNOWN_IP_ADDRESS_VALUE,
    val username: String = FtpCredentialManager.DEFAULT_USERNAME,
    val password: String = "",
    val credentialsLoaded: Boolean = false,
    val passivePorts: String = FtpServer.DEFAULT_PASSIVE_PORTS,
    val maxConcurrentSessions: Int = FtpServer.DEFAULT_MAX_LOGINS,
    val maxConcurrentSessionsPerIp: Int = FtpServer.DEFAULT_MAX_LOGINS_PER_IP,
    val maxTransferThreads: Int = FtpServer.DEFAULT_MAX_THREADS,
    val dataIdleTimeoutSeconds: Int = FtpServer.DATA_IDLE_TIMEOUT_SECONDS,
    val networkInterfaceName: String = "",
    val networkInterfaceType: FtpNetworkInterfaceType = FtpNetworkInterfaceType.UNKNOWN,
    val receivedFiles: List<File> = emptyList(),
    val saveDirectoryPath: String = FileSaveHelper.resolveConfiguredPath("").absolutePath,
    val configErrors: List<String> = emptyList(),
    val activeTransfer: FtpTransferStatus? = null
)

enum class FtpNetworkInterfaceType {
    WIFI,
    HOTSPOT,
    CELLULAR,
    ETHERNET,
    UNKNOWN
}

private data class FtpNetworkAddress(
    val ipAddress: String,
    val interfaceName: String,
    val interfaceType: FtpNetworkInterfaceType
)

private val FtpNetworkInterfaceType.priority: Int
    get() = when (this) {
        FtpNetworkInterfaceType.WIFI -> 0
        FtpNetworkInterfaceType.HOTSPOT -> 1
        FtpNetworkInterfaceType.ETHERNET -> 2
        FtpNetworkInterfaceType.CELLULAR -> 3
        FtpNetworkInterfaceType.UNKNOWN -> 10
    }

private fun NetworkInterface.resolveFtpInterfaceType(): FtpNetworkInterfaceType {
    val normalizedName = name.orEmpty().lowercase()
    return when {
        normalizedName.startsWith("wlan") ||
            normalizedName.startsWith("swlan") -> FtpNetworkInterfaceType.WIFI
        normalizedName.startsWith("ap") ||
            normalizedName.startsWith("softap") -> FtpNetworkInterfaceType.HOTSPOT
        normalizedName.startsWith("eth") ||
            normalizedName.startsWith("usb") -> FtpNetworkInterfaceType.ETHERNET
        normalizedName.startsWith("rmnet") ||
            normalizedName.startsWith("ccmni") ||
            normalizedName.startsWith("pdp") -> FtpNetworkInterfaceType.CELLULAR
        else -> FtpNetworkInterfaceType.UNKNOWN
    }
}

@Singleton
class FtpSessionManager @Inject constructor(
    private val ftpImportCoordinator: FtpImportCoordinator,
    private val ftpCredentialManager: FtpCredentialManager,
    private val foregroundMonitor: TransferForegroundMonitor,
    private val appLogger: AppLogger,
    private val fileSaveHelper: FileSaveHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(FtpSessionUiState())
    val uiState: StateFlow<FtpSessionUiState> = _uiState.asStateFlow()

    private var ftpServer: FtpServer? = null
    private var configuredSavePath: String = ""
    private var activeSaveDirectory: File? = null
    private var sessionTotalFiles = 0
    private var sessionCompletedFiles = 0
    private var sessionCameraTransferTotalFiles = 0
    private var sessionCameraTransferTotalSource = ""
    private var sessionTotalBytes = 0L
    private var receivedFilesCleared = false

    @Volatile
    var language: AppLanguage = AppLanguage.CHINESE

    init {
        runCatching { refreshPhoneIp() }.onFailure { appLogger.warning("FtpSessionManager", "Failed to refresh phone IP: ${it.message}") }
        runCatching { syncSavePath("") }.onFailure { appLogger.error("FtpSessionManager", "Failed to initialize save path: ${it.message}") }
        scope.launch {
            runCatching { ftpCredentialManager.getOrGenerateCredentials() }
                .onSuccess { credentials ->
                    _uiState.update {
                        it.copy(
                            ftpPort = credentials.port.toString(),
                            username = credentials.username,
                            password = credentials.password,
                            credentialsLoaded = true,
                            configErrors = emptyList()
                        )
                    }
                }
                .onFailure { error ->
                    appLogger.error("FtpSessionManager", "Failed to load FTP credentials: ${error.message}")
                }
        }
    }

    fun syncSavePath(savePath: String) {
        configuredSavePath = savePath
        val targetDirectory = runCatching { activeSaveDirectory ?: resolveConfiguredDirectory() }.getOrNull()
            ?: return
        _uiState.update {
            it.copy(
                saveDirectoryPath = targetDirectory.absolutePath,
                receivedFiles = if (receivedFilesCleared) {
                    emptyList()
                } else {
                    runCatching { FtpServer.listReceivedFiles(targetDirectory) }.getOrDefault(emptyList())
                }
            )
        }
    }

    fun updatePort(value: String) {
        _uiState.update {
            it.copy(
                ftpPort = value.filter(Char::isDigit),
                serverError = null,
                configErrors = emptyList()
            )
        }
    }

    fun updateUsername(value: String) {
        _uiState.update {
            it.copy(
                username = value.trim(),
                serverError = null,
                configErrors = emptyList()
            )
        }
    }

    fun updatePassword(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                serverError = null,
                configErrors = emptyList()
            )
        }
    }

    fun startReceiver() {
        refreshPhoneIp()
        val port = uiState.value.ftpPort.toIntOrNull()
        if (port == null || port !in 1..65535) {
            _uiState.update {
                val message = ftpPortInvalidMessage()
                it.copy(
                    serverError = message,
                    configErrors = listOf(message)
                )
            }
            return
        }

        val saveDirectory = validateAndResolveConfiguredDirectory() ?: return
        stopReceiver(preserveNotice = true)


        scope.launch {
            val credentials = saveCurrentCredentials(port) ?: return@launch
            ftpImportCoordinator.resetSession()
            sessionTotalFiles = 0
            sessionCompletedFiles = 0
            sessionCameraTransferTotalFiles = 0
            sessionCameraTransferTotalSource = ""
            sessionTotalBytes = 0L
            receivedFilesCleared = false

            val server = FtpServer(
                saveDir = saveDirectory,
                appLogger = appLogger,
                onUploadStarted = { localFile, remotePath, clientAddress ->
                    handleUploadStarted(localFile, remotePath, clientAddress)
                },
                onUploadProgress = { localFile, remotePath, clientAddress, bytesReceived ->
                    handleUploadProgress(localFile, remotePath, clientAddress, bytesReceived)
                },
                onUploadCompleted = { uploadedFile, remotePath, sourceCameraAddress ->
                    handleUploadCompleted(uploadedFile, remotePath, sourceCameraAddress)
                },
                onCameraTransferTotalDetected = { totalFiles, source, clientAddress ->
                    handleCameraTransferTotalDetected(totalFiles, source, clientAddress)
                }
            )

            if (server.start(credentials)) {
                ftpServer = server
                activeSaveDirectory = saveDirectory
                _uiState.update {
                    it.copy(
                        isServerStarted = true,
                        serverError = null,
                        importNotice = null,
                        saveDirectoryPath = saveDirectory.absolutePath,
                        receivedFiles = server.getReceivedFiles(),
                        activeTransfer = null,
                        username = credentials.username,
                        password = credentials.password,
                        ftpPort = credentials.port.toString(),
                        configErrors = emptyList()
                    )
                }
                foregroundMonitor.startFtpReceiverTracking()
                appLogger.info(
                    "FtpSessionManager",
                    "Started FTP receiver on port $port, user: ${credentials.username.maskForLog()}"
                )
            } else {
                _uiState.update {
                    it.copy(serverError = ftpStartFailedMessage())
                }
            }
        }
    }

    fun saveCurrentConfiguration() {
        refreshPhoneIp()
        val port = uiState.value.ftpPort.toIntOrNull()
        if (port == null || port !in 1..65535) {
            _uiState.update {
                val message = ftpPortRangeMessage()
                it.copy(
                    serverError = null,
                    configErrors = listOf(message)
                )
            }
            return
        }

        val saveDirectory = resolveConfiguredDirectory()
        scope.launch {
            val credentials = saveCurrentCredentials(port) ?: return@launch
            _uiState.update {
                it.copy(
                    serverError = null,
                    importNotice = AppStrings.resolve(
                        language,
                        AppStringKey.FTP_SETTINGS_SAVED
                    ),
                    saveDirectoryPath = saveDirectory.absolutePath,
                    receivedFiles = if (receivedFilesCleared) {
                        emptyList()
                    } else {
                        runCatching { FtpServer.listReceivedFiles(saveDirectory) }.getOrDefault(emptyList())
                    },
                    username = credentials.username,
                    password = credentials.password,
                    ftpPort = credentials.port.toString(),
                    configErrors = emptyList()
                )
            }
            appLogger.info(
                "FtpSessionManager",
                "Saved FTP receiver configuration on port $port, user: ${credentials.username.maskForLog()}"
            )
        }
    }

    fun refreshNetworkAddress() {
        refreshPhoneIp()
        _uiState.update { it.copy(serverError = null) }
    }

    fun stopReceiver(preserveNotice: Boolean = false) {
        val wasServerStarted = ftpServer != null || uiState.value.isServerStarted
        ftpServer?.stop()
        ftpServer = null
        activeSaveDirectory = null
        ftpImportCoordinator.resetSession()
        sessionTotalFiles = 0
        sessionCompletedFiles = 0
        sessionCameraTransferTotalFiles = 0
        sessionCameraTransferTotalSource = ""
        sessionTotalBytes = 0L

        val saveDirectory = resolveConfiguredDirectory()
        _uiState.update {
            it.copy(
                isServerStarted = false,
                serverError = null,
                importNotice = if (preserveNotice) it.importNotice else null,
                saveDirectoryPath = saveDirectory.absolutePath,
                receivedFiles = if (receivedFilesCleared) emptyList()
                    else FtpServer.listReceivedFiles(saveDirectory),
                activeTransfer = null,
                configErrors = emptyList()
            )
        }
        if (wasServerStarted) {
            foregroundMonitor.stopFtpReceiverTracking()
        }
    }

    fun clearReceivedFiles() {
        sessionTotalFiles = 0
        sessionCompletedFiles = 0
        sessionCameraTransferTotalFiles = 0
        sessionCameraTransferTotalSource = ""
        sessionTotalBytes = 0L
        receivedFilesCleared = true
        val saveDirectory = resolveConfiguredDirectory()
        _uiState.update {
            it.copy(
                receivedFiles = emptyList(),
                activeTransfer = null,
                serverError = null,
                importNotice = null,
                configErrors = emptyList()
            )
        }
    }



    fun resetCredentials() {
        scope.launch {
            val newCredentials = ftpCredentialManager.resetCredentials()
            _uiState.update {
                it.copy(
                    username = newCredentials.username,
                    password = newCredentials.password,
                    ftpPort = newCredentials.port.toString(),
                    credentialsLoaded = true,
                    configErrors = emptyList()
                )
            }
            appLogger.info("FtpSessionManager", "FTP credentials reset. User: ${newCredentials.username.maskForLog()}")
        }
    }

    fun buildCameraSetupSummary(state: FtpSessionUiState = uiState.value): List<Pair<String, String>> {
        return buildList {
            add("Host" to state.phoneIp)
            add("Port" to state.ftpPort)
            add("User" to state.username)

            add("Password" to state.password.maskPassword())
            add("Mode" to "Passive")
            add("Passive ports" to state.passivePorts)
            add("Max sessions" to state.maxConcurrentSessions.toString())
            add("Transfer threads" to state.maxTransferThreads.toString())
        }
    }

    private fun handleUploadStarted(localFile: File?, remotePath: String, clientAddress: String) {
        val now = System.currentTimeMillis()
        val fileName = resolveDisplayName(localFile, remotePath)
        val currentBytes = localFile?.takeIf(File::exists)?.length() ?: 0L
        sessionTotalFiles++
        _uiState.update {
            it.copy(
                activeTransfer = FtpTransferStatus(
                    fileName = fileName,
                    remotePath = remotePath,
                    localPath = localFile?.absolutePath.orEmpty(),
                    clientAddress = clientAddress,
                    bytesReceived = currentBytes,
                    lastByteProgressAt = now,
                    performanceIssue = if (currentBytes > 0L) {
                        FtpPerformanceIssue.NONE
                    } else {
                        FtpPerformanceIssue.WAITING_FOR_DATA
                    },
                    startedAt = now,
                    updatedAt = now,
                    isActive = true,
                    totalFiles = sessionTotalFiles,
                    completedFiles = sessionCompletedFiles,
                    cameraTotalFiles = sessionCameraTransferTotalFiles,
                    cameraTotalSource = sessionCameraTransferTotalSource,
                    totalBytes = sessionTotalBytes
                )
            )
        }
    }

    private fun handleUploadProgress(
        localFile: File?,
        remotePath: String,
        clientAddress: String,
        bytesReceived: Long
    ) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val previous = state.activeTransfer
            val startedAt = previous?.startedAt ?: now
            val performance = FtpPerformanceMonitor.sample(
                previous = previous,
                bytesReceived = bytesReceived,
                nowMillis = now,
                startedAtMillis = startedAt
            )

            state.copy(
                activeTransfer = FtpTransferStatus(
                    fileName = resolveDisplayName(localFile, remotePath),
                    remotePath = remotePath,
                    localPath = localFile?.absolutePath.orEmpty(),
                    clientAddress = clientAddress,
                    bytesReceived = bytesReceived,
                    speedBytesPerSecond = performance.smoothedSpeedBytesPerSecond,
                    instantSpeedBytesPerSecond = performance.instantSpeedBytesPerSecond,
                    averageSpeedBytesPerSecond = performance.averageSpeedBytesPerSecond,
                    peakSpeedBytesPerSecond = performance.peakSpeedBytesPerSecond,
                    stabilityPercent = performance.stabilityPercent,
                    stallMillis = performance.stallMillis,
                    lastByteProgressAt = performance.lastByteProgressAt,
                    speedSampleCount = performance.speedSampleCount,
                    performanceIssue = performance.issue,
                    startedAt = startedAt,
                    updatedAt = now,
                    isActive = true,
                    totalFiles = sessionTotalFiles,
                    completedFiles = sessionCompletedFiles,
                    cameraTotalFiles = sessionCameraTransferTotalFiles,
                    cameraTotalSource = sessionCameraTransferTotalSource,
                    totalBytes = sessionTotalBytes
                )
            )
        }
    }

    private fun handleUploadCompleted(
        uploadedFile: File,
        remotePath: String,
        sourceCameraAddress: String
    ) {
        if (isTransientUpload(uploadedFile, remotePath)) {
            appLogger.debug(
                "FtpSessionManager",
                "Waiting for final FTP file name before counting completed upload: $remotePath"
            )
            return
        }

        val now = System.currentTimeMillis()
        if (sessionCompletedFiles >= sessionTotalFiles) {
            sessionTotalFiles = sessionCompletedFiles + 1
        }
        sessionCompletedFiles++
        sessionTotalBytes += uploadedFile.length()
        _uiState.update { state ->
            val previous = state.activeTransfer
            state.copy(
                activeTransfer = FtpTransferStatus(
                    fileName = resolveDisplayName(uploadedFile, remotePath),
                    remotePath = remotePath,
                    localPath = uploadedFile.absolutePath,
                    clientAddress = sourceCameraAddress,
                    bytesReceived = uploadedFile.length(),
                    speedBytesPerSecond = previous?.speedBytesPerSecond ?: 0L,
                    instantSpeedBytesPerSecond = previous?.instantSpeedBytesPerSecond ?: 0L,
                    averageSpeedBytesPerSecond = previous?.averageSpeedBytesPerSecond ?: 0L,
                    peakSpeedBytesPerSecond = previous?.peakSpeedBytesPerSecond ?: 0L,
                    stabilityPercent = previous?.stabilityPercent ?: 100,
                    stallMillis = 0L,
                    lastByteProgressAt = now,
                    speedSampleCount = previous?.speedSampleCount ?: 0,
                    performanceIssue = FtpPerformanceIssue.NONE,
                    startedAt = previous?.startedAt ?: now,
                    updatedAt = now,
                    isActive = false,
                    totalFiles = sessionTotalFiles,
                    completedFiles = sessionCompletedFiles,
                    cameraTotalFiles = sessionCameraTransferTotalFiles,
                    cameraTotalSource = sessionCameraTransferTotalSource,
                    totalBytes = sessionTotalBytes
                )
            )
        }

        scope.launch {
            val result = ftpImportCoordinator.finalizeUploadedFile(
                uploadedFile,
                remotePath,
                sourceCameraAddress
            )
            val displayDirectory = activeSaveDirectory ?: resolveConfiguredDirectory()
            _uiState.update { state ->
                state.copy(
                    importNotice = when {
                        result.success && result.finalizedFile != null ->
                            "Received ${result.finalizedFile.name}"
                        result.message != null -> result.message
                        else -> state.importNotice
                    },
                    receivedFiles = if (receivedFilesCleared) {
                        emptyList()
                    } else {
                        FtpServer.listReceivedFiles(displayDirectory)
                    }
                )
            }
        }
    }

    private fun handleCameraTransferTotalDetected(
        totalFiles: Int,
        source: String,
        clientAddress: String
    ) {
        if (totalFiles <= 0) return
        val wasChanged = sessionCameraTransferTotalFiles != totalFiles ||
            sessionCameraTransferTotalSource != source
        sessionCameraTransferTotalFiles = totalFiles
        sessionCameraTransferTotalSource = source

        _uiState.update { state ->
            state.copy(
                activeTransfer = state.activeTransfer?.let { transfer ->
                    transfer.copy(
                        cameraTotalFiles = totalFiles,
                        cameraTotalSource = source,
                        clientAddress = transfer.clientAddress.ifBlank { clientAddress }
                    )
                }
            )
        }

        if (wasChanged) {
            appLogger.info(
                "FtpSessionManager",
                "Camera transfer total detected: $totalFiles files via $source from $clientAddress"
            )
        }
    }

    private fun refreshPhoneIp() {
        val networkAddress = getPhoneNetworkAddress()
        _uiState.update {
            it.copy(
                phoneIp = networkAddress.ipAddress,
                networkInterfaceName = networkAddress.interfaceName,
                networkInterfaceType = networkAddress.interfaceType
            )
        }
    }

    private fun resolveConfiguredDirectory(): File {
        return fileSaveHelper.resolveEffectiveSaveDirectory(configuredSavePath)
    }

    private fun validateConfig(credentials: FtpCredentials): List<String> {
        return listOfNotNull(
            validateUsernameMessage(credentials.username),
            validatePortMessage(credentials.port)
        )
    }

    private suspend fun saveCurrentCredentials(port: Int): FtpCredentials? {
        val credentials = FtpCredentials(
            username = uiState.value.username,
            password = uiState.value.password,
            port = port
        )
        if (!uiState.value.credentialsLoaded) {
            val message = ftpCredentialsLoadingMessage()
            _uiState.update {
                it.copy(
                    serverError = message,
                    importNotice = null,
                    configErrors = listOf(message)
                )
            }
            return null
        }
        val configErrors = validateConfig(credentials)
        if (configErrors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    serverError = null,
                    configErrors = configErrors
                )
            }
            return null
        }
        return runCatching {
            ftpCredentialManager.saveCustomCredentials(
                username = credentials.username,
                password = credentials.password,
                port = credentials.port
            )
        }.onFailure { error ->
            val message = error.message.orEmpty().ifBlank { ftpSaveFailedMessage() }
            _uiState.update {
                it.copy(
                    serverError = message,
                    importNotice = null,
                    configErrors = listOf(message)
                )
            }
        }.getOrNull()
    }

    private fun validateAndResolveConfiguredDirectory(): File? {
        val directory = resolveConfiguredDirectory()
        val error = runCatching {
            when {
                directory.exists() && !directory.isDirectory -> ftpSavePathDirectoryMessage()
                !directory.exists() && !directory.mkdirs() -> ftpSavePathCreateMessage()
                !directory.canWrite() -> ftpSavePathWritableMessage()
                else -> null
            }
        }.getOrElse { ftpSavePathInvalidMessage(it.message.orEmpty()) }

        if (error != null) {
            _uiState.update {
                it.copy(
                    serverError = error,
                    configErrors = emptyList(),
                    saveDirectoryPath = directory.absolutePath
                )
            }
            return null
        }

        return directory
    }

    private fun resolveDisplayName(localFile: File?, remotePath: String): String {
        return localFile?.name
            ?.takeIf { it.isNotBlank() }
            ?: remotePath
                .replace('\\', '/')
                .substringAfterLast('/')
                .ifBlank { untitledFileMessage() }
    }

    private fun ftpPortInvalidMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_PORT_INVALID)

    private fun ftpPortRangeMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_PORT_RANGE)

    private fun ftpUsernameRequiredMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_USERNAME_REQUIRED)

    private fun ftpUsernameTooLongMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_USERNAME_TOO_LONG)

    private fun ftpUsernameInvalidMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_USERNAME_INVALID)

    private fun ftpSaveFailedMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_SAVE_FAILED)

    private fun ftpCredentialsLoadingMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_CREDENTIALS_LOADING)

    private fun ftpStartFailedMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_START_FAILED)

    private fun ftpSavePathDirectoryMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_SAVE_PATH_DIRECTORY)

    private fun ftpSavePathCreateMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_SAVE_PATH_CREATE)

    private fun ftpSavePathWritableMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_SAVE_PATH_WRITABLE)

    private fun ftpSavePathInvalidMessage(reason: String): String {
        val detail = reason.ifBlank {
            AppStrings.resolve(language, AppStringKey.FTP_SAVE_PATH_INVALID_UNKNOWN_REASON)
        }
        return AppStrings.resolve(language, AppStringKey.FTP_SAVE_PATH_INVALID, detail)
    }

    private fun untitledFileMessage(): String = AppStrings.resolve(language, AppStringKey.FTP_UNTITLED_FILE)

    private fun validateUsernameMessage(username: String): String? {
        val trimmed = username.trim()
        return when {
            trimmed.isBlank() -> ftpUsernameRequiredMessage()
            trimmed.length > 48 -> ftpUsernameTooLongMessage()
            trimmed.any { it.isWhitespace() || it == '/' || it == '\\' || it.code < 32 } ->
                ftpUsernameInvalidMessage()
            else -> null
        }
    }

    private fun validatePortMessage(port: Int): String? {
        return if (port in 1..65535) null else ftpPortRangeMessage()
    }

    private fun isTransientUpload(localFile: File, remotePath: String): Boolean {
        val remoteName = remotePath
            .trim()
            .replace('\\', '/')
            .substringAfterLast('/')
        return FtpServer.isTransientUploadFile(localFile.name) ||
            remoteName.isNotBlank() && FtpServer.isTransientUploadFile(remoteName)
    }

    private fun getPhoneNetworkAddress(): FtpNetworkAddress {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val candidates = mutableListOf<Pair<Int, FtpNetworkAddress>>()
            interfaces.forEach { networkInterface ->
                val interfaceType = networkInterface.resolveFtpInterfaceType()
                val priority = interfaceType.priority
                val addresses = Collections.list(networkInterface.inetAddresses)
                addresses.forEach { address ->
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        candidates += priority to FtpNetworkAddress(
                            ipAddress = address.hostAddress ?: UNKNOWN_IP_ADDRESS,
                            interfaceName = networkInterface.name.orEmpty(),
                            interfaceType = interfaceType
                        )
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: FtpNetworkAddress(
                ipAddress = UNKNOWN_IP_ADDRESS,
                interfaceName = "",
                interfaceType = FtpNetworkInterfaceType.UNKNOWN
            )
        } catch (_: Exception) {
            FtpNetworkAddress(
                ipAddress = UNKNOWN_IP_ADDRESS,
                interfaceName = "",
                interfaceType = FtpNetworkInterfaceType.UNKNOWN
            )
        }
    }

    companion object {
        const val DEFAULT_FTP_PORT = DEFAULT_FTP_PORT_VALUE
        const val UNKNOWN_IP_ADDRESS = UNKNOWN_IP_ADDRESS_VALUE
    }
}
