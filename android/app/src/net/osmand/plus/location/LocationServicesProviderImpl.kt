package net.osmand.plus.location

import android.content.Context
import android.location.LocationManager
import com.mudita.kompakt.sdk.internal.KompaktSdk
import com.mudita.map.common.di.DispatcherQualifier
import com.mudita.map.common.location.LocationServicesProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.osmand.plus.OsmAndLocationProvider
import javax.inject.Inject

class LocationServicesProviderImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val osmAndLocationProvider: OsmAndLocationProvider,
    private val sdk: KompaktSdk,
    @DispatcherQualifier.IO private val ioDispatcher: CoroutineDispatcher,
) : LocationServicesProvider {

    override fun shouldRequestLocationPermission(): Boolean =
        !OsmAndLocationProvider.isLocationPermissionAvailable(context)

    override fun shouldPromptEnableGps(): Boolean = !sdk.isLocationEnabled()

    override fun shouldPromptEnableAGps(): Boolean =
        sdk.isLocationEnabled() && !sdk.isAgpsEnabled() && !sdk.isOfflineModeEnabled()

    override fun enableGps() = sdk.setLocationEnabled(true)

    override fun enableAGps() = sdk.setAgpsEnabled(true)

    override fun isLocationAvailable(): Boolean {
        return osmAndLocationProvider.currentLocation != null
    }

    override fun resumeAllUpdates() = osmAndLocationProvider.resumeAllUpdates()

    override suspend fun awaitGpsEnabled(timeoutMs: Long): Boolean = withContext(ioDispatcher) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        withTimeoutOrNull(timeoutMs) {
            while (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) delay(50)
            true
        } ?: false
    }
}
