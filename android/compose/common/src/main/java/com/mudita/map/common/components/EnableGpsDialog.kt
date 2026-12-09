package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
fun EnableGpsDialog(
    onEnableClick: () -> Unit,
    onCancelClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(id = R.string.maps_gpsflow_dialog_h1_currentlocationdisabled),
            description = stringResource(id = R.string.maps_gpsflow_dialog_body_enablesharingofyourcurrent),
            confirmText = stringResource(id = R.string.common_dialog_button_enable),
            cancelText = stringResource(id = R.string.common_button_skip),
            onConfirm = onEnableClick,
            onCancel = onCancelClick,
            closeAction = onCloseClick,
        ),
        modifier = modifier,
    )
}

@Composable
@Preview
private fun EnableGpsDialogPreview() {
    EnableGpsDialog(
        onEnableClick = {},
        onCancelClick = {},
        onCloseClick = {},
    )
}
