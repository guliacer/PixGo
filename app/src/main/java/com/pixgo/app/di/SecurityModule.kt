package com.pixgo.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.pixgo.app.core.backup.BackupManager
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.data.dataStore
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.security.FtpCredentialManager
import com.pixgo.app.core.security.FtpPasswordCrypto
import com.pixgo.app.core.security.KeyStoreManager
import com.pixgo.app.core.security.KeyStoreFtpPasswordCrypto
import com.pixgo.app.data.PixGoDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {



    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context
    ): DataStore<Preferences> {
        return context.dataStore
    }



    @Provides
    @Singleton
    fun provideFtpCredentialManager(
        dataStore: DataStore<Preferences>,
        passwordCrypto: FtpPasswordCrypto,
        appLogger: AppLogger
    ): FtpCredentialManager {
        return FtpCredentialManager(dataStore, passwordCrypto, appLogger)
    }

    @Provides
    @Singleton
    fun provideFtpPasswordCrypto(
        keyStoreManager: KeyStoreManager
    ): FtpPasswordCrypto {
        return KeyStoreFtpPasswordCrypto(keyStoreManager)
    }



    @Provides
    @Singleton
    fun provideKeyStoreManager(
        @ApplicationContext context: Context,
        appLogger: AppLogger
    ): KeyStoreManager {
        // KeyStore 采用懒加载，避免在 Application 启动链路同步阻塞主线程
        return KeyStoreManager(context, appLogger)
    }



    @Provides
    @Singleton
    fun provideBackupManager(
        database: PixGoDatabase,
        @ApplicationContext context: Context,
        keyStoreManager: KeyStoreManager,
        appLogger: AppLogger,
        settingsRepository: SettingsRepository
    ): BackupManager {
        return BackupManager(database, context, keyStoreManager, appLogger, settingsRepository)
    }
}
