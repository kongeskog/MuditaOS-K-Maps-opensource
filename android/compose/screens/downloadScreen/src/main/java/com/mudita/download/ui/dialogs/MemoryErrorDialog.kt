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
fun MemoryErrorDialog(
    modifier: Modifier = Modifier,
    onTryAgainClick: () -> Unit = {},
    onCancelDownloadClick: () -> Unit = {},
    onCloseClick: () -> Unit = {},
) {
    LifecycleAwareDialog {
        KompaktModal(
            kompaktModalType = KompaktModalType.Confirm(
                title = stringResource(id = R.string.common_label_downloadfailed),
                description = stringResource(id = R.string.common_error_dialog_body_memoryisfull),
                isCloseIconVisible = true,
                confirmText = stringResource(id = R.string.common_dialog_button_canceldownload),
                cancelText = stringResource(id = R.string.common_dialog_button_tryagain),
                onConfirm = onCancelDownloadClick,
                onCancel = onTryAgainClick,
                closeAction = onCloseClick,
            ),
            modifier = modifier,
        )
    }
}
