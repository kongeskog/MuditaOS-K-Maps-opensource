package net.osmand.plus.activities.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mudita.download.domain.GetDownloadsQueueUseCase
import com.mudita.download.repository.mappers.toDownloadItems
import com.mudita.download.ui.Action
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.GetDownloadingStateUseCase
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import com.mudita.map.ui.MapAction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.transform
import javax.inject.Inject

@HiltViewModel
class MapActivityViewModel @Inject constructor(
    private val getDownloadsQueueUseCase: GetDownloadsQueueUseCase,
    private val offlineModeStatusObserver: OfflineModeStatusObserver,
    private val getDownloadingStateUseCase: GetDownloadingStateUseCase,
) : ViewModel() {

    private val _action = Channel<MapAction>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val action = _action.receiveAsFlow()

    init {
        observeOfflineModeForSnackbar()
    }

    fun downloadAction(): Flow<Action> =
        flow { emit(getDownloadsQueueUseCase()) }
            .transform { result ->
                val queueModel = result.getOrNull()
                if (queueModel.isNullOrEmpty()) return@transform
                emit(Action.Download(queueModel.toDownloadItems()))
            }

    private fun observeOfflineModeForSnackbar() {
        offlineModeStatusObserver.offlineModeEnabled()
            .distinctUntilChanged()
            .onEach { isOffline ->
                val downloadingState = getDownloadingStateUseCase().value
                val isAnyDownloading = downloadingState.isNotEmpty() && downloadingState.values.any {
                    it is DownloadingState.Downloading ||
                            it is DownloadingState.Queued ||
                            it is DownloadingState.ErrorState
                }
                if (isOffline && isAnyDownloading) {
                    _action.trySend(MapAction.ShowOfflinePlusSnackbar)
                }
            }
            .launchIn(viewModelScope)
    }
}
