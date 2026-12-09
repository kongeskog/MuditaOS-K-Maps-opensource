package com.mudita.onboarding.ui.downloadmapmanually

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
import com.mudita.kompakt.commonUi.components.button.KompaktButtonAttributes
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.kompakt.commonUi.components.button.KompaktSecondaryButton
import com.mudita.map.common.ui.window.HideStatusBarEffect
import com.mudita.maps.frontitude.R
import com.mudita.onboarding.ui.common.OnboardingInfo
import com.mudita.map.common.R as commonR

@Composable
fun OnboardingDownloadMapManuallyScreen(
    onSetupMapsClick: () -> Unit,
    onSkipSetupClicked: () -> Unit,
) {
    HideStatusBarEffect(enabled = false)

    Column(modifier = Modifier
        .background(colorWhite)
        .statusBarsPadding()
    ) {
        Spacer(modifier = Modifier.height(52.dp))
        OnboardingInfo(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .weight(1f),
            iconId = commonR.drawable.icon_border_map,
            titleId = R.string.maps_downloaded_emptystate_h1_theworldawaits,
            descriptionId = R.string.maps_downloaded_emptystate_body_browseorsearch
        )
        KompaktPrimaryButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            size = KompaktTheme.buttonStyle.large,
            text = stringResource(R.string.maps_onboarding_button_setupmaps),
            onClick = onSetupMapsClick
        )
        KompaktSecondaryButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            attributes = KompaktButtonAttributes.Large,
            text = stringResource(R.string.common_dialog_button_skipsetup),
            onClick = onSkipSetupClicked
        )
    }
}

@Composable
@Preview(backgroundColor = 0xffffffff, showBackground = true)
fun OnboardingDownloadMapManuallyScreenPreview() = KompaktTheme {
    OnboardingDownloadMapManuallyScreen(
        onSetupMapsClick = {},
        onSkipSetupClicked = {}
    )
}
