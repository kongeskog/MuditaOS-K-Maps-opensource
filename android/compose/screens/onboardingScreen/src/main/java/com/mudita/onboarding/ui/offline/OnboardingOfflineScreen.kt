package com.mudita.onboarding.ui.offline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mudita.kompakt.commonUi.KompaktTheme
import com.mudita.kompakt.commonUi.colorWhite
import com.mudita.kompakt.commonUi.components.button.KompaktPrimaryButton
import com.mudita.map.common.locationflow.LocationFlowHost
import com.mudita.map.common.locationflow.LocationFlowResult
import com.mudita.map.common.locationflow.rememberLocationFlowCoordinator
import com.mudita.map.common.ui.window.HideStatusBarEffect
import com.mudita.maps.frontitude.R
import com.mudita.onboarding.ui.common.OnboardingInfo
import com.mudita.onboarding.R as onboardingR

@Composable
fun OnboardingOfflineScreen(
    viewModel: OnboardingOfflineViewModel = hiltViewModel(),
    onNavigateToDownloadMapManually: () -> Unit,
    onNavigateToDownloadSuggestedMap: () -> Unit,
) {
    val coordinator = rememberLocationFlowCoordinator(
        locationServicesProvider = viewModel.locationServicesProvider,
        onComplete = { result ->
            when (result) {
                LocationFlowResult.LocationPermissionDenied,
                LocationFlowResult.GpsCancelled -> onNavigateToDownloadMapManually()

                LocationFlowResult.AllEnabled,
                LocationFlowResult.AgpsCancelled -> onNavigateToDownloadSuggestedMap()

                LocationFlowResult.NoResult -> Unit
            }
        },
    )

    HideStatusBarEffect(enabled = false)

    Box(modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
    ) {
        OnboardingOfflineContent(onContinueClick = { coordinator.start() })
        LocationFlowHost(
            coordinator = coordinator,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun OnboardingOfflineContent(
    onContinueClick: () -> Unit,
) {
    Column(
        modifier = Modifier.background(colorWhite),
    ) {
        OnboardingInfo(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .weight(1f),
            iconId = onboardingR.drawable.ic_roundabout,
            titleId = R.string.maps_savedlocations_dialog_h1_offlinenavigation,
            descriptionId = R.string.maps_onboarding_body_whenyouenteryourdestinationyour
        )
        Spacer(modifier = Modifier.height(36.dp))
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
private fun OnboardingOfflineContentPreview() = KompaktTheme {
    OnboardingOfflineContent(
        onContinueClick = {}
    )
}
