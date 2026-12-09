package com.mudita.map.ui.routePlanning

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.map.common.components.MapBottomSheet
import com.mudita.maps.frontitude.R

@Preview
@Composable
fun SelectLocation(modifier: Modifier = Modifier) {
    MapBottomSheet(
        modifier = modifier,
        innerModifier = Modifier
            .padding(bottom = 12.dp, top = 14.dp, start = 12.dp, end = 12.dp),
    ) {
        Text(
            text = stringResource(id = R.string.maps_common_dialog_h1_selectlocationonmap),
            style = KompaktTypography900.titleMedium,
        )
        Text(
            text = stringResource(id = R.string.maps_common_dialog_body_taponthemapto),
            style = KompaktTypography500.labelSmall,
        )
    }
}
