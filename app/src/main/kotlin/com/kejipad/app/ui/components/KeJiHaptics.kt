package com.kejipad.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView

/**
 * 全局三级语义触感字典：
 * - tick(): 刻度微拨（切换 Tab、翻周、滑过掌握度方格）
 * - confirm(): 磁吸落槽 / 印章确认 / 题组答对
 * - reject(): 错词物理拒止 / 干扰项警示
 */
@Stable
class KeJiHapticController(private val view: View) {
    fun tick() {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun confirm() {
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            view.performHapticFeedback(code)
        }
    }

    fun reject() {
        runCatching {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(code)
        }
    }
}

@Composable
fun rememberKeJiHaptics(): KeJiHapticController {
    val view = LocalView.current
    return remember(view) { KeJiHapticController(view) }
}

/**
 * 物理阻尼错词微震：当 trigger > 0 且递增时触发一次水平阻尼抖动。
 */
fun Modifier.keJiShake(trigger: Int, amplitudePx: Float = 12f): Modifier = composed {
    val offsetX = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            offsetX.snapTo(0f)
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 260
                    (-amplitudePx) at 45
                    amplitudePx at 95
                    (-amplitudePx * 0.55f) at 145
                    (amplitudePx * 0.35f) at 195
                    (-amplitudePx * 0.15f) at 230
                    0f at 260
                }
            )
        }
    }
    this.graphicsLayer { translationX = offsetX.value }
}

/**
 * 磁吸确认微回弹：当 confirmed 变为 true 时执行一次轻量果断的落槽回弹。
 */
fun Modifier.keJiConfirmPop(confirmed: Boolean): Modifier = composed {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(confirmed) {
        if (confirmed) {
            scale.snapTo(0.95f)
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }
    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * 纯视觉物理按压手感：按下时 0.97x 微陷、松手弹簧回弹，零震动、不拦截点击。
 */
fun Modifier.keJiPressScale(
    pressedScale: Float = 0.97f,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "keJiPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
