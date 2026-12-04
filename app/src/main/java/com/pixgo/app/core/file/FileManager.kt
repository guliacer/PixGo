package com.pixgo.app.core.file

import android.hardware.usb.UsbDevice
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.pixgo.app.core.connection.ConnectionType
import com.pixgo.app.core.connection.toStorageValue
import com.pixgo.app.core.connection.usb.UsbMtpClient
import com.pixgo.app.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

@Stable
sealed class FileType(val extension: String, val displayName: String) {
    data object JPEG : FileType("jpg", "JPEG")
    data object RAW : FileType("arw", "RAW")
    data object VIDEO : FileType("mp4", "Video")
    data object OTHER : FileType("", "Other")
}

@Immutable
data class CameraFile(
    val name: String,
    val path: String,
    val size: Long,
    val type: FileType,
    val modifiedTime: Long,
    val thumbnailUri: String? = null,
    val directory: String = "",
    val isDirectory: Boolean = false,
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = "",
    val sourceObjectId: String = "",
    val contentHash: String = "",
    val imageWidth: Int = 0,
    val imageHeight: Int = 0
) {
    val displaySize: String
        get() = when {
            size >= 1_073_741_824 -> "%.1f GB".format(size / 1_073_741_824.0)
            size >= 1_048_576 -> "%.1f MB".format(size / 1_048_576.0)
            size >= 1_024 -> "%.1f KB".format(size / 1_024.0)
            else -> "$size B"
        }
}

enum class ViewMode {
    LIST,
    GRID,
    TIMELINE,
    SIZE_SORT,
    WATERFALL,
}

class FileManager(
    private val usbMtpClient: UsbMtpClient,
    private val appLogger: AppLogger
) {
    private data class BrowseSource(
        val connectionType: ConnectionType,
        val cameraAddress: String
    )

    private val _files = MutableStateFlow<List<CameraFile>>(emptyList())
    val files: StateFlow<List<CameraFile>> = _files.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    suspend fun browseFiles(
        cameraId: String,
        connectionType: ConnectionType,
        device: Any? = null,
        fileTypeFilter: FileType? = null,
        forceRefresh: Boolean = false,
        onPartialResult: (List<CameraFile>) -> Unit = {}
    ): List<CameraFile> {
        _isLoading.value = true
        appLogger.info(
            "FileManager",
            "browseFiles: cameraId=$cameraId connectionType=$connectionType device=${device?.let { "${it::class.simpleName}@${(it as? UsbDevice)?.deviceName}" } ?: "null"} forceRefresh=$forceRefresh"
        )

        return try {
            var lastPublishedPartial = emptyList<CameraFile>()
            fun publishPartial(remoteFiles: List<CameraFile>, browseSource: BrowseSource) {
                val normalizedPartial = normalizeBrowseFiles(remoteFiles, browseSource)
                    .filter { matchesFileTypeFilter(it, fileTypeFilter) }
                if (normalizedPartial.isNotEmpty()) {
                    lastPublishedPartial = normalizedPartial
                    _files.value = normalizedPartial
                    onPartialResult(normalizedPartial)
                }
            }

            val (remoteFiles, browseSource) = withContext(Dispatchers.IO) {
                when (connectionType) {
                    ConnectionType.USB -> {
                        if (device is UsbDevice) {
                            val source = BrowseSource(
                                connectionType = ConnectionType.USB,
                                cameraAddress = cameraId.ifBlank { device.deviceName.orEmpty() }
                            )
                            usbMtpClient.browseFiles(device, fileTypeFilter) { partialFiles ->
                                publishPartial(partialFiles, source)
                            } to source
                        } else {
                            emptyList<CameraFile>() to BrowseSource(
                                connectionType = ConnectionType.USB,
                                cameraAddress = cameraId
                            )
                        }
                    }

                    ConnectionType.FTP -> emptyList<CameraFile>() to BrowseSource(
                        connectionType = ConnectionType.FTP,
                        cameraAddress = cameraId
                    )
                }
            }

            val normalizedFiles = normalizeBrowseFiles(remoteFiles, browseSource)
                .filter { matchesFileTypeFilter(it, fileTypeFilter) }
            val finalFiles = normalizedFiles.ifEmpty { lastPublishedPartial }
            logBrowseSummary(finalFiles, browseSource)
            _files.value = finalFiles
            finalFiles
        } finally {
            _isLoading.value = false
        }
    }

    private fun normalizeBrowseFiles(
        remoteFiles: List<CameraFile>,
        browseSource: BrowseSource
    ): List<CameraFile> {
        return remoteFiles.map { file ->
            val directory = file.directory.ifBlank {
                file.path.substringBeforeLast("/", "")
                    .takeUnless { it == file.path }
                    .orEmpty()
            }
            file.copy(
                directory = directory,
                sourceConnectionType = browseSource.connectionType.toStorageValue(),
                sourceCameraAddress = browseSource.cameraAddress
            )
        }
    }

    private fun matchesFileTypeFilter(file: CameraFile, fileTypeFilter: FileType?): Boolean {
        return fileTypeFilter == null || file.type == fileTypeFilter
    }

    private fun logBrowseSummary(
        files: List<CameraFile>,
        browseSource: BrowseSource
    ) {
        val rawSamples = files.filter { it.type == FileType.RAW }.take(5).joinToString { it.name }
        val videoSamples = files.filter { it.type == FileType.VIDEO }.take(5).joinToString { it.name }
        appLogger.info(
            "FileManager",
            "browseFiles result: connectionType=${browseSource.connectionType} camera=${browseSource.cameraAddress} " +
                "total=${files.size} jpeg=${files.count { it.type == FileType.JPEG }} " +
                "raw=${files.count { it.type == FileType.RAW }} video=${files.count { it.type == FileType.VIDEO }} " +
                "other=${files.count { it.type == FileType.OTHER }} " +
                "rawSamples=${rawSamples.ifBlank { "none" }} videoSamples=${videoSamples.ifBlank { "none" }}"
        )
    }

    fun filterFiles(files: List<CameraFile>, type: FileType? = null): List<CameraFile> {
        return if (type != null) files.filter { it.type == type } else files
    }

    fun sortFiles(files: List<CameraFile>, by: SortBy, ascending: Boolean = false): List<CameraFile> {



        fun mtpHandleKey(file: CameraFile): Int {
            val path = file.path
            if (!path.startsWith("mtp/", ignoreCase = true) &&
                !path.startsWith("ptp/", ignoreCase = true)
            ) {
                return Int.MIN_VALUE
            }
            return path
                .removePrefix("mtp/")
                .removePrefix("MTP/")
                .removePrefix("ptp/")
                .removePrefix("PTP/")
                .substringBefore('/')
                .toIntOrNull()
                ?: Int.MIN_VALUE
        }

        val sorted = when (by) {
            SortBy.NAME -> files.sortedWith(
                compareBy<CameraFile> { it.name.lowercase() }
                    .thenByDescending { mtpHandleKey(it) }
            )
            SortBy.SIZE -> files.sortedWith(
                compareBy<CameraFile> { it.size }
                    .thenByDescending { mtpHandleKey(it) }
            )
            SortBy.TIME -> files.sortedWith(
                compareBy<CameraFile> { it.modifiedTime }
                    .thenBy { mtpHandleKey(it) }
            )
            SortBy.TYPE -> files.sortedWith(
                compareBy<CameraFile> { it.type.displayName }
                    .thenByDescending { mtpHandleKey(it) }
            )
        }
        return if (ascending) sorted else sorted.reversed()
    }

    fun clearCache(cameraId: String? = null) {
        _files.value = emptyList()
    }

    companion object {


        fun determineFileType(fileName: String): FileType {
            return when (fileName.substringAfterLast('.', "").lowercase()) {

                "jpg", "jpeg", "png", "gif", "bmp", "webp", "tif", "tiff", "heic", "heif" -> FileType.JPEG



                "arw", "srf", "sr2",

                "cr2", "cr3", "crw",

                "nef", "nrw",

                "raf",

                "orf", "ori",

                "rw2",

                "pef",

                "rwl",

                "x3f",

                "3fr", "fff",

                "iiq",

                "mrw",

                "srw",

                "erf",

                "kdc", "dcr",

                "mef", "mos",

                "r3d",

                "dng", "raw", "arq"
                -> FileType.RAW


                "mp4", "m4v", "mov", "avi",
                "mxf", "lrf", "lrv",
                "mkv", "webm",
                "3gp", "3g2",
                "flv", "wmv",
                "ts", "mts", "m2ts", "m2t",
                "vob", "mpg", "mpeg", "mpv", "m1v", "m2v",
                "asf", "divx", "f4v", "ogv", "rm", "rmvb", "vob",
                "mod", "tod",
                "insv", "insp",
                "mp", "mpe", "mpeg4",
                "qt",
                "dv", "hdv",
                "braw"
                -> FileType.VIDEO

                else -> FileType.OTHER
            }
        }
    }
}

enum class SortBy {
    NAME, SIZE, TIME, TYPE
}

internal fun nextSortAscending(
    currentSort: SortBy,
    requestedSort: SortBy,
    currentAscending: Boolean
): Boolean {
    return if (currentSort == requestedSort) !currentAscending else false
}
