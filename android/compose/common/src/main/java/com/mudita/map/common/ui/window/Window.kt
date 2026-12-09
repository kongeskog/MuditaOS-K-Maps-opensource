package com.mudita.map.common.ui.window

import android.app.Activity
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext

@Composable
fun HideStatusBarEffect(enabled: Boolean = true) {
    val context = LocalContext.current
    LaunchedEffect(enabled, context) {
        val insetsController = (context as? Activity)?.window?.insetsController ?: return@LaunchedEffect
        if (enabled) {
            insetsController.hideStatusBar()
        } else {
            insetsController.showStatusBar()
        }
    }
}

private fun WindowInsetsController.showStatusBar() {
    show(WindowInsets.Type.statusBars())
}

private fun WindowInsetsController.hideStatusBar() {
    hide(WindowInsets.Type.statusBars())
}
