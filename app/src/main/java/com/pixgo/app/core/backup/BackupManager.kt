package com.pixgo.app.core.backup

import android.content.Context
import android.net.Uri
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.security.KeyStoreManager
import com.pixgo.app.data.PixGoDatabase
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class BackupResult {
    data class Success(val uri: Uri) : BackupResult()
    data class Failed(val reason: String) : BackupResult()
    data class IncompatibleVersion(val currentVersion: Int, val backupVersion: Int) : BackupResult()
}

data class BackupValidation(
    val isValid: Boolean,
    val version: Int,
    val createdAt: Long,
    val fileSize: Long,
    val errorMessage: String? = null
)

@Singleton
class BackupManager @Inject constructor(
    private val database: PixGoDatabase,
    private val context: Context,
    private val keyStoreManager: KeyStoreManager,
    private val appLogger: AppLogger,
    private val settingsRepository: SettingsRepository
) {
    companion object {
        private const val BACKUP_FILE_PREFIX = "pixgo_backup"
        private const val BACKUP_FILE_EXTENSION = ".gpbackup"
        private const val DATABASE_VERSION_KEY = "DB_VERSION"
        private const val CREATED_AT_KEY = "CREATED_AT"
        private const val MAX_BACKUP_SIZE = 100 * 1024 * 1024L
    }

    /** 防止 export/import 出现并发两次 close 同一 db 的崩溃；DB.close() 与 DAO Flow 不在本 mutex 范围。 */
    private val mutex = Mutex()

    private suspend fun language(): AppLanguage =
        AppLanguage.fromCode(settingsRepository.language.first())



    suspend fun exportBackup(): BackupResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
            appLogger.info("BackupManager", "Starting database backup export")


            if (!database.isOpen) {
                appLogger.error("BackupManager", "Database is not open")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_DB_NOT_OPEN))
            }


            database.close()


            val dbFile = context.getDatabasePath("pixgo.db")
            if (!dbFile.exists()) {
                appLogger.error("BackupManager", "Database file not found: ${dbFile.absolutePath}")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_DB_FILE_NOT_FOUND))
            }


            val fileSize = dbFile.length()
            if (fileSize > MAX_BACKUP_SIZE) {
                appLogger.warning("BackupManager", "Database file too large: $fileSize bytes")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_DB_FILE_TOO_LARGE))
            }


            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupFileName = "${BACKUP_FILE_PREFIX}_${timestamp}${BACKUP_FILE_EXTENSION}"


            val backupDir = File(context.getExternalFilesDir(null), "backups")
            if (!backupDir.exists()) {
                backupDir.mkdirs()
            }

            val backupFile = File(backupDir, backupFileName)


            val dbData = FileInputStream(dbFile).use { it.readBytes() }


            val encryptedData = keyStoreManager.encryptData(dbData, KeyStoreManager.ALIAS_ENCRYPTION_KEY)
            if (encryptedData == null) {
                appLogger.error("BackupManager", "Failed to encrypt backup data")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_ENCRYPTION_FAILED))
            }


            FileOutputStream(backupFile).use { output ->

                output.write("GPBK".toByteArray())


                output.write(intToBytes(PixGoDatabase.VERSION))


                output.write(longToBytes(System.currentTimeMillis()))


                output.write(intToBytes(encryptedData.iv.size))
                output.write(encryptedData.iv)


                output.write(intToBytes(encryptedData.tag.size))
                output.write(encryptedData.tag)


                output.write(intToBytes(encryptedData.ciphertext.size))
                output.write(encryptedData.ciphertext)
            }




            val backupUri = Uri.fromFile(backupFile)
            appLogger.info("BackupManager", "Backup exported successfully: ${backupFile.absolutePath}")

            BackupResult.Success(backupUri)
        } catch (e: Exception) {
            appLogger.error("BackupManager", "Backup export failed: ${e.message}")
            BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_FAILED_RETRY))
        }
        }
    }



    suspend fun importBackup(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                appLogger.info("BackupManager", "Starting database backup import from: $uri")


                val validation = validateBackup(uri)
                if (!validation.isValid) {
                    appLogger.error("BackupManager", "Backup validation failed: ${validation.errorMessage}")
                    return@withLock BackupResult.Failed(validation.errorMessage ?: AppStrings.resolve(language(), AppStringKey.BACKUP_FILE_INVALID))
                }


                val currentVersion = PixGoDatabase.VERSION
                // 数据库迁移单向：只接受与当前版本严格相等的备份，避免旧 schema 覆盖 v10 db
                if (validation.version != currentVersion) {
                    appLogger.error("BackupManager", "Backup version ${validation.version} != current $currentVersion")
                    return@withLock BackupResult.IncompatibleVersion(currentVersion, validation.version)
                }

                // 大小防御：拒绝超过 export 端 MAX_BACKUP_SIZE 的备份，避免 readBytes OOM
                if (validation.fileSize > MAX_BACKUP_SIZE) {
                    appLogger.error("BackupManager", "Backup file too large: ${validation.fileSize} bytes")
                    return@withLock BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_FILE_TOO_LARGE))
                }


            val backupData = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes()
            } ?: run {
                appLogger.error("BackupManager", "Failed to read backup file")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_FILE_READ_ERROR))
            }


            var offset = 0


            offset += 4


            val version = bytesToInt(backupData.copyOfRange(offset, offset + 4))
            offset += 4


            val createdAt = bytesToLong(backupData.copyOfRange(offset, offset + 8))
            offset += 8


            val ivLength = bytesToInt(backupData.copyOfRange(offset, offset + 4))
            offset += 4
            val iv = backupData.copyOfRange(offset, offset + ivLength)
            offset += ivLength


            val tagLength = bytesToInt(backupData.copyOfRange(offset, offset + 4))
            offset += 4
            val tag = backupData.copyOfRange(offset, offset + tagLength)
            offset += tagLength


            val ciphertextLength = bytesToInt(backupData.copyOfRange(offset, offset + 4))
            offset += 4
            val ciphertext = backupData.copyOfRange(offset, offset + ciphertextLength)


            val encryptedData = com.pixgo.app.core.security.EncryptedData(ciphertext, iv, tag)
            val decryptedData = keyStoreManager.decryptData(encryptedData, KeyStoreManager.ALIAS_ENCRYPTION_KEY)
            if (decryptedData == null) {
                appLogger.error("BackupManager", "Failed to decrypt backup data")
                return@withContext BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_DECRYPTION_FAILED))
            }


            database.close()


            val dbFile = context.getDatabasePath("pixgo.db")
            val tempBackup = File(dbFile.parent, "pixgo.db.temp_backup")
            if (dbFile.exists()) {
                dbFile.copyTo(tempBackup, overwrite = true)
            }


            try {
                FileOutputStream(dbFile).use { output ->
                    output.write(decryptedData)
                }



                val restoredDb = context.getDatabasePath("pixgo.db")
                if (!restoredDb.exists() || restoredDb.length() == 0L) {
                    throw Exception(AppStrings.resolve(language(), AppStringKey.BACKUP_RESTORED_DB_INVALID))
                }


                tempBackup.delete()

                appLogger.info("BackupManager", "Backup imported successfully")
                BackupResult.Success(uri)
            } catch (e: Exception) {

                appLogger.error("BackupManager", "Restore failed, rolling back: ${e.message}")
                if (tempBackup.exists()) {
                    tempBackup.copyTo(dbFile, overwrite = true)
                    tempBackup.delete()
                }
                BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_RESTORE_FAILED_ROLLBACK))
            }
        } catch (e: Exception) {
            appLogger.error("BackupManager", "Backup import failed: ${e.message}")
            BackupResult.Failed(AppStrings.resolve(language(), AppStringKey.BACKUP_IMPORT_FAILED))
        }
        }
    }



    suspend fun validateBackup(uri: Uri): BackupValidation = withContext(Dispatchers.IO) {
        try {

            val headerData = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(1024)
                val bytesRead = input.read(buffer)
                buffer.copyOf(bytesRead)
            } ?: return@withContext BackupValidation(
                isValid = false,
                version = 0,
                createdAt = 0,
                fileSize = 0,
                errorMessage = AppStrings.resolve(language(), AppStringKey.BACKUP_FILE_READ_ERROR)
            )


            val magic = String(headerData.copyOfRange(0, 4))
            if (magic != "GPBK") {
                return@withContext BackupValidation(
                    isValid = false,
                    version = 0,
                    createdAt = 0,
                    fileSize = 0,
                    errorMessage = AppStrings.resolve(language(), AppStringKey.BACKUP_FILE_FORMAT_INVALID)
                )
            }


            val version = bytesToInt(headerData.copyOfRange(4, 8))


            val createdAt = bytesToLong(headerData.copyOfRange(8, 16))


            val fileSize = context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                fd.statSize
            } ?: 0L

            BackupValidation(
                isValid = true,
                version = version,
                createdAt = createdAt,
                fileSize = fileSize
            )
        } catch (e: Exception) {
            appLogger.error("BackupManager", "Backup validation failed: ${e.message}")
            BackupValidation(
                isValid = false,
                version = 0,
                createdAt = 0,
                fileSize = 0,
                errorMessage = AppStrings.resolve(language(), AppStringKey.BACKUP_VALIDATION_FAILED) + ": ${e.message}"
            )
        }
    }


    private fun intToBytes(value: Int): ByteArray {
        return byteArrayOf(
            (value shr 24).toByte(),
            (value shr 16).toByte(),
            (value shr 8).toByte(),
            value.toByte()
        )
    }


    private fun bytesToInt(bytes: ByteArray): Int {
        return ((bytes[0].toInt() and 0xFF) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
    }


    private fun longToBytes(value: Long): ByteArray {
        return byteArrayOf(
            (value shr 56).toByte(),
            (value shr 48).toByte(),
            (value shr 40).toByte(),
            (value shr 32).toByte(),
            (value shr 24).toByte(),
            (value shr 16).toByte(),
            (value shr 8).toByte(),
            value.toByte()
        )
    }


    private fun bytesToLong(bytes: ByteArray): Long {
        return ((bytes[0].toLong() and 0xFF) shl 56) or
                ((bytes[1].toLong() and 0xFF) shl 48) or
                ((bytes[2].toLong() and 0xFF) shl 40) or
                ((bytes[3].toLong() and 0xFF) shl 32) or
                ((bytes[4].toLong() and 0xFF) shl 24) or
                ((bytes[5].toLong() and 0xFF) shl 16) or
                ((bytes[6].toLong() and 0xFF) shl 8) or
                (bytes[7].toLong() and 0xFF)
    }
}
