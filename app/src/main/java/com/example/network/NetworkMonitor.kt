package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

@Immutable
data class NetworkState(
    val isOnline: Boolean = true,
    val isSlowOrMetered: Boolean = false,
)

/**
 * Observes network connectivity and bandwidth/meteredness via
 * [ConnectivityManager.NetworkCallback] without requiring phone-state permissions.
 *
 * Call [unregister] from onDestroy / onCleared to guarantee callback cleanup.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val isRegistered = AtomicBoolean(false)

    private val _state = MutableStateFlow(currentNetworkState())
    val state: StateFlow<NetworkState> = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _state.value = currentNetworkState()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            _state.value = evaluateCapabilities(networkCapabilities)
        }

        override fun onLost(network: Network) {
            _state.value = currentNetworkState()
        }

        override fun onUnavailable() {
            _state.value = NetworkState(isOnline = false, isSlowOrMetered = false)
        }
    }

    fun register() {
        val cm = connectivityManager ?: return
        if (isRegistered.compareAndSet(false, true)) {
            _state.value = currentNetworkState()
            runCatching {
                cm.registerDefaultNetworkCallback(callback)
            }.onFailure {
                isRegistered.set(false)
            }
        }
    }

    fun unregister() {
        val cm = connectivityManager ?: return
        if (isRegistered.compareAndSet(true, false)) {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    fun isCurrentlyOnline(): Boolean = currentNetworkState().isOnline

    fun currentNetworkState(): NetworkState {
        val cm = connectivityManager ?: return NetworkState(isOnline = true, isSlowOrMetered = false)
        val network = runCatching { cm.activeNetwork }.getOrNull()
            ?: return NetworkState(isOnline = false, isSlowOrMetered = false)
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
            ?: return NetworkState(isOnline = false, isSlowOrMetered = false)
        return evaluateCapabilities(caps)
    }

    private fun evaluateCapabilities(caps: NetworkCapabilities): NetworkState {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!hasInternet) {
            return NetworkState(isOnline = false, isSlowOrMetered = false)
        }

        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            (connectivityManager?.isActiveNetworkMetered == true)
        val downstreamKbps = caps.linkDownstreamBandwidthKbps
        val isLowBandwidth = downstreamKbps in 1 until SLOW_DOWNSTREAM_THRESHOLD_KBPS
        return NetworkState(
            isOnline = true,
            isSlowOrMetered = isMetered || isLowBandwidth,
        )
    }

    companion object {
        /** Treat connections below ~1.5 Mbps (typical 2G/3G or congested links) as slow. */
        private const val SLOW_DOWNSTREAM_THRESHOLD_KBPS = 1_500
    }
}
