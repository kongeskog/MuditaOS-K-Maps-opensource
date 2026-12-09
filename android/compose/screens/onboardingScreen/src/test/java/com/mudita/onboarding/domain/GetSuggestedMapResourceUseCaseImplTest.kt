package com.mudita.onboarding.domain

import app.cash.turbine.test
import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.maps.data.api.Resource
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.osmand.data.LatLon
import net.osmand.map.OsmandRegions
import net.osmand.map.WorldRegion
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class GetSuggestedMapResourceUseCaseImplTest {

    @MockK
    private lateinit var getIndexesUseCase: GetIndexesUseCase

    @MockK
    private lateinit var osmandRegions: OsmandRegions

    private val testCoroutineScheduler = TestCoroutineScheduler()

    private lateinit var useCase: GetSuggestedMapResourceUseCase

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        useCase = GetSuggestedMapResourceUseCaseImpl(
            getIndexesUseCase = getIndexesUseCase,
            osmandRegions = osmandRegions,
        )
    }

    @AfterEach
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Given region is in country with regions, returns corresponding download region with found region in front`() = runTest {
        val worldRegion = mockk<WorldRegion>(relaxed = true) { every { regionFullName } returns "europe_poland_lesser-poland" }
        val expected = ResourceGroup(id = poland.id, name = poland.name, individualDownloadItems = poland.individualDownloadItems.reversed())
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))
        every { osmandRegions.getWorldRegionsAt(latLon) } returns listOf(worldRegion)

        useCase(latLon).test {
            assertEquals(expected, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given region is in single-region country, returns corresponding download item`() = runTest {
        val worldRegion = mockk<WorldRegion>(relaxed = true) { every { regionFullName } returns "europe_liechtenstein" }
        val expected = liechtenstein
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))
        every { osmandRegions.getWorldRegionsAt(latLon) } returns listOf(worldRegion)

        useCase(latLon).test {
            assertEquals(expected, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given region is in a big country, returns corresponding region download item`() = runTest {
        val worldRegion = mockk<WorldRegion>(relaxed = true) { every { regionFullName } returns "northamerica_kansas" }
        val expected = kansas
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))
        every { osmandRegions.getWorldRegionsAt(latLon) } returns listOf(worldRegion)

        useCase(latLon).test {
            assertEquals(expected, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given region is in US state with subregions, returns corresponding state download region`() = runTest {
        val worldRegion = mockk<WorldRegion>(relaxed = true) { every { regionFullName } returns "northamerica_new-york_new-york-city" }
        val expected = ResourceGroup(id = newYork.id, name = newYork.name, individualDownloadItems = newYork.allDownloadItems)
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))
        every { osmandRegions.getWorldRegionsAt(latLon) } returns listOf(worldRegion)

        useCase(latLon).test {
            assertEquals(expected, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given world region lookup failed, returns null`() = runTest {
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))
        every { osmandRegions.getWorldRegionsAt(latLon) } throws IOException()

        useCase(latLon).test {
            assertNull(awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given fetching indexes failed, returns null without searching regions`() = runTest {
        every { osmandRegions.getWorldRegionsAt(latLon) } returns listOf(mockk(relaxed = true))
        every { getIndexesUseCase() } returns flowOf(Resource.Error(IOException()))

        useCase(latLon).test {
            assertNull(awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `Given region cannot be found in indexes, returns null`() = runTest {
        every { osmandRegions.getWorldRegionsAt(latLon) } throws IOException()
        every { getIndexesUseCase() } returns flowOf(Resource.Success(world))

        useCase(latLon).test {
            assertNull(awaitItem())
            awaitComplete()
        }
    }

    companion object {
        private val poland = ResourceGroup(
            id = "europe_poland",
            name = "Poland",
            groupDownloadItem = null,
            individualDownloadItems = listOf(
                DownloadItem(
                    id = "europe_poland_masovian",
                    name = "Masovian Voivodeship",
                    description = "100 MB",
                    fileName = "Poland_masovian_europe.zip",
                    size = "100 MB",
                    targetSize = "200 MB",
                ),
                DownloadItem(
                    id = "europe_poland_lesser-poland",
                    name = "Lesser Poland Voivodeship",
                    description = "100 MB",
                    fileName = "Poland_lesser-poland_europe.zip",
                    size = "100 MB",
                    targetSize = "200 MB",
                ),
            )
        )
        private val liechtenstein = DownloadItem(
            id = "europe_liechtenstein",
            name = "Liechtenstein",
            description = "100 MB",
            fileName = "Liechtenstein_europe.zip",
            size = "100 MB",
            targetSize = "200 MB",
        )
        val kansas = DownloadItem(
            id = "northamerica_kansas",
            name = "Kansas",
            description = "100 MB",
            fileName = "Us_kansas_northamerica.zip",
            size = "100 MB",
            targetSize = "200 MB",
        )
        val newYork = ResourceGroup(
            id = "northamerica_new-york",
            name = "New York",
            groupDownloadItem = DownloadItem(
                id = "northamerica_new-york",
                name = "New York",
                description = "100 MB",
                fileName = "Us_new-york_northamerica.zip",
                size = "100 MB",
                targetSize = "200 MB",
            ),
            individualDownloadItems = listOf(
                DownloadItem(
                    id = "northamerica_new-york_new-york-city",
                    name = "New York City and surroundings",
                    description = "100 MB",
                    fileName = "Us_new-york_new-york-city_northamerica.zip",
                    size = "100 MB",
                    targetSize = "200 MB",
                ),
                DownloadItem(
                    id = "northamerica_new-york_syracuse",
                    name = "Syracuse and surroundings",
                    description = "100 MB",
                    fileName = "Us_new-york_syracuse_northamerica.zip",
                    size = "100 MB",
                    targetSize = "200 MB",
                ),
            )
        )
        private val unitedStates = ResourceGroup(
            id = "northamerica_us",
            name = "United States",
            groupDownloadItem = null,
            groups = listOf(
                newYork
            ),
            individualDownloadItems = listOf(
                kansas,
                DownloadItem(
                    id = "northamerica_us_big-region",
                    name = "Dummy Big Region",
                    description = "3000 MB",
                    fileName = "Us_big_northamerica.zip",
                    size = "3000 MB",
                    targetSize = "4000 MB",
                )
            )
        )
        private val europe = ResourceGroup(
            id = "europe",
            name = "Europe",
            groupDownloadItem = null,
            groups = listOf(
                poland,
            ),
            individualDownloadItems = listOf(
                liechtenstein
            )
        )
        private val northAmerica = ResourceGroup(
            id = "northamerica",
            name = "North America",
            groupDownloadItem = null,
            groups = listOf(
                unitedStates,
            ),
            individualDownloadItems = listOf(
                DownloadItem(
                    id = "northamerica_bermuda",
                    name = "Bermuda",
                    description = "100 MB",
                    fileName = "Bermuda_northamerica.zip",
                    size = "100 MB",
                    targetSize = "200 MB",
                )
            )
        )
        private val world = ResourceGroup(
            id = "world",
            name = "World",
            groups = listOf(
                europe,
                northAmerica
            )
        )

        val latLon = LatLon(52.0, 21.0)
    }
}

