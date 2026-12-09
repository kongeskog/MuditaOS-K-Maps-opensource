package com.mudita.map.common.locationflow

sealed interface LocationFlowResult {
    data object AllEnabled : LocationFlowResult
    data object LocationPermissionDenied : LocationFlowResult
    data object GpsCancelled : LocationFlowResult
    data object AgpsCancelled : LocationFlowResult
    data object NoResult : LocationFlowResult
}
