package com.mudita.download.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
@Preview
fun OfflinePlusDialog(
    modifier: Modifier = Modifier,
    onCloseClick: () -> Unit = {}
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.SingleAction(
            title = stringResource(R.string.common_all_error_h1_youreusingoffline),
            description = stringResource(R.string.common_error_body_usetheleftsideswitchtoresumedownloads),
            icon = com.mudita.map.common.R.drawable.ic_offline_plus,
            isCloseIconVisible = true,
            actionText = stringResource(R.string.common_dialog_button_close),
            onAction = onCloseClick,
        ),
        modifier = modifier,
    )
}
