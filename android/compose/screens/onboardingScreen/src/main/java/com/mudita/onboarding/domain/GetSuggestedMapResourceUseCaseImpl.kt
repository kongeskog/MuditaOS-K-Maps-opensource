package com.mudita.onboarding.domain

import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.Resource
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.maps.data.api.modelOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import net.osmand.data.LatLon
import net.osmand.map.OsmandRegions
import net.osmand.map.WorldRegion
import java.io.IOException
import javax.inject.Inject

private const val MAX_REGION_SIZE_MB = 2400.0 // 2.4 GB

class GetSuggestedMapResourceUseCaseImpl @Inject constructor(
    private val getIndexesUseCase: GetIndexesUseCase,
    private val osmandRegions: OsmandRegions,
) : GetSuggestedMapResourceUseCase {

    override suspend fun invoke(latLon: LatLon): Flow<Resource?> =
        combine(
            flowOf(determineRegionId(latLon)),
            getIndexesUseCase().map { it.modelOrNull }
        ) { regionId, indexes ->
            if (regionId == null || indexes == null) return@combine null
            val resource = findResourceById(indexes, regionId)
            if (resource is ResourceGroup) {
                val prioritizedDownloads = resource.allDownloadItems.moveToFront(regionId)
                ResourceGroup(
                    id = resource.id,
                    name = resource.name,
                    individualDownloadItems = prioritizedDownloads,
                    parents = resource.parents,
                )
            } else resource
        }

    private fun determineRegionId(latLon: LatLon): String? {
        return try {
            val regions = osmandRegions.getWorldRegionsAt(latLon)
            getLeafRegion(regions)?.regionFullName
        } catch (_: IOException) {
            null
        }
    }

    private fun getLeafRegion(regions: List<WorldRegion>?): WorldRegion? =
        regions?.firstOrNull { it.subregions.isEmpty() && it.regionFullName != null }
            ?: regions?.firstOrNull { it.regionFullName != null }

    private fun findResourceById(root: ResourceGroup, regionId: String): Resource? {
        if (root.isSingleCountry) {
            val matchingItem = root.allDownloadItems.firstOrNull { it.id == regionId }
            if (matchingItem != null) {
                return if (root.allDownloadItems.sumOf { it.getSizeAsMB() } <= MAX_REGION_SIZE_MB) {
                    root
                } else {
                    root.groups.firstOrNull { group -> group.allDownloadItems.any { it.id == regionId } }?.let {
                        return it
                    }
                    root.allDownloadItems.firstOrNull { it.id == regionId }?.let { return it }
                }
            }
        } else {
            root.individualDownloadItems.firstOrNull { it.id == regionId }?.let { return it }
        }

        for (group in root.groups) {
            findResourceById(group, regionId)?.let { return it }
        }

        return null
    }

    private fun List<DownloadItem>.moveToFront(regionId: String): List<DownloadItem> {
        val index = indexOfFirst { it.id == regionId }
        if (index <= 0) return this
        return listOf(this[index]) + this.take(index) + this.drop(index + 1)
    }
}
