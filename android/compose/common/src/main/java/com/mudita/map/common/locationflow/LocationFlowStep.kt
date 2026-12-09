package com.mudita.map.common.locationflow

import com.mudita.map.common.location.LocationServicesProvider

sealed interface StepId {
    data object LocationPermission : StepId

    enum class Dialog : StepId {
        LocationSharing,
        EnableGps,
        EnableAGps,
    }
}

data class LocationFlowStep(
    val id: StepId,
    val shouldShow: () -> Boolean,
    val onEnable: (suspend () -> Unit)? = null,
    val cancelResult: LocationFlowResult,
)

fun locationSteps(
    provider: LocationServicesProvider,
    skipLocationSharing: Boolean,
    skipAGpsIfLocationAvailable: Boolean
): List<LocationFlowStep> = listOf(
    LocationFlowStep(
        id = StepId.LocationPermission,
        shouldShow = { provider.shouldRequestLocationPermission() },
        cancelResult = LocationFlowResult.LocationPermissionDenied,
    ),
    LocationFlowStep(
        id = StepId.Dialog.LocationSharing,
        shouldShow = { !skipLocationSharing && provider.shouldRequestLocationPermission() },
        cancelResult = LocationFlowResult.NoResult,
    ),
    LocationFlowStep(
        id = StepId.Dialog.EnableGps,
        shouldShow = { provider.shouldPromptEnableGps() },
        onEnable = {
            provider.enableGps()
            // GPS isn't enabled immediately after calling enableGps(),
            // so we need to wait until it's enabled before resuming updates
            val gpsEnabled = provider.awaitGpsEnabled()
            if (gpsEnabled) {
                provider.resumeAllUpdates()
            }
        },
        cancelResult = LocationFlowResult.GpsCancelled,
    ),
    LocationFlowStep(
        id = StepId.Dialog.EnableAGps,
        shouldShow = {
            if (skipAGpsIfLocationAvailable && provider.isLocationAvailable()) {
                return@LocationFlowStep false
            }
            provider.shouldPromptEnableAGps()
        },
        onEnable = {
            provider.enableAGps()
            provider.resumeAllUpdates()
        },
        cancelResult = LocationFlowResult.AgpsCancelled,
    )
)
