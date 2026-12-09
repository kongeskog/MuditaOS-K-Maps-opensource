package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.map.common.R.drawable
import com.mudita.maps.frontitude.R


@Composable
fun NoWifiConnectionDialog(
    modifier: Modifier = Modifier,
    onOpenSettingsClick: () -> Unit = {},
    onCloseClick: () -> Unit = {},
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(id = R.string.maps_other_error_dialog_h1_nowificonnection),
            description = stringResource(id = R.string.maps_other_error_dialog_body_connecttowifiordisablewifidownloadsonly),
            icon = drawable.ic_download,
            confirmText = stringResource(id = R.string.common_dialog_button_opensettings),
            cancelText = stringResource(id = R.string.common_dialog_button_cancel),
            textAlignment = TextAlign.Center,
            onConfirm = onOpenSettingsClick,
            onCancel = onCloseClick,
            closeAction = onCloseClick,
            isCloseIconVisible = true,
        ),
        dismissOnClickOutside = false,
        modifier = modifier,
    )
}

@Composable
@Preview
private fun NoWifiConnectionDialogPreview() = KompaktTheme {
    NoWifiConnectionDialog()
}
