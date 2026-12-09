package com.mudita.onboarding.ui.offline

import androidx.lifecycle.ViewModel
import com.mudita.map.common.location.LocationServicesProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class OnboardingOfflineViewModel @Inject constructor(
    val locationServicesProvider: LocationServicesProvider
) : ViewModel()
