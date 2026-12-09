package net.osmand.plus.resources

import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class IsMapUpdateAvailableUseCaseImpl @Inject constructor(
    private val detector: LocalMapUpdatesDetector,
) : IsMapUpdateAvailableUseCase {
    override fun invoke(): Flow<Boolean> =
        detector.updates.map { it.isNotEmpty() }.distinctUntilChanged()
}
