package com.mudita.map.common.maps

import kotlinx.coroutines.flow.Flow

interface IsMapUpdateAvailableUseCase {
    operator fun invoke(): Flow<Boolean>
}
