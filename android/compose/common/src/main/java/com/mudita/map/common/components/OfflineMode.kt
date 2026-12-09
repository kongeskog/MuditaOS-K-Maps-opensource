package com.mudita.map.common.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.mudita.maps.frontitude.R
import com.mudita.map.common.R as commonR


@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
fun OfflineMode() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxHeight()
            .padding(horizontal = 16.dp)
    ) {
        Image(
            painter = painterResource(commonR.drawable.ic_offline_plus_outlined),
            contentDescription = null
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(id = R.string.common_all_error_h1_youreusingoffline),
            style = KompaktTypography900.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            modifier = Modifier.padding(top = 8.dp),
            text = stringResource(id = R.string.maps_offlineplus_error_body_usetheleftsideswitchtoseeavavliblemaps),
            style = KompaktTypography500.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}