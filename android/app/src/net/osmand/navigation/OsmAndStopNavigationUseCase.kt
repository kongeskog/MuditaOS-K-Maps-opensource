package net.osmand.navigation

import com.mudita.map.common.navigation.StopNavigationUseCase
import net.osmand.plus.OsmandApplication
import javax.inject.Inject

class OsmAndStopNavigationUseCase @Inject constructor(
    private val app: OsmandApplication,
) : StopNavigationUseCase {

    override fun invoke() =
        app.stopNavigation()
}
