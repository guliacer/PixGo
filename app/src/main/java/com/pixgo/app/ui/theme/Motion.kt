package com.pixgo.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object PixGoMotion {
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val StandardDecelerateEasing = CubicBezierEasing(0f, 0f, 0f, 1f)
    val StandardAccelerateEasing = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    const val SHORT_DURATION = 150
    const val MEDIUM_DURATION = 300
    const val LONG_DURATION = 500
    const val EXTRA_LONG_DURATION = 700

    fun <T> emphasizedTween(duration: Int = MEDIUM_DURATION) =
        tween<T>(durationMillis = duration, easing = EmphasizedEasing)

    fun <T> standardTween(duration: Int = MEDIUM_DURATION) =
        tween<T>(durationMillis = duration, easing = StandardEasing)
}

object PixGoElevation {
    val none: Dp = 0.dp
    val level1: Dp = 1.dp
    val level2: Dp = 3.dp
    val level3: Dp = 6.dp
    val level4: Dp = 8.dp
    val level5: Dp = 12.dp
}
