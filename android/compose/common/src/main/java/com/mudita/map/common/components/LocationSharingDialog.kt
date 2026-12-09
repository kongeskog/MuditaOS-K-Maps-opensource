package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.maps.frontitude.R
import com.mudita.map.common.R as commonR

@Composable
fun LocationSharingDialog(
    modifier: Modifier = Modifier,
    onOpenSettingsClick: () -> Unit = {},
    onManageMapsClick: () -> Unit = {},
    onCloseClick: () -> Unit = {},
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(id = R.string.common_error_dialog_h1_locationsharingdisabled),
            description = stringResource(id = R.string.maps_gpsflow_error_dialog_body_enablecurrentlocationinphonesettings),
            textAlignment = TextAlign.Center,
            icon = commonR.drawable.ic_location_pin,
            confirmText = stringResource(id = R.string.common_dialog_button_opensettings),
            cancelText = stringResource(id = R.string.maps_onboading_button_cta_managemaps),
            onConfirm = onOpenSettingsClick,
            onCancel = onManageMapsClick,
            closeAction = onCloseClick,
            isCloseIconVisible = true,
        ),
        dismissOnClickOutside = false,
        modifier = modifier,
    )
}

@Composable
@Preview
private fun LocationSharingDialogPreview() = KompaktTheme {
    LocationSharingDialog(
        onOpenSettingsClick = {},
        onManageMapsClick = {},
        onCloseClick = {},
    )
}
