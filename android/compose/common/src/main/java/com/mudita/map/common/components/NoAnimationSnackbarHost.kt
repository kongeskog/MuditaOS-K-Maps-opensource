package com.mudita.map.common.components

import androidx.annotation.DrawableRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.mudita.map.common.R
import kotlinx.coroutines.delay

/**
 * Custom SnackbarHost that prevents animation when showing a Snackbar while maintaining default auto-dismiss behaviour.
 */
@Composable
fun NoAnimationSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    @DrawableRes leadingIconResId: Int = R.drawable.ic_success,
) {
    val data = hostState.currentSnackbarData ?: return

    LaunchedEffect(data) {
        delay(data.visuals.duration.toMillis())
        data.dismiss()
    }

    Snackbar(
        data = data,
        modifier = modifier,
        leadingIconResId = leadingIconResId,
    )
}

private fun SnackbarDuration.toMillis(): Long {
    return when (this) {
        SnackbarDuration.Short -> 4000L
        SnackbarDuration.Long -> 10000L
        SnackbarDuration.Indefinite -> Long.MAX_VALUE
    }
}