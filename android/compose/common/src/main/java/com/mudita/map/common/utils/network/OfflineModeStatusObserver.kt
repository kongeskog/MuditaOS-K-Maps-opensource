package com.mudita.map.common.utils.network

import com.mudita.kompakt.sdk.utils.OfflineModeStatusProvider
import kotlinx.coroutines.flow.Flow

interface OfflineModeStatusObserver {
    fun offlineModeEnabled(): Flow<Boolean>
    fun isOfflineModeEnabled(): Boolean
    suspend fun awaitOfflineStatusDisabled()
}
