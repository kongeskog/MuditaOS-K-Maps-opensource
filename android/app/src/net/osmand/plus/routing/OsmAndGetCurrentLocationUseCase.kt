package net.osmand.plus.routing

import com.mudita.map.common.maps.GetCurrentLocationUseCase
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import net.osmand.Location
import net.osmand.plus.OsmAndLocationProvider
import javax.inject.Inject
import kotlin.coroutines.resume

class OsmAndGetCurrentLocationUseCase @Inject constructor(
    private val locationProvider: OsmAndLocationProvider,
) : GetCurrentLocationUseCase {

    override suspend fun invoke(): Location? {
        locationProvider.getCurrentLocation()?.let {
            return it
        }

        val fromUpdates = withTimeoutOrNull(TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { coroutine ->
                var listener: OsmAndLocationProvider.OsmAndLocationListener? = null
                listener = OsmAndLocationProvider.OsmAndLocationListener { location ->
                    if (location != null) {
                        listener?.let { locationProvider.removeLocationListener(it) }
                        if (coroutine.isActive) {
                            coroutine.resume(location)
                        }
                    }
                }
                locationProvider.addLocationListener(listener)
                coroutine.invokeOnCancellation {
                    locationProvider.removeLocationListener(listener)
                }
            }
        }

        return fromUpdates
            ?: locationProvider.getFirstTimeRunDefaultLocation(null)
            ?: locationProvider.lastKnownLocation
            ?: locationProvider.lastStaleKnownLocation
    }

    companion object {
        private const val TIMEOUT_MILLIS = 10_000L
    }
}
