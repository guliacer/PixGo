package com.pixgo.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Parcelable
import com.pixgo.app.core.connection.ConnectionManager
import com.pixgo.app.core.logging.AppLogger
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class UsbPermissionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appLogger = context.appLogger()
        val connectionManager = context.connectionManager()
        when (intent.action) {
            UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                val device = intent.parcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE)
                if (device != null) {
                    appLogger.debug("UsbReceiver", "USB device attached: ${device.deviceName}")
                    connectionManager.handleUsbDeviceAttached(device)
                }
            }

            UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                val device = intent.parcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE)
                if (device != null) {
                    appLogger.debug("UsbReceiver", "USB device detached: ${device.deviceName}")
                    connectionManager.handleUsbDeviceDetached(device)
                }
            }

            ACTION_USB_PERMISSION -> {
                val device = intent.parcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                if (device != null) {
                    if (granted) {
                        appLogger.debug("UsbReceiver", "USB permission granted for: ${device.deviceName}")
                    } else {
                        appLogger.warning("UsbReceiver", "USB permission denied for: ${device.deviceName}")
                    }
                    connectionManager.handleUsbPermissionResult(device, granted)
                }
            }
        }
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.pixgo.app.USB_PERMISSION"
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UsbPermissionReceiverEntryPoint {
    fun appLogger(): AppLogger
    fun connectionManager(): ConnectionManager
}

private inline fun <reified T : Parcelable> Intent.parcelableExtraCompat(key: String): T? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(key, T::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(key)
    }
}

private fun Context.appLogger(): AppLogger {
    val appContext = applicationContext
    return EntryPointAccessors.fromApplication(
        appContext,
        UsbPermissionReceiverEntryPoint::class.java
    ).appLogger()
}

private fun Context.connectionManager(): ConnectionManager {
    val appContext = applicationContext
    return EntryPointAccessors.fromApplication(
        appContext,
        UsbPermissionReceiverEntryPoint::class.java
    ).connectionManager()
}
