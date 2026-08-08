package com.pixgo.app.core.transfer

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pixgo.app.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferHeartbeatScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLogger: AppLogger
) {
    fun schedule(taskId: String, delayMinutes: Long = 1) {
        val request = OneTimeWorkRequestBuilder<TransferHeartbeatWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .setInputData(workDataOf(TransferHeartbeatWorker.KEY_TASK_ID to taskId))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(taskId),
            ExistingWorkPolicy.REPLACE,
            request
        )
        appLogger.debug("TransferHeartbeatScheduler", "Scheduled heartbeat worker for $taskId with ${delayMinutes}min delay")
    }

    fun cancel(taskId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(taskId))
        appLogger.debug("TransferHeartbeatScheduler", "Cancelled heartbeat worker for $taskId")
    }

    private fun workName(taskId: String): String = "transfer-heartbeat-$taskId"
}
