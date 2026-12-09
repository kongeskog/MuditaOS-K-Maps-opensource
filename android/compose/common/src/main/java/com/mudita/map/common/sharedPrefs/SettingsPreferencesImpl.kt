package com.mudita.map.common.sharedPrefs

import android.content.SharedPreferences
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import androidx.core.content.edit

class SettingsPreferencesImpl @Inject constructor(private val sharedPreferences: SharedPreferences) : SettingsPreference {

    companion object {
        const val SOUND_KEY = "sound"
        const val SCREEN_ALWAYS_ON_KEY = "screen_always_on"
        const val WIFI_ONLY_KEY = "wifi_only"
        const val MAP_UPDATES_BADGE_KEY = "map_updates_badge"
    }

    override val isWifiOnlyEnabled: Flow<Boolean> = observePreferenceKey(WIFI_ONLY_KEY, ::getWifiOnlyEnabled)
    override val isMapUpdatesBadgeEnabled: Flow<Boolean> = observePreferenceKey(MAP_UPDATES_BADGE_KEY, ::getMapUpdatesBadgeEnabled)

    private val soundChangedListeners = mutableListOf<(Boolean) -> Unit>()

    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
        if (key == SOUND_KEY && soundChangedListeners.isNotEmpty()) {
            val soundEnabled = sharedPreferences.getBoolean(SOUND_KEY, getSoundEnabled())
            soundChangedListeners.forEach { it(soundEnabled) }
        }
    }

    init {
        sharedPreferences.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    override fun getSoundEnabled(): Boolean = sharedPreferences.getBoolean(SOUND_KEY, true)

    override fun setSoundEnabled(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(SOUND_KEY, enabled) }
    }

    override fun registerOnSoundChangedListener(onSoundEnabled: (Boolean) -> Unit) {
        soundChangedListeners.add(onSoundEnabled)
    }

    override fun unregisterOnSoundChangedListener(onSoundEnabled: (Boolean) -> Unit) {
        soundChangedListeners.remove(onSoundEnabled)
    }

    override fun getScreenAlwaysOnEnabled(): Boolean = sharedPreferences.getBoolean(SCREEN_ALWAYS_ON_KEY, true)

    override fun setScreenAlwaysOnEnabled(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(SCREEN_ALWAYS_ON_KEY, enabled) }
    }

    override fun getWifiOnlyEnabled(): Boolean = sharedPreferences.getBoolean(WIFI_ONLY_KEY, true)

    override fun setWifiOnlyEnabled(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(WIFI_ONLY_KEY, enabled) }
    }

    override fun getMapUpdatesBadgeEnabled() = sharedPreferences.getBoolean(MAP_UPDATES_BADGE_KEY, true)

    override fun setMapUpdatesBadgeEnabled(enabled: Boolean) {
        sharedPreferences.edit { putBoolean(MAP_UPDATES_BADGE_KEY, enabled) }
    }

    private fun <T> observePreferenceKey(preferenceKey: String, getValueFunction: () -> T): Flow<T> = callbackFlow {
        trySend(getValueFunction())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == preferenceKey) trySend(getValueFunction())
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate()
}
