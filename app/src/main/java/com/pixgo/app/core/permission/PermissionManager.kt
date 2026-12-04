package com.pixgo.app.core.permission

import androidx.compose.runtime.Stable
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pixgo.app.core.connection.usb.UsbConnectionInspector

@Stable
sealed class PermissionStatus {
    object Granted : PermissionStatus()
    object Denied : PermissionStatus()
    object ShouldShowRationale : PermissionStatus()
    object NotConnected : PermissionStatus()
}

class PermissionManager(private val context: Context) {

    private val permissionChangeListeners = mutableListOf<() -> Unit>()

    fun addPermissionChangeListener(listener: () -> Unit) {
        permissionChangeListeners.add(listener)
    }

    fun removePermissionChangeListener(listener: () -> Unit) {
        permissionChangeListeners.remove(listener)
    }

    fun notifyPermissionChanged() {
        permissionChangeListeners.toList().forEach { it.invoke() }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun createIgnoreBatteryOptimizationIntent(): android.content.Intent? {
        val intent = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
        }
        return intent.takeIf { it.resolveActivity(context.packageManager) != null }
    }

    fun checkStoragePermission(): PermissionStatus {
        val hasMediaAccess = checkMediaPermission() != PermissionStatus.Denied
        val hasFileManagement = checkFileManagementPermission() == PermissionStatus.Granted
        return if (hasMediaAccess && hasFileManagement) {
            PermissionStatus.Granted
        } else {
            PermissionStatus.Denied
        }
    }

    fun checkMediaPermission(): PermissionStatus {
        if (hasFullMediaAccess()) return PermissionStatus.Granted

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasGrantedMedia = isPermissionGranted(Manifest.permission.READ_MEDIA_IMAGES) ||
                isPermissionGranted(Manifest.permission.READ_MEDIA_VIDEO)
            val hasSelectedMedia = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                isPermissionGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            if (hasGrantedMedia || hasSelectedMedia) return PermissionStatus.ShouldShowRationale
        }
        return PermissionStatus.Denied
    }

    fun hasFullMediaAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isPermissionGranted(Manifest.permission.READ_MEDIA_IMAGES) &&
                isPermissionGranted(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            isPermissionGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun checkFileManagementPermission(): PermissionStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return PermissionStatus.Granted
        }
        // Android 13+ (API 33+): MANAGE_EXTERNAL_STORAGE 不再要求，改用细粒度媒体权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return if (checkMediaPermission() != PermissionStatus.Denied) {
                PermissionStatus.Granted
            } else {
                PermissionStatus.Denied
            }
        }
        // Android 11-12 (API 30-32): 仍需 MANAGE_EXTERNAL_STORAGE
        return if (Environment.isExternalStorageManager()) {
            PermissionStatus.Granted
        } else {
            PermissionStatus.Denied
        }
    }

    fun checkNotificationPermission(): PermissionStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionStatus.Granted
        }
    }

    fun checkUsbPermission(deviceName: String? = null): PermissionStatus {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val cameras = usbManager.deviceList.values.filter { device ->
            (deviceName.isNullOrBlank() || device.deviceName == deviceName) &&
                UsbConnectionInspector.isCameraDevice(device)
        }
        return when {
            cameras.isEmpty() -> PermissionStatus.NotConnected
            cameras.all(usbManager::hasPermission) -> PermissionStatus.Granted
            else -> PermissionStatus.Denied
        }
    }

    fun getMissingMediaPermissions(): Array<String> {
        if (hasFullMediaAccess()) return emptyArray()
        val permissions = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return permissions.filterNot(::isPermissionGranted).toTypedArray()
    }

    fun getMissingNotificationPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }
    }

    fun getMissingRuntimePermissions(): Array<String> {
        // A selected-media grant is usable. Expand it only after an explicit media-card action.
        val mediaPermissions = if (checkMediaPermission() == PermissionStatus.Denied) {
            getMissingMediaPermissions()
        } else {
            emptyArray()
        }
        return mediaPermissions + getMissingNotificationPermissions()
    }

    fun requestStoragePermission(activity: Activity, requestCode: Int) {
        val missing = getMissingMediaPermissions()
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(activity, missing, requestCode)
    }

    fun requestAllPermissions(activity: Activity, requestCode: Int) {
        val missing = getMissingRuntimePermissions()
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(activity, missing, requestCode)
    }

    fun createManageAllFilesAccessIntent(): Intent? {
        // Android 13+ 不再请求 MANAGE_EXTERNAL_STORAGE，改用细粒度媒体权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return null
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null
        }

        val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (appIntent.resolveActivity(context.packageManager) != null) {
            return appIntent
        }

        return Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            .takeIf { it.resolveActivity(context.packageManager) != null }
    }

    private fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkPermission(permission: String): PermissionStatus {
        val result = ContextCompat.checkSelfPermission(context, permission)
        return if (result == PackageManager.PERMISSION_GRANTED) {
            PermissionStatus.Granted
        } else {
            PermissionStatus.Denied
        }
    }

    fun shouldShowRationale(activity: Activity, permission: String): Boolean {
        return ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    fun shouldShowRationaleForMedia(activity: Activity): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun isAllPermissionsGranted(): Boolean {
        return checkStoragePermission() == PermissionStatus.Granted &&
            checkNotificationPermission() == PermissionStatus.Granted
    }

    fun getRequiredPermissions(): Array<String> {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            permissions.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        return permissions.toTypedArray()
    }
}
