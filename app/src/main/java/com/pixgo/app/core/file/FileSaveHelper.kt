package com.pixgo.app.core.file

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.pixgo.app.core.data.DEFAULT_SAVE_PATH
import com.pixgo.app.core.data.SettingsRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class GalleryPendingEntry(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    val absolutePath: String = ""
)

class FileSaveHelper @Inject constructor(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    private data class MediaStoreRecord(
        val uri: Uri,
        val absolutePath: String,
        val isPending: Boolean
    )

    suspend fun getSaveDirectory(): File {
        val configuredPath = settingsRepository.savePath.first().ifBlank { DEFAULT_RELATIVE_SAVE_PATH }
        return resolveConfiguredPathWithContext(context, configuredPath)
    }

    /**
     * 在 [resolveConfiguredPath] 基础上增加 Android 13+ 权限回退：
     * 当目标路径位于外部存储根目录且未持有 MANAGE_EXTERNAL_STORAGE 时，
     * 回退到应用专属存储 [Context.getExternalFilesDir]，避免写入失败。
     */
    fun resolveEffectiveSaveDirectory(configuredPath: String): File {
        return resolveConfiguredPathWithContext(context, configuredPath)
    }

    suspend fun buildDestinationFile(fileName: String): File {
        val directory = getSaveDirectory()
        if (!directory.exists()) {
            directory.mkdirs()
        }
        return File(directory, sanitizeFileName(fileName))
    }

    /**
     * 将 [sourceFile] 移动到保存目录，返回移动后的目标文件。
     * 当目标已存在时生成唯一文件名；移动失败时返回 null（保留原文件）。
     */
    suspend fun moveToSaveDirectory(sourceFile: File): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return@withContext null
        val uniqueName = resolveUniqueDestinationFileName(sourceFile.name)
        val targetFile = buildDestinationFile(uniqueName)
        if (targetFile.absolutePath == sourceFile.absolutePath) {
            return@withContext targetFile
        }
        val moved = runCatching { sourceFile.renameTo(targetFile) }.getOrDefault(false)
        if (moved) {
            targetFile
        } else {
            null
        }
    }

    suspend fun buildTransferStagingFile(fileName: String): File = withContext(Dispatchers.IO) {
        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
            TRANSFER_STAGING_DIRECTORY
        )
        if (!directory.exists()) {
            directory.mkdirs()
        }
        File(directory, sanitizeFileName(fileName))
    }

    suspend fun preCreateGalleryEntry(
        fileName: String,
        mimeType: String,
        size: Long = 0L,
        dateTakenMs: Long? = null
    ): GalleryPendingEntry? = withContext(Dispatchers.IO) {
        val targetFile = buildDestinationFile(fileName)
        val volumeName = resolveVolumeName(targetFile)
        val resolver = context.contentResolver
        val filesCollection = resolveMediaCollection(volumeName, mimeType)
        val values = buildMediaContentValues(
            file = targetFile,
            mimeType = mimeType,
            size = size,
            modifiedTime = dateTakenMs ?: System.currentTimeMillis()
        ).apply {
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (dateTakenMs != null && dateTakenMs > 0) {
                put(MediaStore.MediaColumns.DATE_TAKEN, dateTakenMs)
            }
        }
        val uri = resolver.insert(filesCollection, values) ?: return@withContext null
        GalleryPendingEntry(
            uri = uri,
            fileName = fileName,
            mimeType = mimeType,
            size = size,
            absolutePath = targetFile.absolutePath
        )
    }

    suspend fun preCreateGalleryEntries(
        files: List<Triple<String, String, Long>>,
        dateTakenMsMap: Map<String, Long> = emptyMap()
    ): List<GalleryPendingEntry> = withContext(Dispatchers.IO) {
        files.mapNotNull { (fileName, mimeType, size) ->
            val dateTaken = dateTakenMsMap[fileName]
            preCreateGalleryEntry(fileName, mimeType, size, dateTaken)
        }
    }

    fun commitGalleryEntry(entry: GalleryPendingEntry): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (entry.size > 0) {
                put(MediaStore.MediaColumns.SIZE, entry.size)
            }
        }
        return runCatching {
            context.contentResolver.update(entry.uri, values, null, null) >= 0
        }.getOrDefault(false)
    }

    fun commitGalleryEntries(entries: List<GalleryPendingEntry>): Int {
        if (entries.isEmpty()) return 0
        if (entries.size == 1) {
            return if (commitGalleryEntry(entries[0])) 1 else 0
        }
        val authority = entries[0].uri.authority ?: return entries.count { commitGalleryEntry(it) }
        val operations = entries.map { entry ->
            ContentProviderOperation.newUpdate(entry.uri)
                .withValue(MediaStore.MediaColumns.IS_PENDING, 0)
                .withValue(MediaStore.MediaColumns.SIZE, entry.size.coerceAtLeast(0L))
                .build()
        }
        return runCatching {
            val results = context.contentResolver.applyBatch(authority, ArrayList(operations))
            results.size
        }.getOrDefault(0).also { committed ->
            if (committed < entries.size) {
                entries.drop(committed).forEach { entry ->
                    runCatching { commitGalleryEntry(entry) }
                }
            }
        }
    }

    fun rollbackGalleryEntry(entry: GalleryPendingEntry) {
        runCatching { context.contentResolver.delete(entry.uri, null, null) }
    }

    fun rollbackGalleryEntries(entries: List<GalleryPendingEntry>) {
        entries.forEach { rollbackGalleryEntry(it) }
    }

    fun openGalleryOutputStream(entry: GalleryPendingEntry): OutputStream? {
        return runCatching { context.contentResolver.openOutputStream(entry.uri, "w") }.getOrNull()
    }

    fun notifyMediaScanner(paths: Array<String>) {
        if (paths.isEmpty()) return
        android.media.MediaScannerConnection.scanFile(context, paths, null, null)
    }

    fun resolveExifDateTaken(file: File): Long? {
        if (!file.exists() || file.length() < 16) return null
        return runCatching {
            ExifInterface(file.absolutePath).let { exif ->
                resolveExifDateTimeMillis(exif)
            }
        }.getOrNull()?.takeIf { it > 0L }
    }

    suspend fun resolveUniqueDestinationFileName(fileName: String): String {
        val targetFile = buildDestinationFile(fileName)
        if (!targetFile.exists()) return fileName
        val nameWithoutExt = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var counter = 1
        var candidate: File
        do {
            val candidateName = if (ext.isNotBlank()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
            candidate = buildDestinationFile(candidateName)
            counter++
        } while (candidate.exists() && counter < 1000)
        return if (ext.isNotBlank()) "${nameWithoutExt}_${counter - 1}.$ext" else "${nameWithoutExt}_${counter - 1}"
    }

    suspend fun publishToGallery(file: File, mimeType: String): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
            return@withContext false
        }

        val targetFile = buildDestinationFile(file.name)
        if (file.absolutePath == targetFile.absolutePath) {
            return@withContext publishExistingPublicFile(file, mimeType)
        }

        if (tryRenameToGallery(file, targetFile, mimeType)) {
            return@withContext true
        }

        val volumeName = resolveVolumeName(targetFile)
        val resolver = context.contentResolver
        val filesCollection = resolveMediaCollection(volumeName, mimeType)
        val dateTaken = resolveExifDateTaken(file)
        val targetUri = resolver.insert(
            filesCollection,
            buildMediaContentValues(
                file = targetFile,
                mimeType = mimeType,
                size = file.length(),
                modifiedTime = file.lastModified()
            ).apply {
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (dateTaken != null && dateTaken > 0L) {
                    put(MediaStore.MediaColumns.DATE_TAKEN, dateTaken)
                }
            }
        ) ?: return@withContext false

        runCatching {
            resolver.openOutputStream(targetUri, "w")?.use { output ->
                val outputChannel = (output as? FileOutputStream)?.channel
                FileInputStream(file).use { inputStream ->
                    val inputChannel = inputStream.channel
                    if (outputChannel != null) {
                        inputChannel.use { srcCh ->
                            outputChannel.use { dstCh ->
                                var offset = 0L
                                val size = file.length()
                                while (offset < size) {
                                    val transferred = dstCh.transferFrom(srcCh, offset, 8L * 1024 * 1024)
                                    if (transferred <= 0) break
                                    offset += transferred
                                }
                            }
                        }
                    } else {
                        inputStream.copyTo(output, 256 * 1024)
                    }
                }
                output.flush()
            } ?: return@withContext false

            val metadata = buildMediaContentValues(
                file = targetFile,
                mimeType = mimeType,
                size = file.length(),
                modifiedTime = file.lastModified()
            ).apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (dateTaken != null && dateTaken > 0L) {
                    put(MediaStore.MediaColumns.DATE_TAKEN, dateTaken)
                }
            }
            resolver.update(targetUri, metadata, null, null) >= 0
        }.onFailure {
            resolver.delete(targetUri, null, null)
        }.getOrDefault(false)
    }

    private suspend fun tryRenameToGallery(sourceFile: File, targetFile: File, mimeType: String): Boolean {
        if (!sourceFile.exists()) return false
        if (targetFile.exists()) return false
        val parentDir = targetFile.parentFile
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            return false
        }
        val renamed = sourceFile.renameTo(targetFile)
        if (!renamed) return false
        val dateTaken = resolveExifDateTaken(targetFile)
        val published = publishExistingPublicFile(targetFile, mimeType)
        if (!published) {
            val movedBack = targetFile.renameTo(sourceFile)
            if (!movedBack) {
                runCatching { targetFile.delete() }
            }
            return false
        }
        return true
    }

    fun getMimeType(fileName: String): String {
        return resolveMimeType(fileName)
    }

    @Suppress("DEPRECATION")
    private suspend fun awaitExistingMediaRecord(
        collection: Uri,
        file: File
    ): MediaStoreRecord? {
        repeat(MEDIASTORE_LOOKUP_RETRIES) { attempt ->
            findExistingMediaRecord(collection, file)?.let { return it }
            if (attempt < MEDIASTORE_LOOKUP_RETRIES - 1) {
                delay(MEDIASTORE_LOOKUP_DELAY_MS)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun findExistingMediaRecord(collection: Uri, file: File): MediaStoreRecord? {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.IS_PENDING
        )
        val selection = "${MediaStore.MediaColumns.DATA} = ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
        val args = arrayOf(file.absolutePath, file.name)

        return runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
                val pendingColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_PENDING)

                var bestMatch: MediaStoreRecord? = null
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val absolutePath = cursor.getString(dataColumn).orEmpty()
                    val isPending = cursor.getInt(pendingColumn) == 1
                    val candidate = MediaStoreRecord(
                        uri = ContentUris.withAppendedId(collection, id),
                        absolutePath = absolutePath,
                        isPending = isPending
                    )

                    if (absolutePath == file.absolutePath) {
                        return@use candidate
                    }

                    if (
                        isPending &&
                        absolutePath.startsWith("${file.parentFile?.absolutePath}${File.separator}.pending-") &&
                        absolutePath.endsWith(file.name)
                    ) {
                        bestMatch = candidate
                    }
                }
                bestMatch
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private suspend fun publishExistingPublicFile(file: File, mimeType: String): Boolean {
        val volumeName = resolveVolumeName(file)
        val resolver = context.contentResolver
        val filesCollection = resolveMediaCollection(volumeName, mimeType)
        val existingRecord = awaitExistingMediaRecord(
            collection = filesCollection,
            file = file
        )

        if (existingRecord != null) {
            val metadata = buildMediaContentValues(
                file = file,
                mimeType = mimeType,
                size = file.length(),
                modifiedTime = file.lastModified()
            ).apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            return runCatching {
                resolver.update(existingRecord.uri, metadata, null, null) >= 0
            }.getOrDefault(false)
        }

        return copyPublicFileThroughMediaStore(file, mimeType)
    }

    private fun copyPublicFileThroughMediaStore(file: File, mimeType: String): Boolean {
        val tempFile = File(context.cacheDir, "${file.name}.pixgo-gallery")
        return runCatching {
            FileInputStream(file).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            publishToGalleryBlocking(tempFile, file.name, mimeType)
        }.getOrDefault(false).also {
            tempFile.delete()
        }
    }

    private fun publishToGalleryBlocking(sourceFile: File, displayName: String, mimeType: String): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return false
        }

        val targetFile = resolveConfiguredPathWithContext(context, DEFAULT_RELATIVE_SAVE_PATH).let { defaultDirectory ->
            File(defaultDirectory, displayName)
        }
        val volumeName = resolveVolumeName(targetFile)
        val resolver = context.contentResolver
        val filesCollection = resolveMediaCollection(volumeName, mimeType)
        val targetUri = resolver.insert(
            filesCollection,
            buildMediaContentValues(
                file = targetFile,
                mimeType = mimeType,
                size = sourceFile.length(),
                modifiedTime = sourceFile.lastModified()
            ).apply {
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        ) ?: return false

        return runCatching {
            resolver.openOutputStream(targetUri, "w")?.use { output ->
                val outputChannel = (output as? java.io.FileOutputStream)?.channel
                FileInputStream(sourceFile).use { inputStream ->
                    val inputChannel = inputStream.channel
                    if (outputChannel != null) {
                        inputChannel.use { srcCh ->
                            outputChannel.use { dstCh ->
                                var offset = 0L
                                val size = sourceFile.length()
                                while (offset < size) {
                                    val transferred = dstCh.transferFrom(srcCh, offset, 8L * 1024 * 1024)
                                    if (transferred <= 0) break
                                    offset += transferred
                                }
                            }
                        }
                    } else {
                        inputStream.copyTo(output, 256 * 1024)
                    }
                }
                output.flush()
            } ?: return false
            resolver.update(
                targetUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            ) >= 0
        }.onFailure {
            resolver.delete(targetUri, null, null)
        }.getOrDefault(false)
    }

    private fun buildMediaContentValues(
        file: File,
        mimeType: String,
        size: Long = file.length(),
        modifiedTime: Long = file.lastModified(),
        dateTakenMs: Long? = null
    ): ContentValues {
        val nowSeconds = System.currentTimeMillis() / 1_000
        return ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.SIZE, size)
            put(MediaStore.MediaColumns.DATE_ADDED, nowSeconds)
            put(MediaStore.MediaColumns.DATE_MODIFIED, modifiedTime / 1_000)
            if (dateTakenMs != null && dateTakenMs > 0L) {
                put(MediaStore.MediaColumns.DATE_TAKEN, dateTakenMs)
            }
            resolveMediaStoreRelativePath(file, mimeType)?.let { relativePath ->
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
        }
    }

    private fun resolveExifDateTimeMillis(exif: ExifInterface): Long? {
        val rawValue = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
            ?: return null
        return runCatching {
            EXIF_DATE_FORMAT.parse(rawValue)?.time
        }.getOrNull()
    }

    private fun resolveMediaCollection(volumeName: String, mimeType: String): Uri {
        return when {
            mimeType.startsWith("image/") -> MediaStore.Images.Media.getContentUri(volumeName)
            mimeType.startsWith("video/") -> MediaStore.Video.Media.getContentUri(volumeName)
            else -> MediaStore.Downloads.getContentUri(volumeName)
        }
    }

    private fun resolveMediaStoreRelativePath(file: File, mimeType: String): String? {
        val relativePath = resolveRelativePath(file)
            ?.replace('\\', '/')
            ?.trim('/')
            .orEmpty()
        if (relativePath.isBlank()) {
            return null
        }

        val firstSegment = relativePath.substringBefore('/').lowercase()
        val allowedRoot = when {
            mimeType.startsWith("image/") -> "Pictures"
            mimeType.startsWith("video/") -> "Movies"
            else -> "Download"
        }
        val isAllowed = when {
            mimeType.startsWith("image/") -> firstSegment == "pictures" || firstSegment == "dcim"
            mimeType.startsWith("video/") -> firstSegment == "movies" || firstSegment == "dcim"
            else -> firstSegment == "download" || firstSegment == "documents"
        }
        val normalizedPath = if (isAllowed) relativePath else "$allowedRoot/$relativePath"
        return "$normalizedPath/"
    }

    private fun resolveRelativePath(file: File): String? {
        val rootPath = resolveVolumeRootPath(file) ?: return null
        val relativeParent = file.parentFile
            ?.absolutePath
            ?.removePrefix(rootPath)
            ?.trimStart(File.separatorChar)
            .orEmpty()

        return when {
            relativeParent.isBlank() -> null
            relativeParent.endsWith(File.separator) -> relativeParent
            else -> "$relativeParent${File.separator}"
        }
    }

    private fun resolveVolumeName(file: File): String {
        val rootPath = resolveVolumeRootPath(file)
        return when {
            rootPath == null -> MediaStore.VOLUME_EXTERNAL_PRIMARY
            rootPath == Environment.getExternalStorageDirectory().absolutePath -> MediaStore.VOLUME_EXTERNAL_PRIMARY
            rootPath.startsWith("/storage/") -> rootPath.substringAfter("/storage/").substringBefore('/')
            else -> MediaStore.VOLUME_EXTERNAL_PRIMARY
        }
    }

    private fun resolveVolumeRootPath(file: File): String? {
        val absolutePath = file.absolutePath
        val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
        if (absolutePath.startsWith(primaryRoot)) {
            return primaryRoot
        }

        val storagePrefix = "/storage/"
        if (!absolutePath.startsWith(storagePrefix)) {
            return null
        }

        val volumeSegment = absolutePath.removePrefix(storagePrefix).substringBefore('/')
        if (volumeSegment.isBlank()) {
            return null
        }

        return "$storagePrefix$volumeSegment"
    }

    companion object {
        private const val DEFAULT_RELATIVE_SAVE_PATH = DEFAULT_SAVE_PATH
        private const val MEDIASTORE_LOOKUP_RETRIES = 12
        private const val MEDIASTORE_LOOKUP_DELAY_MS = 150L
        private const val TRANSFER_STAGING_DIRECTORY = "transfer-staging"
        private val EXIF_DATE_FORMAT = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply {
            isLenient = false
        }

        fun resolveConfiguredPath(configuredPath: String): File {
            val normalizedPath = configuredPath.trim().ifBlank { DEFAULT_RELATIVE_SAVE_PATH }
            if (normalizedPath.startsWith("content://")) {
                resolveTreeUriToDirectory(Uri.parse(normalizedPath))?.let { return it }
            }

            if (normalizedPath.startsWith("/")) {
                val externalRoot = Environment.getExternalStorageDirectory().canonicalFile.absolutePath
                val candidate = try {
                    File(normalizedPath).canonicalFile.absolutePath
                } catch (e: Exception) {
                    normalizedPath
                }
                // 限定绝对路径到 External Storage 子树或 /storage 下任意挂载卷；越界则回退默认
                if (candidate.startsWith(externalRoot) || candidate.startsWith("/storage/")) {
                    return File(candidate)
                }
                return File(Environment.getExternalStorageDirectory(), DEFAULT_RELATIVE_SAVE_PATH)
            }

            return File(Environment.getExternalStorageDirectory(), normalizedPath.trimStart('/'))
        }

        /**
         * 带权限回退的保存路径解析：
         * - Android 13+ (API 33+) 未持有 MANAGE_EXTERNAL_STORAGE 时，
         *   若解析结果位于外部存储根目录（非应用专属目录），回退到应用专属存储。
         * - SAF tree URI (content://) 路径不受影响。
         * - Android 11-12 保持原行为（依赖 MANAGE_EXTERNAL_STORAGE）。
         */
        fun resolveConfiguredPathWithContext(context: Context, configuredPath: String): File {
            val resolved = resolveConfiguredPath(configuredPath)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return resolved
            }
            // Android 13+：已持有 MANAGE_EXTERNAL_STORAGE 时保持原路径
            if (Environment.isExternalStorageManager()) {
                return resolved
            }
            // 检查是否位于应用专属存储（无需权限即可写入）
            val appSpecificRoot = context.getExternalFilesDir(null)?.absolutePath
            if (appSpecificRoot != null && resolved.absolutePath.startsWith(appSpecificRoot)) {
                return resolved
            }
            // 检查是否位于外部存储根目录（需要 MANAGE_EXTERNAL_STORAGE）
            val externalRoot = Environment.getExternalStorageDirectory().absolutePath
            if (resolved.absolutePath.startsWith(externalRoot)) {
                // 回退到应用专属存储下的同名子目录
                val relativeSuffix = resolved.absolutePath.removePrefix(externalRoot).removePrefix("/")
                val fallbackParent = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                return if (relativeSuffix.isBlank()) {
                    File(fallbackParent, DEFAULT_RELATIVE_SAVE_PATH)
                } else {
                    File(fallbackParent, relativeSuffix)
                }
            }
            return resolved
        }

        fun sanitizeFileName(fileName: String): String {
            val sanitized = fileName.trim()
                .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                .trim('_', '.', ' ')
            return sanitized.ifBlank { "PixGo_${System.currentTimeMillis()}.bin" }
        }

        fun cleanupStagingDirectory(context: Context, maxAgeMs: Long = 24 * 60 * 60 * 1000L) {
            val stagingDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                TRANSFER_STAGING_DIRECTORY
            )
            if (!stagingDir.exists()) return
            val cutoff = System.currentTimeMillis() - maxAgeMs
            stagingDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    runCatching { file.delete() }
                }
            }
        }

        fun resolveMimeType(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "arw", "arq", "srf", "sr2", "raw" -> "image/x-sony-arw"
                "dng" -> "image/dng"
                "png" -> "image/png"
                "mp4", "m4v", "lrf", "lrv" -> "video/mp4"
                "mxf" -> "video/mxf"
                "avi" -> "video/avi"
                "mov" -> "video/quicktime"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "3gp" -> "video/3gpp"
                "3g2" -> "video/3gpp2"
                "ts", "mts", "m2ts" -> "video/mp2t"
                "wmv" -> "video/x-ms-wmv"
                "flv" -> "video/x-flv"
                "vob", "mpg", "mpeg" -> "video/mpeg"
                else -> "application/octet-stream"
            }
        }

        private fun resolveTreeUriToDirectory(treeUri: Uri): File? {
            return runCatching {
                val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
                val volumeId = treeDocumentId.substringBefore(':', missingDelimiterValue = "")
                val relativePath = treeDocumentId.substringAfter(':', missingDelimiterValue = "")
                    .ifBlank { DEFAULT_RELATIVE_SAVE_PATH }

                val rootPath = when {
                    volumeId.equals("primary", ignoreCase = true) -> Environment.getExternalStorageDirectory().absolutePath
                    volumeId.isNotBlank() -> "/storage/$volumeId"
                    else -> return null
                }

                File(rootPath, relativePath)
            }.getOrNull()
        }
    }
}
