package com.pixgo.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "ai_jobs", indices = [Index(value = ["sourceAssetId", "createdAt"]), Index(value = ["status"])])
data class AiJobRecord(
    @PrimaryKey val jobId: String,
    val kind: String,
    val sourceAssetId: String,
    val referenceIdsJson: String,
    val referenceScopes: String,
    val serviceId: String,
    val serviceRevision: Long,
    val serviceName: String,
    val modelId: String,
    val parentJobId: String = "",
    val instruction: String = "",
    val analysisText: String = "",
    val prompt: String = "",
    val status: String = "PENDING",
    val outputAssetId: String = "",
    val errorCode: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val inputHashesJson: String = "{}",
    @ColumnInfo(defaultValue = "'{}'") val parametersJson: String = "{}",
    @ColumnInfo(defaultValue = "'OPENAI_COMPATIBLE'") val providerType: String = "OPENAI_COMPATIBLE",
    @ColumnInfo(defaultValue = "''") val parentAssetId: String = "",
    @ColumnInfo(defaultValue = "0") val isFinal: Boolean = false,
    @ColumnInfo(defaultValue = "''") val versionRootId: String = ""
)

@Dao
interface AiJobDao {
    @Query("SELECT * FROM ai_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<AiJobRecord>>

    @Query("SELECT * FROM ai_jobs WHERE jobId = :id")
    suspend fun find(id: String): AiJobRecord?

    @Query("SELECT * FROM ai_jobs WHERE status = 'PENDING'")
    suspend fun pending(): List<AiJobRecord>

    @Query("SELECT * FROM ai_jobs WHERE status = 'RUNNING'")
    suspend fun running(): List<AiJobRecord>

    @Query("SELECT * FROM ai_jobs WHERE outputAssetId = :assetId AND status = 'SUCCEEDED' LIMIT 1")
    suspend fun findByOutput(assetId: String): AiJobRecord?

    @Query("SELECT * FROM ai_jobs WHERE jobId = :id")
    fun observe(id: String): Flow<AiJobRecord?>

    @Query("SELECT * FROM ai_jobs WHERE outputAssetId != '' AND status = 'SUCCEEDED' ORDER BY createdAt DESC")
    fun observeWorks(): Flow<List<AiJobRecord>>

    @Query("UPDATE ai_jobs SET isFinal = :selected WHERE jobId = :id AND status = 'SUCCEEDED' AND outputAssetId != ''")
    suspend fun markFinal(id: String, selected: Boolean)

    @Query("SELECT * FROM ai_jobs WHERE versionRootId = :source AND outputAssetId != '' AND status = 'SUCCEEDED' ORDER BY createdAt ASC")
    suspend fun versions(source: String): List<AiJobRecord>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(job: AiJobRecord)

    @Query("UPDATE ai_jobs SET status = 'RUNNING', updatedAt = :now WHERE jobId = :id AND status = 'PENDING'")
    suspend fun claim(id: String, now: Long): Int

    @Query("UPDATE ai_jobs SET status = 'RUNNING', errorCode = '', updatedAt = :now WHERE jobId = :id AND status = 'FAILED' AND errorCode = 'SAVE_FAILED'")
    suspend fun claimLocalRecovery(id: String, now: Long): Int

    @Query("UPDATE ai_jobs SET status = :status, errorCode = :error, updatedAt = :now WHERE jobId = :id AND status IN ('PENDING', 'RUNNING')")
    suspend fun finishFailure(id: String, status: String, error: String, now: Long)

    @Query("UPDATE ai_jobs SET status = 'SUCCEEDED', analysisText = :analysis, prompt = :prompt, outputAssetId = :output, updatedAt = :now WHERE jobId = :id AND status = 'RUNNING'")
    suspend fun finishSuccess(id: String, analysis: String, prompt: String, output: String, now: Long)
}
