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
import java.util.UUID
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
     * 解析用户配置的最终保存目录。
     * Android 13+ 无全文件访问时，相对路径映射到公共 Pictures 下的可发现位置，
     * 不再静默落到应用专属目录（否则关闭“同步到相册”后用户找不到文件）。
     */
    fun resolveEffectiveSaveDirectory(configuredPath: String): File {
        return resolveConfiguredPathWithContext(context, configuredPath)
    }

    /**
     * FTP 接收收件箱：始终使用应用可写目录，避免相机上传时因公共目录无直接写权限失败。
     * 上传完成后由 [TransferImportFinalizer] 再落到 [getSaveDirectory]。
     */
    fun getFtpInboxDirectory(): File {
        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
            FTP_INBOX_DIRECTORY
        )
        if (!directory.exists()) {
            directory.mkdirs()
        }
        return directory
    }

    suspend fun buildDestinationFile(fileName: String): File {
        val directory = getSaveDirectory()
        ensureDirectoryWritable(directory)
        return File(directory, sanitizeFileName(fileName))
    }

    /**
     * 将 [sourceFile] 落到用户配置的保存目录，返回最终文件。
     * 顺序：同路径保留 → rename → copy+delete → MediaStore 公共写入。
     * 任一成功都保证文件出现在可发现的保存位置；失败返回 null（保留原文件）。
     */
    suspend fun moveToSaveDirectory(sourceFile: File): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return@withContext null
        val uniqueName = resolveUniqueDestinationFileName(sourceFile.name)
        val targetFile = buildDestinationFile(uniqueName)
        if (targetFile.absolutePath == sourceFile.absolutePath) {
            return@withContext targetFile
        }

        ensureDirectoryWritable(targetFile.parentFile)
        val renamed = runCatching { sourceFile.renameTo(targetFile) }.getOrDefault(false)
        if (renamed && targetFile.exists() && targetFile.length() > 0L) {
            return@withContext targetFile
        }

        val copied = runCatching {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, 256 * 1024)
                    output.flush()
                }
            }
            targetFile.exists() && targetFile.length() == sourceFile.length()
        }.getOrDefault(false)
        if (copied) {
            runCatching { sourceFile.delete() }
            return@withContext targetFile
        }
        runCatching { if (targetFile.exists() && targetFile.length() <= 0L) targetFile.delete() }

        val mimeType = getMimeType(uniqueName)
        val publishedFile = publishToGallery(
            file = sourceFile,
            mimeType = mimeType,
            destinationFileName = uniqueName
        )
        if (publishedFile != null) {
            if (sourceFile.absolutePath != publishedFile.absolutePath) {
                runCatching { sourceFile.delete() }
            }
            return@withContext publishedFile
        }
        null
    }

    /** 完成的原文件落盘失败时迁入持久恢复目录，不能留给临时目录清理。 */
    suspend fun preserveImportedFile(sourceFile: File): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.isFile || sourceFile.length() <= 0L) return@withContext null
        if (!isTemporaryImportFile(sourceFile)) return@withContext sourceFile
        val directory = File(context.filesDir, "import-recovery/${UUID.randomUUID()}")
        if (!directory.mkdirs()) return@withContext null
        val target = File(directory, sanitizeFileName(sourceFile.name))
        try {
            val sourceSize = sourceFile.length()
            if (sourceFile.renameTo(target)) return@withContext target
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, 256 * 1024)
                    output.flush()
                    output.fd.sync()
                }
            }
            if (target.length() != sourceSize) {
                target.delete()
                return@withContext null
            }
            sourceFile.delete()
            target
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    fun isTemporaryImportFile(file: File): Boolean {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val path = file.absoluteFile.normalize().path
        return listOf(TRANSFER_STAGING_DIRECTORY, FTP_INBOX_DIRECTORY).any { name ->
            path.startsWith(File(root, name).absoluteFile.normalize().path + File.separator)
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

    private fun ensureDirectoryWritable(directory: File?): Boolean {
        if (directory == null) return false
        if (!directory.exists() && !directory.mkdirs()) {
            return false
        }
        return directory.isDirectory && (directory.canWrite() || directory.exists())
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
            absolutePath = resolvePublishedMediaFile(
                uri = uri,
                requestedFile = targetFile,
                mimeType = mimeType
            ).absolutePath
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

    /**
     * 将 [file] 发布到系统相册/公共媒体库，返回**实际写入**的文件。
     * 通过 SAF 或 MediaStore 落盘时，真实路径可能与 [buildDestinationFile] 不一致
     * （如 `Photo` 被 MediaStore 归一化到 `Pictures/Photo`），因此必须从插入的
     * content Uri 解析真实路径，而不是假设目标路径。
     */
    suspend fun publishToGallery(
        file: File,
        mimeType: String,
        destinationFileName: String = file.name
    ): File? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
            return@withContext null
        }

        val targetFile = buildDestinationFile(destinationFileName)
        if (file.absolutePath == targetFile.absolutePath) {
            return@withContext publishExistingPublicFile(file, mimeType)
        }

        tryRenameToGallery(file, targetFile, mimeType)?.let { return@withContext it }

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
        ) ?: return@withContext null

        val published = runCatching {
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
            } ?: return@withContext null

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

        if (!published) return@withContext null
        resolvePublishedMediaFile(uri = targetUri, requestedFile = targetFile, mimeType = mimeType)
    }

    /**
     * 从 MediaStore content Uri 解析真实落盘文件。
     * 优先读 DATA 列（绝对路径）；取不到时退回 [requestedFile]。
     */
    @Suppress("DEPRECATION")
    private fun resolvePublishedMediaFile(uri: Uri, requestedFile: File, mimeType: String): File {
        val resolved = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (column >= 0) cursor.getString(column) else null
                } else {
                    null
                }
            }
        }.getOrNull()

        val resolvedFile = resolved?.takeIf { it.isNotBlank() }?.let { File(it) }
        return when {
            resolvedFile != null && resolvedFile.exists() -> resolvedFile
            requestedFile.exists() -> requestedFile
            resolvedFile != null -> resolvedFile
            else -> requestedFile
        }
    }

    private suspend fun tryRenameToGallery(sourceFile: File, targetFile: File, mimeType: String): File? {
        if (!sourceFile.exists()) return null
        if (targetFile.exists()) return null
        val parentDir = targetFile.parentFile
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            return null
        }
        val renamed = sourceFile.renameTo(targetFile)
        if (!renamed) return null
        val published = runCatching { publishExistingPublicFile(targetFile, mimeType) }.getOrNull()
        if (published == null) {
            val movedBack = targetFile.renameTo(sourceFile)
            if (!movedBack) {
                // 回滚失败时返回仍存在的实际文件，不能删除已下载的唯一副本。
                return targetFile.takeIf { it.isFile && it.length() > 0L }
            }
            return null
        }
        return published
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
    private suspend fun publishExistingPublicFile(file: File, mimeType: String): File? {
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
            val updated = runCatching {
                resolver.update(existingRecord.uri, metadata, null, null) >= 0
            }.getOrDefault(false)
            if (!updated) return null
            // 已有记录：优先用 MediaStore 记录的真实路径
            val actual = existingRecord.absolutePath.takeIf { it.isNotBlank() }?.let { File(it) }
            return when {
                actual != null && actual.exists() -> actual
                file.exists() -> file
                actual != null -> actual
                else -> file
            }
        }

        return copyPublicFileThroughMediaStore(file, mimeType)
    }

    private fun copyPublicFileThroughMediaStore(file: File, mimeType: String): File? {
        val tempFile = File(context.cacheDir, "${file.name}.pixgo-gallery")
        return runCatching {
            FileInputStream(file).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            // 用原文件作为 requestedFile：MediaStore 可能把路径归一化到 Pictures/...
            publishToGalleryBlocking(tempFile, file.name, mimeType, requestedFile = file)
                ?: file.takeIf { it.exists() }
        }.getOrNull().also {
            tempFile.delete()
        }
    }

    private fun publishToGalleryBlocking(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        requestedFile: File? = null
    ): File? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return null
        }

        val targetFile = requestedFile ?: resolveConfiguredPathWithContext(context, DEFAULT_RELATIVE_SAVE_PATH).let { defaultDirectory ->
            File(defaultDirectory, sanitizeFileName(displayName))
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
        ) ?: return null

        val published = runCatching {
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
            } ?: return null
            resolver.update(
                targetUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            ) >= 0
        }.onFailure {
            resolver.delete(targetUri, null, null)
        }.getOrDefault(false)

        if (!published) return null
        return resolvePublishedMediaFile(uri = targetUri, requestedFile = targetFile, mimeType = mimeType)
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
        private const val PUBLIC_MEDIA_SAVE_ROOT = "Pictures"
        private const val MEDIASTORE_LOOKUP_RETRIES = 12
        private const val MEDIASTORE_LOOKUP_DELAY_MS = 150L
        private const val TRANSFER_STAGING_DIRECTORY = "transfer-staging"
        private const val FTP_INBOX_DIRECTORY = "ftp-inbox"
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
                return File(
                    Environment.getExternalStorageDirectory(),
                    "$PUBLIC_MEDIA_SAVE_ROOT/$DEFAULT_RELATIVE_SAVE_PATH"
                )
            }

            return File(
                Environment.getExternalStorageDirectory(),
                normalizePublicRelativeSavePath(normalizedPath.trimStart('/'))
            )
        }

        /**
         * 解析最终用户可见的保存目录：
         * - SAF tree URI 原样使用
         * - 相对路径映射到公共媒体目录（默认 `Pictures/Photo`），便于文件管理器与 MediaStore 发现
         * - Android 13+ 不再静默回退到应用专属目录；FTP 等无写权限场景改走收件箱 + MediaStore 落盘
         */
        fun resolveConfiguredPathWithContext(context: Context, configuredPath: String): File {
            val trimmed = configuredPath.trim()
            if (trimmed.startsWith("content://")) {
                return resolveConfiguredPath(trimmed)
            }

            val resolved = resolveConfiguredPath(trimmed)
            val appSpecificRoot = context.getExternalFilesDir(null)?.absolutePath
            if (appSpecificRoot != null && resolved.absolutePath.startsWith(appSpecificRoot)) {
                return resolved
            }

            // 已是公共媒体树或持有全文件访问时，直接使用
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
                return resolved
            }

            val externalRoot = Environment.getExternalStorageDirectory().absolutePath
            if (!resolved.absolutePath.startsWith(externalRoot)) {
                return resolved
            }

            val relativeSuffix = resolved.absolutePath
                .removePrefix(externalRoot)
                .removePrefix("/")
            return File(
                Environment.getExternalStorageDirectory(),
                normalizePublicRelativeSavePath(relativeSuffix)
            )
        }

        /**
         * 将相对保存路径规范到可被 MediaStore 接受的公共媒体根下。
         * `Photo` → `Pictures/Photo`；已在 Pictures/DCIM/Movies/Download/Documents 下则保持。
         */
        fun normalizePublicRelativeSavePath(relativePath: String): String {
            val normalized = relativePath.trim().trim('/').replace('\\', '/')
            if (normalized.isBlank()) {
                return "$PUBLIC_MEDIA_SAVE_ROOT/$DEFAULT_RELATIVE_SAVE_PATH"
            }
            val firstSegment = normalized.substringBefore('/')
            val alreadyPublicRoot = firstSegment.equals("Pictures", ignoreCase = true) ||
                firstSegment.equals("DCIM", ignoreCase = true) ||
                firstSegment.equals("Movies", ignoreCase = true) ||
                firstSegment.equals("Download", ignoreCase = true) ||
                firstSegment.equals("Documents", ignoreCase = true)
            return if (alreadyPublicRoot) {
                normalized
            } else {
                "$PUBLIC_MEDIA_SAVE_ROOT/$normalized"
            }
        }

        fun sanitizeFileName(fileName: String): String {
            val sanitized = fileName.trim()
                .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                .trim('_', '.', ' ')
            return sanitized.ifBlank { "PixGo_${System.currentTimeMillis()}.bin" }
        }

        fun cleanupStagingDirectory(
            context: Context,
            maxAgeMs: Long = 24 * 60 * 60 * 1000L,
            retainedPaths: Set<String> = emptySet()
        ) {
            val stagingDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                TRANSFER_STAGING_DIRECTORY
            )
            if (!stagingDir.exists()) return
            val cutoff = System.currentTimeMillis() - maxAgeMs
            stagingDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff && file.absolutePath !in retainedPaths) {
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
