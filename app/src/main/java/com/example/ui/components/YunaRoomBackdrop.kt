package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.model.YunaMode
import com.example.model.YunaRoom
import com.example.ui.theme.LocalYunaColors
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

private enum class DayPhase { MORNING, DAY, SUNSET, NIGHT }

private fun currentDayPhase(): DayPhase {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 6..10 -> DayPhase.MORNING
        in 11..16 -> DayPhase.DAY
        in 17..19 -> DayPhase.SUNSET
        else -> DayPhase.NIGHT
    }
}

/**
 * Atmospheric cozy room backdrop matched to Yuna's active mode (or user-selected room)
 * and subtly tinted by the current time of day (Morning / Day / Sunset / Night),
 * complete with soft window light shafts, floating dust motes, and interactive prop glow.
 */
@Composable
fun YunaRoomBackdrop(
    selectedRoom: YunaRoom,
    selectedMode: YunaMode,
    focusActive: Boolean = false,
    propPulse: Float = 0f,
    modifier: Modifier = Modifier
) {
    val effectiveRoom = if (selectedRoom == YunaRoom.AUTO) {
        when (selectedMode) {
            YunaMode.GAMING -> YunaRoom.GAMING_DESK
            YunaMode.STUDY -> YunaRoom.STUDY_CAFE
            YunaMode.WORK -> YunaRoom.WORK_STUDIO
            YunaMode.CHAT -> YunaRoom.STARLIGHT_LOUNGE
        }
    } else {
        selectedRoom
    }

    val dayPhase = remember { currentDayPhase() }
    val extras = LocalYunaColors.current

    val infinite = rememberInfiniteTransition(label = "room_ambient")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "room_drift"
    )

    Crossfade(
        targetState = effectiveRoom,
        animationSpec = tween(durationMillis = 550),
        label = "room_crossfade",
        modifier = modifier.fillMaxSize()
    ) { room ->
        val skyColors = when (dayPhase) {
            DayPhase.MORNING -> listOf(Color(0xFF9AC8FF), Color(0xFFFFD3E2))
            DayPhase.DAY -> listOf(Color(0xFF7CC4FA), Color(0xFFD8F3EE))
            DayPhase.SUNSET -> listOf(Color(0xFF6B53A6), Color(0xFFFF9FB2), Color(0xFFFFD3A5))
            DayPhase.NIGHT -> listOf(Color(0xFF14112B), Color(0xFF28204A), Color(0xFF3E2F69))
        }
        val beamColor = when (dayPhase) {
            DayPhase.MORNING -> Color(0xFFFFE5EE)
            DayPhase.DAY -> Color(0xFFE6FAFF)
            DayPhase.SUNSET -> Color(0xFFFFD4A8)
            DayPhase.NIGHT -> Color(0xFFC5B9FF)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(extras.bgTop, extras.bgMid, extras.bgBottom)
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val horizonY = h * 0.62f

                // Room ambient wall tint (slightly calmer & warmer during focus sessions)
                val focusBoost = if (focusActive) 0.10f else 0f
                val wallTint = when (room) {
                    YunaRoom.GAMING_DESK -> extras.mintPill.copy(alpha = 0.22f + focusBoost)
                    YunaRoom.STUDY_CAFE -> extras.pinkPill.copy(alpha = 0.20f + focusBoost)
                    YunaRoom.WORK_STUDIO -> extras.lavenderPill.copy(alpha = 0.24f + focusBoost)
                    else -> extras.lavenderPill.copy(alpha = 0.16f + focusBoost)
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(wallTint, Color.Transparent, extras.bgBottom.copy(alpha = 0.55f))
                    ),
                    size = Size(w, h)
                )

                // Soft cozy floorboard / rug plane + warm ambient stage reflection
                drawRect(
                    color = extras.shadowTint.copy(alpha = 0.18f),
                    topLeft = Offset(0f, horizonY),
                    size = Size(w, h - horizonY)
                )
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            beamColor.copy(alpha = (0.12f + propPulse * 0.14f).coerceAtMost(0.32f)),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, horizonY + 18.dp.toPx()),
                        radius = w * 0.36f
                    ),
                    topLeft = Offset(w * 0.14f, horizonY - 22.dp.toPx()),
                    size = Size(w * 0.72f, 80.dp.toPx())
                )
                drawLine(
                    color = extras.sparkleColor.copy(alpha = 0.16f),
                    start = Offset(0f, horizonY),
                    end = Offset(w, horizonY),
                    strokeWidth = 2.dp.toPx()
                )

                // Shared cozy window with live time-of-day sky
                val winW = w * 0.46f
                val winH = h * 0.30f
                val winLeft = when (room) {
                    YunaRoom.GAMING_DESK -> w * 0.48f
                    YunaRoom.STUDY_CAFE -> w * 0.08f
                    YunaRoom.WORK_STUDIO -> w * 0.27f
                    else -> w * 0.20f
                }
                val winTop = h * 0.12f

                // Diagonal volumetric sunbeam / moonlight shaft across the room
                val beamPath = Path().apply {
                    moveTo(winLeft, winTop + winH * 0.2f)
                    lineTo(winLeft + winW, winTop + winH * 0.2f)
                    lineTo(winLeft + winW + w * 0.18f, horizonY + h * 0.12f)
                    lineTo(winLeft - w * 0.10f, horizonY + h * 0.12f)
                    close()
                }
                drawPath(
                    path = beamPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            beamColor.copy(alpha = if (dayPhase == DayPhase.NIGHT) 0.08f else 0.13f),
                            Color.Transparent
                        ),
                        startY = winTop,
                        endY = horizonY + h * 0.12f
                    )
                )

                drawCozyWindow(
                    left = winLeft,
                    top = winTop,
                    width = winW,
                    height = winH,
                    skyColors = skyColors,
                    dayPhase = dayPhase,
                    drift = drift,
                    frameColor = extras.sparkleColor.copy(alpha = 0.28f),
                    starColor = extras.sparkleColor
                )

                when (room) {
                    YunaRoom.GAMING_DESK -> drawGamingDeskDetails(w, h, horizonY, drift + propPulse * 2f, extras.mintPill, extras.pinkPill, extras.sparkleColor)
                    YunaRoom.STUDY_CAFE -> drawStudyCafeDetails(w, h, horizonY, drift + propPulse * 2f, extras.pinkPill, extras.lavenderPill, extras.sparkleColor)
                    YunaRoom.WORK_STUDIO -> drawWorkStudioDetails(w, h, horizonY, drift + propPulse * 2f, extras.lavenderPill, extras.mintPill, extras.sparkleColor)
                    else -> drawStarlightLoungeDetails(w, h, horizonY, drift + propPulse * 2f, extras.lavenderPill, extras.pinkPill, extras.sparkleColor)
                }

                // Soft floating ambient dust motes / fireflies inside the room light
                for (i in 0 until 10) {
                    val mx = w * (0.08f + ((i * 29) % 84) / 100f) + sin(drift * 0.8f + i * 1.7f) * 14f
                    val my = h * (0.14f + ((i * 17) % 52) / 100f) + sin(drift * 1.1f + i * 0.9f) * 18f
                    val ma = (0.16f + 0.28f * ((sin(drift * 1.6f + i * 1.3f) + 1f) * 0.5f)) + propPulse * 0.25f
                    drawCircle(
                        color = beamColor.copy(alpha = ma.coerceAtMost(0.75f)),
                        radius = (1.8f + (i % 3) * 0.9f).dp.toPx(),
                        center = Offset(mx, my)
                    )
                }

                // String fairy lights softly draped near the ceiling
                drawFairyLights(w, h * 0.08f, drift, extras.sparkleColor)
            }
        }
    }
}

private fun DrawScope.drawCozyWindow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    skyColors: List<Color>,
    dayPhase: DayPhase,
    drift: Float,
    frameColor: Color,
    starColor: Color
) {
    val radius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
    // Window glow halo
    drawRoundRect(
        color = skyColors.last().copy(alpha = 0.22f),
        topLeft = Offset(left - 8.dp.toPx(), top - 8.dp.toPx()),
        size = Size(width + 16.dp.toPx(), height + 16.dp.toPx()),
        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
    )
    // Sky fill
    drawRoundRect(
        brush = Brush.verticalGradient(skyColors, startY = top, endY = top + height),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = radius
    )
    // Celestial body / clouds
    if (dayPhase == DayPhase.NIGHT) {
        val moonCenter = Offset(left + width * 0.72f, top + height * 0.28f)
        drawCircle(color = Color(0xFFFFF6D6).copy(alpha = 0.85f), radius = 14.dp.toPx(), center = moonCenter)
        drawCircle(color = skyColors.first(), radius = 11.dp.toPx(), center = Offset(moonCenter.x + 5.dp.toPx(), moonCenter.y - 3.dp.toPx()))
        for (i in 0 until 8) {
            val sx = left + width * (0.12f + (i * 0.11f))
            val sy = top + height * (0.16f + ((i * 19) % 50) / 100f)
            val a = 0.35f + 0.55f * ((sin(drift * 2f + i * 1.4f) + 1f) * 0.5f)
            drawCircle(color = starColor.copy(alpha = a), radius = 2.dp.toPx(), center = Offset(sx, sy))
        }
    } else {
        val sunX = left + width * if (dayPhase == DayPhase.MORNING) 0.26f else 0.70f
        val sunY = top + height * if (dayPhase == DayPhase.SUNSET) 0.68f else 0.30f
        drawCircle(color = Color(0xFFFFF3C4).copy(alpha = 0.68f), radius = 20.dp.toPx(), center = Offset(sunX, sunY))
        // Soft drifting cloud puff
        val cx = left + width * (0.35f + sin(drift) * 0.08f)
        val cy = top + height * 0.44f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.45f),
            topLeft = Offset(cx - 26.dp.toPx(), cy),
            size = Size(52.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        )
    }
    // Window mullion bars & border
    drawLine(frameColor, Offset(left + width / 2f, top), Offset(left + width / 2f, top + height), strokeWidth = 3.dp.toPx())
    drawLine(frameColor, Offset(left, top + height * 0.55f), Offset(left + width, top + height * 0.55f), strokeWidth = 3.dp.toPx())
    drawRoundRect(frameColor, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = radius, style = Stroke(4.dp.toPx()))
}

private fun DrawScope.drawGamingDeskDetails(
    w: Float,
    h: Float,
    horizonY: Float,
    drift: Float,
    mint: Color,
    pink: Color,
    spark: Color
) {
    // Soft RGB monitor glow on the left wall
    val glowAlpha = 0.20f + 0.10f * ((sin(drift * 1.5f) + 1f) * 0.5f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(mint.copy(alpha = glowAlpha), Color.Transparent),
            center = Offset(w * 0.20f, horizonY - h * 0.08f),
            radius = w * 0.28f
        ),
        radius = w * 0.28f,
        center = Offset(w * 0.20f, horizonY - h * 0.08f)
    )
    // Desk silhouette
    drawRoundRect(
        color = spark.copy(alpha = 0.14f),
        topLeft = Offset(w * 0.04f, horizonY - h * 0.03f),
        size = Size(w * 0.38f, 12.dp.toPx()),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
    )
    // Dual subtle glowing screens
    drawRoundRect(
        color = mint.copy(alpha = 0.38f),
        topLeft = Offset(w * 0.08f, horizonY - h * 0.15f),
        size = Size(w * 0.18f, h * 0.10f),
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
    )
    drawRoundRect(
        color = pink.copy(alpha = 0.32f),
        topLeft = Offset(w * 0.28f, horizonY - h * 0.13f),
        size = Size(w * 0.10f, h * 0.08f),
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
    )
    // Pastel LED strip along horizon
    drawLine(
        brush = Brush.horizontalGradient(listOf(mint.copy(alpha = 0.65f), pink.copy(alpha = 0.65f))),
        start = Offset(0f, horizonY),
        end = Offset(w, horizonY),
        strokeWidth = 3.dp.toPx()
    )
}

private fun DrawScope.drawStudyCafeDetails(
    w: Float,
    h: Float,
    horizonY: Float,
    drift: Float,
    pink: Color,
    lavender: Color,
    spark: Color
) {
    // Cozy warm hanging pendant lamp glow on right
    val lampX = w * 0.78f
    drawLine(spark.copy(alpha = 0.28f), Offset(lampX, 0f), Offset(lampX, h * 0.20f), strokeWidth = 2.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFE5B8).copy(alpha = 0.34f), Color.Transparent),
            center = Offset(lampX, h * 0.22f),
            radius = w * 0.26f
        ),
        radius = w * 0.26f,
        center = Offset(lampX, h * 0.22f)
    )
    // Bookshelf silhouettes
    for (row in 0..2) {
        val sy = h * (0.28f + row * 0.09f)
        drawRoundRect(
            color = lavender.copy(alpha = 0.24f),
            topLeft = Offset(w * 0.64f, sy),
            size = Size(w * 0.28f, 6.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        for (b in 0..4) {
            val bx = w * (0.66f + b * 0.05f)
            val bh = (16 + ((b * 7 + row * 5) % 10)).dp.toPx()
            drawRoundRect(
                color = if ((b + row) % 2 == 0) pink.copy(alpha = 0.32f) else lavender.copy(alpha = 0.32f),
                topLeft = Offset(bx, sy - bh),
                size = Size(10.dp.toPx(), bh),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
    // Cute rising steam wisps from desk tea mug
    val mugX = w * 0.18f
    val mugY = horizonY - 12.dp.toPx()
    drawRoundRect(
        color = pink.copy(alpha = 0.42f),
        topLeft = Offset(mugX - 9.dp.toPx(), mugY),
        size = Size(18.dp.toPx(), 12.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    val steamPath = Path().apply {
        val s = sin(drift * 2f) * 4.dp.toPx()
        moveTo(mugX, mugY - 4.dp.toPx())
        quadraticTo(mugX + s, mugY - 18.dp.toPx(), mugX - s * 0.5f, mugY - 34.dp.toPx())
    }
    drawPath(steamPath, spark.copy(alpha = 0.28f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawWorkStudioDetails(
    w: Float,
    h: Float,
    horizonY: Float,
    drift: Float,
    lavender: Color,
    mint: Color,
    spark: Color
) {
    // Sleek ambient dot grid
    val step = 42.dp.toPx()
    var gx = step / 2f
    while (gx < w) {
        var gy = step / 2f
        while (gy < horizonY) {
            drawCircle(color = spark.copy(alpha = 0.08f), radius = 1.5f, center = Offset(gx, gy))
            gy += step
        }
        gx += step
    }
    // Floating translucent holographic side cards
    val floatY = sin(drift * 1.3f) * 5.dp.toPx()
    drawRoundRect(
        color = lavender.copy(alpha = 0.22f),
        topLeft = Offset(w * 0.06f, h * 0.30f + floatY),
        size = Size(w * 0.16f, h * 0.12f),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
    )
    drawRoundRect(
        color = mint.copy(alpha = 0.20f),
        topLeft = Offset(w * 0.78f, h * 0.34f - floatY),
        size = Size(w * 0.16f, h * 0.11f),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
    )
}

private fun DrawScope.drawStarlightLoungeDetails(
    w: Float,
    h: Float,
    horizonY: Float,
    drift: Float,
    lavender: Color,
    pink: Color,
    spark: Color
) {
    // Cozy glowing pastel floor cushions / sofa silhouette
    drawRoundRect(
        color = lavender.copy(alpha = 0.22f),
        topLeft = Offset(w * 0.06f, horizonY - 22.dp.toPx()),
        size = Size(w * 0.30f, 26.dp.toPx()),
        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
    )
    drawRoundRect(
        color = pink.copy(alpha = 0.22f),
        topLeft = Offset(w * 0.68f, horizonY - 18.dp.toPx()),
        size = Size(w * 0.24f, 22.dp.toPx()),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
    )
    // Twinkling lounge stars
    val coords = listOf(0.12f to 0.18f, 0.86f to 0.22f, 0.14f to 0.44f, 0.84f to 0.42f, 0.72f to 0.14f)
    coords.forEachIndexed { idx, (fx, fy) ->
        val twinkle = 0.3f + 0.7f * ((sin(drift * 2f + idx * 1.1f) + 1f) * 0.5f)
        val r = (5f + (idx % 3) * 2.5f) * (0.7f + twinkle * 0.35f)
        val cx = w * fx
        val cy = h * fy + sin(drift + idx) * 5f
        val star = Path().apply {
            moveTo(cx, cy - r)
            quadraticTo(cx, cy, cx + r, cy)
            quadraticTo(cx, cy, cx, cy + r)
            quadraticTo(cx, cy, cx - r, cy)
            quadraticTo(cx, cy, cx, cy - r)
            close()
        }
        drawPath(star, spark.copy(alpha = twinkle * 0.75f))
    }
}

private fun DrawScope.drawFairyLights(w: Float, topY: Float, drift: Float, spark: Color) {
    val count = 9
    val path = Path().apply {
        moveTo(0f, topY)
        quadraticTo(w * 0.5f, topY + 26.dp.toPx(), w, topY)
    }
    drawPath(path, spark.copy(alpha = 0.20f), style = Stroke(width = 1.5.dp.toPx()))
    for (i in 1 until count) {
        val t = i.toFloat() / count
        val x = w * t
        val sag = 4f * t * (1f - t) * 26.dp.toPx()
        val y = topY + sag
        val pulse = 0.45f + 0.55f * ((sin(drift * 2.4f + i * 0.9f) + 1f) * 0.5f)
        drawCircle(color = Color(0xFFFFF2C2).copy(alpha = pulse * 0.32f), radius = 8.dp.toPx(), center = Offset(x, y))
        drawCircle(color = Color(0xFFFFF6D6).copy(alpha = pulse * 0.85f), radius = 2.8.dp.toPx(), center = Offset(x, y))
    }
}
