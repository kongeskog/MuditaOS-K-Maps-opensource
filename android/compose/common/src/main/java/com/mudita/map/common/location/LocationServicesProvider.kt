package com.mudita.map.common.location

interface LocationServicesProvider {
    fun shouldRequestLocationPermission(): Boolean
    fun shouldPromptEnableGps(): Boolean
    fun shouldPromptEnableAGps(): Boolean
    fun enableGps()
    fun enableAGps()
    fun isLocationAvailable(): Boolean
    fun resumeAllUpdates()
    suspend fun awaitGpsEnabled(timeoutMs: Long = 200): Boolean
}
