package com.mudita.download.utils

import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

class DownloadNetworkMonitor @Inject constructor(
    private val networkManager: NetworkManager,
) {
    private var awaitNetworkJob: Job? = null

    fun checkOnlyWiFiNotAvailable(coroutineScope: CoroutineScope, onReDownload: () -> Unit): Boolean =
        (networkManager.downloadsNetworkStatus.value == DownloadsNetworkStatus.WifiRequired).also {
            if (it) {
                awaitNetworkJob?.cancel()
                awaitNetworkJob = coroutineScope.launch {
                    networkManager.awaitDownloadsNetworkAvailable()
                    onReDownload()
                }
            }
        }

    fun cancel() {
        awaitNetworkJob?.cancel()
        awaitNetworkJob = null
    }

}
