package com.mudita.download.ui

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mudita.download.R
import com.mudita.download.domain.CancelDownloadUseCase
import com.mudita.download.domain.DeleteDownloadFromDbUseCase
import com.mudita.download.domain.DeleteMapUseCase
import com.mudita.download.domain.GetIndexesUseCase
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadRegions
import com.mudita.download.repository.models.Downloadable
import com.mudita.download.repository.models.LocalIndex
import com.mudita.download.repository.models.MapFile
import com.mudita.download.repository.models.Resource
import com.mudita.download.repository.models.ResourceGroup
import com.mudita.download.repository.models.getFullDownloadSize
import com.mudita.download.repository.models.removeById
import com.mudita.download.repository.utils.DownloadManager
import com.mudita.download.ui.DownloadViewModel.DownloadState.CurrentPageInfo
import com.mudita.download.ui.DownloadViewModel.DownloadState.TabLoadingStatus
import com.mudita.download.usecase.SetDownloadPausedUseCase
import com.mudita.download.utils.DownloadNetworkMonitor
import com.mudita.download.utils.isItemDownloaded
import com.mudita.download.utils.loadObfData
import com.mudita.map.common.IntentHandler
import com.mudita.map.common.di.DispatcherQualifier
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.GetDownloadErrorNotificationUseCase
import com.mudita.map.common.download.GetDownloadProgressUseCase
import com.mudita.map.common.download.GetDownloadingStateUseCase
import com.mudita.map.common.maps.IsMapUpdateAvailableUseCase
import com.mudita.map.common.navigation.Screen
import com.mudita.map.common.savedstate.SavedStateStringSet
import com.mudita.map.common.utils.LOADING_INDICATOR_DELAY_MS
import com.mudita.map.common.utils.memory.MemoryManager
import com.mudita.map.common.utils.network.DownloadsNetworkStatus
import com.mudita.map.common.utils.network.NetworkManager
import com.mudita.map.common.utils.network.NetworkStatus
import com.mudita.map.common.utils.network.OfflineModeStatusObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.osmand.IndexConstants
import net.osmand.map.OsmandRegions
import retrofit2.HttpException
import java.io.File
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import com.mudita.maps.data.api.Resource as ResourceData

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val networkManager: NetworkManager,
    private val memoryManager: MemoryManager,
    private val downloadNetworkMonitor: DownloadNetworkMonitor,
    private val getIndexesUseCase: GetIndexesUseCase,
    private val deleteMapUseCase: DeleteMapUseCase,
    private val deleteDownloadFromDbUseCase: DeleteDownloadFromDbUseCase,
    private val cancelDownloadUseCase: CancelDownloadUseCase,
    private val setDownloadPausedUseCase: SetDownloadPausedUseCase,
    private val getDownloadingStateUseCase: GetDownloadingStateUseCase,
    private val getDownloadProgressUseCase: GetDownloadProgressUseCase,
    private val offlineModeStatusObserver: OfflineModeStatusObserver,
    getDownloadErrorNotificationUseCase: GetDownloadErrorNotificationUseCase,
    private val isMapUpdateAvailableUseCase: IsMapUpdateAvailableUseCase,
    private val savedStateHandle: SavedStateHandle,
    @DispatcherQualifier.IO private val dispatcher: CoroutineDispatcher,
    private val osmandRegions: OsmandRegions
) : ViewModel(), IntentHandler<DownloadViewModel.Intent> {

    private val _uiState = MutableStateFlow(DownloadState(
        isInitialSetup = savedStateHandle.get<Boolean>(Screen.ITEM_FLAG) ?: false
    ))
    val uiState: StateFlow<DownloadState> = _uiState.asStateFlow()

    private val _action = MutableStateFlow<Action>(Action.Empty)
    val action: StateFlow<Action> = _action.asStateFlow()

    private val requestedDownloadIds = SavedStateStringSet(savedStateHandle, KEY_REQUESTED_DOWNLOAD_IDS)

    val errorNotifications: Flow<Pair<Downloadable, DownloadingState.ErrorState?>> =
        getDownloadErrorNotificationUseCase()
            .map { (id, errorState) -> allDownloadableItems[id]?.to(errorState) }
            .filterNotNull()

    private val pages = ArrayDeque<Page>()

    private class Page(
        val resources: List<Resource>,
        val downloadRegions: DownloadRegions? = null,
        var id: String = PAGE_ROOT_ID,
    )

    private val titles = ArrayDeque<String>()

    private val allMaps = mutableListOf<Resource>()
    private val allDownloadableItems = mutableMapOf<String, Downloadable>()
    private var downloadedItems = linkedSetOf<MapFile>()
    private var isLoadingDownloadedItems = true
    private var localIndexes = emptyList<LocalIndex>()

    private var downloadedMapsDuplicates = listOf<String>()
    private var shouldUpdateDownloadItemsAfterEdit: Boolean = false
    private var downloadedTabLoaderJob: Job? = null
    private var allMapsTabLoaderJob: Job? = null

    private var rootResourceGroup: ResourceGroup? = null

    private var isLoadingMaps = false
    private var regionsLoaded = false

    init {
        startDownloadedTabLoaderJob()
        observeUiState()
        collectOfflineModeStatus()
        collectNetworkStatus()
        collectDownloadingState()
        collectDownloadProgress()
        observeRegionsLoaded()
        observeMapUpdatesBadge()
    }

    override fun obtainIntent(intent: Intent) {
        when (intent) {
            is Intent.SearchQueryChange -> {
                onSearchQueryChanged(intent.value)
            }
        }
    }

    private fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        search(query)
    }

    private fun startDownloadedTabLoaderJob() {
        downloadedTabLoaderJob = viewModelScope.launch {
            delay(LOADING_INDICATOR_DELAY_MS)
            _uiState.update { it.copy(downloadTabLoadingStatus = TabLoadingStatus.LOADING) }
        }
    }

    private fun startAllMapsTabLoaderJob() {
        allMapsTabLoaderJob?.cancel()
        allMapsTabLoaderJob = viewModelScope.launch {
            delay(LOADING_INDICATOR_DELAY_MS)
            _uiState.update { it.copy(allMapsTabLoadingStatus = TabLoadingStatus.LOADING) }
        }
    }

    private fun collectDownloadingState() {
        getDownloadingStateUseCase()
            .onEach(::onDownloadingStateChanged)
            .launchIn(viewModelScope)
    }

    private fun observeMapUpdatesBadge() {
        isMapUpdateAvailableUseCase()
            .onEach { available ->
                _uiState.update { it.copy(showDownloadTabBadge = available && !it.isInitialSetup) } }
            .launchIn(viewModelScope)
    }

    private fun collectOfflineModeStatus() {
        offlineModeStatusObserver
            .offlineModeEnabled()
            .onEach { enabled ->
                _uiState.update { it.copy(offlineModeEnabled = enabled) }
            }
            .launchIn(viewModelScope)
    }

    private fun collectDownloadProgress() {
        getDownloadProgressUseCase()
            .onEach(::onDownloadProgress)
            .launchIn(viewModelScope)
    }

    private fun observeRegionsLoaded() {
        DownloadManager.regionsLoaded
            .onEach { loaded ->
                regionsLoaded = loaded
                modifyState()
            }
            .launchIn(viewModelScope)
    }

    private fun collectNetworkStatus() = viewModelScope.launch {
        networkManager.networkStatus.distinctUntilChanged()
            .collectLatest { status ->
                _uiState.update {
                    val isNetworkAvailable = status == NetworkStatus.Available && !it.offlineModeEnabled
                    it.copy(isNetworkAvailable = isNetworkAvailable)
                }
                loadMaps()
            }
    }

    private suspend fun loadMaps() {
        if (isLoadingMaps) return
        isLoadingMaps = true
        try {
            // Start loader here instead of init to show loader not only on screen start,
            // but also when network wasn't available at start, and became available later
            startAllMapsTabLoaderJob()
            getResources().collect {}  // Might load the cached ResourceGroups.
        } finally {
            isLoadingMaps = false
        }
    }

    fun cancelDownload(item: Downloadable) {
        setDownloadPausedUseCase(true)
        _action.update { Action.CancelDownload(item) }
    }

    private fun onDownloadProgress(downloadProgressMap: Map<String, DownloadProgress>) {
        _uiState.update { it.copy(downloadProgressMap = downloadProgressMap) }
    }

    fun updateMap(localMap: LocalIndex) {
        viewModelScope.launch(dispatcher) {
            val downloadItem = findDownloadItem(localMap) ?: return@launch
            if (checkInternetAndMemory(downloadItem, downloadItem.getFullSize())) {
                downloadMap(downloadItem)
            }
        }
    }

    fun deleteMap(localMap: LocalIndex) {
        val downloadItem = findDownloadItem(localMap)
        if (uiState.value.isDownloading(localMap)) cancelDownloadUseCase()
        if (uiState.value.isQueued(localMap) && downloadItem != null) {
            viewModelScope.launch(dispatcher) {
                deleteDownloadFromDbUseCase(downloadItem.fileName)
            }
            DownloadManager.downloadQueue.removeById(downloadItem)
        }
        downloadItem?.downloaded = false
        viewModelScope.launch(dispatcher) {
            deleteMapUseCase(localMap)
        }
        downloadedItems.remove(localMap)
        localIndexes = localIndexes - localMap
        deleteDuplicatedMapIfNeeded(localMap)
        modifyState()

        if (_uiState.value.downloadedItems.isEmpty()) cancelEditMode()
    }

    private fun deleteDuplicatedMapIfNeeded(map: LocalIndex) {
        val fileName = map.file.name
        if (downloadedMapsDuplicates.contains(fileName)) {
            downloadedMapsDuplicates = downloadedMapsDuplicates.minus(fileName)
            shouldUpdateDownloadItemsAfterEdit = true
        }
    }

    fun cancelUpdate(localMap: LocalIndex) {
        setDownloadPausedUseCase(true)
        findDownloadItem(localMap)?.also { downloadItem ->
            _action.update { Action.CancelDownload(downloadItem) }
        }
    }

    private fun onDownloadingStateChanged(stateMap: Map<String, DownloadingState>) {
        _uiState.update { it.copy(downloadingStateMap = stateMap) }
    }

    fun onInitialSetupNoWiFiDialogDismissed() {
        downloadNetworkMonitor.cancel()
        _action.update { Action.Empty }
    }

    fun onActionCanceled() {
        setDownloadPausedUseCase(false)
        _action.update { Action.Empty }
    }

    fun onDownloadStarted() {
        onActionCanceled()
    }

    fun onDownloadCanceled(downloadable: Downloadable? = null) {
        downloadable?.let(::untrackRequestedDownload)
        onActionCanceled()
    }

    fun goToPreviousPage(): Boolean {
        if (pages.size <= 1) return false
        titles.removeLastOrNull()
        pages.removeLastOrNull()
        modifyState()
        return true
    }

    fun refreshLocalIndexAfterEdit(
        indexFileNames: Map<String, String>,
        indexFiles: Map<String, File>,
        getLocalPath: (String?) -> File,
        getSdCardPath: (String?) -> File?,
    ) {
        if (shouldUpdateDownloadItemsAfterEdit) {
            shouldUpdateDownloadItemsAfterEdit = false
            getLocalIndexData(
                readFiles = true,
                indexFileNames = indexFileNames,
                indexFiles = indexFiles,
                getLocalPath = getLocalPath,
                getSdCardPath = getSdCardPath
            )
        }
    }

    fun clearSearchState() {
        pages.clear()
        pages.add(Page(allMaps.toList()))
        titles.clear()
        _uiState.update { it.copy(isSearchResultEmpty = false, searchQuery = "", searchMode = false) }
        modifyState()
    }

    fun cancelSearchMode() {
        _action.update { Action.CancelSearch }
    }

    fun enterSearchMode() {
        _uiState.update { it.copy(searchMode = true) }
    }

    fun closeSearchMode() {
        _uiState.update { it.copy(searchMode = false) }
    }

    private fun cancelEditMode() {
        _action.update { Action.CancelEditMode }
    }

    fun search(query: String) {
        pages.clear()
        _uiState.update { it.copy(isSearchResultEmpty = false) }
        if (query.isNotBlank()) {
            val downloadIndexes = mutableSetOf<Resource>()
            allMaps.forEach {
                it as ResourceGroup
                if (it.name.contains(query, true)) {
                    downloadIndexes.add(it)
                }
            }
            allMaps.forEach {
                it as ResourceGroup
                searchAndAddResources(query, it, downloadIndexes)
            }
            val (itemsStartingWithQuery, itemsNotStartingWithQuery) = downloadIndexes.partition {
                when (it) {
                    is ResourceGroup -> it.name.startsWith(prefix = query, ignoreCase = true)
                    is DownloadItem -> it.name.startsWith(prefix = query, ignoreCase = true)
                    is DownloadRegions -> false
                }
            }
            pages.add(
                Page(
                    resources = itemsStartingWithQuery.plus(itemsNotStartingWithQuery),
                    id = PAGE_SEARCH_ID
                )
            )
            if (downloadIndexes.isEmpty()) {
                _uiState.update { it.copy(isSearchResultEmpty = true) }
            }
        }
        modifyState()
    }

    private fun getUniqueFiles(files: List<LocalIndex>): List<LocalIndex> {
        val uniqueFilesMap = mutableMapOf<String, LocalIndex>()
        val result = mutableListOf<LocalIndex>()

        for (file in files) {
            val fileName = file.file.name
            if (!uniqueFilesMap.containsKey(fileName) || file.file.lastModified() > uniqueFilesMap[fileName]!!.file.lastModified()) {
                uniqueFilesMap[fileName] = file
            }
        }

        downloadedMapsDuplicates = files.groupingBy { it.file.name }
            .eachCount()
            .filter { it.value >= 2 }
            .map { it.key }

        result.addAll(uniqueFilesMap.values)
        return result
    }

    fun getLocalIndexData(
        readFiles: Boolean,
        indexFileNames: Map<String, String>,
        indexFiles: Map<String, File>,
        getLocalPath: (String?) -> File,
        getSdCardPath: (String?) -> File?,
        vararg indexTypes: LocalIndexType?
    ) {
        viewModelScope.launch(dispatcher) {
            val result: MutableList<LocalIndex> = mutableListOf()
            var types: Array<out LocalIndexType?> = indexTypes
            if (types.isEmpty()) {
                types = LocalIndexType.values()
            }
            for (type in types) {
                when (type) {
                    LocalIndexType.MAP_DATA -> {
                        loadObfData(
                            dataPath = getLocalPath(IndexConstants.MAPS_PATH),
                            result = result,
                            readFiles = readFiles,
                            indexFileNames = indexFileNames,
                            indexFiles = indexFiles,
                            osmandRegions = osmandRegions,
                        )
                        getSdCardPath(IndexConstants.MAPS_PATH)?.let {
                            loadObfData(
                                dataPath = it,
                                result = result,
                                readFiles = readFiles,
                                indexFileNames = indexFileNames,
                                indexFiles = indexFiles,
                                osmandRegions = osmandRegions,
                            )
                        }
                    }

                    else -> Unit
                }
            }
            downloadedItems = getUniqueFiles(result)
                .filter {
                    it.type == LocalIndexType.MAP_DATA &&
                            it.fileName.contains(DEFAULT_WORLD_MAP_FILENAME).not()
                }
                .also(::updateIsUpdateAvailableState)
                .let(::LinkedHashSet)

            localIndexes = downloadedItems.filterIsInstance<LocalIndex>()
                .sortedByDescending { it.file.lastModified() }
            isLoadingDownloadedItems = false
            collectDownloadingItems()
        }
    }

    fun onItemClicked(
        resource: Resource,
        isSearchMode: Boolean,
    ) {
        viewModelScope.launch(dispatcher) {
            when (resource) {
                is DownloadItem -> {
                    if (checkInternetAndMemory(resource, resource.getFullSize())) downloadMap(resource)
                }

                is ResourceGroup -> {
                    if (isSearchMode) {
                        clearSearchState()
                        cancelSearchMode()
                    }
                    val (resources, downloadRegions) = computePageContent(resource)
                    pages.add(
                        Page(
                            resources = resources,
                            downloadRegions = downloadRegions,
                            id = resource.id,
                        )
                    )
                    titles.add(resource.name)
                }

                is DownloadRegions -> {
                    var downloadSize = 0.0
                    resource.regions.forEach {
                        var size = it.getFullDownloadSize()
                        if (downloadedItems.isItemDownloaded(it)) {
                            it.downloaded = true
                            size = 0.0
                        }
                        downloadSize += size
                    }
                    if (_uiState.value.isInitialSetup) {
                        if (checkInternetAndMemory(resource, downloadSize)) {
                            downloadMap(resource)
                        }
                    } else {
                        downloadMap(resource)
                    }
                }
            }
            modifyState()
        }
    }

    fun onReloadClicked() {
        viewModelScope.launch { loadMaps() }
    }

    fun onSkipInitialSetupClicked() {
        _action.update { Action.ConfirmSkipInitialSetup }
    }

    private inline fun <reified T : DownloadingState> getMapsWithState(): List<DownloadItem> =
        uiState.value.downloadingStateMap.mapNotNull { (id, state) ->
            if (state is T) allDownloadableItems[id] as? DownloadItem else null
        }

    private fun observeUiState() {
        uiState.onEach { collectDownloadingItems() }.launchIn(viewModelScope)
    }

    private fun collectDownloadingItems() {
        val localIndexes = localIndexes
        val downloadedMaps = localIndexes.filter { it.updateAvailable }.toMutableList()
        val mapsWithUpdateAvailable = localIndexes.filter { !it.updateAvailable }.toMutableList()

        val queuedFiles = getMapsWithState<DownloadingState.Queued>()
        val downloadingFiles = getMapsWithState<DownloadingState.Downloading>()
        val preparingFiles = getMapsWithState<DownloadingState.PreparingMap>()
        val errorDownloads = getMapsWithState<DownloadingState.ErrorState>()
        val set = linkedSetOf<MapFile>()
        set.addAll(errorDownloads)
        set.addAll(downloadingFiles)
        set.addAll(preparingFiles)
        set.addAll(queuedFiles)
        set.addAll(downloadedMaps)
        set.addAll(mapsWithUpdateAvailable)
        downloadedItems = LinkedHashSet(set.distinctBy { it.getBasename() })
        modifyState()
    }

    fun findDownloadItem(mapFile: MapFile): DownloadItem? =
        allMaps.firstNotNullOfOrNull { resource ->
            when (resource) {
                is DownloadItem ->
                    if (resource.getBasename() == mapFile.getBasename()) resource else null

                is ResourceGroup ->
                    resource.allDownloadItems.firstNotNullOfOrNull { item ->
                        if (item.getBasename() == mapFile.getBasename()) item else null
                    }

                else ->
                    null
            }
        }

    fun isUpdatedAvailable(downloadable: Downloadable): Boolean =
        when (downloadable) {
            is DownloadItem -> {
                localIndexes.firstNotNullOfOrNull { localIndex ->
                    localIndex.takeIf { it.getBasename() == downloadable.getBasename() }
                }?.updateAvailable == true
            }

            is DownloadRegions -> false
        }

    private fun getResources(): Flow<Unit> =
        getIndexesUseCase()
            .onEach {
                when (it) {
                    is ResourceData.Error -> {
                        when (it.throwable) {
                            is UnknownHostException, is SocketException, is SocketTimeoutException, is HttpException -> {
                                _uiState.update { state -> state.copy(isNetworkAvailable = false) }
                                modifyState()
                            }
                        }
                    }

                    is ResourceData.Loading -> Unit
                    is ResourceData.Success -> {
                        allMaps.clear()
                        allMaps.addAll(it.model.groups)
                        allMaps.addAll(it.model.individualDownloadItems)
                        allDownloadableItems.clear()
                        allMaps
                            .allDownloadableItems()
                            .associateBy { downloadable -> downloadable.id }
                            .also(allDownloadableItems::putAll)
                        rootResourceGroup = it.model
                        rebuildPages()
                        updateIsUpdateAvailableState(downloadedItems.filterIsInstance<LocalIndex>())
                        collectDownloadingItems()
                        if (_uiState.value.searchQuery.isNotBlank()) {
                            search(_uiState.value.searchQuery)
                        }
                    }
                }
            }
            .map {}
            .flowOn(dispatcher)

    private fun updateIsUpdateAvailableState(localIndexes: List<LocalIndex>) {
        val resourceGroup = rootResourceGroup ?: return
        localIndexes.forEach { localIndex ->
            val downloadItem =
                resourceGroup.allDownloadItems.firstOrNull { it.getBasename() == localIndex.getBasename() }
            localIndex.updateAvailable =
                (downloadItem?.timestamp ?: 0) > localIndex.file.lastModified()
        }
    }

    private fun downloadMap(map: Downloadable) {
        if (map is DownloadRegions) {
            val maps = map.regions.filter { !it.downloaded }
            map.currentDownloadingProvince = null
            maps.forEach { item ->
                if (map.currentDownloadingProvince == null &&
                    checkInternetAndMemory(item, item.getFullSize())
                ) {
                    map.currentDownloadingProvince = item
                }
            }
            if (map.currentDownloadingProvince == null) return
            trackRequestedDownloads(maps.map { it.id })
        } else {
            trackRequestedDownloads(listOf(map.id))
        }
        _action.update { Action.Download(map) }
    }

    private fun trackRequestedDownloads(ids: List<String>) {
        if (!_uiState.value.isInitialSetup) return
        requestedDownloadIds.addAll(ids)
    }

    private fun untrackRequestedDownload(downloadable: Downloadable) {
        if (!_uiState.value.isInitialSetup) return
        when (downloadable) {
            is DownloadItem -> requestedDownloadIds.remove(downloadable.id)
            is DownloadRegions -> requestedDownloadIds.removeAll(downloadable.regions.map { it.id })
        }
        modifyState()
    }

    private fun computeInitialSetupDownloadState(
        downloadingStateMap: Map<String, DownloadingState>,
    ): InitialSetupDownloadState {
        if (!_uiState.value.isInitialSetup || requestedDownloadIds.isEmpty()) {
            return InitialSetupDownloadState.IDLE
        }
        val allDone = requestedDownloadIds.all { id ->
            val state = downloadingStateMap[id]
            val inProgress = state != null && state != DownloadingState.Default
            if (inProgress) return@all false
            val item = allDownloadableItems[id] as? DownloadItem ?: return@all false
            downloadedItems.isItemDownloaded(item)
        }
        return if (allDone) InitialSetupDownloadState.FINISHED else InitialSetupDownloadState.IN_PROGRESS
    }

    private fun searchAndAddResources(
        query: String,
        group: ResourceGroup,
        downloadIndexes: MutableSet<Resource>
    ) {
        group.groups.forEach { subGroup ->
            if (subGroup.name.contains(query, true)) {
                downloadIndexes.add(subGroup)
            }
            if (subGroup.groups.isNotEmpty()) {
                searchAndAddResources(query, subGroup, downloadIndexes)
            } else {
                val foundItems = subGroup.individualDownloadItems.filter { item ->
                    item.name.contains(query, ignoreCase = true)
                }
                downloadIndexes.addAll(foundItems)
            }
        }
        val foundItems = group.individualDownloadItems.filter { item ->
            item.name.contains(query, ignoreCase = true)
        }
        downloadIndexes.addAll(foundItems)
    }

    private fun computePageContent(group: ResourceGroup): Pair<List<Resource>, DownloadRegions?> {
        val items = mutableListOf<Resource>()
        items.addAll(group.groups)
        var downloadRegions: DownloadRegions? = null
        if (group.isSingleCountry) {
            if (group.allDownloadItems.size > 1) {
                downloadRegions = DownloadRegions(group.id, group.allDownloadItems)
            }
            items.addAll(group.individualDownloadItems)
        } else {
            group.individualDownloadItems.forEach {
                items.add(ResourceGroup(id = it.id, name = it.name, individualDownloadItems = mutableListOf(it)))
            }
        }
        return items.sortedWith(Resource.NameComparator) to downloadRegions
    }

    private fun findGroupById(id: String, groups: List<Resource> = allMaps): ResourceGroup? {
        for (resource in groups) {
            if (resource is ResourceGroup) {
                if (resource.id == id) return resource
                findGroupById(id, resource.groups)?.let { return it }
            }
        }
        return null
    }

    private fun rebuildPages() {
        if (pages.isEmpty()) {
            pages.add(Page(allMaps.toList(), id = PAGE_ROOT_ID))
            return
        }
        val rebuilt = mutableListOf<Page>()
        val rebuiltTitles = mutableListOf<String>()
        for (page in pages) {
            when (page.id) {
                PAGE_ROOT_ID -> rebuilt.add(Page(allMaps.toList(), id = PAGE_ROOT_ID))
                PAGE_SEARCH_ID -> rebuilt.add(page)
                else -> {
                    val group = findGroupById(page.id)
                    if (group != null) {
                        val (resources, regions) = computePageContent(group)
                        rebuilt.add(Page(resources, regions, page.id))
                        rebuiltTitles.add(group.name)
                    } else {
                        val item = allDownloadableItems[page.id] as? DownloadItem ?: break
                        val syntheticGroup = ResourceGroup(id = item.id, name = item.name, individualDownloadItems = listOf(item))
                        val (resources, regions) = computePageContent(syntheticGroup)
                        rebuilt.add(Page(resources, regions, page.id))
                        rebuiltTitles.add(item.name)
                    }
                }
            }
        }
        pages.clear()
        pages.addAll(rebuilt)
        titles.clear()
        titles.addAll(rebuiltTitles)
    }

    private fun checkInternetAndMemory(downloadable: Downloadable, downloadingMB: Double): Boolean =
        checkInternetConnection(downloadable) && hasMemorySpace(downloadable, downloadingMB)

    private fun modifyState() {
        val indexesFetched = allMaps.isNotEmpty()
        _uiState.update {
            val lastPage = pages.lastOrNull()
            val downloadTabLoadingStatus = resolveTabLoadingStatus(
                isDataReady = isDownloadedTabDataReady(state = it),
                currentStatus = it.downloadTabLoadingStatus,
                loaderJob = downloadedTabLoaderJob
            )
            val allMapsTabLoadingStatus = resolveTabLoadingStatus(
                isDataReady = indexesFetched || !it.isNetworkAvailable,
                currentStatus = it.allMapsTabLoadingStatus,
                loaderJob = allMapsTabLoaderJob
            )

            it.copy(
                downloadedItems = downloadedItems,
                isLoadingDownloadedItems = isLoadingDownloadedItems,
                downloadRegions = lastPage?.downloadRegions,
                downloadIndexes = lastPage?.resources ?: emptyList(),
                screenTitle = titles.lastOrNull(),
                isRootIndex = pages.size <= 1,
                indexesFetched = indexesFetched,
                currentPageInfo = CurrentPageInfo(
                    depth = pages.size - 1,
                    id = lastPage?.id.orEmpty(),
                ),
                initialSetupDownloadState = computeInitialSetupDownloadState(it.downloadingStateMap),
                allMapsTabLoadingStatus = allMapsTabLoadingStatus,
                downloadTabLoadingStatus = downloadTabLoadingStatus,
            )
        }
    }

    /**
     * Check if downloaded tab data is ready to be displayed. Data is considered ready if:
     * - loading of downloaded items is finished,
     * - all maps were loaded if network is available (they can be not loaded if network is not available);
     * necessary to show status of items that are downloading, in queue etc.
     * - regions are loaded; necessary to get data like name of downloaded item, check
     * [com.mudita.download.ui.components.DownloadedMapItemView] and `getNameToDisplay` for more details).
     */
    private fun isDownloadedTabDataReady(state: DownloadState): Boolean {
        val shouldWaitForAllMapsLoaded = allMaps.isEmpty() && state.isNetworkAvailable
        return !isLoadingDownloadedItems && !shouldWaitForAllMapsLoaded && regionsLoaded
    }

    private fun resolveTabLoadingStatus(
        isDataReady: Boolean,
        currentStatus: TabLoadingStatus,
        loaderJob: Job?
    ): TabLoadingStatus =
        if (isDataReady) {
            if (currentStatus == TabLoadingStatus.INITIALIZING) {
                loaderJob?.cancel()
            }
            TabLoadingStatus.FINISHED
        } else {
            currentStatus
        }

    private fun checkInternetConnection(downloadable: Downloadable): Boolean = when (networkManager.downloadsNetworkStatus.value) {
        DownloadsNetworkStatus.WifiRequired -> {
            if (_uiState.value.isInitialSetup) onNoWiFiInInitialSetup(downloadable)
            else _action.update { Action.ShowWifiNetworkError(downloadable) }
            false
        }
        DownloadsNetworkStatus.Unavailable -> {
            _action.update { Action.ShowNetworkError(downloadable) }
            false
        }
        DownloadsNetworkStatus.Available -> true
    }

    private fun onNoWiFiInInitialSetup(downloadable: Downloadable) {
        val onlyWiFiNotAvailable = downloadNetworkMonitor.checkOnlyWiFiNotAvailable(viewModelScope) {
            onActionCanceled()
            onItemClicked(downloadable as Resource, false)
        }
        if (onlyWiFiNotAvailable) {
            _action.update { Action.ShowInitialSetupNoWifiDialog }
        } else {
            _action.update { Action.ShowNetworkError(downloadable) }
        }
    }

    private fun hasMemorySpace(downloadable: Downloadable, downloadingMB: Double): Boolean = when {
        !memoryManager.hasEnoughSpace(downloadingMB) -> {
            _action.update {
                if (_uiState.value.isInitialSetup) {
                    Action.ShowInitialSetupMemoryError(downloadable)
                } else {
                    Action.ShowMemoryError(downloadable)
                }
            }
            false
        }

        else -> true
    }

    enum class LocalIndexType(
        @StringRes
        private val resId: Int,
        @DrawableRes
        val iconResource: Int,
        private val orderIndex: Int
    ) {
        MAP_DATA(
            resId = R.string.local_indexes_cat_map,
            iconResource = R.drawable.ic_map,
            orderIndex = 10
        );

        fun getHumanString(ctx: Context): String {
            return ctx.getString(resId)
        }

        fun getOrderIndex(info: LocalIndex): Int {
            val fileName = info.fileName
            var index: Int = info.originalType.orderIndex
            if (fileName.endsWith(IndexConstants.BINARY_ROAD_MAP_INDEX_EXT)) {
                index++
            }
            return index
        }

        fun getBasename(localIndex: LocalIndex): String {
            val fileName = localIndex.fileName
            if (fileName.endsWith(IndexConstants.EXTRA_ZIP_EXT)) {
                return fileName.substring(0, fileName.length - IndexConstants.EXTRA_ZIP_EXT.length)
            }
            if (fileName.endsWith(IndexConstants.SQLITE_EXT)) {
                return fileName.substring(0, fileName.length - IndexConstants.SQLITE_EXT.length)
            }
            val ls = fileName.lastIndexOf('_')
            if (ls >= 0) {
                return fileName.substring(0, ls)
            } else if (fileName.indexOf('.') > 0) {
                return fileName.substring(0, fileName.indexOf('.'))
            }
            return fileName
        }
    }

    enum class InitialSetupDownloadState { IDLE, IN_PROGRESS, FINISHED }

    data class DownloadState(
        val isInitialSetup: Boolean = false,
        override val downloadedItems: Set<MapFile> = emptySet(),
        val isLoadingDownloadedItems: Boolean = true,
        val downloadRegions: DownloadRegions? = null,
        val downloadIndexes: List<Resource> = emptyList(),
        override val downloadProgressMap: Map<String, DownloadProgress> = emptyMap(),
        val offlineModeEnabled: Boolean = false,
        val isNetworkAvailable: Boolean = true,
        val isSearchResultEmpty: Boolean = false,
        override val downloadingStateMap: Map<String, DownloadingState> = emptyMap(),
        val screenTitle: String? = null,
        val searchQuery: String = "",
        val isRootIndex: Boolean = true,
        val indexesFetched: Boolean = false,
        val currentPageInfo: CurrentPageInfo = CurrentPageInfo(),
        val initialSetupDownloadState: InitialSetupDownloadState = InitialSetupDownloadState.IDLE,
        val allMapsTabLoadingStatus: TabLoadingStatus = TabLoadingStatus.INITIALIZING,
        val downloadTabLoadingStatus: TabLoadingStatus = TabLoadingStatus.INITIALIZING,
        val searchMode: Boolean = false,
        val showDownloadTabBadge: Boolean = false,
    ) : DownloadItemInfo {
        data class CurrentPageInfo(
            val depth: Int = 0,
            val id: String = "",
        )

        enum class TabLoadingStatus {
            INITIALIZING, LOADING, FINISHED,
        }
    }

    sealed class Action {
        data class Download(val map: Downloadable) : Action()
        data class CancelDownload(val map: Downloadable) : Action()
        object Empty : Action()
        object ConfirmSkipInitialSetup : Action()
        object CancelSearch : Action()
        object CancelEditMode : Action()
        data class ShowNetworkError(val map: Downloadable) : Action()
        data class ShowWifiNetworkError(val map: Downloadable) : Action()
        data class ShowMemoryError(val map: Downloadable) : Action()
        data class ShowInitialSetupMemoryError(val map: Downloadable) : Action()
        object ShowInitialSetupNoWifiDialog : Action()
    }

    sealed class Intent {
        data class SearchQueryChange(val value: String) : Intent()
    }

    companion object {
        private const val DEFAULT_WORLD_MAP_FILENAME = "World_basemap_mini"
        private const val PAGE_ROOT_ID = "root"
        private const val PAGE_SEARCH_ID = "search"
        private const val KEY_REQUESTED_DOWNLOAD_IDS = "requestedDownloadIds"
    }
}

fun List<Resource>.allDownloadableItems(): List<Downloadable> =
    buildList {
        this@allDownloadableItems.forEach { resource ->
            when (resource) {
                is DownloadItem -> {
                    add(resource)
                }

                is DownloadRegions -> {
                    add(resource)
                    addAll(resource.regions)
                }

                is ResourceGroup -> {
                    add(DownloadRegions(resource.id, resource.allDownloadItems))
                    addAll(resource.individualDownloadItems)
                    addAll(resource.groups.allDownloadableItems())
                }
            }
        }
    }
