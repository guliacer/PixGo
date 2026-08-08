package com.pixgo.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class PixGoTypeConverters {

    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(ListSerializer(String.serializer()), value)

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        // 兼容旧版本用 "|" 分隔存储的数据
        if (!value.startsWith("[")) {
            return value.split("|").filter { it.isNotBlank() }
        }
        return runCatching { json.decodeFromString(ListSerializer(String.serializer()), value) }
            .getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromLongList(value: List<Long>): String = json.encodeToString(ListSerializer(Long.serializer()), value)

    @TypeConverter
    fun toLongList(value: String): List<Long> {
        if (value.isBlank()) return emptyList()
        // 兼容旧版本用 "|" 分隔存储的数据
        if (!value.startsWith("[")) {
            return value.split("|").mapNotNull { it.toLongOrNull() }
        }
        return runCatching { json.decodeFromString(ListSerializer(Long.serializer()), value) }
            .getOrDefault(emptyList())
    }
}

@Entity(tableName = "sony_firmware_profiles")
data class SonyFirmwareProfile(
    @PrimaryKey val model: String,
    val minFirmware: String,
    val recommendedFirmware: String,
    val supportedProtocols: List<String>,
    val supportedParameters: List<String>,
    val knownIssues: String?
)

@Entity(tableName = "connection_logs")
data class ConnectionLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val stage: String,
    val level: String,
    val cameraName: String = "",
    val brand: String = "",
    val connectionType: String = "",
    val vendorId: Int? = null,
    val firmwareVersion: String? = null,
    val input: String? = null,
    val output: String? = null,
    val durationMs: Long? = null,
    val result: String? = null,
    val message: String
)

@Entity(tableName = "other_brand_troubleshoot_profiles")
data class OtherBrandTroubleshootProfile(
    @PrimaryKey val brand: String,
    val vendorId: Int? = null,
    val recommendedMode: String,
    val commonIssues: List<String>,
    val fixSteps: List<String>
)

@Dao
interface SonyFirmwareProfileDao {
    @Query("SELECT * FROM sony_firmware_profiles")
    suspend fun getAll(): List<SonyFirmwareProfile>

    @Query("SELECT * FROM sony_firmware_profiles WHERE model = :model LIMIT 1")
    suspend fun findByModel(model: String): SonyFirmwareProfile?

    @Query("SELECT COUNT(*) FROM sony_firmware_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<SonyFirmwareProfile>)
}

@Dao
interface ConnectionLogDao {
    @Query("SELECT * FROM connection_logs ORDER BY timestamp DESC")
    suspend fun getAll(): List<ConnectionLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ConnectionLog)

    @Query("DELETE FROM connection_logs")
    suspend fun deleteAll()

    @Query("SELECT * FROM connection_logs WHERE timestamp >= :cutoff ORDER BY timestamp DESC")
    suspend fun getRecent(cutoff: Long): List<ConnectionLog>
}

@Dao
interface OtherBrandTroubleshootProfileDao {
    @Query("SELECT * FROM other_brand_troubleshoot_profiles")
    suspend fun getAll(): List<OtherBrandTroubleshootProfile>

    @Query("SELECT * FROM other_brand_troubleshoot_profiles WHERE brand = :brand LIMIT 1")
    suspend fun findByBrand(brand: String): OtherBrandTroubleshootProfile?

    @Query("SELECT COUNT(*) FROM other_brand_troubleshoot_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<OtherBrandTroubleshootProfile>)
}
