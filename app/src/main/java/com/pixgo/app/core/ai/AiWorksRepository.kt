package com.pixgo.app.core.ai

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.data.AiJobRecord
import com.pixgo.app.data.MediaAssetRecord
import com.pixgo.app.data.PixGoDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Immutable read-only file handles. UI may render single, side-by-side or slider comparison. */
data class AiWorkFile(val asset: MediaAssetRecord, val uri: Uri)

@Singleton
class AiWorksRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PixGoDatabase,
    private val workflow: AiWorkflowRepository,
    private val files: FileSaveHelper
) {
    val works: Flow<List<AiJobRecord>> = workflow.works
    suspend fun versions(assetId: String): List<AiJobRecord> = workflow.versions(assetId)
    suspend fun chooseFinal(jobId: String) = workflow.setFinalVersion(jobId)
    suspend fun favorite(assetId: String, selected: Boolean) = workflow.setFavorite(assetId, selected)
    suspend fun share(assetId: String): AiWorkFile = withContext(Dispatchers.IO) {
        if (database.aiJobDao().findByOutput(assetId) == null) throw AiFailure("VERSION_REQUIRED")
        val (asset, file) = checkedFile(assetId)
        AiWorkFile(asset, FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file))
    }
    suspend fun comparison(assetIds: List<String>): List<AiWorkFile> = withContext(Dispatchers.IO) {
        if (assetIds.size !in 2..4 || assetIds.distinct().size != assetIds.size) throw AiFailure("COMPARISON_LIMIT")
        assetIds.map { id ->
            val (asset, file) = checkedFile(id)
            val shareable = if (file.canonicalPath.startsWith(context.filesDir.canonicalPath + File.separator)) file else {
                if (file.length() > 30L * 1024 * 1024) throw AiFailure("IMAGE_SIZE")
                val directory = File(context.cacheDir, "shared-originals")
                if (!directory.isDirectory && !directory.mkdirs()) throw AiFailure("SAVE_FAILED")
                val temporary = File(directory, UUID.randomUUID().toString() + ".part")
                val copy = File(directory, "ai-compare-" + UUID.randomUUID().toString() + "." + file.extension)
                try {
                    file.inputStream().use { input -> FileOutputStream(temporary).use { out -> input.copyTo(out); out.flush(); out.fd.sync() } }
                    if (!temporary.renameTo(copy)) throw AiFailure("SAVE_FAILED")
                } finally { temporary.delete() }
                copy
            }
            AiWorkFile(asset, FileProvider.getUriForFile(context, context.packageName + ".fileprovider", shareable))
        }
    }
    suspend fun export(assetId: String): String = withContext(Dispatchers.IO) {
        if (database.aiJobDao().findByOutput(assetId) == null) throw AiFailure("VERSION_REQUIRED")
        val (asset, source) = checkedFile(assetId)
        val directory = File(context.cacheDir, "ai-export")
        if (!directory.isDirectory && !directory.mkdirs()) throw AiFailure("SAVE_FAILED")
        val staging = File(directory, UUID.randomUUID().toString() + "." + source.extension)
        try {
            source.inputStream().use { input -> FileOutputStream(staging).use { output -> input.copyTo(output); output.flush(); output.fd.sync() } }
            val name = files.resolveUniqueDestinationFileName(asset.displayName)
            // The existing publisher may move its input. Give it a disposable copy, never the work file.
            files.publishToGallery(staging, asset.mimeType, name)?.absolutePath ?: throw AiFailure("EXPORT_FAILED")
        } finally { staging.delete() }
    }
    private suspend fun checkedFile(id: String): Pair<MediaAssetRecord, File> {
        val asset = database.assetLibraryDao().findAsset(id) ?: throw AiFailure("ASSET_MISSING")
        val record = database.assetLibraryDao().findFiles(id).firstOrNull { it.role == "ORIGINAL" } ?: throw AiFailure("ASSET_MISSING")
        val file = File(record.filePath)
        if (!file.isFile || file.length() != record.byteSize) throw AiFailure("ASSET_MISSING")
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val buffer = ByteArray(65536); while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) } }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (record.contentHash.isNotEmpty() && hash != record.contentHash) throw AiFailure("INPUT_CHANGED")
        return asset to file
    }
}
