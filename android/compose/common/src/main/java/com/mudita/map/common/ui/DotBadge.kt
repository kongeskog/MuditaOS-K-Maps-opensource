package com.mudita.map.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.colorBlack
import com.mudita.kompakt.commonUi.colorWhite

@Composable
fun DotBadge(
    modifier: Modifier = Modifier,
    dotSize: Dp = 16.dp,
    borderSize: Dp = 2.dp,
) {
    Box(
        modifier = modifier
            .size(dotSize + borderSize * 2)
            .background(color = colorWhite, shape = CircleShape)
            .padding(borderSize)
            .background(color = colorBlack, shape = CircleShape)
    )
}

@Preview
@Composable
private fun DotBadgePreview() = KompaktTheme {
    DotBadge()
}
