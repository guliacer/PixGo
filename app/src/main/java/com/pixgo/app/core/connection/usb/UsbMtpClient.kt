package com.pixgo.app.core.connection.usb

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.mtp.MtpConstants
import android.mtp.MtpDevice
import android.mtp.MtpObjectInfo
import android.net.Uri
import android.provider.DocumentsContract
import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import com.pixgo.app.core.file.FileManager.Companion.determineFileType
import com.pixgo.app.core.logging.AppLogger
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Calendar
import java.util.LinkedHashMap
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class UsbMtpClient(
    private val context: Context,
    private val usbMassStorageClient: UsbMassStorageClient,
    private val appLogger: AppLogger
) {


    private enum class PartialDownloadResult {
        SUCCESS,
        CANCELLED,
        UNSUPPORTED,
        FAILED
    }

    @Volatile
    private var lastDirectBrowseTimeoutAt = 0L

    @Volatile
    private var mtpDocumentsProviderDenied = false

    private val lastKnownStorageIdsByDevice = mutableMapOf<String, IntArray>()
    private val thumbnailCacheByDevice = mutableMapOf<String, BoundedThumbnailCache>()
    private val partialObjectSupportedByDevice = ConcurrentHashMap<String, Boolean>()
    private val mtpThumbnailSupportedByDevice = ConcurrentHashMap<String, Boolean>()
    private val rawMtpThumbnailSupportedByDevice = ConcurrentHashMap<String, Boolean>()
    private val mtpThumbnailEmptyCountByDevice = ConcurrentHashMap<String, Int>()
    private val mtpObjectHandleByNameByDevice = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()


    private val partialObjectCacheByDevice = mutableMapOf<String, BoundedThumbnailCache>()
    private val deviceLockMap = ConcurrentHashMap<String, ReentrantReadWriteLock>()
    private val measuredTransferSpeed = ConcurrentHashMap<String, Long>()


    private val rawTransportPool = ConcurrentHashMap<String, MtpRawTransport>()

    private fun acquireReadLock(
        deviceKey: String,
        timeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS
    ): Boolean {
        val lock = deviceLockMap.getOrPut(deviceKey) { ReentrantReadWriteLock(true) }
        return lock.readLock().tryLock(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun acquireWriteLock(
        deviceKey: String,
        timeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS
    ): Boolean {
        val lock = deviceLockMap.getOrPut(deviceKey) { ReentrantReadWriteLock(true) }
        return lock.writeLock().tryLock(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun releaseReadLock(deviceKey: String) {
        deviceLockMap[deviceKey]?.readLock()?.unlock()
    }

    private fun releaseWriteLock(deviceKey: String) {
        deviceLockMap[deviceKey]?.writeLock()?.unlock()
    }

    private inline fun <T> tryWithDeviceReadLock(
        deviceKey: String,
        fallback: T,
        lockTimeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS,
        block: () -> T
    ): T {
        return if (acquireReadLock(deviceKey, lockTimeoutMs)) {
            try {
                block()
            } finally {
                releaseReadLock(deviceKey)
            }
        } else {
            appLogger.warning("UsbMtpClient", "Device exclusive read lock acquisition timed out after ${lockTimeoutMs}ms for $deviceKey")
            fallback
        }
    }

    private inline fun <T> tryWithDeviceWriteLock(
        deviceKey: String,
        fallback: T,
        lockTimeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS,
        block: () -> T
    ): T {
        return if (acquireWriteLock(deviceKey, lockTimeoutMs)) {
            try {
                block()
            } finally {
                releaseWriteLock(deviceKey)
            }
        } else {
            appLogger.warning("UsbMtpClient", "Device write lock acquisition timed out after ${lockTimeoutMs}ms for $deviceKey")
            fallback
        }
    }

    private val usbManager by lazy {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }



    private fun thumbnailCacheFor(device: UsbDevice): BoundedThumbnailCache {
        return thumbnailCacheByDevice.getOrPut(device.deviceName) {
            BoundedThumbnailCache(maxBytes = THUMBNAIL_CACHE_MAX_BYTES)
        }
    }



    private fun partialObjectCacheFor(device: UsbDevice): BoundedThumbnailCache {
        return partialObjectCacheByDevice.getOrPut(device.deviceName) {
            BoundedThumbnailCache(maxBytes = PARTIAL_OBJECT_CACHE_MAX_BYTES)
        }
    }

    private fun objectHandleNameCacheFor(device: UsbDevice): ConcurrentHashMap<String, Int> {
        return mtpObjectHandleByNameByDevice.getOrPut(device.deviceName) { ConcurrentHashMap() }
    }

    private fun rememberMtpBrowseFiles(device: UsbDevice, files: List<CameraFile>) {
        if (files.isEmpty()) return
        val cache = objectHandleNameCacheFor(device)
        files.forEach { file ->
            val handle = parseMtpObjectHandle(file.path) ?: return@forEach
            normalizedMtpNameKeys(file).forEach { key ->
                cache[key] = handle
            }
        }
        appLogger.debug(
            "UsbMtpClient",
            "Cached ${cache.size} MTP object name keys for ${device.deviceName}"
        )
    }

    private fun cachedMtpHandleForName(device: UsbDevice, fileName: String): Int? {
        val normalizedName = normalizeMtpNameKey(fileName)
        if (normalizedName.isBlank()) return null
        return mtpObjectHandleByNameByDevice[device.deviceName]?.get(normalizedName)
    }

    private fun normalizedMtpNameKeys(file: CameraFile): List<String> {
        return listOf(
            file.name,
            file.path.substringAfterLast('/').substringBefore('?')
        ).map(::normalizeMtpNameKey)
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun normalizeMtpNameKey(value: String): String {
        return value.substringAfterLast('/')
            .substringBefore('?')
            .trim()
            .lowercase()
    }



    fun hasCachedThumbnailBytes(device: UsbDevice?, objectHandle: Int): Boolean {
        if (device == null || objectHandle <= 0) return false
        return thumbnailCacheFor(device).containsKey(objectHandle)
    }



    fun supportsMtpThumbnails(device: UsbDevice?): Boolean {
        if (device == null) return true
        return mtpThumbnailSupportedByDevice[device.deviceName] != false
    }

    fun supportsPartialObjectReads(device: UsbDevice?): Boolean {
        if (device == null) return true
        return partialObjectSupportedByDevice[device.deviceName] != false
    }



    suspend fun batchPrefetchThumbnails(
        device: UsbDevice,
        files: List<CameraFile>,
        maxCount: Int = 60
    ): Int {
        return withContext(Dispatchers.IO) {
            if (files.isEmpty()) return@withContext 0
            val deviceKey = device.deviceName

            if (mtpThumbnailSupportedByDevice[deviceKey] == false && !shouldTryRawMtpBeforeFramework(device)) {
                appLogger.debug("UsbMtpClient", "batchPrefetchThumbnails: skipping, device $deviceKey does not support MTP thumbnails")
                return@withContext 0
            }

            val cache = thumbnailCacheFor(device)
            val uncachedFiles = files.filter { file ->
                val handle = parseMtpObjectHandle(file.path) ?: return@filter false
                !cache.containsKey(handle)
            }.take(maxCount)

            if (uncachedFiles.isEmpty()) return@withContext 0

            var prefetched = 0
            var consecutiveEmptyCount = 0

            if (shouldTryRawMtpBeforeFramework(device)) {
                rawMtpThumbnailSupportedByDevice[deviceKey] = false
                mtpThumbnailSupportedByDevice[deviceKey] = false
                appLogger.info(
                    "UsbMtpClient",
                    "Skipping raw MTP GetThumb prefetch for Sony device $deviceKey; visible thumbnails will use bounded object-prefix reads"
                )
                return@withContext 0
            }

            if (prefersFrameworkPartialThumbnails(device)) {
                mtpThumbnailSupportedByDevice[deviceKey] = false
                appLogger.info(
                    "UsbMtpClient",
                    "Raw MTP GetThumb unavailable for Sony device $deviceKey; using partial-object thumbnail fallback"
                )
                return@withContext 0
            }

            tryWithDeviceWriteLock(deviceKey, fallback = Unit) {
                if (!hasUsbPermission(device)) return@tryWithDeviceWriteLock
                releaseCachedTransports(deviceKey)
                val connection = usbManager.openDevice(device) ?: return@tryWithDeviceWriteLock
                val mtpDevice = MtpDevice(device)
                if (!mtpDevice.open(connection)) {
                    runCatching { mtpDevice.close() }
                    runCatching { connection.close() }
                    return@tryWithDeviceWriteLock
                }
                try {
                    uncachedFiles.forEach { file ->
                        val handle = parseMtpObjectHandle(file.path) ?: return@forEach
                        if (cache.containsKey(handle)) return@forEach

                        runCatching { mtpDevice.getThumbnail(handle) }
                            .onSuccess { bytes ->
                                if (bytes != null && bytes.isNotEmpty()) {
                                    cache[handle] = bytes
                                    prefetched++
                                    consecutiveEmptyCount = 0
                                } else {
                                    consecutiveEmptyCount++
                                }
                            }
                            .onFailure {
                                consecutiveEmptyCount++
                            }

                        if (consecutiveEmptyCount >= 10 && prefetched == 0) {
                            appLogger.info("UsbMtpClient", "Device $deviceKey marked as not supporting MTP thumbnails")
                            mtpThumbnailSupportedByDevice[deviceKey] = false
                            return@tryWithDeviceWriteLock
                        }
                    }
                } finally {
                    runCatching { mtpDevice.close() }
                }
            }

            kotlinx.coroutines.yield()

            appLogger.info("UsbMtpClient", "Batch prefetch: $prefetched/${uncachedFiles.size} thumbnails prefetched for $deviceKey")
            if (uncachedFiles.size >= 10 && prefetched == 0) {
                mtpThumbnailSupportedByDevice[deviceKey] = false
            }
            prefetched
        }
    }



    fun hasCachedPartialObjectBytes(device: UsbDevice?, objectHandle: Int): Boolean {
        if (device == null || objectHandle <= 0) return false
        return partialObjectCacheFor(device).containsKey(objectHandle)
    }



    fun getCachedPartialObjectBytes(device: UsbDevice?, objectHandle: Int): ByteArray? {
        if (device == null || objectHandle <= 0) return null
        return partialObjectCacheFor(device).get(objectHandle)
    }



    suspend fun batchPrefetchPartialObjects(
        device: UsbDevice,
        files: List<CameraFile>,
        maxCount: Int = 60
    ): Int {
        return withContext(Dispatchers.IO) {
            if (files.isEmpty()) return@withContext 0
            val deviceKey = device.deviceName
            val partialCache = partialObjectCacheFor(device)
            val thumbnailCache = thumbnailCacheFor(device)

            val uncachedFiles = files.filter { file ->
                val handle = parseMtpObjectHandle(file.path) ?: return@filter false
                !thumbnailCache.containsKey(handle) && !partialCache.containsKey(handle)
            }.take(maxCount)

            if (uncachedFiles.isEmpty()) return@withContext 0

            if (!hasUsbPermission(device)) {
                appLogger.warning("UsbMtpClient", "batchPrefetchPartialObjects: missing USB permission for $deviceKey")
                return@withContext 0
            }

            if (shouldTryRawMtpBeforeFramework(device)) {




                partialObjectSupportedByDevice[deviceKey] = false
                var sonyPrefetched = 0
                uncachedFiles.forEach { file ->
                    val handle = parseMtpObjectHandle(file.path) ?: return@forEach
                    if (thumbnailCache.containsKey(handle) || partialCache.containsKey(handle)) return@forEach

                    val prefixBytes = tryWithDeviceWriteLock(
                        deviceKey,
                        fallback = null as ByteArray?,
                        lockTimeoutMs = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS
                    ) {
                        val transport = acquireRawTransportLocked(device) ?: return@tryWithDeviceWriteLock null
                        runCatching {
                            readObjectPrefixOnTransportLocked(
                                device = device,
                                transport = transport,
                                objectHandle = handle,
                                fileName = file.name,
                                maxBytes = PARTIAL_OBJECT_PREFETCH_BYTES
                            )
                        }.getOrNull()
                    }
                    if (prefixBytes != null && prefixBytes.isNotEmpty()) {
                        partialCache.put(handle, prefixBytes)
                        sonyPrefetched++
                    }
                    kotlinx.coroutines.yield()
                }
                appLogger.info(
                    "UsbMtpClient",
                    "Sony raw object-prefix prefetch: $sonyPrefetched/${uncachedFiles.size} for $deviceKey"
                )
                return@withContext sonyPrefetched
            }

            if (partialObjectSupportedByDevice[deviceKey] == false && !prefersFrameworkPartialThumbnails(device)) {
                appLogger.debug("UsbMtpClient", "batchPrefetchPartialObjects: GetPartialObject not supported for $deviceKey")
                return@withContext 0
            }

            if (prefersFrameworkPartialThumbnails(device)) {
                var frameworkPrefetched = 0
                uncachedFiles.forEach { file ->
                    val handle = parseMtpObjectHandle(file.path) ?: return@forEach
                    if (thumbnailCache.containsKey(handle) || partialCache.containsKey(handle)) return@forEach
                    val bytes = readPartialObject(
                        device = device,
                        file = file,
                        offset = 0L,
                        maxBytes = PARTIAL_OBJECT_PREFETCH_BYTES,
                        allowMtpDeviceFallback = true
                    )
                    if (bytes != null && bytes.isNotEmpty()) {
                        partialCache.put(handle, bytes)
                        frameworkPrefetched++
                    }
                    kotlinx.coroutines.yield()
                }
                appLogger.info(
                    "UsbMtpClient",
                    "Framework partial object prefetch: $frameworkPrefetched/${uncachedFiles.size} for $deviceKey"
                )
                return@withContext frameworkPrefetched
            }

            var prefetched = 0

            uncachedFiles.forEach { file ->
                val handle = parseMtpObjectHandle(file.path) ?: return@forEach
                if (thumbnailCache.containsKey(handle) || partialCache.containsKey(handle)) return@forEach

                tryWithDeviceWriteLock(deviceKey, fallback = Unit) {
                    val transport = MtpRawTransport(usbManager, device, appLogger) {
                        partialObjectSupportedByDevice[device.deviceName] = false
                    }
                    try {
                        if (!transport.open()) {
                            appLogger.debug("UsbMtpClient", "MtpRawTransport.open failed in batch prefetch, skipping handle=$handle")
                            return@tryWithDeviceWriteLock
                        }

                        if (transport.transportBroken) return@tryWithDeviceWriteLock

                        val partialBytes = runCatching {
                            transport.getPartialObject(handle, 0L, PARTIAL_OBJECT_PREFETCH_BYTES)
                        }.getOrNull()

                        if (!transport.partialObjectSupported) {
                            partialObjectSupportedByDevice[deviceKey] = false
                            appLogger.info("UsbMtpClient", "GetPartialObject not supported for $deviceKey")
                            return@tryWithDeviceWriteLock
                        }

                        if (partialBytes != null && partialBytes.isNotEmpty()) {
                            partialCache.put(handle, partialBytes)
                            prefetched++
                        } else if (shouldTryRawMtpBeforeFramework(device)) {
                            partialObjectSupportedByDevice[deviceKey] = false
                            appLogger.info("UsbMtpClient", "GetPartialObject unavailable for $deviceKey; stopping partial prefetch")
                            return@tryWithDeviceWriteLock
                        }
                    } finally {
                        runCatching { transport.close() }
                    }
                }

                kotlinx.coroutines.yield()
            }

            appLogger.info("UsbMtpClient", "Batch partial object prefetch: $prefetched/${uncachedFiles.size} for $deviceKey")
            prefetched
        }
    }

    suspend fun browseFiles(
        device: UsbDevice,
        fileTypeFilter: FileType? = null,
        onPartialResult: (List<CameraFile>) -> Unit = {}
    ): List<CameraFile> {
        return withContext(Dispatchers.IO) {
            appLogger.info("UsbMtpClient", "browseFiles START: device=${device.deviceName} vendorId=${device.vendorId} shouldTryMassStorage=${shouldTryMassStorageBeforeMtp(device)} coolingDown=${isDirectBrowseCoolingDown()}")

            if (shouldTryMassStorageBeforeMtp(device)) {
                val massStorageFiles = browseFilesViaMassStorage(device, fileTypeFilter, onPartialResult)
                if (massStorageFiles.isNotEmpty()) {
                    return@withContext massStorageFiles
                }
                appLogger.warning(
                    "UsbMtpClient",
                    "USB mass-storage browse returned no files; trying MTP/DocumentsProvider fallbacks for ${device.deviceName}"
                )
            }

            if (isDirectBrowseCoolingDown()) {
                val providerFiles = if (isMtpDocumentsProviderAvailable()) {
                    browseFilesViaDocumentsProvider(device)
                } else {
                    appLogger.warning("UsbMtpClient", "MTP DocumentsProvider not available, skipping fallback")
                    emptyList()
                }
                if (providerFiles.isNotEmpty()) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Using DocumentsProvider browse during direct MTP cooldown for ${device.deviceName}"
                    )
                    return@withContext providerFiles
                }
                appLogger.warning(
                    "UsbMtpClient",
                    "Skipping direct MTP browse during cooldown after a recent timeout for ${device.deviceName}"
                )
                return@withContext emptyList()
            }

            val directFiles = browseFilesDirect(device, fileTypeFilter, onPartialResult)
            if (directFiles.isNotEmpty()) {
                if (!hasAnyRealUsbFileName(directFiles)) {
                    if (isMtpDocumentsProviderAvailable()) {
                        browseFilesViaDocumentsProvider(device).takeIf { it.isNotEmpty() }?.let { providerFiles ->
                            appLogger.info(
                                "UsbMtpClient",
                                "Using DocumentsProvider listing because direct MTP only returned placeholder names"
                            )
                            return@withContext providerFiles
                        }
                    } else {
                        appLogger.warning("UsbMtpClient", "MTP DocumentsProvider not available, skipping fallback")
                    }
                }
                return@withContext supplementDirectBrowseIfMissingVideos(
                    device = device,
                    directFiles = directFiles
                )
            }

            appLogger.warning(
                "UsbMtpClient",
                "Direct MTP browse returned no files, falling back to DocumentsProvider for ${device.deviceName}"
            )
            val providerFiles = if (isMtpDocumentsProviderAvailable()) {
                browseFilesViaDocumentsProvider(device)
            } else {
                appLogger.warning("UsbMtpClient", "MTP DocumentsProvider not available, skipping fallback")
                emptyList()
            }
            if (providerFiles.isNotEmpty()) {
                return@withContext providerFiles
            }

            if (!shouldTryMassStorageBeforeMtp(device)) {
                val massStorageFiles = browseFilesViaMassStorage(device, fileTypeFilter, onPartialResult)
                if (massStorageFiles.isNotEmpty()) {
                    return@withContext massStorageFiles
                }
            }
            emptyList()
        }
    }

    private suspend fun supplementDirectBrowseIfMissingVideos(
        device: UsbDevice,
        directFiles: List<CameraFile>
    ): List<CameraFile> {
        if (directFiles.any { it.type == FileType.VIDEO }) return directFiles

        appLogger.info(
            "UsbMtpClient",
            "Direct MTP browse returned ${directFiles.size} files with video=0; checking supplemental USB browse sources for ${device.deviceName}"
        )

        var mergedFiles = directFiles

        if (isMtpDocumentsProviderAvailable()) {
            val providerFiles = browseFilesViaDocumentsProvider(device)
            if (providerFiles.isNotEmpty()) {
                mergedFiles = mergeUsbBrowseFiles(mergedFiles, providerFiles)
                appLogger.info(
                    "UsbMtpClient",
                    "Supplemental DocumentsProvider browse: direct=${directFiles.size}/video=0 provider=${providerFiles.size}/video=${providerFiles.count { it.type == FileType.VIDEO }} merged=${mergedFiles.size}/video=${mergedFiles.count { it.type == FileType.VIDEO }}"
                )
            }
        } else {
            appLogger.debug("UsbMtpClient", "MTP DocumentsProvider not available for supplemental browse")
        }

        if (mergedFiles.none { it.type == FileType.VIDEO }) {
            val massStorageFiles = browseFilesViaMassStorage(device, fileTypeFilter = null, onPartialResult = {})
            if (massStorageFiles.isNotEmpty()) {
                mergedFiles = mergeUsbBrowseFiles(mergedFiles, massStorageFiles)
                appLogger.info(
                    "UsbMtpClient",
                    "Supplemental mass-storage browse: direct=${directFiles.size}/video=0 usbms=${massStorageFiles.size}/video=${massStorageFiles.count { it.type == FileType.VIDEO }} merged=${mergedFiles.size}/video=${mergedFiles.count { it.type == FileType.VIDEO }}"
                )
            }
        }

        if (mergedFiles.size == directFiles.size && mergedFiles.none { it.type == FileType.VIDEO }) {
            appLogger.info(
                "UsbMtpClient",
                "Supplemental USB browse found no additional video files for ${device.deviceName}; using direct MTP listing"
            )
        }
        return mergedFiles
    }

    private fun prefetchMtpThumbnailsInline(
        mtpDevice: MtpDevice,
        device: UsbDevice,
        files: List<CameraFile>
    ) {
        val cache = thumbnailCacheFor(device)
        var prefetched = 0
        var skipped = 0
        var consecutiveEmpty = 0
        files.forEach { file ->
            val handle = parseMtpObjectHandle(file.path) ?: return@forEach
            if (cache.containsKey(handle)) {
                skipped++
                return@forEach
            }
            runCatching { mtpDevice.getThumbnail(handle) }
                .onSuccess { bytes ->
                    if (bytes != null && bytes.isNotEmpty()) {
                        cache[handle] = bytes
                        prefetched++
                        consecutiveEmpty = 0
                    } else {
                        consecutiveEmpty++
                    }
                }
                .onFailure { error ->
                    consecutiveEmpty++
                    appLogger.debug(
                        "UsbMtpClient",
                        "MTP inline thumbnail prefetch failed for handle $handle: ${error.message}"
                    )
                }

            if (consecutiveEmpty >= 10 && prefetched == 0) {
                mtpThumbnailSupportedByDevice[device.deviceName] = false
                appLogger.info(
                    "UsbMtpClient",
                    "MTP inline prefetch: $consecutiveEmpty consecutive empty results, marking device as not supporting MTP thumbnails"
                )
                return@forEach
            }
        }
        if (files.size >= 10 && prefetched == 0) {
            mtpThumbnailSupportedByDevice[device.deviceName] = false
        }
        appLogger.info(
            "UsbMtpClient",
            "MTP inline thumbnail prefetch: $prefetched prefetched, $skipped cached, ${files.size} total"
        )
    }

    private suspend fun browseFilesViaMassStorage(
        device: UsbDevice,
        fileTypeFilter: FileType? = null,
        onPartialResult: (List<CameraFile>) -> Unit
    ): List<CameraFile> {
        if (!usbMassStorageClient.canBrowse(device)) return emptyList()
        appLogger.info(
            "UsbMtpClient",
            "Browsing USB camera through mass-storage fallback: ${device.deviceName}"
        )
        return usbMassStorageClient.browseFiles(device, fileTypeFilter, onPartialResult)
    }

    private fun shouldTryMassStorageBeforeMtp(device: UsbDevice): Boolean {
        if (!usbMassStorageClient.canBrowse(device)) return false
        val diagnostics = UsbConnectionInspector.inspect(
            device = device,
            permissionGranted = hasUsbPermission(device)
        )
        return diagnostics.supportsMassStorageClass && !diagnostics.supportsStillImageClass
    }

    private fun browseFilesDirect(
        device: UsbDevice,
        fileTypeFilter: FileType?,
        onPartialResult: (List<CameraFile>) -> Unit
    ): List<CameraFile> {
        val result = runMtpOperation(
            operationName = "browse ${device.deviceName}",
            timeoutMs = MTP_BROWSE_TIMEOUT_MS,
            fallback = emptyList()
        ) {
            browseFilesDirectWithRetries(device, fileTypeFilter, onPartialResult)
        }
        if (result.timedOut) {
            lastDirectBrowseTimeoutAt = System.currentTimeMillis()
        }
        return result.value
    }

    private fun browseFilesDirectWithRetries(
        device: UsbDevice,
        fileTypeFilter: FileType?,
        onPartialResult: (List<CameraFile>) -> Unit
    ): List<CameraFile> {
        val deviceKey = device.deviceName
        val rawBeforeFramework = shouldTryRawMtpBeforeFramework(device)
        if (rawBeforeFramework) {
            appLogger.info(
                "UsbMtpClient",
                "Trying raw USB MTP browse before Android MtpDevice for ${device.deviceName}"
            )
            val rawFirstResult = tryWithDeviceReadLock(deviceKey, fallback = emptyList()) {
                browseFilesViaRawMtpLocked(device, fileTypeFilter, onPartialResult)
            }
            if (rawFirstResult.isNotEmpty()) {
                return rawFirstResult
            }
            appLogger.warning(
                "UsbMtpClient",
                "Raw-first MTP browse returned no files; falling back to Android MtpDevice for ${device.deviceName}"
            )
        }

        var lastResult = emptyList<CameraFile>()
        repeat(MTP_BROWSE_SESSION_ATTEMPTS) { attemptIndex ->
            lastResult = tryWithDeviceReadLock(deviceKey, fallback = emptyList()) {
                val storageReadyTimeoutMs = resolveStorageReadyTimeoutMs(device, attemptIndex)
                    browseFilesDirectLocked(
                        device = device,
                        fileTypeFilter = fileTypeFilter,
                        onPartialResult = onPartialResult,
                    attemptNumber = attemptIndex + 1,
                    storageReadyTimeoutMs = storageReadyTimeoutMs
                )
            }
            if (lastResult.isNotEmpty()) {
                return lastResult
            }

            if (!rawBeforeFramework) {
                appLogger.warning(
                    "UsbMtpClient",
                    "Direct MTP browse attempt ${attemptIndex + 1} returned no files; trying raw USB MTP fallback"
                )
                val rawResult = tryWithDeviceReadLock(deviceKey, fallback = emptyList()) {
                    browseFilesViaRawMtpLocked(device, fileTypeFilter, onPartialResult)
                }
                if (rawResult.isNotEmpty()) {
                    return rawResult
                }
            }

            if (attemptIndex < MTP_BROWSE_SESSION_ATTEMPTS - 1) {
                val delayMs = MTP_SESSION_REOPEN_DELAY_MS * (attemptIndex + 1)
                appLogger.warning(
                    "UsbMtpClient",
                    "Direct and raw MTP browse attempt ${attemptIndex + 1} returned no files; reopening session after ${delayMs}ms"
                )
                Thread.sleep(delayMs)
            }
        }
        return lastResult
    }

    private fun shouldTryRawMtpBeforeFramework(device: UsbDevice): Boolean {
        return device.vendorId == SONY_VENDOR_ID
    }



    private fun isDjiDevice(device: UsbDevice): Boolean {
        return device.vendorId == DJI_VENDOR_ID
    }



    private fun isDjiRemoteController(device: UsbDevice): Boolean {
        val deviceName = device.productName?.lowercase() ?: ""
        return isDjiDevice(device) && (
            deviceName.contains("rc pro") ||
            deviceName.contains("dji rc") ||
            deviceName.contains("smart controller") ||
            deviceName.contains("remote")
        )
    }



    private fun djiSupportsReliableThumbnails(device: UsbDevice): Boolean {

        return false
    }



    private fun shouldUseDjiFastTransfer(device: UsbDevice): Boolean {
        return isDjiDevice(device)
    }



    private fun shouldUsePartialObjectForThumbnails(device: UsbDevice): Boolean {
        return shouldTryRawMtpBeforeFramework(device) ||
               (isDjiDevice(device) && !djiSupportsReliableThumbnails(device))
    }



    private fun prioritizeDjiStorage(storageIds: IntArray): IntArray {


        return storageIds.sortedDescending().toIntArray()
    }

    private fun prefersFrameworkPartialThumbnails(device: UsbDevice): Boolean {
        return false
    }

    private fun browseFilesDirectLocked(
        device: UsbDevice,
        fileTypeFilter: FileType?,
        onPartialResult: (List<CameraFile>) -> Unit,
        attemptNumber: Int,
        storageReadyTimeoutMs: Long
    ): List<CameraFile> {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP browse: ${device.deviceName}")
            return emptyList()
        }

        releaseCachedTransports(device.deviceName)
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            appLogger.error("UsbMtpClient", "UsbManager.openDevice returned null for ${device.deviceName}")
            return emptyList()
        }

        val mtpDevice = MtpDevice(device)
        try {
            appLogger.debug(
                "UsbMtpClient",
                "Opening MtpDevice for direct browse attempt $attemptNumber: ${device.deviceName}"
            )
            if (!mtpDevice.open(connection)) {
                appLogger.error("UsbMtpClient", "MtpDevice.open failed for ${device.deviceName}")
                return emptyList()
            }
            appLogger.debug(
                "UsbMtpClient",
                "MtpDevice opened for direct browse attempt $attemptNumber: ${device.deviceName}"
            )

            val reportedStorageIds = waitForMtpStorageIds(mtpDevice, device, storageReadyTimeoutMs)
            var storageIds = resolveCandidateStorageIds(device, reportedStorageIds)


            if (isDjiDevice(device)) {
                appLogger.info("UsbMtpClient", "DJI device detected: ${device.productName ?: device.deviceName}")
                if (isDjiRemoteController(device)) {
                    appLogger.info("UsbMtpClient", "DJI remote controller detected, accessing drone storage")
                }
                storageIds = prioritizeDjiStorage(storageIds)
                appLogger.debug("UsbMtpClient", "DJI storage prioritized: ${storageIds.joinToString()}")
            }

            appLogger.debug(
                "UsbMtpClient",
                "Direct MTP browse opened ${device.deviceName} with ${reportedStorageIds.size} reported storages, trying ${storageIds.size}"
            )

            val files = mutableListOf<CameraFile>()
            var lastPublishedCount = 0
            var lastPublishedAt = 0L
            fun publishProgress(force: Boolean = false) {
                if (files.isEmpty() || files.size == lastPublishedCount) return
                val now = System.currentTimeMillis()
                val enoughNewItems = files.size - lastPublishedCount >= mtpProgressBatchSize(lastPublishedCount)
                val enoughTimeElapsed = now - lastPublishedAt >= MTP_PROGRESS_INTERVAL_MS
                if (!force && !enoughNewItems && !enoughTimeElapsed) return
                lastPublishedCount = files.size
                lastPublishedAt = now


                onPartialResult(
                    files.sortedWith(
                        compareByDescending<CameraFile> { it.modifiedTime }
                            .thenByDescending { parseMtpObjectHandle(it.path) ?: Int.MIN_VALUE }
                    )
                )
            }
            storageIds.forEach { storageId ->
                val storageInfo = runCatching { mtpDevice.getStorageInfo(storageId) }
                    .onFailure { error ->
                        appLogger.debug(
                            "UsbMtpClient",
                            "MTP getStorageInfo failed for storage $storageId: ${error.message}"
                        )
                    }
                    .getOrNull()
                val storageLabel = storageInfo?.description
                    ?.takeIf { it.isNotBlank() }
                    ?: storageInfo?.volumeIdentifier
                        ?.takeIf { it.isNotBlank() }
                    ?: "Storage $storageId"
                val filesBeforeStorage = files.size
                val visitedHandles = mutableSetOf<Int>()

                val fastBrowseResult = collectMtpFilesFast(
                    mtpDevice = mtpDevice,
                    storageId = storageId,
                    storageLabel = storageLabel,
                    files = files,
                    fileTypeFilter = fileTypeFilter,
                    publishProgress = ::publishProgress
                )
                val fastBrowseFiles = files.drop(filesBeforeStorage)
                if (shouldSkipSlowRecursiveBrowseAfterFastResult(fastBrowseResult, fastBrowseFiles, fileTypeFilter)) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Fast MTP browse added ${fastBrowseResult.addedCount} media files from $storageLabel using media and all-object handles; skipping slower recursive directory scan"
                    )
                    publishProgress(force = true)
                    return@forEach
                } else if (fastBrowseResult.addedCount > 0) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Fast MTP browse added ${fastBrowseResult.addedCount} media files from $storageLabel but all-object coverage was unavailable; continuing recursive scan"
                    )
                    publishProgress(force = true)
                }

                val rootHandles = getObjectHandlesSafely(mtpDevice, storageId, STORAGE_ROOT_HANDLE)
                appLogger.debug(
                    "UsbMtpClient",
                    "Storage $storageLabel ($storageId) exposes ${rootHandles.size} root handles"
                )
                val prioritizedRootHandles = prioritizeMtpRootHandles(mtpDevice, rootHandles)
                prioritizedRootHandles.forEach { handle ->
                    collectMtpFiles(
                        mtpDevice = mtpDevice,
                        storageId = storageId,
                        objectHandle = handle,
                        storageLabel = storageLabel,
                        parentSegments = emptyList(),
                        visitedHandles = visitedHandles,
                        files = files,
                        depth = 0,
                        fileTypeFilter = fileTypeFilter,
                        publishProgress = ::publishProgress
                    )
                }
                publishProgress(force = true)

                if (files.size == filesBeforeStorage) {
                    val zeroParentHandles = getObjectHandlesSafely(mtpDevice, storageId, MTP_ALL_OBJECTS_HANDLE)
                    appLogger.debug(
                        "UsbMtpClient",
                        "Storage $storageLabel ($storageId) root fallback exposes ${zeroParentHandles.size} handles"
                    )
                    zeroParentHandles.forEach { handle ->
                        collectMtpFiles(
                            mtpDevice = mtpDevice,
                            storageId = storageId,
                            objectHandle = handle,
                            storageLabel = storageLabel,
                            parentSegments = emptyList(),
                            visitedHandles = visitedHandles,
                            files = files,
                            depth = 0,
                            fileTypeFilter = fileTypeFilter,
                            publishProgress = ::publishProgress
                        )
                    }
                    publishProgress(force = true)
                }

                if (files.size == filesBeforeStorage) {
                    val flatHandles = getObjectHandlesSafely(mtpDevice, storageId, MTP_ALL_OBJECTS_HANDLE)
                    val flatCount = collectMtpFilesFlat(
                        mtpDevice = mtpDevice,
                        objectHandles = flatHandles.map { MtpHandleCandidate(it) },
                        storageLabel = storageLabel,
                        files = files,
                        fileTypeFilter = fileTypeFilter,
                        publishProgress = ::publishProgress
                    )
                    appLogger.debug(
                        "UsbMtpClient",
                        "Storage $storageLabel ($storageId) flat fallback added $flatCount media files"
                    )
                    publishProgress(force = true)
                }
            }

            appLogger.debug("UsbMtpClient", "Direct MTP browse found ${files.size} media files")
            val sortedFiles = files.sortedWith(
                compareByDescending<CameraFile> { it.modifiedTime }
                    .thenByDescending { parseMtpObjectHandle(it.path) ?: Int.MIN_VALUE }
            )
            rememberMtpBrowseFiles(device, sortedFiles)
            return sortedFiles
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "Direct MTP browse failed: ${e.message}")
            return emptyList()
        } finally {


            runCatching { mtpDevice.close() }
            runCatching { connection.close() }
        }
    }

    private fun browseFilesViaRawMtpLocked(
        device: UsbDevice,
        fileTypeFilter: FileType?,
        onPartialResult: (List<CameraFile>) -> Unit
    ): List<CameraFile> {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for raw MTP browse: ${device.deviceName}")
            return emptyList()
        }


        releaseCachedTransports(device.deviceName)

        val transport = MtpRawTransport(usbManager, device, appLogger)
        if (!transport.open()) {
            appLogger.warning("UsbMtpClient", "Raw MTP browse could not open transport for ${device.deviceName}")
            return emptyList()
        }

        return try {
            val rawStorageIds = transport.getStorageIds() ?: intArrayOf()
            val storageIds = if (rawStorageIds.isNotEmpty()) {
                synchronized(lastKnownStorageIdsByDevice) {
                    lastKnownStorageIdsByDevice[buildMtpDeviceKey(device)] = rawStorageIds
                }
                rawStorageIds
            } else {
                appLogger.warning(
                    "UsbMtpClient",
                    "Raw MTP GetStorageIDs returned no storages; trying default camera storage ids ${DEFAULT_MTP_STORAGE_IDS.joinToString()}"
                )
                DEFAULT_MTP_STORAGE_IDS
            }

            val files = mutableListOf<CameraFile>()
            var lastPublishedCount = 0
            var lastPublishedAt = 0L
            fun publishProgress(force: Boolean = false) {
                if (files.isEmpty() || files.size == lastPublishedCount) return
                val now = System.currentTimeMillis()
                val enoughNewItems = files.size - lastPublishedCount >= mtpProgressBatchSize(lastPublishedCount)
                val enoughTimeElapsed = now - lastPublishedAt >= MTP_PROGRESS_INTERVAL_MS
                if (!force && !enoughNewItems && !enoughTimeElapsed) return
                lastPublishedCount = files.size
                lastPublishedAt = now


                onPartialResult(
                    files.sortedWith(
                        compareByDescending<CameraFile> { it.modifiedTime }
                            .thenByDescending { parseMtpObjectHandle(it.path) ?: Int.MIN_VALUE }
                    )
                )
            }

            storageIds.distinct().forEach { storageId ->
                val storageLabel = "Storage $storageId"
                val filesBeforeStorage = files.size
                val fastBrowseResult = collectRawMtpFilesFast(
                    transport = transport,
                    storageId = storageId,
                    storageLabel = storageLabel,
                    files = files,
                    fileTypeFilter = fileTypeFilter,
                    publishProgress = ::publishProgress
                )
                val fastBrowseFiles = files.drop(filesBeforeStorage)
                if (shouldSkipSlowRecursiveBrowseAfterFastResult(fastBrowseResult, fastBrowseFiles, fileTypeFilter)) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Raw MTP browse added ${fastBrowseResult.addedCount} media files from $storageLabel using media and all-object handles; skipping slower recursive directory scan"
                    )
                    publishProgress(force = true)
                    return@forEach
                } else if (fastBrowseResult.addedCount > 0) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Raw MTP browse added ${fastBrowseResult.addedCount} media files from $storageLabel but all-object coverage was unavailable; continuing recursive scan"
                    )
                    publishProgress(force = true)
                }

                // The fast listing already materialized these handles. Seed the recursive
                // walk so slow GetObjectInfo calls are reserved for media it did not cover.
                val visitedHandles = fastBrowseFiles
                    .mapNotNull { parseMtpObjectHandle(it.path) }
                    .toMutableSet()
                if (visitedHandles.isNotEmpty()) {
                    appLogger.debug(
                        "UsbMtpClient",
                        "Raw MTP recursive browse will skip ${visitedHandles.size} handles already listed from $storageLabel"
                    )
                }
                val rootHandles = transport.getObjectHandles(
                    storageId = storageId,
                    objectFormat = MTP_FORMAT_UNKNOWN,
                    associationHandle = STORAGE_ROOT_HANDLE
                ) ?: intArrayOf()
                appLogger.debug(
                    "UsbMtpClient",
                    "Raw MTP storage $storageLabel ($storageId) exposes ${rootHandles.size} root handles"
                )
                prioritizeRawMtpChildHandles(
                    transport = transport,
                    childHandles = rootHandles,
                    visitedHandles = visitedHandles
                ).forEach { handle ->
                    collectRawMtpFiles(
                        transport = transport,
                        storageId = storageId,
                        objectHandle = handle,
                        storageLabel = storageLabel,
                        parentSegments = emptyList(),
                        visitedHandles = visitedHandles,
                        files = files,
                        depth = 0,
                        fileTypeFilter = fileTypeFilter,
                        publishProgress = ::publishProgress
                    )
                }
                publishProgress(force = true)

                if (files.size == filesBeforeStorage) {
                    val allHandles = transport.getObjectHandles(
                        storageId = storageId,
                        objectFormat = MTP_FORMAT_UNKNOWN,
                        associationHandle = MTP_ALL_OBJECTS_HANDLE
                    ) ?: intArrayOf()
                    val flatCount = collectRawMtpFilesFlat(
                    transport = transport,
                    objectHandles = allHandles.map { MtpHandleCandidate(it) },
                    storageLabel = storageLabel,
                    files = files,
                    fileTypeFilter = fileTypeFilter,
                    publishProgress = ::publishProgress
                )
                    appLogger.debug(
                        "UsbMtpClient",
                        "Raw MTP storage $storageLabel ($storageId) all-object fallback added $flatCount media files"
                    )
                    publishProgress(force = true)
                }
            }

            appLogger.info("UsbMtpClient", "Raw MTP browse found ${files.size} media files")
            files.sortedWith(
                compareByDescending<CameraFile> { it.modifiedTime }
                    .thenByDescending { parseMtpObjectHandle(it.path) ?: Int.MIN_VALUE }
            ).also { sortedFiles ->
                rememberMtpBrowseFiles(device, sortedFiles)
            }
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "Raw MTP browse failed: ${e.message}")
            emptyList()
        } finally {
            transport.close()
        }
    }

    private fun waitForMtpStorageIds(
        mtpDevice: MtpDevice,
        device: UsbDevice,
        timeoutMs: Long
    ): IntArray {
        val startedAt = System.currentTimeMillis()
        var lastStorageIds = intArrayOf()
        while (System.currentTimeMillis() - startedAt <= timeoutMs) {
            lastStorageIds = runCatching { mtpDevice.storageIds ?: intArrayOf() }
                .onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "MTP storage query failed for ${device.deviceName}: ${error.message}"
                    )
                }
                .getOrDefault(intArrayOf())
            if (lastStorageIds.isNotEmpty()) {
                val elapsedMs = System.currentTimeMillis() - startedAt
                if (elapsedMs > 0L) {
                    appLogger.debug(
                        "UsbMtpClient",
                        "MTP storage became ready after ${elapsedMs}ms for ${device.deviceName}"
                    )
                }
                return lastStorageIds
            }
            Thread.sleep(MTP_STORAGE_READY_POLL_INTERVAL_MS)
        }
        appLogger.warning(
            "UsbMtpClient",
            "MTP storage ids stayed empty for ${timeoutMs}ms on ${device.deviceName}"
        )
        return lastStorageIds
    }

    private fun resolveCandidateStorageIds(
        device: UsbDevice,
        reportedStorageIds: IntArray
    ): IntArray {
        val deviceKey = buildMtpDeviceKey(device)
        if (reportedStorageIds.isNotEmpty()) {
            synchronized(lastKnownStorageIdsByDevice) {
                lastKnownStorageIdsByDevice[deviceKey] = reportedStorageIds
            }
            return reportedStorageIds
        }

        val cachedStorageIds = synchronized(lastKnownStorageIdsByDevice) {
            lastKnownStorageIdsByDevice[deviceKey]
        } ?: intArrayOf()
        if (cachedStorageIds.isNotEmpty()) {
            appLogger.warning(
                "UsbMtpClient",
                "MTP device reported no storages; trying cached storage ids ${cachedStorageIds.joinToString()}"
            )
            return cachedStorageIds
        }

        appLogger.warning(
            "UsbMtpClient",
            "MTP device reported no storages and no cached storage ids are available; trying default camera storage ids ${DEFAULT_MTP_STORAGE_IDS.joinToString()}"
        )
        return DEFAULT_MTP_STORAGE_IDS
    }

    private fun getObjectHandlesSafely(
        mtpDevice: MtpDevice,
        storageId: Int,
        parentHandle: Int,
        format: Int = 0
    ): IntArray {
        return runCatching {
            mtpDevice.getObjectHandles(storageId, format, parentHandle)
        }.onFailure { error ->
            appLogger.error(
                "UsbMtpClient",
                "getObjectHandles failed for storage $storageId parent $parentHandle format $format: ${error.message}"
            )
        }.getOrNull() ?: intArrayOf()
    }

    private data class MtpRootCandidate(
        val handle: Int,
        val name: String,
        val priority: Int,
        val dateKey: Int,
        val modifiedTime: Long
    )

    private fun prioritizeMtpRootHandles(
        mtpDevice: MtpDevice,
        rootHandles: IntArray
    ): IntArray {
        if (rootHandles.size <= 1) return rootHandles

        val candidates = rootHandles.map { handle ->
            val objectInfo = runCatching { mtpDevice.getObjectInfo(handle) }
                .onFailure { error ->
                    appLogger.error(
                        "UsbMtpClient",
                        "root getObjectInfo failed for handle $handle: ${error.message}"
                    )
                }
                .getOrNull()
            val name = objectInfo?.let { safeMtpObjectName(it, handle) }.orEmpty()
            MtpRootCandidate(
                handle = handle,
                name = name,
                priority = mtpBrowseDirectoryPriority(name),
                dateKey = mtpBrowseDirectoryDateKey(name),
                modifiedTime = objectInfo?.dateModified?.let(::normalizeMtpTimestamp) ?: 0L
            )
        }

        val orderedCandidates = candidates.sortedWith(
            compareByDescending<MtpRootCandidate> { it.priority }
                .thenByDescending { it.dateKey }
                .thenByDescending { it.modifiedTime }
                .thenByDescending { it.name }
        )
        appLogger.debug(
            "UsbMtpClient",
            "Prioritized MTP roots: ${orderedCandidates.joinToString { it.name.ifBlank { "#${it.handle}" } }}"
        )
        return orderedCandidates.map { it.handle }.toIntArray()
    }

    private fun prioritizeRawMtpChildHandles(
        transport: MtpRawTransport,
        childHandles: IntArray,
        visitedHandles: Set<Int> = emptySet()
    ): IntArray {
        val unvisitedHandles = childHandles.filterNot(visitedHandles::contains)
        if (unvisitedHandles.size <= 1) return unvisitedHandles.toIntArray()

        if (unvisitedHandles.size >= MTP_HANDLE_ONLY_LISTING_THRESHOLD) {
            appLogger.debug(
                "UsbMtpClient",
                "Skipping raw MTP child priority object-info pass for ${unvisitedHandles.size} unvisited handles"
            )
            return unvisitedHandles.sortedDescending().toIntArray()
        }

        val candidates = unvisitedHandles.map { handle ->
            val objectInfo = transport.getObjectInfo(handle)
            val name = objectInfo?.let { safeRawMtpObjectName(it, handle) }.orEmpty()
            MtpRootCandidate(
                handle = handle,
                name = name,
                priority = mtpBrowseDirectoryPriority(name),
                dateKey = mtpBrowseDirectoryDateKey(name),
                modifiedTime = parseMtpDateTimeToMillis(objectInfo?.modificationDate.orEmpty())
                    .takeIf { it > 0L }
                    ?: parseMtpDateTimeToMillis(objectInfo?.captureDate.orEmpty())
            )
        }

        val orderedCandidates = candidates.sortedWith(
            compareByDescending<MtpRootCandidate> { it.priority }
                .thenByDescending { it.dateKey }
                .thenByDescending { it.modifiedTime }
                .thenByDescending { it.name }
        )
        appLogger.debug(
            "UsbMtpClient",
            "Prioritized raw MTP children: ${orderedCandidates.joinToString { it.name.ifBlank { "#${it.handle}" } }}"
        )
        return orderedCandidates.map { it.handle }.toIntArray()
    }

    private fun collectMtpFiles(
        mtpDevice: MtpDevice,
        storageId: Int,
        objectHandle: Int,
        storageLabel: String,
        parentSegments: List<String>,
        visitedHandles: MutableSet<Int>,
        files: MutableList<CameraFile>,
        depth: Int,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ) {
        if (depth > MAX_MTP_DEPTH || !visitedHandles.add(objectHandle)) return

        val objectInfo = runCatching { mtpDevice.getObjectInfo(objectHandle) }
            .onFailure { error ->
                appLogger.error(
                    "UsbMtpClient",
                    "getObjectInfo failed for handle $objectHandle: ${error.message}"
                )
            }
            .getOrNull() ?: return

        val objectName = safeMtpObjectName(objectInfo, objectHandle)
        if (objectName.isBlank()) return

        val isDirectory = objectInfo.format == MtpConstants.FORMAT_ASSOCIATION ||
            objectInfo.associationType == MtpConstants.ASSOCIATION_TYPE_GENERIC_FOLDER

        if (isDirectory) {
            val childHandles = getObjectHandlesSafely(mtpDevice, storageId, objectHandle)
            prioritizeMtpRootHandles(mtpDevice, childHandles).forEach { childHandle ->
                collectMtpFiles(
                    mtpDevice = mtpDevice,
                    storageId = storageId,
                    objectHandle = childHandle,
                    storageLabel = storageLabel,
                    parentSegments = parentSegments + objectName,
                    visitedHandles = visitedHandles,
                    files = files,
                    depth = depth + 1,
                    fileTypeFilter = fileTypeFilter,
                    publishProgress = publishProgress
                )
            }
            publishProgress(true)
            return
        }

        val filesBeforeObject = files.size
        addMtpMediaFile(
            objectHandle = objectHandle,
            objectInfo = objectInfo,
            objectName = objectName,
            storageLabel = storageLabel,
            parentSegments = parentSegments,
            fileTypeFilter = fileTypeFilter,
            files = files
        )
        if (files.size > filesBeforeObject) {
            publishProgress(false)
        }
    }

    private fun collectMtpFilesFlat(
        mtpDevice: MtpDevice,
        objectHandles: Iterable<MtpHandleCandidate>,
        storageLabel: String,
        files: MutableList<CameraFile>,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ): Int {
        val existingHandles = files.mapNotNull { parseMtpObjectHandle(it.path) }.toMutableSet()
        var addedCount = 0
        var skippedUnsupportedCount = 0
        val skippedSamples = mutableListOf<String>()
        val originalHandleCandidates = objectHandles.toList()
        val handleCandidates = if (originalHandleCandidates.size >= MTP_HANDLE_ONLY_LISTING_THRESHOLD) {


            originalHandleCandidates.sortedByDescending { it.handle }
        } else {
            originalHandleCandidates
        }
        handleCandidates.forEach { candidate ->
            val objectHandle = candidate.handle
            if (!existingHandles.add(objectHandle)) return@forEach
            val canInferHandleOnlyName = canInferHandleOnlyMediaName(candidate.formatHint)
            val objectInfo = runCatching { mtpDevice.getObjectInfo(objectHandle) }
                .onFailure { error ->
                    appLogger.error(
                        "UsbMtpClient",
                        "flat getObjectInfo failed for handle $objectHandle: ${error.message}"
                    )
                }
                .getOrNull()
            if (objectInfo == null) {
                appLogger.warning(
                    "UsbMtpClient",
                    "MTP getObjectInfo unavailable for handle $objectHandle from $storageLabel"
                )
                if (canInferHandleOnlyName && addMtpHandleOnlyMediaFile(objectHandle, candidate.formatHint, storageLabel, fileTypeFilter, files)) {
                    addedCount += 1
                    publishProgress(false)
                }
                return@forEach
            }
            val objectName = safeMtpObjectName(objectInfo, objectHandle)
            val isDirectory = objectInfo.format == MtpConstants.FORMAT_ASSOCIATION ||
                objectInfo.associationType == MtpConstants.ASSOCIATION_TYPE_GENERIC_FOLDER
            if (isDirectory) return@forEach


            if (candidate.formatHint == MtpConstants.FORMAT_UNDEFINED && !isSupportedUsbMediaName(objectName)) {
                return@forEach
            }

            val before = files.size
            addMtpMediaFile(
                objectHandle = objectHandle,
                objectInfo = objectInfo,
                objectName = objectName,
                formatHint = candidate.formatHint,
                storageLabel = storageLabel,
                parentSegments = emptyList(),
                fileTypeFilter = fileTypeFilter,
                files = files
            )
            if (files.size > before) {
                addedCount += 1
                publishProgress(false)
            } else {
                skippedUnsupportedCount += 1
                if (skippedSamples.size < MTP_SKIPPED_SAMPLE_LIMIT) {
                    skippedSamples += "$objectName(format=${objectInfo.format}, hint=${candidate.formatHint})"
                }
            }
        }
        if (addedCount == 0 && skippedUnsupportedCount > 0) {
            appLogger.warning(
                "UsbMtpClient",
                "MTP flat browse skipped $skippedUnsupportedCount unsupported objects from $storageLabel; samples=${skippedSamples.joinToString()}"
            )
        }
        return addedCount
    }

    private fun collectMtpFilesFast(
        mtpDevice: MtpDevice,
        storageId: Int,
        storageLabel: String,
        files: MutableList<CameraFile>,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ): MtpFastBrowseResult {
        val candidateHandles = LinkedHashMap<Int, Int>()
        var coveredAllObjects = false
        for (format in mtpFastMediaFormatsFor(fileTypeFilter)) {
            val handles = getObjectHandlesSafely(
                mtpDevice = mtpDevice,
                storageId = storageId,
                parentHandle = MTP_ALL_OBJECTS_HANDLE,
                format = format
            )
            if (handles.isNotEmpty()) {
                appLogger.debug(
                    "UsbMtpClient",
                    "Fast MTP browse format $format exposed ${handles.size} handles for $storageLabel"
                )
                handles.forEach { handle ->
                    candidateHandles.putIfAbsent(handle, format)
                }
            }
        }

        if (candidateHandles.isEmpty()) {
            val handles = getObjectHandlesSafely(mtpDevice, storageId, MTP_ALL_OBJECTS_HANDLE)
            if (handles.isNotEmpty()) {
                coveredAllObjects = true
                appLogger.debug(
                    "UsbMtpClient",
                    "Fast MTP browse all-object fallback exposed ${handles.size} handles for $storageLabel"
                )
                handles.forEach { handle ->
                    candidateHandles.putIfAbsent(handle, MTP_FORMAT_UNKNOWN)
                }
            }
        } else {
            val allHandles = getObjectHandlesSafely(mtpDevice, storageId, MTP_ALL_OBJECTS_HANDLE)
            coveredAllObjects = allHandles.isNotEmpty()
            val addedUnknownHandles = allHandles.count { handle ->
                candidateHandles.putIfAbsent(handle, MTP_FORMAT_UNKNOWN) == null
            }
            if (addedUnknownHandles > 0) {
                appLogger.info(
                    "UsbMtpClient",
                    "Fast MTP browse merged $addedUnknownHandles all-object handles for $storageLabel so vendor/private RAW and video formats are not skipped"
                )
            }
        }

        if (candidateHandles.isEmpty()) return MtpFastBrowseResult()
        val addedCount = collectMtpFilesFlat(
            mtpDevice = mtpDevice,
            objectHandles = candidateHandles.map { (handle, formatHint) ->
                MtpHandleCandidate(handle = handle, formatHint = formatHint)
            },
            storageLabel = storageLabel,
            files = files,
            fileTypeFilter = fileTypeFilter,
            publishProgress = publishProgress
        )
        return MtpFastBrowseResult(addedCount = addedCount, coveredAllObjects = coveredAllObjects)
    }

    private fun collectRawMtpFiles(
        transport: MtpRawTransport,
        storageId: Int,
        objectHandle: Int,
        storageLabel: String,
        parentSegments: List<String>,
        visitedHandles: MutableSet<Int>,
        files: MutableList<CameraFile>,
        depth: Int,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ) {
        if (depth > MAX_MTP_DEPTH || !visitedHandles.add(objectHandle)) return

        val objectInfo = transport.getObjectInfo(objectHandle) ?: return
        val objectName = safeRawMtpObjectName(objectInfo, objectHandle)
        if (objectName.isBlank()) return

        val isDirectory = objectInfo.format == MtpConstants.FORMAT_ASSOCIATION ||
            objectInfo.associationType == MtpConstants.ASSOCIATION_TYPE_GENERIC_FOLDER
        if (isDirectory) {
            val childHandles = transport.getObjectHandles(
                storageId = storageId,
                objectFormat = MTP_FORMAT_UNKNOWN,
                associationHandle = objectHandle
            ) ?: intArrayOf()
            prioritizeRawMtpChildHandles(
                transport = transport,
                childHandles = childHandles,
                visitedHandles = visitedHandles
            ).forEach { childHandle ->
                collectRawMtpFiles(
                    transport = transport,
                    storageId = storageId,
                    objectHandle = childHandle,
                    storageLabel = storageLabel,
                    parentSegments = parentSegments + objectName,
                    visitedHandles = visitedHandles,
                    files = files,
                    depth = depth + 1,
                    fileTypeFilter = fileTypeFilter,
                    publishProgress = publishProgress
                )
            }
            publishProgress(true)
            return
        }

        val filesBeforeObject = files.size
        addRawMtpMediaFile(
            objectHandle = objectHandle,
            objectInfo = objectInfo,
            objectName = objectName,
            storageLabel = storageLabel,
            parentSegments = parentSegments,
            fileTypeFilter = fileTypeFilter,
            files = files
        )
        if (files.size > filesBeforeObject) {
            publishProgress(false)
        }
    }

    private fun collectRawMtpFilesFlat(
        transport: MtpRawTransport,
        objectHandles: Iterable<MtpHandleCandidate>,
        storageLabel: String,
        files: MutableList<CameraFile>,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ): Int {
        val existingHandles = files.mapNotNull { parseMtpObjectHandle(it.path) }.toMutableSet()
        var addedCount = 0
        var skippedUnsupportedCount = 0
        val skippedSamples = mutableListOf<String>()
        val originalHandleCandidates = objectHandles.toList()


        val handleCandidates = originalHandleCandidates.sortedByDescending { it.handle }

        val knownFormatCount = handleCandidates.count { canInferHandleOnlyMediaName(it.formatHint) }
        val useHandleOnlyFastPath =
            handleCandidates.size >= MTP_HANDLE_ONLY_LISTING_THRESHOLD &&
                knownFormatCount >= (handleCandidates.size * 3 / 4)

        if (useHandleOnlyFastPath) {


            val phase1Start = System.currentTimeMillis()
            handleCandidates.forEach { candidate ->
                val objectHandle = candidate.handle
                if (!existingHandles.add(objectHandle)) return@forEach
                if (!canInferHandleOnlyMediaName(candidate.formatHint)) {

                    return@forEach
                }
                if (addMtpHandleOnlyMediaFile(
                        objectHandle = objectHandle,
                        formatHint = candidate.formatHint,
                        storageLabel = storageLabel,
                        fileTypeFilter = fileTypeFilter,
                        files = files
                    )
                ) {
                    addedCount += 1
                    publishProgress(false)
                }
            }
            publishProgress(true)
            appLogger.info(
                "UsbMtpClient",
                "Raw MTP handle-only fast listing added $addedCount/${handleCandidates.size} " +
                    "from $storageLabel in ${System.currentTimeMillis() - phase1Start}ms"
            )





            appLogger.info(
                "UsbMtpClient",
                "Raw MTP handle-only deferred enrich for top $MTP_HANDLE_ONLY_ENRICH_COUNT of " +
                    "${handleCandidates.size} handles from $storageLabel"
            )
            return addedCount
        }

        handleCandidates.forEach { candidate ->
            val objectHandle = candidate.handle
            if (!existingHandles.add(objectHandle)) return@forEach
            val canInferHandleOnlyName = canInferHandleOnlyMediaName(candidate.formatHint)
            val objectInfo = transport.getObjectInfo(objectHandle)
            if (objectInfo == null) {
                appLogger.warning(
                    "UsbMtpClient",
                    "Raw MTP getObjectInfo unavailable for handle $objectHandle from $storageLabel"
                )
                if (canInferHandleOnlyName && addMtpHandleOnlyMediaFile(objectHandle, candidate.formatHint, storageLabel, fileTypeFilter, files)) {
                    addedCount += 1
                    publishProgress(false)
                }
                return@forEach
            }

            val objectName = safeRawMtpObjectName(objectInfo, objectHandle)
            val isDirectory = objectInfo.format == MtpConstants.FORMAT_ASSOCIATION ||
                objectInfo.associationType == MtpConstants.ASSOCIATION_TYPE_GENERIC_FOLDER
            if (isDirectory) return@forEach

            if (candidate.formatHint == MtpConstants.FORMAT_UNDEFINED && !isSupportedUsbMediaName(objectName)) {
                return@forEach
            }

            val before = files.size
            addRawMtpMediaFile(
                objectHandle = objectHandle,
                objectInfo = objectInfo,
                objectName = objectName,
                formatHint = candidate.formatHint,
                storageLabel = storageLabel,
                parentSegments = emptyList(),
                fileTypeFilter = fileTypeFilter,
                files = files
            )
            if (files.size > before) {
                addedCount += 1
                publishProgress(false)
            } else {
                skippedUnsupportedCount += 1
                if (skippedSamples.size < MTP_SKIPPED_SAMPLE_LIMIT) {
                    skippedSamples += "$objectName(format=${objectInfo.format}, hint=${candidate.formatHint})"
                }
            }
        }
        if (addedCount == 0 && skippedUnsupportedCount > 0) {
            appLogger.warning(
                "UsbMtpClient",
                "Raw MTP flat browse skipped $skippedUnsupportedCount unsupported objects from $storageLabel; samples=${skippedSamples.joinToString()}"
            )
        }
        return addedCount
    }

    private fun collectRawMtpFilesFast(
        transport: MtpRawTransport,
        storageId: Int,
        storageLabel: String,
        files: MutableList<CameraFile>,
        fileTypeFilter: FileType?,
        publishProgress: (Boolean) -> Unit
    ): MtpFastBrowseResult {
        val candidateHandles = LinkedHashMap<Int, Int>()
        var coveredAllObjects = false
        for (format in mtpFastMediaFormatsFor(fileTypeFilter)) {
            val handles = transport.getObjectHandles(
                storageId = storageId,
                objectFormat = format,
                associationHandle = MTP_ALL_OBJECTS_HANDLE,
                timeoutMs = MTP_FAST_HANDLE_QUERY_TIMEOUT_MS
            ) ?: intArrayOf()
            if (handles.isNotEmpty()) {
                appLogger.debug(
                    "UsbMtpClient",
                    "Raw MTP fast browse format $format exposed ${handles.size} handles for $storageLabel"
                )
                handles.forEach { handle ->
                    candidateHandles.putIfAbsent(handle, format)
                }
            }
        }

        if (candidateHandles.isEmpty()) {
            val handles = transport.getObjectHandles(
                storageId = storageId,
                objectFormat = MTP_FORMAT_UNKNOWN,
                associationHandle = MTP_ALL_OBJECTS_HANDLE,
                timeoutMs = MTP_FAST_HANDLE_QUERY_TIMEOUT_MS
            ) ?: intArrayOf()
            if (handles.isNotEmpty()) {
                coveredAllObjects = true
                appLogger.debug(
                    "UsbMtpClient",
                    "Raw MTP all-object fallback exposed ${handles.size} handles for $storageLabel"
                )
                handles.forEach { handle ->
                    candidateHandles.putIfAbsent(handle, MTP_FORMAT_UNKNOWN)
                }
            }
        } else {
            val allHandles = transport.getObjectHandles(
                storageId = storageId,
                objectFormat = MTP_FORMAT_UNKNOWN,
                associationHandle = MTP_ALL_OBJECTS_HANDLE,
                timeoutMs = MTP_FAST_HANDLE_QUERY_TIMEOUT_MS
            ) ?: intArrayOf()
            coveredAllObjects = allHandles.isNotEmpty()
            val addedUnknownHandles = allHandles.count { handle ->
                candidateHandles.putIfAbsent(handle, MTP_FORMAT_UNKNOWN) == null
            }
            if (addedUnknownHandles > 0) {
                appLogger.info(
                    "UsbMtpClient",
                    "Raw MTP fast browse merged $addedUnknownHandles all-object handles for $storageLabel so vendor/private RAW and video formats are not skipped"
                )
            }
        }

        if (candidateHandles.isEmpty()) return MtpFastBrowseResult()
        val addedCount = collectRawMtpFilesFlat(
            transport = transport,
            objectHandles = candidateHandles.map { (handle, formatHint) ->
                MtpHandleCandidate(handle = handle, formatHint = formatHint)
            },
            storageLabel = storageLabel,
            files = files,
            fileTypeFilter = fileTypeFilter,
            publishProgress = publishProgress
        )
        return MtpFastBrowseResult(addedCount = addedCount, coveredAllObjects = coveredAllObjects)
    }

    private fun shouldSkipSlowRecursiveBrowseAfterFastResult(
        fastBrowseResult: MtpFastBrowseResult,
        fastBrowseFiles: List<CameraFile>,
        fileTypeFilter: FileType?
    ): Boolean {
        if (fastBrowseResult.addedCount <= 0) return false
        if (!fastBrowseResult.coveredAllObjects) return false


        if (fastBrowseResult.addedCount >= MTP_HANDLE_ONLY_LISTING_THRESHOLD) return true
        if (!hasAnyRealUsbFileName(fastBrowseFiles)) return false
        if (fileTypeFilter != null) return true
        return fastBrowseFiles.any { it.type == FileType.VIDEO }
    }

    private fun addMtpMediaFile(
        objectHandle: Int,
        objectInfo: MtpObjectInfo,
        objectName: String,
        formatHint: Int = MTP_FORMAT_UNKNOWN,
        storageLabel: String,
        parentSegments: List<String>,
        fileTypeFilter: FileType?,
        files: MutableList<CameraFile>
    ): Boolean {
        if (files.any { parseMtpObjectHandle(it.path) == objectHandle }) return false

        val displayName = resolveMtpMediaFileName(
            objectInfo = objectInfo,
            objectName = objectName,
            objectHandle = objectHandle,
            formatHint = formatHint
        ) ?: return false
        val fileType = determineFileType(displayName)
        if (!matchesFileTypeFilter(fileType, fileTypeFilter)) return false

        val directorySegments = parentSegments.filter { it.isNotBlank() }
        val relativeDirectory = directorySegments.joinToString("/")
        val displayDirectory = buildDisplayDirectory(storageLabel, relativeDirectory)
        val relativeSegments = (directorySegments + displayName).filter { it.isNotBlank() }
        val virtualPath = buildMtpVirtualPath(objectHandle, relativeSegments)
        val modifiedTime = normalizeMtpTimestamp(objectInfo.dateModified)

        files += CameraFile(
            name = displayName,
            path = virtualPath,
            size = objectInfo.compressedSizeLong.coerceAtLeast(0L),
            type = fileType,
            modifiedTime = modifiedTime,
            thumbnailUri = virtualPath,
            directory = displayDirectory,
            imageWidth = objectInfo.imagePixWidth,
            imageHeight = objectInfo.imagePixHeight
        )
        return true
    }

    private fun addRawMtpMediaFile(
        objectHandle: Int,
        objectInfo: MtpRawObjectInfo,
        objectName: String,
        formatHint: Int = MTP_FORMAT_UNKNOWN,
        storageLabel: String,
        parentSegments: List<String>,
        fileTypeFilter: FileType?,
        files: MutableList<CameraFile>
    ): Boolean {
        if (files.any { parseMtpObjectHandle(it.path) == objectHandle }) return false

        val displayName = resolvePtpMediaFileName(
            objectName = objectName,
            objectHandle = objectHandle,
            objectFormat = objectInfo.format,
            formatHint = formatHint
        ) ?: return false
        val fileType = determineFileType(displayName)
        if (!matchesFileTypeFilter(fileType, fileTypeFilter)) return false

        val directorySegments = parentSegments.filter { it.isNotBlank() }
        val relativeDirectory = directorySegments.joinToString("/")
        val displayDirectory = buildDisplayDirectory(storageLabel, relativeDirectory)
        val relativeSegments = (directorySegments + displayName).filter { it.isNotBlank() }
        val virtualPath = buildMtpVirtualPath(objectHandle, relativeSegments)
        if (files.any { it.path == virtualPath }) return false
        val modifiedTime = parseMtpDateTimeToMillis(objectInfo.modificationDate)
            .takeIf { it > 0L }
            ?: parseMtpDateTimeToMillis(objectInfo.captureDate)

        files += CameraFile(
            name = displayName,
            path = virtualPath,
            size = objectInfo.compressedSize.coerceAtLeast(0L),
            type = fileType,
            modifiedTime = modifiedTime,
            thumbnailUri = virtualPath,
            directory = displayDirectory,
            imageWidth = objectInfo.imagePixWidth,
            imageHeight = objectInfo.imagePixHeight
        )
        return true
    }

    private fun addMtpHandleOnlyMediaFile(
        objectHandle: Int,
        formatHint: Int,
        storageLabel: String,
        fileTypeFilter: FileType?,
        files: MutableList<CameraFile>
    ): Boolean {
        val extension = resolveMtpMediaExtension(
            objectFormat = MTP_FORMAT_UNKNOWN,
            formatHint = formatHint
        ) ?: if (formatHint != MTP_FORMAT_UNKNOWN && formatHint != MtpConstants.FORMAT_UNDEFINED) "BIN" else return false
        val displayName = "object_$objectHandle.$extension"
        val fileType = determineFileType(displayName)
        if (!matchesFileTypeFilter(fileType, fileTypeFilter)) return false
        val virtualPath = buildMtpVirtualPath(objectHandle, listOf(displayName))
        if (files.any { it.path == virtualPath }) return false
        files += CameraFile(
            name = displayName,
            path = virtualPath,
            size = 0L,
            type = fileType,
            modifiedTime = 0L,
            thumbnailUri = virtualPath,
            directory = storageLabel
        )
        return true
    }

    private fun canInferHandleOnlyMediaName(formatHint: Int): Boolean {
        if (formatHint == MTP_FORMAT_UNKNOWN || formatHint == MtpConstants.FORMAT_UNDEFINED) return false
        return resolveMtpMediaExtension(
            objectFormat = MTP_FORMAT_UNKNOWN,
            formatHint = formatHint
        ) != null
    }

    private fun isMtpDocumentsProviderAvailable(): Boolean {
        if (mtpDocumentsProviderDenied) return false
        return try {
            val providerInfo = context.packageManager.resolveContentProvider(MTP_AUTHORITY, 0)
            providerInfo != null
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun browseFilesViaDocumentsProvider(device: UsbDevice): List<CameraFile> {
        val result = withTimeoutOrNull(15_000L) {
            val files = mutableListOf<CameraFile>()
            try {
                appLogger.debug(
                    "UsbMtpClient",
                    "Browsing files via DocumentsProvider for device: ${device.deviceName}, vendorId=${device.vendorId}, class=${device.deviceClass}"
                )
                val rootsUri = DocumentsContract.buildRootsUri(MTP_AUTHORITY)
                val roots = queryRoots(rootsUri)
                appLogger.debug("UsbMtpClient", "Found ${roots.size} MTP roots through DocumentsProvider")

                for (root in roots) {
                    appLogger.debug("UsbMtpClient", "Root: ${root.rootId}, title=${root.title}, uri=${root.uri}")
                    val rootDocumentId = runCatching { DocumentsContract.getTreeDocumentId(root.uri) }
                        .getOrElse { DocumentsContract.getDocumentId(root.uri) }
                    browseTree(
                        treeUri = root.uri,
                        documentId = rootDocumentId,
                        displayDirectory = root.title.ifBlank { "MTP" },
                        files = files,
                        depth = 0,
                        maxDepth = MAX_MTP_DEPTH
                    )
                }

                appLogger.debug("UsbMtpClient", "DocumentsProvider browse found ${files.size} media files")
                files.sortedByDescending { it.modifiedTime }
            } catch (e: SecurityException) {
                mtpDocumentsProviderDenied = true
                appLogger.warning(
                    "UsbMtpClient",
                    "MTP DocumentsProvider access denied; future direct provider fallbacks will be skipped: ${e.message}"
                )
                emptyList()
            } catch (e: Exception) {
                appLogger.error("UsbMtpClient", "Failed to browse files via DocumentsProvider: ${e.message}")
                emptyList()
            }
        }
        if (result == null) {
            appLogger.warning("UsbMtpClient", "DocumentsProvider query timed out after 15000ms")
            return emptyList()
        }
        return result
    }

    suspend fun browseFilesViaDocumentTreeUri(treeUri: Uri): List<CameraFile> {
        val result = withTimeoutOrNull(30_000L) {
            val files = mutableListOf<CameraFile>()
            try {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }.onFailure { error ->
                    appLogger.debug(
                        "UsbMtpClient",
                        "Persisting authorized MTP/SAF tree permission was not available: ${error.message}"
                    )
                }
                val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
                appLogger.info(
                    "UsbMtpClient",
                    "Browsing authorized MTP/SAF tree: rootDocumentId=$rootDocumentId uri=$treeUri"
                )
                browseTree(
                    treeUri = treeUri,
                    documentId = rootDocumentId,
                    displayDirectory = "MTP",
                    files = files,
                    depth = 0,
                    maxDepth = MAX_MTP_DEPTH
                )
                appLogger.info(
                    "UsbMtpClient",
                    "Authorized MTP/SAF tree browse found ${files.size} media files video=${files.count { it.type == FileType.VIDEO }}"
                )
                files.sortedByDescending { it.modifiedTime }
            } catch (e: SecurityException) {
                appLogger.warning("UsbMtpClient", "Authorized MTP/SAF tree browse denied: ${e.message}")
                emptyList()
            } catch (e: Exception) {
                appLogger.error("UsbMtpClient", "Authorized MTP/SAF tree browse failed: ${e.message}")
                emptyList()
            }
        }
        if (result == null) {
            appLogger.warning("UsbMtpClient", "Authorized MTP/SAF tree query timed out after 30000ms")
            return emptyList()
        }
        return result
    }

    private data class MtpRoot(val rootId: String, val title: String, val uri: Uri)

    private fun queryRoots(rootsUri: Uri): List<MtpRoot> {
        val roots = mutableListOf<MtpRoot>()
        try {
            context.contentResolver.query(rootsUri, null, null, null, null)?.use { cursor ->
                val rootIdCol = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_ROOT_ID)
                val titleCol = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_TITLE)
                val documentIdCol = cursor.getColumnIndex(DocumentsContract.Root.COLUMN_DOCUMENT_ID)

                while (cursor.moveToNext()) {
                    val rootId = if (rootIdCol >= 0) cursor.getString(rootIdCol) else continue
                    val title = if (titleCol >= 0) cursor.getString(titleCol) else ""
                    val documentId = if (documentIdCol >= 0) cursor.getString(documentIdCol) else continue

                    val treeUri = DocumentsContract.buildTreeDocumentUri(MTP_AUTHORITY, documentId)
                    roots.add(MtpRoot(rootId, title, treeUri))
                }
            }
        } catch (e: SecurityException) {
            mtpDocumentsProviderDenied = true
            appLogger.warning(
                "UsbMtpClient",
                "queryRoots denied by MTP DocumentsProvider; skipping provider fallback until app restart: ${e.message}"
            )
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "queryRoots failed: ${e.message}")
        }
        return roots
    }

    private fun browseTree(
        treeUri: Uri,
        documentId: String,
        displayDirectory: String,
        files: MutableList<CameraFile>,
        depth: Int,
        maxDepth: Int
    ) {
        if (depth >= maxDepth) return

        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)

            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_FLAGS
                ),
                null,
                null,
                "${DocumentsContract.Document.COLUMN_LAST_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modifiedCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val size = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modified = if (!cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                    val mimeType = cursor.getString(mimeCol) ?: ""

                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                        browseTree(
                            treeUri = treeUri,
                            documentId = docId,
                            displayDirectory = buildDisplayDirectory(displayDirectory, name),
                            files = files,
                            depth = depth + 1,
                            maxDepth = maxDepth
                        )
                    } else if (
                        mimeType.startsWith("image/") ||
                        mimeType.startsWith("video/") ||
                        isSupportedUsbMediaName(name)
                    ) {
                        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        files.add(
                            CameraFile(
                                name = name,
                                path = documentUri.toString(),
                                size = size,
                                type = determineFileType(name),
                                modifiedTime = modified,
                                thumbnailUri = documentUri.toString(),
                                directory = displayDirectory
                            )
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            mtpDocumentsProviderDenied = true
            appLogger.warning(
                "UsbMtpClient",
                "browseTree denied by MTP DocumentsProvider; skipping provider fallback until app restart: ${e.message}"
            )
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "browseTree failed at depth $depth: ${e.message}")
        }
    }

    suspend fun downloadFile(
        device: UsbDevice,
        file: CameraFile,
        destinationPath: String,
        onBytesCopied: (Long) -> Unit = {},
        shouldCancel: () -> Boolean = { false }
    ): Boolean {
        return withContext(Dispatchers.IO) {
            appLogger.debug(
                "UsbMtpClient",
                "downloadFile requested for ${file.name} path=${file.path} destination=$destinationPath on ${device.deviceName}"
            )
            if (file.path.startsWith("content://", ignoreCase = true)) {
                return@withContext readFileViaDocumentsProvider(device, file)?.use { inputStream ->
                    copyStreamToDestination(inputStream, destinationPath, file.size, onBytesCopied, shouldCancel)
                } ?: false
            }

            if (usbMassStorageClient.isMassStoragePath(file.path)) {
                return@withContext usbMassStorageClient.downloadFile(
                    device = device,
                    file = file,
                    destinationPath = destinationPath
                )
            }

            val mtpHandle = parseMtpObjectHandle(file.path)
            if (mtpHandle != null) {
                return@withContext downloadFileDirect(
                    device = device,
                    objectHandle = mtpHandle,
                    fileName = file.name,
                    expectedSize = file.size,
                    destinationPath = destinationPath,
                    onBytesCopied = onBytesCopied,
                    shouldCancel = shouldCancel
                )
            }

            readFileViaDocumentsProvider(device, file)?.use { inputStream ->
                copyStreamToDestination(inputStream, destinationPath, file.size, onBytesCopied, shouldCancel)
            } ?: false
        }
    }

    suspend fun readFile(device: UsbDevice, file: CameraFile): InputStream? {
        return withContext(Dispatchers.IO) {
            appLogger.debug(
                "UsbMtpClient",
                "readFile requested for ${file.name} path=${file.path} on ${device.deviceName}"
            )
            if (file.path.startsWith("content://", ignoreCase = true)) {
                return@withContext readFileViaDocumentsProvider(device, file)
            }

            if (usbMassStorageClient.isMassStoragePath(file.path)) {
                return@withContext usbMassStorageClient.readFile(
                    device = device,
                    file = file
                )
            }

            val mtpHandle = parseMtpObjectHandle(file.path)
            if (mtpHandle != null) {
                readFileDirect(device, mtpHandle, file.name)
                    ?.let { return@withContext it }
                appLogger.warning(
                    "UsbMtpClient",
                    "Direct MTP read failed for ${file.path}; DocumentsProvider fallback is not available for direct MTP paths"
                )
                return@withContext null
            }

            readFileViaDocumentsProvider(device, file)
        }
    }

    suspend fun readPartialObject(
        device: UsbDevice,
        file: CameraFile,
        offset: Long = 0L,
        maxBytes: Int = 65536,
        operationTimeoutMs: Long = MTP_PARTIAL_READ_TIMEOUT_MS,
        lockTimeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS,
        allowMtpDeviceFallback: Boolean = true,
        allowFullObjectFallback: Boolean = true
    ): ByteArray? {
        return withContext(Dispatchers.IO) {
            appLogger.debug(
                "UsbMtpClient",
                "readPartialObject requested for ${file.name} path=${file.path} offset=$offset maxBytes=$maxBytes on ${device.deviceName}"
            )

            val mtpHandle = parseMtpObjectHandle(file.path)
            if (mtpHandle == null) {
                appLogger.debug(
                    "UsbMtpClient",
                    "readPartialObject: path is not an MTP path, partial read not supported for path=${file.path}"
                )
                return@withContext null
            }

            if (offset == 0L) {
                partialObjectCacheFor(device).get(mtpHandle)?.let { cachedBytes ->
                    resolveZeroOffsetPartialCache(
                        cachedBytes = cachedBytes,
                        maxBytes = maxBytes,
                        sourceSize = file.size
                    )?.let { resolvedBytes ->
                        appLogger.debug(
                            "UsbMtpClient",
                            "readPartialObject cache hit for handle $mtpHandle on ${device.deviceName}: cached=${cachedBytes.size} requested=$maxBytes"
                        )
                        return@withContext resolvedBytes
                    }
                    appLogger.debug(
                        "UsbMtpClient",
                        "readPartialObject cache too small for handle $mtpHandle on ${device.deviceName}: cached=${cachedBytes.size} requested=$maxBytes; reading larger partial object"
                    )
                }
            }

            val deviceKey = device.deviceName
            if (shouldTryRawMtpBeforeFramework(device) && offset == 0L) {










                if (partialObjectSupportedByDevice[deviceKey] != false) {
                    val partialBytes = runMtpOperation(
                        operationName = "raw-partial-object handle=$mtpHandle max=$maxBytes",
                        timeoutMs = operationTimeoutMs.coerceAtLeast(MTP_PARTIAL_READ_TIMEOUT_MS),
                        fallback = null as ByteArray?
                    ) {
                        tryWithDeviceWriteLock(deviceKey, fallback = null as ByteArray?, lockTimeoutMs = lockTimeoutMs) {
                            readPartialObjectViaRawMtpLocked(
                                device = device,
                                objectHandle = mtpHandle,
                                maxBytes = maxBytes
                            )
                        }
                    }.value
                    if (partialBytes != null && partialBytes.isNotEmpty()) {
                        cachePartialObjectBytes(deviceKey, mtpHandle, partialBytes)
                        appLogger.debug(
                            "UsbMtpClient",
                            "Raw MTP GetPartialObject read ${partialBytes.size} bytes for Sony handle $mtpHandle"
                        )
                        return@withContext partialBytes
                    }
                    appLogger.debug(
                        "UsbMtpClient",
                        "Raw MTP GetPartialObject returned null for Sony handle $mtpHandle; falling back to object-prefix"
                    )
                }




                val prefixBytes = runMtpOperation(
                    operationName = "raw-object-prefix handle=$mtpHandle max=$maxBytes",
                    timeoutMs = operationTimeoutMs.coerceAtLeast(MTP_PARTIAL_READ_TIMEOUT_MS),
                    fallback = null as ByteArray?
                ) {
                    tryWithDeviceWriteLock(deviceKey, fallback = null as ByteArray?, lockTimeoutMs = lockTimeoutMs) {
                        readObjectPrefixViaRawMtpLocked(
                            device = device,
                            objectHandle = mtpHandle,
                            fileName = file.name,
                            maxBytes = maxBytes
                        )
                    }
                }.value
                if (prefixBytes != null && prefixBytes.isNotEmpty()) {
                    cachePartialObjectBytes(deviceKey, mtpHandle, prefixBytes)
                    appLogger.debug(
                        "UsbMtpClient",
                        "Raw MTP object prefix read ${prefixBytes.size} bytes for Sony handle $mtpHandle"
                    )
                    return@withContext prefixBytes
                }
                appLogger.debug(
                    "UsbMtpClient",
                    "Raw MTP object prefix read returned null for Sony handle $mtpHandle"
                )
                return@withContext null
            }

            if (prefersFrameworkPartialThumbnails(device) && allowMtpDeviceFallback) {
                val frameworkBytes = runMtpOperation(
                    operationName = "partial-read-framework handle=$mtpHandle offset=$offset max=$maxBytes",
                    timeoutMs = operationTimeoutMs,
                    fallback = null as ByteArray?
                ) {
                    readPartialObjectViaMtpDevice(
                        device = device,
                        objectHandle = mtpHandle,
                        offset = offset,
                        maxBytes = maxBytes,
                        fileSize = file.size,
                        lockTimeoutMs = lockTimeoutMs,
                        allowFullObjectFallback = allowFullObjectFallback
                    )
                }.value
                if (frameworkBytes != null && frameworkBytes.isNotEmpty()) {
                    if (offset == 0L) {
                        cachePartialObjectBytes(deviceKey, mtpHandle, frameworkBytes)
                    }
                    return@withContext frameworkBytes
                }
                appLogger.debug(
                    "UsbMtpClient",
                    "Framework partial read returned null for Sony handle $mtpHandle"
                )
                return@withContext null
            }

            if (partialObjectSupportedByDevice[deviceKey] == false) {
                appLogger.debug(
                    "UsbMtpClient",
                    "readPartialObject: device $deviceKey previously reported GetPartialObject not supported"
                )
                if (!allowMtpDeviceFallback) return@withContext null
                if (!allowFullObjectFallback) {
                    appLogger.debug(
                        "UsbMtpClient",
                        "readPartialObject: full object fallback disabled for handle $mtpHandle on $deviceKey"
                    )
                    return@withContext null
                }
                if (shouldTryRawMtpBeforeFramework(device)) return@withContext null
                return@withContext readPartialObjectViaMtpDevice(
                    device = device,
                    objectHandle = mtpHandle,
                    offset = offset,
                    maxBytes = maxBytes,
                    fileSize = file.size,
                    allowFullObjectFallback = allowFullObjectFallback
                )
            }

            val result = runMtpOperation(
                operationName = "partial-read handle=$mtpHandle offset=$offset max=$maxBytes",
                timeoutMs = operationTimeoutMs,
                fallback = null as ByteArray?
            ) {
                    tryWithDeviceWriteLock(deviceKey, fallback = null as ByteArray?, lockTimeoutMs = lockTimeoutMs) {
                    readPartialObjectDirect(device, mtpHandle, offset, maxBytes)
                }
            }

            if (result.value == null && partialObjectSupportedByDevice[deviceKey] != false) {
                appLogger.debug(
                    "UsbMtpClient",
                    "readPartialObject returned null for handle $mtpHandle on $deviceKey"
                )
            }

            if (
                result.value == null &&
                shouldUseFullObjectPartialFallback(
                    allowMtpDeviceFallback = allowMtpDeviceFallback,
                    allowFullObjectFallback = allowFullObjectFallback,
                    rawFirstDevice = shouldTryRawMtpBeforeFramework(device)
                )
            ) {
                appLogger.info("UsbMtpClient", "Raw partial read failed for handle $mtpHandle, trying MtpDevice fallback")
                val fallbackBytes = runMtpOperation(
                    operationName = "partial-read-mtpdevice handle=$mtpHandle offset=$offset max=$maxBytes",
                    timeoutMs = operationTimeoutMs,
                    fallback = null as ByteArray?
                ) {
                    readPartialObjectViaMtpDevice(
                        device = device,
                        objectHandle = mtpHandle,
                        offset = offset,
                        maxBytes = maxBytes,
                        fileSize = file.size,
                        lockTimeoutMs = lockTimeoutMs,
                        allowFullObjectFallback = allowFullObjectFallback
                    )
                }.value
                fallbackBytes?.let { bytes ->
                    if (offset == 0L && bytes.isNotEmpty()) {
                        cachePartialObjectBytes(deviceKey, mtpHandle, bytes)
                    }
                }
                return@withContext fallbackBytes
            }

            result.value?.let { bytes ->
                if (offset == 0L && bytes.isNotEmpty()) {
                    cachePartialObjectBytes(deviceKey, mtpHandle, bytes)
                }
            }
            result.value
        }
    }

    private fun readObjectPrefixViaRawMtpLocked(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String,
        maxBytes: Int
    ): ByteArray? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for raw MTP object prefix read: ${device.deviceName}")
            return null
        }

        val transport = acquireRawTransportLocked(device)
        if (transport == null) {
            appLogger.debug("UsbMtpClient", "Raw MTP object prefix: MtpRawTransport.open failed for ${device.deviceName}")
            return null
        }

        return try {
            readObjectPrefixOnTransportLocked(
                device = device,
                transport = transport,
                objectHandle = objectHandle,
                fileName = fileName,
                maxBytes = maxBytes
            )
        } catch (e: Exception) {
            appLogger.warning("UsbMtpClient", "Raw MTP object prefix read failed for handle $objectHandle: ${e.message}")
            invalidateRawTransportLocked(device.deviceName, transport)
            null
        }
    }



    private fun readPartialObjectViaRawMtpLocked(
        device: UsbDevice,
        objectHandle: Int,
        maxBytes: Int
    ): ByteArray? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for raw MTP partial object read: ${device.deviceName}")
            return null
        }

        val transport = acquireRawTransportLocked(device)
        if (transport == null) {
            appLogger.debug("UsbMtpClient", "Raw MTP partial object: MtpRawTransport.open failed for ${device.deviceName}")
            return null
        }

        return try {
            val bytes = transport.getPartialObject(objectHandle, 0L, maxBytes)
            if (!transport.partialObjectSupported) {
                partialObjectSupportedByDevice[device.deviceName] = false
                appLogger.info(
                    "UsbMtpClient",
                    "GetPartialObject not supported by ${device.deviceName}; will fall back to object-prefix reads"
                )
                return null
            }
            bytes?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            appLogger.warning("UsbMtpClient", "Raw MTP partial object read failed for handle $objectHandle: ${e.message}")
            invalidateRawTransportLocked(device.deviceName, transport)
            null
        }
    }



    private fun readObjectPrefixOnTransportLocked(
        device: UsbDevice,
        transport: MtpRawTransport,
        objectHandle: Int,
        fileName: String,
        maxBytes: Int
    ): ByteArray? {
        var active = transport
        if (active.transportBroken || !active.isReusable) {
            invalidateRawTransportLocked(device.deviceName, active)
            active = acquireRawTransportLocked(device) ?: return null
        }



        var prefix = active.getObjectPrefix(objectHandle, maxBytes)
            ?.takeIf { it.isNotEmpty() }

        val canResolveByName = fileName.isNotBlank() &&
            !fileName.startsWith("object_", ignoreCase = true)

        if (prefix == null && canResolveByName) {
            appLogger.debug(
                "UsbMtpClient",
                "Raw MTP object prefix miss for handle $objectHandle (${fileName}); retrying with session handle resolve"
            )
            if (active.isSessionDirty || !active.isSessionOpen || active.transportBroken) {
                if (!active.reopenSelfManaged()) {
                    invalidateRawTransportLocked(device.deviceName, active)
                    active = acquireRawTransportLocked(device) ?: return null
                }
            }
            val resolvedHandle = resolveRawObjectHandleForCurrentSession(
                device = device,
                transport = active,
                originalHandle = objectHandle,
                fileName = fileName,
                preferNameLookup = true
            ) ?: objectHandle
            if (resolvedHandle != objectHandle) {
                prefix = active.getObjectPrefix(resolvedHandle, maxBytes)
                    ?.takeIf { it.isNotEmpty() }
            }
        } else if (prefix == null) {

            if (active.isSessionDirty || !active.isSessionOpen) {
                if (active.reopenSelfManaged()) {
                    prefix = active.getObjectPrefix(objectHandle, maxBytes)
                        ?.takeIf { it.isNotEmpty() }
                }
            }
        }






        if (active.isSessionDirty || !active.isSessionOpen) {
            if (!active.reopenSelfManaged()) {
                appLogger.debug(
                    "UsbMtpClient",
                    "Raw MTP reopen after prefix failed for ${device.deviceName}; dropping pool entry"
                )
                invalidateRawTransportLocked(device.deviceName, active)
            }
        } else if (active.transportBroken) {
            invalidateRawTransportLocked(device.deviceName, active)
        }

        return prefix
    }



    private fun acquireRawTransportLocked(device: UsbDevice): MtpRawTransport? {
        if (!hasUsbPermission(device)) return null
        val deviceKey = device.deviceName
        val existing = rawTransportPool[deviceKey]
        if (existing != null) {
            if (existing.isReusable && !existing.transportBroken) {
                if (existing.isSessionOpen || existing.ensureOpenSessionPublic()) {
                    return existing
                }
            }
            invalidateRawTransportLocked(deviceKey, existing)
        }



        val fresh = MtpRawTransport(usbManager, device, appLogger) {
            rawTransportPool.remove(deviceKey)
        }
        if (!fresh.open()) {
            runCatching { fresh.close() }
            return null
        }
        if (!fresh.ensureOpenSessionPublic()) {
            runCatching { fresh.close() }
            return null
        }
        rawTransportPool[deviceKey] = fresh
        appLogger.debug("UsbMtpClient", "Pooled raw MTP transport opened for $deviceKey")
        return fresh
    }

    private fun invalidateRawTransportLocked(deviceKey: String, transport: MtpRawTransport) {
        rawTransportPool.remove(deviceKey, transport)
        runCatching { transport.close() }
    }



    fun releaseCachedTransports(deviceName: String? = null) {
        if (deviceName == null) {
            val keys = rawTransportPool.keys.toList()
            keys.forEach { key ->
                rawTransportPool.remove(key)?.let { transport ->
                    runCatching { transport.close() }
                }
            }
            appLogger.info("UsbMtpClient", "Released all pooled raw MTP transports (${keys.size})")
            return
        }
        rawTransportPool.remove(deviceName)?.let { transport ->
            runCatching { transport.close() }
            appLogger.info("UsbMtpClient", "Released pooled raw MTP transport for $deviceName")
        }
    }

    private fun cachePartialObjectBytes(
        deviceKey: String,
        objectHandle: Int,
        bytes: ByteArray
    ) {
        if (bytes.isEmpty()) return



        val cache = partialObjectCacheByDevice.getOrPut(deviceKey) {
            BoundedThumbnailCache(maxBytes = PARTIAL_OBJECT_CACHE_MAX_BYTES)
        }
        cache.compute(objectHandle) { _, existing ->
            if (shouldReplacePartialObjectCache(existing, bytes)) bytes else existing
        }
    }

    private fun readPartialObjectViaMtpDevice(
        device: UsbDevice,
        objectHandle: Int,
        offset: Long,
        maxBytes: Int,
        fileSize: Long,
        lockTimeoutMs: Long = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS,
        allowFullObjectFallback: Boolean = true
    ): ByteArray? {
        val deviceKey = device.deviceName
        return tryWithDeviceWriteLock(deviceKey, fallback = null as ByteArray?, lockTimeoutMs = lockTimeoutMs) {
            if (!hasUsbPermission(device)) return@tryWithDeviceWriteLock null

            releaseCachedTransports(deviceKey)
            val connection = usbManager.openDevice(device) ?: return@tryWithDeviceWriteLock null
            val mtpDevice = MtpDevice(device)
            try {
                if (!mtpDevice.open(connection)) {
                    appLogger.warning("UsbMtpClient", "MtpDevice fallback: MtpDevice.open failed for ${device.deviceName}")
                    return@tryWithDeviceWriteLock null
                }

                readPartialObjectViaFramework(mtpDevice, objectHandle, offset, maxBytes)
                    ?.let { partialResult -> return@tryWithDeviceWriteLock partialResult }

                if (!allowFullObjectFallback) {
                    appLogger.debug(
                        "UsbMtpClient",
                        "MtpDevice fallback: full object fallback disabled for handle=$objectHandle"
                    )
                    return@tryWithDeviceWriteLock null
                }

                val objectInfo = runCatching { mtpDevice.getObjectInfo(objectHandle) }.getOrNull()
                val objectSize = objectInfo?.compressedSizeLong ?: -1L

                val maxFallbackSize = 10L * 1024L * 1024L
                if (objectSize > maxFallbackSize || fileSize > maxFallbackSize) {
                    appLogger.debug("UsbMtpClient", "MtpDevice fallback: skipping large object handle=$objectHandle size=$objectSize")
                    return@tryWithDeviceWriteLock null
                }

                val fullBytes = runCatching {
                    if (objectSize > 0) {
                        mtpDevice.getObject(objectHandle, objectSize.toInt())
                    } else {
                        mtpDevice.getObject(objectHandle, maxBytes)
                    }
                }.getOrNull()

                val sourceBytes = if (fullBytes != null && fullBytes.isNotEmpty()) {
                    fullBytes
                } else {
                    appLogger.debug("UsbMtpClient", "MtpDevice fallback: getObject returned empty for handle=$objectHandle; trying importFile")
                    val tempFile = File.createTempFile("pixgo-mtp-partial-", ".bin", context.cacheDir)
                    tempFile.delete()
                    try {
                        val imported = mtpDevice.importFile(objectHandle, tempFile.absolutePath)
                        if (!imported || !tempFile.exists() || tempFile.length() <= 0L) {
                            appLogger.debug("UsbMtpClient", "MtpDevice fallback: importFile returned empty for handle=$objectHandle")
                            return@tryWithDeviceWriteLock null
                        }
                        FileInputStream(tempFile).use { input ->
                            if (offset > 0L) {
                                input.skip(offset)
                            }
                            val readLimit = maxBytes.coerceAtMost(tempFile.length().coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                            val buffer = ByteArray(readLimit)
                            val bytesRead = input.read(buffer)
                            if (bytesRead > 0) buffer.copyOf(bytesRead) else null
                        } ?: return@tryWithDeviceWriteLock null
                    } finally {
                        tempFile.delete()
                    }
                }

                val start = offset.toInt().coerceAtMost(sourceBytes.size)
                val end = (start + maxBytes).coerceAtMost(sourceBytes.size)
                if (start < end) sourceBytes.copyOfRange(start, end) else null
            } finally {
                runCatching { mtpDevice.close() }
                runCatching { connection.close() }
            }
        }
    }

    private fun readPartialObjectViaFramework(
        mtpDevice: MtpDevice,
        objectHandle: Int,
        offset: Long,
        maxBytes: Int
    ): ByteArray? {
        if (maxBytes <= 0) return null

        val standardBuffer = ByteArray(maxBytes)
        val standardRead = runCatching {
            mtpDevice.getPartialObject(objectHandle, offset, maxBytes.toLong(), standardBuffer)
        }.onFailure { error ->
            appLogger.debug(
                "UsbMtpClient",
                "MtpDevice getPartialObject failed for handle=$objectHandle: ${error.message}"
            )
        }.getOrDefault(0L)
        if (standardRead > 0L) {
            val bytesRead = standardRead.coerceAtMost(maxBytes.toLong()).toInt()
            appLogger.debug(
                "UsbMtpClient",
                "MtpDevice getPartialObject OK handle=$objectHandle offset=$offset size=$bytesRead"
            )
            return standardBuffer.copyOf(bytesRead)
        }

        val extendedBuffer = ByteArray(maxBytes)
        val extendedRead = runCatching {
            mtpDevice.getPartialObject64(objectHandle, offset, maxBytes.toLong(), extendedBuffer)
        }.onFailure { error ->
            appLogger.debug(
                "UsbMtpClient",
                "MtpDevice getPartialObject64 failed for handle=$objectHandle: ${error.message}"
            )
        }.getOrDefault(0L)
        if (extendedRead > 0L) {
            val bytesRead = extendedRead.coerceAtMost(maxBytes.toLong()).toInt()
            appLogger.debug(
                "UsbMtpClient",
                "MtpDevice getPartialObject64 OK handle=$objectHandle offset=$offset size=$bytesRead"
            )
            return extendedBuffer.copyOf(bytesRead)
        }

        return null
    }

    private fun readPartialObjectDirect(
        device: UsbDevice,
        objectHandle: Int,
        offset: Long,
        maxBytes: Int
    ): ByteArray? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for partial read: ${device.deviceName}")
            return null
        }

        val transport = acquireRawTransportLocked(device)
        if (transport == null) {
            appLogger.warning("UsbMtpClient", "MtpRawTransport.open failed for ${device.deviceName}")
            return null
        }

        return try {
            val data = transport.getPartialObject(objectHandle, offset, maxBytes)
            if (!transport.partialObjectSupported) {
                partialObjectSupportedByDevice[device.deviceName] = false
                appLogger.info(
                    "UsbMtpClient",
                    "Caching GetPartialObject not supported for device ${device.deviceName}"
                )
            }
            if (data == null && shouldTryRawMtpBeforeFramework(device)) {
                partialObjectSupportedByDevice[device.deviceName] = false
                appLogger.info(
                    "UsbMtpClient",
                    "Caching GetPartialObject as unavailable for Sony device ${device.deviceName}"
                )
            }
            if (data != null) {
                appLogger.debug(
                    "UsbMtpClient",
                    "GetPartialObject OK handle=$objectHandle offset=$offset size=${data.size}"
                )
            }
            if (transport.transportBroken) {
                invalidateRawTransportLocked(device.deviceName, transport)
            }
            data
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "MtpRawTransport partial read failed: ${e.message}")
            invalidateRawTransportLocked(device.deviceName, transport)
            null
        }
    }

    suspend fun readThumbnail(device: UsbDevice, file: CameraFile): InputStream? {
        return withContext(Dispatchers.IO) {
            appLogger.debug(
                "UsbMtpClient",
                "readThumbnail requested for ${file.name} path=${file.path} on ${device.deviceName}"
            )

            val mtpHandle = parseMtpObjectHandle(file.path)
            if (mtpHandle != null) {
                return@withContext readThumbnailDirect(device, mtpHandle)
            }

            null
        }
    }

    suspend fun deleteFile(device: UsbDevice, file: CameraFile): Boolean {
        return withContext(Dispatchers.IO) {
            appLogger.debug(
                "UsbMtpClient",
                "deleteFile requested for ${file.name} path=${file.path} on ${device.deviceName}"
            )

            val mtpHandle = parseMtpObjectHandle(file.path)
            if (mtpHandle != null) {
                return@withContext deleteFileDirect(device, mtpHandle)
            }

            false
        }
    }

    suspend fun resolveDisplayName(device: UsbDevice, file: CameraFile): String? {
        return withContext(Dispatchers.IO) {
            val mtpHandle = parseMtpObjectHandle(file.path) ?: return@withContext null
            val deviceKey = device.deviceName
            runMtpOperation(
                operationName = "resolve-name handle=$mtpHandle",
                timeoutMs = MTP_NAME_LOOKUP_TIMEOUT_MS,
                fallback = null
            ) {
                tryWithDeviceWriteLock(deviceKey, fallback = null) {
                    resolveDisplayNameDirectLocked(device, mtpHandle)
                }
            }.value
        }
    }

    private fun deleteFileDirect(
        device: UsbDevice,
        objectHandle: Int
    ): Boolean {
        return runMtpOperation(
            operationName = "delete handle=$objectHandle",
            timeoutMs = MTP_DELETE_TIMEOUT_MS,
            fallback = false
        ) {
            deleteFileDirectLocked(device, objectHandle)
        }.value
    }

    private fun readFileDirect(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String
    ): InputStream? {
        val deviceKey = device.deviceName
        return runMtpOperation(
            operationName = "read handle=$objectHandle",
            timeoutMs = MTP_READ_TIMEOUT_MS,
            fallback = null
        ) {
            tryWithDeviceWriteLock(deviceKey, fallback = null, lockTimeoutMs = MTP_READ_LOCK_TIMEOUT_MS) {
                readFileDirectLocked(device, objectHandle, fileName)
            }
        }.value
    }

    private fun readThumbnailDirect(
        device: UsbDevice,
        objectHandle: Int
    ): InputStream? {
        thumbnailCacheFor(device)[objectHandle]?.let { cachedBytes ->
            appLogger.debug("UsbMtpClient", "MTP thumbnail cache hit for handle $objectHandle on ${device.deviceName}")
            return ByteArrayInputStream(cachedBytes)
        }

        if (shouldTryRawMtpBeforeFramework(device)) {




            rawMtpThumbnailSupportedByDevice[device.deviceName] = false
            mtpThumbnailSupportedByDevice[device.deviceName] = false
            appLogger.debug(
                "UsbMtpClient",
                "Skipping raw MTP GetThumb for Sony handle $objectHandle; using partial-object fallback"
            )
            return null
        }

        if (prefersFrameworkPartialThumbnails(device)) {
            mtpThumbnailSupportedByDevice[device.deviceName] = false
            appLogger.debug(
                "UsbMtpClient",
                "Skipping MTP GetThumb for partial-thumbnail device handle $objectHandle before lock acquisition"
            )
            return null
        }

        val deviceKey = device.deviceName
        return runMtpOperation(
            operationName = "thumbnail handle=$objectHandle",
            timeoutMs = MTP_THUMBNAIL_TIMEOUT_MS,
            fallback = null
        ) {
            tryWithDeviceWriteLock(deviceKey, fallback = null, lockTimeoutMs = MTP_THUMBNAIL_LOCK_TIMEOUT_MS) {
                readThumbnailDirectLocked(device, objectHandle)
            }
        }.value
    }

    private fun deleteFileDirectLocked(
        device: UsbDevice,
        objectHandle: Int
    ): Boolean {
        val deviceKey = device.deviceName
        return tryWithDeviceWriteLock(deviceKey, fallback = false) {
            if (!hasUsbPermission(device)) {
                appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP delete: ${device.deviceName}")
                return@tryWithDeviceWriteLock false
            }

            releaseCachedTransports(deviceKey)
            val connection = usbManager.openDevice(device)
            if (connection == null) {
                appLogger.error("UsbMtpClient", "UsbManager.openDevice returned null during delete for ${device.deviceName}")
                return@tryWithDeviceWriteLock false
            }

            val mtpDevice = MtpDevice(device)
            try {
                if (!mtpDevice.open(connection)) {
                    appLogger.error("UsbMtpClient", "MtpDevice.open failed during delete for ${device.deviceName}")
                    return@tryWithDeviceWriteLock false
                }

                val deleted = runCatching { mtpDevice.deleteObject(objectHandle) }
                    .onFailure { error ->
                        appLogger.error("UsbMtpClient", "MTP deleteObject failed for handle $objectHandle: ${error.message}")
                    }
                    .getOrDefault(false)
                if (deleted) {
                    appLogger.info("UsbMtpClient", "Deleted MTP object handle=$objectHandle from camera")
                }
                deleted
            } finally {
                runCatching { mtpDevice.close() }
                runCatching { connection.close() }
            }
        }
    }

    private fun downloadFileDirect(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String,
        expectedSize: Long,
        destinationPath: String,
        onBytesCopied: (Long) -> Unit,
        shouldCancel: () -> Boolean
    ): Boolean {
        val deviceKey = device.deviceName
        return runMtpOperation(
            operationName = "download handle=$objectHandle",
            timeoutMs = resolveMtpImportTimeoutMs(expectedSize),
            fallback = false
        ) {
            tryWithDeviceWriteLock(deviceKey, fallback = false) {
                downloadFileDirectLocked(
                    device = device,
                    objectHandle = objectHandle,
                    fileName = fileName,
                    expectedSize = expectedSize,
                    destinationPath = destinationPath,
                    onBytesCopied = onBytesCopied,
                    shouldCancel = shouldCancel
                )
            }
        }.value
    }

    private fun downloadFileDirectLocked(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String,
        expectedSize: Long,
        destinationPath: String,
        onBytesCopied: (Long) -> Unit,
        shouldCancel: () -> Boolean
    ): Boolean {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP download: ${device.deviceName}")
            return false
        }

        val destinationFile = File(destinationPath)
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(
            destinationFile.parentFile ?: context.cacheDir,
            "${destinationFile.name}.pixgo-part"
        )
        tempFile.delete()

        if (partialObjectSupportedByDevice[device.deviceName] != false && expectedSize > 0L) {
            when (
                downloadFileByPartialObjectLocked(
                    device = device,
                    objectHandle = objectHandle,
                    expectedSize = expectedSize,
                    destinationFile = destinationFile,
                    tempFile = tempFile,
                    onBytesCopied = onBytesCopied,
                    shouldCancel = shouldCancel
                )
            ) {
                PartialDownloadResult.SUCCESS -> return true
                PartialDownloadResult.CANCELLED -> return false
                PartialDownloadResult.UNSUPPORTED -> appLogger.info(
                    "UsbMtpClient",
                    "GetPartialObject download unsupported for ${device.deviceName}; falling back to MTP importFile"
                )
                PartialDownloadResult.FAILED -> appLogger.warning(
                    "UsbMtpClient",
                    "GetPartialObject download failed for handle $objectHandle; falling back to MTP importFile"
                )
            }
        }

        appLogger.debug("UsbMtpClient", "Opening USB device for direct MTP download: ${device.deviceName}")
        if (shouldCancel()) {
            appLogger.info("UsbMtpClient", "Direct MTP download cancelled before open for handle $objectHandle")
            return false
        }

        releaseCachedTransports(device.deviceName)
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            appLogger.error("UsbMtpClient", "UsbManager.openDevice returned null during direct download for ${device.deviceName}")
            return false
        }

        val mtpDevice = MtpDevice(device)
        try {
            if (!mtpDevice.open(connection)) {
                appLogger.error("UsbMtpClient", "MtpDevice.open failed during direct download for ${device.deviceName}")
                return false
            }

            appLogger.debug(
                "UsbMtpClient",
                "Importing MTP object handle=$objectHandle name=$fileName to ${tempFile.absolutePath}"
            )
            val imported = mtpDevice.importFile(objectHandle, tempFile.absolutePath)
            if (!imported || !tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                appLogger.error("UsbMtpClient", "MTP direct import failed for handle $objectHandle")
                return false
            }
            if (shouldCancel()) {
                tempFile.delete()
                appLogger.info("UsbMtpClient", "Direct MTP download cancelled after import for handle $objectHandle")
                return false
            }
            onBytesCopied(tempFile.length().coerceAtLeast(0L))

            if (expectedSize > 0L && tempFile.length() < expectedSize) {
                appLogger.error(
                    "UsbMtpClient",
                    "MTP direct import was incomplete for handle $objectHandle: ${tempFile.length()}/$expectedSize bytes"
                )
                tempFile.delete()
                return false
            }

            if (destinationFile.exists()) {
                destinationFile.delete()
            }
            val moved = tempFile.renameTo(destinationFile)
            if (!moved) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(destinationFile).use { output ->
                        input.copyTo(output)
                    }
                }
                tempFile.delete()
            }

            val success = destinationFile.exists() &&
                destinationFile.length() > 0L &&
                (expectedSize <= 0L || destinationFile.length() >= expectedSize)
            if (success) {
                appLogger.info(
                    "UsbMtpClient",
                    "MTP direct import completed for handle $objectHandle (${destinationFile.length()} bytes)"
                )
            } else {
                destinationFile.delete()
                appLogger.error("UsbMtpClient", "MTP direct import produced an invalid destination for handle $objectHandle")
            }
            return success
        } catch (e: Exception) {
            tempFile.delete()
            appLogger.error("UsbMtpClient", "Direct MTP download failed: ${e.message}")
            return false
        } finally {
            runCatching { mtpDevice.close() }
            runCatching { connection.close() }
        }
    }

    private fun calculateAdaptiveChunkSize(deviceKey: String): Int {
        val speed = measuredTransferSpeed[deviceKey] ?: return MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES
        return when {
            speed > 20 * 1024 * 1024 -> MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES * 8
            speed > 10 * 1024 * 1024 -> MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES * 4
            speed > 5 * 1024 * 1024 -> MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES * 2
            else -> MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES
        }
    }

    private fun downloadFileByPartialObjectLocked(
        device: UsbDevice,
        objectHandle: Int,
        expectedSize: Long,
        destinationFile: File,
        tempFile: File,
        onBytesCopied: (Long) -> Unit,
        shouldCancel: () -> Boolean
    ): PartialDownloadResult {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for partial MTP download: ${device.deviceName}")
            return PartialDownloadResult.FAILED
        }

        if (expectedSize <= 0L) return PartialDownloadResult.UNSUPPORTED
        tempFile.delete()


        releaseCachedTransports(device.deviceName)

        val transport = MtpRawTransport(usbManager, device, appLogger) {
            partialObjectSupportedByDevice[device.deviceName] = false
        }
        return try {
            if (!transport.open()) {
                appLogger.warning("UsbMtpClient", "MtpRawTransport.open failed during partial download for ${device.deviceName}")
                PartialDownloadResult.FAILED
            } else {
                var offset = 0L
                FileOutputStream(tempFile).use { output ->
                    while (offset < expectedSize) {
                        if (shouldCancel()) {
                            tempFile.delete()
                            appLogger.info("UsbMtpClient", "Partial MTP download cancelled at $offset/$expectedSize bytes")
                            return PartialDownloadResult.CANCELLED
                        }

                        val chunkSize = calculateAdaptiveChunkSize(device.deviceName)
                        val maxBytes = (expectedSize - offset)
                            .coerceAtMost(chunkSize.toLong())
                            .toInt()
                        val chunkStartMs = System.currentTimeMillis()
                        val bytesWritten = transport.getPartialObjectToFile(
                            objectHandle, offset, maxBytes, output
                        ) { written ->
                            onBytesCopied(offset + written)
                        }

                        if (!transport.partialObjectSupported) {
                            partialObjectSupportedByDevice[device.deviceName] = false
                            tempFile.delete()
                            return PartialDownloadResult.UNSUPPORTED
                        }
                        if (bytesWritten < 0) {
                            tempFile.delete()
                            return PartialDownloadResult.FAILED
                        }

                        offset += bytesWritten
                        onBytesCopied(offset)

                        val elapsedMs = System.currentTimeMillis() - chunkStartMs
                        if (elapsedMs > 0 && bytesWritten > 0) {
                            val speed = (bytesWritten * 1000L) / elapsedMs
                            measuredTransferSpeed[device.deviceName] = (measuredTransferSpeed[device.deviceName]?.let { (it * 3 + speed) / 4 } ?: speed)
                        }

                        if (bytesWritten < maxBytes) {
                            break
                        }
                    }
                    output.flush()
                }

                if (shouldCancel()) {
                    tempFile.delete()
                    appLogger.info("UsbMtpClient", "Partial MTP download cancelled after write for handle $objectHandle")
                    return PartialDownloadResult.CANCELLED
                }

                val copiedBytes = tempFile.length()
                if (copiedBytes <= 0L || copiedBytes < expectedSize) {
                    tempFile.delete()
                    appLogger.warning(
                        "UsbMtpClient",
                        "Partial MTP download incomplete for handle $objectHandle: $copiedBytes/$expectedSize bytes"
                    )
                    return PartialDownloadResult.FAILED
                }

                if (destinationFile.exists()) {
                    destinationFile.delete()
                }
                val moved = tempFile.renameTo(destinationFile)
                if (!moved) {
                    FileInputStream(tempFile).use { input ->
                        FileOutputStream(destinationFile).use { output ->
                            input.copyTo(output, 256 * 1024)
                        }
                    }
                    tempFile.delete()
                }

                val success = destinationFile.exists() &&
                    destinationFile.length() > 0L &&
                    destinationFile.length() >= expectedSize
                if (success) {
                    appLogger.info(
                        "UsbMtpClient",
                        "Partial MTP download completed for handle $objectHandle (${destinationFile.length()} bytes)"
                    )
                    PartialDownloadResult.SUCCESS
                } else {
                    destinationFile.delete()
                    appLogger.warning("UsbMtpClient", "Partial MTP download produced invalid destination for handle $objectHandle")
                    PartialDownloadResult.FAILED
                }
            }
        } catch (e: Exception) {
            tempFile.delete()
            appLogger.error("UsbMtpClient", "Partial MTP download failed: ${e.message}")
            PartialDownloadResult.FAILED
        } finally {
            runCatching { transport.close() }
        }
    }

    private fun resolveDisplayNameDirectLocked(
        device: UsbDevice,
        objectHandle: Int
    ): String? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP name lookup: ${device.deviceName}")
            return null
        }



        val transport = acquireRawTransportLocked(device)
        if (transport != null) {
            val objectInfo = runCatching { transport.getObjectInfo(objectHandle) }
                .onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "Raw MTP getObjectInfo failed during name lookup for handle $objectHandle: ${error.message}"
                    )
                }
                .getOrNull()
            if (objectInfo != null) {
                val objectName = safeRawMtpObjectName(objectInfo, objectHandle)
                return resolvePtpMediaFileName(
                    objectName = objectName,
                    objectHandle = objectHandle,
                    objectFormat = objectInfo.format,
                    formatHint = MTP_FORMAT_UNKNOWN
                )
            }

        }

        releaseCachedTransports(device.deviceName)
        val connection = usbManager.openDevice(device) ?: return null
        val mtpDevice = MtpDevice(device)
        try {
            if (!mtpDevice.open(connection)) {
                appLogger.warning("UsbMtpClient", "MtpDevice.open failed during name lookup for ${device.deviceName}")
                return null
            }

            val objectInfo = runCatching { mtpDevice.getObjectInfo(objectHandle) }
                .onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "MTP getObjectInfo failed during name lookup for handle $objectHandle: ${error.message}"
                    )
                }
                .getOrNull() ?: return null

            return resolveMtpMediaFileName(
                objectInfo = objectInfo,
                objectName = safeMtpObjectName(objectInfo, objectHandle),
                objectHandle = objectHandle
            )
        } finally {
            runCatching { mtpDevice.close() }
            runCatching { connection.close() }
        }
    }

    private fun readThumbnailDirectLocked(
        device: UsbDevice,
        objectHandle: Int
    ): InputStream? {

        thumbnailCacheFor(device)[objectHandle]?.let { cachedBytes ->
            appLogger.debug("UsbMtpClient", "MTP thumbnail cache hit for handle $objectHandle on ${device.deviceName}")
            return ByteArrayInputStream(cachedBytes)
        }

        if (shouldTryRawMtpBeforeFramework(device)) {
            rawMtpThumbnailSupportedByDevice[device.deviceName] = false
            mtpThumbnailSupportedByDevice[device.deviceName] = false
            appLogger.debug(
                "UsbMtpClient",
                "Skipping raw MTP GetThumb for Sony handle $objectHandle; using partial-object fallback"
            )
            return null
        }

        if (prefersFrameworkPartialThumbnails(device)) {
            mtpThumbnailSupportedByDevice[device.deviceName] = false
            appLogger.debug(
                "UsbMtpClient",
                "Raw MTP GetThumb unavailable for Sony handle $objectHandle; using partial-object fallback"
            )
            return null
        }







        if (mtpThumbnailSupportedByDevice[device.deviceName] == false) {
            appLogger.debug("UsbMtpClient", "Skipping MTP getThumbnail for handle $objectHandle on ${device.deviceName}: device known to not support MTP thumbnails")
            return null
        }





        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP thumbnail: ${device.deviceName}")
            return null
        }

        releaseCachedTransports(device.deviceName)
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            appLogger.error("UsbMtpClient", "UsbManager.openDevice returned null during thumbnail read for ${device.deviceName}")
            return null
        }

        val mtpDevice = MtpDevice(device)
        try {
            if (!mtpDevice.open(connection)) {
                appLogger.error("UsbMtpClient", "MtpDevice.open failed during thumbnail read for ${device.deviceName}")
                return null
            }

            val thumbnailBytes = runCatching { mtpDevice.getThumbnail(objectHandle) }
                .onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "MTP getThumbnail failed for handle $objectHandle: ${error.message}"
                    )
                }
                .getOrNull()

            if (thumbnailBytes == null || thumbnailBytes.isEmpty()) {
                appLogger.debug("UsbMtpClient", "MTP getThumbnail returned empty for handle $objectHandle on ${device.deviceName}")
                val emptyCount = mtpThumbnailEmptyCountByDevice.merge(device.deviceName, 1) { current, one ->
                    current + one
                } ?: 1
                if (emptyCount >= MTP_THUMBNAIL_EMPTY_UNSUPPORTED_THRESHOLD) {
                    mtpThumbnailSupportedByDevice[device.deviceName] = false
                    appLogger.info(
                        "UsbMtpClient",
                        "Device ${device.deviceName} marked as not supporting MTP thumbnails after $emptyCount empty results"
                    )
                }
                return null
            }
            appLogger.debug("UsbMtpClient", "MTP getThumbnail OK handle=$objectHandle size=${thumbnailBytes.size}")
            mtpThumbnailEmptyCountByDevice[device.deviceName] = 0
            thumbnailCacheFor(device)[objectHandle] = thumbnailBytes
            return ByteArrayInputStream(thumbnailBytes)
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "Direct MTP thumbnail read failed: ${e.message}")
            return null
        } finally {

            runCatching { mtpDevice.close() }
            runCatching { connection.close() }
        }
    }

    private fun readThumbnailViaRawMtpLocked(
        device: UsbDevice,
        objectHandle: Int
    ): ByteArray? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for raw MTP thumbnail: ${device.deviceName}")
            return null
        }
        val transport = acquireRawTransportLocked(device)
        if (transport == null) {
            appLogger.debug("UsbMtpClient", "Raw MTP thumbnail: MtpRawTransport.open failed for ${device.deviceName}")
            return null
        }
        return try {
            val bytes = transport.getThumb(objectHandle)
            if (bytes != null && bytes.isNotEmpty()) {
                appLogger.debug("UsbMtpClient", "Raw MTP GetThumb OK handle=$objectHandle size=${bytes.size}")
                thumbnailCacheFor(device)[objectHandle] = bytes
                mtpThumbnailEmptyCountByDevice[device.deviceName] = 0
                rawMtpThumbnailSupportedByDevice[device.deviceName] = true
                return bytes
            }
            appLogger.debug("UsbMtpClient", "Raw MTP GetThumb returned empty for handle=$objectHandle on ${device.deviceName}")
            rawMtpThumbnailSupportedByDevice[device.deviceName] = false
            null
        } catch (e: Exception) {
            appLogger.warning("UsbMtpClient", "Raw MTP thumbnail read failed for handle $objectHandle: ${e.message}")
            rawMtpThumbnailSupportedByDevice[device.deviceName] = false
            invalidateRawTransportLocked(device.deviceName, transport)
            null
        }
    }

    private fun readFileViaRawObjectToTempLocked(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String
    ): InputStream? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for raw MTP object read: ${device.deviceName}")
            return null
        }

        val tempFile = File.createTempFile(
            "pixgo-raw-mtp-",
            fileName.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" } ?: ".bin",
            context.cacheDir
        )
        tempFile.delete()


        releaseCachedTransports(device.deviceName)

        val transport = MtpRawTransport(usbManager, device, appLogger)
        try {
            if (!transport.open()) {
                appLogger.debug("UsbMtpClient", "Raw MTP object read: MtpRawTransport.open failed for ${device.deviceName}")
                tempFile.delete()
                return null
            }

            val resolvedHandle = resolveRawObjectHandleForCurrentSession(
                device = device,
                transport = transport,
                originalHandle = objectHandle,
                fileName = fileName,
                preferNameLookup = shouldTryRawMtpBeforeFramework(device)
            ) ?: objectHandle

            val objectSize = if (shouldTryRawMtpBeforeFramework(device)) {
                -1L
            } else {
                val objectInfo = runCatching { transport.getObjectInfo(resolvedHandle) }
                    .onFailure { error ->
                        appLogger.warning(
                            "UsbMtpClient",
                            "Raw MTP getObjectInfo failed before object read for handle $resolvedHandle: ${error.message}"
                        )
                    }
                    .getOrNull()
                objectInfo?.compressedSize ?: -1L
            }
            if (objectSize > MAX_DIRECT_OBJECT_BYTES) {
                appLogger.warning(
                    "UsbMtpClient",
                    "Raw MTP object read skipped for handle $resolvedHandle: size=$objectSize exceeds max=$MAX_DIRECT_OBJECT_BYTES"
                )
                tempFile.delete()
                return null
            }

            val bytesRead = FileOutputStream(tempFile).use { output ->
                transport.getObjectToFile(
                    objectHandle = resolvedHandle,
                    outputStream = output,
                    maxPayloadBytes = MAX_DIRECT_OBJECT_BYTES
                )
            }
            if (bytesRead <= 0L || !tempFile.exists() || tempFile.length() <= 0L) {
                appLogger.warning("UsbMtpClient", "Raw MTP GetObject returned no data for handle $resolvedHandle")
                tempFile.delete()
                return null
            }
            if (objectSize > 0L && tempFile.length() < objectSize) {
                appLogger.warning(
                    "UsbMtpClient",
                    "Raw MTP GetObject incomplete for handle $resolvedHandle: ${tempFile.length()}/$objectSize bytes"
                )
                tempFile.delete()
                return null
            }

            appLogger.info(
                "UsbMtpClient",
                "Raw MTP GetObject succeeded for handle $resolvedHandle (${tempFile.length()} bytes)"
            )
            return object : FileInputStream(tempFile) {
                override fun close() {
                    super.close()
                    tempFile.delete()
                }
            }
        } catch (e: Exception) {
            tempFile.delete()
            appLogger.error("UsbMtpClient", "Raw MTP object read failed for handle $objectHandle: ${e.message}")
            return null
        } finally {
            runCatching { transport.close() }
        }
    }

    private fun resolveRawObjectHandleForCurrentSession(
        device: UsbDevice,
        transport: MtpRawTransport,
        originalHandle: Int,
        fileName: String,
        preferNameLookup: Boolean
    ): Int? {
        val targetName = fileName.substringAfterLast('/').trim()
        if (targetName.isBlank()) return originalHandle

        val cachedHandle = cachedMtpHandleForName(device, targetName)
        if (!preferNameLookup) {
            val originalInfo = transport.getObjectInfo(originalHandle)
            if (originalInfo != null) {
                return originalHandle
            }




            appLogger.debug(
                "UsbMtpClient",
                "GetObjectInfo miss for $targetName handle=$originalHandle; reusing browse handle without full scan"
            )
            return originalHandle
        }

        if (cachedHandle != null && cachedHandle != originalHandle) {
            val cachedInfo = transport.getObjectInfo(cachedHandle)
            if (cachedInfo != null &&
                cachedInfo.name.equals(targetName, ignoreCase = true)
            ) {
                appLogger.debug(
                    "UsbMtpClient",
                    "Using cached raw MTP handle for $targetName in current session: old=$originalHandle cached=$cachedHandle"
                )
                return cachedHandle
            }
        }



        val storageIds = (transport.getStorageIds()?.takeIf { it.isNotEmpty() } ?: DEFAULT_MTP_STORAGE_IDS)
            .distinct()
        storageIds.forEach { storageId ->
            val handles = transport.getObjectHandles(
                storageId = storageId,
                objectFormat = MTP_FORMAT_UNKNOWN,
                associationHandle = MTP_ALL_OBJECTS_HANDLE
            ) ?: intArrayOf()
            when {
                originalHandle in handles -> {
                    appLogger.debug(
                        "UsbMtpClient",
                        "Primed raw MTP handle for $targetName in current session: handle=$originalHandle"
                    )
                    return originalHandle
                }
                cachedHandle != null && cachedHandle in handles -> {
                    appLogger.debug(
                        "UsbMtpClient",
                        "Using cached raw MTP handle for $targetName in current session: old=$originalHandle cached=$cachedHandle"
                    )
                    return cachedHandle
                }
            }
        }

        appLogger.debug(
            "UsbMtpClient",
            "Unable to resolve raw MTP handle for $targetName in current session; using old handle $originalHandle"
        )
        return originalHandle
    }

    private fun readFileDirectLocked(
        device: UsbDevice,
        objectHandle: Int,
        fileName: String
    ): InputStream? {
        if (!hasUsbPermission(device)) {
            appLogger.warning("UsbMtpClient", "Missing USB permission for direct MTP read: ${device.deviceName}")
            return null
        }

        if (shouldTryRawMtpBeforeFramework(device)) {
            readFileViaRawObjectToTempLocked(device, objectHandle, fileName)?.let { rawStream ->
                return rawStream
            }
            appLogger.debug(
                "UsbMtpClient",
                "Raw-first MTP GetObject failed for handle $objectHandle; falling back to Android MtpDevice"
            )
        }

        appLogger.debug("UsbMtpClient", "Opening USB device for MTP read: ${device.deviceName}")
        releaseCachedTransports(device.deviceName)
        val connection = usbManager.openDevice(device)
        if (connection == null) {
            appLogger.error("UsbMtpClient", "UsbManager.openDevice returned null during read for ${device.deviceName}")
            return null
        }

        val mtpDevice = MtpDevice(device)
        try {
            appLogger.debug("UsbMtpClient", "Opening MtpDevice for read handle=$objectHandle")
            if (!mtpDevice.open(connection)) {
                appLogger.error("UsbMtpClient", "MtpDevice.open failed during read for ${device.deviceName}")
                return null
            }
            appLogger.debug("UsbMtpClient", "MtpDevice opened for read handle=$objectHandle")

            appLogger.debug("UsbMtpClient", "Reading object info for handle $objectHandle")
            val objectSize = runCatching { mtpDevice.getObjectInfo(objectHandle)?.compressedSizeLong ?: -1L }
                .onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "Unable to read object info before import for handle $objectHandle: ${error.message}"
                    )
                }
                .getOrDefault(-1L)
            appLogger.debug(
                "UsbMtpClient",
                "Reading MTP object handle=$objectHandle size=$objectSize from ${device.deviceName}"
            )

            if (objectSize in 1..MAX_DIRECT_OBJECT_BYTES) {
                val bytes = runCatching {
                    mtpDevice.getObject(objectHandle, objectSize.toInt())
                }.onFailure { error ->
                    appLogger.warning(
                        "UsbMtpClient",
                        "MTP getObject failed for handle $objectHandle: ${error.message}"
                    )
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    appLogger.debug(
                        "UsbMtpClient",
                        "MTP getObject succeeded for handle $objectHandle (${bytes.size} bytes)"
                    )
                    return ByteArrayInputStream(bytes)
                }
                appLogger.warning("UsbMtpClient", "MTP getObject returned no data for handle $objectHandle")
            }

            val tempFile = File.createTempFile(
                "pixgo-usb-",
                fileName.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" } ?: ".bin",
                context.cacheDir
            )
            tempFile.delete()
            appLogger.debug("UsbMtpClient", "Falling back to MTP importFile for handle $objectHandle")
            val imported = mtpDevice.importFile(objectHandle, tempFile.absolutePath)
            if (!imported || !tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                appLogger.error("UsbMtpClient", "MTP importFile failed for handle $objectHandle")
                return null
            }

            return object : FileInputStream(tempFile) {
                override fun close() {
                    super.close()
                    tempFile.delete()
                }
            }
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "Direct MTP read failed: ${e.message}")
            return null
        } finally {
            runCatching { mtpDevice.close() }
            runCatching { connection.close() }
        }
    }

    private fun readFileViaDocumentsProvider(device: UsbDevice, file: CameraFile): InputStream? {
        return try {
            appLogger.debug("UsbMtpClient", "Reading file from device ${device.deviceName}: ${file.path}")
            val uri = if (file.path.startsWith("content://", ignoreCase = true)) {
                Uri.parse(file.path)
            } else {
                DocumentsContract.buildDocumentUriUsingTree(
                    DocumentsContract.buildTreeDocumentUri(MTP_AUTHORITY, file.path),
                    file.path
                )
            }
            context.contentResolver.openInputStream(uri)
        } catch (e: SecurityException) {
            mtpDocumentsProviderDenied = true
            appLogger.warning(
                "UsbMtpClient",
                "DocumentsProvider read denied; skipping provider fallback until app restart: ${e.message}"
            )
            null
        } catch (e: Exception) {
            appLogger.error("UsbMtpClient", "Failed to read file via DocumentsProvider: ${e.message}")
            null
        }
    }

    private fun copyStreamToDestination(
        inputStream: InputStream,
        destinationPath: String,
        expectedSize: Long,
        onBytesCopied: (Long) -> Unit = {},
        shouldCancel: () -> Boolean = { false }
    ): Boolean {
        val destinationFile = File(destinationPath)
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(
            destinationFile.parentFile ?: context.cacheDir,
            "${destinationFile.name}.pixgo-part"
        )
        tempFile.delete()

        return try {
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (shouldCancel()) {
                        tempFile.delete()
                        return false
                    }
                    val read = inputStream.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    onBytesCopied(output.channel.position().coerceAtLeast(0L))
                }
                output.flush()
            }
            if (expectedSize > 0L && tempFile.length() < expectedSize) {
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
            destinationFile.exists() && destinationFile.length() > 0L
        } catch (e: Exception) {
            tempFile.delete()
            appLogger.error("UsbMtpClient", "Failed to copy USB stream to destination: ${e.message}")
            false
        }
    }

    fun hasUsbPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun listUsbDevices(): List<UsbDevice> {
        val devices = usbManager.deviceList.values.toList()
        appLogger.debug("UsbMtpClient", "USB devices count: ${devices.size}")
        devices.forEach { device ->
            appLogger.debug(
                "UsbMtpClient",
                "USB device: ${device.deviceName}, vendorId=${device.vendorId}, class=${device.deviceClass}, subclass=${device.deviceSubclass}, interfaces=${device.interfaceCount}"
            )
        }
        return devices
    }

    fun findCameraDevice(): UsbDevice? {
        return listUsbDevices().firstOrNull(::isCameraDevice)
    }

    fun isCameraDevice(device: UsbDevice): Boolean {
        val diagnostics = UsbConnectionInspector.inspect(
            device = device,
            permissionGranted = hasUsbPermission(device)
        )
        val sonyBulkTransport = device.vendorId == SONY_VENDOR_ID &&
            diagnostics.bulkInEndpointCount > 0 &&
            diagnostics.bulkOutEndpointCount > 0
        val djiBulkTransport = device.vendorId == DJI_VENDOR_ID &&
            diagnostics.bulkInEndpointCount > 0 &&
            diagnostics.bulkOutEndpointCount > 0
        return diagnostics.supportsUsbFileTransferTransport() || sonyBulkTransport || djiBulkTransport
    }

    private fun mtpProgressBatchSize(lastPublishedCount: Int): Int {
        return when {
            lastPublishedCount == 0 -> MTP_INITIAL_PROGRESS_BATCH_SIZE
            lastPublishedCount < MTP_EARLY_PROGRESS_LIMIT -> MTP_EARLY_PROGRESS_BATCH_SIZE
            else -> MTP_PROGRESS_BATCH_SIZE
        }
    }

    private fun matchesFileTypeFilter(fileType: FileType, fileTypeFilter: FileType?): Boolean {
        return fileTypeFilter == null || fileType == fileTypeFilter
    }

    private fun mtpFastMediaFormatsFor(fileTypeFilter: FileType?): IntArray {
        return when (fileTypeFilter) {
            FileType.JPEG -> MTP_FAST_JPEG_FORMATS
            FileType.RAW -> MTP_FAST_RAW_FORMATS
            FileType.VIDEO -> MTP_FAST_VIDEO_FORMATS
            FileType.OTHER -> MTP_FAST_OTHER_FORMATS
            null -> MTP_FAST_MEDIA_FORMATS
        }
    }

    companion object {
        private const val SONY_VENDOR_ID = 0x054C
        private const val DJI_VENDOR_ID = 0x2CA3
        private const val MTP_AUTHORITY = "com.android.mtp.documents"
        private const val MTP_FORMAT_UNKNOWN = 0
        private const val MAX_MTP_DEPTH = 12
        private const val STORAGE_ROOT_HANDLE = -1
        private const val MTP_ALL_OBJECTS_HANDLE = 0
        private const val MAX_DIRECT_OBJECT_BYTES = 96L * 1024L * 1024L
        private const val MTP_BROWSE_TIMEOUT_MS = 120_000L
        private const val MTP_STORAGE_READY_TIMEOUT_MS = 8_000L
        private const val MTP_STORAGE_READY_FAST_TIMEOUT_MS = 1_500L
        private const val MTP_STORAGE_READY_POLL_INTERVAL_MS = 500L
        private const val MTP_READ_TIMEOUT_MS = 120_000L
        private const val MTP_READ_LOCK_TIMEOUT_MS = 90_000L
        private const val MTP_THUMBNAIL_TIMEOUT_MS = 1_200L
        private const val MTP_THUMBNAIL_LOCK_TIMEOUT_MS = 350L
        private const val MTP_THUMBNAIL_EMPTY_UNSUPPORTED_THRESHOLD = 3
        private const val MTP_NAME_LOOKUP_TIMEOUT_MS = 2_000L
        private const val MTP_DELETE_TIMEOUT_MS = 8_000L
        private const val MTP_PARTIAL_READ_TIMEOUT_MS = 5_000L
        private const val DEVICE_LOCK_ACQUIRE_TIMEOUT_MS = 1_500L
        const val DEFAULT_PARTIAL_READ_TIMEOUT_MS = MTP_PARTIAL_READ_TIMEOUT_MS
        const val DEFAULT_LOCK_ACQUIRE_TIMEOUT_MS = DEVICE_LOCK_ACQUIRE_TIMEOUT_MS
        private const val MTP_DIRECT_BROWSE_COOLDOWN_MS = 45L * 1000L
        private const val MTP_IMPORT_MIN_TIMEOUT_MS = 60_000L
        private const val MTP_IMPORT_MAX_TIMEOUT_MS = 10L * 60L * 1000L
        private const val MTP_IMPORT_MIN_BYTES_PER_SECOND = 512L * 1024L
        private const val PARTIAL_OBJECT_PREFETCH_BYTES = 64 * 1024

        private const val THUMBNAIL_CACHE_MAX_BYTES = 16L * 1024L * 1024L

        private const val PARTIAL_OBJECT_CACHE_MAX_BYTES = 32L * 1024L * 1024L
        private const val MTP_DOWNLOAD_PARTIAL_CHUNK_BYTES = 512 * 1024
        private const val MTP_BROWSE_SESSION_ATTEMPTS = 2
        private const val MTP_SESSION_REOPEN_DELAY_MS = 700L
        private const val MTP_INITIAL_PROGRESS_BATCH_SIZE = 8
        private const val MTP_EARLY_PROGRESS_BATCH_SIZE = 16
        private const val MTP_PROGRESS_BATCH_SIZE = 32
        private const val MTP_EARLY_PROGRESS_LIMIT = 96
        private const val MTP_PROGRESS_INTERVAL_MS = 350L
        // Discovery-only probes must fail quickly when a camera does not implement a format.
        private const val MTP_FAST_HANDLE_QUERY_TIMEOUT_MS = 750
        private const val MTP_HANDLE_ONLY_LISTING_THRESHOLD = 96

        private const val MTP_HANDLE_ONLY_ENRICH_COUNT = 48
        private const val MTP_SKIPPED_SAMPLE_LIMIT = 5
        private val DEFAULT_MTP_STORAGE_IDS = intArrayOf(0x00010001, 0x00020001, -1, 0)
        private val MTP_FAST_MEDIA_FORMATS = intArrayOf(
            MtpConstants.FORMAT_EXIF_JPEG,
            MtpConstants.FORMAT_JFIF,
            MtpConstants.FORMAT_TIFF_EP,
            MtpConstants.FORMAT_TIFF,
            MtpConstants.FORMAT_DNG,
            MtpConstants.FORMAT_DEFINED,
            0x3812,
            MtpConstants.FORMAT_MP4_CONTAINER,
            0x300D,
            MtpConstants.FORMAT_MPEG,
            MtpConstants.FORMAT_AVI,
            MtpConstants.FORMAT_WMV,
            MtpConstants.FORMAT_MP2,
            MtpConstants.FORMAT_3GP_CONTAINER,
            MtpConstants.FORMAT_UNDEFINED,
            MtpConstants.FORMAT_UNDEFINED_VIDEO
        )
        private val MTP_FAST_JPEG_FORMATS = intArrayOf(
            MtpConstants.FORMAT_EXIF_JPEG,
            MtpConstants.FORMAT_JFIF,
            0x3812,
            MtpConstants.FORMAT_UNDEFINED
        )
        private val MTP_FAST_RAW_FORMATS = intArrayOf(
            MtpConstants.FORMAT_TIFF_EP,
            MtpConstants.FORMAT_TIFF,
            MtpConstants.FORMAT_DNG,
            MtpConstants.FORMAT_DEFINED,
            MtpConstants.FORMAT_UNDEFINED
        )
        private val MTP_FAST_VIDEO_FORMATS = intArrayOf(
            MtpConstants.FORMAT_MP4_CONTAINER,
            0x300D,
            MtpConstants.FORMAT_MPEG,
            MtpConstants.FORMAT_AVI,
            MtpConstants.FORMAT_WMV,
            MtpConstants.FORMAT_MP2,
            MtpConstants.FORMAT_3GP_CONTAINER,
            MtpConstants.FORMAT_UNDEFINED_VIDEO,
            MtpConstants.FORMAT_UNDEFINED
        )
        private val MTP_FAST_OTHER_FORMATS = intArrayOf(MtpConstants.FORMAT_UNDEFINED)
    }

    private data class MtpOperationResult<T>(
        val value: T,
        val timedOut: Boolean
    )

    private fun <T> runMtpOperation(
        operationName: String,
        timeoutMs: Long,
        fallback: T,
        block: () -> T
    ): MtpOperationResult<T> {
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PixGoMtp-$operationName").apply {
                isDaemon = true
            }
        }
        val future = executor.submit(Callable { block() })
        return try {
            MtpOperationResult(
                value = future.get(timeoutMs, TimeUnit.MILLISECONDS),
                timedOut = false
            )
        } catch (error: TimeoutException) {
            appLogger.error("UsbMtpClient", "MTP operation timed out after ${timeoutMs}ms: $operationName")
            future.cancel(true)
            MtpOperationResult(value = fallback, timedOut = true)
        } catch (error: Exception) {
            appLogger.error("UsbMtpClient", "MTP operation failed ($operationName): ${error.message}")
            MtpOperationResult(value = fallback, timedOut = false)
        } finally {
            executor.shutdownNow()
        }
    }

    private fun resolveMtpImportTimeoutMs(fileSize: Long): Long {
        if (fileSize <= 0L) return MTP_IMPORT_MIN_TIMEOUT_MS
        val sizeBudgetMs = (fileSize * 1000L) / MTP_IMPORT_MIN_BYTES_PER_SECOND
        return (MTP_IMPORT_MIN_TIMEOUT_MS + sizeBudgetMs)
            .coerceIn(MTP_IMPORT_MIN_TIMEOUT_MS, MTP_IMPORT_MAX_TIMEOUT_MS)
    }

    private fun resolveStorageReadyTimeoutMs(device: UsbDevice, attemptIndex: Int): Long {
        val hasCachedStorageIds = synchronized(lastKnownStorageIdsByDevice) {
            lastKnownStorageIdsByDevice[buildMtpDeviceKey(device)]?.isNotEmpty() == true
        }
        if (attemptIndex == 0 && hasCachedStorageIds) {
            return MTP_STORAGE_READY_FAST_TIMEOUT_MS
        }
        return when (attemptIndex) {
            0 -> MTP_STORAGE_READY_FAST_TIMEOUT_MS
            1 -> MTP_STORAGE_READY_TIMEOUT_MS / 2
            else -> MTP_STORAGE_READY_TIMEOUT_MS
        }
    }

    private fun isDirectBrowseCoolingDown(): Boolean {
        val timedOutAt = lastDirectBrowseTimeoutAt
        return timedOutAt > 0L &&
            System.currentTimeMillis() - timedOutAt <= MTP_DIRECT_BROWSE_COOLDOWN_MS
    }

}
