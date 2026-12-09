package com.mudita.download.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType
import com.mudita.map.common.components.LifecycleAwareDialog
import com.mudita.maps.frontitude.R

@Preview
@Composable
fun ConnectionErrorDialog(
    modifier: Modifier = Modifier,
    description: String = stringResource(id = R.string.common_error_dialog_body_wewilltrytoresume),
    cancelText: String = stringResource(id = R.string.common_dialog_button_canceldownload),
    onResumeDownloadClick: () -> Unit = {},
    onCancelClick: () -> Unit = {},
    onCloseClick: () -> Unit = {},
) {
    LifecycleAwareDialog {
        KompaktModal(
            kompaktModalType = KompaktModalType.Confirm(
                title = stringResource(id = R.string.common_label_downloadinterrupted),
                description = description,
                confirmText = stringResource(id = R.string.common_dialog_button_resumedownload),
                cancelText = cancelText,
                isCloseIconVisible = true,
                onConfirm = onResumeDownloadClick,
                onCancel = onCancelClick,
                closeAction = onCloseClick,
            ),
            modifier = modifier,
        )
    }
}
