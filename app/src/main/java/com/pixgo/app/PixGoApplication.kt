package com.pixgo.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.gallery.GalleryCloudSyncRepository
import com.pixgo.app.core.transfer.BandwidthLimiter
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@HiltAndroidApp
class PixGoApplication : Application(), Configuration.Provider {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var bandwidthLimiter: BandwidthLimiter

    @Inject
    lateinit var hiltWorkerFactory: HiltWorkerFactory

    @Inject
    lateinit var galleryCloudSyncRepository: GalleryCloudSyncRepository

    @Inject
    lateinit var aiWorkflowRepository: com.pixgo.app.core.ai.AiWorkflowRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(hiltWorkerFactory).build()

    override fun onCreate() {
        super.onCreate()
        WorkManager.initialize(this, workManagerConfiguration)
        bandwidthLimiter.setMaxBandwidth(0L)
        applicationScope.launch {
            settingsRepository.migrateLegacySavePath()
            settingsRepository.migrateLegacyImageRatings()
            runCatching { galleryCloudSyncRepository.schedulePending() }
            runCatching { aiWorkflowRepository.schedulePending() }
        }
    }

    override fun onTerminate() {
        applicationScope.cancel()
        super.onTerminate()
    }
}
