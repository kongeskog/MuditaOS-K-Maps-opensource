package com.mudita.onboarding.ui.downloadsuggestedmap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mudita.download.domain.CancelDownloadUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadRegions
import com.mudita.download.repository.models.Downloadable
import com.mudita.download.repository.models.MapFile
import com.mudita.download.repository.models.Resource
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.download.service.DownloadService
import com.mudita.download.ui.Action
import com.mudita.download.utils.DownloadNetworkMonitor
import com.mudita.download.utils.isItemDownloaded
import com.mudita.download.utils.isItemsDownloaded
import com.mudita.map.common.di.DispatcherQualifier
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.GetDownloadErrorNotificationUseCase
import com.mudita.map.common.download.GetDownloadProgressUseCase
import com.mudita.map.common.download.GetDownloadingStateUseCase
import com.mudita.map.common.maps.GetCurrentLocationUseCase
import com.mudita.map.common.utils.combine as complexCombine
import kotlinx.coroutines.flow.combine
import com.mudita.map.common.utils.firstNotNull
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.map.common.utils.network.NetworkStatus
import com.mudita.onboarding.domain.GetDownloadedMapFilesUseCase
import com.mudita.onboarding.domain.GetSuggestedMapResourceUseCase
import com.mudita.onboarding.ui.downloadsuggestedmap.OnboardingDownloadSuggestedMapAction.NavigateToDownloadMapManually
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharingStarted.Companion.WhileSubscribed
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import net.osmand.PlatformUtil
import net.osmand.data.LatLon
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnboardingDownloadSuggestedMapViewModel @Inject constructor(
    getDownloadingStateUseCase: GetDownloadingStateUseCase,
    getDownloadProgressUseCase: GetDownloadProgressUseCase,
    private val cancelDownloadUseCase: CancelDownloadUseCase,
    private val getCurrentLocationUseCase: GetCurrentLocationUseCase,
    private val getSuggestedMapResourceUseCase: GetSuggestedMapResourceUseCase,
    private val getDownloadedMapFilesUseCase: GetDownloadedMapFilesUseCase,
    private val memoryManager: MemoryManager,
    private val downloadNetworkMonitor: DownloadNetworkMonitor,
    private val getDownloadErrorNotificationUseCase: GetDownloadErrorNotificationUseCase,
    offlineModeStatusObserver: OfflineModeStatusObserver,
    networkManager: NetworkManager,
    @param:DispatcherQualifier.IO private val dispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _action = MutableSharedFlow<OnboardingDownloadSuggestedMapAction>()
    val action: SharedFlow<OnboardingDownloadSuggestedMapAction> = _action

    private val _downloadAction = MutableSharedFlow<Action>()
    val downloadAction: SharedFlow<Action> = _downloadAction

    private val itemToDownload = MutableStateFlow<ItemToDownload?>(null)
    private val downloadedItems = MutableStateFlow<Set<MapFile>?>(null)
    private val dialog = MutableStateFlow<DialogType?>(null)

    private val isOfflineModeEnabled: StateFlow<Boolean> = offlineModeStatusObserver.offlineModeEnabled()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val isNetworkAvailable: StateFlow<Boolean> = networkManager.networkStatus
        .map { it == NetworkStatus.Available }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val showNoNetworkContent = MutableStateFlow(false)
    private var determineSuggestedMapJob: Job? = null

    init {
        loadDownloadedItems()
        determineSuggestedMap()
        observeDownloadErrors()
    }

    val state: StateFlow<OnboardingDownloadSuggestedMapState> = complexCombine(
        showNoNetworkContent,
        isOfflineModeEnabled,
        itemToDownload,
        getDownloadingStateUseCase().onStart { emit(emptyMap()) },
        getDownloadProgressUseCase().onStart { emit(emptyMap()) },
        downloadedItems,
        dialog,
    ) { showNoNetwork, offlineModeEnabled, item, downloadingStateMap, downloadProgressMap, downloadedItemsSet, dialog ->
        if (item == null) {
            return@complexCombine OnboardingDownloadSuggestedMapState(
                item = null,
                dialog = dialog,
                offlineModeEnabled = offlineModeEnabled,
                contentType = if (showNoNetwork) ContentType.NoNetwork else ContentType.Default,
            )
        }

        val downloadable = item.downloadable
        val downloadingState = downloadingStateMap[downloadable.id] ?: DownloadingState.Default
        val downloadProgress = downloadProgressMap[downloadable.id] ?: DownloadProgress.Empty

        OnboardingDownloadSuggestedMapState(
            item = item,
            step = getCurrentStep(
                currentDownload = downloadable,
                downloadingState = downloadingState,
                alreadyDownloadedItems = downloadedItemsSet.orEmpty()
            ),
            downloadingState = downloadingState,
            downloadProgress = downloadProgress,
            dialog = dialog,
            offlineModeEnabled = offlineModeEnabled,
            contentType = ContentType.Default,
        )
    }.stateIn(
        viewModelScope,
        WhileSubscribed(),
        OnboardingDownloadSuggestedMapState(item = null)
    )

    fun onReloadClicked() {
        if (!isNetworkAvailable.value) return
        determineSuggestedMap()
    }

    fun onSkipClicked() {
        dialog.value = DialogType.SkipSetup
    }

    fun onDialogDismissed() {
        if (dialog.value == DialogType.NoWifiConnection) {
            downloadNetworkMonitor.cancel()
        }
        dialog.value = null
    }

    fun onBackPressed() {
        if (dialog.value == null) {
            dialog.value = DialogType.SkipSetup
        } else {
            dialog.value = null
        }
    }

    fun startDownload() = viewModelScope.launch {
        if (!isNetworkAvailable.value) {
            dialog.value = DialogType.NoNetworkConnection
            return@launch
        }

        state.value.item?.let { item ->
            val onlyWiFiNotAvailable = downloadNetworkMonitor.checkOnlyWiFiNotAvailable(
                viewModelScope,
                ::onReDownloadOnWiFiAvailable
            )
            when {
                onlyWiFiNotAvailable -> dialog.value = DialogType.NoWifiConnection

                !memoryManager.hasEnoughSpace(getDownloadSize(item.downloadable)) ->
                    dialog.value = DialogType.MemoryError

                else -> _downloadAction.emit(Action.Download(item.downloadable))
            }
        }
    }

    fun cancelDownload() = viewModelScope.launch {
        state.value.item?.let {
            _downloadAction.emit(Action.CancelDownload(it.downloadable))
            cancelDownloadUseCase()
        }
    }

    private fun loadDownloadedItems() = viewModelScope.launch(dispatcher) {
        downloadedItems.value = getDownloadedMapFilesUseCase()
    }

    private fun determineSuggestedMap() {
        var showNoNetworkOnStart = true

        determineSuggestedMapJob?.cancel()
        determineSuggestedMapJob = combine(
            isOfflineModeEnabled,
            isNetworkAvailable
        ) { offline, networkAvailable -> offline to networkAvailable }
            .distinctUntilChanged()
            .transformLatest { (offline, networkAvailable) ->
                when {
                    offline -> {
                        showNoNetworkOnStart = false
                        showNoNetworkContent.value = false
                        dialog.value = null
                    }

                    networkAvailable -> {
                        showNoNetworkOnStart = false
                        showNoNetworkContent.value = false
                        val location = getCurrentLocationUseCase()
                        if (location == null) {
                            _action.emit(NavigateToDownloadMapManually)
                            return@transformLatest
                        }
                        emitAll(
                            getSuggestedMapResourceUseCase(LatLon(location.latitude, location.longitude))
                                .onEach { if (it == null) _action.emit(NavigateToDownloadMapManually) }
                                .filterNotNull()
                                .map { buildItemToDownload(it) }
                        )
                    }

                    showNoNetworkOnStart -> showNoNetworkContent.value = true
                }
            }
            .onEach { itemToDownload.value = it }
            .catch { e ->
                log.error("Error while getting suggested map", e)
                _action.emit(NavigateToDownloadMapManually)
            }
            .flowOn(dispatcher)
            .launchIn(viewModelScope)
    }

    private fun observeDownloadErrors() = viewModelScope.launch {
        getDownloadErrorNotificationUseCase()
            .collect { (id, errorState) ->
                val item = itemToDownload.value ?: return@collect
                if (item.downloadable.id != id) return@collect
                when (errorState) {
                    is DownloadingState.ErrorState.InternetConnectionError,
                    is DownloadingState.ErrorState.InternetConnectionRetryFailed ->
                        if (!isOfflineModeEnabled.value) {
                            dialog.value = DialogType.DownloadInterrupted
                        }

                    is DownloadingState.ErrorState.IoError,
                    is DownloadingState.ErrorState.MemoryNotEnough ->
                        dialog.value = DialogType.MemoryError

                    else -> Unit
                }
            }
    }

    private suspend fun buildItemToDownload(suggested: Resource): ItemToDownload =
        when (suggested) {
            is ResourceGroup -> {
                val alreadyDownloaded = downloadedItems.firstNotNull()
                val remainingToDownload = suggested.allDownloadItems
                    .filterNot { alreadyDownloaded.isItemDownloaded(it) }
                val downloadable = DownloadRegions(
                    id = suggested.id,
                    regions = remainingToDownload.ifEmpty { suggested.allDownloadItems }
                )
                ItemToDownload(
                    name = suggested.name,
                    downloadable = downloadable,
                    totalSize = downloadable.totalSize
                )
            }

            is DownloadItem -> {
                ItemToDownload(
                    name = suggested.name,
                    downloadable = suggested,
                    totalSize = suggested.getSizeAsMB()
                )
            }

            else -> throw IllegalArgumentException("Unsupported resource type: $suggested")
        }

    private fun getDownloadSize(downloadable: Downloadable): Double = when (downloadable) {
        is DownloadItem -> downloadable.getFullSize()
        is DownloadRegions -> downloadable.totalSize
    }

    private fun getCurrentStep(
        currentDownload: Downloadable,
        downloadingState: DownloadingState,
        alreadyDownloadedItems: Set<MapFile>,
    ): Step {
        val downloaded = when (currentDownload) {
            is DownloadItem -> alreadyDownloadedItems.isItemDownloaded(currentDownload) || currentDownload.downloaded
            is DownloadRegions -> alreadyDownloadedItems.isItemsDownloaded(currentDownload) || currentDownload.regions.all { it.downloaded }
        }

        return when {
            downloaded -> Step.FINISHED
            downloadingState == DownloadingState.Default -> Step.IDLE
            else -> Step.IN_PROGRESS
        }
    }

    private fun onReDownloadOnWiFiAvailable() {
        dialog.value = null
        startDownload()
    }

    companion object {
        private val log = PlatformUtil.getLog(DownloadService::class.java)
    }
}
