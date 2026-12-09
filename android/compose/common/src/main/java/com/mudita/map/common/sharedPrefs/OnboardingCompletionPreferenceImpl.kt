package com.mudita.map.common.sharedPrefs

import android.content.SharedPreferences
import javax.inject.Inject
import androidx.core.content.edit

class OnboardingCompletionPreferenceImpl @Inject constructor(
    private val sharedPreferences: SharedPreferences
) : OnboardingCompletionPreference {

    companion object {
        const val ONBOARDING_COMPLETED_KEY = "onboarding_completed"
    }

    override fun isOnboardingCompleted(): Boolean {
        return sharedPreferences.getBoolean(ONBOARDING_COMPLETED_KEY, false)
    }

    override fun setOnboardingCompleted() {
        sharedPreferences.edit { putBoolean(ONBOARDING_COMPLETED_KEY, true) }
    }
}
