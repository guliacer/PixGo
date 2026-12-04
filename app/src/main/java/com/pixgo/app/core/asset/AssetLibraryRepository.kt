package com.pixgo.app.core.asset

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.FileChecksum
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.CompletedTransferFile
import com.pixgo.app.data.AssetLibraryDao
import com.pixgo.app.data.AssetProjectRefRecord
import com.pixgo.app.data.MediaAssetFileRecord
import com.pixgo.app.data.MediaAssetRecord
import com.pixgo.app.data.PhotographyProjectRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val MAX_PICKED_PHOTO_BYTES = 20L * 1024 * 1024
private const val ORIGINAL_ROLE = "ORIGINAL"
private const val IMAGE_TYPE = "IMAGE"
private const val RAW_TYPE = "RAW"
private const val VIDEO_TYPE = "VIDEO"
private const val OTHER_TYPE = "OTHER"

enum class PhotoImportFailure { UNREADABLE, SIZE, FORMAT }

class PhotoImportException(val failure: PhotoImportFailure) : IOException(failure.name)

data class AssetSummary(
    val asset: MediaAssetRecord,
    val primaryFile: MediaAssetFileRecord?,
    val projectIds: List<String>
)

data class AssetRegistrationResult(
    val registeredCount: Int,
    val failureCount: Int
)

data class AssetIndexResult(
    val indexedCount: Int,
    val failureCount: Int,
    val hasMore: Boolean
)

@Singleton
class AssetLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val assetDao: AssetLibraryDao,
    private val fileSaveHelper: FileSaveHelper,
    private val appLogger: AppLogger
) {
    private val photoImportMutex = Mutex()
    private val indexMutex = Mutex()
    private var pendingIndex: Iterator<File>? = null
    private var indexedDirectoryPath: String? = null

    val assets: Flow<List<AssetSummary>> = combine(
        assetDao.observeAssets(),
        assetDao.observeFiles(),
        assetDao.observeProjectRefs()
    ) { assets, files, refs ->
        val filesByAsset = files.filter { it.role == ORIGINAL_ROLE }.groupBy { it.assetId }
        val projectsByAsset = refs.groupBy(AssetProjectRefRecord::assetId)
        assets.map { asset ->
            AssetSummary(
                asset = asset,
                primaryFile = filesByAsset[asset.assetId].orEmpty().firstOrNull(),
                projectIds = projectsByAsset[asset.assetId].orEmpty().map { it.projectId }
            )
        }
    }

    val projects: Flow<List<PhotographyProjectRecord>> = assetDao.observeProjects()

    suspend fun registerImportedFiles(files: List<CompletedTransferFile>): AssetRegistrationResult = withContext(Dispatchers.IO) {
        var registeredCount = 0
        var failureCount = 0
        files.forEach { item ->
            val localFile = File(item.localPath)
            if (!localFile.isFile || !isSupportedMedia(localFile)) {
                if (!localFile.isFile) {
                    failureCount++
                    appLogger.warning(TAG, "Asset registration skipped because local file is missing")
                }
                return@forEach
            }
            try {
                registerFile(
                    file = localFile,
                    sourceType = item.sourceConnectionType.ifBlank { "LOCAL" },
                    sourceReference = item.sourcePath,
                    contentHash = item.contentHash
                )
                registeredCount++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failureCount++
                appLogger.warning(TAG, "Asset registration failed: ${error.javaClass.simpleName}")
            }
        }
        AssetRegistrationResult(registeredCount, failureCount)
    }

    /** Copy picker-granted input into persistent storage so queued AI jobs never depend on a transient URI grant. */
    suspend fun importPhonePhoto(uri: Uri): AssetSummary = withContext(Dispatchers.IO) {
        photoImportMutex.withLock {
            val directory = File(context.filesDir, "picked-photos")
            if (!directory.isDirectory && !directory.mkdirs()) throw PhotoImportException(PhotoImportFailure.UNREADABLE)
            val staged = File.createTempFile("import-", ".part", directory)
            var converted: File? = null
            try {
                val resolver = context.contentResolver
                val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }.orEmpty().substringAfterLast('/').substringAfterLast('\\')
                resolver.openInputStream(uri)?.use { input ->
                    staged.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_PICKED_PHOTO_BYTES) throw PhotoImportException(PhotoImportFailure.SIZE)
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: throw PhotoImportException(PhotoImportFailure.UNREADABLE)
                if (staged.length() == 0L) throw PhotoImportException(PhotoImportFailure.FORMAT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(staged.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                    bounds.outWidth.toLong() * bounds.outHeight > 100_000_000L) throw PhotoImportException(PhotoImportFailure.FORMAT)
                val originalExtension = when (bounds.outMimeType) {
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> null
                }
                val inputFile = if (originalExtension != null) staged else {
                    val jpeg = File.createTempFile("converted-", ".part", directory)
                    converted = jpeg
                    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(staged)) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val scale = minOf(1f, 4096f / maxOf(info.size.width, info.size.height))
                        decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1))
                    }
                    try {
                        jpeg.outputStream().use { output ->
                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) throw PhotoImportException(PhotoImportFailure.FORMAT)
                        }
                    } finally { bitmap.recycle() }
                    jpeg
                }
                currentCoroutineContext().ensureActive()
                if (inputFile.length() !in 1..MAX_PICKED_PHOTO_BYTES) throw PhotoImportException(PhotoImportFailure.SIZE)
                val hash = FileChecksum.computeFileHash(inputFile)
                val baseName = displayName.substringBeforeLast('.', displayName).replace(Regex("[\\p{Cntrl}/\\\\:*?\"<>|]"), "_")
                    .trim().take(100).ifBlank { "Photo" }
                val destinationDirectory = File(directory, hash)
                val destination = File(destinationDirectory, baseName + "." + (originalExtension ?: "jpg"))
                // Complete the short file/Room commit even if the screen is left at this point.
                withContext(NonCancellable) {
                    if (!destinationDirectory.isDirectory && !destinationDirectory.mkdirs()) throw PhotoImportException(PhotoImportFailure.UNREADABLE)
                    val created = !destination.exists()
                    if (created && !inputFile.renameTo(destination)) throw PhotoImportException(PhotoImportFailure.UNREADABLE)
                    var registered = false
                    try {
                        registerFile(destination, "PHONE", uri.toString(), hash)
                        registered = true
                        val record = checkNotNull(assetDao.findFileByPath(destination.path))
                        AssetSummary(checkNotNull(assetDao.findAsset(record.assetId)), record, emptyList())
                    } finally {
                        if (created && !registered) destination.delete()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: PhotoImportException) {
                throw error
            } catch (error: Exception) {
                appLogger.warning(TAG, "Phone photo import failed: "+error.javaClass.simpleName)
                throw PhotoImportException(PhotoImportFailure.UNREADABLE)
            } finally {
                staged.delete()
                converted?.delete()
            }
        }
    }

    suspend fun indexExistingSaveDirectory(restart: Boolean = false): AssetIndexResult = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            val directory = fileSaveHelper.getSaveDirectory()
            check(directory.isDirectory && directory.canRead()) { "Save directory is not readable" }
            val coroutineContext = currentCoroutineContext()
            if (restart || pendingIndex == null || indexedDirectoryPath != directory.absolutePath) {
                pendingIndex = directory.walkTopDown().iterator()
                indexedDirectoryPath = directory.absolutePath
            }
            val iterator = checkNotNull(pendingIndex)
            var indexed = 0
            var failures = 0
            var inspected = 0
            while (inspected < MAX_INDEX_BATCH_FILES && iterator.hasNext()) {
                coroutineContext.ensureActive()
                val file = iterator.next()
                if (!file.isFile || !isSupportedMedia(file)) continue
                inspected++
                try {
                    if (registerFile(file, "LOCAL", null, "", refreshExisting = false)) indexed++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    failures++
                    appLogger.warning(TAG, "Asset indexing failed: ${error.javaClass.simpleName}")
                }
            }
            val hasMore = iterator.hasNext()
            if (!hasMore) pendingIndex = null
            AssetIndexResult(indexed, failures, hasMore)
        }
    }

    suspend fun createProject(name: String, description: String = ""): PhotographyProjectRecord? = withContext(Dispatchers.IO) {
        val normalizedName = name.trim()
        if (normalizedName.isBlank()) return@withContext null
        val existing = assetDao.findProjectByName(normalizedName)
        if (existing != null) return@withContext existing
        val project = PhotographyProjectRecord(
            projectId = UUID.randomUUID().toString(),
            name = normalizedName,
            description = description.trim()
        )
        assetDao.insertProject(project)
        project
    }

    suspend fun setProject(assetId: String, projectId: String?) {
        withContext(Dispatchers.IO) { assetDao.replaceProject(assetId, projectId) }
    }

    suspend fun setFavorite(assetId: String, favorite: Boolean) {
        withContext(Dispatchers.IO) { assetDao.setFavorite(assetId, favorite) }
    }

    private suspend fun registerFile(
        file: File,
        sourceType: String,
        sourceReference: String?,
        contentHash: String,
        refreshExisting: Boolean = true
    ): Boolean {
        val normalizedPath = file.absoluteFile.normalize().path
        val existingFile = assetDao.findFileByPath(normalizedPath)
        val existingAsset = existingFile?.let { assetDao.findAsset(it.assetId) }
        val metadata = inspectFile(file)
        val assetId = existingAsset?.assetId ?: stableAssetId(normalizedPath)
        // 收藏等业务更新时间不能充当文件版本；已有校验和必须从当前字节重新核对。
        val resolvedHash = contentHash.ifBlank {
            if (existingAsset?.contentHash?.isNotBlank() == true) FileChecksum.computeFileHash(file) else ""
        }
        val sourceChanged = existingFile != null &&
            (existingFile.byteSize != file.length() || resolvedHash != existingAsset?.contentHash.orEmpty() ||
                file.lastModified() > (existingAsset?.updatedAt ?: 0L))
        val asset = MediaAssetRecord(
            assetId = assetId,
            displayName = file.name,
            mediaType = metadata.mediaType,
            mimeType = metadata.mimeType,
            byteSize = file.length(),
            width = metadata.width,
            height = metadata.height,
            captureTime = metadata.captureTime,
            importedAt = existingAsset?.importedAt ?: System.currentTimeMillis(),
            sourceType = if (!refreshExisting) existingAsset?.sourceType ?: sourceType else sourceType,
            sourceReference = sourceReference ?: existingAsset?.sourceReference,
            contentHash = resolvedHash,
            createdAt = existingAsset?.createdAt ?: System.currentTimeMillis()
        )
        val assetFile = MediaAssetFileRecord(
            assetId = assetId,
            filePath = normalizedPath,
            role = ORIGINAL_ROLE,
            mimeType = metadata.mimeType,
            byteSize = file.length(),
            width = metadata.width,
            height = metadata.height,
            contentHash = resolvedHash
        )
        if (!sourceChanged && existingAsset != null &&
            existingAsset.copy(
                isFavorite = false,
                processingState = "UNPROCESSED",
                updatedAt = asset.updatedAt
            ) == asset &&
            existingFile.copy(fileId = 0, createdAt = assetFile.createdAt) == assetFile
        ) return false
        assetDao.registerAsset(asset, assetFile, projectId = null)
        return true
    }

    private fun stableAssetId(normalizedPath: String): String {
        // 同内容的两份独立文件仍是两个可管理素材；哈希只作为去重线索，不合并 assetId。
        return "asset-${sha256("path:$normalizedPath").take(32)}"
    }

    private fun inspectFile(file: File): FileMetadata {
        val extension = file.extension.lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: when (extension) {
                in RAW_EXTENSIONS -> "image/x-raw"
                in VIDEO_EXTENSIONS -> "video/*"
                else -> "application/octet-stream"
            }
        val mediaType = when {
            extension in RAW_EXTENSIONS -> RAW_TYPE
            extension in VIDEO_EXTENSIONS -> VIDEO_TYPE
            extension in IMAGE_EXTENSIONS || mimeType.startsWith("image/") -> IMAGE_TYPE
            else -> OTHER_TYPE
        }

        val dimensions = when (mediaType) {
            VIDEO_TYPE -> readVideoDimensions(file)
            else -> readImageDimensions(file)
        }
        val captureTime = if (mediaType != VIDEO_TYPE) {
            runCatching {
                ExifInterface(file).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?.let(::parseExifDate)
            }.getOrNull()
        } else {
            null
        }
        return FileMetadata(
            mediaType = mediaType,
            mimeType = mimeType,
            width = dimensions.first,
            height = dimensions.second,
            captureTime = captureTime
        )
    }

    private fun readImageDimensions(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
    }

    private fun readVideoDimensions(file: File): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            width to height
        }.getOrDefault(0 to 0).also {
            runCatching { retriever.release() }
        }
    }

    private fun parseExifDate(value: String): Long? {
        return runCatching {
            java.time.LocalDateTime.parse(
                value.trim(),
                java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
            ).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    private fun isSupportedMedia(file: File): Boolean =
        file.extension.lowercase() in IMAGE_EXTENSIONS ||
            file.extension.lowercase() in RAW_EXTENSIONS ||
            file.extension.lowercase() in VIDEO_EXTENSIONS

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    private data class FileMetadata(
        val mediaType: String,
        val mimeType: String,
        val width: Int,
        val height: Int,
        val captureTime: Long?
    )

    private companion object {
        const val TAG = "AssetLibrary"
        const val MAX_INDEX_BATCH_FILES = 2000
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
        val RAW_EXTENSIONS = setOf("dng", "cr2", "cr3", "nef", "arw", "rw2", "orf", "raf", "srw", "pef", "x3f", "3fr")
        val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "avi", "mkv", "webm", "mts", "m2ts")
    }
}
