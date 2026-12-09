package com.mudita.onboarding.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.map.common.ui.window.HideStatusBarEffect
import com.mudita.maps.frontitude.R
import com.mudita.onboarding.ui.common.OnboardingInfo
import com.mudita.onboarding.R as onboardingR

@Composable
fun OnboardingWelcomeScreen(
    onContinueClick: () -> Unit,
) {
    HideStatusBarEffect(enabled = false)

    Column(
        modifier = Modifier
            .background(colorWhite)
            .statusBarsPadding(),
    ) {
        OnboardingInfo(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .weight(1f),
            iconId = onboardingR.drawable.ic_welcome,
            titleId = R.string.maps_offlinenavigation_h1_welcometomaps,
            descriptionId = R.string.maps_savedlocations_dialog_body_asthisappdoesntuse
        )
        Spacer(modifier = Modifier.height(38.dp))
        KompaktPrimaryButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            size = KompaktTheme.buttonStyle.large,
            text = stringResource(R.string.common_button_cta_continue),
            onClick = onContinueClick
        )
    }
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
private fun OnboardingWelcomeScreenPreview() = KompaktTheme {
    OnboardingWelcomeScreen(
        onContinueClick = {}
    )
}
