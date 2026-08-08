package com.pixgo.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun CircularWaterDropCanvas(
    fillProgress: Float,
    dropPhase: Float,
    wavePhase: Float,
    fillColor: Color,
    trackColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val minDimension = size.minDimension
        val radius = minDimension * 0.42f
        val center = Offset(size.width / 2f, size.height / 2f)
        val circleTop = center.y - radius
        val circleBottom = center.y + radius
        val circleLeft = center.x - radius
        val circleRight = center.x + radius
        val diameter = radius * 2f
        val progress = fillProgress.coerceIn(0f, 1f)
        val t = dropPhase.coerceIn(0f, 1f)
        val gravityT = t * t * (3f - 2f * t)
        val dropRadius = minDimension * (0.045f + 0.009f * sin(t * PI.toFloat()).coerceAtLeast(0f))
        val waterSurfaceY = (circleBottom - diameter * progress)
            .coerceIn(circleTop + dropRadius * 2.2f, circleBottom - dropRadius * 0.85f)
        val dropStartY = circleTop + dropRadius * 1.25f
        val dropEndY = waterSurfaceY - dropRadius * 0.2f
        val dropX = center.x + sin(t * 2f * PI.toFloat()) * minDimension * 0.018f
        val dropY = dropStartY + (dropEndY - dropStartY) * gravityT
        val impactProgress = ((t - 0.82f) / 0.18f).coerceIn(0f, 1f)
        val dropAlpha = (1f - impactProgress).coerceIn(0f, 1f)
        val circlePath = Path().apply {
            addOval(Rect(circleLeft, circleTop, circleRight, circleBottom))
        }

        drawCircle(
            color = trackColor.copy(alpha = 0.43f),
            radius = radius,
            center = center
        )

        clipPath(circlePath) {
            val waveAmp = minDimension * 0.018f * (1f - progress.coerceAtMost(0.92f))
            val phase = wavePhase * 2f * PI.toFloat()
            val waterPath = Path().apply {
                moveTo(circleLeft, circleBottom)
                lineTo(circleLeft, waterSurfaceY)
                var x = circleLeft
                val step = diameter / 12f
                while (x <= circleRight + step) {
                    val normalized = (x - circleLeft) / diameter
                    val y = waterSurfaceY + sin(normalized * 2f * PI.toFloat() + phase) * waveAmp
                    lineTo(x, y)
                    x += step
                }
                lineTo(circleRight, circleBottom)
                close()
            }
            drawPath(
                path = waterPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        fillColor.copy(alpha = 0.72f),
                        fillColor.copy(alpha = 0.94f),
                        fillColor.copy(alpha = 0.84f)
                    ),
                    startY = circleTop,
                    endY = circleBottom
                )
            )
            if (progress > 0.03f) {
                drawLine(
                    color = Color.White.copy(alpha = 0.17f),
                    start = Offset(circleLeft + diameter * 0.2f, waterSurfaceY + waveAmp * 0.35f),
                    end = Offset(circleRight - diameter * 0.2f, waterSurfaceY - waveAmp * 0.2f),
                    strokeWidth = minDimension * 0.01f,
                    cap = StrokeCap.Round
                )
            }
        }

        if (dropAlpha > 0f) {
            val dropPath = Path().apply {
                moveTo(dropX, dropY - dropRadius * 1.58f)
                cubicTo(
                    dropX - dropRadius * 1.18f,
                    dropY - dropRadius * 0.4f,
                    dropX - dropRadius * 0.9f,
                    dropY + dropRadius,
                    dropX,
                    dropY + dropRadius * 1.12f
                )
                cubicTo(
                    dropX + dropRadius * 0.9f,
                    dropY + dropRadius,
                    dropX + dropRadius * 1.18f,
                    dropY - dropRadius * 0.4f,
                    dropX,
                    dropY - dropRadius * 1.58f
                )
                close()
            }
            clipPath(circlePath) {
                drawPath(dropPath, fillColor.copy(alpha = 0.82f * dropAlpha))
            }
        }

        if (impactProgress > 0f && progress > 0.04f) {
            val splashAlpha = (1f - impactProgress) * 0.3f
            val spread = radius * 0.22f * impactProgress
            clipPath(circlePath) {
                drawCircle(
                    color = fillColor.copy(alpha = splashAlpha),
                    radius = minDimension * 0.012f * (1f - impactProgress * 0.25f),
                    center = Offset(center.x - spread, waterSurfaceY - minDimension * 0.006f)
                )
                drawCircle(
                    color = fillColor.copy(alpha = splashAlpha),
                    radius = minDimension * 0.01f * (1f - impactProgress * 0.2f),
                    center = Offset(center.x + spread, waterSurfaceY - minDimension * 0.018f)
                )
            }
        }

        drawCircle(
            color = borderColor.copy(alpha = 0.9f),
            radius = radius,
            center = center,
            style = Stroke(width = minDimension * 0.03f)
        )
    }
}
