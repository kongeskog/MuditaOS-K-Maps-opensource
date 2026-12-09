package com.mudita.download.repository

import app.cash.turbine.test
import com.mudita.download.domain.DownloadingStatePublisher
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadQueueModel
import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.ui.DownloadViewModel
import com.mudita.map.common.region.GetRegionsIndexedEvents
import com.mudita.map.common.utils.memory.MemoryManager
import net.osmand.map.OsmandRegions
import net.osmand.map.WorldRegion
import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.maps.data.api.DownloadApiService
import com.mudita.maps.data.api.Resource
import com.mudita.maps.data.api.dtos.MapResponseType
import com.mudita.maps.data.db.dao.DownloadsDao
import com.mudita.maps.data.db.entity.DownloadEntity
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import retrofit2.Response
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class DownloadRepositoryImplTest {

    @MockK
    private lateinit var downloadApiService: DownloadApiService

    @MockK
    private lateinit var downloadsDao: DownloadsDao

    @MockK
    private lateinit var networkManager: NetworkManager

    @MockK
    private lateinit var memoryManager: MemoryManager

    @MockK
    private lateinit var downloadingStatePublisher: DownloadingStatePublisher

    @MockK
    private lateinit var getRegionsIndexedEvents: GetRegionsIndexedEvents

    @MockK(relaxed = true)
    private lateinit var osmandRegions: OsmandRegions

    private val testCoroutineScheduler = TestCoroutineScheduler()

    private lateinit var downloadRepository: DownloadRepository

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.Available)
        every { getRegionsIndexedEvents() } returns flowOf(Unit)
        downloadRepository = DownloadRepositoryImpl(
            downloadApiService = downloadApiService,
            downloadsDao = downloadsDao,
            networkManager = networkManager,
            memoryManager = memoryManager,
            downloadingStatePublisher = downloadingStatePublisher,
            getRegionsIndexedEvents = getRegionsIndexedEvents,
            osmandRegions = osmandRegions,
        )
    }

    @AfterEach
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Given there is a download queue, when getDownloadsQueue is called, then should call dao method and return success result`() = runTest {
        // Given
        coEvery { downloadsDao.getDownloadsQueue() } returns listOf(DOWNLOAD_ENTITY)

        // When
        val result = downloadRepository.getDownloadsQueue()

        // Then
        assertTrue(result.isSuccess)
        assertEquals(listOf(DOWNLOAD_QUEUE_MODEL), result.getOrNull())
        coVerify { downloadsDao.getDownloadsQueue() }
    }

    @Test
    fun `Given error getting download queue, when getDownloadsQueue is called, then should return failed result`() = runTest {
        // Given
        coEvery { downloadsDao.getDownloadsQueue() } throws IOException()

        // When
        val result = downloadRepository.getDownloadsQueue()

        // Then
        assertTrue(result.isFailure)
        coVerify { downloadsDao.getDownloadsQueue() }
    }

    @Test
    fun `Given file name, when deleteFromDownloadsDb is called, then should call dao method and return success result`() = runTest {
        // Given
        coJustRun { downloadsDao.deleteFromDownloads(any()) }

        // When
        val result = downloadRepository.deleteFromDownloadsDb(FILE_NAME)

        // Then
        assertTrue(result.isSuccess)
        coVerify { downloadsDao.deleteFromDownloads(FILE_NAME) }
    }

    @Test
    fun `Given file name and dao error, when deleteFromDownloadsDb is called, then should return failed result`() = runTest {
        // Given
        coEvery { downloadsDao.deleteFromDownloads(any()) } throws IOException()

        // When
        val result = downloadRepository.deleteFromDownloadsDb(FILE_NAME)

        // Then
        assertTrue(result.isFailure)
        coVerify { downloadsDao.deleteFromDownloads(FILE_NAME) }
    }

    @Test
    fun `Given download queue model, when addToDownloadsDb is called, then should call dao method and return success result`() = runTest {
        // Given
        coJustRun { downloadsDao.addDownload(any()) }

        // When
        val result = downloadRepository.addToDownloadsDb(DOWNLOAD_QUEUE_MODEL)

        // Then
        assertTrue(result.isSuccess)
        coVerify { downloadsDao.addDownload(DOWNLOAD_ENTITY) }
    }

    @Test
    fun `Given download queue model and dao error, when addToDownloadsDb is called, then should return failed result`() = runTest {
        // Given
        coEvery { downloadsDao.addDownload(any()) } throws IOException()

        // When
        val result = downloadRepository.addToDownloadsDb(DOWNLOAD_QUEUE_MODEL)

        // Then
        assertTrue(result.isFailure)
        coVerify { downloadsDao.addDownload(DOWNLOAD_ENTITY) }
    }

    @Test
    fun `When clearDownloadsDb is called, then should call dao method and return success result`() = runTest {
        // Given
        coJustRun { downloadsDao.clearDownloadsQueue() }

        // When
        val result = downloadRepository.clearDownloadsDb()

        // Then
        assertTrue(result.isSuccess)
        coVerify { downloadsDao.clearDownloadsQueue() }
    }

    @Test
    fun `Given dao error, when clearDownloadsDb is called, then should return failed result`() = runTest {
        // Given
        coEvery { downloadsDao.clearDownloadsQueue() } throws IOException()

        // When
        val result = downloadRepository.clearDownloadsDb()

        // Then
        assertTrue(result.isFailure)
        coVerify { downloadsDao.clearDownloadsQueue() }
    }

    @Test
    fun `Given download item, when deleteMap is called, then should call dao method`() = runTest {
        // Given
        coJustRun { downloadsDao.deleteFromDownloads(any()) }

        // When
        downloadRepository.deleteMap(DOWNLOAD_ITEM)

        // Then
        coVerify { downloadsDao.deleteFromDownloads(DOWNLOAD_ITEM.fileName) }
    }

    @Test
    fun `Given local index, when deleteMap is called, then should remove file`() = runTest {
        // Given
        coJustRun { downloadsDao.deleteFromDownloads(any()) }
        val file: File = mockk() {
            every { length() } returns 12345L
            every { name } returns FILE_NAME
            every { isDirectory } returns false
            every { delete() } returns true
        }
        val localIndex = LocalIndex(
            type = DownloadViewModel.LocalIndexType.MAP_DATA,
            file = file,
            parentName = ""
        )

        // When
        downloadRepository.deleteMap(localIndex)

        // Then
        verify { file.delete() }
        coVerify(exactly = 0) { downloadsDao.deleteFromDownloads(FILE_NAME) }
    }

    @Test
    fun `Given an item not downloaded, when setDownloadedFiles is called with the file, then getIndexesList should emit updated downloaded state`() = runTest {
        // Given
        val mapDto = MapResponseType.MapDto(
            regionId = DOWNLOAD_ITEM.id,
            size = DOWNLOAD_ITEM.size,
            targetSize = DOWNLOAD_ITEM.targetSize,
            fileName = DOWNLOAD_ITEM.fileName,
            timestamp = "2023-01-01T00:00:00"
        )
        coEvery { downloadApiService.getIndexesList() } returns Response.success(listOf(mapDto))

        downloadRepository.getIndexesList().test {
            // Initial emission: item not yet downloaded
            val initial = awaitItem() as Resource.Success
            val initialItem = initial.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }
            assertFalse(initialItem.downloaded)

            // When
            downloadRepository.setDownloadedFiles(mapOf(initialItem.getBasename() to File("${initialItem.getBasename()}.obf")))

            // Then: next emission reflects updated downloaded state
            val updated = awaitItem() as Resource.Success
            val updatedItem = updated.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }
            assertTrue(updatedItem.downloaded)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given an item already downloaded, when setDownloadedFiles is called with empty map, then getIndexesList should emit updated downloaded state`() = runTest {
        // Given
        val mapDto = MapResponseType.MapDto(
            regionId = DOWNLOAD_ITEM.id,
            size = DOWNLOAD_ITEM.size,
            targetSize = DOWNLOAD_ITEM.targetSize,
            fileName = DOWNLOAD_ITEM.fileName,
            timestamp = "2023-01-01T00:00:00"
        )
        coEvery { downloadApiService.getIndexesList() } returns Response.success(listOf(mapDto))
        downloadRepository.setDownloadedFiles(mapOf(DOWNLOAD_ITEM.getBasename() to File("${DOWNLOAD_ITEM.getBasename()}.obf")))

        downloadRepository.getIndexesList().test {
            // Initial emission: item is downloaded
            val initial = awaitItem() as Resource.Success
            val initialItem = initial.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }
            assertTrue(initialItem.downloaded)

            // When
            downloadRepository.setDownloadedFiles(emptyMap())

            // Then: next emission reflects updated downloaded state
            val updated = awaitItem() as Resource.Success
            val updatedItem = updated.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }
            assertFalse(updatedItem.downloaded)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given regions re-indexed, when getRegionsIndexedEvents emits again, then getIndexesList should re-map and emit updated names`() = runTest {
        // Given
        val regionsEvents = MutableSharedFlow<Unit>()
        every { getRegionsIndexedEvents() } returns regionsEvents

        val mapDto = MapResponseType.MapDto(
            regionId = DOWNLOAD_ITEM.id,
            size = DOWNLOAD_ITEM.size,
            targetSize = DOWNLOAD_ITEM.targetSize,
            fileName = DOWNLOAD_ITEM.fileName,
            timestamp = "2023-01-01T00:00:00"
        )
        coEvery { downloadApiService.getIndexesList() } returns Response.success(listOf(mapDto))

        val firstRegion = mockk<WorldRegion>(relaxed = true) {
            every { localeName } returns "Name Before Locale Change"
        }
        val secondRegion = mockk<WorldRegion>(relaxed = true) {
            every { localeName } returns "Name After Locale Change"
        }
        every { osmandRegions.getRegionData(DOWNLOAD_ITEM.id) } returnsMany listOf(firstRegion, secondRegion)

        downloadRepository.getIndexesList().test {
            // Initial regions load
            regionsEvents.emit(Unit)

            // Then: first emission uses name from first regions indexing
            val first = awaitItem() as Resource.Success
            assertEquals(
                "Name Before Locale Change",
                first.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }.name
            )

            // When: regions re-indexed (e.g. locale change)
            regionsEvents.emit(Unit)

            // Then: new emission uses updated names
            val updated = awaitItem() as Resource.Success
            assertEquals(
                "Name After Locale Change",
                updated.model.allDownloadItems.first { it.fileName == DOWNLOAD_ITEM.fileName }.name
            )

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given cached indexes and regions not yet indexed, when getIndexesList is called, then cached emission waits for regions to be indexed`() = runTest {
        // Given
        val mapDto = MapResponseType.MapDto(
            regionId = DOWNLOAD_ITEM.id,
            size = DOWNLOAD_ITEM.size,
            targetSize = DOWNLOAD_ITEM.targetSize,
            fileName = DOWNLOAD_ITEM.fileName,
            timestamp = "2023-01-01T00:00:00"
        )
        coEvery { downloadApiService.getIndexesList() } returns Response.success(listOf(mapDto))

        // Pre-populate rawIndexes via a completed fetch
        downloadRepository.getIndexesList().test {
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }

        // Regions are not yet indexed
        val regionsEvents = MutableSharedFlow<Unit>()
        every { getRegionsIndexedEvents() } returns regionsEvents

        downloadRepository.getIndexesList().test {
            // No emission yet — cache path suspends until OsmandRegions finishes indexing
            expectNoEvents()

            // When: OsmandRegions finishes indexing
            regionsEvents.emit(Unit)

            // Then: cached result is emitted
            assertTrue(awaitItem() is Resource.Success)
            cancelAndIgnoreRemainingEvents()
        }
    }

    companion object {
        private const val FILE_NAME = "Poland_wielkopolskie_europe.zip"

        private val DOWNLOAD_ENTITY = DownloadEntity(
            id = "great-poland_poland",
            filename = "Poland_wielkopolskie_europe.zip",
            name = "Wielkopolskie",
            description = "163 MB",
            size = "163 MB",
            targetSize = "273 MB",
            parentName = "Poland",
            parentId = "poland_europe"
        )

        private val DOWNLOAD_QUEUE_MODEL = DownloadQueueModel(
            id = "great-poland_poland",
            name = "Wielkopolskie",
            description = "163 MB",
            filename = "Poland_wielkopolskie_europe.zip",
            size = "163 MB",
            targetSize = "273 MB",
            parentName = "Poland",
            parentId = "poland_europe"
        )

        private val DOWNLOAD_ITEM = DownloadItem(
            id= "great-poland_poland",
            name = "Wielkopolskie",
            description = "163 MB",
            fileName = "Poland_wielkopolskie_europe.zip",
            size = "163 MB",
            targetSize = "273 MB",
            downloaded = false,
            parentId = "poland_europe"
        )
    }
}
