package com.pixgo.app.core.transfer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pixgo.app.core.logging.AppLogger
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class TransferHeartbeatWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return Result.success()
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            TransferHeartbeatWorkerEntryPoint::class.java
        )

        val transferQueue = entryPoint.transferQueue()
        val transferManager = entryPoint.transferManager()
        val foregroundMonitor = entryPoint.transferForegroundMonitor()
        val scheduler = entryPoint.transferHeartbeatScheduler()
        val appLogger = entryPoint.appLogger()

        val activeTask = transferQueue.activeTask.value
        val status = transferManager.uiState.value.status
        val isInProgress = status is TransferStatus.InProgress

        if (activeTask?.id != taskId || !isInProgress) {
            scheduler.cancel(taskId)
            appLogger.debug("TransferHeartbeatWorker", "No active transfer for $taskId, heartbeat stopped")
            return Result.success()
        }

        if (!isNetworkAvailable()) {
            appLogger.debug("TransferHeartbeatWorker", "Network unavailable, pausing heartbeat for $taskId")
            scheduler.schedule(taskId, delayMinutes = 5)
            return Result.success()
        }

        foregroundMonitor.startTracking(taskId, "Background transfer keep-alive")
        scheduler.schedule(taskId)
        appLogger.debug("TransferHeartbeatWorker", "Heartbeat verified for $taskId")
        return Result.success()
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false

        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface TransferHeartbeatWorkerEntryPoint {
        fun transferQueue(): TransferQueue
        fun transferManager(): TransferManager
        fun transferForegroundMonitor(): TransferForegroundMonitor
        fun transferHeartbeatScheduler(): TransferHeartbeatScheduler
        fun appLogger(): AppLogger
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
    }
}
