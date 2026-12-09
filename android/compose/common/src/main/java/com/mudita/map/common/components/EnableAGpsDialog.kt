package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.map.common.R
import com.mudita.maps.frontitude.R as frontitudeR

@Composable
fun EnableAGpsDialog(
    onEnableClick: () -> Unit,
    onCancelClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            icon = R.drawable.ic_info_circle_28,
            title = stringResource(id = frontitudeR.string.settings_gpsflow_dialog_h1_enableassistedgps),
            description = stringResource(id = frontitudeR.string.settings_location_dialog_body_useslimitednetworkdatato),
            textAlignment = TextAlign.Center,
            confirmText = stringResource(id = frontitudeR.string.settings_gpsflow_dialog_button_enableassistedgps),
            cancelText = stringResource(id = frontitudeR.string.common_dialog_button_cancel),
            onConfirm = onEnableClick,
            onCancel = onCancelClick,
            closeAction = onCloseClick,
        ),
        modifier = modifier,
    )
}

@Composable
@Preview
private fun EnableAGpsDialogPreview() {
    EnableAGpsDialog(
        onEnableClick = {},
        onCancelClick = {},
        onCloseClick = {}
    )
}
