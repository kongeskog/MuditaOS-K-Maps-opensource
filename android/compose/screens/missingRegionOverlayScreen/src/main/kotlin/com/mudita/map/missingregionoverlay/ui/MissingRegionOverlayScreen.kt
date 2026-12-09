package com.mudita.map.missingregionoverlay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.service.bindDownloadService
import com.mudita.download.ui.DownloadItemAction
import com.mudita.download.ui.components.DownloadHeader
import com.mudita.download.ui.components.DownloadItem
import com.mudita.download.ui.dialogs.CancelDownloadDialog
import com.mudita.download.ui.dialogs.ConnectionErrorDialog
import com.mudita.download.ui.dialogs.MemoryErrorDialog
import com.mudita.kompakt.commonUi.components.button.KompaktButtonAttributes
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.R.drawable
import com.mudita.map.common.components.ErrorBottomSheet
import com.mudita.map.common.components.MapBottomSheet
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.utils.firstNotNull
import com.mudita.maps.frontitude.R.string
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@Composable
fun MissingRegionOverlayScreen(
    missingRegion: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: MissingMapOverlayViewModel = hiltViewModel()
    viewModel.setMissingRegion(missingRegion)

    val state = viewModel.missingMapInfoState.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED).value
    val downloadItem = state.downloadItem
    val downloadItemAction = state.downloadItemAction
    val errorType = state.errorType
    val downloadService = bindDownloadService(viewModel.action.filterNotNull())
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(onDismissRequest, state.mapDownloaded) {
        if (state.mapDownloaded) {
            viewModel.clearMissingMapInfo()
            onDismissRequest()
        }
    }

    DisposableEffect(missingRegion) {
        onDispose {
            viewModel.dismissError()
            viewModel.clearMissingMapInfo()
        }
    }

    Box(modifier = modifier) {
        if (downloadItem != null && errorType == null) {
            if (state.downloadingState == DownloadingState.Default) {
                IdleContent(
                    downloadItem = downloadItem,
                    onDownloadItemClick = viewModel::onDownloadItemClick,
                    onCancelClick = onDismissRequest,
                )
            } else {
                DownloadContent(
                    downloadItem = downloadItem,
                    state = state,
                    onDownloadItemClick = viewModel::onDownloadItemClick,
                    onCancelClick = onDismissRequest,
                )
            }
        }

        when {
            downloadItemAction is DownloadItemAction.Cancel ->
                CancelDownloadDialog(
                    mapName = downloadItemAction.item.name,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onKeepMap = { viewModel.dismissDownloadAction() },
                    onCancelDownload = {
                        coroutineScope.launch {
                            viewModel.cancelDownload()
                            downloadService
                                .firstNotNull()
                                .cancelDownload(downloadItemAction.item)
                        }
                    }
                )

            downloadItemAction is DownloadItemAction.AlertDownloadInterrupted ->
                ConnectionErrorDialog(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onResumeDownloadClick = {
                        viewModel.dismissDownloadAction()
                        coroutineScope.launch {
                            downloadService.firstNotNull()
                                .tryResumeDownload(downloadItemAction.item)
                        }
                    },
                    onCancelClick = {
                        viewModel.cancelDownload()
                        coroutineScope.launch {
                            downloadService.firstNotNull().cancelDownload(downloadItemAction.item)
                        }
                    },
                    onCloseClick = {
                        viewModel.clearDownloadItemAction()
                    },
                )

            downloadItemAction is DownloadItemAction.AlertInsufficientMemory ->
                MemoryErrorDialog(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onTryAgainClick = {
                        viewModel.dismissDownloadAction()
                        coroutineScope.launch {
                            downloadService.firstNotNull()
                                .tryResumeDownload(downloadItemAction.item)
                        }
                    },
                    onCancelDownloadClick = {
                        viewModel.cancelDownload()
                        coroutineScope.launch {
                            downloadService.firstNotNull().cancelDownload(downloadItemAction.item)
                        }
                    },
                    onCloseClick = {
                        viewModel.clearDownloadItemAction()
                    },
                )

            errorType != null ->
                ErrorBottomSheet(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    title = stringResource(errorType.titleRes),
                    desc = stringResource(errorType.descriptionRes),
                    onCloseClick = onDismissRequest,
                )
        }
    }
}

@Composable
private fun IdleContent(
    downloadItem: DownloadItem,
    onDownloadItemClick: (DownloadItem, DownloadingState) -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MapBottomSheet(
        title = stringResource(string.maps_mapview_dialog_h1_missingregionmap),
        description = stringResource(
            string.maps_common_error_body_downloadtheregionmaptosee,
            downloadItem.name,
        ),
        onCloseClick = onCancelClick,
        modifier = modifier,
    ) {
        KompaktSecondaryButton(
            modifier = Modifier.fillMaxWidth(),
            attributes = KompaktButtonAttributes.Large,
            text = stringResource(string.maps_search_dialog_button_downloadregion),
            onClick = { onDownloadItemClick(downloadItem, DownloadingState.Default) },
            iconResId = drawable.ic_download,
        )
    }
}

@Composable
private fun DownloadContent(
    downloadItem: DownloadItem,
    state: MissingMapInfoState,
    modifier: Modifier = Modifier,
    onDownloadItemClick: (DownloadItem, DownloadingState) -> Unit,
    onCancelClick: () -> Unit,
) {
    MapBottomSheet(modifier = modifier) {
        DownloadHeader(
            title = downloadItem.name,
            subtitle = downloadItem.size,
            onCloseClick = onCancelClick,
        )

        DownloadItem(
            downloadingState = state.downloadingState,
            downloadProgress = state.downloadProgress,
            downloadStateDescription = state.getDownloadItemStateDescription(),
            onClick = { onDownloadItemClick(downloadItem, it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
        )
    }
}

@Composable
@Preview
private fun MissingRegionOverlayIdlePreview() {
    IdleContent(
        downloadItem = DownloadItem("id", "West Pomeranian Voivodeship", "", "", "123 MB", ""),
        onDownloadItemClick = { _, _ -> },
        onCancelClick = {},
    )
}

@Composable
private fun MissingRegionDownloadBottomSheetPreview(state: MissingMapInfoState) {
    DownloadContent(
        downloadItem = state.downloadItem!!,
        state = state,
        onDownloadItemClick = { _, _ -> },
        onCancelClick = {},
    )
}

@Composable
@Preview
private fun MissingRegionDownloadingBottomSheetPreview() {
    MissingRegionDownloadBottomSheetPreview(
        MissingMapInfoState(
            downloadItem = DownloadItem("id", "West Pomeranian Voivodeship", "", "", "123 MB", ""),
            downloadingState = DownloadingState.Downloading,
            downloadProgress = DownloadProgress(50.0, 134.0)
        ),
    )
}

@Composable
@Preview
private fun MissingRegionDownloadErrorBottomSheetPreview() {
    MissingRegionDownloadBottomSheetPreview(
        MissingMapInfoState(
            downloadItem = DownloadItem("id", "West Pomeranian Voivodeship", "", "", "123 MB", ""),
            downloadingState = DownloadingState.ErrorState.MemoryNotEnough,
            downloadProgress = DownloadProgress(50.0, 20.0)
        ),
    )
}
