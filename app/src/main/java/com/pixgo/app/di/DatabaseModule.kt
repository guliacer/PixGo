package com.pixgo.app.di

import android.content.Context
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pixgo.app.data.ConnectionLogDao
import com.pixgo.app.data.BrowsedCameraFileDao
import com.pixgo.app.data.PixGoDatabase
import com.pixgo.app.data.ImportedFileDao
import com.pixgo.app.data.OtherBrandTroubleshootProfileDao
import com.pixgo.app.data.SonyFirmwareProfileDao
import com.pixgo.app.data.TransferTaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val migration5To6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `browsed_camera_files` (
                    `sourceKey` TEXT NOT NULL,
                    `connectionType` TEXT NOT NULL,
                    `cameraId` TEXT NOT NULL,
                    `fileName` TEXT NOT NULL,
                    `filePath` TEXT NOT NULL,
                    `fileSize` INTEGER NOT NULL,
                    `fileType` TEXT NOT NULL,
                    `modifiedTime` INTEGER NOT NULL,
                    `thumbnailUri` TEXT,
                    `directory` TEXT NOT NULL,
                    `isDirectory` INTEGER NOT NULL,
                    `cachedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`sourceKey`, `filePath`)
                )
                """.trimIndent()
            )
        }
    }

    private val migration6To7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE `transfer_tasks`
                ADD COLUMN `sourceCameraAddress` TEXT NOT NULL DEFAULT ''
                """.trimIndent()
            )
        }
    }

    private val migration7To8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `transfer_chunks`")
        }
    }

    private val migration8To9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `imported_files` ADD COLUMN `contentHash` TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_files_filePath` ON `imported_files` (`filePath`)")
        }
    }

    private val migration9To10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            migrateImportedFilesToVersion10(db)
            migrateTransferTasksToVersion10(db)
            createVersion10SupportTables(db)
        }
    }

    private fun migrateImportedFilesToVersion10(db: SupportSQLiteDatabase) {
        if (!tableExists(db, "imported_files")) {
            db.execSQL(CREATE_IMPORTED_FILES_SQL)
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_files_filePath` ON `imported_files` (`filePath`)")
            return
        }

        val columns = tableColumns(db, "imported_files")
        db.execSQL(CREATE_IMPORTED_FILES_SQL.replace("`imported_files`", "`imported_files_migration_10`"))
        db.execSQL(
            """
            INSERT INTO `imported_files_migration_10`
            (`filePath`, `fileName`, `fileSize`, `fileHash`, `contentHash`, `importedAt`)
            SELECT
                ${columnOr(columns, "filePath", "''")},
                ${columnOr(columns, "fileName", "''")},
                ${columnOr(columns, "fileSize", "0")},
                ${columnOr(columns, "fileHash", "''")},
                ${columnOr(columns, "contentHash", "''")},
                ${columnOr(columns, "importedAt", "0")}
            FROM `imported_files`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `imported_files`")
        db.execSQL("ALTER TABLE `imported_files_migration_10` RENAME TO `imported_files`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_files_filePath` ON `imported_files` (`filePath`)")
    }

    private fun migrateTransferTasksToVersion10(db: SupportSQLiteDatabase) {
        if (!tableExists(db, "transfer_tasks")) {
            db.execSQL(CREATE_TRANSFER_TASKS_SQL)
            return
        }

        val columns = tableColumns(db, "transfer_tasks")
        db.execSQL(CREATE_TRANSFER_TASKS_SQL.replace("`transfer_tasks`", "`transfer_tasks_migration_10`"))
        db.execSQL(
            """
            INSERT INTO `transfer_tasks_migration_10`
            (
                `taskId`,
                `taskLabel`,
                `filePaths`,
                `destinationPaths`,
                `fileSizes`,
                `sourceConnectionType`,
                `sourceCameraAddress`,
                `totalFiles`,
                `completedFiles`,
                `totalBytes`,
                `transferredBytes`,
                `currentFile`,
                `lastError`,
                `status`,
                `recoverable`,
                `createdAt`,
                `updatedAt`
            )
            SELECT
                ${columnOr(columns, "taskId", "''")},
                ${columnOr(columns, "taskLabel", "''")},
                ${columnOr(columns, "filePaths", "''")},
                ${columnOr(columns, "destinationPaths", "''")},
                ${columnOr(columns, "fileSizes", "''")},
                ${columnOr(columns, "sourceConnectionType", "''")},
                ${columnOr(columns, "sourceCameraAddress", "''")},
                ${columnOr(columns, "totalFiles", "0")},
                ${columnOr(columns, "completedFiles", "0")},
                ${columnOr(columns, "totalBytes", "0")},
                ${columnOr(columns, "transferredBytes", "0")},
                ${columnOr(columns, "currentFile", "''")},
                ${columnOr(columns, "lastError", "NULL")},
                ${columnOr(columns, "status", "'pending'")},
                ${columnOr(columns, "recoverable", "1")},
                ${columnOr(columns, "createdAt", "0")},
                ${columnOr(columns, "updatedAt", "0")}
            FROM `transfer_tasks`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `transfer_tasks`")
        db.execSQL("ALTER TABLE `transfer_tasks_migration_10` RENAME TO `transfer_tasks`")
    }

    private fun createVersion10SupportTables(db: SupportSQLiteDatabase) {
        db.execSQL(CREATE_BROWSED_CAMERA_FILES_SQL)
        db.execSQL(CREATE_SONY_FIRMWARE_PROFILES_SQL)
        db.execSQL(CREATE_CONNECTION_LOGS_SQL)
        db.execSQL(CREATE_OTHER_BRAND_TROUBLESHOOT_PROFILES_SQL)
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(tableName)
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    private fun tableColumns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
        require(tableName.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) { "Invalid table name: $tableName" }
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            val columns = mutableSetOf<String>()
            while (cursor.moveToNext()) {
                columns += cursor.getString(nameIndex)
            }
            return columns
        }
    }

    private fun columnOr(columns: Set<String>, columnName: String, fallbackSql: String): String {
        return if (columnName in columns) "`$columnName`" else fallbackSql
    }

    private const val CREATE_IMPORTED_FILES_SQL = """
        CREATE TABLE IF NOT EXISTS `imported_files` (
            `filePath` TEXT NOT NULL,
            `fileName` TEXT NOT NULL,
            `fileSize` INTEGER NOT NULL,
            `fileHash` TEXT NOT NULL,
            `contentHash` TEXT NOT NULL,
            `importedAt` INTEGER NOT NULL,
            PRIMARY KEY(`filePath`)
        )
    """

    private const val CREATE_TRANSFER_TASKS_SQL = """
        CREATE TABLE IF NOT EXISTS `transfer_tasks` (
            `taskId` TEXT NOT NULL,
            `taskLabel` TEXT NOT NULL,
            `filePaths` TEXT NOT NULL,
            `destinationPaths` TEXT NOT NULL,
            `fileSizes` TEXT NOT NULL,
            `sourceConnectionType` TEXT NOT NULL,
            `sourceCameraAddress` TEXT NOT NULL,
            `totalFiles` INTEGER NOT NULL,
            `completedFiles` INTEGER NOT NULL,
            `totalBytes` INTEGER NOT NULL,
            `transferredBytes` INTEGER NOT NULL,
            `currentFile` TEXT NOT NULL,
            `lastError` TEXT,
            `status` TEXT NOT NULL,
            `recoverable` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            PRIMARY KEY(`taskId`)
        )
    """

    private const val CREATE_BROWSED_CAMERA_FILES_SQL = """
        CREATE TABLE IF NOT EXISTS `browsed_camera_files` (
            `sourceKey` TEXT NOT NULL,
            `connectionType` TEXT NOT NULL,
            `cameraId` TEXT NOT NULL,
            `fileName` TEXT NOT NULL,
            `filePath` TEXT NOT NULL,
            `fileSize` INTEGER NOT NULL,
            `fileType` TEXT NOT NULL,
            `modifiedTime` INTEGER NOT NULL,
            `thumbnailUri` TEXT,
            `directory` TEXT NOT NULL,
            `isDirectory` INTEGER NOT NULL,
            `cachedAt` INTEGER NOT NULL,
            PRIMARY KEY(`sourceKey`, `filePath`)
        )
    """

    private const val CREATE_SONY_FIRMWARE_PROFILES_SQL = """
        CREATE TABLE IF NOT EXISTS `sony_firmware_profiles` (
            `model` TEXT NOT NULL,
            `minFirmware` TEXT NOT NULL,
            `recommendedFirmware` TEXT NOT NULL,
            `supportedProtocols` TEXT NOT NULL,
            `supportedParameters` TEXT NOT NULL,
            `knownIssues` TEXT,
            PRIMARY KEY(`model`)
        )
    """

    private const val CREATE_CONNECTION_LOGS_SQL = """
        CREATE TABLE IF NOT EXISTS `connection_logs` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `stage` TEXT NOT NULL,
            `level` TEXT NOT NULL,
            `cameraName` TEXT NOT NULL,
            `brand` TEXT NOT NULL,
            `connectionType` TEXT NOT NULL,
            `vendorId` INTEGER,
            `firmwareVersion` TEXT,
            `input` TEXT,
            `output` TEXT,
            `durationMs` INTEGER,
            `result` TEXT,
            `message` TEXT NOT NULL
        )
    """

    private const val CREATE_OTHER_BRAND_TROUBLESHOOT_PROFILES_SQL = """
        CREATE TABLE IF NOT EXISTS `other_brand_troubleshoot_profiles` (
            `brand` TEXT NOT NULL,
            `vendorId` INTEGER,
            `recommendedMode` TEXT NOT NULL,
            `commonIssues` TEXT NOT NULL,
            `fixSteps` TEXT NOT NULL,
            PRIMARY KEY(`brand`)
        )
    """

    fun allMigrations(): Array<Migration> = arrayOf(
        migration5To6,
        migration6To7,
        migration7To8,
        migration8To9,
        migration9To10
    )

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PixGoDatabase {
        return Room.databaseBuilder(
            context,
            PixGoDatabase::class.java,
            "pixgo.db"
        )


            .addMigrations(*allMigrations())
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideImportedFileDao(database: PixGoDatabase): ImportedFileDao {
        return database.importedFileDao()
    }

    @Provides
    fun provideTransferTaskDao(database: PixGoDatabase): TransferTaskDao {
        return database.transferTaskDao()
    }

    @Provides
    fun provideBrowsedCameraFileDao(database: PixGoDatabase): BrowsedCameraFileDao {
        return database.browsedCameraFileDao()
    }

    @Provides
    fun provideSonyFirmwareProfileDao(database: PixGoDatabase): SonyFirmwareProfileDao {
        return database.sonyFirmwareProfileDao()
    }

    @Provides
    fun provideConnectionLogDao(database: PixGoDatabase): ConnectionLogDao {
        return database.connectionLogDao()
    }

    @Provides
    fun provideOtherBrandTroubleshootProfileDao(database: PixGoDatabase): OtherBrandTroubleshootProfileDao {
        return database.otherBrandTroubleshootProfileDao()
    }
}
