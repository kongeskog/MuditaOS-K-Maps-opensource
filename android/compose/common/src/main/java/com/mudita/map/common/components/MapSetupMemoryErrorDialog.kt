package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Preview
@Composable
fun MapSetupMemoryErrorDialog(
    modifier: Modifier = Modifier,
    onSkip: () -> Unit = {},
    onTryAgain: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    LifecycleAwareDialog {
        KompaktModal(
            kompaktModalType = KompaktModalType.Confirm(
                title = stringResource(id = R.string.maps_onboarding_error_dialog_h1_cantdownloadmap),
                description = stringResource(id = R.string.common_error_dialog_body_storageisfullfreesomespace),
                confirmText = stringResource(id = R.string.common_dialog_button_skipsetup),
                cancelText = stringResource(id = R.string.common_dialog_button_tryagain),
                isCloseIconVisible = true,
                onConfirm = onSkip,
                onCancel = onTryAgain,
                closeAction = onClose,
            ),
            modifier = modifier,
        )
    }
}
