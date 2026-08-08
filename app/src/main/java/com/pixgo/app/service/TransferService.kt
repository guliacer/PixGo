package com.pixgo.app.service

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
import com.pixgo.app.core.transfer.TransferManager
import com.pixgo.app.core.transfer.TransferOrchestrator
import com.pixgo.app.core.transfer.TransferStatus
import com.pixgo.app.core.transfer.TransferUiState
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

class TransferService : Service() {

    private lateinit var transferManager: TransferManager
    private lateinit var transferOrchestrator: TransferOrchestrator
    private lateinit var appLogger: AppLogger

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationManager: NotificationManager? = null
    private var powerManager: PowerManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentTaskId: String? = null
    private var currentTaskLabel: String? = null
    @Volatile private var terminalNotificationShown = false
    private var hasSeenActiveState = false
    private var lastNotificationUpdateTime = 0L
    private var hasPendingNotificationUpdate = false
    private val notificationThrottleMs = 1000L
    private val notificationThrottleHandler = Handler(Looper.getMainLooper())
    private val notificationThrottleRunnable = Runnable { flushPendingNotificationUpdate() }
    private var isCancelling = false
    private val cancelTimeoutMs = 5000L
    private val cancelTimeoutHandler = Handler(Looper.getMainLooper())
    private val cancelTimeoutRunnable = Runnable {
        if (isCancelling) {
            appLogger.warning("TransferService", "Cancel timeout, forcing service stop")
            forceStop()
        }
    }
    private val stopServiceHandler = Handler(Looper.getMainLooper())
    private var pendingStopRunnable: Runnable? = null

    private val watchdogHandler = Handler(Looper.getMainLooper())
    private val watchdogIntervalMs = 2000L
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            checkTerminalState()
            watchdogHandler.postDelayed(this, watchdogIntervalMs)
        }
    }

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
            transferManager.uiState.collect { state ->
                val taskId = currentTaskId ?: return@collect
                val isTerminal = state.status is TransferStatus.Completed || state.status is TransferStatus.Failed
                if (isTerminal) {
                    handleStateChange(taskId, state)
                } else {
                    updateNotification(taskId, state)
                    handleStateChange(taskId, state)
                }
            }
        }

        watchdogHandler.post(watchdogRunnable)
    }

    override fun onBind(intent: Intent): IBinder? = null

    private fun injectDependencies() {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            TransferServiceEntryPoint::class.java
        )
        transferManager = entryPoint.transferManager()
        transferOrchestrator = entryPoint.transferOrchestrator()
        appLogger = entryPoint.appLogger()
    }

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        when (intent.action) {
            ACTION_CANCEL -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank() && !isCancelling && !terminalNotificationShown) {
                    isCancelling = true
                    appLogger.info("TransferService", "Cancel requested for $taskId")
                    showCancellingNotification(taskId)
                    cancelTimeoutHandler.postDelayed(cancelTimeoutRunnable, cancelTimeoutMs)
                    transferOrchestrator.cancelActiveTransfer()
                    checkTerminalState()
                }
                return START_NOT_STICKY
            }

            else -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return START_NOT_STICKY
                val taskLabel = intent.getStringExtra(EXTRA_TASK_LABEL)

                if (terminalNotificationShown) {
                    appLogger.info("TransferService", "Restarting tracking for $taskId after terminal state")
                    terminalNotificationShown = false
                    hasSeenActiveState = false
                }
                cancelScheduledStop()

                currentTaskId = taskId
                currentTaskLabel = taskLabel ?: currentTaskLabel
                isCancelling = false
                lastNotificationUpdateTime = 0L
                hasPendingNotificationUpdate = false
                startForegroundSafely(
                    NOTIFICATION_ID,
                    createProgressNotification(taskId, transferManager.uiState.value),
                    resolveForegroundServiceType()
                )
                appLogger.info("TransferService", "Tracking started for $taskId")

                val currentState = transferManager.uiState.value.status
                if (currentState is TransferStatus.Completed || currentState is TransferStatus.Failed) {
                    appLogger.info("TransferService", "Already in terminal state on start: $currentState")
                    handleStateChange(taskId, transferManager.uiState.value)
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
        cancelTimeoutHandler.removeCallbacks(cancelTimeoutRunnable)
        watchdogHandler.removeCallbacks(watchdogRunnable)
        cancelScheduledStop()
        if (!terminalNotificationShown) {
            notificationManager?.cancel(NOTIFICATION_ID)
        }
        releaseWakeLock()
        currentTaskId = null
        currentTaskLabel = null
        terminalNotificationShown = false
        hasSeenActiveState = false
        isCancelling = false
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    private fun handleStateChange(taskId: String, state: TransferUiState) {
        when (state.status) {
            is TransferStatus.InProgress -> {
                hasSeenActiveState = true
            }

            is TransferStatus.Completed -> {
                if (!terminalNotificationShown) {
                    showTerminalCompleted(taskId)
                }
            }

            is TransferStatus.Failed -> {
                if (!terminalNotificationShown) {
                    showTerminalFailed(taskId, state)
                }
            }

            is TransferStatus.Paused -> Unit

            else -> Unit
        }
    }

    private fun checkTerminalState() {
        if (terminalNotificationShown) return
        val taskId = currentTaskId ?: return
        val state = transferManager.uiState.value
        handleStateChange(taskId, state)
    }

    private fun showTerminalCompleted(taskId: String) {
        terminalNotificationShown = true
        cancelTimeoutHandler.removeCallbacks(cancelTimeoutRunnable)
        appLogger.info("TransferService", "Showing COMPLETED terminal notification for $taskId")
        stopForeground(STOP_FOREGROUND_DETACH)
        showCompletedNotification()
        watchdogHandler.removeCallbacks(watchdogRunnable)
        scheduleForceStop(2000)
    }

    private fun showTerminalFailed(taskId: String, state: TransferUiState) {
        terminalNotificationShown = true
        cancelTimeoutHandler.removeCallbacks(cancelTimeoutRunnable)
        val isCancelled = isCancelling ||
            (state.status as? TransferStatus.Failed)?.error?.let { error ->
                error.contains("cancelled", ignoreCase = true) || error.contains("canceled", ignoreCase = true)
            } == true
        appLogger.info("TransferService", "Showing ${if (isCancelled) "CANCELLED" else "FAILED"} terminal notification for $taskId")
        stopForeground(STOP_FOREGROUND_DETACH)
        if (isCancelled) {
            showCancelledNotification()
        } else {
            showFailedNotification()
        }
        watchdogHandler.removeCallbacks(watchdogRunnable)
        scheduleForceStop(3000)
    }

    private fun scheduleForceStop(delayMs: Long) {
        cancelScheduledStop()
        val runnable = Runnable { forceStop() }
        pendingStopRunnable = runnable
        stopServiceHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledStop() {
        pendingStopRunnable?.let(stopServiceHandler::removeCallbacks)
        pendingStopRunnable = null
    }

    private fun forceStop() {
        try {
            stopSelf()
        } catch (e: Exception) {
            appLogger.warning("TransferService", "forceStop failed: ${e.message}")
        }
    }

    private fun createProgressNotification(
        taskId: String,
        state: TransferUiState
    ): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_SCREEN, SCREEN_TRANSFER_HISTORY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = currentTaskLabel ?: getString(R.string.transfer_notification_title)
        val contentText = when {
            isCancelling -> getString(R.string.transfer_cancelling_notification)
            state.status is TransferStatus.Paused -> getString(R.string.transfer_paused_notification)
            state.currentFile.isNotBlank() -> getString(R.string.transfer_processing_file, state.currentFile)
            state.progress > 0 -> getString(R.string.transfer_progress_percent, state.progress)
            else -> getString(R.string.transfer_preparing)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_pixgo_logo_mono)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setProgress(100, state.progress, state.progress == 0)

        if (isCancelling) {
            builder.setOngoing(false)
        } else {
            builder.setOngoing(true)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.transfer_cancel), createCancelPendingIntent(taskId))
        }

        return builder.build()
    }

    private fun createPreparingNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.transfer_notification_title))
            .setContentText(getString(R.string.transfer_preparing))
            .setSmallIcon(R.drawable.ic_pixgo_logo_mono)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, 0, true)
            .build()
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

    private fun createCancelPendingIntent(taskId: String): PendingIntent {
        val cancelIntent = Intent(this, TransferService::class.java).apply {
            action = ACTION_CANCEL
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showCancellingNotification(taskId: String) {
        if (terminalNotificationShown) return
        notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
        hasPendingNotificationUpdate = false
        notificationManager?.notify(NOTIFICATION_ID, createProgressNotification(taskId, transferManager.uiState.value))
        lastNotificationUpdateTime = System.currentTimeMillis()
    }

    private fun updateNotification(taskId: String, state: TransferUiState) {
        if (currentTaskId != taskId) return

        val isTerminal = state.status is TransferStatus.Completed || state.status is TransferStatus.Failed
        if (isTerminal || isCancelling) {
            notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
            hasPendingNotificationUpdate = false
            notificationManager?.notify(NOTIFICATION_ID, createProgressNotification(taskId, state))
            lastNotificationUpdateTime = System.currentTimeMillis()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdateTime < notificationThrottleMs) {
            hasPendingNotificationUpdate = true
            notificationThrottleHandler.removeCallbacks(notificationThrottleRunnable)
            notificationThrottleHandler.postDelayed(notificationThrottleRunnable, notificationThrottleMs - (now - lastNotificationUpdateTime))
            return
        }

        notificationManager?.notify(NOTIFICATION_ID, createProgressNotification(taskId, state))
        lastNotificationUpdateTime = now
    }

    private fun flushPendingNotificationUpdate() {
        if (hasPendingNotificationUpdate) {
            hasPendingNotificationUpdate = false
            val taskId = currentTaskId ?: return
            updateNotification(taskId, transferManager.uiState.value)
        }
    }

    private fun createTerminalNotification(
        title: String,
        content: String
    ): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_SCREEN, SCREEN_TRANSFER_HISTORY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_pixgo_logo_mono)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOngoing(false)
            .setProgress(0, 0, false)
            .build()
    }

    private fun showCompletedNotification() {
        notificationManager?.notify(NOTIFICATION_ID, createTerminalNotification(
            currentTaskLabel ?: getString(R.string.app_name),
            getString(R.string.transfer_complete_notification)
        ))
    }

    private fun showFailedNotification() {
        notificationManager?.notify(NOTIFICATION_ID, createTerminalNotification(
            getString(R.string.app_name),
            getString(R.string.transfer_failed_notification)
        ))
    }

    private fun showCancelledNotification() {
        notificationManager?.notify(NOTIFICATION_ID, createTerminalNotification(
            getString(R.string.app_name),
            getString(R.string.transfer_cancelled_notification)
        ))
    }

    private fun acquireWakeLock() {
        try {
            wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PixGo:TransferService"
            )?.apply {
                // 不设固定超时，避免大容量传输中途失锁；由 onDestroy/releaseWakeLock 显式释放
                acquire()
            }
            appLogger.info("TransferService", "WakeLock acquired")
        } catch (e: Exception) {
            appLogger.error("TransferService", "Failed to acquire wake lock: ${e.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) {
                    it.release()
                    appLogger.info("TransferService", "WakeLock released")
                }
            }
        } catch (e: Exception) {
            appLogger.error("TransferService", "Failed to release wake lock: ${e.message}")
        }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "transfer_service"
        const val NOTIFICATION_ID = 1
        const val ACTION_CANCEL = "com.pixgo.app.CANCEL_TRANSFER"
        const val ACTION_START_TRACKING = "com.pixgo.app.START_TRANSFER_TRACKING"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_TASK_LABEL = "task_label"
        const val EXTRA_OPEN_SCREEN = "open_screen"
        const val SCREEN_TRANSFER_HISTORY = "transfer_history"
        const val SCREEN_FTP_RECEIVER = "ftp_receiver"

        @EntryPoint
        @InstallIn(SingletonComponent::class)
        interface TransferServiceEntryPoint {
            fun transferManager(): TransferManager
            fun transferOrchestrator(): TransferOrchestrator
            fun appLogger(): AppLogger
        }

        fun startTracking(context: Context, taskId: String, taskLabel: String? = null) {
            val intent = Intent(context, TransferService::class.java).apply {
                action = ACTION_START_TRACKING
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TASK_LABEL, taskLabel)
            }
            context.startForegroundService(intent)
        }

        fun cancelTransfer(context: Context, taskId: String) {
            val intent = Intent(context, TransferService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }
    }
}
