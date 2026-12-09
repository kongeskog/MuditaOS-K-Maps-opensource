package com.mudita.map.common.utils.network

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import com.mudita.kompakt.sdk.utils.OfflineModeStatusProvider as KompaktOfflineModeStatusProvider

class OfflineModeStatusObserverImpl @Inject constructor(
    @ApplicationContext appContext: Context,
) : OfflineModeStatusObserver {
    private val statusProvider = KompaktOfflineModeStatusProvider.with(appContext)

    override fun offlineModeEnabled(): Flow<Boolean> {
        return statusProvider.observeOfflineModeStatus()
            .map { status -> status == KompaktOfflineModeStatusProvider.OfflineModeStatus.ON }
            .distinctUntilChanged()
    }

    override fun isOfflineModeEnabled(): Boolean =
        statusProvider.offlineModeStatus() == KompaktOfflineModeStatusProvider.OfflineModeStatus.ON

    override suspend fun awaitOfflineStatusDisabled() {
        statusProvider.observeOfflineModeStatus().first {
            it == KompaktOfflineModeStatusProvider.OfflineModeStatus.OFF
        }
    }

}
