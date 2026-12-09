package com.mudita.map.ui

sealed interface MapAction {
    data object StartLocationFlow : MapAction
    data object ShowOfflinePlusSnackbar : MapAction
}
