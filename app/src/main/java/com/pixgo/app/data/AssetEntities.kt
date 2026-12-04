package com.pixgo.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "photography_projects",
    indices = [Index(value = ["name"], unique = true)]
)
data class PhotographyProjectRecord(
    @PrimaryKey val projectId: String,
    val name: String,
    val description: String = "",
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_assets",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["mediaType", "importedAt"]),
        Index(value = ["isFavorite", "importedAt"])
    ]
)
data class MediaAssetRecord(
    @PrimaryKey val assetId: String,
    val displayName: String,
    val mediaType: String,
    val mimeType: String,
    val byteSize: Long,
    val width: Int = 0,
    val height: Int = 0,
    val captureTime: Long? = null,
    val importedAt: Long = System.currentTimeMillis(),
    val sourceType: String = "LOCAL",
    val sourceReference: String? = null,
    val contentHash: String = "",
    val isFavorite: Boolean = false,
    val processingState: String = "UNPROCESSED",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_asset_files",
    indices = [
        Index(value = ["assetId"]),
        Index(value = ["filePath"], unique = true),
        Index(value = ["assetId", "filePath", "role"], unique = true)
    ]
)
data class MediaAssetFileRecord(
    @PrimaryKey(autoGenerate = true) val fileId: Long = 0,
    val assetId: String,
    val filePath: String,
    val role: String = "ORIGINAL",
    val mimeType: String,
    val byteSize: Long,
    val width: Int = 0,
    val height: Int = 0,
    val contentHash: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "asset_project_refs",
    primaryKeys = ["assetId", "projectId"],
    indices = [Index(value = ["projectId", "assetId"])]
)
data class AssetProjectRefRecord(
    val assetId: String,
    val projectId: String,
    val isPrimary: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "asset_relations",
    primaryKeys = ["parentAssetId", "childAssetId", "relationType"],
    indices = [Index(value = ["childAssetId"])]
)
data class AssetRelationRecord(
    val parentAssetId: String,
    val childAssetId: String,
    val relationType: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AssetLibraryDao {
    @Query("SELECT * FROM media_assets ORDER BY importedAt DESC")
    fun observeAssets(): Flow<List<MediaAssetRecord>>

    @Query("SELECT * FROM media_asset_files ORDER BY createdAt ASC")
    fun observeFiles(): Flow<List<MediaAssetFileRecord>>

    @Query("SELECT * FROM photography_projects WHERE archived = 0 ORDER BY updatedAt DESC, name ASC")
    fun observeProjects(): Flow<List<PhotographyProjectRecord>>

    @Query("SELECT * FROM asset_project_refs")
    fun observeProjectRefs(): Flow<List<AssetProjectRefRecord>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAsset(asset: MediaAssetRecord): Long

    @Query(
        """
        UPDATE media_assets SET
            displayName = :displayName,
            mediaType = :mediaType,
            mimeType = :mimeType,
            byteSize = :byteSize,
            width = :width,
            height = :height,
            captureTime = :captureTime,
            sourceType = :sourceType,
            sourceReference = :sourceReference,
            contentHash = :contentHash,
            updatedAt = :updatedAt
        WHERE assetId = :assetId
        """
    )
    suspend fun updateAssetMetadata(
        assetId: String,
        displayName: String,
        mediaType: String,
        mimeType: String,
        byteSize: Long,
        width: Int,
        height: Int,
        captureTime: Long?,
        sourceType: String,
        sourceReference: String?,
        contentHash: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFile(file: MediaAssetFileRecord): Long

    @Update
    suspend fun updateFile(file: MediaAssetFileRecord)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProjectRef(ref: AssetProjectRefRecord): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRelation(relation: AssetRelationRecord): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProject(project: PhotographyProjectRecord): Long

    @Query("SELECT * FROM photography_projects WHERE name = :name LIMIT 1")
    suspend fun findProjectByName(name: String): PhotographyProjectRecord?

    @Query("UPDATE media_assets SET isFavorite = :favorite, updatedAt = :updatedAt WHERE assetId = :assetId")
    suspend fun setFavorite(assetId: String, favorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM asset_project_refs WHERE assetId = :assetId")
    suspend fun clearProjectRefs(assetId: String)

    @Query("SELECT * FROM media_assets WHERE assetId = :assetId LIMIT 1")
    suspend fun findAsset(assetId: String): MediaAssetRecord?

    @Query("SELECT * FROM media_asset_files WHERE assetId = :assetId ORDER BY fileId ASC")
    suspend fun findFiles(assetId: String): List<MediaAssetFileRecord>

    @Query("SELECT * FROM media_asset_files WHERE filePath = :filePath LIMIT 1")
    suspend fun findFileByPath(filePath: String): MediaAssetFileRecord?

    @Transaction
    suspend fun registerAsset(
        asset: MediaAssetRecord,
        file: MediaAssetFileRecord,
        projectId: String?
    ) {
        insertAsset(asset)
        updateAssetMetadata(
            assetId = asset.assetId,
            displayName = asset.displayName,
            mediaType = asset.mediaType,
            mimeType = asset.mimeType,
            byteSize = asset.byteSize,
            width = asset.width,
            height = asset.height,
            captureTime = asset.captureTime,
            sourceType = asset.sourceType,
            sourceReference = asset.sourceReference,
            contentHash = asset.contentHash
        )
        val existingFile = findFileByPath(file.filePath)
        if (existingFile == null) {
            insertFile(file)
        } else {
            updateFile(file.copy(fileId = existingFile.fileId, createdAt = existingFile.createdAt))
        }
        if (!projectId.isNullOrBlank()) {
            insertProjectRef(AssetProjectRefRecord(assetId = asset.assetId, projectId = projectId))
        }
    }

    @Transaction
    suspend fun replaceProject(assetId: String, projectId: String?) {
        clearProjectRefs(assetId)
        if (!projectId.isNullOrBlank()) {
            insertProjectRef(AssetProjectRefRecord(assetId = assetId, projectId = projectId))
        }
    }
}
