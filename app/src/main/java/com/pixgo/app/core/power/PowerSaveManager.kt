package com.pixgo.app.core.power

import androidx.compose.runtime.Immutable
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

@Immutable
data class PowerState(
    val batteryLevel: Int = 100,
    val isCharging: Boolean = false,
    val isScreenOn: Boolean = true,
    val isPowerSaveMode: Boolean = false
)

class PowerSaveManager(private val context: Context) {

    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }

    private fun readPowerState(): PowerState {
        val currentIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val level = currentIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = currentIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = currentIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val isScreenOn = powerManager.isInteractive
        val isPowerSaveMode = powerManager.isPowerSaveMode

        return PowerState(
            batteryLevel = (level * 100) / scale,
            isCharging = isCharging,
            isScreenOn = isScreenOn,
            isPowerSaveMode = isPowerSaveMode
        )
    }

    fun getOptimalThreadCount(defaultThreads: Int = 8): Int {
        val state = readPowerState()
        return when {
            state.isCharging -> defaultThreads
            state.batteryLevel > 50 -> defaultThreads
            state.batteryLevel > 20 -> (defaultThreads * 0.75).toInt().coerceAtLeast(2)
            else -> (defaultThreads * 0.5).toInt().coerceAtLeast(1)
        }
    }

    fun shouldPauseNonEssentialOperations(): Boolean {
        val state = readPowerState()
        return !state.isScreenOn && state.batteryLevel < 30 && !state.isCharging
    }

    fun getTransferSpeedMultiplier(): Float {
        val state = readPowerState()
        return when {
            state.isCharging -> 1.0f
            state.batteryLevel > 50 -> 1.0f
            state.batteryLevel > 20 -> 0.75f
            else -> 0.5f
        }
    }
}
