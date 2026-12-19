package com.dubtonic.app.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.dubtonic.app.core.model.NetworkType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * One point-in-time view of the active network. [validated] is the system's own "this network
 * actually reaches the internet" flag; [online] only says a network claims internet access.
 */
data class NetworkStatus(
    val online: Boolean = false,
    val validated: Boolean = false,
    val type: NetworkType = NetworkType.OTHER,
    val metered: Boolean = false,
    val vpn: Boolean = false,
)

@Singleton
class ConnectivityMonitor @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun current(): NetworkType = status().type

    fun isOnline(): Boolean = status().online

    fun status(): NetworkStatus {
        val network = manager.activeNetwork ?: return NetworkStatus()
        val capabilities = manager.getNetworkCapabilities(network) ?: return NetworkStatus()
        val type = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                NetworkType.CELLULAR
            else -> NetworkType.OTHER
        }
        return NetworkStatus(
            online = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            type = type,
            metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            vpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
        )
    }

    /**
     * Watches every network change (Wi-Fi to cellular, airplane mode, captive portal) until
     * the collector leaves. The first value is always the current state, so a subscriber can
     * render immediately instead of waiting for the next handover.
     */
    fun observe(): Flow<NetworkStatus> = callbackFlow {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(status())
            }

            override fun onLost(network: Network) {
                trySend(status())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                trySend(status())
            }

            override fun onUnavailable() {
                trySend(status())
            }
        }
        runCatching { manager.registerNetworkCallback(request, callback) }
        trySend(status())
        awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()
}
