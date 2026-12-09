package com.mudita.download.usecase

import com.mudita.download.repository.models.Downloadable
import com.mudita.download.repository.models.getFullDownloadSize
import com.mudita.download.ui.ErrorType
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import javax.inject.Inject

class CheckDownloadRestrictionsUseCase @Inject constructor(
    private val networkManager: NetworkManager,
    private val memoryManager: MemoryManager,
) {
    operator fun invoke(downloadable: Downloadable): ErrorType? = when (networkManager.downloadsNetworkStatus.value) {
        DownloadsNetworkStatus.WifiRequired -> ErrorType.WifiNetwork
        DownloadsNetworkStatus.Unavailable -> ErrorType.Network
        DownloadsNetworkStatus.Available -> {
            val hasEnoughSpace = memoryManager.hasEnoughSpace(downloadable.getFullDownloadSize())
            if (!hasEnoughSpace) ErrorType.Memory else null
        }
    }
}
