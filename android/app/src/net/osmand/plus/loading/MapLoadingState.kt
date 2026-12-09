package net.osmand.plus.loading

import com.mudita.map.common.utils.LOADING_INDICATOR_DELAY_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import net.osmand.data.RotatedTileBox
import net.osmand.plus.OsmandApplication
import net.osmand.plus.resources.AsyncLoadingThread
import kotlin.math.roundToLong

@OptIn(ExperimentalCoroutinesApi::class)
class MapLoadingState(
    private val app: OsmandApplication,
    scope: CoroutineScope,
) {

    val isLoading: StateFlow<Boolean>

    init {
        isLoading = mapIsLoading()
            .stateIn(scope, SharingStarted.Eagerly, false)
    }

    private fun mapIsLoading(): Flow<Boolean> {
        val seed: Pair<MapLoad, MapLoad> = MapLoad.NotStarted to MapLoad.NotStarted
        return mapLoadsFlow()
            .scan(seed) { (_, old), new -> old to new }
            .transformLatest { (old, new) ->
                when (new) {
                    is MapLoad.NotStarted -> emit(true)
                    is MapLoad.InProgress -> {
                        if (old !is MapLoad.NotStarted) emit(true)
                    }

                    is MapLoad.Done -> emit(false)
                }
            }
            .transformLatest { loading ->
                if (loading) {
                    delay(LOADING_INDICATOR_DELAY_MS)
                    emit(true)
                } else {
                    emit(false)
                }
            }
    }

    private fun mapLoadsFlow(): Flow<MapLoad> = callbackFlow {
        var currentViewport: ViewportKey? = null

        val listener = object : AsyncLoadingThread.MapLoadListener {
            override fun onMapLoadStarted(tileBox: RotatedTileBox) {
                val key = ViewportKey.from(tileBox)
                trySend(MapLoad.InProgress(key))
                currentViewport = key
            }

            override fun onMapLoadFinished(interrupted: Boolean) {
                if (!interrupted) {
                    val key = currentViewport ?: return
                    trySend(MapLoad.Done(key))
                }
            }
        }
        app.resourceManager?.addMapLoadListener(listener)
        awaitClose { app.resourceManager?.removeMapLoadListener(listener) }
    }.onStart { emit(MapLoad.NotStarted) }.distinctUntilChanged()

    private sealed interface MapLoad {
        data object NotStarted : MapLoad
        data class InProgress(val key: ViewportKey) : MapLoad
        data class Done(val key: ViewportKey) : MapLoad
    }

    private data class ViewportKey(val zoom: Int, val lat: Long, val lon: Long) {
        companion object {
            fun from(box: RotatedTileBox): ViewportKey {
                val center = box.centerLatLon
                return ViewportKey(
                    zoom = box.zoom,
                    lat = (center.latitude * LAT_LON_PRECISION).roundToLong(),
                    lon = (center.longitude * LAT_LON_PRECISION).roundToLong(),
                )
            }
        }
    }

    private companion object {
        const val LAT_LON_PRECISION = 10_000.0
    }
}
