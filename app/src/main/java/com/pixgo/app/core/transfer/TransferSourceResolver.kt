package com.pixgo.app.core.transfer

import android.hardware.usb.UsbDevice
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionState
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toConnectionTypeOrNull
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.connection.usb.UsbMtpClient
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.logging.AppLogger
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferSourceResolver @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val usbMtpClient: UsbMtpClient,
    private val appLogger: AppLogger
) {
    suspend fun resolvePreferredDestinationFileNames(files: List<CameraFile>): List<String> {
        if (files.isEmpty()) return emptyList()
        if (files.size > MAX_USB_NAME_RESOLUTION_COUNT) {
            return files.map { it.name }
        }

        val needsUsbNameLookup = files.any { file ->
            isUsbLikeSource(file.path, file.sourceConnectionType) && isPlaceholderUsbFileName(file.name)
        }
        if (!needsUsbNameLookup) {
            return files.map { it.name }
        }

        val device = resolveUsbSourceDevice(
            files.firstOrNull()?.sourceCameraAddress.orEmpty()
        ) ?: return files.map { it.name }

        return files.map { file ->
            if (!isUsbLikeSource(file.path, file.sourceConnectionType) || !isPlaceholderUsbFileName(file.name)) {
                file.name
            } else {
                usbMtpClient.resolveDisplayName(device, file)?.takeIf { resolvedName ->
                    resolvedName.isNotBlank()
                } ?: file.name
            }
        }
    }

    suspend fun resolvePreferredDisplayName(file: CameraFile): String? {
        return resolvePreferredDestinationFileNames(listOf(file)).firstOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    internal fun currentSourceContext(): TransferSourceContext {
        val connectionType = currentConnectionType()
        val connectedAddress = currentConnectedState()
            ?.cameraInfo
            ?.address
            .orEmpty()
        return TransferSourceContext(
            connectionType = connectionType,
            connectionTypeLabel = connectionType.toStorageValue(),
            sourceCameraAddress = connectedAddress
        )
    }

    fun isLocalPath(path: String): Boolean = File(path).exists()

    suspend fun openInputStream(
        sourcePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String = ""
    ): InputStream? {
        appLogger.debug(
            "TransferSourceResolver",
            "Opening source stream type=${sourceConnectionType.ifBlank { "(active)" }} address=$sourceCameraAddress path=$sourcePath"
        )
        if (isLocalPath(sourcePath)) {
            return runCatching { FileInputStream(File(sourcePath)) }
                .onFailure { error ->
                    appLogger.error("TransferSourceResolver", "Unable to open local source: ${error.message}")
                }
                .getOrNull()
        }

        val resolvedConnectionType = sourceConnectionType.toConnectionTypeOrNull() ?: currentConnectionType()
        appLogger.debug(
            "TransferSourceResolver",
            "Resolved source stream connection=$resolvedConnectionType for path=$sourcePath"
        )

        return when (resolvedConnectionType) {
            ConnectionType.USB -> openUsbStream(sourcePath, sourceCameraAddress)
            ConnectionType.FTP -> {
                appLogger.warning(
                    "TransferSourceResolver",
                    "FTP receive files stay in the phone-side receive workflow and cannot be reopened from the camera connection layer."
                )
                null
            }
            null -> {
                appLogger.warning("TransferSourceResolver", "No available connection type for source $sourcePath")
                null
            }
        }
    }

    suspend fun openPartialInputStream(
        sourcePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String = "",
        offset: Long = 0L,
        maxBytes: Int = 65536,
        sourceSize: Long = 0L,
        operationTimeoutMs: Long = UsbMtpClient.DEFAULT_PARTIAL_READ_TIMEOUT_MS,
        lockTimeoutMs: Long = UsbMtpClient.DEFAULT_LOCK_ACQUIRE_TIMEOUT_MS,
        allowMtpDeviceFallback: Boolean = true,
        allowFullObjectFallback: Boolean = true
    ): InputStream? {
        if (!isUsbLikeSource(sourcePath, sourceConnectionType)) {
            appLogger.debug(
                "TransferSourceResolver",
                "openPartialInputStream: not USB source path=$sourcePath type=$sourceConnectionType"
            )
            return null
        }

        val device = resolveUsbSourceDevice(sourceCameraAddress)
        if (device == null) {
            appLogger.warning(
                "TransferSourceResolver",
                "openPartialInputStream: no USB device found for path=$sourcePath address=$sourceCameraAddress"
            )
            return null
        }

        if (!usbMtpClient.supportsPartialObjectReads(device) && !allowMtpDeviceFallback) {
            appLogger.debug(
                "TransferSourceResolver",
                "openPartialInputStream: skipping unsupported GetPartialObject for ${device.deviceName} path=$sourcePath"
            )
            return null
        }

        appLogger.debug(
            "TransferSourceResolver",
            "Opening USB partial stream from ${device.deviceName} for $sourcePath offset=$offset maxBytes=$maxBytes"
        )

        val result = usbMtpClient.readPartialObject(
            device = device,
            file = CameraFile(
                name = sourcePath.substringAfterLast('/'),
                path = sourcePath,
                size = sourceSize.coerceAtLeast(0L),
                type = FileManager.determineFileType(sourcePath),
                modifiedTime = 0L
            ),
            offset = offset,
            maxBytes = maxBytes,
            operationTimeoutMs = operationTimeoutMs,
            lockTimeoutMs = lockTimeoutMs,
            allowMtpDeviceFallback = allowMtpDeviceFallback,
            allowFullObjectFallback = allowFullObjectFallback
        )

        if (result == null) {
            appLogger.debug(
                "TransferSourceResolver",
                "openPartialInputStream: readPartialObject returned null for path=$sourcePath"
            )
            return null
        }

        return ByteArrayInputStream(result)
    }

    suspend fun openThumbnailStream(
        sourcePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String = ""
    ): InputStream? {
        if (!isUsbLikeSource(sourcePath, sourceConnectionType)) {
            appLogger.warning("TransferSourceResolver", "openThumbnailStream: not USB source path=$sourcePath type=$sourceConnectionType")
            return null
        }

        val device = resolveUsbSourceDevice(sourceCameraAddress)
        if (device == null) {
            appLogger.warning("TransferSourceResolver", "openThumbnailStream: no USB device found for path=$sourcePath address=$sourceCameraAddress")
            return null
        }
        appLogger.debug(
            "TransferSourceResolver",
            "Opening USB thumbnail stream from ${device.deviceName} for $sourcePath"
        )
        val result = usbMtpClient.readThumbnail(
            device = device,
            file = CameraFile(
                name = sourcePath.substringAfterLast('/'),
                path = sourcePath,
                size = 0L,
                type = FileManager.determineFileType(sourcePath),
                modifiedTime = 0L
            )
        )
        if (result == null) {
            appLogger.warning("TransferSourceResolver", "openThumbnailStream: readThumbnail returned null for path=$sourcePath")
        }
        return result
    }

    suspend fun copySourceToDestination(
        sourcePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String = "",
        destinationPath: String,
        expectedSize: Long = 0L,
        onBytesCopied: (Long) -> Unit = {},
        shouldCancel: () -> Boolean = { false }
    ): Boolean? {
        if (isLocalPath(sourcePath)) {
            return null
        }

        val resolvedConnectionType = sourceConnectionType.toConnectionTypeOrNull() ?: currentConnectionType()
        if (isUsbLikeSource(sourcePath, resolvedConnectionType?.toStorageValue().orEmpty())) {
            return copyUsbSourceToDestination(
                sourcePath = sourcePath,
                sourceCameraAddress = sourceCameraAddress,
                destinationPath = destinationPath,
                expectedSize = expectedSize,
                onBytesCopied = onBytesCopied,
                shouldCancel = shouldCancel
            )
        }

        return null
    }

    suspend fun deleteSource(file: CameraFile): Boolean? {
        if (isLocalPath(file.path)) {
            return null
        }

        val resolvedConnectionType = file.sourceConnectionType.toConnectionTypeOrNull() ?: currentConnectionType()
        if (isUsbLikeSource(file.path, resolvedConnectionType?.toStorageValue().orEmpty())) {
            val device = resolveUsbSourceDevice(file.sourceCameraAddress) ?: return false
            return usbMtpClient.deleteFile(device, file)
        }

        return null
    }

    private suspend fun openUsbStream(sourcePath: String, sourceCameraAddress: String): InputStream? {
        val device = resolveUsbSourceDevice(sourceCameraAddress)
        if (device == null) {
            return null
        }

        appLogger.debug(
            "TransferSourceResolver",
            "Opening USB stream from ${device.deviceName} for $sourcePath"
        )
        return usbMtpClient.readFile(
            device = device,
            file = CameraFile(
                name = sourcePath.substringAfterLast('/'),
                path = sourcePath,
                size = 0L,
                type = FileManager.determineFileType(sourcePath),
                modifiedTime = 0L
            )
        )
    }

    private suspend fun copyUsbSourceToDestination(
        sourcePath: String,
        sourceCameraAddress: String,
        destinationPath: String,
        expectedSize: Long,
        onBytesCopied: (Long) -> Unit,
        shouldCancel: () -> Boolean
    ): Boolean {
        val device = resolveUsbSourceDevice(sourceCameraAddress) ?: return false

        appLogger.debug(
            "TransferSourceResolver",
            "Copying USB source directly from ${device.deviceName} path=$sourcePath to $destinationPath"
        )
        return usbMtpClient.downloadFile(
            device = device,
            file = CameraFile(
                name = sourcePath.substringAfterLast('/'),
                path = sourcePath,
                size = expectedSize.coerceAtLeast(0L),
                type = FileManager.determineFileType(sourcePath),
                modifiedTime = 0L
            ),
            destinationPath = destinationPath,
            onBytesCopied = onBytesCopied,
            shouldCancel = shouldCancel
        )
    }

    private fun resolveUsbSourceDevice(sourceCameraAddress: String): UsbDevice? {
        val device = (currentConnectedState()?.device as? UsbDevice) ?: usbMtpClient.findCameraDevice()
        if (device == null) {
            appLogger.warning("TransferSourceResolver", "USB source requested without an available camera device")
            return null
        }

        val resolvedUsbAddress = (currentConnectedState()
            ?.takeIf { connectedState -> connectedState.type == ConnectionType.USB }
            ?.cameraInfo
            ?.address)
            .orEmpty()
            .ifBlank { device.deviceName.orEmpty() }
        if (
            sourceCameraAddress.isNotBlank() &&
            resolvedUsbAddress.isNotBlank() &&
            !sourceCameraAddress.trim().equals(resolvedUsbAddress.trim(), ignoreCase = true)
        ) {
            appLogger.warning(
                "TransferSourceResolver",
                "USB source address changed from $sourceCameraAddress to $resolvedUsbAddress; using the active camera after reconnect."
            )
        }

        return device
    }

    private fun isUsbLikeSource(sourcePath: String, sourceConnectionType: String): Boolean {
        val resolvedConnectionType = sourceConnectionType.toConnectionTypeOrNull() ?: currentConnectionType()
        return resolvedConnectionType == ConnectionType.USB ||
            sourcePath.startsWith("mtp/", ignoreCase = true) ||
            sourcePath.startsWith("ptp/", ignoreCase = true) ||
            sourcePath.startsWith("usbms/", ignoreCase = true)
    }

    private fun isPlaceholderUsbFileName(fileName: String): Boolean {
        return PLACEHOLDER_USB_FILE_NAME.matches(fileName.trim())
    }

    private fun currentConnectedState(): ConnectionState.Connected? {
        return connectionManager.connectionState.value as? ConnectionState.Connected
    }

    private fun currentConnectionType(): ConnectionType? {
        return when (val state = connectionManager.connectionState.value) {
            is ConnectionState.Connected -> state.type
            is ConnectionState.Connecting -> state.type
            else -> null
        }
    }



    fun resolveBrandType(vendorId: Int, cameraName: String): com.pixgo.app.core.connection.BrandType {
        return when {

            vendorId == 0x054C || cameraName.contains("sony", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.SONY

            vendorId == 0x04A9 || cameraName.contains("canon", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.CANON

            vendorId == 0x04B0 || cameraName.contains("nikon", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.NIKON

            vendorId == 0x04CB || cameraName.contains("fujifilm", ignoreCase = true) ||
                cameraName.contains("fuji", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.FUJIFILM

            vendorId == 0x2CA3 || cameraName.contains("dji", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.DJI

            cameraName.contains("panasonic", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.PANASONIC

            cameraName.contains("olympus", ignoreCase = true) ->
                com.pixgo.app.core.connection.BrandType.OLYMPUS

            else -> com.pixgo.app.core.connection.BrandType.OTHER
        }
    }

    private companion object {
        private val PLACEHOLDER_USB_FILE_NAME = Regex("""object_\d+\.[A-Za-z0-9]+""")
        private const val MAX_USB_NAME_RESOLUTION_COUNT = 512
    }
}

internal data class TransferSourceContext(
    val connectionType: ConnectionType?,
    val connectionTypeLabel: String,
    val sourceCameraAddress: String
)

internal fun resolvePersistedSourceCameraAddress(
    currentType: ConnectionType?,
    connectedAddress: String,
    fallbackCameraIp: String,
    fallbackCameraPort: Int
): String {
    return if (currentType == ConnectionType.USB) connectedAddress.trim() else ""
}

internal fun resolvePlayableMediaUri(
    sourcePath: String,
    sourceConnectionType: String,
    sourceCameraAddress: String
): String {
    val trimmedPath = sourcePath.trim()
    if (trimmedPath.isBlank()) {
        return ""
    }

    if (trimmedPath.startsWith("http://", ignoreCase = true) || trimmedPath.startsWith("https://", ignoreCase = true)) {
        return trimmedPath
    }

    val localFile = File(trimmedPath)
    if (localFile.exists()) {
        return localFile.toURI().toString()
    }

    return trimmedPath
}
