package com.mudita.map.common.locationflow

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.mudita.map.common.components.EnableAGpsDialog
import com.mudita.map.common.components.EnableGpsDialog
import com.mudita.map.common.components.LocationSharingDialog
import com.mudita.map.common.location.LocationServicesProvider
import com.mudita.map.common.ui.rememberLauncherForLocationPermissionResult
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong

private const val AUTOMATED_PERMISSION_RESULT_THRESHOLD_MS = 450L

sealed interface LocationSharingStepState {
    data object Skip : LocationSharingStepState
    data class Show(
        val onOpenSettings: () -> Unit,
        val onManageMaps: () -> Unit,
    ) : LocationSharingStepState
}

@Composable
fun rememberLocationFlowCoordinator(
    locationServicesProvider: LocationServicesProvider,
    locationSharingStepState: LocationSharingStepState = LocationSharingStepState.Skip,
    skipAGpsStepIfLocationAvailable: Boolean = false,
    onComplete: (LocationFlowResult) -> Unit,
): LocationFlowCoordinator {
    val scope = rememberCoroutineScope()
    val updatedOnComplete = rememberUpdatedState(onComplete)
    val updatedLocationSharingStepState = rememberUpdatedState(locationSharingStepState)

    return remember(
        locationServicesProvider,
        locationSharingStepState is LocationSharingStepState.Skip,
        skipAGpsStepIfLocationAvailable,
    ) {
        LocationFlowCoordinator(
            scope = scope,
            provider = locationServicesProvider,
            steps = locationSteps(
                provider = locationServicesProvider,
                skipLocationSharing = locationSharingStepState is LocationSharingStepState.Skip,
                skipAGpsIfLocationAvailable = skipAGpsStepIfLocationAvailable,
            ),
            locationSharingStepState = { updatedLocationSharingStepState.value },
            onComplete = { updatedOnComplete.value(it) },
        )
    }
}

@Composable
fun LocationFlowHost(
    coordinator: LocationFlowCoordinator,
    modifier: Modifier = Modifier,
) {
    val step by coordinator.currentStep.collectAsState()

    step?.let {
        when (it.id) {
            is StepId.Dialog -> DialogHandler(
                coordinator = coordinator,
                stepId = it.id,
                modifier = modifier,
            )

            is StepId.LocationPermission -> RequestLocationPermissionHandler(
                onGranted = { coordinator.enableAndNext() },
                onDenied = { coordinator.cancel() },
                onPermanentlyDenied = {
                    when (coordinator.locationSharingStepState()) {
                        is LocationSharingStepState.Skip -> coordinator.cancel()
                        is LocationSharingStepState.Show -> coordinator.next()
                    }
                },
                onDismissed = { coordinator.finish() },
            )
        }
    }
}

@Composable
private fun DialogHandler(
    coordinator: LocationFlowCoordinator,
    stepId: StepId.Dialog,
    modifier: Modifier,
) {
    BackHandler { coordinator.finish() }

    when (stepId) {
        StepId.Dialog.LocationSharing -> {
            val step = coordinator.locationSharingStepState() as? LocationSharingStepState.Show
            step?.let {
                LocationSharingDialog(
                    modifier = modifier,
                    onOpenSettingsClick = {
                        step.onOpenSettings()
                        coordinator.finish()
                    },
                    onManageMapsClick = {
                        step.onManageMaps()
                        coordinator.finish()
                    },
                    onCloseClick = { coordinator.finish() },
                )
            }
        }

        StepId.Dialog.EnableGps -> EnableGpsDialog(
            modifier = modifier,
            onEnableClick = { coordinator.enableAndNext() },
            onCancelClick = { coordinator.cancel() },
            onCloseClick = { coordinator.finish() },
        )

        StepId.Dialog.EnableAGps -> EnableAGpsDialog(
            modifier = modifier,
            onEnableClick = { coordinator.enableAndNext() },
            onCancelClick = { coordinator.cancel() },
            onCloseClick = { coordinator.finish() },
        )
    }
}

// TODO SHP-179 status bar blinking on MapScreen
@Composable
private fun RequestLocationPermissionHandler(
    onGranted: () -> Unit,
    onDenied: () -> Unit,
    onPermanentlyDenied: () -> Unit,
    onDismissed: () -> Unit,
) {
    val requestTimeMillis = remember { AtomicLong(-1L) }

    val permissionLauncher = rememberLauncherForLocationPermissionResult { result ->
        when (result.isGranted) {
            true -> onGranted()
            false -> {
                // if the permission request was denied immediately (without showing the system dialog),
                // elapsed time since request will be very short (below threshold),
                // so we can treat it as an automated denial
                val elapsed = SystemClock.elapsedRealtime() - requestTimeMillis.get()
                val isAutoDenied = requestTimeMillis.get() > 0
                        && elapsed < AUTOMATED_PERMISSION_RESULT_THRESHOLD_MS
                if (isAutoDenied) onPermanentlyDenied() else onDenied()
            }

            null -> onDismissed()
        }
    }

    LaunchedEffect(Unit) {
        requestTimeMillis.set(SystemClock.elapsedRealtime())
        permissionLauncher.launch()
    }
}
