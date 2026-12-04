package com.pixgo.app.di

import android.content.Context
import androidx.work.WorkManager
import com.pixgo.app.core.connection.BatteryOptimizationGuide
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.connection.ConnectionTroubleshooter
import com.pixgo.app.core.connection.usb.UsbMassStorageClient
import com.pixgo.app.core.connection.usb.UsbMtpClient
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.FileSaveHelper
import com.pixgo.app.core.file.RawPreviewLoader
import com.pixgo.app.core.file.StorageChecker
import com.pixgo.app.core.network.NetworkOptimizer
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.core.power.PowerSaveManager
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.logging.LogManager
import com.pixgo.app.core.security.EncryptionManager
import com.pixgo.app.core.security.KeyStoreManager
import com.pixgo.app.core.transfer.BandwidthLimiter
import com.pixgo.app.core.transfer.ResumeTransferManager
import com.pixgo.app.core.transfer.TransferManager
import com.pixgo.app.core.transfer.TransferQueue
import com.pixgo.app.core.transfer.incremental.IncrementalImportManager
import com.pixgo.app.data.ImportedFileDao
import com.pixgo.app.data.TransferTaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun providePowerSaveManager(@ApplicationContext context: Context): PowerSaveManager {
        return PowerSaveManager(context)
    }

    @Provides
    @Singleton
    fun provideEncryptionManager(
        keyStoreManager: KeyStoreManager,
        appLogger: AppLogger
    ): EncryptionManager {
        return EncryptionManager(keyStoreManager, appLogger)
    }

    @Provides
    @Singleton
    fun provideBandwidthLimiter(appLogger: AppLogger): BandwidthLimiter {
        return BandwidthLimiter(appLogger)
    }

    @Provides
    @Singleton
    fun provideTransferQueue(appLogger: AppLogger): TransferQueue {
        return TransferQueue(appLogger)
    }

    @Provides
    @Singleton
    fun provideNetworkOptimizer(
        @ApplicationContext context: Context,
        powerSaveManager: PowerSaveManager,
        appLogger: AppLogger
    ): NetworkOptimizer {
        return NetworkOptimizer(context, powerSaveManager, appLogger)
    }

    @Provides
    @Singleton
    fun provideConnectionManager(
        @ApplicationContext context: Context,
        usbMtpClient: UsbMtpClient,
        connectionTroubleshooter: ConnectionTroubleshooter,
        appLogger: AppLogger
    ): ConnectionManager {
        return ConnectionManager(
            context = context,
            usbMtpClient = usbMtpClient,
            connectionTroubleshooter = connectionTroubleshooter,
            appLogger = appLogger
        )
    }

    @Provides
    @Singleton
    fun provideUsbMtpClient(
        @ApplicationContext context: Context,
        usbMassStorageClient: UsbMassStorageClient,
        appLogger: AppLogger
    ): UsbMtpClient {
        return UsbMtpClient(context, usbMassStorageClient, appLogger)
    }

    @Provides
    @Singleton
    fun provideUsbMassStorageClient(
        @ApplicationContext context: Context,
        appLogger: AppLogger
    ): UsbMassStorageClient {
        return UsbMassStorageClient(context, appLogger)
    }

    @Provides
    @Singleton
    fun provideFileManager(
        usbMtpClient: UsbMtpClient,
        appLogger: AppLogger
    ): FileManager {
        return FileManager(
            usbMtpClient,
            appLogger
        )
    }

    @Provides
    @Singleton
    fun provideTransferManager(
        networkOptimizer: NetworkOptimizer,
        fileSaveHelper: FileSaveHelper,
        encryptionManager: EncryptionManager,
        bandwidthLimiter: BandwidthLimiter,
        logManager: LogManager
    ): TransferManager {
        return TransferManager(networkOptimizer, fileSaveHelper, encryptionManager, bandwidthLimiter, logManager, StorageChecker)
    }

    @Provides
    @Singleton
    fun provideResumeTransferManager(
        taskDao: TransferTaskDao,
        appLogger: AppLogger
    ): ResumeTransferManager {
        return ResumeTransferManager(taskDao, appLogger)
    }

    @Provides
    @Singleton
    fun provideIncrementalImportManager(
        importedFileDao: ImportedFileDao,
        appLogger: AppLogger
    ): IncrementalImportManager {
        return IncrementalImportManager(importedFileDao, appLogger)
    }

    @Provides
    @Singleton
    fun providePermissionManager(@ApplicationContext context: Context): PermissionManager {
        return PermissionManager(context)
    }

    @Provides
    @Singleton
    fun provideFileSaveHelper(
        @ApplicationContext context: Context,
        settingsRepository: SettingsRepository
    ): FileSaveHelper {
        return FileSaveHelper(context, settingsRepository)
    }

    @Provides
    @Singleton
    fun provideSettingsRepository(@ApplicationContext context: Context): SettingsRepository {
        return SettingsRepository(context)
    }

    @Provides
    @Singleton
    fun provideRawPreviewLoader(
        @ApplicationContext context: Context,
        appLogger: AppLogger
    ): RawPreviewLoader {
        return RawPreviewLoader(context, appLogger)
    }

    @Provides
    @Singleton
    fun provideBatteryOptimizationGuide(@ApplicationContext context: Context): BatteryOptimizationGuide {
        return BatteryOptimizationGuide(context)
    }

    @Provides
    @Singleton
    fun provideLogManager(@ApplicationContext context: Context): LogManager {
        // LogManager 已用 @Singleton + @Inject 标注，Hilt 可自动构造；
        // 此处保留 provide 方法以维持现有依赖图兼容，后续可移除改用 @Inject 构造。
        return LogManager(context)
    }

}
