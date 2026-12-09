package com.mudita.map.common.sharedPrefs

import kotlinx.coroutines.flow.Flow

interface MetricUnitPreference {
    val metricUnitFlow: Flow<String>

    fun getMetricUnit(): String
    fun setMetricUnit(metricUnit: String)
}
