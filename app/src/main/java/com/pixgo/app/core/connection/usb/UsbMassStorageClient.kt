package com.pixgo.app.core.connection.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.FileManager.Companion.determineFileType
import com.pixgo.app.core.logging.AppLogger
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import me.jahnen.libaums.core.UsbMassStorageDevice
import me.jahnen.libaums.core.fs.FileSystem
import me.jahnen.libaums.core.fs.UsbFile
import me.jahnen.libaums.core.fs.UsbFileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class UsbMassStorageClient(
    private val context: Context,
    private val appLogger: AppLogger
) {
    private val operationMutex = Mutex()

    private val usbManager by lazy {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }

    fun canBrowse(device: UsbDevice): Boolean {
        val diagnostics = UsbConnectionInspector.inspect(
            device = device,
            permissionGranted = usbManager.hasPermission(device)
        )
        return diagnostics.supportsMassStorageClass &&
            diagnostics.bulkInEndpointCount > 0 &&
            diagnostics.bulkOutEndpointCount > 0
    }

    fun isMassStoragePath(path: String): Boolean {
        return parseUsbMassStoragePath(path) != null
    }

    suspend fun browseFiles(
        device: UsbDevice,
        fileTypeFilter: FileType? = null,
        onPartialResult: (List<CameraFile>) -> Unit = {}
    ): List<CameraFile> = withContext(Dispatchers.IO) {
        operationMutex.withLock {
            browseFilesLocked(device, fileTypeFilter, onPartialResult)
        }
    }

    suspend fun readFile(
        device: UsbDevice,
        file: CameraFile
    ): InputStream? = withContext(Dispatchers.IO) {
        val tempFile = kotlin.runCatching {
            File.createTempFile(
                "pixgo-usbms-",
                file.name.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" } ?: ".bin",
                context.cacheDir
            )
        }.onFailure { error ->
            appLogger.error("UsbMassStorageClient", "Failed to create temp USB mass-storage file: ${error.message}")
        }.getOrNull() ?: return@withContext null

        val copied = downloadFile(
            device = device,
            file = file,
            destinationPath = tempFile.absolutePath
        )
        if (!copied || !tempFile.exists() || tempFile.length() <= 0L) {
            tempFile.delete()
            return@withContext null
        }

        object : FileInputStream(tempFile) {
            override fun close() {
                super.close()
                tempFile.delete()
            }
        }
    }

    suspend fun downloadFile(
        device: UsbDevice,
        file: CameraFile,
        destinationPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val parsedPath = parseUsbMassStoragePath(file.path) ?: return@withContext false
        operationMutex.withLock {
            copyFileLocked(
                device = device,
                parsedPath = parsedPath,
                destinationPath = destinationPath,
                expectedSize = file.size
            )
        }
    }

    private fun browseFilesLocked(
        device: UsbDevice,
        fileTypeFilter: FileType?,
        onPartialResult: (List<CameraFile>) -> Unit
    ): List<CameraFile> {
        if (!usbManager.hasPermission(device)) {
            appLogger.warning("UsbMassStorageClient", "Missing USB permission for mass-storage browse: ${device.deviceName}")
            return emptyList()
        }

        val storageDevices = massStorageDevicesFor(device)
        if (storageDevices.isEmpty()) {
            appLogger.warning("UsbMassStorageClient", "No USB mass-storage device wrapper available for ${device.deviceName}")
            return emptyList()
        }

        val files = mutableListOf<CameraFile>()
        var partitionIndex = 0
        var lastPublishedCount = 0
        var lastPublishedAt = 0L
        fun publishProgress(force: Boolean = false) {
            if (files.isEmpty() || files.size == lastPublishedCount) return
            val now = System.currentTimeMillis()
            val enoughNewItems = files.size - lastPublishedCount >= USB_MS_PROGRESS_BATCH_SIZE
            val enoughTimeElapsed = now - lastPublishedAt >= USB_MS_PROGRESS_INTERVAL_MS
            if (!force && !enoughNewItems && !enoughTimeElapsed) return
            lastPublishedCount = files.size
            lastPublishedAt = now
            onPartialResult(files.sortedByDescending { it.modifiedTime })
        }

        for ((storageDeviceIndex, storageDevice) in storageDevices.withIndex()) {
            try {
                appLogger.info(
                    "UsbMassStorageClient",
                    "Opening USB mass-storage device ${storageDevice.usbDevice.deviceName} index=$storageDeviceIndex"
                )
                storageDevice.init()
                for (partition in storageDevice.partitions) {
                    val fileSystem = runCatching { partition.fileSystem }
                        .onFailure { error ->
                            appLogger.error(
                                "UsbMassStorageClient",
                                "Unable to open mass-storage filesystem on partition $partitionIndex: ${error.message}"
                            )
                        }
                        .getOrNull()
                    if (fileSystem == null) {
                        partitionIndex += 1
                        continue
                    }

                    val rootDirectory = fileSystem.rootDirectory
                    val volumeLabel = partition.volumeLabel.takeIf { it.isNotBlank() }
                        ?: fileSystem.volumeLabel.takeIf { it.isNotBlank() }
                        ?: "USB Storage ${partitionIndex + 1}"
                    val filesBefore = files.size
                    collectMassStorageFiles(
                        root = rootDirectory,
                        partitionIndex = partitionIndex,
                        volumeLabel = volumeLabel,
                        files = files,
                        fileTypeFilter = fileTypeFilter,
                        publishProgress = ::publishProgress
                    )
                    appLogger.info(
                        "UsbMassStorageClient",
                        "Mass-storage partition $partitionIndex ($volumeLabel) added ${files.size - filesBefore} media files"
                    )
                    publishProgress(force = true)
                    partitionIndex += 1
                }
            } catch (error: Exception) {
                appLogger.error("UsbMassStorageClient", "Mass-storage browse failed: ${error.message}")
            } finally {
                runCatching { storageDevice.close() }
            }
        }

        return files.sortedByDescending { it.modifiedTime }
    }

    private fun collectMassStorageFiles(
        root: UsbFile,
        partitionIndex: Int,
        volumeLabel: String,
        files: MutableList<CameraFile>,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ) {
        val visitedPaths = mutableSetOf<String>()
        val rootChildren = runCatching { root.listFiles().orEmpty().toList() }
            .onFailure { error ->
                appLogger.error("UsbMassStorageClient", "Unable to list USB storage root: ${error.message}")
            }
            .getOrDefault(emptyList())
        val prioritizedRoots = rootChildren
            .filter { it.isDirectory }
            .sortedWith(compareByDescending<UsbFile> { massStorageDirectoryPriority(it.name) }.thenBy { it.name })
        val scanRoots = prioritizedRoots.filter { massStorageDirectoryPriority(it.name) >= MEDIA_ROOT_PRIORITY }
            .ifEmpty { prioritizedRoots.ifEmpty { listOf(root) } }

        scanRoots.forEach { scanRoot ->
            val initialSegments = if (scanRoot.isRoot) emptyList() else listOf(scanRoot.name)
            collectMassStorageFilesRecursive(
                usbFile = scanRoot,
                partitionIndex = partitionIndex,
                volumeLabel = volumeLabel,
                parentSegments = initialSegments.filter { it.isNotBlank() },
                visitedPaths = visitedPaths,
                files = files,
                fileTypeFilter = fileTypeFilter,
                depth = 0,
                publishProgress = publishProgress
            )
        }
    }

    private fun collectMassStorageFilesRecursive(
        usbFile: UsbFile,
        partitionIndex: Int,
        volumeLabel: String,
        parentSegments: List<String>,
        visitedPaths: MutableSet<String>,
        files: MutableList<CameraFile>,
        depth: Int,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ) {
        if (depth > MAX_USB_MS_DEPTH) return
        val absolutePath = usbFile.absolutePath.orEmpty()
        if (absolutePath.isNotBlank() && !visitedPaths.add(absolutePath)) return

        if (!usbFile.isDirectory) {
            addMassStorageMediaFile(
                usbFile = usbFile,
                partitionIndex = partitionIndex,
                volumeLabel = volumeLabel,
                parentSegments = parentSegments,
                fileTypeFilter = fileTypeFilter,
                files = files
            )
            publishProgress(false)
            return
        }

        val children = runCatching { usbFile.listFiles().orEmpty().toList() }
            .onFailure { error ->
                appLogger.error(
                    "UsbMassStorageClient",
                    "Unable to list USB directory ${usbFile.absolutePath}: ${error.message}"
                )
            }
            .getOrDefault(emptyList())

        children
            .sortedWith(
                compareByDescending<UsbFile> {
                    if (it.isDirectory) massStorageDirectoryPriority(it.name) else 0
                }.thenByDescending { it.lastModified() }.thenBy { it.name }
            )
            .forEach { child ->
                val childName = child.name.orEmpty()
                if (childName.isBlank() || shouldSkipMassStorageEntry(childName)) return@forEach
                if (child.isDirectory) {
                    collectMassStorageFilesRecursive(
                        usbFile = child,
                        partitionIndex = partitionIndex,
                        volumeLabel = volumeLabel,
                        parentSegments = parentSegments + childName,
                        visitedPaths = visitedPaths,
                        files = files,
                        depth = depth + 1,
                        fileTypeFilter = fileTypeFilter,
                        publishProgress = publishProgress
                    )
                } else {
                    addMassStorageMediaFile(
                        usbFile = child,
                        partitionIndex = partitionIndex,
                        volumeLabel = volumeLabel,
                        parentSegments = parentSegments,
                        fileTypeFilter = fileTypeFilter,
                        files = files
                    )
                    publishProgress(false)
                }
            }
    }

    private fun addMassStorageMediaFile(
        usbFile: UsbFile,
        partitionIndex: Int,
        volumeLabel: String,
        parentSegments: List<String>,
        fileTypeFilter: FileType?,
        files: MutableList<CameraFile>
    ) {
        val fileName = usbFile.name.orEmpty()
        if (!isSupportedUsbMediaName(fileName)) return
        val fileType = determineFileType(fileName)
        if (fileTypeFilter != null && fileType != fileTypeFilter) return

        val relativeSegments = (parentSegments + fileName).filter { it.isNotBlank() }
        val relativeDirectory = parentSegments.filter { it.isNotBlank() }.joinToString("/")
        val virtualPath = buildUsbMassStorageVirtualPath(partitionIndex, relativeSegments)
        files += CameraFile(
            name = fileName,
            path = virtualPath,
            size = usbFile.length.coerceAtLeast(0L),
            type = fileType,
            modifiedTime = normalizeUsbFileTimestamp(usbFile.lastModified()),
            thumbnailUri = virtualPath,
            directory = buildDisplayDirectory(volumeLabel, relativeDirectory)
        )
    }

    private fun copyFileLocked(
        device: UsbDevice,
        parsedPath: UsbMassStoragePath,
        destinationPath: String,
        expectedSize: Long
    ): Boolean {
        if (!usbManager.hasPermission(device)) {
            appLogger.warning("UsbMassStorageClient", "Missing USB permission for mass-storage copy: ${device.deviceName}")
            return false
        }

        val destinationFile = File(destinationPath)
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(
            destinationFile.parentFile ?: context.cacheDir,
            "${destinationFile.name}.pixgo-part"
        )
        tempFile.delete()

        val storageDevices = massStorageDevicesFor(device)

        var partitionIndex = 0
        for (storageDevice in storageDevices) {
            try {
                storageDevice.init()
                for (partition in storageDevice.partitions) {
                    val fileSystem = runCatching { partition.fileSystem }.getOrNull()
                    val rootDirectory = fileSystem?.rootDirectory
                    if (partitionIndex == parsedPath.partitionIndex && fileSystem != null && rootDirectory != null) {
                        val sourceFile = findUsbFile(rootDirectory, parsedPath.relativeSegments)
                        if (sourceFile == null || sourceFile.isDirectory) {
                            appLogger.error(
                                "UsbMassStorageClient",
                                "USB mass-storage source not found: ${parsedPath.relativeSegments.joinToString("/")}"
                            )
                            tempFile.delete()
                            return false
                        }
                        return copyUsbFileToLocalFile(
                            sourceFile = sourceFile,
                            fileSystem = fileSystem,
                            destinationFile = destinationFile,
                            tempFile = tempFile,
                            expectedSize = expectedSize
                        )
                    }
                    partitionIndex += 1
                }
            } catch (error: Exception) {
                appLogger.error("UsbMassStorageClient", "Mass-storage copy failed: ${error.message}")
            } finally {
                runCatching { storageDevice.close() }
            }
        }
        tempFile.delete()
        return false
    }

    private fun massStorageDevicesFor(device: UsbDevice): List<UsbMassStorageDevice> {
        val storageDevices = runCatching {
            UsbMassStorageDevice.getMassStorageDevices(context).toList()
        }.onFailure { error ->
            appLogger.error("UsbMassStorageClient", "Unable to scan USB mass-storage devices: ${error.message}")
        }.getOrDefault(emptyList())

        return storageDevices.filter { storageDevice ->
            sameUsbDevice(storageDevice.usbDevice, device)
        }
    }

    private fun sameUsbDevice(
        candidate: UsbDevice,
        expected: UsbDevice
    ): Boolean {
        if (candidate.deviceName == expected.deviceName) return true

        val candidateSerial = runCatching { candidate.serialNumber }.getOrNull()
        val expectedSerial = runCatching { expected.serialNumber }.getOrNull()
        if (
            !candidateSerial.isNullOrBlank() &&
            !expectedSerial.isNullOrBlank() &&
            candidateSerial == expectedSerial
        ) {
            return true
        }

        return candidate.vendorId == expected.vendorId &&
            candidate.productId == expected.productId &&
            candidate.interfaceCount == expected.interfaceCount
    }

    private fun copyUsbFileToLocalFile(
        sourceFile: UsbFile,
        fileSystem: FileSystem,
        destinationFile: File,
        tempFile: File,
        expectedSize: Long
    ): Boolean {
        return try {
            UsbFileInputStream(sourceFile).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, fileSystem.chunkSize.coerceAtLeast(DEFAULT_COPY_BUFFER_SIZE))
                    output.flush()
                }
            }
            if (expectedSize > 0L && tempFile.length() < expectedSize) {
                appLogger.error(
                    "UsbMassStorageClient",
                    "USB mass-storage copy incomplete: ${tempFile.length()}/$expectedSize bytes"
                )
                tempFile.delete()
                return false
            }
            if (destinationFile.exists()) {
                destinationFile.delete()
            }
            if (!tempFile.renameTo(destinationFile)) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(destinationFile).use { output ->
                        input.copyTo(output)
                    }
                }
                tempFile.delete()
            }
            val success = destinationFile.exists() && destinationFile.length() > 0L
            if (success) {
                appLogger.info(
                    "UsbMassStorageClient",
                    "USB mass-storage copy completed: ${destinationFile.name} (${destinationFile.length()} bytes)"
                )
            } else {
                destinationFile.delete()
                appLogger.error("UsbMassStorageClient", "USB mass-storage copy produced an invalid destination")
            }
            success
        } catch (error: Exception) {
            tempFile.delete()
            appLogger.error("UsbMassStorageClient", "USB mass-storage stream copy failed: ${error.message}")
            false
        }
    }

    private fun findUsbFile(rootDirectory: UsbFile, relativeSegments: List<String>): UsbFile? {
        var current = rootDirectory
        relativeSegments.forEach { segment ->
            val next = runCatching {
                current.listFiles().orEmpty().firstOrNull { child ->
                    child.name.equals(segment, ignoreCase = false)
                } ?: current.listFiles().orEmpty().firstOrNull { child ->
                    child.name.equals(segment, ignoreCase = true)
                }
            }.onFailure { error ->
                appLogger.error("UsbMassStorageClient", "Unable to resolve USB path segment $segment: ${error.message}")
            }.getOrNull() ?: return null
            current = next
        }
        return current
    }

    private companion object {
        private const val MAX_USB_MS_DEPTH = 8
        private const val USB_MS_PROGRESS_BATCH_SIZE = 24
        private const val USB_MS_PROGRESS_INTERVAL_MS = 1_000L
        private const val MEDIA_ROOT_PRIORITY = 700
        private const val DEFAULT_COPY_BUFFER_SIZE = 512 * 1024
    }
}

internal data class UsbMassStoragePath(
    val partitionIndex: Int,
    val relativeSegments: List<String>
)

internal fun buildUsbMassStorageVirtualPath(
    partitionIndex: Int,
    relativeSegments: List<String>
): String {
    return (listOf("usbms", partitionIndex.toString()) + relativeSegments.map(::sanitizeUsbMassStoragePathSegment))
        .joinToString("/")
}

internal fun parseUsbMassStoragePath(path: String): UsbMassStoragePath? {
    val segments = path.trim().split('/').filter { it.isNotBlank() }
    if (segments.size < 3 || !segments.first().equals("usbms", ignoreCase = true)) return null
    val partitionIndex = segments.getOrNull(1)?.toIntOrNull() ?: return null
    if (partitionIndex < 0) return null
    return UsbMassStoragePath(
        partitionIndex = partitionIndex,
        relativeSegments = segments.drop(2)
    )
}

internal fun normalizeUsbFileTimestamp(rawValue: Long): Long {
    if (rawValue <= 0L) return 0L
    return if (rawValue < 1_000_000_000_000L) rawValue * 1000L else rawValue
}

internal fun massStorageDirectoryPriority(name: String): Int {
    val normalizedName = name.trim().uppercase()
    return when {
        mtpBrowseDirectoryDateKey(name) > 0 -> 1000
        normalizedName == "DCIM" -> 950
        Regex("""\d{3}[A-Z0-9_]{5}""").matches(normalizedName) -> 900
        normalizedName == "PRIVATE" || normalizedName == "MP_ROOT" ||
            normalizedName == "M4ROOT" || normalizedName == "CLIP" || normalizedName == "VIDEO" ||
            normalizedName == "MEDIA" || normalizedName == "DJI" ||
            normalizedName == "MOVIE" || normalizedName == "MOVIES" -> 700
        normalizedName == "MISC" || normalizedName == "AVF_INFO" -> 100
        normalizedName.isBlank() -> 0
        else -> 400
    }
}

internal fun shouldSkipMassStorageEntry(name: String): Boolean {
    val normalizedName = name.trim().uppercase()
    return normalizedName.startsWith(".") ||
        normalizedName == "SYSTEM VOLUME INFORMATION" ||
        normalizedName == "\$RECYCLE.BIN" ||
        normalizedName == "LOST.DIR" ||
        normalizedName == "ANDROID"
}

private fun sanitizeUsbMassStoragePathSegment(rawValue: String): String {
    return rawValue.trim().replace('/', '_')
}
