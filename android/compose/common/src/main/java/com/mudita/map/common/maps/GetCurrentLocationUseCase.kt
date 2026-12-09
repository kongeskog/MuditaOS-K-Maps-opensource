package com.mudita.map.common.maps

import net.osmand.Location

interface GetCurrentLocationUseCase {
    suspend operator fun invoke(): Location?
}
