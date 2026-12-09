package net.osmand.plus.activities.viewmodels

import app.cash.turbine.test
import com.mudita.download.domain.GetDownloadsQueueUseCase
import com.mudita.download.repository.models.DownloadQueueModel
import com.mudita.download.ui.Action
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.GetDownloadingStateUseCase
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import com.mudita.map.ui.MapAction
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class MapActivityViewModelTest {

    @MockK
    lateinit var getDownloadsQueueUseCase: GetDownloadsQueueUseCase

    @MockK
    lateinit var offlineModeStatusObserver: OfflineModeStatusObserver

    @MockK
    lateinit var getDownloadingStateUseCase: GetDownloadingStateUseCase

    private lateinit var viewModel: MapActivityViewModel
    private val testCoroutineScheduler = TestCoroutineScheduler()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher(testCoroutineScheduler))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    // region downloadAction tests

    @Test
    fun `Given GetDownloadsQueueUseCase fails, then downloadAction doesnt emit anything`() = runTest {
        // Given
        initViewModel()
        coEvery { getDownloadsQueueUseCase() } returns Result.failure(Exception(""))

        // When
        viewModel.downloadAction().test {
            // Then
            awaitComplete()
        }
    }

    @Test
    fun `Given GetDownloadsQueueUseCase succeeded with an empty list, then downloadAction doesnt emit anything`() = runTest {
        // Given
        initViewModel()
        coEvery { getDownloadsQueueUseCase() } returns Result.success(emptyList())

        // When
        viewModel.downloadAction().test {
            // Then
            awaitComplete()
        }
    }

    @Test
    fun `Given GetDownloadsQueueUseCase succeeded with a non-empty list, then downloadAction emits an action`() = runTest {
        // Given
        initViewModel()
        coEvery { getDownloadsQueueUseCase() } returns Result.success(downloadQueueModels)

        // When
        viewModel.downloadAction().test {
            // Then
            Assertions.assertInstanceOf(Action.Download::class.java, awaitItem())
            awaitComplete()
        }
    }

    // endregion

    // region init / observeOfflineModeForSnackbar — empty queue

    @Test
    fun `Given empty downloading queue and offline mode becomes enabled, then no snackbar action is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel()

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            expectNoEvents()
        }
    }

    @Test
    fun `Given empty downloading queue and offline mode is enabled from the start, then no snackbar action is emitted`() = runTest {
        // Given
        initViewModel(offlineModeFlow = MutableStateFlow(true))

        // Then
        viewModel.action.test {
            expectNoEvents()
        }
    }

    // endregion

    // region single item in queue

    @Test
    fun `Given single item in Downloading state and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.Downloading)
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given single item in Queued state and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.Queued)
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given single item in ErrorState and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.ErrorState.IoError)
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given single item in Default state and offline mode becomes enabled, then no snackbar action is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.Default)
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            expectNoEvents()
        }
    }

    @Test
    fun `Given single item in Downloading state and offline mode stays disabled, then no snackbar action is emitted`() = runTest {
        // Given
        initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.Downloading)
        )

        // When / Then
        viewModel.action.test {
            expectNoEvents()
        }
    }

    @Test
    fun `Given single item in PreparingMap state and offline mode becomes enabled, then no snackbar action is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.PreparingMap)
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true
            // Then
            expectNoEvents()
        }
    }

    // endregion

    // region multiple items in queue

    @Test
    fun `Given multiple items all in Downloading state and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.Downloading,
                "item_2" to DownloadingState.Downloading,
                "item_3" to DownloadingState.Downloading,
            )
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given multiple items with mixed states including Downloading and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.Downloading,
                "item_2" to DownloadingState.Queued,
                "item_3" to DownloadingState.Queued,
            )
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given multiple items with mixed states including PreparingMap and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.PreparingMap,
                "item_2" to DownloadingState.Queued,
                "item_3" to DownloadingState.Queued,
            )
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given multiple items with mixed states including ErrorState and offline mode becomes enabled, then ShowOfflinePlusSnackbar is emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "group_1" to DownloadingState.ErrorState.MemoryNotEnough,
                "item_1" to DownloadingState.ErrorState.MemoryNotEnough,
                "item_2" to DownloadingState.Queued,
                "item_3" to DownloadingState.Queued,
            )
        )

        // When
        viewModel.action.test {
            offlineModeFlow.value = true

            // Then
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given multiple items (PreparingMap and Queued) and offline mode stays disabled, then no snackbar action is emitted`() = runTest {
        // Given
        initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.PreparingMap,
                "item_2" to DownloadingState.Queued,
            )
        )

        // When / Then
        viewModel.action.test {
            expectNoEvents()
        }
    }

    // endregion

    // region multiple offline mode changes

    @Test
    fun `Given single Downloading item and offline mode toggles off and on again, snackbar is emitted only when offline mode is enabled`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.Downloading)
        )

        // When / Then
        viewModel.action.test {
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())

            offlineModeFlow.value = false
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given single Error item and offline mode toggles off and on again, snackbar is emitted only when offline mode is enabled`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.ErrorState.IoError)
        )

        // When / Then
        viewModel.action.test {
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())

            offlineModeFlow.value = false
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given single PreparingMap item and offline mode toggles off and on again, snackbar is not emitted`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf("item_1" to DownloadingState.PreparingMap)
        )

        // When / Then
        viewModel.action.test {
            offlineModeFlow.value = true
            expectNoEvents()

            offlineModeFlow.value = false
            offlineModeFlow.value = true
            expectNoEvents()
        }
    }

    @Test
    fun `Given multiple Downloading item and offline mode toggles off and on again, snackbar is emitted only when offline mode is enabled`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.Downloading,
                "item_2" to DownloadingState.Downloading
            )
        )

        // When / Then
        viewModel.action.test {
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())

            offlineModeFlow.value = false
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    @Test
    fun `Given multiple items (Downloading and Queued) and offline mode toggles off and on again, snackbar is emitted only when offline mode is enabled`() = runTest {
        // Given
        val offlineModeFlow = initViewModel(
            downloadingStates = mapOf(
                "item_1" to DownloadingState.Downloading,
                "item_2" to DownloadingState.Queued
            )
        )

        // When / Then
        viewModel.action.test {
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())

            offlineModeFlow.value = false
            offlineModeFlow.value = true
            assertEquals(MapAction.ShowOfflinePlusSnackbar, awaitItem())
        }
    }

    //endregion

    private fun initViewModel(
        offlineModeFlow: MutableStateFlow<Boolean> = MutableStateFlow(false),
        downloadingStates: Map<String, DownloadingState> = emptyMap(),
    ): MutableStateFlow<Boolean> {
        every { offlineModeStatusObserver.offlineModeEnabled() } returns offlineModeFlow
        every { getDownloadingStateUseCase() } returns MutableStateFlow(downloadingStates)
        viewModel = MapActivityViewModel(getDownloadsQueueUseCase, offlineModeStatusObserver, getDownloadingStateUseCase)
        return offlineModeFlow
    }

    private companion object {

        private val downloadQueueModels = listOf(DownloadQueueModel("", "", "", "", "", "", "", ""))
    }
}
