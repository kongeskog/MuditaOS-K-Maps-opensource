package net.osmand.plus.loading

import app.cash.turbine.test
import com.mudita.map.common.utils.LOADING_INDICATOR_DELAY_MS
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import net.osmand.data.LatLon
import net.osmand.data.RotatedTileBox
import net.osmand.plus.OsmandApplication
import net.osmand.plus.resources.AsyncLoadingThread
import net.osmand.plus.resources.ResourceManager
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class MapLoadingStateTest {

    private val testScheduler = TestCoroutineScheduler()
    private val testDispatcher = UnconfinedTestDispatcher(testScheduler)

    @MockK private lateinit var resourceManager: ResourceManager
    @MockK private lateinit var app: OsmandApplication

    private val capturedMapLoadListeners = mutableListOf<AsyncLoadingThread.MapLoadListener>()

    private val mapLoadListener get() = capturedMapLoadListeners.last()

    private val scope by lazy {
        CoroutineScope(testDispatcher)
    }

    private val loadingState by lazy {
        MapLoadingState(app = app, scope = scope)
    }

    @BeforeEach
    fun setUp() {
        every { resourceManager.addMapLoadListener(capture(capturedMapLoadListeners)) } just runs
        every { resourceManager.removeMapLoadListener(any()) } just runs

        every { app.resourceManager } returns resourceManager
    }

    @AfterEach
    fun tearDown() {
        scope.cancel()
        unmockkAll()
    }

    @Test
    fun `isLoading shows after threshold when no map load has been requested yet`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            // When
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)
            // Then
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading stays false when map renders before the Initial threshold`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            // When
            mapLoadListener.onMapLoadStarted(tileBox())
            mapLoadListener.onMapLoadFinished(false)
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)
            // Then
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer is not reset by Initial to InProgress transition`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadStarted(tileBox())
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2 + 1)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading becomes true after threshold when map load is in progress`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            // When
            mapLoadListener.onMapLoadStarted(tileBox())
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)
            // Then
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading never shows when map load completes before threshold`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            // When
            mapLoadListener.onMapLoadStarted(tileBox())
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            mapLoadListener.onMapLoadFinished(false)
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS)
            // Then
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading hides when map load completes after threshold`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(tileBox())
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS + 1)
            assertTrue(awaitItem())
            // When
            mapLoadListener.onMapLoadFinished(false)
            // Then
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer continues when interrupted load restarts for the same viewport`() = runTest(testDispatcher) {
        val box = tileBox()

        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(box)
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadFinished(true)
            mapLoadListener.onMapLoadStarted(box)
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2 + 1)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer resets when interrupted load restarts for a new viewport`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(tileBox(lat = 50.0, lon = 20.0))
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadFinished(true)
            mapLoadListener.onMapLoadStarted(tileBox(lat = 51.0, lon = 21.0))
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)
            expectNoEvents()

            advanceTimeBy(2)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer resets after successful load when same viewport reloads`() = runTest(testDispatcher) {
        val box = tileBox()

        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(box)
            mapLoadListener.onMapLoadFinished(false)
            // When
            mapLoadListener.onMapLoadStarted(box)
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)
            expectNoEvents()

            advanceTimeBy(2)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer resets after successful load when new load begins`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(tileBox(lat = 50.0, lon = 20.0))
            mapLoadListener.onMapLoadFinished(false)
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadStarted(tileBox(lat = 51.0, lon = 21.0))
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)
            expectNoEvents()

            advanceTimeBy(2)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `removeMapLoadListener is called when the collecting scope is cancelled`() = runTest(testDispatcher) {
        // Given
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            // When
            scope.cancel()
            // Then
            verify { resourceManager.removeMapLoadListener(mapLoadListener) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer is not reset by a movement too small to change the ViewportKey`() = runTest(testDispatcher) {
        // Given
        val baseLat = 50.0
        val tinyDelta = 0.00004
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(tileBox(lat = baseLat))
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadFinished(true)
            mapLoadListener.onMapLoadStarted(tileBox(lat = baseLat + tinyDelta))
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2 + 1)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `isLoading timer resets when movement is large enough to change the ViewportKey`() = runTest(testDispatcher) {
        // Given
        val baseLat = 50.0
        val largeDelta = 0.00006
        loadingState.isLoading.test {
            assertFalse(awaitItem())
            mapLoadListener.onMapLoadStarted(tileBox(lat = baseLat))
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
            // When
            mapLoadListener.onMapLoadFinished(true)
            mapLoadListener.onMapLoadStarted(tileBox(lat = baseLat + largeDelta))
            // Then
            advanceTimeBy(LOADING_INDICATOR_DELAY_MS - 1)
            expectNoEvents()

            advanceTimeBy(2)
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun tileBox(lat: Double = 50.0, lon: Double = 20.0, zoom: Int = 10): RotatedTileBox = mockk {
        every { this@mockk.zoom } returns zoom
        every { centerLatLon } returns LatLon(lat, lon)
    }
}
