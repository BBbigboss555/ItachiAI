package com.itachi.assistant.ui.animations

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.ui.theme.ItachiColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated Sharingan-inspired orbital core directly bound to the live [AssistantState]
 * and real microphone/audio RMS level.
 */
@Composable
fun SharinganOrb(
    state: AssistantState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "sharingan")

    val rotationDuration = when (state) {
        AssistantState.PROCESSING -> 1600
        AssistantState.LISTENING -> 3200
        AssistantState.SPEAKING -> 4200
        AssistantState.BACKGROUND_ACTIVE -> 11000
        AssistantState.IDLE -> 15000
        AssistantState.PAUSED -> 28000
        AssistantState.ERROR -> 9000
    }

    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = rotationDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    val pulseFactor by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == AssistantState.LISTENING || state == AssistantState.SPEAKING) 680 else 1800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val accentColor = when (state) {
        AssistantState.LISTENING -> ItachiColors.Ember
        AssistantState.PROCESSING -> Color(0xFFFF6B35)
        AssistantState.SPEAKING -> ItachiColors.Crimson
        AssistantState.BACKGROUND_ACTIVE -> ItachiColors.ActiveEmerald
        AssistantState.PAUSED -> ItachiColors.PausedSlate
        AssistantState.ERROR -> ItachiColors.WarningAmber
        AssistantState.IDLE -> ItachiColors.Crimson.copy(alpha = 0.78f)
    }

    val irisColor = when (state) {
        AssistantState.PAUSED -> Color(0xFF3A3D45)
        AssistantState.ERROR -> Color(0xFF7A4408)
        else -> Color(0xFFAF0C22)
    }

    val energyScale = when (state) {
        AssistantState.LISTENING, AssistantState.SPEAKING ->
            (pulseFactor + audioLevel * 0.14f).coerceIn(0.92f, 1.2f)
        AssistantState.PAUSED -> 1.0f
        else -> pulseFactor
    }

    Canvas(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = (this.size.minDimension / 2f) * 0.78f

        // Outer ambient radial halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = if (state == AssistantState.PAUSED) 0.14f else 0.42f),
                    accentColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius * 1.32f * energyScale
            ),
            radius = baseRadius * 1.32f * energyScale,
            center = center
        )

        // Outer JARVIS-style tactical segmented ring
        rotate(degrees = if (state == AssistantState.PAUSED) 0f else -spinAngle * 0.65f, pivot = center) {
            val arcRadius = baseRadius * 1.02f
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            val segments = if (state == AssistantState.PROCESSING) 6 else 4
            val sweep = 360f / segments - 18f
            for (i in 0 until segments) {
                drawArc(
                    color = accentColor.copy(alpha = if (state == AssistantState.PAUSED) 0.35f else 0.85f),
                    startAngle = i * (360f / segments),
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 3.5.dp.toPx())
                )
            }
        }

        // Dark outer ring frame
        drawCircle(
            color = Color(0xFF0A0A0F),
            radius = baseRadius * 0.86f,
            center = center
        )

        // Main Sharingan iris
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor, irisColor, Color(0xFF42040D)),
                center = center,
                radius = baseRadius * 0.78f
            ),
            radius = baseRadius * 0.76f,
            center = center
        )

        // Inner dark ring hosting tomoe
        val tomoeOrbit = baseRadius * 0.45f
        drawCircle(
            color = Color(0xFF09090C),
            radius = tomoeOrbit,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )

        // Rotating 3-tomoe blades
        rotate(degrees = if (state == AssistantState.PAUSED) 0f else spinAngle, pivot = center) {
            for (i in 0 until 3) {
                val angleRad = (i * 120.0) * PI / 180.0
                val tx = center.x + (tomoeOrbit * cos(angleRad)).toFloat()
                val ty = center.y + (tomoeOrbit * sin(angleRad)).toFloat()

                // Tomoe tail
                val tailAngle = angleRad + 0.55
                val tailX = center.x + (tomoeOrbit * 0.92f * cos(tailAngle)).toFloat()
                val tailY = center.y + (tomoeOrbit * 0.92f * sin(tailAngle)).toFloat()
                val tailPath = Path().apply {
                    moveTo(tx, ty)
                    quadraticTo(
                        center.x + (tomoeOrbit * 1.15f * cos(angleRad + 0.25)).toFloat(),
                        center.y + (tomoeOrbit * 1.15f * sin(angleRad + 0.25)).toFloat(),
                        tailX,
                        tailY
                    )
                }
                drawPath(tailPath, color = Color(0xFF09090C), style = Stroke(width = 5.dp.toPx()))

                // Tomoe head
                drawCircle(
                    color = Color(0xFF09090C),
                    radius = baseRadius * 0.115f,
                    center = Offset(tx, ty)
                )
            }
        }

        // Pupil core
        drawCircle(
            color = Color(0xFF08080A),
            radius = baseRadius * 0.20f,
            center = center
        )

        // Subtle crimson glint on pupil
        drawCircle(
            color = Color.White.copy(alpha = 0.18f),
            radius = baseRadius * 0.045f,
            center = Offset(center.x - baseRadius * 0.07f, center.y - baseRadius * 0.07f)
        )
    }
}

/**
 * Glowing multi-bar voice waveform synced directly to assistant state and audio RMS level.
 */
@Composable
fun VoiceWaveform(
    state: AssistantState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 21
) {
    val infinite = rememberInfiniteTransition(label = "waveform")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val color = when (state) {
        AssistantState.LISTENING -> ItachiColors.Ember
        AssistantState.SPEAKING -> ItachiColors.Crimson
        AssistantState.PROCESSING -> Color(0xFFFF6B35)
        AssistantState.BACKGROUND_ACTIVE -> ItachiColors.ActiveEmerald
        AssistantState.ERROR -> ItachiColors.WarningAmber
        AssistantState.PAUSED -> ItachiColors.PausedSlate
        AssistantState.IDLE -> ItachiColors.Crimson.copy(alpha = 0.45f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.46f).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f
        val maxHeight = size.height * 0.88f

        for (i in 0 until barCount) {
            val centerNorm = 1f - (kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f))
            val envelope = 0.25f + (centerNorm * 0.75f)
            val oscillator = (sin(phase + i * 0.52f) + 1f) * 0.5f

            val heightFraction = when (state) {
                AssistantState.LISTENING ->
                    (0.14f + (audioLevel.coerceAtLeast(0.15f) * oscillator * 0.86f)) * envelope
                AssistantState.SPEAKING ->
                    (0.20f + (oscillator * 0.78f)) * envelope
                AssistantState.PROCESSING ->
                    (0.16f + ((sin(phase * 1.8f + i * 0.7f) + 1f) * 0.5f * 0.52f)) * envelope
                AssistantState.BACKGROUND_ACTIVE ->
                    (0.10f + (oscillator * 0.14f)) * envelope
                AssistantState.PAUSED -> 0.08f
                else -> (0.10f + (oscillator * 0.10f)) * envelope
            }

            val barH = (heightFraction * maxHeight).coerceAtLeast(4.dp.toPx())
            val x = i * spacing + (spacing - barWidth) / 2f

            drawRoundRect(
                color = color.copy(alpha = (0.45f + envelope * 0.55f).coerceIn(0f, 1f)),
                topLeft = Offset(x, midY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
