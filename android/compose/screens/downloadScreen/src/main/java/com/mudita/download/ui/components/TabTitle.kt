package com.mudita.download.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.download.ui.TabRowItem
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.map.common.ui.DotBadge

@Composable
fun TabTitle(
    item: TabRowItem,
    isSelected: Boolean,
    showBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            )
            .padding(vertical = 12.dp, horizontal = 4.dp)
    ) {
        Text(
            text = item.title,
            style = if (isSelected) KompaktTypography900.labelMedium else KompaktTypography500.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (showBadge) {
            DotBadge(modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TabTitleSelectedPreview() {
    TabTitle(
        item = TabRowItem(
            title = "Downloads",
            screen = {},
        ),
        isSelected = true,
        showBadge = false,
        onClick = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun TabTitleUnselectedPreview() {
    TabTitle(
        item = TabRowItem(
            title = "All Maps",
            screen = {},
        ),
        isSelected = false,
        showBadge = false,
        onClick = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun TabTitleWithNotificationDotPreview() {
    TabTitle(
        item = TabRowItem(
            title = "Updates",
            screen = {},
        ),
        isSelected = true,
        showBadge = true,
        onClick = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun TabTitleLongWithNotificationDotPreview() {
    TabTitle(
        modifier = Modifier.width(140.dp),
        item = TabRowItem(
            title = "Long name of the tab",
            screen = {},
        ),
        isSelected = true,
        showBadge = true,
        onClick = {},
    )
}
