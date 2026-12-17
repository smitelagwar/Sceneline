package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real-time network speed & metering tier used to adapt video preloading budgets dynamically:
 * - [HIGH]: Fast unmetered Wi-Fi / Ethernet or high-bandwidth 5G/LTE (>= 20 Mbps) without Data Saver.
 * - [BALANCED]: Standard Wi-Fi or mid-bandwidth 4G/LTE.
 * - [DATA_SAVER]: Android Data Saver active on metered network or constrained cellular (< 5 Mbps).
 * - [OFFLINE]: No active internet capability.
 */
enum class NetworkQualityTier {
    OFFLINE,
    DATA_SAVER,
    BALANCED,
    HIGH,
}

/**
 * Abstraction over device network availability and live bandwidth quality so online-only features
 * (such as Flicks & Sahne Akışı) adapt preloading smoothly and remain deterministically testable.
 */
interface NetworkStatusProvider {
    val isOnline: StateFlow<Boolean>
    val networkQuality: StateFlow<NetworkQualityTier>
        get() = MutableStateFlow(currentNetworkQualityNow())

    fun checkNow(): Boolean
    fun isUnmeteredWifiNow(): Boolean = checkNow()
    fun currentNetworkQualityNow(): NetworkQualityTier = when {
        !checkNow() -> NetworkQualityTier.OFFLINE
        isUnmeteredWifiNow() -> NetworkQualityTier.HIGH
        else -> NetworkQualityTier.BALANCED
    }
}

class AndroidNetworkConnectivityMonitor(
    context: Context,
) : NetworkStatusProvider {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(readCurrentOnlineState())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _networkQuality = MutableStateFlow(readCurrentNetworkQuality())
    override val networkQuality: StateFlow<NetworkQualityTier> = _networkQuality.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
            _networkQuality.value = readCurrentNetworkQuality()
        }

        override fun onLost(network: Network) {
            // Re-evaluate against activeNetwork rather than assuming the lost interface was the only one
            _isOnline.value = readCurrentOnlineState()
            _networkQuality.value = readCurrentNetworkQuality()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                _isOnline.value = true
                _networkQuality.value = classifyCapabilities(networkCapabilities)
            } else {
                _isOnline.value = readCurrentOnlineState()
                _networkQuality.value = readCurrentNetworkQuality()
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
        _networkQuality.value = if (online) readCurrentNetworkQuality() else NetworkQualityTier.OFFLINE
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

    override fun currentNetworkQualityNow(): NetworkQualityTier {
        val tier = readCurrentNetworkQuality()
        _networkQuality.value = tier
        return tier
    }

    private fun readCurrentOnlineState(): Boolean = runCatching {
        val cm = connectivityManager ?: return@runCatching true
        val active = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
        // Accept ANY transport (Wi-Fi, 5G/Cellular, VPN, Ethernet, USB/BT tethering) that provides INTERNET
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun readCurrentNetworkQuality(): NetworkQualityTier = runCatching {
        val cm = connectivityManager ?: return@runCatching NetworkQualityTier.BALANCED
        val active = cm.activeNetwork ?: return@runCatching NetworkQualityTier.OFFLINE
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching NetworkQualityTier.OFFLINE
        classifyCapabilities(caps)
    }.getOrDefault(NetworkQualityTier.BALANCED)

    private fun classifyCapabilities(caps: NetworkCapabilities): NetworkQualityTier {
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkQualityTier.OFFLINE
        }
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isDataSaver = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            connectivityManager?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val downstreamKbps = caps.linkDownstreamBandwidthKbps

        return when {
            !isUnmetered && isDataSaver -> NetworkQualityTier.DATA_SAVER
            downstreamKbps in 1 until SLOW_LINK_THRESHOLD_KBPS -> NetworkQualityTier.DATA_SAVER
            isUnmetered && (downstreamKbps <= 0 || downstreamKbps >= FAST_WIFI_THRESHOLD_KBPS) -> NetworkQualityTier.HIGH
            downstreamKbps >= FAST_CELLULAR_THRESHOLD_KBPS -> NetworkQualityTier.HIGH
            else -> NetworkQualityTier.BALANCED
        }
    }

    companion object {
        private const val SLOW_LINK_THRESHOLD_KBPS = 5_000
        private const val FAST_WIFI_THRESHOLD_KBPS = 12_000
        private const val FAST_CELLULAR_THRESHOLD_KBPS = 20_000
    }
}
