package net.osmand.plus.resources

import com.mudita.map.common.maps.OnMapClosedUseCase
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import net.osmand.data.QuadRect
import net.osmand.plus.OsmandApplication

class OsmAndOnMapClosedUseCase @Inject constructor(
    private val application: OsmandApplication,
) : OnMapClosedUseCase {
    override fun invoke(): Flow<OnMapClosedUseCase.Event> = callbackFlow {
        val listener = object : ResourceManager.ResourceListener {
            override fun onMapsIndexed(changedFileNames: Set<String>) = Unit

            override fun onMapClosed(fileName: String, fileBounds: QuadRect?) {
                trySend(OnMapClosedUseCase.Event(fileName, fileBounds))
            }
        }

        val resourceManager = application.resourceManager
        resourceManager?.addResourceListener(listener)
        awaitClose { resourceManager?.removeResourceListener(listener) }
    }
}
