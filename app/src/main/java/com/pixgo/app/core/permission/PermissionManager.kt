package com.pixgo.app.core.permission

import androidx.compose.runtime.Stable
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

@Stable
sealed class PermissionStatus {
    object Granted : PermissionStatus()
    object Denied : PermissionStatus()
    object ShouldShowRationale : PermissionStatus()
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
        val hasMediaAccess = checkMediaPermission() == PermissionStatus.Granted
        val hasFileManagement = checkFileManagementPermission() == PermissionStatus.Granted
        return if (hasMediaAccess && hasFileManagement) {
            PermissionStatus.Granted
        } else {
            PermissionStatus.Denied
        }
    }

    fun checkMediaPermission(): PermissionStatus {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val granted = permissions.all { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        if (granted) return PermissionStatus.Granted

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasPartialAccess = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPartialAccess) {
                return PermissionStatus.ShouldShowRationale
            }
        }

        return PermissionStatus.Denied
    }

    fun hasFullMediaAccess(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        }
        return checkMediaPermission() == PermissionStatus.Granted
    }

    fun checkFileManagementPermission(): PermissionStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return PermissionStatus.Granted
        }
        // Android 13+ (API 33+): MANAGE_EXTERNAL_STORAGE 不再要求，改用细粒度媒体权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return if (hasFullMediaAccess()) {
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

    fun checkUsbPermission(): PermissionStatus {
        return PermissionStatus.Granted
    }

    fun requestStoragePermission(activity: Activity, requestCode: Int) {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        ActivityCompat.requestPermissions(activity, permissions, requestCode)
    }

    fun requestAllPermissions(activity: Activity, requestCode: Int) {
        val permissions = mutableListOf<String>()

        if (checkMediaPermission() != PermissionStatus.Granted) {
            permissions.addAll(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    listOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                } else {
                    listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            )
        }

        if (checkNotificationPermission() != PermissionStatus.Granted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(activity, permissions.toTypedArray(), requestCode)
        }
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
