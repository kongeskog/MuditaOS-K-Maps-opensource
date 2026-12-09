package com.mudita.map.common.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mudita.map.common.R
import com.mudita.map.common.ui.KompaktAnimatedLoaderDefaults.ANIMATION_STEP_DEGREES
import com.mudita.map.common.ui.KompaktAnimatedLoaderDefaults.FRAME_DURATION
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object KompaktAnimatedLoaderDefaults {
    const val FRAME_DURATION = 250L
    const val ANIMATION_STEP_DEGREES = 45f
}

@Composable
fun KompaktAnimatedLoader(
    modifier: Modifier = Modifier,
    loaderIconSize: Dp = 40.dp,
) {
    Box(modifier, Alignment.Center) {
        val rotationDegree = remember { mutableFloatStateOf(0f) }

        LaunchedEffect(Unit) {
            while (currentCoroutineContext().isActive) {
                delay(FRAME_DURATION)
                rotationDegree.floatValue =
                    (rotationDegree.floatValue + ANIMATION_STEP_DEGREES) % 360
            }
        }

        Image(
            painter = painterResource(R.drawable.ic_loader_background),
            contentDescription = null,
            modifier = Modifier.size(loaderIconSize),
        )

        Image(
            painter = painterResource(R.drawable.ic_loader_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(loaderIconSize)
                .graphicsLayer { rotationZ = rotationDegree.floatValue },
        )
    }
}

@Preview(backgroundColor = 0xFFFFFFFF)
@Composable
private fun KompaktAnimatedLoaderPreview() {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        KompaktAnimatedLoader()
    }
}
