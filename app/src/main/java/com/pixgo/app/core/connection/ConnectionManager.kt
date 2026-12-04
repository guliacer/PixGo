package com.pixgo.app.core.connection

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.pixgo.app.core.connection.usb.UsbConnectionInspector
import com.pixgo.app.core.connection.usb.UsbMtpClient
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.logging.LogManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
sealed class ConnectionType {
    data object USB : ConnectionType()
    data object FTP : ConnectionType()
}

@Stable
sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data class Connecting(val type: ConnectionType) : ConnectionState()
    data class Connected(
        val type: ConnectionType,
        val device: Any,
        val cameraInfo: CameraInfo,
        val capability: CameraCapability? = null
    ) : ConnectionState()

    data class Error(
        val message: String,
        val troubleshootResult: TroubleshootResult? = null
    ) : ConnectionState()
}

@Immutable
data class CameraInfo(
    val name: String,
    val address: String,
    val type: ConnectionType
)

class ConnectionManager(
    private val context: Context,
    private val usbMtpClient: UsbMtpClient,
    private val connectionTroubleshooter: ConnectionTroubleshooter,
    private val appLogger: AppLogger
) {
    @Volatile
    var language: AppLanguage = AppLanguage.CHINESE
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val usbManager by lazy {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val lastAttemptedCamera = AtomicReference<CameraInfo>(null)
    private val lastConnectionFailure = AtomicReference<ConnectionFailure>(null)
    private val pendingUsbCamera = AtomicReference<CameraInfo>(null)
    private val connectGeneration = AtomicLong(0)
    private var lastUsbConnectionInfo: CameraInfo? = null
    private val usbPermissionRequestLock = Any()
    private val pendingUsbPermissionRequests = mutableSetOf<String>()

    suspend fun discoverCameras(): List<CameraInfo> = withContext(Dispatchers.IO) {
        val cameras = mutableListOf<CameraInfo>()
        discoverUsbCameras(cameras)
        cameras
    }

    private fun discoverUsbCameras(cameras: MutableList<CameraInfo>) {
        val devices = usbManager.deviceList
        appLogger.info("ConnectionManager", "Scanning for USB cameras: ${devices.size} devices found")
        devices.forEach { (deviceName, device) ->
            if (isUsbCamera(device)) {
                val name = buildUsbCameraName(device)
                cameras.add(CameraInfo(name, deviceName, ConnectionType.USB))
                appLogger.info("ConnectionManager", "Found USB camera: $name")
            }
        }
    }

    private fun isUsbCamera(device: UsbDevice): Boolean {
        return device.deviceClass == 6 ||
            device.deviceClass == 8 ||
            device.deviceClass == 14 ||
            (device.deviceClass == 2 && device.deviceSubclass == 1) ||
            device.vendorId == SONY_VENDOR_ID ||
            device.vendorId == DJI_VENDOR_ID ||
            (device.interfaceCount > 0 && device.getInterface(0).interfaceClass == 6)
    }

    private fun buildUsbCameraName(device: UsbDevice): String {
        val productName = device.productName?.takeIf { it.isNotBlank() }
        return productName ?: buildFallbackUsbCameraName(device.vendorId, language)
    }

    suspend fun connect(camera: CameraInfo): ConnectionState {
        appLogger.info("ConnectionManager", "Connecting to camera: ${camera.name}, type: ${camera.type}")
        lastAttemptedCamera.set(camera)
        val generation = connectGeneration.incrementAndGet()
        _connectionState.value = ConnectionState.Connecting(camera.type)

        val result = when (camera.type) {
            ConnectionType.USB -> connectUsb(camera)
            ConnectionType.FTP -> createConnectionError(
                ConnectionFailure(
                    connectionType = ConnectionType.FTP,
                    cameraName = camera.name.ifBlank { AppStrings.resolve(language, AppStringKey.CONNECTION_FTP_RECEIVER_FALLBACK) },
                    cameraAddress = camera.address,
                    brandType = BrandType.OTHER,
                    reason = AppStrings.resolve(language, AppStringKey.CONNECTION_FTP_WORKFLOW_ONLY)
                )
            )
        }

        if (connectGeneration.get() != generation) {
            appLogger.info("ConnectionManager", "Connection result discarded (generation mismatch: $generation vs ${connectGeneration.get()})")
            return result
        }

        _connectionState.value = result
        appLogger.info("ConnectionManager", "Connection result: ${result::class.simpleName}")

        if (result is ConnectionState.Connected) {
            lastConnectionFailure.set(null)
            appLogger.info("ConnectionManager", "Successfully connected: ${result.type}")
        } else if (result is ConnectionState.Error) {
            appLogger.error("ConnectionManager", "Connection error: ${result.message}")
        }

        return result
    }

    private suspend fun connectUsb(camera: CameraInfo): ConnectionState = withContext(Dispatchers.IO) {
        try {
            appLogger.info("ConnectionManager", "Attempting USB connection")

            var attachedUsbDevices = usbMtpClient.listUsbDevices()
            var targetDevice = attachedUsbDevices.firstOrNull(usbMtpClient::isCameraDevice)
            var fallbackUsbDevice = targetDevice ?: attachedUsbDevices.firstOrNull()

            if (targetDevice == null && attachedUsbDevices.isEmpty()) {
                appLogger.info("ConnectionManager", "No USB devices found on first scan, retrying after delay...")
                delay(USB_DEVICE_RESCHEDULE_DELAY_MS)
                attachedUsbDevices = usbMtpClient.listUsbDevices()
                targetDevice = attachedUsbDevices.firstOrNull(usbMtpClient::isCameraDevice)
                fallbackUsbDevice = targetDevice ?: attachedUsbDevices.firstOrNull()
            }

            if (targetDevice == null) {
                val fallbackDiagnostics = fallbackUsbDevice?.let { device ->
                    UsbConnectionInspector.inspect(
                        device = device,
                        permissionGranted = usbMtpClient.hasUsbPermission(device)
                    )
                }
                return@withContext createConnectionError(
                    ConnectionFailure(
                        connectionType = ConnectionType.USB,
                        cameraName = fallbackUsbDevice?.let(::buildUsbCameraName)
                            ?: camera.name.ifBlank { defaultUsbCameraName(language) },
                        cameraAddress = camera.address,
                        brandType = detectBrand(
                            camera = camera.copy(
                                name = fallbackUsbDevice?.let(::buildUsbCameraName)
                                    ?: camera.name.ifBlank { defaultUsbCameraName(language) }
                            ),
                            vendorId = fallbackUsbDevice?.vendorId
                        ),
                        vendorId = fallbackUsbDevice?.vendorId,
                        reason = resolveUsbMissingCameraReason(
                            hasAnyUsbDevice = attachedUsbDevices.isNotEmpty(),
                            diagnostics = fallbackDiagnostics,
                            language = language
                        ),
                        usbConnectionDiagnostics = fallbackDiagnostics
                    )
                )
            }

            appLogger.info("ConnectionManager", "Found USB device: ${targetDevice.deviceName}")
            val usbDiagnostics = UsbConnectionInspector.inspect(
                device = targetDevice,
                permissionGranted = usbMtpClient.hasUsbPermission(targetDevice)
            )
            appLogger.debug(
                "ConnectionManager",
                "USB diagnostics: permission=${usbDiagnostics.permissionGranted}, interfaces=${usbDiagnostics.interfaceClasses}, bulkIn=${usbDiagnostics.bulkInEndpointCount}, bulkOut=${usbDiagnostics.bulkOutEndpointCount}"
            )
            pendingUsbCamera.set(
                camera.copy(
                    name = buildUsbCameraName(targetDevice),
                    address = targetDevice.deviceName,
                    type = ConnectionType.USB
                )
            )
            if (!usbMtpClient.hasUsbPermission(targetDevice)) {
                appLogger.info("ConnectionManager", "Requesting USB permission")
                requestUsbPermission(targetDevice)
                if (!usbMtpClient.hasUsbPermission(targetDevice)) {
                    scheduleUsbPermissionRecheck(targetDevice)
                    return@withContext ConnectionState.Connecting(ConnectionType.USB)
                }
            }

            lastUsbConnectionInfo = camera
            createConnectedState(
                camera = camera.copy(
                    name = buildUsbCameraName(targetDevice),
                    address = targetDevice.deviceName
                ),
                type = ConnectionType.USB,
                device = targetDevice,
                vendorId = targetDevice.vendorId
            )
        } catch (e: Exception) {
            val fallbackUsbDevice = usbMtpClient.listUsbDevices().firstOrNull()
            createConnectionError(
                ConnectionFailure(
                    connectionType = ConnectionType.USB,
                    cameraName = fallbackUsbDevice?.let(::buildUsbCameraName)
                        ?: camera.name.ifBlank { defaultUsbCameraName(language) },
                    cameraAddress = camera.address,
                    brandType = detectBrand(
                        camera = camera.copy(
                            name = fallbackUsbDevice?.let(::buildUsbCameraName)
                                ?: camera.name.ifBlank { defaultUsbCameraName(language) }
                        ),
                        vendorId = fallbackUsbDevice?.vendorId
                    ),
                    vendorId = fallbackUsbDevice?.vendorId,
                    reason = AppStrings.resolve(language, AppStringKey.CONNECTION_USB_FAILED),
                    throwableMessage = e.message,
                    usbConnectionDiagnostics = fallbackUsbDevice?.let { device ->
                        UsbConnectionInspector.inspect(
                            device = device,
                            permissionGranted = usbMtpClient.hasUsbPermission(device)
                        )
                    }
                )
            )
        }
    }

    fun disconnect() {
        appLogger.info("ConnectionManager", "Disconnecting from camera")
        connectGeneration.incrementAndGet()
        pendingUsbCamera.set(null)
        lastUsbConnectionInfo = null
        usbMtpClient.releaseCachedTransports()
        _connectionState.value = ConnectionState.Disconnected
        appLogger.info("ConnectionManager", "Disconnected")
    }

    fun hasUsbPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun handleUsbDeviceAttached(device: UsbDevice) {
        if (!usbMtpClient.isCameraDevice(device)) {
            appLogger.info(
                "ConnectionManager",
                "Ignoring attached USB device without a camera/PTP interface: ${device.deviceName}"
            )
            return
        }

        if (usbMtpClient.hasUsbPermission(device)) {
            appLogger.info(
                "ConnectionManager",
                "USB camera already has permission: ${device.deviceName}"
            )
            val lastInfo = lastUsbConnectionInfo
            if (lastInfo != null && lastInfo.type == ConnectionType.USB) {
                appLogger.info("ConnectionManager", "USB device re-attached, attempting auto-reconnect")
                scope.launch { connectUsb(CameraInfo(lastInfo.name, lastInfo.address, ConnectionType.USB)) }
                return
            }
            if (isUsbConnecting() || _connectionState.value !is ConnectionState.Connected) {
                scope.launch {
                    connect(
                        pendingUsbCamera.get()?.copy(
                            name = buildUsbCameraName(device),
                            address = device.deviceName
                        ) ?: CameraInfo(
                            name = buildUsbCameraName(device),
                            address = device.deviceName,
                            type = ConnectionType.USB
                        )
                    )
                }
            }
            return
        }

        pendingUsbCamera.set(
            pendingUsbCamera.get()?.copy(
                name = buildUsbCameraName(device),
                address = device.deviceName
            ) ?: CameraInfo(
                name = buildUsbCameraName(device),
                address = device.deviceName,
                type = ConnectionType.USB
            )
        )
        appLogger.info("ConnectionManager", "Requesting permission for attached USB camera: ${device.deviceName}")
        _connectionState.value = ConnectionState.Connecting(ConnectionType.USB)
        requestUsbPermission(device)
        if (usbMtpClient.hasUsbPermission(device)) {
            scope.launch {
                connect(pendingUsbCamera.get() ?: CameraInfo(
                    name = buildUsbCameraName(device),
                    address = device.deviceName,
                    type = ConnectionType.USB
                ))
            }
        } else if (usbManager.deviceList.containsKey(device.deviceName)) {
            scheduleUsbPermissionRecheck(device)
        } else {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    fun handleUsbPermissionResult(device: UsbDevice, granted: Boolean) {
        val requestWasPending = synchronized(usbPermissionRequestLock) {
            pendingUsbPermissionRequests.remove(device.deviceName)
        }
        val attachedDevice = usbManager.deviceList[device.deviceName]
            ?.takeIf { it.deviceId == device.deviceId }
            ?: return
        if (!usbMtpClient.isCameraDevice(attachedDevice)) {
            appLogger.info(
                "ConnectionManager",
                "USB permission result ignored for non-camera device: ${device.deviceName}"
            )
            return
        }

        val resolvedCamera = pendingUsbCamera.get()?.copy(
            name = buildUsbCameraName(device),
            address = device.deviceName
        ) ?: CameraInfo(
            name = buildUsbCameraName(device),
            address = device.deviceName,
            type = ConnectionType.USB
        )
        val permissionGranted = usbMtpClient.hasUsbPermission(attachedDevice)
        val usbDiagnostics = UsbConnectionInspector.inspect(
            device = attachedDevice,
            permissionGranted = permissionGranted
        )
        if (granted != permissionGranted) {
            appLogger.debug("ConnectionManager", "USB permission result refreshed from system state")
        }

        if (permissionGranted) {
            val currentState = _connectionState.value
            val connectedDevice = (currentState as? ConnectionState.Connected)?.device as? UsbDevice
            if (connectedDevice?.deviceName == device.deviceName ||
                (!requestWasPending && isUsbConnecting(currentState))
            ) return
            appLogger.info(
                "ConnectionManager",
                "USB permission granted. Retrying connection for ${device.deviceName}"
            )
            scope.launch {
                connect(resolvedCamera)
            }
            return
        }

        pendingUsbCamera.set(null)
        lastAttemptedCamera.set(resolvedCamera)
        val generationAtDeny = connectGeneration.get()
        scope.launch {
            if (connectGeneration.get() != generationAtDeny) {
                appLogger.info("ConnectionManager", "USB permission deny result discarded (generation mismatch)")
                return@launch
            }
            _connectionState.value = createConnectionError(
                ConnectionFailure(
                    connectionType = ConnectionType.USB,
                    cameraName = resolvedCamera.name,
                    cameraAddress = resolvedCamera.address,
                    brandType = detectBrand(resolvedCamera, device.vendorId),
                    vendorId = device.vendorId,
                    reason = AppStrings.resolve(language, AppStringKey.CONNECTION_USB_PERMISSION_DENIED),
                    usbConnectionDiagnostics = usbDiagnostics
                )
            )
        }
    }

    fun handleUsbDeviceDetached(device: UsbDevice) {
        synchronized(usbPermissionRequestLock) {
            pendingUsbPermissionRequests.remove(device.deviceName)
        }
        val currentState = _connectionState.value
        val currentUsbDevice = (currentState as? ConnectionState.Connected)?.device as? UsbDevice
        val matchesCurrent = currentUsbDevice?.deviceName == device.deviceName
        val matchesPending = pendingUsbCamera.get()?.address == device.deviceName



        usbMtpClient.releaseCachedTransports(device.deviceName)

        if (matchesCurrent || matchesPending || isUsbConnecting(currentState)) {
            appLogger.warning("ConnectionManager", "USB device detached: ${device.deviceName}")
            pendingUsbCamera.set(null)
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private fun requestUsbPermission(device: UsbDevice) {
        synchronized(usbPermissionRequestLock) {
            if (usbManager.deviceList[device.deviceName]?.deviceId != device.deviceId) return
            if (usbManager.hasPermission(device)) {
                pendingUsbPermissionRequests.remove(device.deviceName)
                return
            }
            if (!pendingUsbPermissionRequests.add(device.deviceName)) {
                appLogger.debug("ConnectionManager", "USB permission request is already pending")
                return
            }
            try {
                val intent = Intent(ACTION_USB_PERMISSION).apply {
                    setPackage(context.packageName)
                    setClassName(context.packageName, "com.pixgo.app.receiver.UsbPermissionReceiver")
                }
                val pendingIntent = android.app.PendingIntent.getBroadcast(
                    context,
                    device.deviceId,
                    intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
                usbManager.requestPermission(device, pendingIntent)
            } catch (e: Exception) {
                pendingUsbPermissionRequests.remove(device.deviceName)
                throw e
            }
        }
    }

    private fun scheduleUsbPermissionRecheck(device: UsbDevice) {
        val requestedDeviceName = device.deviceName
        scope.launch {
            delay(USB_PERMISSION_RECHECK_DELAY_MS)
            if (!isUsbConnecting()) return@launch

            val currentDevice = usbMtpClient.findCameraDevice()
                ?.takeIf { it.deviceName == requestedDeviceName }
                ?: return@launch
            if (!usbMtpClient.hasUsbPermission(currentDevice)) return@launch
            val requestStillPending = synchronized(usbPermissionRequestLock) {
                pendingUsbPermissionRequests.remove(requestedDeviceName)
            }
            if (!requestStillPending) return@launch

            appLogger.info(
                "ConnectionManager",
                "USB permission is available after recheck. Retrying connection for ${currentDevice.deviceName}"
            )
            connect(
                pendingUsbCamera.get()?.copy(
                    name = buildUsbCameraName(currentDevice),
                    address = currentDevice.deviceName
                ) ?: CameraInfo(
                    name = buildUsbCameraName(currentDevice),
                    address = currentDevice.deviceName,
                    type = ConnectionType.USB
                )
            )
        }
    }

    fun getLastAttemptedCamera(): CameraInfo? = lastAttemptedCamera.get()

    fun getLastConnectionFailure(): ConnectionFailure? = lastConnectionFailure.get()

    private suspend fun createConnectedState(
        camera: CameraInfo,
        type: ConnectionType,
        device: Any,
        vendorId: Int?
    ): ConnectionState.Connected {
        val brandType = detectBrand(camera, vendorId)
        val supportedProtocols = when (type) {
            ConnectionType.USB -> listOf("MTP/PTP")
            ConnectionType.FTP -> listOf("FTP")
        }
        val capability = CameraCapability(
            model = camera.name,
            firmwareVersion = null,
            supportedProtocols = supportedProtocols,
            supportedParameters = emptyList(),
            fallbackMode = ConnectionType.USB,
            firmwareCompatibility = FirmwareCompatibility.FULL,
            brandType = brandType
        )
        appLogger.logConnectionStage(
            stage = "ConnectionManager",
            level = LogManager.LogLevel.INFO,
            message = "Connection established and capability evaluation completed.",
            capability = capability,
            result = type.javaClass.simpleName
        )
        if (type == ConnectionType.USB) {
            pendingUsbCamera.set(null)
        }
        return ConnectionState.Connected(
            type = type,
            device = device,
            cameraInfo = camera,
            capability = capability
        )
    }

    private suspend fun createConnectionError(failure: ConnectionFailure): ConnectionState.Error {
        lastConnectionFailure.set(failure)
        if (failure.connectionType == ConnectionType.USB) {
            pendingUsbCamera.set(null)
        }
        appLogger.logConnectionStage(
            stage = "ConnectionManager",
            level = LogManager.LogLevel.ERROR,
            message = failure.throwableMessage?.let { "${failure.reason}: $it" } ?: failure.reason,
            failure = failure,
            input = formatUsbTransportDetails(failure.usbConnectionDiagnostics, language).joinToString(" | ").ifBlank { null },
            result = "error"
        )
        val troubleshootResult = if (failure.brandType == BrandType.SONY) {
            connectionTroubleshooter.diagnoseAndFix(failure, language)
        } else {
            connectionTroubleshooter.diagnoseOtherBrand(failure, failure.brandType, language)
        }
        return ConnectionState.Error(
            message = failure.throwableMessage?.let { "${failure.reason}: $it" } ?: failure.reason,
            troubleshootResult = troubleshootResult
        )
    }

    private fun detectBrand(camera: CameraInfo, vendorId: Int?): BrandType {
        return when {
            vendorId == SONY_VENDOR_ID || camera.name.contains("sony", ignoreCase = true) -> BrandType.SONY
            vendorId == CANON_VENDOR_ID || camera.name.contains("canon", ignoreCase = true) -> BrandType.CANON
            vendorId == NIKON_VENDOR_ID || camera.name.contains("nikon", ignoreCase = true) -> BrandType.NIKON
            vendorId == FUJIFILM_VENDOR_ID || camera.name.contains("fujifilm", ignoreCase = true) ||
                camera.name.contains("fuji", ignoreCase = true) -> BrandType.FUJIFILM
            vendorId == DJI_VENDOR_ID || camera.name.contains("dji", ignoreCase = true) -> BrandType.DJI
            camera.name.contains("panasonic", ignoreCase = true) -> BrandType.PANASONIC
            camera.name.contains("olympus", ignoreCase = true) -> BrandType.OLYMPUS
            else -> BrandType.OTHER
        }
    }

    private fun isUsbConnecting(state: ConnectionState = _connectionState.value): Boolean {
        return state is ConnectionState.Connecting && state.type == ConnectionType.USB
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.pixgo.app.USB_PERMISSION"
        private const val USB_PERMISSION_RECHECK_DELAY_MS = 1_200L
        private const val USB_DEVICE_RESCHEDULE_DELAY_MS = 800L
    }
}

internal fun resolveUsbMissingCameraReason(
    hasAnyUsbDevice: Boolean,
    diagnostics: com.pixgo.app.core.connection.usb.UsbConnectionDiagnostics?,
    language: AppLanguage = AppLanguage.ENGLISH
): String {
    return when {
        !hasAnyUsbDevice ->
            AppStrings.resolve(language, AppStringKey.CONNECTION_NO_USB_DEVICE)
        diagnostics != null && !diagnostics.supportsStillImageClass ->
            AppStrings.resolve(language, AppStringKey.CONNECTION_NO_PTP_INTERFACE)
        diagnostics != null && (diagnostics.bulkInEndpointCount == 0 || diagnostics.bulkOutEndpointCount == 0) ->
            AppStrings.resolve(language, AppStringKey.CONNECTION_BULK_INCOMPLETE)
        else ->
            AppStrings.resolve(language, AppStringKey.CONNECTION_NO_USB_CAMERA)
    }
}
