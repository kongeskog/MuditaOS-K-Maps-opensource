package com.mudita.download.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.mudita.download.domain.CancelDownloadUseCase
import com.mudita.download.domain.DeleteDownloadFromDbUseCase
import com.mudita.download.domain.DeleteMapUseCase
import com.mudita.download.domain.DownloadingStatePublisher
import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.download.repository.utils.DownloadManager
import com.mudita.download.usecase.SetDownloadPausedUseCase
import com.mudita.download.utils.DownloadNetworkMonitor
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import com.mudita.map.common.navigation.Screen
import com.mudita.map.common.utils.LOADING_INDICATOR_DELAY_MS
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.map.common.utils.network.NetworkStatus
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import com.mudita.maps.data.api.Resource
import io.mockk.coJustRun
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.impl.annotations.SpyK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import net.osmand.map.OsmandRegions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class DownloadViewModelTest {

    @RelaxedMockK private lateinit var networkManager: NetworkManager
    @RelaxedMockK private lateinit var memoryManager: MemoryManager
    @RelaxedMockK private lateinit var downloadNetworkMonitor: DownloadNetworkMonitor
    @MockK private lateinit var offlineModeStatusObserver: OfflineModeStatusObserver
    private val getIndexesUseCase: GetIndexesUseCase = mockk(relaxed = true) {
        every { this@mockk.invoke() } returns flowOf(Resource.Success(allRegions))
    }
    @MockK private lateinit var deleteMapUseCase: DeleteMapUseCase
    @MockK private lateinit var deleteDownloadFromDbUseCase: DeleteDownloadFromDbUseCase
    @MockK private lateinit var cancelDownloadUseCase: CancelDownloadUseCase
    @MockK(relaxed = true) private lateinit var setDownloadPausedUseCase: SetDownloadPausedUseCase

    @MockK private lateinit var isMapUpdateAvailableUseCase: IsMapUpdateAvailableUseCase
    @MockK(relaxed = true) private lateinit var osmandRegions: OsmandRegions
    @SpyK private var downloadingStatePublisher = DownloadingStatePublisher()
    private val testCoroutineScheduler = TestCoroutineScheduler()

    private val viewModel: DownloadViewModel by lazy {
        DownloadViewModel(
            networkManager,
            memoryManager,
            downloadNetworkMonitor,
            getIndexesUseCase,
            deleteMapUseCase,
            deleteDownloadFromDbUseCase,
            cancelDownloadUseCase,
            setDownloadPausedUseCase,
            downloadingStatePublisher.getDownloadingStateUseCase,
            downloadingStatePublisher.getDownloadProgressUseCase,
            offlineModeStatusObserver,
            downloadingStatePublisher.errorNotificationUseCase,
            isMapUpdateAvailableUseCase,
            SavedStateHandle(),
            UnconfinedTestDispatcher(testCoroutineScheduler),
            osmandRegions,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
        every { downloadingStatePublisher.getDownloadProgressUseCase.invoke() } returns flowOf(emptyMap())
        every { offlineModeStatusObserver.offlineModeEnabled() } returns flowOf(false)
        every { isMapUpdateAvailableUseCase() } returns flowOf(false)
    }

    @AfterEach
    fun cleanup() {
        unmockkAll()
        Dispatchers.resetMain()
    }

    @Test
    fun `Given getIndexesUseCase returns result successfully, when view model is initialized, should get all maps`() = runTest {
        // Given
        every { getIndexesUseCase.invoke() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel // Initializes `lazy`

        // Then
        viewModel.uiState.test {
            assertEquals(allRegions.groups, expectMostRecentItem().downloadIndexes)
        }
    }

    @Test
    fun `Given getIndexesUseCase returns network error, when view model is initialized, then should update state with error`() = runTest {
        // Given
        every { getIndexesUseCase.invoke() } returns flowOf(Resource.Error(SocketTimeoutException()))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)

        // When
        viewModel // Initializes `lazy`

        // Then
        viewModel.uiState.test {
            assertFalse(awaitItem().isNetworkAvailable)
        }
    }

    @Test
    fun `Given offline mode is enabled initially, when view model is initialized, then should update state with offline mode enabled`() =
        runTest {
            // Given
            every { offlineModeStatusObserver.offlineModeEnabled() } returns flowOf(true)

            // When
            viewModel

            // Then
            viewModel.uiState.test {
                assertTrue(awaitItem().offlineModeEnabled)
            }
        }

    @Test
    fun `Given offline mode status changes, when observer emits a new value, then state is updated`() = runTest {
        // Given
        val offlineModeFlow = MutableStateFlow(false)
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertFalse(awaitItem().offlineModeEnabled)
            offlineModeFlow.value = true

            assertTrue(awaitItem().offlineModeEnabled)
        }
    }

    @Test
    fun `Given SearchQueryChange intent, when intent is obtained, then should update state with search query`() = runTest {
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // Given
        val intent = DownloadViewModel.Intent.SearchQueryChange("query")

        // When
        viewModel.obtainIntent(intent)

        // Then
        viewModel.uiState.test {
            assertEquals(intent.value, awaitItem().searchQuery)
        }
    }

    @Test
    fun `Given SearchQueryChange intent with not matching query, when intent is obtained, then should update state with empty result`() = runTest {
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // Given
        val intent = DownloadViewModel.Intent.SearchQueryChange("random query")

        // When
        viewModel.obtainIntent(intent)

        // Then
        viewModel.uiState.test {
            assertTrue(awaitItem().isSearchResultEmpty)
        }
    }

    @Test
    fun `Given SearchQueryChange intent with matching query, when intent is obtained, then should update state with non-empty result`() = runTest {
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // Given
        val intent = DownloadViewModel.Intent.SearchQueryChange("al")

        // When
        viewModel.obtainIntent(intent)

        // Then
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertFalse(state.isSearchResultEmpty)
            assertEquals(2, state.downloadIndexes.size)
            assertTrue(state.downloadIndexes.contains(algeria))
            assertTrue(state.downloadIndexes.contains(albania))
        }
    }

    @Test
    fun `Given DownloadItem is cancelled, downloads are paused and confirmation action is emitted`() = runTest {
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // Given
        val downloadItem = algeria

        // When
        viewModel.cancelDownload(downloadItem)

        // Then
        verify(exactly = 1) { setDownloadPausedUseCase(true) }
        viewModel.action.test {
            val action = awaitItem()
            assertEquals(algeria, (action as DownloadViewModel.Action.CancelDownload).map)
        }
    }

    @Test
    fun `Given LocalIndex update is cancelled, downloads are paused and confirmation action is emitted`() = runTest {
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // Given
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        val localIndexToCancel = LocalIndex(DownloadViewModel.LocalIndexType.MAP_DATA, File(algeria.fileName.replace(".zip", ".obf")), "")

        // When
        viewModel.cancelUpdate(localIndexToCancel)

        // Then
        verify(exactly = 1) { setDownloadPausedUseCase(true) }
        viewModel.action.test {
            val action = awaitItem()
            assertEquals(algeria, (action as DownloadViewModel.Action.CancelDownload).map)
        }
    }

    @Test
    fun `When cancel download action is cancelled, downloads are resumed and an empty action is emitted`() = runTest {
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel.onActionCanceled()

        // Then
        verify(exactly = 1) { setDownloadPausedUseCase(false) }
        viewModel.action.test {
            val action = awaitItem()
            assertEquals(DownloadViewModel.Action.Empty, action)
        }
    }

    @Test
    fun `Given empty list of downloaded items, when deleteMap is called, then should cancel edit mode`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        val localIndex = LocalIndex(DownloadViewModel.LocalIndexType.MAP_DATA, File("/path/Albania_europe.obf"), parentName = "Europe")
        coJustRun { deleteMapUseCase.invoke(any()) }

        // When
        viewModel.deleteMap(localIndex)

        // Then
        viewModel.action.test {
            val action = awaitItem()
            assertInstanceOf(DownloadViewModel.Action.CancelEditMode::class.java, action)
        }
    }

    @Test
    fun `Given localMap is updated, when user has no internet connection, then error is emitted`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.WifiRequired)

        // When
        viewModel.updateMap(localMap)

        // Then
        viewModel.action.test {
            assertEquals(
                DownloadViewModel.Action.ShowWifiNetworkError(viewModel.findDownloadItem(localMap)!!),
                expectMostRecentItem(),
            )
        }
    }

    @Test
    fun `Given localMap is updated, when user has insufficient memory, then error is emitted`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.Available)
        every { memoryManager.hasEnoughSpace(any()) } returns false

        // When
        viewModel.updateMap(localMap)

        // Then
        viewModel.action.test {
            assertEquals(
                DownloadViewModel.Action.ShowMemoryError(viewModel.findDownloadItem(localMap)!!),
                expectMostRecentItem(),
            )
        }
    }

    @Test
    fun `Given initial setup and only Wi-Fi is unavailable, when download is requested, then ShowInitialSetupNoWifiDialog is emitted`() = runTest {
        // Given
        val initialSetupViewModel = initialSetupViewModel()
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.WifiRequired)
        every { downloadNetworkMonitor.checkOnlyWiFiNotAvailable(any(), any()) } returns true

        // When
        initialSetupViewModel.onItemClicked(austria, false)

        // Then
        initialSetupViewModel.action.test {
            assertEquals(DownloadViewModel.Action.ShowInitialSetupNoWifiDialog, awaitItem())
        }
    }

    @Test
    fun `Given initial setup and no network available, then ShowInitialSetupNoWifiDialog is not emitted`() = runTest {
        // Given
        val initialSetupViewModel = initialSetupViewModel()
        every { networkManager.downloadsNetworkStatus } returns MutableStateFlow(DownloadsNetworkStatus.Unavailable)

        // When
        initialSetupViewModel.onItemClicked(austria, false)

        // Then
        initialSetupViewModel.action.test {
            assertEquals(DownloadViewModel.Action.ShowNetworkError(austria), awaitItem())
        }
    }

    @Test
    fun `Given initial setup, when no wi-fi dialog is dismissed, then monitor is cancelled and action is cleared`() = runTest {
        // Given
        val initialSetupViewModel = initialSetupViewModel()

        // When
        initialSetupViewModel.onInitialSetupNoWiFiDialogDismissed()

        // Then
        initialSetupViewModel.action.test {
            assertEquals(DownloadViewModel.Action.Empty, awaitItem())
        }
        verify(exactly = 1) { downloadNetworkMonitor.cancel() }
    }

    @Test
    fun `Given view model is initialized, then download tab loading status should be INITIALIZING`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.INITIALIZING,
                awaitItem().downloadTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given view model is initialized, then all maps tab loading status should be INITIALIZING`() = runTest {
        every { getIndexesUseCase() } returns flowOf(Resource.Loading())
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.INITIALIZING,
                awaitItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given loading takes longer than delay, when delay passes, then download tab loading status should be LOADING`() = runTest {
        // Given
        mockkObject(DownloadManager)
        every { DownloadManager.regionsLoaded } returns MutableStateFlow(false)
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)

        // When
        viewModel
        testCoroutineScheduler.advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.LOADING,
                awaitItem().downloadTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given loading takes longer than delay, when delay passes, then all maps tab loading status should be LOADING`() = runTest {
        // Given
        mockkObject(DownloadManager)
        every { DownloadManager.regionsLoaded } returns MutableStateFlow(false)
        every { getIndexesUseCase() } returns flowOf(Resource.Loading())
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel
        testCoroutineScheduler.advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.LOADING,
                awaitItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given view model is initialized and network unavailable, then all maps tab loading status should be FINISHED`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given indexes are fetched successfully, then allMapsTabLoadingStatus should be FINISHED`() = runTest {
        // Given
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given fetching indexes failed, then allMapsTabLoadingStatus should be FINISHED`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        every { getIndexesUseCase() } returns flowOf(Resource.Error(SocketTimeoutException()))

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given downloaded items loaded, network unavailable and regions loaded, then downloadTabLoadingStatus should be FINISHED`() = runTest {
        // Given
        mockkObject(DownloadManager)
        every { DownloadManager.regionsLoaded } returns MutableStateFlow(true)
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)

        // When
        viewModel.getLocalIndexData(
            readFiles = false,
            indexFileNames = emptyMap(),
            indexFiles = emptyMap(),
            getLocalPath = { File("/testpath") },
            getSdCardPath = { null }
        )
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().downloadTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given downloaded items loaded, indexes fetched and regions loaded, then downloadTabLoadingStatus should be FINISHED`() = runTest {
        // Given
        mockkObject(DownloadManager)
        every { DownloadManager.regionsLoaded } returns MutableStateFlow(true)
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel.getLocalIndexData(
            readFiles = false,
            indexFileNames = emptyMap(),
            indexFiles = emptyMap(),
            getLocalPath = { File("/nonexistent") },
            getSdCardPath = { null }
        )
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().downloadTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given data loads before delay, when download tab finishes loading, then status should skip LOADING and go directly to FINISHED`() = runTest {
        // Given
        mockkObject(DownloadManager)
        every { DownloadManager.regionsLoaded } returns MutableStateFlow(true)
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel.getLocalIndexData(
            readFiles = false,
            indexFileNames = emptyMap(),
            indexFiles = emptyMap(),
            getLocalPath = { File("/nonexistent") },
            getSdCardPath = { null }
        )
        testCoroutineScheduler.advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)

        // Then
        // Data loaded before loader delay
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().downloadTabLoadingStatus
            )
        }

        // Data loaded after loader delay
        testCoroutineScheduler.advanceTimeBy(2)
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().downloadTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given data loads before delay, when all maps tab finishes loading, then status should skip LOADING and go directly to FINISHED`() = runTest {
        // Given
        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel
        testCoroutineScheduler.advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)

        // Then
        // Data loaded before loader delay
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().allMapsTabLoadingStatus
            )
        }

        // Data loaded after loader delay
        testCoroutineScheduler.advanceTimeBy(2)
        viewModel.uiState.test {
            assertEquals(
                DownloadViewModel.DownloadState.TabLoadingStatus.FINISHED,
                expectMostRecentItem().allMapsTabLoadingStatus
            )
        }
    }

    @Test
    fun `Given searchMode is true, when clearSearchState is called, then searchQuery should be empty and isSearchResultEmpty should be false`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel.enterSearchMode()
        viewModel.obtainIntent(DownloadViewModel.Intent.SearchQueryChange("random query"))

        // When
        viewModel.clearSearchState()

        // Then
        viewModel.uiState.test {
            val state = awaitItem()
            assertFalse(state.searchMode)
            assertEquals("", state.searchQuery)
            assertFalse(state.isSearchResultEmpty)
        }
    }

    @Test
    fun `Given network is available, when onReloadClicked is called, then maps are loaded`() = runTest {
        // Given
        val networkStatusFlow = MutableStateFlow<NetworkStatus>(NetworkStatus.Unavailable)
        every { networkManager.networkStatus } returns networkStatusFlow
        every { getIndexesUseCase() } returns flowOf(Resource.Error(SocketTimeoutException()))
        viewModel
        testCoroutineScheduler.advanceUntilIdle()

        every { getIndexesUseCase() } returns flowOf(Resource.Success(allRegions))
        networkStatusFlow.value = NetworkStatus.Available

        // When
        viewModel.onReloadClicked()
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(allRegions.groups, state.downloadIndexes)
            assertTrue(state.indexesFetched)
        }
    }

    @Test
    fun `Given network is unavailable, when onReloadClicked is called, then no reload is triggered`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Unavailable)
        every { getIndexesUseCase() } returns flowOf(Resource.Error(SocketTimeoutException()))
        viewModel
        testCoroutineScheduler.advanceUntilIdle()

        // When
        viewModel.onReloadClicked()
        testCoroutineScheduler.advanceUntilIdle()

        // Then
        viewModel.uiState.test {
            assertFalse(awaitItem().indexesFetched)
        }
    }


    @Test
    fun `Given map update available and not initial setup, when use case emits true, then showDownloadTabBadge is true`() = runTest {
        val updates = MutableStateFlow(false)
        every { isMapUpdateAvailableUseCase() } returns updates
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        viewModel // initialize

        updates.emit(true)

        viewModel.uiState.test {
            assertTrue(awaitItem().showDownloadTabBadge)
        }
    }

    @Test
    fun `Given map update available but is initial setup, when use case emits true, then showDownloadTabBadge is false`() = runTest {
        val updates = MutableStateFlow(true)
        every { isMapUpdateAvailableUseCase() } returns updates
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        val viewModel = DownloadViewModel(
            networkManager,
            memoryManager,
            downloadNetworkMonitor,
            getIndexesUseCase,
            deleteMapUseCase,
            deleteDownloadFromDbUseCase,
            cancelDownloadUseCase,
            setDownloadPausedUseCase,
            downloadingStatePublisher.getDownloadingStateUseCase,
            downloadingStatePublisher.getDownloadProgressUseCase,
            offlineModeStatusObserver,
            downloadingStatePublisher.errorNotificationUseCase,
            isMapUpdateAvailableUseCase,
            SavedStateHandle(mapOf(Screen.ITEM_FLAG to true)),
            UnconfinedTestDispatcher(testCoroutineScheduler),
            osmandRegions,
        )

        viewModel.uiState.test {
            assertFalse(awaitItem().showDownloadTabBadge)
        }
    }

    @Test
    fun `Given no map update, when use case emits false, then showDownloadTabBadge is false`() = runTest {
        val updates = MutableStateFlow(false)
        every { isMapUpdateAvailableUseCase() } returns updates
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        viewModel // initialize

        viewModel.uiState.test {
            assertFalse(awaitItem().showDownloadTabBadge)
        }
    }

    @Test
    fun `Given empty downloading state, when view model is initialized, then downloadingStateMap should be empty`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)

        // When
        viewModel

        // Then
        viewModel.uiState.test {
            assertTrue(awaitItem().downloadingStateMap.isEmpty())
        }
    }

    @Test
    fun `Given one item in Downloading state, when state is published, then downloadingStateMap contains that item`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Downloading)

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.Downloading),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given one item in Queued state, when state is published, then downloadingStateMap contains that item`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Queued)

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.Queued),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given one item in PreparingMap state, when state is published, then downloadingStateMap contains that item`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.PreparingMap)

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.PreparingMap),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given one item in IoError state, when state is published, then downloadingStateMap contains that item`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.ErrorState.IoError)

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.ErrorState.IoError),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given one item in MemoryNotEnough state, when state is published, then downloadingStateMap contains that item`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.ErrorState.MemoryNotEnough)

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.ErrorState.MemoryNotEnough),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given multiple items with different downloading states, when states are published, then downloadingStateMap contains all items`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Downloading)
        downloadingStatePublisher.publishDownloadingState(afghanistan, DownloadingState.Queued)
        downloadingStatePublisher.publishDownloadingState(albania, DownloadingState.PreparingMap)

        // Then
        viewModel.uiState.test {
            val stateMap = expectMostRecentItem().downloadingStateMap
            assertEquals(DownloadingState.Downloading, stateMap[algeria.id])
            assertEquals(DownloadingState.Queued, stateMap[afghanistan.id])
            assertEquals(DownloadingState.PreparingMap, stateMap[albania.id])
        }
    }

    @Test
    fun `Given multiple items with error states, when states are published, then downloadingStateMap contains all error states`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.ErrorState.IoError)
        downloadingStatePublisher.publishDownloadingState(afghanistan, DownloadingState.ErrorState.MemoryNotEnough)
        downloadingStatePublisher.publishDownloadingState(albania, DownloadingState.ErrorState.InternetConnectionError)

        // Then
        viewModel.uiState.test {
            val stateMap = expectMostRecentItem().downloadingStateMap
            assertEquals(DownloadingState.ErrorState.IoError, stateMap[algeria.id])
            assertEquals(DownloadingState.ErrorState.MemoryNotEnough, stateMap[afghanistan.id])
            assertEquals(DownloadingState.ErrorState.InternetConnectionError, stateMap[albania.id])
        }
    }

    @Test
    fun `Given item in Downloading state, when state changes to Default, then downloadingStateMap reflects the change`() = runTest {
        // Given
        every { networkManager.networkStatus } returns flowOf(NetworkStatus.Available)
        viewModel
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Downloading)

        // When
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Default)

        // Then
        viewModel.uiState.test {
            assertEquals(DownloadingState.Default, expectMostRecentItem().downloadingStateMap[algeria.id])
        }
    }

    @Test
    fun `Given item is Downloading, when network becomes unavailable, then downloadingStateMap is not cleared`() = runTest {
        // Given
        val networkStatusFlow = MutableStateFlow<NetworkStatus>(NetworkStatus.Available)
        every { networkManager.networkStatus } returns networkStatusFlow
        viewModel
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Downloading)

        // When
        networkStatusFlow.value = NetworkStatus.Unavailable

        // Then
        viewModel.uiState.test {
            assertEquals(
                mapOf(algeria.id to DownloadingState.Downloading),
                expectMostRecentItem().downloadingStateMap,
            )
        }
    }

    @Test
    fun `Given multiple items downloading and queued, when network becomes unavailable, then downloadingStateMap is not cleared`() = runTest {
        // Given
        val networkStatusFlow = MutableStateFlow<NetworkStatus>(NetworkStatus.Available)
        every { networkManager.networkStatus } returns networkStatusFlow
        viewModel
        downloadingStatePublisher.publishDownloadingState(algeria, DownloadingState.Downloading)
        downloadingStatePublisher.publishDownloadingState(afghanistan, DownloadingState.Queued)

        // When
        networkStatusFlow.value = NetworkStatus.Unavailable

        // Then
        viewModel.uiState.test {
            val stateMap = expectMostRecentItem().downloadingStateMap
            assertEquals(DownloadingState.Downloading, stateMap[algeria.id])
            assertEquals(DownloadingState.Queued, stateMap[afghanistan.id])
        }
    }

    private fun initialSetupViewModel() = DownloadViewModel(
        networkManager,
        memoryManager,
        downloadNetworkMonitor,
        getIndexesUseCase,
        deleteMapUseCase,
        deleteDownloadFromDbUseCase,
        cancelDownloadUseCase,
        setDownloadPausedUseCase,
        downloadingStatePublisher.getDownloadingStateUseCase,
        downloadingStatePublisher.getDownloadProgressUseCase,
        offlineModeStatusObserver,
        downloadingStatePublisher.errorNotificationUseCase,
        isMapUpdateAvailableUseCase,
        SavedStateHandle(mapOf(Screen.ITEM_FLAG to true)),
        UnconfinedTestDispatcher(testCoroutineScheduler),
        osmandRegions,
    )

    companion object {
        private val algeria = DownloadItem(
            id = "africa_algeria",
            name = "Algeria",
            description = "230 MB",
            fileName = "Algeria_africa.zip",
            size = "230 MB",
            targetSize = "352 MB",
            downloaded = false
        )

        private val afghanistan = DownloadItem(
            id = "asia_afghanistan",
            name = "Afganistan",
            description = "112 MB",
            fileName = "Afghanistan_asia.zip",
            size = "112 MB",
            targetSize = "164 MB",
            downloaded = false
        )

        private val albania = DownloadItem(
            id = "europe_albania",
            name = "Albania",
            description = "48 MB",
            fileName = "Albania_europe.zip",
            size = "48 MB",
            targetSize = "73 MB",
            downloaded = false
        )

        private val austria = DownloadItem(
            id = "europe_austria",
            name = "Austria",
            description = "836 MB",
            fileName = "Austria_europe.zip",
            size = "836 MB",
            targetSize = "1391 MB",
            downloaded = false
        )

        private val poland = ResourceGroup(
            id = "europe_poland",
            name = "Poland",
            parents = listOf("europe"),
            parentIds = listOf("europe"),
            individualDownloadItems = mutableListOf(
                DownloadItem(
                    id = "masovia_poland",
                    name = "Mazowieckie",
                    description = "297 MB",
                    fileName = "Poland_mazowieckie_europe.zip",
                    size = "297 MB",
                    targetSize = "479 MB",
                    downloaded = false
                ),
                DownloadItem(
                    id = "great-poland_poland",
                    name = "Wielkopolskie",
                    description = "163 MB",
                    fileName = "Poland_wielkopolskie_europe.zip",
                    size = "163 MB",
                    targetSize = "273 MB",
                    downloaded = false
                )
            )
        )

        private val allRegions =
            ResourceGroup(
                id = "world",
                name = "World",
                groups = mutableListOf(
                    ResourceGroup(
                        id = "africa",
                        name = "Africa",
                        individualDownloadItems = mutableListOf(
                            algeria
                        )
                    ),
                    ResourceGroup(
                        id = "asia",
                        name = "Asia",
                        individualDownloadItems = mutableListOf(
                            afghanistan
                        )
                    ),
                    ResourceGroup(
                        id = "europe",
                        name = "Europe",
                        groups = mutableListOf(
                            poland
                        ),
                        individualDownloadItems = mutableListOf(
                            albania,
                            austria,
                        )
                    )
                )
            )

        private val localMap = LocalIndex(
            DownloadViewModel.LocalIndexType.MAP_DATA,
            File("Algeria_africa.obf"),
            "",
        )
    }
}
