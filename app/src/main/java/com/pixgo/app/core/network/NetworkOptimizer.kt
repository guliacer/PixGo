package com.pixgo.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.power.PowerSaveManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val SIGNAL_MONITOR_INTERVAL_MS = 5000L

class NetworkOptimizer(
    private val context: Context,
    private val powerSaveManager: PowerSaveManager? = null,
    private val appLogger: AppLogger
) {

    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private var monitoringJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _currentQuality = MutableStateFlow(NetworkQuality.GOOD)
    val currentQuality: StateFlow<NetworkQuality> = _currentQuality.asStateFlow()

    fun getOptimalTransferSettings(): TransferSettings {
        val baseSettings = getTransferSettings(buildSnapshot().networkQuality)
        return powerSaveManager?.let { psm ->
            val threadMultiplier = psm.getTransferSpeedMultiplier()
            baseSettings.copy(
                concurrentTransfers = (baseSettings.concurrentTransfers * threadMultiplier).toInt().coerceAtLeast(1),
                chunkedThreads = psm.getOptimalThreadCount(baseSettings.chunkedThreads)
            )
        } ?: baseSettings
    }

    fun isNetworkAvailable(): Boolean = buildSnapshot().networkStatus != NetworkStatus.DISCONNECTED

    fun startMonitoring() {
        stopMonitoring()
        monitoringJob = scope.launch {
            while (true) {
                val settings = evaluateCurrentNetwork()
                _currentQuality.value = settings.first
                delay(SIGNAL_MONITOR_INTERVAL_MS)
            }
        }
    }

    fun stopMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = null
    }

    private fun evaluateCurrentNetwork(): Pair<NetworkQuality, TransferSettings> {
        val quality = buildSnapshot().networkQuality
        return Pair(quality, getTransferSettings(quality))
    }

    private fun getTransferSettings(quality: NetworkQuality): TransferSettings {
        return when (quality) {
            NetworkQuality.EXCELLENT -> TransferSettings(
                chunkSize = 16384,
                concurrentTransfers = 4,
                useChunkedTransfer = true,
                chunkedThreads = 16
            )
            NetworkQuality.GOOD -> TransferSettings(
                chunkSize = 8192,
                concurrentTransfers = 3,
                useChunkedTransfer = true,
                chunkedThreads = 8
            )
            NetworkQuality.FAIR -> TransferSettings(
                chunkSize = 4096,
                concurrentTransfers = 2,
                useChunkedTransfer = true,
                chunkedThreads = 4
            )
            NetworkQuality.POOR -> TransferSettings(
                chunkSize = 2048,
                concurrentTransfers = 1,
                useChunkedTransfer = false,
                chunkedThreads = 1
            )
        }
    }

    private fun buildSnapshot(): NetworkSnapshot {
        val networkStatus = resolveNetworkStatus()
        val networkQuality = resolveNetworkQuality(networkStatus)
        appLogger.debug("NetworkOptimizer", "Network status=$networkStatus quality=$networkQuality")
        return NetworkSnapshot(
            networkStatus = networkStatus,
            networkQuality = networkQuality
        )
    }

    private fun resolveNetworkStatus(): NetworkStatus {
        val network = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(network)

        return when {
            capabilities == null -> NetworkStatus.DISCONNECTED
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkStatus.WIRELESS
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus.USB
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus.OTHER
            else -> NetworkStatus.OTHER
        }
    }

    private fun resolveNetworkQuality(networkStatus: NetworkStatus): NetworkQuality {
        return when (networkStatus) {
            NetworkStatus.WIRELESS -> NetworkQuality.GOOD
            NetworkStatus.USB -> NetworkQuality.EXCELLENT
            NetworkStatus.OTHER -> NetworkQuality.FAIR
            NetworkStatus.DISCONNECTED -> NetworkQuality.POOR
        }
    }
}

enum class NetworkStatus {
    DISCONNECTED,
    WIRELESS,
    USB,
    OTHER
}

enum class NetworkQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR
}

data class TransferSettings(
    val chunkSize: Int,
    val concurrentTransfers: Int,
    val useChunkedTransfer: Boolean = false,
    val chunkedThreads: Int = 8
)

private data class NetworkSnapshot(
    val networkStatus: NetworkStatus,
    val networkQuality: NetworkQuality
)
