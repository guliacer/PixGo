package com.pixgo.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.pixgo.app.MainActivity
import com.pixgo.app.R
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.transfer.FtpSessionManager
import com.pixgo.app.core.transfer.FtpSessionUiState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FtpTransferService : Service() {

    private lateinit var ftpSessionManager: FtpSessionManager
    private lateinit var appLogger: AppLogger

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationManager: NotificationManager? = null
    private var powerManager: PowerManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var trackingStarted = false
    private var hasSeenRunningReceiver = false
    private var lastNotificationUpdateTime = 0L
    private var hasPendingNotificationUpdate = false
    private var latestState: FtpSessionUiState = FtpSessionUiState()
    private val notificationThrottleHandler = Handler(Looper.getMainLooper())
    private val notificationThrottleRunnable = Runnable { flushPendingNotificationUpdate() }
    private val stopServiceHandler = Handler(Looper.getMainLooper())
    private var pendingStopRunnable: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        createNotificationChannel()
        startForegroundSafely(
            NOTIFICATION_ID,
            createPreparingNotification(),
            resolveForegroundServiceType()
        )
        injectDependencies()
        acquireWakeLock()

        serviceScope.launch {
            ftpSessionManager.uiState.collectLatest { state ->
                latestState = state
                handleStateChange(state)
            }
        }
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RECEIVER -> {
                appLogger.info("FtpTransferService", "Stop FTP receiver requested from notification")
                ftpSessionManager.stopReceiver()
                stopService()
                return START_NOT_STICKY
            }

            ACTION_STOP_TRACKING -> {
                appLogger.info("FtpTransferService", "Stop FTP foreground tracking")
                stopService()
                return START_NOT_STICKY
            }

            else -> {
                trackingStarted = true
                cancelScheduledStop()
                startForegroundSafely(
                    NOTIFICATION_ID,
                    createNotification(latestState),
                    resolveForegroundServiceType()
                )
                handleStateChange(latestState)
                appLogger.info("FtpTransferService", "FTP foreground tracking started")
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
        cancelScheduledStop()
        releaseWakeLock()
        serviceScope.cancel()
    }

    private fun injectDependencies() {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            FtpTransferServiceEntryPoint::class.java
        )
        ftpSessionManager = entryPoint.ftpSessionManager()
        appLogger = entryPoint.appLogger()
    }

    private fun handleStateChange(state: FtpSessionUiState) {
        if (!trackingStarted) return

        if (state.isServerStarted) {
            hasSeenRunningReceiver = true
            cancelScheduledStop()
            updateNotification(state)
            return
        }

        if (hasSeenRunningReceiver) {
            scheduleStop()
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            TransferService.CHANNEL_ID,
            getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    private fun createPreparingNotification(): Notification {
        return NotificationCompat.Builder(this, TransferService.CHANNEL_ID)
            .setContentTitle(getString(R.string.ftp_notification_title))
            .setContentText(getString(R.string.transfer_preparing))
            .setSmallIcon(R.drawable.ic_pixgo_logo_mono)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, 0, true)
            .build()
    }

    private fun createNotification(state: FtpSessionUiState): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            OPEN_FTP_REQUEST_CODE,
            Intent(this, MainActivity::class.java).apply {
                putExtra(TransferService.EXTRA_OPEN_SCREEN, TransferService.SCREEN_FTP_RECEIVER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val transfer = state.activeTransfer
        val contentText = when {
            transfer?.isActive == true -> getString(
                R.string.ftp_notification_receiving,
                transfer.fileName.ifBlank { transfer.remotePath.substringAfterLast('/') },
                formatFtpNotificationBytes(transfer.bytesReceived),
                formatFtpNotificationSpeed(transfer.speedBytesPerSecond)
            )
            transfer != null && transfer.completedFiles > 0 -> resources.getQuantityString(
                R.plurals.ftp_notification_received,
                transfer.completedFiles,
                transfer.completedFiles,
                formatFtpNotificationBytes(transfer.totalBytes.coerceAtLeast(transfer.bytesReceived))
            )
            else -> getString(R.string.ftp_notification_waiting)
        }

        return NotificationCompat.Builder(this, TransferService.CHANNEL_ID)
            .setContentTitle(getString(R.string.ftp_notification_title))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_pixgo_logo_mono)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, 0, transfer?.isActive == true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.ftp_notification_stop),
                createStopReceiverPendingIntent()
            )
            .build()
    }

    private fun createStopReceiverPendingIntent(): PendingIntent {
        val stopIntent = Intent(this, FtpTransferService::class.java).apply {
            action = ACTION_STOP_RECEIVER
        }
        return PendingIntent.getService(
            this,
            STOP_RECEIVER_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun updateNotification(state: FtpSessionUiState) {
        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdateTime < NOTIFICATION_THROTTLE_MS) {
            hasPendingNotificationUpdate = true
            notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
            notificationThrottleHandler.postDelayed(
                notificationThrottleRunnable,
                NOTIFICATION_THROTTLE_MS - (now - lastNotificationUpdateTime)
            )
            return
        }

        notificationManager?.notify(NOTIFICATION_ID, createNotification(state))
        lastNotificationUpdateTime = now
    }

    private fun flushPendingNotificationUpdate() {
        if (!hasPendingNotificationUpdate) return
        hasPendingNotificationUpdate = false
        updateNotification(latestState)
    }

    private fun scheduleStop() {
        if (pendingStopRunnable != null) return
        val runnable = Runnable { stopService() }
        pendingStopRunnable = runnable
        stopServiceHandler.postDelayed(runnable, STOP_DELAY_MS)
    }

    private fun cancelScheduledStop() {
        pendingStopRunnable?.let(stopServiceHandler::removeCallbacks)
        pendingStopRunnable = null
    }

    private fun stopService() {
        notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
        hasPendingNotificationUpdate = false
        trackingStarted = false
        hasSeenRunningReceiver = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun resolveForegroundServiceType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
    }

    private fun startForegroundSafely(
        notificationId: Int,
        notification: Notification,
        serviceType: Int
    ) {
        if (serviceType != 0) {
            startForeground(notificationId, notification, serviceType)
        } else {
            startForeground(notificationId, notification)
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PixGo:FtpTransferService"
            )?.apply {
                setReferenceCounted(false)
                acquire()
            }
            appLogger.info("FtpTransferService", "WakeLock acquired")
        } catch (error: Exception) {
            appLogger.error("FtpTransferService", "Failed to acquire wake lock: ${error.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                    appLogger.info("FtpTransferService", "WakeLock released")
                }
            }
        } catch (error: Exception) {
            appLogger.error("FtpTransferService", "Failed to release wake lock: ${error.message}")
        }
        wakeLock = null
    }

    companion object {
        private const val NOTIFICATION_ID = 2
        private const val OPEN_FTP_REQUEST_CODE = 20
        private const val STOP_RECEIVER_REQUEST_CODE = 21
        private const val NOTIFICATION_THROTTLE_MS = 1000L
        private const val STOP_DELAY_MS = 500L
        private const val ACTION_START_TRACKING = "com.pixgo.app.START_FTP_TRANSFER_TRACKING"
        private const val ACTION_STOP_TRACKING = "com.pixgo.app.STOP_FTP_TRANSFER_TRACKING"
        private const val ACTION_STOP_RECEIVER = "com.pixgo.app.STOP_FTP_RECEIVER"

        @EntryPoint
        @InstallIn(SingletonComponent::class)
        interface FtpTransferServiceEntryPoint {
            fun ftpSessionManager(): FtpSessionManager
            fun appLogger(): AppLogger
        }

        fun startTracking(context: Context) {
            val intent = Intent(context, FtpTransferService::class.java).apply {
                action = ACTION_START_TRACKING
            }
            context.startForegroundService(intent)
        }

        fun stopTracking(context: Context) {
            val intent = Intent(context, FtpTransferService::class.java).apply {
                action = ACTION_STOP_TRACKING
            }
            context.startService(intent)
        }
    }
}

internal fun formatFtpNotificationBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L).toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = safeBytes
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }

    return if (unitIndex == 0) {
        "${value.toLong()} ${units[unitIndex]}"
    } else {
        String.format(java.util.Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

internal fun formatFtpNotificationSpeed(bytesPerSecond: Long): String {
    return formatFtpNotificationBytes(bytesPerSecond.coerceAtLeast(0L))
}
