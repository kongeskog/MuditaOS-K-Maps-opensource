package net.osmand.plus.resources

import app.cash.turbine.test
import com.mudita.map.common.maps.MapUpdateInfo
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MockKExtension::class)
class IsMapUpdateAvailableUseCaseImplTest {

    @MockK private lateinit var detector: LocalMapUpdatesDetector

    private lateinit var updates: MutableStateFlow<List<MapUpdateInfo>>
    private lateinit var useCase: IsMapUpdateAvailableUseCaseImpl

    @BeforeEach
    fun setUp() {
        updates = MutableStateFlow(emptyList())
        every { detector.updates } returns updates
        useCase = IsMapUpdateAvailableUseCaseImpl(detector)
    }

    @Test
    fun `Given empty updates, when invoked, then emits false`() = runTest {
        useCase().test {
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given non-empty updates, when invoked, then emits true`() = runTest {
        updates.value = listOf(MapUpdateInfo("Poland_europe", 1000L, 2000L))

        useCase().test {
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given updates go from empty to non-empty, then emits false then true`() = runTest {
        useCase().test {
            assertFalse(awaitItem())

            updates.value = listOf(MapUpdateInfo("Poland_europe", 1000L, 2000L))

            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given updates go from non-empty to empty, then emits true then false`() = runTest {
        updates.value = listOf(MapUpdateInfo("Poland_europe", 1000L, 2000L))

        useCase().test {
            assertTrue(awaitItem())

            updates.value = emptyList()

            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Given updates list changes but availability unchanged, when distinct items added, then no duplicate emission`() = runTest {
        updates.value = listOf(MapUpdateInfo("Poland_europe", 1000L, 2000L))

        useCase().test {
            assertTrue(awaitItem())

            // different map added — still non-empty, still true
            updates.value = listOf(
                MapUpdateInfo("Poland_europe", 1000L, 2000L),
                MapUpdateInfo("Germany_europe", 1000L, 3000L),
            )

            // distinctUntilChanged absorbs: no new emission
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
