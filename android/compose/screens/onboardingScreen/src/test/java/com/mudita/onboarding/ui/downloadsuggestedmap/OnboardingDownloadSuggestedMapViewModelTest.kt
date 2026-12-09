package com.mudita.onboarding.ui.downloadsuggestedmap

import app.cash.turbine.test
import com.mudita.download.domain.CancelDownloadUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadRegions
import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.repository.models.MapFile
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.download.ui.Action
import com.mudita.download.ui.DownloadViewModel
import com.mudita.download.utils.DownloadNetworkMonitor
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.GetDownloadErrorNotificationUseCase
import com.mudita.map.common.download.GetDownloadProgressUseCase
import com.mudita.map.common.download.GetDownloadingStateUseCase
import com.mudita.map.common.maps.GetCurrentLocationUseCase
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.map.common.utils.network.NetworkStatus
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import com.mudita.onboarding.domain.GetDownloadedMapFilesUseCase
import com.mudita.onboarding.domain.GetSuggestedMapResourceUseCase
import com.mudita.onboarding.ui.downloadsuggestedmap.OnboardingDownloadSuggestedMapAction.NavigateToDownloadMapManually
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.osmand.Location
import net.osmand.data.LatLon
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class OnboardingDownloadSuggestedMapViewModelTest {

    @MockK
    private lateinit var getDownloadingStateUseCase: GetDownloadingStateUseCase

    @MockK
    private lateinit var getDownloadProgressUseCase: GetDownloadProgressUseCase

    @MockK
    private lateinit var cancelDownloadUseCase: CancelDownloadUseCase

    @MockK
    private lateinit var getCurrentLocationUseCase: GetCurrentLocationUseCase

    @MockK
    private lateinit var getSuggestedMapResourceUseCase: GetSuggestedMapResourceUseCase

    @MockK
    private lateinit var getDownloadedMapFilesUseCase: GetDownloadedMapFilesUseCase

    @MockK
    private lateinit var memoryManager: MemoryManager

    @MockK
    private lateinit var networkManager: NetworkManager

    @MockK(relaxed = true)
    private lateinit var downloadNetworkMonitor: DownloadNetworkMonitor

    private lateinit var networkStatusFlow: MutableStateFlow<NetworkStatus>

    @MockK
    private lateinit var getDownloadErrorNotificationUseCase: GetDownloadErrorNotificationUseCase

    @MockK
    private lateinit var offlineModeStatusObserver: OfflineModeStatusObserver

    private val testCoroutineScheduler = TestCoroutineScheduler()
    private val dummyLocation = Location("", 0.0, 0.0)
    private val dummySuggestedDownloadItem = DownloadItem(
        id = "europe_poland",
        name = "Poland",
        description = "297 MB",
        fileName = "Poland_europe.zip",
        size = "297 MB",
        targetSize = "479 MB",
        downloaded = false
    )
    val dummyDownloadedItems = setOf<MapFile>(createLocalIndex("Poland_europe"))

    private lateinit var viewModel: OnboardingDownloadSuggestedMapViewModel

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        networkStatusFlow = MutableStateFlow(NetworkStatus.Available)
        every { networkManager.networkStatus } returns networkStatusFlow
        every { offlineModeStatusObserver.offlineModeEnabled() } returns flowOf(false)
    }

    @AfterEach
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Given location is null, when view model is initialized, then NavigateToDownloadMapManually action is emitted`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns null

        // When
        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))

        // Then
        viewModel.action.test {
            val action = awaitItem()
            assertEquals(NavigateToDownloadMapManually, action)
        }
    }

    @Test
    fun `Given offline mode is enabled initially, when view model is initialized, then suggested map lookup waits until offline mode is disabled`() =
        runTest {
            // Given
            val offlineModeEnabledFlow = MutableStateFlow(true)
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeEnabledFlow
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
            testCoroutineScheduler.advanceUntilIdle()

            // Then
            coVerify(exactly = 0) { getCurrentLocationUseCase() }
            coVerify(exactly = 0) { getSuggestedMapResourceUseCase(any()) }

            offlineModeEnabledFlow.value = false
            testCoroutineScheduler.advanceUntilIdle()

            coVerify(exactly = 1) { getCurrentLocationUseCase() }
            coVerify(exactly = 1) { getSuggestedMapResourceUseCase(latLon) }

            viewModel.state.test {
                assertFalse(awaitItem().contentType is ContentType.NoNetwork)
            }
        }

    @Test
    fun `Given offline mode is disabled and network is unavailable initially, when view model is initialized, then suggested map lookup waits until network is available`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        networkStatusFlow.value = NetworkStatus.Unavailable
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        coVerify(exactly = 0) { getCurrentLocationUseCase() }
        coVerify(exactly = 0) { getSuggestedMapResourceUseCase(any()) }
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(ContentType.NoNetwork, state.contentType)
            assertNull(state.item)
        }

        networkStatusFlow.value = NetworkStatus.Available
        testCoroutineScheduler.advanceUntilIdle()

        coVerify(exactly = 1) { getCurrentLocationUseCase() }
        coVerify(exactly = 1) { getSuggestedMapResourceUseCase(latLon) }
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(ContentType.Default, state.contentType)
            assertNotNull(state.item)
        }
    }

    @Test
    fun `Given offline mode is disabled and network is unavailable initially, when offline mode is enabled, snackbar is emitted and Default content type is set`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(false)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        networkStatusFlow.value = NetworkStatus.Unavailable
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()

        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        // When / Then
        offlineModeFlow.value = true
        testCoroutineScheduler.advanceUntilIdle()
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(ContentType.Default, state.contentType)
            assertNull(state.item)
        }
    }

    @Test
    fun `Given offline mode is disabled and network is unavailable initially, when offline mode is disabled and again enabled, NoNetwork content type isn't shown back`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(false)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        networkStatusFlow.value = NetworkStatus.Unavailable
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()

        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        // When
        offlineModeFlow.value = true
        testCoroutineScheduler.advanceUntilIdle()
        offlineModeFlow.value = false
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertNull(state.item)
            assertEquals(ContentType.Default, state.contentType)
        }
    }

    @Test
    fun `Given location is available but no suggested map found, when view model is initialized, then NavigateToDownloadMapManually action is emitted`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(null)

            // When
            viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))

            // Then
            viewModel.action.test {
                val action = awaitItem()
                assertEquals(NavigateToDownloadMapManually, action)
            }
        }

    @Test
    fun `Given exception occurs during initialization, when view model is initialized, then NavigateToDownloadMapManually action is emitted`() =
        runTest {
            // Given
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } throws RuntimeException("Location error")

            // When
            viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))

            // Then
            viewModel.action.test {
                val action = awaitItem()
                assertEquals(NavigateToDownloadMapManually, action)
            }
        }


    @Test
    fun `Given location is available and suggested map is found, state contains the suggested map item and IDLE step`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel()

            // Then
            viewModel.state.test {
                val state = awaitItem()
                assertNotNull(state.item)
                assertEquals("Poland", state.item?.name)
                assertEquals(297.0, state.item?.totalSize)
                assertEquals(dummySuggestedDownloadItem, state.item?.downloadable)
                assertEquals(Step.IDLE, state.step)
            }
        }

    @Test
    fun `Given DownloadItem is in downloaded map files, step is FINISHED`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns dummyDownloadedItems
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(Step.FINISHED, state.step)
        }
    }

    @Test
    fun `Given DownloadItem is downloaded, step is FINISHED`() = runTest {
        // Given
        val downloadedItem = dummySuggestedDownloadItem.copy(downloaded = true)
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(downloadedItem)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(Step.FINISHED, state.step)
        }
    }

    @Test
    fun `Given downloading state is Downloading, step is IN_PROGRESS`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val downloadingStateMap = mapOf(dummySuggestedDownloadItem.id to DownloadingState.Downloading)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(downloadingStateMap)
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(Step.IN_PROGRESS, state.step)
            assertEquals(DownloadingState.Downloading, state.downloadingState)
        }
    }

    @Test
    fun `Given downloading state is Queued, step is IN_PROGRESS`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val downloadingStateMap = mapOf(dummySuggestedDownloadItem.id to DownloadingState.Queued)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(downloadingStateMap)
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(Step.IN_PROGRESS, state.step)
            assertEquals(DownloadingState.Queued, state.downloadingState)
        }
    }

    @Test
    fun `Given DownloadRegions with some regions already downloaded, then step is IDLE and only non-downloaded regions are included`() =
        runTest {
            // Given
            val region1 = DownloadItem(
                id = "region_1",
                name = "Region1",
                description = "100 MB",
                fileName = "Region1_europe.zip",
                size = "100 MB",
                targetSize = "150 MB",
            )
            val region2 = DownloadItem(
                id = "region_2",
                name = "Region2",
                description = "200 MB",
                fileName = "Region2_europe.zip",
                size = "200 MB",
                targetSize = "300 MB",
            )
            val downloadRegions = ResourceGroup(
                id = "regions_id",
                name = "Regions",
                individualDownloadItems = listOf(region1, region2)
            )
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns setOf<MapFile>(createLocalIndex("Region1_europe"))
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(downloadRegions)

            // When
            viewModel = initViewModel()

            // Then
            viewModel.state.test {
                val state = awaitItem()
                assertEquals(Step.IDLE, state.step)
                val updatedRegions = (state.item?.downloadable as? DownloadRegions)?.regions
                assertEquals(1, updatedRegions?.size)
                assertEquals(region2, updatedRegions?.first())
            }
        }

    @Test
    fun `Given DownloadRegions with regions already downloaded, then step is FINISHED with already downloaded total size`() = runTest {
        // Given
        val region1 = DownloadItem(
            id = "region_1",
            name = "Region1",
            description = "100 MB",
            fileName = "Region1_europe.zip",
            size = "100 MB",
            targetSize = "150 MB",
        )
        val region2 = DownloadItem(
            id = "region_2",
            name = "Region2",
            description = "200 MB",
            fileName = "Region2_europe.zip",
            size = "200 MB",
            targetSize = "300 MB",
        )
        val downloadRegions = ResourceGroup(
            id = "regions_id",
            name = "Regions",
            individualDownloadItems = listOf(region1, region2)
        )
        val downloadedItems = setOf<MapFile>(createLocalIndex("Region1_europe"), createLocalIndex("Region2_europe"))
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns downloadedItems
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(downloadRegions)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals("Regions", state.item?.name)
            assertEquals(300.0, state.item?.totalSize)
            assertEquals(Step.FINISHED, state.step)
        }
    }

    @Test
    fun `Given download progress is available, state contains download progress`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val downloadProgress = DownloadProgress(fraction = 0.5, remainingSeconds = 60.0)
        val downloadProgressMap = mapOf(dummySuggestedDownloadItem.id to downloadProgress)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(downloadProgressMap)
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(downloadProgress, state.downloadProgress)
        }
    }

    @Test
    fun `Given downloading state updates, when downloading state flow emits new value, then state is updated`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            val downloadingStateFlow = MutableStateFlow<Map<String, DownloadingState>>(emptyMap())
            every { getDownloadingStateUseCase() } returns downloadingStateFlow
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel()

            // Then
            viewModel.state.test {
                val initialState = awaitItem()
                assertEquals(Step.IDLE, initialState.step)

                downloadingStateFlow.value = mapOf(dummySuggestedDownloadItem.id to DownloadingState.Downloading)

                val updatedState = awaitItem()
                assertEquals(Step.IN_PROGRESS, updatedState.step)
                assertEquals(DownloadingState.Downloading, updatedState.downloadingState)
            }
        }

    @Test
    fun `Given startDownload is called, when item is null, then no action is emitted`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns null

        // When
        viewModel = initViewModel()
        viewModel.downloadAction.test {
            viewModel.state.test { awaitItem() }
            viewModel.startDownload()

            // Then
            expectNoEvents()
        }
    }

    @Test
    fun `Given startDownload is called, when item exists and has enough memory, then Action Download is emitted`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.downloadAction.test {
            viewModel.state.test { awaitItem() }
            viewModel.startDownload()

            // Then
            val action = awaitItem()
            assertEquals(Action.Download(dummySuggestedDownloadItem), action)
        }
    }

    @Test
    fun `Given startDownload is called and only WiFi is not available, then NoWifiConnection dialog is shown and no download action is emitted`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            every { downloadNetworkMonitor.checkOnlyWiFiNotAvailable(any(), any()) } returns true
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel()
            viewModel.downloadAction.test {
                viewModel.state.test {
                    awaitItem()
                    viewModel.startDownload()

                    // Then
                    val updatedState = awaitItem()
                    assertEquals(DialogType.NoWifiConnection, updatedState.dialog)
                }
                expectNoEvents()
            }
        }

    @Test
    fun `Given only WiFi not available, when monitor callback is invoked, then dialog is cleared and download action is emitted`() =
        runTest {
            // Given
            var reDownloadCallback: (() -> Unit)? = null
            var checkCallbackCalled = 0
            every { downloadNetworkMonitor.checkOnlyWiFiNotAvailable(any(), any()) } answers {
                reDownloadCallback = secondArg()
                checkCallbackCalled += 1
                checkCallbackCalled == 1
            }
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            every { memoryManager.hasEnoughSpace(any()) } returns true
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel()
            viewModel.downloadAction.test {
                viewModel.state.test {
                    awaitItem()
                    viewModel.startDownload()
                    assertEquals(DialogType.NoWifiConnection, awaitItem().dialog)
                    assertNotNull(reDownloadCallback)
                    reDownloadCallback?.invoke()

                    // Then
                    assertNull(awaitItem().dialog)
                }
                assertEquals(Action.Download(dummySuggestedDownloadItem), awaitItem())
            }
        }

    @Test
    fun `Given startDownload is called, but not enough memory, then MemoryError dialog is shown and no action is emitted`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        every { memoryManager.hasEnoughSpace(any()) } returns false
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.downloadAction.test {
            viewModel.state.test {
                awaitItem()
                viewModel.startDownload()

                // Then
                val state = awaitItem()
                assertEquals(DialogType.MemoryError, state.dialog)
            }
            expectNoEvents()
        }
    }

    @Test
    fun `Given startDownload is called when network is unavailable, then NoNetworkConnection dialog is shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        networkStatusFlow.value = NetworkStatus.Unavailable

        viewModel.state.test {
            awaitItem()
            viewModel.startDownload()

            // Then
            val state = awaitItem()
            assertEquals(DialogType.NoNetworkConnection, state.dialog)
        }
    }

    @Test
    fun `Given cancelDownload is called, when item is null, then cancelDownloadUseCase is not called`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns null

        // When
        viewModel = initViewModel()
        viewModel.state.test { awaitItem() }
        viewModel.cancelDownload()

        // Then
        coVerify(exactly = 0) { cancelDownloadUseCase() }
    }

    @Test
    fun `Given cancelDownload is called, when item exists, then Action CancelDownload is emitted and cancelDownloadUseCase is called`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)
            coEvery { cancelDownloadUseCase() } returns Unit

            // When
            viewModel = initViewModel()
            viewModel.downloadAction.test {
                viewModel.state.test { awaitItem() }
                viewModel.cancelDownload()

                // Then
                val action = awaitItem()
                assertEquals(Action.CancelDownload(dummySuggestedDownloadItem), action)
            }
            coVerify(exactly = 1) { cancelDownloadUseCase() }
        }

    @Test
    fun `Given onSkipClicked is called, state contains SkipSetup dialog`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(any()) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.onSkipClicked()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(DialogType.SkipSetup, state.dialog)
        }
    }

    @Test
    fun `Given onDialogDismissed is called, state contains null dialog`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(any()) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.onDialogDismissed()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertNull(state.dialog)
        }
    }

    @Test
    fun `Given NoWifiConnection dialog is visible, when onDialogDismissed is called, then monitor is cancelled and dialog is cleared`() =
        runTest {
            // Given
            val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
            every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
            every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
            every { getDownloadErrorNotificationUseCase() } returns flowOf()
            every { downloadNetworkMonitor.checkOnlyWiFiNotAvailable(any(), any()) } returns true
            coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
            coEvery { getCurrentLocationUseCase() } returns dummyLocation
            coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

            // When
            viewModel = initViewModel()
            viewModel.state.test {
                awaitItem()
                viewModel.startDownload()
                assertEquals(DialogType.NoWifiConnection, awaitItem().dialog)

                viewModel.onDialogDismissed()

                // Then
                val dismissedState = awaitItem()
                assertNull(dismissedState.dialog)
            }
            verify(exactly = 1) { downloadNetworkMonitor.cancel() }
        }

    @Test
    fun `Given onBackPressed is called when dialog is null, state contains SkipSetup dialog`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(any()) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            assertNull(awaitItem().dialog)
            viewModel.onBackPressed()

            // Then
            assertEquals(DialogType.SkipSetup, awaitItem().dialog)
        }
    }

    @Test
    fun `Given onBackPressed is called when dialog is visible, state contains null dialog`() = runTest {
        // Given
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(any()) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.onSkipClicked()
        viewModel.state.test {
            assertEquals(DialogType.SkipSetup, awaitItem().dialog)
            viewModel.onBackPressed()

            // Then
            assertNull(awaitItem().dialog)
        }
    }

    @Test
    fun `Given observeDownloadErrors collects MemoryNotEnough error, then MemoryError dialog is shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val errorFlow = MutableSharedFlow<Pair<String, DownloadingState.ErrorState?>>()
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns errorFlow
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            awaitItem()
            errorFlow.emit(dummySuggestedDownloadItem.id to DownloadingState.ErrorState.MemoryNotEnough)

            // Then
            val state = awaitItem()
            assertEquals(DialogType.MemoryError, state.dialog)
        }
    }

    @Test
    fun `Given observeDownloadErrors collects MemoryNotEnough error for different item, then dialog is not shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val errorFlow = MutableSharedFlow<Pair<String, DownloadingState.ErrorState?>>()
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns errorFlow
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            val initialState = awaitItem()
            errorFlow.emit("different_item_id" to DownloadingState.ErrorState.MemoryNotEnough)

            // Then
            assertEquals(null, initialState.dialog)
            expectNoEvents()
        }
    }

    @Test
    fun `Given observeDownloadErrors collects IoError, then MemoryError dialog is shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val errorFlow = MutableSharedFlow<Pair<String, DownloadingState.ErrorState?>>()
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns errorFlow
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            awaitItem()
            errorFlow.emit(dummySuggestedDownloadItem.id to DownloadingState.ErrorState.IoError)

            // Then
            val state = awaitItem()
            assertEquals(DialogType.MemoryError, state.dialog)
        }
    }

    @Test
    fun `Given observeDownloadErrors collects InternetConnectionError and offline mode is disabled, then DownloadInterrupted dialog is shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val errorFlow = MutableSharedFlow<Pair<String, DownloadingState.ErrorState?>>()
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns errorFlow
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            awaitItem()
            errorFlow.emit(dummySuggestedDownloadItem.id to DownloadingState.ErrorState.InternetConnectionError)

            // Then
            val state = awaitItem()
            assertEquals(DialogType.DownloadInterrupted, state.dialog)
        }
    }

    @Test
    fun `Given observeDownloadErrors collects InternetConnectionError and offline mode is enabled, then dialog is not shown`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val errorFlow = MutableSharedFlow<Pair<String, DownloadingState.ErrorState?>>()
        every { offlineModeStatusObserver.offlineModeEnabled() } returns MutableStateFlow(true)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns errorFlow
        every { memoryManager.hasEnoughSpace(any()) } returns true
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        viewModel.state.test {
            val initialState = awaitItem()
            errorFlow.emit(dummySuggestedDownloadItem.id to DownloadingState.ErrorState.InternetConnectionError)

            // Then
            assertNull(initialState.dialog)
            expectNoEvents()
        }
    }

    @Test
    fun `Given content is loaded, when network becomes unavailable, nothing changes`() = runTest {
        // Given
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        // When
        viewModel = initViewModel()
        networkStatusFlow.value = NetworkStatus.Unavailable

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertNotNull(state.item)
            assertEquals(ContentType.Default, state.contentType)
        }
    }

    @Test
    fun `Given content is loaded, when offline mode toggled off with network available, item is re-fetched and shown`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(false)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        val regionBefore = dummySuggestedDownloadItem.copy(id = "europe_poland", name = "Poland")
        val regionAfter = dummySuggestedDownloadItem.copy(id = "europe_germany", name = "Germany")
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returnsMany listOf(
            flowOf(regionBefore),
            flowOf(regionAfter),
        )

        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        viewModel.state.test {
            assertEquals(regionBefore, awaitItem().item?.downloadable)
        }

        // When
        offlineModeFlow.value = true
        testCoroutineScheduler.advanceUntilIdle()
        offlineModeFlow.value = false
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(regionAfter, state.item?.downloadable)
            assertEquals(ContentType.Default, state.contentType)
        }
    }

    @Test
    fun `Given content is loaded, when offline mode toggled on and network is unavailable, card stays visible without fullscreen`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(false)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        val latLon = LatLon(dummyLocation.latitude, dummyLocation.longitude)
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()
        coEvery { getCurrentLocationUseCase() } returns dummyLocation
        coEvery { getSuggestedMapResourceUseCase(latLon) } returns flowOf(dummySuggestedDownloadItem)

        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        // When
        offlineModeFlow.value = true
        testCoroutineScheduler.advanceUntilIdle()
        networkStatusFlow.value = NetworkStatus.Unavailable
        offlineModeFlow.value = false
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.state.test {
            val state = awaitItem()
            assertNotNull(state.item)
            assertEquals(ContentType.Default, state.contentType)
        }
    }

    @Test
    fun `Given enter with offline mode enabled, when offline mode disabled with network unavailable, nothing changes`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(true)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        networkStatusFlow.value = NetworkStatus.Unavailable
        every { getDownloadingStateUseCase() } returns MutableStateFlow(emptyMap())
        every { getDownloadProgressUseCase() } returns flowOf(emptyMap())
        every { getDownloadErrorNotificationUseCase() } returns flowOf()
        coEvery { getDownloadedMapFilesUseCase() } returns emptySet()

        viewModel = initViewModel(StandardTestDispatcher(testCoroutineScheduler))
        testCoroutineScheduler.advanceUntilIdle()

        // When
        viewModel.state.test {
            val stateBefore = awaitItem()
            assertNull(stateBefore.item)
            assertEquals(ContentType.Default, stateBefore.contentType)

            offlineModeFlow.value = false

            // Then
            val stateAfter = awaitItem()
            assertNull(stateAfter.item)
            assertEquals(ContentType.Default, stateAfter.contentType)
        }
    }

    private fun createLocalIndex(basename: String): LocalIndex {
        val file = File.createTempFile(basename, ".obf")
        return LocalIndex(
            type = DownloadViewModel.LocalIndexType.MAP_DATA,
            file = file,
            parentName = ""
        )
    }

    private fun initViewModel(dispatcher: TestDispatcher = UnconfinedTestDispatcher(testCoroutineScheduler)) =
        OnboardingDownloadSuggestedMapViewModel(
            getDownloadingStateUseCase = getDownloadingStateUseCase,
            getDownloadProgressUseCase = getDownloadProgressUseCase,
            cancelDownloadUseCase = cancelDownloadUseCase,
            getCurrentLocationUseCase = getCurrentLocationUseCase,
            getSuggestedMapResourceUseCase = getSuggestedMapResourceUseCase,
            getDownloadedMapFilesUseCase = getDownloadedMapFilesUseCase,
            memoryManager = memoryManager,
            downloadNetworkMonitor = downloadNetworkMonitor,
            getDownloadErrorNotificationUseCase = getDownloadErrorNotificationUseCase,
            offlineModeStatusObserver = offlineModeStatusObserver,
            networkManager = networkManager,
            dispatcher = dispatcher,
        )
}
