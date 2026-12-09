package com.mudita.map.common.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * Wraps dialog [content] so that it is only composed when the lifecycle
 * is at least [minLifecycleState] (defaults to [Lifecycle.State.RESUMED]).
 */
@Composable
fun LifecycleAwareDialog(
    minLifecycleState: Lifecycle.State = Lifecycle.State.RESUMED,
    content: @Composable () -> Unit,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycleState.isAtLeast(minLifecycleState)) {
        return
    }
    content()
}
