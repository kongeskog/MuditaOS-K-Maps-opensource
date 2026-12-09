package com.mudita.onboarding.ui.downloadsuggestedmap

sealed class OnboardingDownloadSuggestedMapAction {
    data object NavigateToDownloadMapManually : OnboardingDownloadSuggestedMapAction()
}
