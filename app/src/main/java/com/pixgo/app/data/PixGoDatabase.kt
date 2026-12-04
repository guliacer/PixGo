package com.pixgo.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "imported_files", indices = [Index(value = ["filePath"])])
data class ImportedFile(
    @PrimaryKey val filePath: String,
    val fileName: String,
    val fileSize: Long,
    val fileHash: String,
    val contentHash: String = "",
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "transfer_tasks")
data class TransferTaskRecord(
    @PrimaryKey val taskId: String,
    val taskLabel: String = "",
    val filePaths: List<String> = emptyList(),
    val destinationPaths: List<String> = emptyList(),
    val fileSizes: List<Long> = emptyList(),
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = "",
    val totalFiles: Int,
    val completedFiles: Int = 0,
    val totalBytes: Long,
    val transferredBytes: Long = 0,
    val currentFile: String = "",
    val lastError: String? = null,
    val status: String = "pending",
    val recoverable: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "browsed_camera_files",
    primaryKeys = ["sourceKey", "filePath"]
)
data class BrowsedCameraFileRecord(
    val sourceKey: String,
    val connectionType: String,
    val cameraId: String,
    val fileName: String,
    val filePath: String,
    val fileSize: Long,
    val fileType: String,
    val modifiedTime: Long,
    val thumbnailUri: String?,
    val directory: String,
    val isDirectory: Boolean,
    val cachedAt: Long = System.currentTimeMillis()
)

@Dao
interface ImportedFileDao {
    @Query("SELECT * FROM imported_files")
    suspend fun getAll(): List<ImportedFile>

    @Query("SELECT * FROM imported_files WHERE filePath IN (:paths)")
    suspend fun findByPaths(paths: List<String>): List<ImportedFile>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(files: List<ImportedFile>)
}

@Dao
interface TransferTaskDao {
    @Query("SELECT * FROM transfer_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun findById(taskId: String): TransferTaskRecord?

    @Query("SELECT * FROM transfer_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TransferTaskRecord>>

    @Query("SELECT * FROM transfer_tasks ORDER BY createdAt DESC")
    suspend fun getAll(): List<TransferTaskRecord>

    @Query("SELECT * FROM transfer_tasks WHERE recoverable = 1 AND status IN ('pending', 'in_progress', 'paused') ORDER BY createdAt ASC")
    suspend fun getRecoverableTasks(): List<TransferTaskRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TransferTaskRecord)

    @Query("UPDATE transfer_tasks SET transferredBytes = :bytes, updatedAt = :updatedAt WHERE taskId = :taskId")
    suspend fun updateTransferredBytes(taskId: String, bytes: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE transfer_tasks SET status = :status, updatedAt = :updatedAt WHERE taskId = :taskId")
    suspend fun updateStatus(taskId: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE transfer_tasks SET destinationPaths = :destinationPaths, updatedAt = :updatedAt WHERE taskId = :taskId")
    suspend fun updateDestinationPaths(
        taskId: String,
        destinationPaths: List<String>,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE transfer_tasks SET completedFiles = :completedFiles, transferredBytes = :transferredBytes, currentFile = :currentFile, status = :status, lastError = :lastError, updatedAt = :updatedAt WHERE taskId = :taskId"
    )
    suspend fun updateSnapshot(
        taskId: String,
        completedFiles: Int,
        transferredBytes: Long,
        currentFile: String,
        status: String,
        lastError: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM transfer_tasks")
    suspend fun deleteAll(): Int
}

@Dao
interface BrowsedCameraFileDao {
    @Query("SELECT * FROM browsed_camera_files WHERE sourceKey = :sourceKey ORDER BY modifiedTime DESC")
    suspend fun getBySource(sourceKey: String): List<BrowsedCameraFileRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(files: List<BrowsedCameraFileRecord>)

    @Query("DELETE FROM browsed_camera_files WHERE sourceKey = :sourceKey")
    suspend fun deleteBySource(sourceKey: String)

    @Transaction
    suspend fun replaceSource(sourceKey: String, files: List<BrowsedCameraFileRecord>) {
        deleteBySource(sourceKey)
        if (files.isNotEmpty()) {
            insertAll(files)
        }
    }
}


@Entity(tableName = "gallery_upload_tasks", indices = [Index(value = ["status", "createdAt"])])
data class GalleryUploadTaskRecord(
    @PrimaryKey val localImportId: String,
    val accountSubjectHash: String?,
    val projectId: String?,
    val projectName: String?,
    val albumId: String?,
    val albumName: String?,
    val sessionId: String?,
    val localPath: String,
    val originalFilename: String,
    val fileSize: Long,
    val uploadedBytes: Long,
    val sha256: String,
    val mimeType: String,
    val uploadId: String? = null,
    val remotePhotoId: String? = null,
    val status: String = "WAITING",
    val retryCount: Int = 0,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface GalleryUploadTaskDao {
    @Query("SELECT * FROM gallery_upload_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GalleryUploadTaskRecord>>

    @Query("SELECT * FROM gallery_upload_tasks WHERE localImportId = :id LIMIT 1")
    suspend fun findById(id: String): GalleryUploadTaskRecord?

    @Query("SELECT * FROM gallery_upload_tasks WHERE status IN ('WAITING','RETRYING') ORDER BY createdAt ASC")
    suspend fun getPending(): List<GalleryUploadTaskRecord>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(record: GalleryUploadTaskRecord): Long

    @Query("UPDATE gallery_upload_tasks SET accountSubjectHash=:accountSubjectHash, projectId=:projectId, projectName=:projectName, albumId=:albumId, albumName=:albumName, updatedAt=:updatedAt WHERE localImportId=:id AND uploadId IS NULL AND status IN ('WAITING','FAILED','RETRYING')")
    suspend fun assignTarget(id: String, accountSubjectHash: String, projectId: String, projectName: String, albumId: String, albumName: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET sessionId=:sessionId, uploadId=:uploadId, status=:status, retryCount=:retryCount, errorCode=:errorCode, errorMessage=:errorMessage, updatedAt=:updatedAt WHERE localImportId=:id")
    suspend fun updateProgress(id: String, sessionId: String?, uploadId: String?, status: String, retryCount: Int, errorCode: String?, errorMessage: String?, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET fileSize=:fileSize, sha256=:sha256, mimeType=:mimeType, updatedAt=:updatedAt WHERE localImportId=:id")
    suspend fun updatePreparedFile(id: String, fileSize: Long, sha256: String, mimeType: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET uploadedBytes=:uploadedBytes, updatedAt=:updatedAt WHERE localImportId=:id")
    suspend fun updateUploadedBytes(id: String, uploadedBytes: Long, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET remotePhotoId=:photoId, uploadId=:uploadId, status='COMPLETED', errorCode=NULL, errorMessage=NULL, updatedAt=:updatedAt WHERE localImportId=:id")
    suspend fun markCompleted(id: String, photoId: String, uploadId: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET status=:status, errorCode=:errorCode, errorMessage=:errorMessage, retryCount=:retryCount, updatedAt=:updatedAt WHERE localImportId=:id")
    suspend fun setState(id: String, status: String, errorCode: String?, errorMessage: String?, retryCount: Int, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET status='RETRYING', updatedAt=:updatedAt WHERE status IN ('PREPARING','UPLOADING','VERIFYING')")
    suspend fun recoverInterrupted(updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET status='PAUSED', updatedAt=:updatedAt WHERE localImportId=:id AND status NOT IN ('COMPLETED','CANCELLED')")
    suspend fun pause(id: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE gallery_upload_tasks SET status='PAUSED', updatedAt=:updatedAt WHERE status NOT IN ('COMPLETED','CANCELLED')")
    suspend fun pauseAllNonTerminal(updatedAt: Long = System.currentTimeMillis()): Int
}
@Database(
    entities = [
        ImportedFile::class,
        TransferTaskRecord::class,
        BrowsedCameraFileRecord::class,
        SonyFirmwareProfile::class,
        ConnectionLog::class,
        OtherBrandTroubleshootProfile::class,
        GalleryUploadTaskRecord::class,
        PhotographyProjectRecord::class,
        MediaAssetRecord::class,
        MediaAssetFileRecord::class,
        AssetProjectRefRecord::class,
        AssetRelationRecord::class,
        AiJobRecord::class
    ],
    version = PixGoDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(PixGoTypeConverters::class)
abstract class PixGoDatabase : RoomDatabase() {
    abstract fun importedFileDao(): ImportedFileDao
    abstract fun transferTaskDao(): TransferTaskDao
    abstract fun browsedCameraFileDao(): BrowsedCameraFileDao
    abstract fun sonyFirmwareProfileDao(): SonyFirmwareProfileDao
    abstract fun connectionLogDao(): ConnectionLogDao
    abstract fun otherBrandTroubleshootProfileDao(): OtherBrandTroubleshootProfileDao
    abstract fun galleryUploadTaskDao(): GalleryUploadTaskDao
    abstract fun assetLibraryDao(): AssetLibraryDao
    abstract fun aiJobDao(): AiJobDao

    companion object {
        const val VERSION = 14
    }
}
