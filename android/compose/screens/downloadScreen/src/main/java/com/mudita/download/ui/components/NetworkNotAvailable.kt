package com.mudita.download.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.R
import com.mudita.maps.frontitude.R.string

@Preview(showBackground = true)
@Composable
fun NetworkNotAvailable(
    modifier: Modifier = Modifier,
    onReloadClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            modifier = Modifier.size(36.dp),
            painter = painterResource(id = R.drawable.no_internet_connection),
            contentDescription = stringResource(string.common_label_nointernetconnection),
        )
        Text(
            modifier = Modifier.padding(top = 16.dp),
            text = stringResource(string.common_label_nointernetconnection),
            style = KompaktTypography900.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            modifier = Modifier.padding(top = 8.dp),
            text = stringResource(string.maps_managingmaps_error_body_checkdataandwifiareswitchedoninsettingsorreload),
            style = KompaktTypography500.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (onReloadClick != null) {
            Spacer(modifier = Modifier.height(24.dp))
            KompaktSecondaryButton(
                text = stringResource(id = string.common_button_reload),
                onClick = onReloadClick,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NetworkNotAvailableReloadPreview() {
    NetworkNotAvailable(onReloadClick = {})
}
