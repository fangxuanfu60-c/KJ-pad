package com.kejipad.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext

internal val LocalKeJiMotionAllowed = compositionLocalOf { true }

/** Read the window recomposer's system duration scale; skip optional motion entirely at zero. */
@Composable
internal fun rememberKeJiMotionAllowed(): State<Boolean> = produceState(true) {
    val scale = currentCoroutineContext()[MotionDurationScale]
    if (scale != null) {
        snapshotFlow { scale.scaleFactor > 0f }.collect { value = it }
    }
}
