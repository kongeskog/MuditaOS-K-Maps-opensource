package com.mudita.onboarding.ui.common

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.KompaktTypography500
import com.mudita.kompakt.commonUi.KompaktTypography900
import com.mudita.maps.frontitude.R
import com.mudita.onboarding.R as onboardingR

@Composable
internal fun OnboardingInfo(
    @DrawableRes iconId: Int,
    @StringRes titleId: Int,
    @StringRes descriptionId: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = iconId),
            contentDescription = null
        )
        Text(
            modifier = Modifier.padding(top = 18.dp),
            text = stringResource(id = titleId),
            style = KompaktTypography900.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            modifier = Modifier.padding(top = 8.dp),
            text = stringResource(id = descriptionId),
            style = KompaktTypography500.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun OnboardingInfoPreview() = KompaktTheme {
    OnboardingInfo(
        iconId = onboardingR.drawable.ic_roundabout,
        titleId = R.string.maps_offlinenavigation_h1_welcometomaps,
        descriptionId = R.string.maps_savedlocations_dialog_body_asthisappdoesntuse
    )
}
