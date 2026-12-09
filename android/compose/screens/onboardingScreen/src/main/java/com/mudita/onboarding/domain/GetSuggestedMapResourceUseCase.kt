package com.mudita.onboarding.domain

import com.mudita.download.repository.models.Resource
import kotlinx.coroutines.flow.Flow
import net.osmand.data.LatLon

interface GetSuggestedMapResourceUseCase {
    suspend operator fun invoke(latLon: LatLon): Flow<Resource?>
}
