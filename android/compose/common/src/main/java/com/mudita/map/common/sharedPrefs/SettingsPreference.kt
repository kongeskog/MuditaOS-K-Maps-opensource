package com.mudita.map.common.sharedPrefs

import kotlinx.coroutines.flow.Flow

interface SettingsPreference {
    val isWifiOnlyEnabled: Flow<Boolean>
    val isMapUpdatesBadgeEnabled: Flow<Boolean>

    fun getSoundEnabled(): Boolean
    fun setSoundEnabled(enabled: Boolean)
    fun registerOnSoundChangedListener(onSoundEnabled: (Boolean) -> Unit)
    fun unregisterOnSoundChangedListener(onSoundEnabled: (Boolean) -> Unit)

    fun getScreenAlwaysOnEnabled(): Boolean
    fun setScreenAlwaysOnEnabled(enabled: Boolean)

    fun getWifiOnlyEnabled(): Boolean
    fun setWifiOnlyEnabled(enabled: Boolean)

    fun getMapUpdatesBadgeEnabled(): Boolean
    fun setMapUpdatesBadgeEnabled(enabled: Boolean)
}
