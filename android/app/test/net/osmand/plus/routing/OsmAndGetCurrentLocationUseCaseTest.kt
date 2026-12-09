package net.osmand.plus.routing

import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.justRun
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import net.osmand.Location
import net.osmand.plus.OsmAndLocationProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MockKExtension::class)
class OsmAndGetCurrentLocationUseCaseTest {

    @MockK
    private lateinit var locationProvider: OsmAndLocationProvider

    private lateinit var useCase: OsmAndGetCurrentLocationUseCase

    private val dummyLocation = Location("", 0.0, 0.0)


    @BeforeEach
    fun setup() {
        useCase = OsmAndGetCurrentLocationUseCase(locationProvider)
    }

    @Test
    fun `Given current location is available, returns it without fallbacks`() = runTest {
        every { locationProvider.getCurrentLocation() } returns dummyLocation

        val result = useCase.invoke()

        assertEquals(dummyLocation, result)
        verify(exactly = 1) { locationProvider.getCurrentLocation() }
        verify(exactly = 0) { locationProvider.addLocationListener(any()) }
        verify(exactly = 0) { locationProvider.getFirstTimeRunDefaultLocation(any()) }
        verify(exactly = 0) { locationProvider.lastKnownLocation }
        verify(exactly = 0) { locationProvider.lastStaleKnownLocation }
    }

    @Test
    fun `Given location is received from listener, returns it without fallbacks and removes listener`() = runTest {
        val listenerSlot = slot<OsmAndLocationProvider.OsmAndLocationListener>()
        every { locationProvider.getCurrentLocation() } returns null
        every { locationProvider.addLocationListener(capture(listenerSlot)) } answers {
            listenerSlot.captured.updateLocation(dummyLocation)
        }
        justRun { locationProvider.removeLocationListener(any()) }
        every { locationProvider.getFirstTimeRunDefaultLocation(any()) } returns null

        val result = useCase.invoke()

        assertEquals(dummyLocation, result)
        verify(exactly = 1) { locationProvider.getCurrentLocation() }
        verify(exactly = 1) { locationProvider.addLocationListener(any()) }
        verify(exactly = 1) { locationProvider.removeLocationListener(listenerSlot.captured) }
        verify(exactly = 0) { locationProvider.getFirstTimeRunDefaultLocation(any()) }
        verify(exactly = 0) { locationProvider.lastKnownLocation }
        verify(exactly = 0) { locationProvider.lastStaleKnownLocation }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `Given listener receives location after timeout, returns location from fallback`() = runTest {
        val lateLocation = Location("late", 0.0, 0.0)
        val listenerSlot = slot<OsmAndLocationProvider.OsmAndLocationListener>()
        every { locationProvider.getCurrentLocation() } returns null
        every { locationProvider.addLocationListener(capture(listenerSlot)) } answers {
            advanceTimeBy(11_000)
            listenerSlot.captured.updateLocation(lateLocation)
        }
        justRun { locationProvider.removeLocationListener(any()) }
        every { locationProvider.getFirstTimeRunDefaultLocation(any()) } returns dummyLocation

        val result = useCase.invoke()

        assertNotEquals(lateLocation, result)
        assertEquals(dummyLocation, result)
        verify { locationProvider.getCurrentLocation() }
        verify { locationProvider.addLocationListener(any()) }
        verify { locationProvider.removeLocationListener(any()) }
        verify { locationProvider.getFirstTimeRunDefaultLocation(null) }
    }

    @Test
    fun `Given no current location but first time run location available, returns default location`() = runTest {
        every { locationProvider.getCurrentLocation() } returns null
        justRun { locationProvider.addLocationListener(any()) }
        justRun { locationProvider.removeLocationListener(any()) }
        every { locationProvider.getFirstTimeRunDefaultLocation(any()) } returns dummyLocation

        val result = useCase.invoke()

        assertEquals(dummyLocation, result)
        verify(exactly = 1) { locationProvider.getCurrentLocation() }
        verify(exactly = 1) { locationProvider.getFirstTimeRunDefaultLocation(null) }
    }

    @Test
    fun `Given no current or default location but last known available, returns last known`() = runTest {
        every { locationProvider.getCurrentLocation() } returns null
        justRun { locationProvider.addLocationListener(any()) }
        justRun { locationProvider.removeLocationListener(any()) }
        every { locationProvider.getFirstTimeRunDefaultLocation(any()) } returns null
        every { locationProvider.lastKnownLocation } returns dummyLocation

        val result = useCase.invoke()

        assertEquals(dummyLocation, result)
        verify(exactly = 1) { locationProvider.getCurrentLocation() }
        verify(exactly = 1) { locationProvider.addLocationListener(any()) }
        verify(exactly = 1) { locationProvider.getFirstTimeRunDefaultLocation(null) }
        verify(exactly = 1) { locationProvider.lastKnownLocation }
    }

    @Test
    fun `Given only stale known location available, returns stale known`() = runTest {
        every { locationProvider.getCurrentLocation() } returns null
        justRun { locationProvider.addLocationListener(any()) }
        justRun { locationProvider.removeLocationListener(any()) }
        every { locationProvider.getFirstTimeRunDefaultLocation(any()) } returns null
        every { locationProvider.lastKnownLocation } returns null
        every { locationProvider.lastStaleKnownLocation } returns dummyLocation

        val result = useCase.invoke()

        assertEquals(dummyLocation, result)
        verify(exactly = 1) { locationProvider.getCurrentLocation() }
        verify(exactly = 1) { locationProvider.addLocationListener(any()) }
        verify(exactly = 1) { locationProvider.getFirstTimeRunDefaultLocation(null) }
        verify(exactly = 1) { locationProvider.lastKnownLocation }
        verify(exactly = 1) { locationProvider.lastStaleKnownLocation }
    }
}
