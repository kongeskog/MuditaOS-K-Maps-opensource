package com.mudita.map.common.ui

import android.Manifest
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Result of location permission request.
 *
 * @property isGranted True if at least one location permission (fine or coarse) was granted,
 * null if the permission state is undetermined (e.g., after going background -> foreground)
 */
data class LocationPermissionResult(
    val isGranted: Boolean?,
)

/**
 * Wrapper for launching location permission requests.
 */
class LocationPermissionLauncher internal constructor(
    private val launcher: ManagedActivityResultLauncher<Array<String>, Map<String, @JvmSuppressWildcards Boolean>>
) {
    /**
     * Launch the location permission request dialog.
     */
    fun launch() {
        launcher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }
}

/**
 * Creates and remembers a launcher for requesting location permissions (ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION).
 *
 * This is a wrapper around [rememberLauncherForActivityResult] that simplifies location permission requests.
 *
 * @param onResult Callback invoked when the permission request is completed with the result
 * @return LocationPermissionLauncher that can be used to launch the permission request
 *
 * @sample
 * ```
 * val launcher = rememberLauncherForLocationPermissionResult { result ->
 *     if (result.isGranted) {
 *         // At least one location permission granted
 *     }
 * }
 *
 * // Later, trigger the permission request
 * launcher.launch()
 * ```
 */
@Composable
fun rememberLauncherForLocationPermissionResult(
    onResult: (LocationPermissionResult) -> Unit
): LocationPermissionLauncher {
    val activityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION]
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION]

        val isGranted = when {
            // Example situation: after going background -> foreground
            fineGranted == null && coarseGranted == null -> null
            else -> fineGranted == true || coarseGranted == true
        }

        onResult(LocationPermissionResult(isGranted))
    }

    return remember(activityLauncher) {
        LocationPermissionLauncher(activityLauncher)
    }
}
