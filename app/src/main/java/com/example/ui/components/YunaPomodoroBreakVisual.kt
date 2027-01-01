package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BreakActivity
import com.example.model.FocusPhase
import com.example.model.FocusTimerState
import com.example.service.PomodoroCoachEngine
import com.example.ui.theme.LocalYunaColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom radial Pomodoro countdown ring with smooth arc interpolation, soft breathing glow
 * while running, and gentle orbital sparkle markers.
 */
@Composable
fun PomodoroRadialCountdown(
    timer: FocusTimerState,
    formattedTime: String,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = timer.progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 220f),
        label = "pomodoro_arc_progress"
    )
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 360),
        label = "pomodoro_accent"
    )

    val infinite = rememberInfiniteTransition(label = "pomodoro_ring_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_pulse"
    )
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_orbit"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val sparkleTint = LocalYunaColors.current.sparkleColor
    val phaseLabel = when (timer.phase) {
        FocusPhase.FOCUS -> "Round ${timer.currentCycleIndex}/${timer.cyclesBeforeLongBreak}"
        FocusPhase.BREAK -> "Short Break"
        FocusPhase.LONG_BREAK -> "Long Break"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(164.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minSide = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokePx = 11.dp.toPx()
            val radius = (minSide - strokePx) / 2f - 8.dp.toPx()
            val activeScale = if (timer.isRunning) pulse else 1f

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = if (timer.isRunning) 0.22f else 0.11f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = (radius + 14.dp.toPx()) * activeScale
                ),
                radius = (radius + 14.dp.toPx()) * activeScale,
                center = center
            )

            // Base track ring
            drawCircle(
                color = trackColor,
                radius = radius,
                center = center,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Animated sweep progress arc
            val sweep = (animatedProgress * 360f).coerceAtLeast(if (timer.isRunning) 3f else 0f)
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(animatedAccent, secondaryColor, animatedAccent),
                        center = center
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Leading glowing dot at arc tip
                val tipRad = (-90f + sweep) * (PI / 180.0)
                val tipOffset = Offset(
                    x = center.x + (radius * cos(tipRad)).toFloat(),
                    y = center.y + (radius * sin(tipRad)).toFloat()
                )
                drawCircle(
                    color = sparkleTint,
                    radius = 5.5.dp.toPx(),
                    center = tipOffset
                )
                drawCircle(
                    color = animatedAccent.copy(alpha = 0.65f),
                    radius = 9.dp.toPx(),
                    center = tipOffset
                )
            }

            // Gentle orbiting study sparkles while active
            if (timer.isRunning) {
                for (i in 0 until 3) {
                    val deg = orbitAngle + i * 120f
                    val rad = deg * (PI / 180.0)
                    val orbRadius = radius + 11.dp.toPx()
                    val pos = Offset(
                        x = center.x + (orbRadius * cos(rad)).toFloat(),
                        y = center.y + (orbRadius * sin(rad)).toFloat()
                    )
                    drawCircle(
                        color = if (i % 2 == 0) animatedAccent.copy(alpha = 0.72f) else secondaryColor.copy(alpha = 0.72f),
                        radius = (2.5f + (i % 2)).dp.toPx(),
                        center = pos
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = animatedAccent
            )
        }
    }
}

/**
 * Animated break sanctuary scene shown during short and long breaks, guiding the user through
 * breathing ripples, shoulder stretches, 20-20-20 eye rest, or hydration cues.
 */
@Composable
fun PomodoroAnimatedBreakStage(
    activity: BreakActivity,
    isRunning: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "break_stage_anim")
    val breathCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath_cycle"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val drift by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    val (breathLabel, breathFactor) = PomodoroCoachEngine.breathingCueForProgress(
        if (isRunning) breathCycle else 0.18f
    )
    val animatedBreath by animateFloatAsState(
        targetValue = breathFactor,
        animationSpec = tween(durationMillis = 280),
        label = "smoothed_breath"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = accentColor.copy(alpha = 0.12f),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseR = size.minDimension * 0.24f

                when (activity) {
                    BreakActivity.BREATHE -> {
                        val expand = baseR + (size.minDimension * 0.22f * animatedBreath)
                        drawCircle(
                            color = accentColor.copy(alpha = 0.16f),
                            radius = expand * 1.32f,
                            center = center
                        )
                        drawCircle(
                            color = secondaryColor.copy(alpha = 0.24f),
                            radius = expand * 1.06f,
                            center = center
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.7f), accentColor.copy(alpha = 0.28f)),
                                center = center,
                                radius = expand
                            ),
                            radius = expand * 0.8f,
                            center = center
                        )
                    }
                    BreakActivity.STRETCH -> {
                        val arcR = size.minDimension * 0.42f
                        val swingOffset = drift * 22f
                        drawArc(
                            color = accentColor.copy(alpha = 0.55f),
                            startAngle = 200f + swingOffset,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcR, center.y - arcR * 0.75f),
                            size = Size(arcR * 2f, arcR * 1.8f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                        )
                        val leftOrb = Offset(center.x - 42.dp.toPx(), center.y + drift * 12.dp.toPx())
                        val rightOrb = Offset(center.x + 42.dp.toPx(), center.y - drift * 12.dp.toPx())
                        drawCircle(accentColor.copy(alpha = 0.72f), 8.dp.toPx(), leftOrb)
                        drawCircle(secondaryColor.copy(alpha = 0.72f), 8.dp.toPx(), rightOrb)
                    }
                    BreakActivity.EYES -> {
                        val orbX = center.x + drift * (size.width * 0.24f)
                        val orbY = center.y + sin(wavePhase) * 8.dp.toPx()
                        drawLine(
                            color = accentColor.copy(alpha = 0.28f),
                            start = Offset(24.dp.toPx(), center.y),
                            end = Offset(size.width - 24.dp.toPx(), center.y),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 0.9f), accentColor.copy(alpha = 0.1f)),
                                center = Offset(orbX, orbY),
                                radius = 26.dp.toPx()
                            ),
                            radius = 26.dp.toPx(),
                            center = Offset(orbX, orbY)
                        )
                    }
                    BreakActivity.HYDRATE -> {
                        val ripple1 = ((breathCycle * 3f) % 1f)
                        val ripple2 = ((breathCycle * 3f + 0.5f) % 1f)
                        drawCircle(
                            color = accentColor.copy(alpha = (1f - ripple1) * 0.45f),
                            radius = baseR + ripple1 * 34.dp.toPx(),
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = secondaryColor.copy(alpha = (1f - ripple2) * 0.45f),
                            radius = baseR + ripple2 * 34.dp.toPx(),
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.verticalGradient(
                                colors = listOf(secondaryColor.copy(alpha = 0.8f), accentColor.copy(alpha = 0.85f))
                            ),
                            radius = baseR * (0.78f + 0.08f * sin(wavePhase)),
                            center = center
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(
                    text = if (activity == BreakActivity.BREATHE) breathLabel else activity.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = activity.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
