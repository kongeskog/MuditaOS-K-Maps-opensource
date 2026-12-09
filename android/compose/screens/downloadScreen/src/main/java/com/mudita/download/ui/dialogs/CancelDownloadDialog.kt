package com.mudita.download.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
fun CancelDownloadDialog(
    mapName: String,
    onKeepMap: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(R.string.common_dialog_h1_canceldownload),
            description = stringResource(R.string.maps_downloaded_dialog_body_youcanalwaysdownload, mapName),
            confirmText = stringResource(R.string.common_dialog_button_canceldownload),
            cancelText = stringResource(R.string.common_dialog_button_back),
            onConfirm = onCancelDownload,
            onCancel = onKeepMap,
        ),
        modifier = modifier,
    )
}

@Preview
@Composable
private fun CancelDownloadDialogPreview() {
    KompaktTheme {
        CancelDownloadDialog(
            mapName = "Pomeranian Voivodeship",
            onKeepMap = { },
            onCancelDownload = { },
        )
    }
}