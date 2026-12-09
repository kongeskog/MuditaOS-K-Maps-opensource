package com.mudita.map.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
fun NavigationUnavailableDialog(
    onDismiss: () -> Unit = {},
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.SingleAction(
            title = stringResource(R.string.maps_other_error_dialog_h1_navigationunavalible),
            description = stringResource(R.string.maps_other_error_dialog_body_insertsdcardwiththemapordownloadmap),
            isCloseIconVisible = true,
            actionText = stringResource(R.string.common_button_ok),
            onAction = onDismiss,
            closeAction = onDismiss,
        ),
    )
}

@Composable
@Preview
private fun NavigationUnavailableDialogPreview() {
    NavigationUnavailableDialog { }
}
