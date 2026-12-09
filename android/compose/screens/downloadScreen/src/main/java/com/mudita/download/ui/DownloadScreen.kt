package com.mudita.download.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.TabRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.accompanist.pager.ExperimentalPagerApi
import com.google.accompanist.pager.HorizontalPager
import com.google.accompanist.pager.PagerState
import com.google.accompanist.pager.pagerTabIndicatorOffset
import com.google.accompanist.pager.rememberPagerState
import com.mudita.download.R
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.repository.models.DownloadRegions
import com.mudita.download.repository.models.Downloadable
import com.mudita.download.repository.models.Resource
import com.mudita.download.service.DownloadService
import com.mudita.download.ui.DownloadViewModel.Action
import com.mudita.download.ui.DownloadViewModel.DownloadState.CurrentPageInfo
import com.mudita.download.ui.DownloadViewModel.DownloadState.TabLoadingStatus
import com.mudita.download.ui.DownloadViewModel.InitialSetupDownloadState
import com.mudita.download.ui.components.TabTitle
import com.mudita.download.ui.dialogs.CancelDownloadDialog
import com.mudita.download.ui.dialogs.ConnectionErrorDialog
import com.mudita.download.ui.dialogs.MemoryErrorDialog
import com.mudita.download.ui.dialogs.OfflinePlusDialog
import com.mudita.download.ui.tabs.AllMapsTab
import com.mudita.download.ui.tabs.DownloadedTab
import com.mudita.kompakt.commonUi.colorBlack
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.kompakt.commonUi.components.KompaktIconButton
import com.mudita.kompakt.commonUi.components.appBar.KompaktSearchTopAppBar
import com.mudita.kompakt.commonUi.components.appBar.KompaktTopAppBar
import com.mudita.kompakt.commonUi.components.button.KompaktButtonAttributes
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.components.ErrorBottomSheet
import com.mudita.map.common.components.MapSetupMemoryErrorDialog
import com.mudita.map.common.components.NoWifiConnectionDialog
import com.mudita.map.common.components.SkipSetupDialog
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.ui.topAppBarHeight
import com.mudita.map.common.ui.window.HideStatusBarEffect
import com.mudita.maps.frontitude.R.string
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.io.File
import com.mudita.map.common.R as commonR

@OptIn(ExperimentalPagerApi::class, ExperimentalComposeUiApi::class)
@Composable
fun DownloadScreen(
    downloadViewModel: DownloadViewModel = hiltViewModel(),
    onBackClicked: () -> Unit = {},
    onOpenSettingsClicked: () -> Unit,
    onFinishInitialSetup: () -> Unit = {},
    getIndexFileNames: () -> Map<String, String>,
    getIndexFiles: () -> Map<String, File>,
    getLocalPath: (String?) -> File,
    getSdCardPath: (String?) -> File?,
    getNameToDisplay: (fileName: String) -> String,
    reloadIndexFiles: () -> Unit,
) {
    HideStatusBarEffect(enabled = false)

    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val downloadState by downloadViewModel.uiState.collectAsState()
    val action by downloadViewModel.action.collectAsState()
    val pagerState = rememberPagerState(initialPage = if (downloadState.isInitialSetup) 1 else 0)
    var editMode by remember { mutableStateOf(false) }
    var startDownloadCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var connectionErrorDownloadable by remember { mutableStateOf<Downloadable?>(null) }
    var offlinePlusErrorDownloadable by remember { mutableStateOf<Downloadable?>(null) }
    var downloadingToCancel: Downloadable? by remember { mutableStateOf(null) }
    var memoryErrorDownloadable by remember { mutableStateOf<Downloadable?>(null) }

    val allMapsListStates = remember { mutableMapOf<CurrentPageInfo, LazyListState>() }
    val allMapsListState = remember(downloadState.currentPageInfo) {
        allMapsListStates.getOrPut(downloadState.currentPageInfo) { LazyListState() }
    }

    val searchPhrase = rememberSaveable(
        stateSaver = TextFieldValue.Saver,
    ) {
        mutableStateOf(TextFieldValue(downloadState.searchQuery))
    }

    LaunchedEffect(downloadState.currentPageInfo) {
        allMapsListStates.keys.filter { key ->
            key.depth > downloadState.currentPageInfo.depth
        }.forEach { allMapsListStates.remove(it) }
    }

    val isDownloadedTab = pagerState.currentPage == 0 && !downloadState.isInitialSetup

    val context: Context = LocalContext.current
    var downloadService: DownloadService? by remember(context) { mutableStateOf(null) }
    var isDownloadServiceBound by remember { mutableStateOf(false) }
    val serviceConnection: ServiceConnection = remember(context) {
        object : ServiceConnection {
            override fun onServiceConnected(className: ComponentName, service: IBinder) {
                downloadService = (service as DownloadService.LocalBinder).getService()
                startDownloadCallback?.invoke()
                startDownloadCallback = null
                downloadService?.downloadSuccessTrigger?.onEach {
                    reloadIndexFiles()
                    downloadViewModel.getLocalIndexData(
                        readFiles = true,
                        indexFileNames = getIndexFileNames(),
                        indexFiles = getIndexFiles(),
                        getLocalPath = getLocalPath,
                        getSdCardPath = getSdCardPath
                    )
                }?.launchIn(coroutineScope)
                isDownloadServiceBound = true
            }

            override fun onServiceDisconnected(arg0: ComponentName) {
                downloadService = null
                isDownloadServiceBound = false
            }
        }
    }

    val onError = { downloadable: Downloadable, errorState: DownloadingState.ErrorState? ->
        when (errorState) {
            is DownloadingState.ErrorState.InternetConnectionError,
            is DownloadingState.ErrorState.InternetConnectionRetryFailed ->
                connectionErrorDownloadable = downloadable

            is DownloadingState.ErrorState.ReconnectingAfterOfflinePlus -> {
                // Don't show dialog automatically
                connectionErrorDownloadable = null
                offlinePlusErrorDownloadable = null
            }

            is DownloadingState.ErrorState.OfflinePlusEnabled ->
                offlinePlusErrorDownloadable = downloadable

            is DownloadingState.ErrorState.IoError,
            is DownloadingState.ErrorState.MemoryNotEnough ->
                memoryErrorDownloadable = downloadable

            else -> {
                connectionErrorDownloadable = null
                memoryErrorDownloadable = null
                offlinePlusErrorDownloadable = null
            }
        }
    }

    val onErrorIconClicked =
        { downloadable: Downloadable, errorState: DownloadingState.ErrorState? ->
            val normalizedState = when (errorState) {
                is DownloadingState.ErrorState.ReconnectingAfterOfflinePlus ->
                    DownloadingState.ErrorState.InternetConnectionError

                else -> errorState
            }
            onError(downloadable, normalizedState)
        }

    LaunchedEffect(downloadViewModel) {
        reloadIndexFiles()
        downloadViewModel.errorNotifications
            .collect { (downloadable, errorState) ->
                if (errorState is DownloadingState.ErrorState.OfflinePlusEnabled) {
                    return@collect // Need to cancel onError, because it lead to show dialog right after suspension ends
                }
                onError(downloadable, errorState)
            }
    }

    DisposableEffect(context, serviceConnection) {
        onDispose { if (isDownloadServiceBound) context.unbindService(serviceConnection) }
    }

    LaunchedEffect(downloadState) {
        if (
            downloadState.downloadingStateMap
                .any { (_, value) -> value.isError || value.isCancelable } && !isDownloadServiceBound
        ) {
            context.bindDownloadService(serviceConnection)
        }
    }

    BackHandler(true) {
        when {
            action is Action.CancelDownload -> {
                downloadViewModel.onActionCanceled()
                downloadingToCancel = null
            }
            action != Action.Empty -> downloadViewModel.onActionCanceled()
            downloadingToCancel != null -> return@BackHandler
            downloadState.searchMode -> {
                handleSearchMode(
                    downloadViewModel = downloadViewModel,
                    isSearchResultEmpty = downloadState.isSearchResultEmpty,
                    isDownloadIndexesEmpty = downloadState.downloadIndexes.isEmpty()
                )
            }
            downloadState.isRootIndex && downloadState.isInitialSetup -> {
                downloadViewModel.onSkipInitialSetupClicked()
            }
            else -> handleNormalMode(pagerState, downloadViewModel, onBackClicked)
        }
    }

    when (action) {
        is Action.Download -> {
            val act = action as Action.Download
            val map = act.map
            if (downloadService == null) {
                context.startForegroundService(Intent(context, DownloadService::class.java))
                context.bindDownloadService(serviceConnection)
                startDownloadCallback = { downloadService?.addMapToDownloadQueue(map) }
            } else {
                downloadService?.addMapToDownloadQueue(map)
            }
            downloadViewModel.onDownloadStarted()
        }

        is Action.CancelDownload -> {
            val act = action as Action.CancelDownload
            val item = act.map
            downloadingToCancel = item
        }

        is Action.CancelSearch -> {
            searchPhrase.value = TextFieldValue()
            downloadViewModel.closeSearchMode()
            downloadViewModel.onActionCanceled()
        }

        is Action.CancelEditMode -> {
            editMode = false
            downloadViewModel.onActionCanceled()
        }

        else -> {}
    }

    val tabs = listOf(
        TabRowItem(
            title = stringResource(id = string.maps_common_tabitem_downloaded),
            screen = {
                DownloadedTab(
                    maps = downloadState.downloadedItems.toList(),
                    getNameToDisplay = getNameToDisplay,
                    updateMap = { downloadViewModel.updateMap(it) },
                    onItemClicked = {
                        downloadViewModel.onItemClicked(
                            resource = it,
                            isSearchMode = false,
                        )
                    },
                    onGoToAllMapsClicked = {
                        coroutineScope.launch { pagerState.scrollToPage(1) }
                        editMode = false
                    },
                    cancelDownload = { downloadService?.cancelDownload(it) },
                    isEditMode = editMode,
                    onErrorClicked = { mapFile, errorState ->
                        downloadViewModel.findDownloadItem(mapFile)?.also {
                            onErrorIconClicked(it, errorState)
                        }
                    }
                )
            }
        ),
        TabRowItem(
            title = stringResource(id = string.maps_common_tabitem_allmaps),
            screen = {
                AllMapsTab(
                    downloadState = downloadState,
                    offlineModeEnabled = downloadState.offlineModeEnabled,
                    isSearchMode = downloadState.searchMode,
                    listState = allMapsListState,
                    onErrorClicked = onErrorIconClicked,
                    cancelDownload = { downloadViewModel.cancelDownload(it) },
                    onItemClicked = {
                        downloadViewModel.onItemClicked(
                            resource = it,
                            isSearchMode = downloadState.searchMode,
                        )
                    },
                    onReloadClicked = downloadViewModel::onReloadClicked,
                )
            }
        ),
    )

    if (downloadState.downloadedItems.isEmpty()) {
        downloadViewModel.getLocalIndexData(
            readFiles = true,
            indexFileNames = getIndexFileNames(),
            indexFiles = getIndexFiles(),
            getLocalPath = getLocalPath,
            getSdCardPath = getSdCardPath
        )
    }

    Box(
        modifier = Modifier
            .statusBarsPadding()
            .imePadding()
            .background(colorWhite)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!downloadState.searchMode) {
                KompaktTopAppBar(
                    title = if (isDownloadedTab) stringResource(id = string.common_label_managemaps) else downloadState.getScreenTitle(),
                    navigationIconResId = if ((downloadState.isRootIndex && downloadState.isInitialSetup) || editMode) commonR.drawable.ic_cancel else commonR.drawable.ic_arrow_left_black,
                    barHeight = topAppBarHeight,
                    onNavigationIconClick = {
                        when {
                            action != DownloadViewModel.Action.Empty -> downloadViewModel.onActionCanceled()
                            editMode && downloadingToCancel == null -> {
                                editMode = false
                                downloadViewModel.refreshLocalIndexAfterEdit(
                                    indexFileNames = getIndexFileNames(),
                                    indexFiles = getIndexFiles(),
                                    getLocalPath = getLocalPath,
                                    getSdCardPath = getSdCardPath
                                )
                            }

                            downloadingToCancel != null -> Unit
                            downloadState.isRootIndex && downloadState.isInitialSetup -> {
                                downloadViewModel.onSkipInitialSetupClicked()
                            }
                            else -> handleNormalMode(
                                pagerState,
                                downloadViewModel,
                                onBackClicked
                            )
                        }
                    },
                    actionView = {
                        val isAllMapsTab = !isDownloadedTab
                        val notInEditMode = !editMode
                        val downloadedTabNotEmpty = downloadState.downloadedItems.toList().isNotEmpty()
                        val shouldShowIconInDownloadedTab = isDownloadedTab && notInEditMode && downloadedTabNotEmpty
                                && downloadState.downloadTabLoadingStatus == TabLoadingStatus.FINISHED
                        val shouldShowIconInAllMapsTab = isAllMapsTab && downloadState.isRootIndex && !downloadState.offlineModeEnabled

                        if (shouldShowIconInDownloadedTab || shouldShowIconInAllMapsTab) {
                            KompaktIconButton(
                                modifier = Modifier.padding(end = 8.dp),
                                iconSize = 28.dp,
                                iconResId = if (isDownloadedTab) R.drawable.ic_edit else commonR.drawable.icon_search,
                                enabled = downloadingToCancel == null,
                                onClick = {
                                    if (isDownloadedTab && downloadingToCancel == null) {
                                        editMode = true
                                    } else if (!isDownloadedTab) {
                                        coroutineScope.launch {
                                            pagerState.scrollToPage(1)
                                            delay(200)
                                            searchFocusRequester.requestFocus()
                                        }
                                        downloadViewModel.enterSearchMode()
                                        downloadViewModel.obtainIntent(DownloadViewModel.Intent.SearchQueryChange(""))
                                    }
                                }
                            )
                        }

                        if (downloadState.isInitialSetup && !downloadState.isRootIndex) {
                            downloadState.InitialSetupActionButtons(
                                onFinishInitialSetup = onFinishInitialSetup,
                                onSkipInitialSetupClicked = downloadViewModel::onSkipInitialSetupClicked
                            )
                        }
                    }
                )
            } else {
                KompaktSearchTopAppBar(
                    navigationIconResId = commonR.drawable.ic_arrow_left_black,
                    onNavigationIconClick = {
                        handleSearchMode(
                            downloadViewModel = downloadViewModel,
                            isSearchResultEmpty = downloadState.isSearchResultEmpty,
                            isDownloadIndexesEmpty = downloadState.downloadIndexes.isEmpty()
                        )
                    },
                    searchValue = searchPhrase.value,
                    onSearchValueChange = {
                        if (downloadState.searchMode) {
                            searchPhrase.value = it
                            downloadViewModel.obtainIntent(
                                DownloadViewModel.Intent.SearchQueryChange(it.text)
                            )
                        }
                    },
                    isConfirmationBtnVisible = false,
                    trailingIconResId = R.drawable.ic_cancel_small,
                    onTrailingIconClick = {
                        searchPhrase.value = TextFieldValue()
                        downloadViewModel.obtainIntent(
                            DownloadViewModel.Intent.SearchQueryChange("")
                        )
                    },
                    focusRequester = searchFocusRequester,
                    imeAction = ImeAction.Default,
                    onImeClick = {
                        keyboardController?.hide()
                    },
                    barHeight = topAppBarHeight
                )
            }

            if (!downloadState.searchMode && !editMode && downloadState.isRootIndex && !downloadState.isInitialSetup) {
                TabRow(
                    selectedTabIndex = pagerState.currentPage,
                    indicator = { tabPositions ->
                        SecondaryIndicator(
                            Modifier.pagerTabIndicatorOffset(pagerState, tabPositions),
                            color = colorBlack
                        )
                    },
                    backgroundColor = colorWhite,
                ) {
                    tabs.forEachIndexed { index, item ->
                        TabTitle(
                            item = item,
                            isSelected = index == pagerState.currentPage,
                            showBadge = downloadState.showDownloadTabBadge && index == 0,
                            onClick = {
                                if (downloadingToCancel == null && connectionErrorDownloadable == null) {
                                    if (action != Action.Empty) downloadViewModel.onActionCanceled()
                                    coroutineScope.launch { pagerState.scrollToPage(index) }
                                }
                            }
                        )
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = colorBlack)
            }

            HorizontalPager(
                modifier = Modifier
                    .wrapContentHeight()
                    .fillMaxWidth(),
                count = 2,
                state = pagerState,
                userScrollEnabled = false
            ) {
                tabs[pagerState.currentPage].screen()
            }
        }

        if (action != Action.Empty) {
            val (title, desc) = when (action) {
                is Action.ShowNetworkError -> Pair(
                    stringResource(id = string.common_error_dialog_h1_downloadcantstart),
                    stringResource(id = string.common_error_dialog_body_makesureyouareconnected)
                )

                is Action.ShowWifiNetworkError -> Pair(
                    stringResource(id = string.common_error_dialog_h1_downloadcantstart),
                    stringResource(id = string.common_error_dialog_body_connecttowifi)
                )

                is Action.ShowMemoryError -> Pair(
                    stringResource(id = string.common_error_dialog_h1_downloadcantstart),
                    stringResource(id = string.common_error_dialog_body_memoryisfull)
                )

                else -> null to null
            }
            if (title != null && desc != null) {
                ErrorBottomSheet(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    title = title,
                    desc = desc,
                    onCloseClick = { downloadViewModel.onActionCanceled() },
                )
            }
        }

        val cancelDownload = { downloadable: Downloadable ->
            downloadService?.cancelDownload(
                downloadable,
                downloadViewModel.isUpdatedAvailable(downloadable)
            )
            downloadViewModel.onDownloadCanceled(downloadable)
        }

        connectionErrorDownloadable?.also { downloadable ->
            if (!downloadState.offlineModeEnabled) {
                val cancelTextResId = if (downloadState.isInitialSetup) {
                    string.common_dialog_button_skipsetup
                } else {
                    string.common_dialog_button_canceldownload
                }
                ConnectionErrorDialog(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    cancelText = stringResource(id = cancelTextResId),
                    onResumeDownloadClick = {
                        downloadService?.tryResumeDownload(downloadable)
                        connectionErrorDownloadable = null
                    },
                    onCancelClick = {
                        if (downloadState.isInitialSetup) {
                            onFinishInitialSetup()
                        } else {
                            cancelDownload(downloadable)
                        }
                        connectionErrorDownloadable = null
                    },
                    onCloseClick = {
                        connectionErrorDownloadable = null
                    },
                )
            }
        }
        downloadingToCancel
            ?.also { downloadable ->
                CancelDownloadDialog(
                    mapName = downloadable.getName(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onKeepMap = {
                        downloadViewModel.onActionCanceled()
                        downloadingToCancel = null
                    },
                    onCancelDownload = {
                        cancelDownload(downloadable)
                        downloadingToCancel = null
                    }
                )
            }

        memoryErrorDownloadable?.also { downloadable ->
            if (downloadState.isInitialSetup) {
                MapSetupMemoryErrorDialog(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onSkip = {
                        cancelDownload(downloadable)
                        onFinishInitialSetup()
                    },
                    onTryAgain = {
                        downloadViewModel.onActionCanceled()
                        downloadService?.tryResumeDownload(downloadable)
                    },
                    onClose = {
                        memoryErrorDownloadable = null
                    },
                )
            } else {
                MemoryErrorDialog(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onTryAgainClick = {
                        downloadService?.tryResumeDownload(downloadable)
                    },
                    onCancelDownloadClick = {
                        cancelDownload(downloadable)
                        memoryErrorDownloadable = null
                    },
                    onCloseClick = {
                        memoryErrorDownloadable = null
                    },
                )
            }
        }

        offlinePlusErrorDownloadable?.let {
            OfflinePlusDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                onCloseClick = {
                    offlinePlusErrorDownloadable = null
                }
            )
        }

        if (action == Action.ConfirmSkipInitialSetup) {
            SkipSetupDialog(
                isDownloadInProgress = downloadState.initialSetupDownloadState == InitialSetupDownloadState.IN_PROGRESS,
                modifier = Modifier.align(Alignment.BottomCenter),
                onSkipSetup = { onFinishInitialSetup() },
                onCancel = { downloadViewModel.onActionCanceled() },
            )
        }

        if (action is Action.ShowInitialSetupMemoryError) {
            val map = (action as Action.ShowInitialSetupMemoryError).map
            MapSetupMemoryErrorDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                onSkip = {
                    cancelDownload(map)
                    onFinishInitialSetup()
                },
                onTryAgain = {
                    downloadViewModel.onActionCanceled()
                    downloadViewModel.onItemClicked(map as Resource, false)
                },
                onClose = downloadViewModel::onActionCanceled,
            )
        }

        if (action is Action.ShowInitialSetupNoWifiDialog) {
            NoWifiConnectionDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                onOpenSettingsClick = {
                    downloadViewModel.onInitialSetupNoWiFiDialogDismissed()
                    onOpenSettingsClicked()
                },
                onCloseClick = downloadViewModel::onInitialSetupNoWiFiDialogDismissed,
            )
        }
    }
}

@Composable
private fun DownloadViewModel.DownloadState.InitialSetupActionButtons(
    onFinishInitialSetup: () -> Unit,
    onSkipInitialSetupClicked: () -> Unit
) {
    val isFinished = initialSetupDownloadState == InitialSetupDownloadState.FINISHED
    if (isFinished) {
        KompaktPrimaryButton(
            text = stringResource(id = string.common_label_done),
            size = KompaktButtonAttributes.Small,
            modifier = Modifier.padding(end = 16.dp),
            onClick = onFinishInitialSetup,
        )
    } else {
        KompaktSecondaryButton(
            text = stringResource(id = string.common_button_skip),
            attributes = KompaktButtonAttributes.Small,
            modifier = Modifier.padding(end = 16.dp),
            onClick = onSkipInitialSetupClicked
        )
    }
}

private fun handleSearchMode(
    downloadViewModel: DownloadViewModel,
    isSearchResultEmpty: Boolean,
    isDownloadIndexesEmpty: Boolean
) {
    if (!downloadViewModel.goToPreviousPage() || isSearchResultEmpty || isDownloadIndexesEmpty) {
        downloadViewModel.cancelSearchMode()
        downloadViewModel.clearSearchState()
    }
}

@OptIn(ExperimentalPagerApi::class)
private fun handleNormalMode(
    pagerState: PagerState,
    downloadViewModel: DownloadViewModel,
    onBackClicked: () -> Unit,
) {
    val isFirstPage = pagerState.currentPage == 1
    val cantGoBack = isFirstPage && !downloadViewModel.goToPreviousPage()
    if (cantGoBack || isFirstPage.not()) {
        onBackClicked()
    }
}

data class TabRowItem(
    val title: String,
    val screen: @Composable () -> Unit,
)

@Composable
private fun DownloadViewModel.DownloadState.getScreenTitle(): String =
    screenTitle ?: stringResource(
        id = if (isInitialSetup) string.maps_onboarding_screentitle_mapsetup else string.common_label_managemaps
    )

@Composable
private fun Downloadable.getName(): String = when (this) {
    is DownloadItem -> name
    is DownloadRegions -> stringResource(id = string.maps_downloaded_label_placeholder_allregions)
}

fun Context.bindDownloadService(serviceConnection: ServiceConnection) {
    bindService(
        Intent(this, DownloadService::class.java),
        serviceConnection,
        Context.BIND_AUTO_CREATE
    )
}
