package com.subhan.sarah.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.subhan.sarah.core.SarahState
import com.subhan.sarah.ui.theme.SarahColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Sarah's animated avatar.
 *  - Idle:      gentle breathing glow
 *  - Listening: audio-reactive pulse + expanding ripples (driven by mic amplitude)
 *  - Thinking:  rotating energy ring
 *  - Speaking:  smooth circular waveform
 */
@Composable
fun SarahOrb(
    state: SarahState,
    amplitude: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val breathe by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "spin"
    )
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing)),
        label = "phase"
    )
    val ripple by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing)),
        label = "ripple"
    )
    val amp by animateFloatAsState(amplitude.coerceIn(0f, 1f), tween(90), label = "amp")
    val tint by animateColorAsState(
        when (state) {
            SarahState.Idle -> SarahColors.Cyan
            SarahState.Listening -> SarahColors.Mint
            SarahState.Thinking -> SarahColors.Violet
            SarahState.Speaking -> Color(0xFF40C4FF)
        },
        tween(500), label = "tint"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else Modifier

    Canvas(
        modifier = modifier
            .then(clickModifier)
            .semantics { contentDescription = "Sarah is ${state.name.lowercase()}" }
    ) {
        val c = center
        val minDim = min(size.width, size.height)
        val base = minDim / 2f * 0.42f
        val stroke = 3.dp.toPx()

        val scale = when (state) {
            SarahState.Idle -> 1f + 0.05f * breathe
            SarahState.Listening -> 1f + 0.28f * amp
            SarahState.Thinking -> 0.96f + 0.04f * breathe
            SarahState.Speaking -> 1f + 0.05f * sin(phase * 2f)
        }
        val r = base * scale

        // Outer glow
        val glowAlpha = when (state) {
            SarahState.Idle -> 0.22f + 0.18f * breathe
            SarahState.Listening -> 0.30f + 0.45f * amp
            SarahState.Thinking -> 0.30f
            SarahState.Speaking -> 0.35f + 0.1f * sin(phase)
        }
        drawCircle(
            brush = Brush.radialGradient(
                listOf(tint.copy(alpha = glowAlpha), Color.Transparent),
                center = c, radius = minDim / 2f
            ),
            radius = minDim / 2f, center = c
        )

        // State-specific decorations
        when (state) {
            SarahState.Idle -> {
                drawCircle(tint.copy(alpha = 0.35f), radius = base * 1.32f, center = c, style = Stroke(stroke / 2))
            }
            SarahState.Listening -> {
                for (k in 0..1) {
                    val p = (ripple + k * 0.5f) % 1f
                    drawCircle(
                        tint.copy(alpha = (1f - p) * 0.55f),
                        radius = r * (1.1f + 0.9f * p),
                        center = c,
                        style = Stroke(stroke)
                    )
                }
            }
            SarahState.Thinking -> {
                val ringR = base * 1.4f
                drawCircle(tint.copy(alpha = 0.18f), radius = ringR, center = c, style = Stroke(stroke))
                rotate(degrees = spin, pivot = c) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color.Transparent, tint.copy(alpha = 0.2f), tint, Color.Transparent),
                            center = c
                        ),
                        startAngle = 0f, sweepAngle = 300f, useCenter = false,
                        topLeft = Offset(c.x - ringR, c.y - ringR),
                        size = Size(ringR * 2, ringR * 2),
                        style = Stroke(stroke * 2f, cap = StrokeCap.Round)
                    )
                }
                rotate(degrees = -spin * 0.6f, pivot = c) {
                    drawArc(
                        color = tint.copy(alpha = 0.5f),
                        startAngle = 40f, sweepAngle = 70f, useCenter = false,
                        topLeft = Offset(c.x - ringR * 1.18f, c.y - ringR * 1.18f),
                        size = Size(ringR * 2.36f, ringR * 2.36f),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
            SarahState.Speaking -> {
                for (layer in 0..2) {
                    val path = Path()
                    val steps = 120
                    val layerAmp = base * (0.16f - layer * 0.04f) * (0.65f + 0.35f * sin(phase * 1.5f + layer))
                    for (i in 0..steps) {
                        val a = (i.toFloat() / steps) * 2f * PI.toFloat()
                        val wobble = sin(a * (5 + layer * 2) + phase * (1 + layer * 0.6f)) +
                            0.5f * sin(a * 9 - phase * 1.7f)
                        val rad = base * (1.38f + layer * 0.06f) + layerAmp * wobble
                        val x = c.x + rad * cos(a)
                        val y = c.y + rad * sin(a)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, tint.copy(alpha = 0.85f - layer * 0.25f), style = Stroke(stroke - layer * 0.6f.dp.toPx()))
                }
            }
        }

        // Core sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.95f), tint, tint.copy(alpha = 0.55f), SarahColors.Obsidian),
                center = Offset(c.x - r * 0.28f, c.y - r * 0.32f),
                radius = r * 1.5f
            ),
            radius = r, center = c
        )
        // Specular highlight
        drawCircle(
            Color.White.copy(alpha = 0.35f),
            radius = r * 0.22f,
            center = Offset(c.x - r * 0.35f, c.y - r * 0.4f)
        )
        drawCircle(tint.copy(alpha = 0.9f), radius = r, center = c, style = Stroke(1.5.dp.toPx()))
    }
}
