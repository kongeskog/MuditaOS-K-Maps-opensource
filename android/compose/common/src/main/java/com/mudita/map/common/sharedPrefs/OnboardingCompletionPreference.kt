package com.mudita.map.common.sharedPrefs

interface OnboardingCompletionPreference {
    fun isOnboardingCompleted(): Boolean
    fun setOnboardingCompleted()
}
