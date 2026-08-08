package com.pixgo.app

import android.app.Application
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.transfer.BandwidthLimiter
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@HiltAndroidApp
class PixGoApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var bandwidthLimiter: BandwidthLimiter

    override fun onCreate() {
        super.onCreate()
        bandwidthLimiter.setMaxBandwidth(0L)
        applicationScope.launch {
            settingsRepository.migrateLegacySavePath()
            settingsRepository.migrateLegacyImageRatings()
        }
    }

    override fun onTerminate() {
        applicationScope.cancel()
        super.onTerminate()
    }
}
