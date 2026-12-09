package com.mudita.requiredmaps.usecase

import com.mudita.download.repository.DownloadRepository
import com.mudita.download.repository.models.DownloadItem
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.maps.data.api.Resource
import com.mudita.maps.data.api.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

class GetRequiredMapsUseCase @Inject constructor(
    private val missingMaps: List<String>,
    private val downloadRepository: DownloadRepository,
    private val networkManager: NetworkManager
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<Resource<List<DownloadItem>>> =
        networkManager
            .networkStatus
            .distinctUntilChanged()
            .flatMapLatest { downloadRepository.getIndexesList() }
            .map { resource ->
                resource.map { resourceGroup ->
                    resourceGroup.allDownloadItems.filter { downloadItem ->
                        missingMaps.contains(downloadItem.getBasename())
                    }
                }
            }
            .onStart { emit(Resource.Loading()) }
            .flowOn(Dispatchers.Default)
}
