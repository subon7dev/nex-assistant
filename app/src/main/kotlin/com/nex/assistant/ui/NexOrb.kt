package com.nex.assistant.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nex.assistant.domain.OrbState
import com.nex.assistant.ui.theme.NexBlack
import com.nex.assistant.ui.theme.NexCyan
import com.nex.assistant.ui.theme.NexError
import com.nex.assistant.ui.theme.NexOffline
import com.nex.assistant.ui.theme.NexPurple

/**
 * Large central animated NEX Orb. Each [OrbState] has a distinct animation.
 * No emojis; vector/Canvas drawing only.
 */
@Composable
fun NexOrb(
    state: OrbState,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
) {
    val transition = rememberInfiniteTransition(label = "nex-orb")

    // Breathing for idle
    val breathe by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    // Fast pulse for listening/speaking
    val pulse by transition.animateFloat(
        initialValue = 0.85f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    // Rotation for thinking/executing
    val spinSlow by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "spinSlow",
    )
    val spinFast by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "spinFast",
    )
    // Blink for error
    val blink by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "blink",
    )
    // Waveform amplitude for speaking
    val wave by transition.animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wave",
    )

    val baseColor by animateColorAsState(colorFor(state), tween(400), label = "orbColor")

    Canvas(modifier = modifier.size(size)) {
        val c = center
        val baseRadius = this.size.minDimension / 2f * 0.62f

        val scale = when (state) {
            OrbState.IDLE -> breathe
            OrbState.LISTENING -> pulse
            OrbState.SPEAKING -> pulse
            OrbState.INTERRUPTED -> 0.9f
            OrbState.OFFLINE -> 0.9f
            OrbState.ERROR -> 1f
            else -> 1f
        }
        val radius = baseRadius * scale

        // Outer glow ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(baseColor.copy(alpha = 0.28f), Color.Transparent),
                center = c, radius = baseRadius * 1.5f,
            ),
            radius = baseRadius * 1.5f, center = c,
        )

        when (state) {
            OrbState.THINKING -> {
                // Rotating partial arc
                rotateDegrees(spinSlow, c) {
                    drawArc(
                        color = baseColor, startAngle = 0f, sweepAngle = 90f, useCenter = false,
                        topLeft = Offset(c.x - baseRadius * 1.18f, c.y - baseRadius * 1.18f),
                        size = androidx.compose.ui.geometry.Size(baseRadius * 2.36f, baseRadius * 2.36f),
                        style = Stroke(width = baseRadius * 0.06f),
                    )
                }
            }
            OrbState.EXECUTING -> {
                rotateDegrees(spinFast, c) {
                    drawArc(
                        color = baseColor, startAngle = 0f, sweepAngle = 60f, useCenter = false,
                        topLeft = Offset(c.x - baseRadius * 1.18f, c.y - baseRadius * 1.18f),
                        size = androidx.compose.ui.geometry.Size(baseRadius * 2.36f, baseRadius * 2.36f),
                        style = Stroke(width = baseRadius * 0.06f),
                    )
                }
                rotateDegrees(-spinFast, c) {
                    drawArc(
                        color = NexPurple, startAngle = 180f, sweepAngle = 60f, useCenter = false,
                        topLeft = Offset(c.x - baseRadius * 1.32f, c.y - baseRadius * 1.32f),
                        size = androidx.compose.ui.geometry.Size(baseRadius * 2.64f, baseRadius * 2.64f),
                        style = Stroke(width = baseRadius * 0.04f),
                    )
                }
            }
            OrbState.SPEAKING -> {
                // Concentric waveform rings
                for (i in 1..3) {
                    val r = baseRadius * (1.05f + i * 0.12f * wave)
                    drawCircle(
                        color = baseColor.copy(alpha = 0.5f - i * 0.12f),
                        radius = r, center = c, style = Stroke(width = baseRadius * 0.03f),
                    )
                }
            }
            OrbState.LISTENING -> {
                // Listening ring
                drawCircle(
                    color = baseColor.copy(alpha = 0.6f),
                    radius = baseRadius * 1.16f, center = c, style = Stroke(width = baseRadius * 0.04f),
                )
            }
            OrbState.INTERRUPTED -> {
                drawCircle(
                    color = NexPurple, radius = baseRadius * 1.2f, center = c,
                    style = Stroke(width = baseRadius * 0.05f),
                )
            }
            OrbState.OFFLINE -> {
                drawCircle(color = baseColor.copy(alpha = 0.4f), radius = baseRadius * 1.15f, center = c, style = Stroke(width = baseRadius * 0.03f))
            }
            else -> Unit
        }

        // Core sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(baseColor.copy(alpha = 0.95f), baseColor.copy(alpha = 0.35f), NexBlack),
                center = Offset(c.x - radius * 0.25f, c.y - radius * 0.25f), radius = radius,
            ),
            radius = radius, center = c,
        )
        // Inner ring
        drawCircle(color = baseColor, radius = radius, center = c, style = Stroke(width = baseRadius * 0.03f))

        // Error blink overlay
        if (state == OrbState.ERROR) {
            drawCircle(color = NexError.copy(alpha = blink * 0.35f), radius = radius * 1.1f, center = c)
        }
    }
}

private fun colorFor(state: OrbState): Color = when (state) {
    OrbState.IDLE -> NexCyan
    OrbState.LISTENING -> NexCyan
    OrbState.THINKING -> NexPurple
    OrbState.EXECUTING -> NexCyan
    OrbState.SPEAKING -> NexCyan
    OrbState.INTERRUPTED -> NexPurple
    OrbState.ERROR -> NexError
    OrbState.OFFLINE -> NexOffline
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateDegrees(
    degrees: Float,
    pivot: Offset,
    block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
) {
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(pivot.x, pivot.y)
    canvas.rotate(degrees)
    canvas.translate(-pivot.x, -pivot.y)
    this.block()
    canvas.restore()
}
