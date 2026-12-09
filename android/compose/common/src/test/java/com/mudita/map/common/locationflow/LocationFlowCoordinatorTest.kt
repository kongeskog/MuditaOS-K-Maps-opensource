package com.mudita.map.common.locationflow

import com.mudita.map.common.location.LocationServicesProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MockKExtension::class)
class LocationFlowCoordinatorTest {

    @MockK(relaxUnitFun = true)
    private lateinit var provider: LocationServicesProvider

    private val testCoroutineScheduler = TestCoroutineScheduler()
    @OptIn(ExperimentalCoroutinesApi::class)
    private val testDispatcher = UnconfinedTestDispatcher(testCoroutineScheduler)
    private val testScope = CoroutineScope(testDispatcher)

    private var lastResult: LocationFlowResult? = null

    private fun createCoordinator(
        includeLocationSharing: Boolean = false,
    ) = LocationFlowCoordinator(
        provider = provider,
        scope = testScope,
        steps = locationSteps(
            provider = provider,
            skipLocationSharing = !includeLocationSharing,
            skipAGpsIfLocationAvailable = false,
        ),
        locationSharingStepState = {
            if (includeLocationSharing) {
                LocationSharingStepState.Show(onOpenSettings = {}, onManageMaps = {})
            } else {
                LocationSharingStepState.Skip
            }
        },
        onComplete = { lastResult = it },
    )

    @BeforeEach
    fun setup() {
        lastResult = null
    }

    @AfterEach
    fun cleanup() {
        testScope.cancel()
    }

    private fun allServicesEnabled() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
    }

    private fun allServicesDisabled() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns true
        every { provider.shouldPromptEnableAGps() } returns true
    }

    @Test
    fun `Given all steps need showing, when start, then currentStep is LocationPermission`() {
        allServicesDisabled()
        val coordinator = createCoordinator()

        coordinator.start()

        assertEquals(StepId.LocationPermission, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given no steps need showing, when start, then result is AllEnabled`() {
        allServicesEnabled()
        val coordinator = createCoordinator()

        coordinator.start()

        assertNull(coordinator.currentStep.value)
        assertEquals(LocationFlowResult.AllEnabled, lastResult)
    }

    @Test
    fun `Given location permission step not needed, when start, then currentStep is EnableGps`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns true
        val coordinator = createCoordinator()

        coordinator.start()

        assertEquals(StepId.Dialog.EnableGps, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given location permission and GPS steps not needed, when start, then currentStep is EnableAGps`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns true
        val coordinator = createCoordinator()

        coordinator.start()

        assertEquals(StepId.Dialog.EnableAGps, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given on LocationPermission with GPS needed, when next, then currentStep is EnableGps`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns true
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.next()

        assertEquals(StepId.Dialog.EnableGps, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given on last applicable step, when next, then result is AllEnabled`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.next()

        assertEquals(LocationFlowResult.AllEnabled, lastResult)
    }

    @Test
    fun `Given currentStep is null, when next, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()

        coordinator.next()

        assertNull(lastResult)
    }

    @Test
    fun `Given flow completed, when next, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.next()

        assertNull(coordinator.currentStep.value)
    }

    @Test
    fun `Given on EnableGps step, when enableAndNext, then enableGps is called and currentStep is EnableAGps`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns true
        every { provider.shouldPromptEnableAGps() } returns true
        coEvery { provider.awaitGpsEnabled(any()) } returns true
        val coordinator = createCoordinator()
        coordinator.start()
        assertEquals(StepId.Dialog.EnableGps, coordinator.currentStep.value?.id)

        coordinator.enableAndNext()

        verify(exactly = 1) { provider.enableGps() }
        assertEquals(StepId.Dialog.EnableAGps, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given on EnableAGps step, when enableAndNext, then enableAGps is called and finishes AllEnabled`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns true
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.enableAndNext()

        verify(exactly = 1) { provider.enableAGps() }
        assertEquals(LocationFlowResult.AllEnabled, lastResult)
    }

    @Test
    fun `Given on LocationPermission step is the only needed to show, when enableAndNext, then advances and completes`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator()
        coordinator.start()
        assertEquals(StepId.LocationPermission, coordinator.currentStep.value?.id)

        coordinator.enableAndNext()

        assertEquals(LocationFlowResult.AllEnabled, lastResult)
    }

    @Test
    fun `Given currentStep is null, when enableAndNext, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()

        coordinator.enableAndNext()

        assertNull(lastResult)
    }

    @Test
    fun `Given flow completed, when enableAndNext, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.enableAndNext()

        assertNull(coordinator.currentStep.value)
    }

    @Test
    fun `Given on LocationPermission step, when cancel, then result is LocationPermissionDenied`() {
        allServicesDisabled()
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.cancel()

        assertEquals(LocationFlowResult.LocationPermissionDenied, lastResult)
    }

    @Test
    fun `Given on EnableGps step, when cancel, then result is GpsCancelled`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns true
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.cancel()

        assertEquals(LocationFlowResult.GpsCancelled, lastResult)
    }

    @Test
    fun `Given on EnableAGps step, when cancel, then result is AgpsCancelled`() {
        every { provider.shouldRequestLocationPermission() } returns false
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns true
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.cancel()

        assertEquals(LocationFlowResult.AgpsCancelled, lastResult)
    }

    @Test
    fun `Given currentStep is null, when cancel, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()

        coordinator.cancel()

        assertNull(lastResult)
    }

    @Test
    fun `Given flow completed, when cancel, then nothing happens`() {
        allServicesEnabled()
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.cancel()

        assertNull(coordinator.currentStep.value)
    }

    @Test
    fun `When finish is called, then result is NoResult and state is reset`() {
        allServicesDisabled()
        val coordinator = createCoordinator()
        coordinator.start()

        coordinator.finish()

        assertEquals(LocationFlowResult.NoResult, lastResult)
        assertNull(coordinator.currentStep.value)
    }

    @Test
    fun `Given all services enabled with LocationSharing excluded, when isLocationReady, then returns true`() {
        allServicesEnabled()
        val coordinator = createCoordinator(includeLocationSharing = false)

        assertTrue(coordinator.isLocationReady())
    }

    @Test
    fun `Given all services enabled with LocationSharing included, when isLocationReady, then returns true`() {
        allServicesEnabled()
        val coordinator = createCoordinator(includeLocationSharing = true)

        assertTrue(coordinator.isLocationReady())
    }

    @Test
    fun `Given some services disabled, when isLocationReady, then returns false`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator()

        assertFalse(coordinator.isLocationReady())
    }

    @Test
    fun `Given LocationSharing included and permission needed, when start, then LocationSharing step is included`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator(includeLocationSharing = true)
        coordinator.start()
        assertEquals(StepId.LocationPermission, coordinator.currentStep.value?.id)

        coordinator.next()

        assertEquals(StepId.Dialog.LocationSharing, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given LocationSharing excluded, when start and advance past permission, then LocationSharing step is skipped`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns true
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator(includeLocationSharing = false)
        coordinator.start()

        coordinator.next()

        assertEquals(StepId.Dialog.EnableGps, coordinator.currentStep.value?.id)
    }

    @Test
    fun `Given on LocationSharing step, when cancel, then result is NoResult`() {
        every { provider.shouldRequestLocationPermission() } returns true
        every { provider.shouldPromptEnableGps() } returns false
        every { provider.shouldPromptEnableAGps() } returns false
        val coordinator = createCoordinator(includeLocationSharing = true)
        coordinator.start()
        coordinator.next()
        assertEquals(StepId.Dialog.LocationSharing, coordinator.currentStep.value?.id)

        coordinator.cancel()

        assertEquals(LocationFlowResult.NoResult, lastResult)
    }

    @Test
    fun `Given all steps needed without LocationSharing, when completing all steps, then result is AllEnabled`() {
        allServicesDisabled()
        coEvery { provider.awaitGpsEnabled(any()) } returns true
        val coordinator = createCoordinator(includeLocationSharing = false)

        coordinator.start()
        assertEquals(StepId.LocationPermission, coordinator.currentStep.value?.id)

        coordinator.next()
        assertEquals(StepId.Dialog.EnableGps, coordinator.currentStep.value?.id)

        coordinator.enableAndNext()
        verify(exactly = 1) { provider.enableGps() }
        assertEquals(StepId.Dialog.EnableAGps, coordinator.currentStep.value?.id)

        coordinator.enableAndNext()
        verify(exactly = 1) { provider.enableAGps() }
        assertEquals(LocationFlowResult.AllEnabled, lastResult)
    }

    @Test
    fun `Given start called twice, when second start, then flow restarts from beginning`() {
        allServicesDisabled()
        val coordinator = createCoordinator()
        coordinator.start()
        coordinator.next()

        coordinator.start()

        assertEquals(StepId.LocationPermission, coordinator.currentStep.value?.id)
    }
}
