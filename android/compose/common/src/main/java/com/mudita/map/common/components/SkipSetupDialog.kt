package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.maps.frontitude.R

@Composable
fun SkipSetupDialog(
    isDownloadInProgress: Boolean,
    onSkipSetup: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Confirm(
            title = stringResource(R.string.maps_onboarding_dialog_h1_skipmapsetup),
            description = stringResource(
                if (isDownloadInProgress) {
                    R.string.maps_onboarding_dialog_body_youllseethebasicworldmap
                } else {
                    R.string.maps_onboarding_dialog_body_youllgotothebasicworldmap
                }
            ),
            confirmText = stringResource(R.string.common_dialog_button_skipsetup),
            cancelText = stringResource(R.string.common_dialog_button_cancel),
            onConfirm = onSkipSetup,
            onCancel = onCancel,
        ),
        modifier = modifier,
    )
}

@Preview
@Composable
private fun SkipSetupDialogIdlePreview() {
    KompaktTheme {
        SkipSetupDialog(
            isDownloadInProgress = false,
            onSkipSetup = {},
            onCancel = {},
        )
    }
}

@Preview
@Composable
private fun SkipSetupDialogDownloadingPreview() {
    KompaktTheme {
        SkipSetupDialog(
            isDownloadInProgress = true,
            onSkipSetup = {},
            onCancel = {},
        )
    }
}
