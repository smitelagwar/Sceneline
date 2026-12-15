package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Abstraction over device network availability so online-only features (such as A3 YouTube)
 * degrade gracefully offline and remain deterministically testable.
 */
interface NetworkStatusProvider {
    val isOnline: StateFlow<Boolean>
    fun checkNow(): Boolean
    fun isUnmeteredWifiNow(): Boolean = checkNow()
}

class AndroidNetworkConnectivityMonitor(
    context: Context,
) : NetworkStatusProvider {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(readCurrentOnlineState())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
        }

        override fun onLost(network: Network) {
            // Re-evaluate against activeNetwork rather than assuming the lost interface was the only one
            _isOnline.value = readCurrentOnlineState()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                _isOnline.value = true
            } else {
                _isOnline.value = readCurrentOnlineState()
            }
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    override fun checkNow(): Boolean {
        val online = readCurrentOnlineState()
        _isOnline.value = online
        return online
    }

    override fun isUnmeteredWifiNow(): Boolean = runCatching {
        val cm = connectivityManager ?: return@runCatching false
        val active = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    private fun readCurrentOnlineState(): Boolean = runCatching {
        val cm = connectivityManager ?: return@runCatching true
        val active = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
        // Accept ANY transport (Wi-Fi, 5G/Cellular, VPN, Ethernet, USB/BT tethering) that provides INTERNET
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}
