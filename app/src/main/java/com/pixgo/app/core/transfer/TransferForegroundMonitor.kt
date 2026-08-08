package com.pixgo.app.core.transfer

import android.content.Context
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.service.FtpTransferService
import com.pixgo.app.service.TransferService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferForegroundMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLogger: AppLogger
) {
    fun startTracking(taskId: String, taskLabel: String? = null) {
        appLogger.info("TransferForegroundMonitor", "Start tracking transfer $taskId")
        TransferService.startTracking(context, taskId, taskLabel)
    }

    fun cancelTransfer(taskId: String) {
        appLogger.info("TransferForegroundMonitor", "Cancel transfer $taskId")
        TransferService.cancelTransfer(context, taskId)
    }

    fun startFtpReceiverTracking() {
        appLogger.info("TransferForegroundMonitor", "Start tracking FTP receiver")
        FtpTransferService.startTracking(context)
    }

    fun stopFtpReceiverTracking() {
        appLogger.info("TransferForegroundMonitor", "Stop tracking FTP receiver")
        FtpTransferService.stopTracking(context)
    }
}
