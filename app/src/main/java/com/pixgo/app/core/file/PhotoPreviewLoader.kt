package com.pixgo.app.core.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import android.util.LruCache
import android.util.Size
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.TransferSourceResolver
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Singleton
class PhotoPreviewLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val rawPreviewLoader: RawPreviewLoader,
    private val transferSourceResolver: TransferSourceResolver,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger
) {
    private companion object {
        const val DEFAULT_THUMBNAIL_EDGE = 320
        const val THUMBNAIL_CACHE_MAX_BYTES = 200L * 1024L * 1024L
        const val THUMBNAIL_CACHE_MAX_FILES = 1500
        const val MEMORY_CACHE_FRACTION = 8
        const val REMOTE_STREAM_PREVIEW_READ_LIMIT = 512L * 1024L
        const val USB_THUMBNAIL_FALLBACK_MAX_FILE_SIZE = 30L * 1024L * 1024L
        const val USB_RAW_THUMBNAIL_FALLBACK_MAX_FILE_SIZE = 80L * 1024L * 1024L
        const val USB_PARTIAL_READ_BYTES = 64 * 1024
        const val USB_RAW_PREVIEW_PARTIAL_READ_BYTES = 4 * 1024 * 1024
        const val USB_THUMBNAIL_PARTIAL_READ_TIMEOUT_MS = 900L
        const val USB_RAW_PREVIEW_PARTIAL_READ_TIMEOUT_MS = 8_000L
        const val USB_THUMBNAIL_LOCK_TIMEOUT_MS = 1_500L
        const val REGION_DECODE_THRESHOLD = 4000
    }

    private val thumbnailIoDispatcher = Dispatchers.IO.limitedParallelism(4)
    private val entrySizes = ConcurrentHashMap<String, Int>()

    private val memoryCache: LruCache<String, Bitmap> = run {
        val maxMemory = Runtime.getRuntime().maxMemory()
        val cacheSize = (maxMemory / MEMORY_CACHE_FRACTION).toInt()
        object : LruCache<String, Bitmap>(cacheSize) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return entrySizes[key] ?: 0
            }

            override fun entryRemoved(
                evicted: Boolean,
                key: String,
                oldValue: Bitmap,
                newValue: Bitmap?
            ) {
                if (newValue == null) {
                    entrySizes.remove(key)
                } else {
                    entrySizes[newValue.toString()] = try {
                        if (!newValue.isRecycled) newValue.allocationByteCount else 0
                    } catch (_: Exception) {
                        0
                    }
                }
            }
        }
    }

    private fun putToMemoryCache(key: String, bitmap: Bitmap) {
        entrySizes[key] = try {
            if (!bitmap.isRecycled) bitmap.allocationByteCount else 0
        } catch (_: Exception) {
            0
        }
        memoryCache.put(key, bitmap)
    }

    fun evictMemoryCache(key: String) {
        memoryCache.remove(key)
        val keysToRemove = memoryCache.snapshot().keys.filter { it.contains("|$key|") || it.endsWith("|$key") }
        keysToRemove.forEach { memoryCache.remove(it) }
    }

    fun clearMemoryCache() {
        try {
            memoryCache.evictAll()
        } catch (_: Exception) {
            val snapshot = memoryCache.snapshot().keys.toList()
            for (key in snapshot) {
                try {
                    memoryCache.remove(key)
                } catch (_: Exception) {
                    break
                }
            }
            entrySizes.clear()
        }
    }

    suspend fun loadThumbnail(
        filePath: String,
        minEdgePx: Int = DEFAULT_THUMBNAIL_EDGE,
        sourceConnectionType: String = "",
        sourceCameraAddress: String = "",
        sourceVersionKey: String = ""
    ): Bitmap? = withContext(thumbnailIoDispatcher) {
        val resolvedPath = decodeNonHttpPath(filePath)
        val resolvedMinEdgePx = minEdgePx.coerceAtLeast(DEFAULT_THUMBNAIL_EDGE)
        val currentSourceContext = transferSourceResolver.currentSourceContext()
        val resolvedSourceConnectionType = sourceConnectionType.ifBlank {
            currentSourceContext.connectionTypeLabel
        }
        val resolvedSourceCameraAddress = sourceCameraAddress.ifBlank {
            currentSourceContext.sourceCameraAddress
        }
        val fileName = resolvedPath.substringAfterLast('/').substringBefore('?').ifBlank { "thumbnail" }
        val fileType = FileManager.determineFileType(fileName)
        val rawPreviewFirst = fileType == FileType.RAW && settingsRepository.rawPreviewFirst.first()

        withContext(Dispatchers.Default) {
            try {
                val memCacheKey = memoryCacheKey(resolvedPath, resolvedMinEdgePx, resolvedSourceConnectionType, resolvedSourceCameraAddress, sourceVersionKey)
                memoryCache.get(memCacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

                val cachedBitmap = withContext(thumbnailIoDispatcher) {
                    loadCachedThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = resolvedMinEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress,
                        sourceVersionKey = sourceVersionKey
                    )
                }
                cachedBitmap?.let { cachedBm ->
                    putToMemoryCache(memCacheKey, cachedBm)
                    return@withContext cachedBm
                }

                val contentThumbnail = withContext(thumbnailIoDispatcher) {
                    loadContentUriThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = resolvedMinEdgePx
                    )
                }
                contentThumbnail?.let { bitmap ->
                    withContext(thumbnailIoDispatcher) {
                        cacheThumbnail(
                            filePath = resolvedPath,
                            bitmap = bitmap,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            sourceVersionKey = sourceVersionKey
                        )
                    }
                    putToMemoryCache(memCacheKey, bitmap)
                    return@withContext bitmap
                }

                val platformThumbnail = withContext(thumbnailIoDispatcher) {
                    loadPlatformThumbnail(
                        file = File(resolvedPath),
                        fileType = fileType,
                        minEdgePx = resolvedMinEdgePx
                    )
                }
                platformThumbnail?.let { bitmap ->
                    withContext(thumbnailIoDispatcher) {
                        cacheThumbnail(
                            filePath = resolvedPath,
                            bitmap = bitmap,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            sourceVersionKey = sourceVersionKey
                        )
                    }
                    putToMemoryCache(memCacheKey, bitmap)
                    return@withContext bitmap
                }

                if (isUsbLikeThumbnailSource(resolvedPath, resolvedSourceConnectionType)) {
                    val quickUsbThumbnail = withContext(thumbnailIoDispatcher) {
                        loadUsbThumbnailWithFallback(
                            filePath = resolvedPath,
                            minEdgePx = resolvedMinEdgePx,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            fileSize = 0L,
                            allowFullFileFallback = false
                        )
                    }
                    quickUsbThumbnail?.let { bitmap ->
                        withContext(thumbnailIoDispatcher) {
                            cacheThumbnail(
                                filePath = resolvedPath,
                                bitmap = bitmap,
                                sourceConnectionType = resolvedSourceConnectionType,
                                sourceCameraAddress = resolvedSourceCameraAddress,
                                sourceVersionKey = sourceVersionKey
                            )
                        }
                        putToMemoryCache(memCacheKey, bitmap)
                    }
                    return@withContext quickUsbThumbnail
                }

                val preferredBitmap = when {
                    fileType == FileType.RAW && rawPreviewFirst -> loadRawPreviewForViewer(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    fileType == FileType.VIDEO -> loadVideoThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = resolvedMinEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    else -> loadRemoteOrLocalPreview(
                        filePath = resolvedPath,
                        targetEdgePx = resolvedMinEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                }
                val bitmap = preferredBitmap ?: when (fileType) {
                    FileType.RAW -> loadRawPreview(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    FileType.VIDEO -> loadVideoThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = resolvedMinEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    else -> loadRemoteOrLocalPreview(
                        filePath = resolvedPath,
                        targetEdgePx = resolvedMinEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                }
                bitmap?.let { generatedBitmap ->
                    val scaledBitmap = scaleThumbnail(generatedBitmap, resolvedMinEdgePx)
                    withContext(thumbnailIoDispatcher) {
                        cacheThumbnail(
                            filePath = resolvedPath,
                            bitmap = scaledBitmap,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            sourceVersionKey = sourceVersionKey
                        )
                    }
                    putToMemoryCache(memCacheKey, scaledBitmap)
                    scaledBitmap
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                appLogger.error("PhotoPreviewLoader", "Thumbnail load failed: ${e.javaClass.simpleName}")
                null
            }
        }
    }

    suspend fun loadNativeUsbThumbnailPreview(
        filePath: String,
        sourceConnectionType: String = "",
        sourceCameraAddress: String = ""
    ): Bitmap? {
        val resolvedPath = decodeNonHttpPath(filePath)
        val currentSourceContext = transferSourceResolver.currentSourceContext()
        val resolvedSourceConnectionType = sourceConnectionType.ifBlank {
            currentSourceContext.connectionTypeLabel
        }
        val resolvedSourceCameraAddress = sourceCameraAddress.ifBlank {
            currentSourceContext.sourceCameraAddress
        }
        if (!isUsbLikeThumbnailSource(resolvedPath, resolvedSourceConnectionType)) {
            return null
        }

        return withContext(Dispatchers.Default) {
            try {
                withContext(Dispatchers.IO) {
                    loadNativeUsbThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = DEFAULT_THUMBNAIL_EDGE,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress,
                        imageWidth = 0,
                        imageHeight = 0
                    )
                }
            } catch (error: Exception) {
                appLogger.warning(
                    "PhotoPreviewLoader",
                    "Native USB thumbnail preview failed: ${error.message}"
                )
                null
            }
        }
    }

    suspend fun loadUsbQuickThumbnail(
        filePath: String,
        minEdgePx: Int = DEFAULT_THUMBNAIL_EDGE,
        sourceConnectionType: String = "",
        sourceCameraAddress: String = "",
        imageWidth: Int = 0,
        imageHeight: Int = 0,
        fileSize: Long = 0L,
        modifiedTime: Long = 0L
    ): Bitmap? {
        val resolvedPath = decodeNonHttpPath(filePath)
        val currentSourceContext = transferSourceResolver.currentSourceContext()
        val resolvedSourceConnectionType = sourceConnectionType.ifBlank {
            currentSourceContext.connectionTypeLabel
        }
        val resolvedSourceCameraAddress = sourceCameraAddress.ifBlank {
            currentSourceContext.sourceCameraAddress
        }
        if (!isUsbLikeThumbnailSource(resolvedPath, resolvedSourceConnectionType)) {
            return null
        }

        return withContext(Dispatchers.Default) {
            try {
                val startedAt = System.currentTimeMillis()
                val cacheVersionKey = usbThumbnailVersionKey(
                    fileSize = fileSize,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight,
                    modifiedTime = modifiedTime
                )
                val memCacheKey = memoryCacheKey(
                    filePath = resolvedPath,
                    minEdgePx = minEdgePx,
                    sourceConnectionType = resolvedSourceConnectionType,
                    sourceCameraAddress = resolvedSourceCameraAddress,
                    sourceVersionKey = cacheVersionKey
                )
                memoryCache.get(memCacheKey)?.takeIf { !it.isRecycled }?.let {
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB quick thumbnail memory hit edge=$minEdgePx in ${System.currentTimeMillis() - startedAt}ms"
                    )
                    return@withContext it
                }

                val cachedBitmap = withContext(Dispatchers.IO) {
                    loadCachedThumbnail(
                        filePath = resolvedPath,
                        minEdgePx = minEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress,
                        sourceVersionKey = cacheVersionKey
                    )
                }
                cachedBitmap?.let { cachedBm ->
                    putToMemoryCache(memCacheKey, cachedBm)
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB quick thumbnail disk hit edge=$minEdgePx in ${System.currentTimeMillis() - startedAt}ms"
                    )
                    return@withContext cachedBm
                }

                val fallbackThumbnail = withContext(Dispatchers.IO) {
                    loadUsbThumbnailWithFallback(
                        filePath = resolvedPath,
                        minEdgePx = minEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress,
                        fileSize = fileSize,
                        imageWidth = imageWidth,
                        imageHeight = imageHeight,
                        allowFullFileFallback = false
                    )
                }
                if (fallbackThumbnail != null) {
                    withContext(Dispatchers.IO) {
                        cacheThumbnail(
                            filePath = resolvedPath,
                            bitmap = fallbackThumbnail,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            sourceVersionKey = cacheVersionKey
                        )
                    }
                    putToMemoryCache(memCacheKey, fallbackThumbnail)
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB quick thumbnail generated ${fallbackThumbnail.width}x${fallbackThumbnail.height} edge=$minEdgePx in ${System.currentTimeMillis() - startedAt}ms"
                    )
                    return@withContext fallbackThumbnail
                }

                appLogger.debug(
                    "PhotoPreviewLoader",
                    "USB quick thumbnail unavailable edge=$minEdgePx after ${System.currentTimeMillis() - startedAt}ms"
                )
                null
            } catch (error: Exception) {
                appLogger.warning(
                    "PhotoPreviewLoader",
                    "USB quick thumbnail failed: ${error.message}"
                )
                null
            }
        }
    }

    private suspend fun loadUsbThumbnailWithFallback(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        fileSize: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0,
        allowFullFileFallback: Boolean
    ): Bitmap? {
        val nativeThumbnail = loadNativeUsbThumbnail(
            filePath = filePath,
            minEdgePx = minEdgePx,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            imageWidth = imageWidth,
            imageHeight = imageHeight
        )
        if (nativeThumbnail != null) {
            return nativeThumbnail
        }

        return loadUsbThumbnailFallback(
            filePath = filePath,
            minEdgePx = minEdgePx,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            fileSize = fileSize,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            allowFullFileFallback = allowFullFileFallback
        )
    }

    private fun fixOrientationByImageDimensions(
        thumbnail: Bitmap,
        @Suppress("UNUSED_PARAMETER") exifOrientation: Int,
        imageWidth: Int,
        imageHeight: Int
    ): Bitmap {
        if (imageWidth <= 0 || imageHeight <= 0) return thumbnail
        if (imageHeight <= imageWidth) return thumbnail
        val isThumbnailPortrait = thumbnail.height > thumbnail.width
        if (isThumbnailPortrait) return thumbnail
        appLogger.debug(
            "PhotoPreviewLoader",
            "Fixing thumbnail orientation by image dimensions: image=${imageWidth}x${imageHeight} thumb=${thumbnail.width}x${thumbnail.height}"
        )
        val matrix = Matrix()
        matrix.postRotate(90f)
        return runCatching {
            Bitmap.createBitmap(thumbnail, 0, 0, thumbnail.width, thumbnail.height, matrix, true)
        }.getOrDefault(thumbnail)
    }

    private suspend fun readUsbSourceExifOrientation(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Int {
        val partialStream = transferSourceResolver.openPartialInputStream(
            sourcePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            offset = 0L,
            maxBytes = USB_PARTIAL_READ_BYTES,
            operationTimeoutMs = USB_THUMBNAIL_PARTIAL_READ_TIMEOUT_MS,
            lockTimeoutMs = USB_THUMBNAIL_LOCK_TIMEOUT_MS,
            allowMtpDeviceFallback = true,
            allowFullObjectFallback = false
        ) ?: return ExifInterface.ORIENTATION_NORMAL

        return runCatching {
            partialStream.use { stream ->
                readExifOrientation(stream.readBytes())
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun readExifOrientation(bytes: ByteArray): Int {
        return runCatching {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun Bitmap.applyExifOrientationIfNeeded(
        orientation: Int,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Bitmap {
        if (!orientation.hasExifTransform()) return this
        val orientationSwapsAxes = orientation.swapsAxes()
        val sourceIsRotated = when {
            imageWidth <= 0 || imageHeight <= 0 -> false
            orientationSwapsAxes && width > height && imageWidth < imageHeight -> true
            orientationSwapsAxes && height > width && imageWidth > imageHeight -> true
            else -> false
        }
        return if (sourceIsRotated) this else applyExifOrientation(orientation)
    }

    private suspend fun loadUsbThumbnailFallback(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        fileSize: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0,
        allowFullFileFallback: Boolean
    ): Bitmap? {
        val fileName = filePath.substringAfterLast('/').substringBefore('?').ifBlank { "file" }
        val fileType = FileManager.determineFileType(fileName)

        appLogger.debug(
            "PhotoPreviewLoader",
            "USB thumbnail fallback: native thumbnail was null, trying quick EXIF/raw preview for $fileName type=${fileType.displayName} size=$fileSize allowFullFileFallback=$allowFullFileFallback"
        )

        return when (fileType) {
            FileType.RAW -> {
                val exifThumbnail = loadExifThumbnailFromPartialRead(
                    filePath = filePath,
                    minEdgePx = minEdgePx,
                    sourceConnectionType = sourceConnectionType,
                    sourceCameraAddress = sourceCameraAddress,
                    fileSize = fileSize,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight
                )
                if (exifThumbnail != null) {
                    appLogger.debug("PhotoPreviewLoader", "USB RAW thumbnail from EXIF partial read for $fileName")
                    exifThumbnail
                } else {
                    val rawPartialPreview = loadRawPreviewFromPartialRead(
                        filePath = filePath,
                        minEdgePx = minEdgePx,
                        sourceConnectionType = sourceConnectionType,
                        sourceCameraAddress = sourceCameraAddress,
                        fileSize = fileSize
                    )
                    if (rawPartialPreview != null) {
                        appLogger.debug("PhotoPreviewLoader", "USB RAW thumbnail from embedded preview partial read for $fileName")
                        return rawPartialPreview
                    }

                    if (!allowFullFileFallback) {
                        appLogger.debug(
                            "PhotoPreviewLoader",
                            "USB RAW thumbnail quick path skipped full raw preview for $fileName"
                        )
                        null
                    } else {
                        val shouldLoadFullRaw =
                            fileSize > 0L && fileSize <= USB_RAW_THUMBNAIL_FALLBACK_MAX_FILE_SIZE

                        if (shouldLoadFullRaw) {
                            appLogger.debug(
                                "PhotoPreviewLoader",
                                "USB RAW partial reads failed, trying full raw preview for $fileName ($fileSize bytes)"
                            )
                            loadRawPreview(
                                filePath = filePath,
                                sourceConnectionType = sourceConnectionType,
                                sourceCameraAddress = sourceCameraAddress
                            )?.let { scaleThumbnail(it, minEdgePx) }
                        } else {
                            appLogger.warning(
                                "PhotoPreviewLoader",
                                "USB RAW thumbnail unavailable: file too large or no embedded preview for $fileName ($fileSize bytes)"
                            )
                            null
                        }
                    }
                }
            }
            FileType.VIDEO -> {


                val videoThumbnailMaxSize = 100L * 1024L * 1024L
                val shouldLoadVideoThumbnail = allowFullFileFallback &&
                    (filePath.startsWith("content://", ignoreCase = true) ||
                        (fileSize > 0L && fileSize <= videoThumbnailMaxSize))

                if (!shouldLoadVideoThumbnail && isUsbLikeThumbnailSource(filePath, sourceConnectionType)) {
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB video thumbnail: file too large ($fileSize bytes > ${videoThumbnailMaxSize / 1024 / 1024}MB), skipping for $fileName"
                    )
                    null
                } else {
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "Attempting video thumbnail extraction for $fileName ($fileSize bytes)"
                    )
                    loadVideoThumbnail(
                        filePath = filePath,
                        minEdgePx = minEdgePx,
                        sourceConnectionType = sourceConnectionType,
                        sourceCameraAddress = sourceCameraAddress
                    )
                }
            }
            else -> {
                val shouldLoadFullImage = allowFullFileFallback &&
                    (filePath.startsWith("content://", ignoreCase = true) ||
                        (fileSize > 0L && fileSize <= USB_THUMBNAIL_FALLBACK_MAX_FILE_SIZE))
                val exifThumbnail = loadExifThumbnailFromPartialRead(
                    filePath = filePath,
                    minEdgePx = minEdgePx,
                    sourceConnectionType = sourceConnectionType,
                    sourceCameraAddress = sourceCameraAddress,
                    fileSize = fileSize,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight
                )
                if (exifThumbnail != null) {
                    exifThumbnail
                } else if (!shouldLoadFullImage) {
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB thumbnail fallback: skipped full image decode for quick thumbnail $fileName ($fileSize bytes)"
                    )
                    null
                } else {
                    loadExifThumbnailFromUsbFile(
                        filePath = filePath,
                        minEdgePx = minEdgePx,
                        sourceConnectionType = sourceConnectionType,
                        sourceCameraAddress = sourceCameraAddress,
                        imageWidth = imageWidth,
                        imageHeight = imageHeight
                    )
                }
            }
        }
    }

    private suspend fun loadRawPreviewFromPartialRead(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        fileSize: Long = 0L
    ): Bitmap? {
        val partialStream = transferSourceResolver.openPartialInputStream(
            sourcePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            offset = 0L,
            maxBytes = USB_RAW_PREVIEW_PARTIAL_READ_BYTES,
            sourceSize = fileSize,
            operationTimeoutMs = USB_RAW_PREVIEW_PARTIAL_READ_TIMEOUT_MS,
            lockTimeoutMs = USB_THUMBNAIL_LOCK_TIMEOUT_MS,
            allowMtpDeviceFallback = true,
            allowFullObjectFallback = false
        ) ?: return null

        return try {
            val partialBytes = partialStream.use { it.readBytes() }
            appLogger.debug(
                "PhotoPreviewLoader",
                "USB RAW partial preview read: ${partialBytes.size} bytes for ${filePath.substringAfterLast('/')}"
            )
            rawPreviewLoader.extractEmbeddedPreview(ByteArrayInputStream(partialBytes))
                ?.let { scaleThumbnail(it, minEdgePx) }
        } catch (e: Exception) {
            appLogger.debug("PhotoPreviewLoader", "USB RAW partial preview failed: ${e.message}")
            null
        }
    }

    private suspend fun loadExifThumbnailFromPartialRead(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        fileSize: Long = 0L,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Bitmap? {
        val startedAt = System.currentTimeMillis()
        val partialStream = transferSourceResolver.openPartialInputStream(
            sourcePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress,
            offset = 0L,
            maxBytes = USB_PARTIAL_READ_BYTES,
            sourceSize = fileSize,
            operationTimeoutMs = USB_THUMBNAIL_PARTIAL_READ_TIMEOUT_MS,
            lockTimeoutMs = USB_THUMBNAIL_LOCK_TIMEOUT_MS,
            allowMtpDeviceFallback = true,
            allowFullObjectFallback = false
        ) ?: return null

        return try {
            val partialBytes = partialStream.use { it.readBytes() }
            val elapsedMs = System.currentTimeMillis() - startedAt
            appLogger.debug(
                "PhotoPreviewLoader",
                "USB partial read: ${partialBytes.size} bytes in ${elapsedMs}ms for ${filePath.substringAfterLast('/')}"
            )

            val exif = runCatching { ExifInterface(partialBytes.inputStream()) }.getOrNull()
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL

            if (exif?.hasThumbnail() == true) {
                val thumbnailBitmap = exif.thumbnailBitmap
                if (thumbnailBitmap != null) {
                    val rotated = thumbnailBitmap.applyExifOrientationIfNeeded(orientation, imageWidth, imageHeight)
                    val dimensionFixed = fixOrientationByImageDimensions(rotated, orientation, imageWidth, imageHeight)
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB partial EXIF thumbnail: ${dimensionFixed.width}x${dimensionFixed.height} orientation=$orientation from ${partialBytes.size} bytes in ${elapsedMs}ms"
                    )
                    scaleThumbnail(dimensionFixed, minEdgePx)
                } else {
                    decodePartialJpegPreview(partialBytes, minEdgePx, imageWidth, imageHeight)
                }
            } else {
                decodePartialJpegPreview(partialBytes, minEdgePx, imageWidth, imageHeight)
            }
        } catch (e: Exception) {
            appLogger.debug("PhotoPreviewLoader", "USB partial EXIF thumbnail failed: ${e.message}")
            null
        }
    }

    private suspend fun loadExifThumbnailFromUsbFile(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Bitmap? {
        val tempFile = copySourceToTempFile(
            filePath = filePath,
            suffix = ".exif-thumb",
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        ) ?: run {
            appLogger.debug("PhotoPreviewLoader", "USB EXIF thumbnail: failed to download $filePath")
            return null
        }

        return try {
            val exif = runCatching { ExifInterface(tempFile.absolutePath) }.getOrNull()
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL
            val hasThumbnail = exif?.hasThumbnail() == true
            if (hasThumbnail) {
                val thumbnailBytes = exif!!.thumbnailBitmap
                if (thumbnailBytes != null) {
                    val rotated = thumbnailBytes.applyExifOrientationIfNeeded(orientation, imageWidth, imageHeight)
                    val dimensionFixed = fixOrientationByImageDimensions(rotated, orientation, imageWidth, imageHeight)
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "USB EXIF thumbnail extracted: ${dimensionFixed.width}x${dimensionFixed.height} orientation=$orientation for ${tempFile.name}"
                    )
                    scaleThumbnail(dimensionFixed, minEdgePx)
                } else {
                    appLogger.debug("PhotoPreviewLoader", "USB EXIF thumbnail: hasThumbnail=true but thumbnailBitmap=null for ${tempFile.name}")
                    decodeLocalPreview(tempFile, minEdgePx)
                }
            } else {
                appLogger.debug("PhotoPreviewLoader", "USB EXIF thumbnail: no embedded thumbnail for ${tempFile.name}, decoding full image")
                decodeLocalPreview(tempFile, minEdgePx)
            }
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun loadNativeUsbThumbnail(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Bitmap? {
        val stream = transferSourceResolver.openThumbnailStream(
            sourcePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )
        if (stream == null) {
            appLogger.warning("PhotoPreviewLoader", "openThumbnailStream returned null for $filePath")
            return null
        }
        return stream.use { inputStream ->
            val bytes = inputStream.readBytes()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            })
            if (bitmap == null) {
                appLogger.warning("PhotoPreviewLoader", "BitmapFactory.decodeByteArray returned null for $filePath")
                null
            } else {
                val thumbnailOrientation = readExifOrientation(bytes)
                val orientation = thumbnailOrientation
                val rotated = bitmap.applyExifOrientationIfNeeded(orientation, imageWidth, imageHeight)
                val dimensionFixed = fixOrientationByImageDimensions(rotated, orientation, imageWidth, imageHeight)
                appLogger.debug("PhotoPreviewLoader", "Native USB thumbnail decoded ${bitmap.width}x${bitmap.height} orientation=$orientation result=${dimensionFixed.width}x${dimensionFixed.height} for $filePath")
                dimensionFixed
            }
        }?.let { bitmap ->
            scaleThumbnail(bitmap, minEdgePx)
        }
    }

    suspend fun loadPreview(
        filePath: String,
        sourceConnectionType: String = "",
        sourceCameraAddress: String = "",
        fullResolution: Boolean = false,
        language: AppLanguage = AppLanguage.CHINESE
    ): PhotoPreviewResult {
        val resolvedPath = decodeNonHttpPath(filePath)
        val currentSourceContext = transferSourceResolver.currentSourceContext()
        val resolvedSourceConnectionType = sourceConnectionType.ifBlank {
            currentSourceContext.connectionTypeLabel
        }
        val resolvedSourceCameraAddress = sourceCameraAddress.ifBlank {
            currentSourceContext.sourceCameraAddress
        }
        val fileName = resolvedPath.substringAfterLast('/').substringBefore('?').ifBlank { "preview-file" }
        val fileType = FileManager.determineFileType(fileName)
        appLogger.debug(
            "PhotoPreviewLoader",
            "Loading preview for $fileName type=${fileType.displayName} source=$resolvedSourceConnectionType path=$resolvedPath"
        )
        val rawPreviewFirst = fileType == FileType.RAW && settingsRepository.rawPreviewFirst.first()
        val isLocalPath = transferSourceResolver.isLocalPath(resolvedPath)
        val previewTargetEdgePx = if (fullResolution) Int.MAX_VALUE else null
        val isUsbRawSource = fileType == FileType.RAW &&
            isUsbLikeThumbnailSource(resolvedPath, resolvedSourceConnectionType)

        return withContext(Dispatchers.Default) {
            try {
                if (!isLocalPath && fileType != FileType.RAW && fileType != FileType.VIDEO) {
                    loadRemoteStandardPreviewResult(
                        filePath = resolvedPath,
                        fileName = fileName,
                        fileType = fileType,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress,
                        targetEdgePx = previewTargetEdgePx
                    )?.let { return@withContext it }
                }

                val preferredBitmap = when {
                    fullResolution && fileType == FileType.RAW -> loadRawPreview(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    isUsbRawSource -> loadRawPreviewForViewer(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    fileType == FileType.RAW && rawPreviewFirst -> loadRawPreview(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    else -> loadStandardPreview(
                        filePath = resolvedPath,
                        targetEdgePx = previewTargetEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                }
                val fallbackBitmap = preferredBitmap ?: when {
                    fileType == FileType.RAW && (fullResolution || rawPreviewFirst || isUsbRawSource) -> null
                    fileType == FileType.RAW -> loadRawPreviewForViewer(
                        filePath = resolvedPath,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                    else -> loadStandardPreview(
                        filePath = resolvedPath,
                        targetEdgePx = previewTargetEdgePx,
                        sourceConnectionType = resolvedSourceConnectionType,
                        sourceCameraAddress = resolvedSourceCameraAddress
                    )
                }

                if (fallbackBitmap != null) {
                    appLogger.debug(
                        "PhotoPreviewLoader",
                        "Fallback preview bitmap ready for $fileName (${fallbackBitmap.width}x${fallbackBitmap.height})"
                    )
                    val metadata = if (fileType == FileType.VIDEO) {
                        null
                    } else if (!isLocalPath) {
                        appLogger.debug(
                            "PhotoPreviewLoader",
                            "Skipping second remote metadata read for $fileName"
                        )
                        fallbackMetadata(fallbackBitmap)
                    } else {
                        readMetadata(
                            filePath = resolvedPath,
                            sourceConnectionType = resolvedSourceConnectionType,
                            sourceCameraAddress = resolvedSourceCameraAddress,
                            fallbackBitmap = fallbackBitmap
                        )
                    }
                    PhotoPreviewResult(
                        bitmap = fallbackBitmap,
                        fileName = fileName,
                        isRawPreview = fileType == FileType.RAW,
                        metadata = metadata
                    )
                } else {
                    appLogger.warning("PhotoPreviewLoader", "Preview bitmap unavailable for $fileName")
                    PhotoPreviewResult(
                        bitmap = null,
                        fileName = fileName,
                        isRawPreview = false,
                        errorMessage = AppStrings.resolve(language, AppStringKey.PHOTO_PREVIEW_LOAD_FAILED)
                    )
                }
            } catch (e: Exception) {
                appLogger.error("PhotoPreviewLoader", "Preview load failed: ${e.message}")
                PhotoPreviewResult(
                    bitmap = null,
                    fileName = fileName,
                    isRawPreview = false,
                    errorMessage = e.message ?: AppStrings.resolve(language, AppStringKey.PHOTO_PREVIEW_LOAD_FAILED_GENERIC)
                )
            }
        }
    }

    private suspend fun loadRemoteStandardPreviewResult(
        filePath: String,
        fileName: String,
        fileType: FileType,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        targetEdgePx: Int?
    ): PhotoPreviewResult? {
        val tempFile = copySourceToTempFile(
            filePath = filePath,
            suffix = ".image-preview",
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )
        try {
            val bitmap = tempFile?.let { decodeLocalPreview(it, targetEdgePx = targetEdgePx) }
                ?: return null
            appLogger.debug(
                "PhotoPreviewLoader",
                "Preview bitmap ready for $fileName (${bitmap.width}x${bitmap.height})"
            )
            return PhotoPreviewResult(
                bitmap = bitmap,
                fileName = fileName,
                isRawPreview = fileType == FileType.RAW,
                metadata = readLocalMetadata(tempFile, bitmap) ?: fallbackMetadata(bitmap),
                fileSize = tempFile.length()
            )
        } finally {
            tempFile?.delete()
        }
    }

    private suspend fun loadVideoThumbnail(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        val fileName = filePath.substringAfterLast('/').substringBefore('?').ifBlank { "video" }
        appLogger.debug("PhotoPreviewLoader", "Loading video thumbnail for $fileName")


        if (filePath.startsWith("content://", ignoreCase = true)) {
            loadContentUriThumbnail(filePath, minEdgePx)?.let {
                appLogger.info("PhotoPreviewLoader", "Video thumbnail loaded from content URI for $fileName")
                return it
            }
            extractVideoFrame(Uri.parse(filePath), minEdgePx)?.let {
                appLogger.info("PhotoPreviewLoader", "Video frame extracted from content URI for $fileName")
                return it
            }
        }


        if (transferSourceResolver.isLocalPath(filePath)) {
            appLogger.debug("PhotoPreviewLoader", "Extracting video frame from local file: $fileName")
            return extractVideoFrame(File(filePath), minEdgePx)
        }


        appLogger.debug(
            "PhotoPreviewLoader",
            "Downloading video file for thumbnail extraction: $fileName (source: $sourceConnectionType)"
        )
        val startTime = System.currentTimeMillis()
        val tempFile = copySourceToTempFile(
            filePath = filePath,
            suffix = ".video-thumb.tmp",
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )

        if (tempFile == null) {
            appLogger.warning("PhotoPreviewLoader", "Failed to download video file for thumbnail: $fileName")
            return null
        }

        return try {
            val downloadTime = System.currentTimeMillis() - startTime
            appLogger.info(
                "PhotoPreviewLoader",
                "Video file downloaded for thumbnail: $fileName (${tempFile.length() / 1024}KB in ${downloadTime}ms)"
            )
            extractVideoFrame(tempFile, minEdgePx)
        } finally {
            val deleted = tempFile.delete()
            appLogger.debug("PhotoPreviewLoader", "Temp video file deleted: $deleted for $fileName")
        }
    }

    private fun loadContentUriThumbnail(filePath: String, minEdgePx: Int): Bitmap? {
        if (!filePath.startsWith("content://", ignoreCase = true)) return null

        return try {
            val uri = Uri.parse(filePath)
            context.contentResolver
                .loadThumbnail(uri, Size(minEdgePx, minEdgePx), null)
                ?.let { scaleThumbnail(it, minEdgePx) }
        } catch (error: Exception) {
            appLogger.debug(
                "PhotoPreviewLoader",
                "Content URI thumbnail unavailable for $filePath: ${error.message}"
            )
            null
        }
    }

    private fun loadPlatformThumbnail(
        file: File,
        fileType: FileType,
        minEdgePx: Int
    ): Bitmap? {
        if (!file.exists()) return null
        if (fileType != FileType.JPEG && fileType != FileType.RAW && fileType != FileType.VIDEO) {
            return null
        }

        return try {
            val targetSize = Size(minEdgePx, minEdgePx)
            val bitmap = when (fileType) {
                FileType.VIDEO -> ThumbnailUtils.createVideoThumbnail(file, targetSize, null)
                else -> ThumbnailUtils.createImageThumbnail(file, targetSize, null)
            }
            bitmap?.let { scaleThumbnail(it, minEdgePx) }
        } catch (error: Exception) {
            appLogger.debug(
                "PhotoPreviewLoader",
                "Platform thumbnail unavailable for ${file.name}: ${error.message}"
            )
            null
        }
    }

    private suspend fun loadStandardPreview(
        filePath: String,
        targetEdgePx: Int?,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        return if (transferSourceResolver.isLocalPath(filePath)) {
            decodeLocalPreview(File(filePath), targetEdgePx)
        } else {
            val tempFile = copySourceToTempFile(
                filePath = filePath,
                suffix = ".image-preview",
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )
            try {
                tempFile?.let { decodeLocalPreview(it, targetEdgePx) }
            } finally {
                tempFile?.delete()
            }
        }
    }

    private suspend fun loadRemoteOrLocalPreview(
        filePath: String,
        targetEdgePx: Int?,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        if (transferSourceResolver.isLocalPath(filePath)) {
            return decodeLocalPreview(File(filePath), targetEdgePx)
        }

        val streamBitmap = tryDecodeFromRemoteStream(
            filePath = filePath,
            targetEdgePx = targetEdgePx,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )
        if (streamBitmap != null) return streamBitmap

        val tempFile = copySourceToTempFile(
            filePath = filePath,
            suffix = ".image-preview",
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )
        try {
            return tempFile?.let { decodeLocalPreview(it, targetEdgePx) }
        } finally {
            tempFile?.delete()
        }
    }

    private suspend fun tryDecodeFromRemoteStream(
        filePath: String,
        targetEdgePx: Int?,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        return try {
            transferSourceResolver.openInputStream(
                sourcePath = filePath,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )?.use { inputStream ->
                val buffered = if (inputStream.markSupported()) inputStream else
                    java.io.BufferedInputStream(inputStream, 256 * 1024)
                buffered.mark(512 * 1024 + 1)

                var exifOrientation = ExifInterface.ORIENTATION_NORMAL
                runCatching {
                    val exif = ExifInterface(buffered)
                    exifOrientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                    buffered.reset()
                }

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(buffered, null, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@use null

                val sampleSize = targetEdgePx?.let { calculateInSampleSize(bounds.outWidth, bounds.outHeight, it) } ?: 1
                buffered.reset()

                val decodedBitmap = if (sampleSize <= 1 && targetEdgePx != null) {
                    try {
                        val allBytes = buffered.readBytes()
                        val source = ImageDecoder.createSource(ByteBuffer.wrap(allBytes))
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            val sourceSize = info.size
                            val sourceMaxEdge = maxOf(sourceSize.width, sourceSize.height).coerceAtLeast(1)
                            if (targetEdgePx < sourceMaxEdge) {
                                val ratio = targetEdgePx.toFloat() / sourceMaxEdge.toFloat()
                                decoder.setTargetSize(
                                    (sourceSize.width * ratio).toInt().coerceAtLeast(1),
                                    (sourceSize.height * ratio).toInt().coerceAtLeast(1)
                                )
                            }
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            decoder.isMutableRequired = false
                            decoder.setOnPartialImageListener { true }
                        }
                    } catch (_: Exception) {
                        buffered.reset()
                        BitmapFactory.decodeStream(buffered, null, BitmapFactory.Options().apply {
                            inSampleSize = sampleSize.coerceAtLeast(1)
                        })
                    }
                } else {
                    BitmapFactory.decodeStream(buffered, null, BitmapFactory.Options().apply {
                        inSampleSize = sampleSize.coerceAtLeast(1)
                        inPreferredConfig = if (sampleSize >= 4) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                    })
                }

                decodedBitmap?.let { bitmap ->
                    if (exifOrientation != ExifInterface.ORIENTATION_NORMAL) {
                        bitmap.applyExifOrientation(exifOrientation)
                    } else {
                        bitmap
                    }
                }
            }
        } catch (e: Exception) {
            appLogger.debug("PhotoPreviewLoader", "Stream decode fallback to full copy: ${e.message}")
            null
        }
    }

    private fun decodeLocalPreview(
        localFile: File,
        targetEdgePx: Int?
    ): Bitmap? {
        if (!localFile.exists()) return null
        val isThumbnail = targetEdgePx != null && targetEdgePx <= 512

        if (targetEdgePx != null) {
            val regionBitmap = decodeWithRegionDecoder(localFile, targetEdgePx)
            if (regionBitmap != null) return regionBitmap
        }

        return try {
            val source = ImageDecoder.createSource(localFile)
            val decodedBitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                targetEdgePx?.let { requestedEdge ->
                    val sourceSize = info.size
                    val sourceMaxEdge = maxOf(sourceSize.width, sourceSize.height).coerceAtLeast(1)
                    if (sourceMaxEdge > requestedEdge) {
                        val ratio = requestedEdge.toFloat() / sourceMaxEdge.toFloat()
                        decoder.setTargetSize(
                            (sourceSize.width * ratio).toInt().coerceAtLeast(1),
                            (sourceSize.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
                decoder.allocator = if (isThumbnail) ImageDecoder.ALLOCATOR_HARDWARE else ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                decoder.setOnPartialImageListener { true }
            } ?: return null

            appLogger.debug(
                "PhotoPreviewLoader",
                "decodeLocalPreview: ${localFile.name} raw=${decodedBitmap.width}x${decodedBitmap.height} (ImageDecoder, EXIF auto-handled)"
            )
            decodedBitmap
        } catch (e: OutOfMemoryError) {
            appLogger.error("PhotoPreviewLoader", "OOM decoding preview: ${localFile.name} targetEdgePx=$targetEdgePx")
            null
        } catch (e: Exception) {
            appLogger.error("PhotoPreviewLoader", "Failed to decode preview: ${localFile.name} - ${e.message}")
            null
        }
    }

    private fun decodeWithRegionDecoder(localFile: File, targetEdgePx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxEdge <= REGION_DECODE_THRESHOLD) return null

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetEdgePx)
            // 单参数 newInstance(InputStream) 需要 API 31，但 minSdk 为 29。
            // 带 boolean 参数的重载虽被弃用，但支持 API 1+，是全版本兼容的替代方案。
            @Suppress("DEPRECATION")
            val regionDecoder = BitmapRegionDecoder.newInstance(localFile.absolutePath, false)
                ?: return null
            try {
                val decodedBitmap = regionDecoder.decodeRegion(
                    Rect(0, 0, bounds.outWidth, bounds.outHeight),
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = if (targetEdgePx <= 512) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                    }
                )
                if (decodedBitmap == null) {
                    null
                } else {
                    val orientation = runCatching {
                        ExifInterface(localFile.absolutePath).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    if (orientation.hasExifTransform()) {
                        decodedBitmap.applyExifOrientation(orientation)
                    } else {
                        decodedBitmap
                    }
                }
            } finally {
                regionDecoder.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractVideoFrame(file: File, targetEdgePx: Int): Bitmap? {
        if (!file.exists()) {
            appLogger.warning("PhotoPreviewLoader", "Video file does not exist: ${file.name}")
            return null
        }

        val retriever = MediaMetadataRetriever()
        return try {
            val startTime = System.currentTimeMillis()
            retriever.setDataSource(file.absolutePath)


            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            appLogger.debug(
                "PhotoPreviewLoader",
                "Extracting video frame: ${file.name} (${width}x${height}, ${duration}ms)"
            )

            val frame = retriever.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetEdgePx,
                targetEdgePx
            )

            val result = if (frame != null) {
                scaleThumbnail(frame, targetEdgePx)
            } else {

                appLogger.debug("PhotoPreviewLoader", "First frame extraction failed, trying frameAtTime fallback")
                retriever.frameAtTime?.let { scaleThumbnail(it, targetEdgePx) }
            }

            val elapsedMs = System.currentTimeMillis() - startTime
            if (result != null) {
                appLogger.info(
                    "PhotoPreviewLoader",
                    "Video frame extracted: ${file.name} -> ${result.width}x${result.height} in ${elapsedMs}ms"
                )
            } else {
                appLogger.warning(
                    "PhotoPreviewLoader",
                    "Failed to extract video frame from ${file.name} after ${elapsedMs}ms"
                )
            }

            result
        } catch (e: Exception) {
            appLogger.error("PhotoPreviewLoader", "Video frame extraction failed for ${file.name}: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoFrame(uri: Uri, targetEdgePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val startTime = System.currentTimeMillis()
            retriever.setDataSource(context, uri)


            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            appLogger.debug(
                "PhotoPreviewLoader",
                "Extracting video frame from URI: $uri (${width}x${height}, ${duration}ms)"
            )

            val frame = retriever.getScaledFrameAtTime(
                0L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetEdgePx,
                targetEdgePx
            )

            val result = if (frame != null) {
                scaleThumbnail(frame, targetEdgePx)
            } else {

                appLogger.debug("PhotoPreviewLoader", "First frame extraction failed for URI, trying frameAtTime fallback")
                retriever.frameAtTime?.let { scaleThumbnail(it, targetEdgePx) }
            }

            val elapsedMs = System.currentTimeMillis() - startTime
            if (result != null) {
                appLogger.info(
                    "PhotoPreviewLoader",
                    "Video frame extracted from URI -> ${result.width}x${result.height} in ${elapsedMs}ms"
                )
            } else {
                appLogger.warning(
                    "PhotoPreviewLoader",
                    "Failed to extract video frame from URI after ${elapsedMs}ms"
                )
            }

            result
        } catch (e: Exception) {
            appLogger.error("PhotoPreviewLoader", "Content video frame extraction failed for $uri: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun loadRawPreview(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        return openPreviewStream(
            filePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )?.use { inputStream ->
            rawPreviewLoader.extractEmbeddedPreview(inputStream)
        }
    }

    private suspend fun loadRawPreviewForViewer(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): Bitmap? {
        if (isUsbLikeThumbnailSource(filePath, sourceConnectionType)) {
            val partialPreview = loadRawPreviewFromPartialRead(
                filePath = filePath,
                minEdgePx = DEFAULT_THUMBNAIL_EDGE,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )
            if (partialPreview != null) return partialPreview

            appLogger.debug(
                "PhotoPreviewLoader",
                "USB RAW viewer preview unavailable from partial data; skipping full RAW fallback for $filePath"
            )
            return null
        }

        return loadRawPreview(
            filePath = filePath,
            sourceConnectionType = sourceConnectionType,
            sourceCameraAddress = sourceCameraAddress
        )
    }

    private suspend fun copySourceToTempFile(
        filePath: String,
        suffix: String,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): File? {
        val tempFile = kotlin.runCatching {
            File.createTempFile("pixgo-preview-", suffix, context.cacheDir)
        }.onFailure { error ->
            appLogger.error("PhotoPreviewLoader", "Failed to create temp preview file: ${error.message}")
        }.getOrNull() ?: return null

        return try {
            appLogger.debug(
                "PhotoPreviewLoader",
                "Opening remote preview source type=$sourceConnectionType path=$filePath"
            )
            transferSourceResolver.openInputStream(
                sourcePath = filePath,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )?.use { inputStream ->
                FileOutputStream(tempFile).use { output ->
                    inputStream.copyTo(output)
                }
            }
            if (tempFile.length() > 0L) {
                appLogger.debug(
                    "PhotoPreviewLoader",
                    "Cached remote preview source path=$filePath bytes=${tempFile.length()}"
                )
                tempFile
            } else {
                appLogger.warning("PhotoPreviewLoader", "Remote preview source produced no bytes for $filePath")
                tempFile.delete()
                null
            }
        } catch (e: Exception) {
            appLogger.error("PhotoPreviewLoader", "Failed to cache preview source: ${e.message}")
            tempFile.delete()
            null
        }
    }

    private suspend fun openPreviewStream(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String
    ): InputStream? {
        return if (transferSourceResolver.isLocalPath(filePath)) {
            val file = File(filePath)
            if (!file.exists()) {
                null
            } else {
                FileInputStream(file)
            }
        } else {
            transferSourceResolver.openInputStream(
                sourcePath = filePath,
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )
        }
    }

    private fun decodeNonHttpPath(filePath: String): String {
        // Literal file names may contain '+' or '%'; URLDecoder must not rewrite them.
        if (filePath.startsWith("/") && File(filePath).exists()) return filePath
        return if (
            filePath.startsWith("http://", ignoreCase = true) ||
            filePath.startsWith("https://", ignoreCase = true) ||
            filePath.startsWith("content://", ignoreCase = true)
        ) {
            filePath
        } else {
            URLDecoder.decode(filePath, StandardCharsets.UTF_8.name())
        }
    }

    private fun loadCachedThumbnail(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        sourceVersionKey: String = ""
    ): Bitmap? {
        val cacheFile = thumbnailCacheFile(filePath, sourceConnectionType, sourceCameraAddress, sourceVersionKey)
        if (!cacheFile.exists() || !cacheFile.isFile) return null
        if (transferSourceResolver.isLocalPath(filePath)) {
            val sourceFile = File(filePath)
            if (sourceFile.exists() && sourceFile.lastModified() > cacheFile.lastModified()) {
                cacheFile.delete()
                return null
            }
        }
        val cacheBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cacheFile.absolutePath, cacheBounds)
        if (maxOf(cacheBounds.outWidth, cacheBounds.outHeight) < minEdgePx) {
            cacheFile.delete()
            return null
        }
        val bitmap = try {
            val source = ImageDecoder.createSource(cacheFile)
            val sampleSize = calculateInSampleSize(cacheBounds.outWidth, cacheBounds.outHeight, minEdgePx)
            val isThumbnail = minEdgePx <= 512
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                if (sampleSize > 1) {
                    val sourceSize = info.size
                    val sourceMaxEdge = maxOf(sourceSize.width, sourceSize.height).coerceAtLeast(1)
                    val targetEdge = sourceMaxEdge / sampleSize
                    if (sourceMaxEdge > targetEdge) {
                        val ratio = targetEdge.toFloat() / sourceMaxEdge.toFloat()
                        decoder.setTargetSize(
                            (sourceSize.width * ratio).toInt().coerceAtLeast(1),
                            (sourceSize.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
                decoder.allocator = if (isThumbnail) ImageDecoder.ALLOCATOR_HARDWARE else ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                decoder.setOnPartialImageListener { true }
            }
        } catch (_: Exception) {
            BitmapFactory.decodeFile(
                cacheFile.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(cacheBounds.outWidth, cacheBounds.outHeight, minEdgePx)
                    inPreferredConfig = if (minEdgePx <= 512) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
                }
            )
        }
        return if (bitmap != null) {
            cacheFile.setLastModified(System.currentTimeMillis())
            bitmap
        } else {
            cacheFile.delete()
            null
        }
    }

    private fun isUsbLikeThumbnailSource(filePath: String, sourceConnectionType: String): Boolean {
        if (filePath.startsWith("content://", ignoreCase = true)) return false
        // Imported files are local regardless of the currently connected camera.
        if (filePath.startsWith("/") || filePath.startsWith("file://") ||
            filePath.startsWith("http://", true) || filePath.startsWith("https://", true)) return false
        return sourceConnectionType.equals("USB", ignoreCase = true) ||
            filePath.startsWith("mtp/", ignoreCase = true) ||
            filePath.startsWith("ptp/", ignoreCase = true) ||
            filePath.startsWith("usbms/", ignoreCase = true)
    }

    private fun cacheThumbnail(
        filePath: String,
        bitmap: Bitmap,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        sourceVersionKey: String = ""
    ) {
        val cacheFile = thumbnailCacheFile(filePath, sourceConnectionType, sourceCameraAddress, sourceVersionKey)
        val cacheDir = cacheFile.parentFile
        if (cacheDir != null && !cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        runCatching {
            FileOutputStream(cacheFile).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
                output.flush()
            }
            cacheFile.setLastModified(System.currentTimeMillis())
            enforceThumbnailCacheBudget(cacheDir)
        }.onFailure { error ->
            appLogger.error("PhotoPreviewLoader", "Failed to cache thumbnail: ${error.message}")
            cacheFile.delete()
        }
    }

    private fun thumbnailCacheFile(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        sourceVersionKey: String = ""
    ): File {
        val directory = File(context.cacheDir, "thumbnails")
        val sourceIdentityPath = thumbnailCacheIdentityPath(
            filePath = filePath,
            sourceConnectionType = sourceConnectionType
        )
        val cacheIdentity = listOf(
            "preview-v8",
            sourceConnectionType.trim().uppercase(),
            sourceCameraAddress.trim(),
            sourceVersionKey.trim(),
            sourceIdentityPath
        ).joinToString(separator = "|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(cacheIdentity.toByteArray(StandardCharsets.UTF_8))
        val stableCacheKey = digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        return File(directory, "$stableCacheKey.thumb")
    }

    private fun thumbnailCacheIdentityPath(
        filePath: String,
        sourceConnectionType: String
    ): String {
        if (!isUsbLikeThumbnailSource(filePath, sourceConnectionType)) return filePath

        val cleanPath = filePath.substringBefore('?').trim()
        val segments = cleanPath.split('/').filter { it.isNotBlank() }
        if (segments.size < 3 || !segments.first().equals("mtp", ignoreCase = true)) {
            return filePath
        }

        val stableRelativePath = segments.drop(2).joinToString("/")
        val stableName = stableRelativePath.substringAfterLast('/').trim()
        return if (stableRelativePath.isNotBlank() && !stableName.startsWith("object_", ignoreCase = true)) {
            "usb-mtp/${stableRelativePath.lowercase(Locale.US)}"
        } else {
            filePath
        }
    }

    private fun enforceThumbnailCacheBudget(cacheDir: File?) {
        if (cacheDir == null || !cacheDir.exists()) return

        val thumbnailFiles = cacheDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".thumb") }
            ?.sortedBy { it.lastModified() }
            ?.toMutableList()
            ?: return

        var totalBytes = thumbnailFiles.sumOf { it.length() }
        while (thumbnailFiles.size > THUMBNAIL_CACHE_MAX_FILES || totalBytes > THUMBNAIL_CACHE_MAX_BYTES) {
            val oldest = thumbnailFiles.removeFirstOrNull() ?: break
            totalBytes -= oldest.length()
            oldest.delete()
        }
    }

    private fun scaleThumbnail(bitmap: Bitmap, targetEdgePx: Int): Bitmap {
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        if (maxEdge <= targetEdgePx) return bitmap

        val ratio = targetEdgePx.toFloat() / maxEdge.toFloat()
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun decodePartialJpegPreview(
        data: ByteArray,
        minEdgePx: Int,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(options, minEdgePx, minEdgePx)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(data, 0, data.size, decodeOptions)
        }.getOrNull() ?: return null

        val exif = runCatching { ExifInterface(data.inputStream()) }.getOrNull()
        val orientation = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            ?: ExifInterface.ORIENTATION_NORMAL
        val rotated = if (orientation != ExifInterface.ORIENTATION_NORMAL) {
            bitmap.applyExifOrientation(orientation)
        } else {
            bitmap
        }
        return fixOrientationByImageDimensions(rotated, orientation, imageWidth, imageHeight)
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun calculateInSampleSize(localFile: File, targetEdgePx: Int?): Int {
        if (targetEdgePx == null) {
            return 2
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localFile.absolutePath, bounds)
        return calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetEdgePx)
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        targetEdgePx: Int
    ): Int {
        if (targetEdgePx <= 0) return 1
        val maxEdge = maxOf(width, height)
        if (maxEdge <= 0 || maxEdge <= targetEdgePx) return 1

        var sampleSize = 1
        while (maxEdge / (sampleSize * 2) >= targetEdgePx) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    private suspend fun readMetadata(
        filePath: String,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        fallbackBitmap: Bitmap?
    ): PhotoMetadata? {
        return if (transferSourceResolver.isLocalPath(filePath)) {
            File(filePath).takeIf(File::exists)?.let { readLocalMetadata(it, fallbackBitmap) }
        } else {
            val tempFile = copySourceToTempFile(
                filePath = filePath,
                suffix = ".metadata",
                sourceConnectionType = sourceConnectionType,
                sourceCameraAddress = sourceCameraAddress
            )
            try {
                tempFile?.let { readLocalMetadata(it, fallbackBitmap) }
            } finally {
                tempFile?.delete()
            }
        }
    }

    private fun readLocalMetadata(
        file: File,
        fallbackBitmap: Bitmap?
    ): PhotoMetadata? {
        if (!file.exists()) return null
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            val captureTime = parseExifDate(
                exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            )
            val exifWidth = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                .takeIf { it > 0 }
            val exifHeight = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                .takeIf { it > 0 }
            PhotoMetadata(
                captureTime = captureTime,
                cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)?.takeIf { it.isNotBlank() },
                cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)?.takeIf { it.isNotBlank() },
                lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.takeIf { it.isNotBlank() },
                aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                    .takeIf { it > 0.0 }
                    ?.let { "f/${String.format(Locale.US, "%.1f", it)}" },
                shutterSpeed = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "$it s" },
                focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::formatFocalLength),
                iso = sequenceOf(
                    exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                ).firstOrNull { !it.isNullOrBlank() }?.let { "ISO $it" },
                width = exifWidth ?: fallbackBitmap?.width,
                height = exifHeight ?: fallbackBitmap?.height
            )
        }.getOrNull()
    }

    private fun fallbackMetadata(bitmap: Bitmap?): PhotoMetadata? {
        return bitmap?.let {
            PhotoMetadata(width = it.width, height = it.height)
        }
    }

    private fun parseExifDate(rawValue: String?): Long? {
        if (rawValue.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy:MM:dd HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss"
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).parse(rawValue)?.time
            }.getOrNull()
        }
    }

    private fun formatFocalLength(rawValue: String): String {
        if ('/' in rawValue) {
            val parts = rawValue.split('/')
            val numerator = parts.getOrNull(0)?.toFloatOrNull()
            val denominator = parts.getOrNull(1)?.toFloatOrNull()?.takeIf { it != 0f }
            if (numerator != null && denominator != null) {
                return "${String.format(Locale.US, "%.1f", numerator / denominator)} mm"
            }
        }
        return "${rawValue.trim()} mm"
    }

    private fun memoryCacheKey(
        filePath: String,
        minEdgePx: Int,
        sourceConnectionType: String,
        sourceCameraAddress: String,
        sourceVersionKey: String = ""
    ): String {
        val sourceIdentityPath = thumbnailCacheIdentityPath(
            filePath = filePath,
            sourceConnectionType = sourceConnectionType
        )
        return "thumb|$sourceConnectionType|$sourceCameraAddress|$sourceVersionKey|$sourceIdentityPath|$minEdgePx"
    }

    private fun usbThumbnailVersionKey(
        fileSize: Long,
        imageWidth: Int,
        imageHeight: Int,
        modifiedTime: Long = 0L
    ): String {
        return listOf(
            "usb",
            fileSize.coerceAtLeast(0L),
            modifiedTime.coerceAtLeast(0L),
            imageWidth.coerceAtLeast(0),
            imageHeight.coerceAtLeast(0)
        ).joinToString(separator = ":")
    }
}
