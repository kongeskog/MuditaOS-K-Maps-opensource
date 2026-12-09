package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.mudita.kompakt.commonUi.components.modal.KompaktModal
import com.mudita.kompakt.commonUi.components.modal.KompaktModalType

@Composable
fun ErrorBottomSheet(
    modifier: Modifier = Modifier,
    title: String,
    desc: String,
    onCloseClick: () -> Unit = {},
) {
    KompaktModal(
        kompaktModalType = KompaktModalType.Information(
            title = title,
            description = desc,
            closeAction = onCloseClick,
        ),
        modifier = modifier,
    )
}

@Composable
@Preview
fun ErrorBottomSheetPreview() {
    ErrorBottomSheet(
        title = "Download can't start",
        desc = "Connect to Wi-Fi or turn off Wi-Fi only mode in settings."
    ) {}
}
