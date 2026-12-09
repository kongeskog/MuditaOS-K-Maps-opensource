package net.osmand.plus.resources

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Lifecycle.Event.ON_START
import androidx.lifecycle.Lifecycle.Event.ON_STOP
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.LifecycleEventObserver
import com.mudita.download.repository.DownloadRepository
import com.mudita.map.common.di.ApplicationLifecycle
import com.mudita.map.common.di.ApplicationScope
import com.mudita.map.common.di.DispatcherQualifier
import com.mudita.map.common.maps.MapUpdateInfo
import com.mudita.map.common.sharedPrefs.SettingsPreference
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.maps.data.api.modelOrNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class LocalMapUpdatesDetector @Inject constructor(
    private val networkManager: NetworkManager,
    private val downloadRepository: DownloadRepository,
    private val settingsPreference: SettingsPreference,
    @DispatcherQualifier.IO
    private val ioDispatcher: CoroutineDispatcher,
    @DispatcherQualifier.Main
    private val mainDispatcher: CoroutineDispatcher,
    @ApplicationScope
    private val scope: CoroutineScope,
    @ApplicationLifecycle
    private val lifecycle: Lifecycle
) {
    private val _updates = MutableStateFlow<List<MapUpdateInfo>>(emptyList())

    val updates: StateFlow<List<MapUpdateInfo>> = _updates.asStateFlow()

    fun attach() {
        settingsPreference.isMapUpdatesBadgeEnabled
            .distinctUntilChanged()
            .flatMapLatest { enabled ->
                if (!enabled) {
                    flowOf(emptyList())
                } else {
                    lifecycle.foregrounded().transformLatest { foreground ->
                        if (foreground) {
                            emitAll(networkManager.networkStatus.flatMapLatest { checkForUpdates() })
                        }
                    }
                }
            }
            .onEach { _updates.value = it }
            .launchIn(scope)
    }

    private fun Lifecycle.foregrounded(): Flow<Boolean> = callbackFlow {
        val observer = LifecycleEventObserver { _, event ->
            if (event == ON_START) trySend(true)
            if (event == ON_STOP) trySend(false)
        }
        trySend(currentState.isAtLeast(STARTED))

        addObserver(observer)
        awaitClose { removeObserver(observer) }
    }.distinctUntilChanged().flowOn(mainDispatcher)

    private fun checkForUpdates(): Flow<List<MapUpdateInfo>> = combine(
        downloadRepository.observeLocalFiles(),
        remoteVersions(),
    ) { local, remote ->
        local.mapNotNull { (basename, file) ->
            val remoteVersion = remote[basename] ?: 0
            val localVersion = file.lastModified()
            if (remoteVersion > localVersion) MapUpdateInfo(basename, localVersion, remoteVersion) else null
        }
    }.flowOn(ioDispatcher)

    private fun remoteVersions(): Flow<Map<String, Long>> =
        downloadRepository.getIndexesList()
            .mapNotNull { it.modelOrNull }
            .map { group ->
                group.allDownloadItems
                    .mapNotNull { item -> item.timestamp?.let { item.getBasename() to it } }
                    .toMap()
            }
            .distinctUntilChanged()
}
