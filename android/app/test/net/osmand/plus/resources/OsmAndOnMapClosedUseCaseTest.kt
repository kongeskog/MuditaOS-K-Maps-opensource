package net.osmand.plus.resources

import app.cash.turbine.test
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.justRun
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import net.osmand.data.QuadRect
import net.osmand.plus.OsmandApplication
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExperimentalCoroutinesApi
@ExtendWith(MockKExtension::class)
class OsmAndOnMapClosedUseCaseTest {

    @MockK
    private lateinit var application: OsmandApplication

    @MockK(relaxed = true)
    private lateinit var resourceManager: ResourceManager

    private lateinit var useCase: OsmAndOnMapClosedUseCase

    @BeforeEach
    fun setup() {
        every { application.resourceManager } returns resourceManager
        useCase = OsmAndOnMapClosedUseCase(application)
    }

    @Test
    fun `When onMapClosed fires, then event is emitted with correct fileName and fileBounds`() = runTest {
        val listenerSlot = slot<ResourceManager.ResourceListener>()
        justRun { resourceManager.addResourceListener(capture(listenerSlot)) }

        val bounds = QuadRect(19.0, 53.0, 22.0, 51.0)
        useCase().test {
            listenerSlot.captured.onMapClosed("region.obf", bounds)

            val event = awaitItem()
            assertEquals("region.obf", event.fileName)
            assertEquals(bounds, event.fileBounds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onMapClosed fires with null bounds, then event is emitted with null fileBounds`() = runTest {
        val listenerSlot = slot<ResourceManager.ResourceListener>()
        justRun { resourceManager.addResourceListener(capture(listenerSlot)) }

        useCase().test {
            listenerSlot.captured.onMapClosed("region.obf", null)

            val event = awaitItem()
            assertEquals("region.obf", event.fileName)
            assertNull(event.fileBounds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When multiple onMapClosed events fire, then all events are emitted in order`() = runTest {
        val listenerSlot = slot<ResourceManager.ResourceListener>()
        justRun { resourceManager.addResourceListener(capture(listenerSlot)) }

        val bounds1 = QuadRect(19.0, 53.0, 22.0, 51.0)
        val bounds2 = QuadRect(14.0, 55.0, 15.0, 54.0)
        useCase().test {
            listenerSlot.captured.onMapClosed("region_a.obf", bounds1)
            listenerSlot.captured.onMapClosed("region_b.obf", bounds2)

            assertEquals("region_a.obf", awaitItem().fileName)
            assertEquals("region_b.obf", awaitItem().fileName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When onMapsIndexed fires, then no event is emitted`() = runTest {
        val listenerSlot = slot<ResourceManager.ResourceListener>()
        justRun { resourceManager.addResourceListener(capture(listenerSlot)) }

        useCase().test {
            listenerSlot.captured.onMapsIndexed(setOf("region.obf"))

            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `When flow is cancelled, then listener is removed from resource manager`() = runTest {
        val listenerSlot = slot<ResourceManager.ResourceListener>()
        justRun { resourceManager.addResourceListener(capture(listenerSlot)) }

        useCase().test {
            cancelAndIgnoreRemainingEvents()
        }

        verify { resourceManager.removeResourceListener(listenerSlot.captured) }
    }

    @Test
    fun `When resourceManager is null, then no events are emitted`() = runTest {
        every { application.resourceManager } returns null

        useCase().test {
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
