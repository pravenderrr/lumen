package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class NetworkStatus(
    val isOnline: Boolean = true,
    val isWifi: Boolean = true,
    val networkEpoch: Long = 0L,
)

class ConnectivityMonitor(context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _status = MutableStateFlow(readCurrentStatus(0L))
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _status.update { prev -> readCurrentStatus(prev.networkEpoch + 1L) }
        }

        override fun onLost(network: Network) {
            _status.update { prev -> readCurrentStatus(prev.networkEpoch + 1L) }
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (network != connectivityManager.activeNetwork) return
            val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            _status.update { prev ->
                if (prev.isOnline != online || prev.isWifi != wifi) {
                    NetworkStatus(online, wifi, prev.networkEpoch + 1L)
                } else {
                    prev
                }
            }
        }
    }

    init {
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(req, callback)
        }
    }

    fun isCurrentlyOnline(): Boolean = readCurrentStatus(_status.value.networkEpoch).isOnline
    fun isCurrentlyWifi(): Boolean = readCurrentStatus(_status.value.networkEpoch).isWifi

    private fun readCurrentStatus(epoch: Long): NetworkStatus {
        return runCatching {
            val active = connectivityManager.activeNetwork
            val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
            val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
            NetworkStatus(isOnline = online, isWifi = wifi, networkEpoch = epoch)
        }.getOrDefault(NetworkStatus(isOnline = true, isWifi = true, networkEpoch = epoch))
    }

    fun unregister() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }
}
