package com.mudita.map.common.maps

import kotlinx.coroutines.flow.Flow
import net.osmand.data.QuadRect

interface OnMapClosedUseCase {
    data class Event(val fileName: String, val fileBounds: QuadRect?)
    operator fun invoke(): Flow<Event>
}
