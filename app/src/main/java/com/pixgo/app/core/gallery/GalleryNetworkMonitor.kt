package com.pixgo.app.core.gallery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class GalleryNetworkMonitor @Inject constructor(
    @ApplicationContext context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val _state = MutableStateFlow(readState())
    val state: StateFlow<GalleryNetworkState> = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = refresh()
    }

    init {
        runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
        refresh()
    }

    private fun refresh() {
        _state.value = readState()
    }

    private fun readState(): GalleryNetworkState {
        val network = connectivityManager.activeNetwork ?: return GalleryNetworkState()
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return GalleryNetworkState()
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        ) return GalleryNetworkState()
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> GalleryNetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> GalleryNetworkTransport.MOBILE
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> GalleryNetworkTransport.ETHERNET
            else -> GalleryNetworkTransport.OTHER
        }
        return GalleryNetworkState(
            connected = true,
            transport = transport,
            metered = connectivityManager.isActiveNetworkMetered
        )
    }
}

data class GalleryNetworkState(
    val connected: Boolean = false,
    val transport: GalleryNetworkTransport = GalleryNetworkTransport.OFFLINE,
    val metered: Boolean = true
)

enum class GalleryNetworkTransport { OFFLINE, WIFI, MOBILE, ETHERNET, OTHER }