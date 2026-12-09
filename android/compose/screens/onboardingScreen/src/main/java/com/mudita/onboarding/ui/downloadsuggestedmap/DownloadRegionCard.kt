package com.mudita.onboarding.ui.downloadsuggestedmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.download.repository.models.DownloadItem
import com.mudita.download.ui.progress.ProgressIndicator
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.kompakt.commonUi.colorBlack
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.kompakt.commonUi.util.extensions.dashedBorder
import com.mudita.map.common.download.DownloadProgress
import com.mudita.map.common.download.DownloadingState
import com.mudita.map.common.download.getDownloadItemStateDescription
import com.mudita.map.common.ui.KompaktAnimatedLoader
import com.mudita.map.common.utils.FileSize
import com.mudita.map.common.R as commonR
import com.mudita.maps.frontitude.R as frontitudeR

@Composable
fun DownloadRegionCard(
    step: Step,
    item: ItemToDownload?,
    downloadProgress: DownloadProgress,
    downloadState: DownloadingState,
    modifier: Modifier = Modifier,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onResumeClick: () -> Unit,
    offlineModeEnabled: Boolean = false,
) {
    DashedCard(modifier) {
        if (offlineModeEnabled && step == Step.IDLE) {
            OfflineModeInfo()
            return@DashedCard
        }

        if (item == null) {
            Loading()
            return@DashedCard
        }

        val size = remember(item.totalSize) { FileSize.formatMegabytes(item.totalSize) }

        when (step) {
            Step.IDLE -> {
                MapInfo(name = item.name, size = size)
                KompaktPrimaryButton(
                    modifier = Modifier.fillMaxWidth(),
                    size = KompaktTheme.buttonStyle.large,
                    text = stringResource(frontitudeR.string.maps_onboarding_dialog_button_downloadmap),
                    onClick = onDownloadClick
                )
            }

            Step.IN_PROGRESS -> {
                Downloading(
                    displayName = item.name,
                    downloadProgress = downloadProgress,
                    downloadState = downloadState,
                    offlineModeEnabled = offlineModeEnabled
                )
                when {
                    offlineModeEnabled -> Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(frontitudeR.string.common_error_body_usetheleftsideswitchtodisableofflineplus),
                        style = KompaktTypography500.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    downloadState.isInternetError -> KompaktSecondaryButton(
                        modifier = Modifier.fillMaxWidth(),
                        attributes = KompaktTheme.buttonStyle.large,
                        text = stringResource(frontitudeR.string.common_dialog_button_resumedownload),
                        onClick = onResumeClick
                    )
                    else -> KompaktSecondaryButton(
                        modifier = Modifier.fillMaxWidth(),
                        attributes = KompaktTheme.buttonStyle.large,
                        text = stringResource(frontitudeR.string.common_dialog_button_canceldownload),
                        onClick = onCancelClick
                    )
                }
            }

            Step.FINISHED -> {
                MapInfo(name = item.name, size = size)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 10.dp, start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = commonR.drawable.ic_success),
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(frontitudeR.string.maps_onboarding_toast_regiondownloaded),
                        style = KompaktTypography500.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
fun DashedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp)
            .dashedBorder(
                strokeWidth = 2.dp,
                cornerRadius = 26.dp,
                borderColor = colorBlack,
                intervals = with(LocalDensity.current) {
                    floatArrayOf(
                        4.dp.toPx(),
                        4.dp.toPx()
                    )
                }
            )
            .padding(top = 22.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
        content = content,
    )
}

@Composable
private fun OfflineModeInfo() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(frontitudeR.string.common_all_error_h1_youreusingoffline),
            style = KompaktTypography900.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(frontitudeR.string.maps_offlineplus_error_body_usetheleftsideswitchtoseeavavliblemaps),
            style = KompaktTypography500.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun MapInfo(name: String, size: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Icon(
            painter = painterResource(id = commonR.drawable.ic_all_regions),
            contentDescription = null,
        )
        Column {
            Text(
                text = name,
                style = KompaktTypography900.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = size,
                style = KompaktTypography500.bodySmall
            )
        }
    }
}

@Composable
private fun Loading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        KompaktAnimatedLoader(loaderIconSize = 24.dp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(horizontal = 16.dp),
            text = stringResource(frontitudeR.string.maps_onboarding_status_findingyourmap),
            textAlign = TextAlign.Center,
            style = KompaktTypography900.labelLarge,
        )
    }
}

@Composable
fun Downloading(
    displayName: String,
    downloadProgress: DownloadProgress,
    downloadState: DownloadingState,
    offlineModeEnabled: Boolean = false,
) {
    val downloadStateDescription = if (!offlineModeEnabled) {
        downloadState.getDownloadItemStateDescription(LocalContext.current, downloadProgress)
    } else {
        stringResource(frontitudeR.string.common_status_paused)
    }

    Row(
        Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = KompaktTypography900.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ProgressIndicator(
                modifier = Modifier.padding(vertical = 4.dp),
                progress = downloadProgress.fraction.toFloat(),
            )
            Text(
                text = downloadStateDescription,
                style = KompaktTypography500.labelSmall
            )
        }
        if (offlineModeEnabled || downloadState.isInternetError) {
            Icon(
                modifier = Modifier.padding(start = 16.dp),
                painter = painterResource(id = commonR.drawable.ic_alert),
                contentDescription = null,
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
        fileName = "",
        targetSize = "",
    )
)

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardIdlePreview() = KompaktTheme {
    DownloadRegionCard(
        step = Step.IDLE,
        item = previewItemToDownload,
        downloadProgress = DownloadProgress(0.0, 0.0),
        downloadState = DownloadingState.Default,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardFinishedPreview() = KompaktTheme {
    DownloadRegionCard(
        step = Step.FINISHED,
        item = previewItemToDownload,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.Default,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardProgressPreview() = KompaktTheme {
    DownloadRegionCard(
        step = Step.IN_PROGRESS,
        item = previewItemToDownload,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.Downloading,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardInternetErrorPreview() = KompaktTheme {
    DownloadRegionCard(
        step = Step.IN_PROGRESS,
        item = previewItemToDownload,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.ErrorState.InternetConnectionRetryFailed,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardLoadingPreview() = KompaktTheme {
    DownloadRegionCard(
        item = null,
        step = Step.IN_PROGRESS,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.Downloading,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardOfflineModePreview() = KompaktTheme {
    DownloadRegionCard(
        item = null,
        step = Step.IDLE,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.Downloading,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
        offlineModeEnabled = true,
    )
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadRegionCardOfflineModeInProgressPreview() = KompaktTheme {
    DownloadRegionCard(
        item = previewItemToDownload,
        step = Step.IN_PROGRESS,
        downloadProgress = DownloadProgress(0.62, 260.0),
        downloadState = DownloadingState.Downloading,
        modifier = Modifier.padding(16.dp),
        onDownloadClick = {},
        onCancelClick = {},
        onResumeClick = {},
        offlineModeEnabled = true,
    )
}

