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

@Database(
    entities = [
        ImportedFile::class,
        TransferTaskRecord::class,
        BrowsedCameraFileRecord::class,
        SonyFirmwareProfile::class,
        ConnectionLog::class,
        OtherBrandTroubleshootProfile::class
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

    companion object {
        const val VERSION = 10
    }
}
