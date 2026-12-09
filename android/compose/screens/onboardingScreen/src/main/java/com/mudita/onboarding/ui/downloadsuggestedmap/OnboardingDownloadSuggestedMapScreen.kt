package com.mudita.onboarding.ui.downloadsuggestedmap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.service.bindDownloadService
import com.mudita.download.ui.components.NetworkNotAvailable
import com.mudita.download.ui.dialogs.ConnectionErrorDialog
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.kompakt.commonUi.components.button.KompaktButtonAttributes
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.components.ErrorBottomSheet
import com.mudita.map.common.components.MapSetupMemoryErrorDialog
import com.mudita.map.common.components.NoWifiConnectionDialog
import com.mudita.map.common.components.SkipSetupDialog
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.ui.window.HideStatusBarEffect
import com.mudita.maps.frontitude.R
import com.mudita.onboarding.ui.downloadsuggestedmap.OnboardingDownloadSuggestedMapAction.NavigateToDownloadMapManually

@Composable
fun OnboardingDownloadSuggestedMapScreen(
    onProceedClicked: () -> Unit,
    onNavigateToDownloadMapManually: () -> Unit,
    onOpenSettingsClicked: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingDownloadSuggestedMapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    HideStatusBarEffect(enabled = false)

    LaunchedEffect(Unit) {
        viewModel.action.collect { navAction ->
            when (navAction) {
                NavigateToDownloadMapManually -> onNavigateToDownloadMapManually()
            }
        }
    }

    BackHandler(state.step == Step.IN_PROGRESS || state.dialog != null) {
        viewModel.onBackPressed()
    }
    val downloadService by bindDownloadService(viewModel.downloadAction).collectAsState()

    OnboardingDownloadSuggestedMapContent(
        state = state,
        onProceedClicked = onProceedClicked,
        onSkipClicked = viewModel::onSkipClicked,
        onDialogDismissed = viewModel::onDialogDismissed,
        onOpenSettingsClicked = {
            viewModel.onDialogDismissed()
            onOpenSettingsClicked()
        },
        startDownload = viewModel::startDownload,
        cancelDownload = viewModel::cancelDownload,
        onResumeDownload = {
            state.item?.let { downloadService?.tryResumeDownload(it.downloadable) }
        },
        onReloadClicked = viewModel::onReloadClicked,
        modifier = modifier,
    )
}

@Composable
private fun OnboardingDownloadSuggestedMapContent(
    state: OnboardingDownloadSuggestedMapState,
    onProceedClicked: () -> Unit,
    onSkipClicked: () -> Unit,
    onDialogDismissed: () -> Unit,
    onOpenSettingsClicked: () -> Unit,
    onReloadClicked: () -> Unit,
    startDownload: () -> Unit,
    cancelDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infoText = when (state.step) {
        Step.IDLE -> R.string.maps_onboarding_body_togetstartedtrydownloadingthe
        Step.IN_PROGRESS -> R.string.maps_onboarding_body_whenitisfinishedyoucanbrowse
        Step.FINISHED -> R.string.maps_onboarding_body_moremapsareavaliblefordownload
    }
    Box {
        Column(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .background(colorWhite)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .height(64.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.maps_onboarding_screentitle_mapsetup),
                    style = KompaktTypography900.titleMedium
                )
                if (state.step != Step.FINISHED) KompaktSecondaryButton(
                    text = stringResource(R.string.common_button_skip),
                    attributes = KompaktButtonAttributes.Small,
                    onClick = onSkipClicked
                )
            }

            when (state.contentType) {
                ContentType.NoNetwork -> NetworkNotAvailable(onReloadClick = onReloadClicked)

                ContentType.Default ->
                    DefaultContent(
                        infoText = infoText,
                        state = state,
                        startDownload = startDownload,
                        cancelDownload = cancelDownload,
                        resumeDownload = onResumeDownload,
                        onProceedClick = onProceedClicked,
                    )
                ContentType.None -> Unit
            }
        }
        when (state.dialog) {
            DialogType.SkipSetup -> SkipSetupDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                isDownloadInProgress = state.step == Step.IN_PROGRESS,
                onSkipSetup = {
                    onDialogDismissed()
                    onProceedClicked()
                },
                onCancel = onDialogDismissed
            )

            DialogType.MemoryError -> MapSetupMemoryErrorDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                onSkip = {
                    onDialogDismissed()
                    onProceedClicked()
                },
                onTryAgain = {
                    onDialogDismissed()
                    startDownload()
                },
                onClose = onDialogDismissed,
            )

            DialogType.NoNetworkConnection -> ErrorBottomSheet(
                modifier = Modifier.align(Alignment.BottomCenter),
                title = stringResource(R.string.common_label_nointernetconnection),
                desc = stringResource(R.string.maps_onboarding_error_dialog_body_connecttotheinternetusingwifiordata),
                onCloseClick = onDialogDismissed,
            )

            DialogType.NoWifiConnection -> NoWifiConnectionDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                onOpenSettingsClick = onOpenSettingsClicked,
                onCloseClick = onDialogDismissed,
            )

            DialogType.DownloadInterrupted -> ConnectionErrorDialog(
                modifier = Modifier.align(Alignment.BottomCenter),
                description = stringResource(id = R.string.maps_onboarding_error_dialog_body_connecttotheinternetusingwifiordatathenresume),
                cancelText = stringResource(id = R.string.common_dialog_button_skipsetup),
                onResumeDownloadClick = {
                    onResumeDownload()
                    onDialogDismissed()
                },
                onCancelClick = onProceedClicked,
                onCloseClick = onDialogDismissed,
            )

            null -> Unit
        }
    }
}

@Composable
private fun DefaultContent(
    infoText: Int,
    state: OnboardingDownloadSuggestedMapState,
    startDownload: () -> Unit,
    cancelDownload: () -> Unit,
    resumeDownload: () -> Unit,
    onProceedClick: () -> Unit,
) {
    Column {
        Text(
            modifier = Modifier.padding(bottom = 24.dp),
            text = stringResource(infoText),
            style = KompaktTypography500.bodyMedium
        )

        DownloadRegionCard(
            step = state.step,
            item = state.item,
            downloadProgress = state.downloadProgress,
            downloadState = state.downloadingState,
            onDownloadClick = startDownload,
            onCancelClick = cancelDownload,
            onResumeClick = resumeDownload,
            offlineModeEnabled = state.offlineModeEnabled
        )
    }

    Box(Modifier.height(104.dp), contentAlignment = Alignment.BottomCenter) {
        if (state.step == Step.FINISHED) {
            KompaktPrimaryButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                size = KompaktTheme.buttonStyle.large,
                text = stringResource(R.string.maps_onboarding_button_cta_startusingmaps),
                onClick = onProceedClick
            )
        }
    }
}

private val previewItemToDownload = ItemToDownload(
    name = "Masovian Voivodeship",
    totalSize = 128.0,
    downloadable = DownloadItem(
        id = "id",
        name = "Masovian Voivodeship",
        size = "128Mb",
        description = "",
        fileName = "masovian.obf",
        targetSize = "128Mb",
    )
)

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun OnboardingDownloadSuggestedMapIdlePreview() = KompaktTheme {
    OnboardingDownloadSuggestedMapContent(
        state = OnboardingDownloadSuggestedMapState(
            item = previewItemToDownload,
            step = Step.IDLE,
            downloadingState = DownloadingState.Default,
            downloadProgress = DownloadProgress.Empty,
        ),
        onProceedClicked = {},
        onSkipClicked = {},
        onDialogDismissed = {},
        onOpenSettingsClicked = {},
        startDownload = {},
        cancelDownload = {},
        onResumeDownload = {},
        onReloadClicked = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun OnboardingDownloadSuggestedMapFinishedPreview() = KompaktTheme {
    OnboardingDownloadSuggestedMapContent(
        state = OnboardingDownloadSuggestedMapState(
            item = previewItemToDownload,
            step = Step.FINISHED,
            downloadingState = DownloadingState.Default,
            downloadProgress = DownloadProgress.Empty,
        ),
        onProceedClicked = {},
        onSkipClicked = {},
        onDialogDismissed = {},
        onOpenSettingsClicked = {},
        startDownload = {},
        cancelDownload = {},
        onResumeDownload = {},
        onReloadClicked = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun OnboardingDownloadSuggestedMapNoNetworkPreview() = KompaktTheme {
    OnboardingDownloadSuggestedMapContent(
        state = OnboardingDownloadSuggestedMapState(
            item = previewItemToDownload,
            step = Step.IDLE,
            downloadingState = DownloadingState.Default,
            downloadProgress = DownloadProgress.Empty,
            contentType = ContentType.NoNetwork,
        ),
        onProceedClicked = {},
        onSkipClicked = {},
        onDialogDismissed = {},
        onOpenSettingsClicked = {},
        startDownload = {},
        cancelDownload = {},
        onResumeDownload = {},
        onReloadClicked = {},
    )
}
