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
fun DeleteMapDialog(
    modifier: Modifier = Modifier,
    onKeepMap: () -> Unit = {},
    onRemoveMap: () -> Unit = {}
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(id = R.string.map_common_dialog_h1_deletemap),
            description = stringResource(id = R.string.maps_common_dialog_body_youllneedtodownloadthe),
            confirmText = stringResource(id = R.string.maps_common_dialog_button_deletemap),
            cancelText = stringResource(id = R.string.common_dialog_button_cancel),
            onConfirm = onRemoveMap,
            onCancel = onKeepMap,
        ),
        modifier = modifier,
    )
}
