package com.mudita.map.common.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.colorBlack
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.map.common.R

@Composable
fun Snackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
    @DrawableRes leadingIconResId: Int = R.drawable.ic_success,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colorWhite)
    ) {
        HorizontalDivider(thickness = 3.dp, color = colorBlack)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp)
        ) {
            Icon(
                painter = painterResource(id = leadingIconResId),
                contentDescription = null,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                modifier = Modifier.weight(1f),
                text = data.visuals.message,
                color = colorBlack,
                style = KompaktTypography500.labelMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (data.visuals.withDismissAction) {
                Icon(
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(28.dp)
                        .clickable(onClick = data::dismiss),
                    painter = painterResource(id = R.drawable.ic_cancel),
                    contentDescription = null,
                )
            }
        }
    }
}

// region Previews

@Preview
@Composable
private fun SnackbarPreview() {
    val previewData = object : SnackbarData {
        override val visuals = object : SnackbarVisuals {
            override val actionLabel: String = ""
            override val duration = SnackbarDuration.Short
            override val message: String = "Information"
            override val withDismissAction: Boolean = false
        }
        override fun dismiss() {}
        override fun performAction() {}
    }
   KompaktTheme {
       Snackbar(data = previewData)
   } 
}

@Preview
@Composable
private fun SnackbarWithClosePreview() {
    val previewData = object : SnackbarData {
        override val visuals = object : SnackbarVisuals {
            override val actionLabel: String = ""
            override val duration = SnackbarDuration.Short
            override val message: String = "Information"
            override val withDismissAction: Boolean = true
        }
        override fun dismiss() {}
        override fun performAction() {}
    }
   KompaktTheme {
       Snackbar(data = previewData)
   }
}

// endregion
