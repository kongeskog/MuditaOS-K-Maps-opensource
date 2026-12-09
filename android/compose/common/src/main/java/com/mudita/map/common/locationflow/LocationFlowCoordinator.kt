package com.mudita.map.common.locationflow

import com.mudita.map.common.location.LocationServicesProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LocationFlowCoordinator(
    internal val provider: LocationServicesProvider,
    internal val locationSharingStepState: () -> LocationSharingStepState,
    private val scope: CoroutineScope,
    private val steps: List<LocationFlowStep>,
    private val onComplete: (LocationFlowResult) -> Unit,
) {
    private val _currentStep = MutableStateFlow<LocationFlowStep?>(null)
    val currentStep: StateFlow<LocationFlowStep?> = _currentStep.asStateFlow()

    private var currentIndex = 0

    fun start() {
        reset()
        advanceToNextApplicableStep()
    }

    fun isLocationReady(): Boolean {
        return steps.all { !it.shouldShow() }
    }

    fun enableAndNext() {
        val step = _currentStep.value ?: return

        scope.launch {
            step.onEnable?.invoke()
            currentIndex++
            advanceToNextApplicableStep()
        }
    }

    fun next() {
        _currentStep.value ?: return

        currentIndex++
        advanceToNextApplicableStep()
    }

    fun cancel() {
        val step = _currentStep.value ?: return

        val cancelResult = step.cancelResult
        finish(cancelResult)
    }

    fun finish() = finish(LocationFlowResult.NoResult)

    private fun reset() {
        currentIndex = 0
        _currentStep.value = null
    }

    private fun finish(result: LocationFlowResult) {
        onComplete(result)
        reset()
    }

    private fun advanceToNextApplicableStep() {
        while (currentIndex < steps.size) {
            val step = steps[currentIndex]
            if (step.shouldShow()) {
                _currentStep.value = step
                return
            }
            currentIndex++
        }
        finish(LocationFlowResult.AllEnabled)
    }
}
