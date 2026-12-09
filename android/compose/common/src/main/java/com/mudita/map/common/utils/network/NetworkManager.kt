package com.mudita.map.common.utils.network

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface NetworkManager {
    val networkStatus: Flow<NetworkStatus>
    val downloadsNetworkStatus: StateFlow<DownloadsNetworkStatus>
    suspend fun awaitDownloadsNetworkAvailable(invalidateConnection: Boolean = false)
}

sealed class NetworkStatus {
    object Available : NetworkStatus()
    object Unavailable : NetworkStatus()
}

sealed class DownloadsNetworkStatus {
    object Available : DownloadsNetworkStatus()

    /** Physical network is reachable but the wifiOnly setting blocks cellular use. */
    object WifiRequired : DownloadsNetworkStatus()

    object Unavailable : DownloadsNetworkStatus()
}
