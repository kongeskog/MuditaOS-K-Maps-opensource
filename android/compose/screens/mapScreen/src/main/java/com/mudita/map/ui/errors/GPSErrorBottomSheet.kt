package com.mudita.map.ui.errors

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
@Preview
fun GPSErrorBottomSheet(
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.maps_common_error_dialog_body_checkyouhaveaclear),
    onCloseClick: () -> Unit = {},
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.SingleAction(
            title = stringResource(id = R.string.weather_errorhandling_error_toast_nogpssignal),
            description = description,
            actionText = stringResource(id = R.string.common_dialog_button_close),
            onAction = onCloseClick,
        ),
        modifier = modifier,
    )
}
