package com.mudita.download.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.kompakt.commonUi.components.KompaktIconButton
import com.mudita.map.common.R.drawable
import com.mudita.map.common.ui.iconSize

@Composable
fun DownloadHeader(
    title: String,
    subtitle: String,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .wrapContentSize()
            .padding(start = 12.dp, top = 13.dp, end = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = KompaktTypography900.titleMedium,
            )
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = KompaktTypography500.labelSmall,
            )
        }
        KompaktIconButton(
            iconResId = drawable.ic_cancel,
            iconSize = iconSize,
            onClick = onCloseClick,
        )
    }
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun DownloadHeaderPreview() = KompaktTheme {
    DownloadHeader(
        title = "Downloading Map",
        subtitle = "5 of 10 files downloaded",
        onCloseClick = {},
    )
}
