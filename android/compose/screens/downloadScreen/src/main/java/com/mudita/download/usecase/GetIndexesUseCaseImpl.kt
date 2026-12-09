package com.mudita.download.usecase

import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.DownloadRepository
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.maps.data.api.Resource
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class GetIndexesUseCaseImpl @Inject constructor(
    private val downloadRepository: DownloadRepository,
) : GetIndexesUseCase {

    override fun invoke(): Flow<Resource<ResourceGroup>> = downloadRepository.getIndexesList()
}
