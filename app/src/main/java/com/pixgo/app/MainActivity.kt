package com.pixgo.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.pixgo.app.core.connection.BatteryOptimizationGuide

import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.data.AppSettings
import com.pixgo.app.core.data.SettingsRepository
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.core.transfer.FtpSessionManager
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.ProvideAppLanguage
import com.pixgo.app.service.TransferService
import com.pixgo.app.ui.navigation.PixGoApp
import com.pixgo.app.ui.theme.PixGoTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var batteryOptimizationGuide: BatteryOptimizationGuide
    @Inject lateinit var connectionManager: ConnectionManager
    @Inject lateinit var ftpSessionManager: FtpSessionManager
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var appLogger: com.pixgo.app.core.logging.AppLogger

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.keepScreenOn.collectLatest { enabled ->
                    if (enabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
        val openScreen = intent.getStringExtra(TransferService.EXTRA_OPEN_SCREEN)
        setContent {
            val appSettings = settingsRepository.appSettings.collectAsState(initial = AppSettings()).value

            LaunchedEffect(appSettings.language) {
                val appLanguage = AppLanguage.fromCode(appSettings.language)
                connectionManager.language = appLanguage
                batteryOptimizationGuide.language = appLanguage
                ftpSessionManager.language = appLanguage
            }

            ProvideAppLanguage(languageCode = appSettings.language) {
                PixGoTheme(
                    themePresetId = appSettings.themePreset,
                    customPrimaryHue = appSettings.customPrimaryHue,
                    customPrimarySat = appSettings.customPrimarySat,
                    customSecondaryHue = appSettings.customSecondaryHue,
                    customSecondarySat = appSettings.customSecondarySat,
                    customTertiaryHue = appSettings.customTertiaryHue,
                    customTertiarySat = appSettings.customTertiarySat,
                    customAccentStrength = appSettings.customAccentStrength,
                    customSurfaceHue = appSettings.customSurfaceHue,
                    customSurfaceWarmth = appSettings.customSurfaceWarmth,
                    customToneDepth = appSettings.customToneDepth,
                    customSurfaceLift = appSettings.customSurfaceLift,
                    themeShape = appSettings.themeShape,
                    darkMode = appSettings.darkMode,
                    useDynamicColor = appSettings.useDynamicColor
                ) {
                    PixGoApp(
                            permissionManager = permissionManager,
                            batteryOptimizationGuide = batteryOptimizationGuide,
                            connectionManager = connectionManager,
                            appLogger = appLogger,
                            onboardingCompleted = appSettings.onboardingCompleted,
                            onOnboardingCompleted = {
                                lifecycleScope.launch {
                                    settingsRepository.setOnboardingCompleted(true)
                                }
                            },
                            initialScreen = openScreen
                        )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
