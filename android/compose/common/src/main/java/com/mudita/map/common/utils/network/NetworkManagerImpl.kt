package com.mudita.map.common.utils.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import com.mudita.map.common.di.ApplicationScope
import com.mudita.map.common.sharedPrefs.SettingsPreference
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

class NetworkManagerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val appScope: CoroutineScope,
    settingsPreference: SettingsPreference,
) : NetworkManager {

    private val connectivityManager: ConnectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val activeCapabilities: StateFlow<NetworkCapabilities?> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(networkCapabilities)
            }

            override fun onLost(network: Network) {
                val activeNetwork = connectivityManager.activeNetwork
                if (activeNetwork == null || activeNetwork == network) {
                    trySend(null)
                }
            }
        }
        connectivityManager.registerDefaultNetworkCallback(callback)
        awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
    }.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
    )

    override val networkStatus: Flow<NetworkStatus> = activeCapabilities
        .map { capabilities -> capabilities.toNetworkStatus() }
        .distinctUntilChanged()
        .shareIn(scope = appScope, started = SharingStarted.Eagerly, replay = 1)

    override val downloadsNetworkStatus: StateFlow<DownloadsNetworkStatus> =
        combine(activeCapabilities, settingsPreference.isWifiOnlyEnabled) { capabilities, wifiOnly ->
            capabilities.toDownloadsNetworkStatus(wifiOnly)
        }.stateIn(
            scope = appScope,
            started = SharingStarted.Eagerly,
            initialValue = activeCapabilities.value.toDownloadsNetworkStatus(settingsPreference.getWifiOnlyEnabled()),
        )

    override suspend fun awaitDownloadsNetworkAvailable(invalidateConnection: Boolean) {
        if (invalidateConnection) invalidateNetworkCapability()
        downloadsNetworkStatus.first { it == DownloadsNetworkStatus.Available }
    }

    /**
     * In some situations `NET_CAPABILITY_VALIDATED` might return true even if the network is not
     * actually available. Reporting false connectivity to Android triggers a re-probe, which delivers
     * a fresh `onCapabilitiesChanged` with the actual validated state.
     */
    private fun invalidateNetworkCapability() {
        val network = connectivityManager.activeNetwork ?: return
        connectivityManager.reportNetworkConnectivity(network, false)
    }

    private fun NetworkCapabilities?.toNetworkStatus(): NetworkStatus =
        if (this?.hasCapability(NET_CAPABILITY_VALIDATED) == true) NetworkStatus.Available
        else NetworkStatus.Unavailable

    private fun NetworkCapabilities?.toDownloadsNetworkStatus(wifiOnly: Boolean): DownloadsNetworkStatus = when {
        this == null || !hasCapability(NET_CAPABILITY_VALIDATED) -> DownloadsNetworkStatus.Unavailable
        !hasTransport(TRANSPORT_WIFI) && wifiOnly -> DownloadsNetworkStatus.WifiRequired
        else -> DownloadsNetworkStatus.Available
    }
}
