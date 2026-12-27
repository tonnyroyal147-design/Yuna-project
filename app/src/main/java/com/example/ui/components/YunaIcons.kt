package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.YunaHairBase
import com.example.ui.theme.YunaHoodieMint
import com.example.ui.theme.YunaHoodiePink
import com.example.ui.theme.YunaOutline
import com.example.ui.theme.YunaStarGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Matching set of original cute pastel icons styled to match Yuna's chibi outlines.
 */
@Composable
fun YunaChatIcon(
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline,
    fillColor: Color = YunaHairBase
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val bubble = Path().apply {
            moveTo(4f * u, 6f * u)
            quadraticTo(4f * u, 3.5f * u, 7f * u, 3.5f * u)
            lineTo(17f * u, 3.5f * u)
            quadraticTo(20.5f * u, 3.5f * u, 20.5f * u, 7f * u)
            lineTo(20.5f * u, 14f * u)
            quadraticTo(20.5f * u, 17.5f * u, 17f * u, 17.5f * u)
            lineTo(10f * u, 17.5f * u)
            lineTo(5.5f * u, 21f * u)
            lineTo(6.2f * u, 17.5f * u)
            quadraticTo(4f * u, 17f * u, 4f * u, 14f * u)
            close()
        }
        drawPath(bubble, fillColor.copy(alpha = 0.55f))
        drawPath(bubble, tint, style = Stroke(1.8f * u, join = StrokeJoin.Round))
        drawCircle(tint, radius = 1.2f * u, center = Offset(9f * u, 10.5f * u))
        drawCircle(tint, radius = 1.2f * u, center = Offset(12.3f * u, 10.5f * u))
        drawCircle(tint, radius = 1.2f * u, center = Offset(15.6f * u, 10.5f * u))
    }
}

@Composable
fun YunaMicIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val fill = if (active) YunaHoodiePink else YunaHoodiePink.copy(alpha = 0.48f)
        drawRoundRect(
            color = fill,
            topLeft = Offset(8.5f * u, 3f * u),
            size = Size(7f * u, 11f * u),
            cornerRadius = CornerRadius(3.5f * u, 3.5f * u)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(8.5f * u, 3f * u),
            size = Size(7f * u, 11f * u),
            cornerRadius = CornerRadius(3.5f * u, 3.5f * u),
            style = Stroke(1.8f * u)
        )
        val arc = Path().apply {
            moveTo(5.8f * u, 11.5f * u)
            cubicTo(5.8f * u, 18.2f * u, 18.2f * u, 18.2f * u, 18.2f * u, 11.5f * u)
        }
        drawPath(arc, tint, style = Stroke(1.8f * u, cap = StrokeCap.Round))
        drawLine(tint, Offset(12f * u, 16.7f * u), Offset(12f * u, 20.5f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        drawLine(tint, Offset(8.5f * u, 20.5f * u), Offset(15.5f * u, 20.5f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    }
}

@Composable
fun YunaScreenShareIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val fill = if (active) YunaHoodieMint else YunaHoodieMint.copy(alpha = 0.55f)
        drawRoundRect(
            color = fill,
            topLeft = Offset(3f * u, 4.5f * u),
            size = Size(18f * u, 12.5f * u),
            cornerRadius = CornerRadius(3.2f * u, 3.2f * u)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(3f * u, 4.5f * u),
            size = Size(18f * u, 12.5f * u),
            cornerRadius = CornerRadius(3.2f * u, 3.2f * u),
            style = Stroke(1.8f * u)
        )
        // Stand
        drawLine(tint, Offset(12f * u, 17f * u), Offset(12f * u, 20f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        drawLine(tint, Offset(8f * u, 20f * u), Offset(16f * u, 20f * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        // Cute eyes inside monitor
        if (active) {
            drawCircle(tint, radius = 1.4f * u, center = Offset(9.2f * u, 10.6f * u))
            drawCircle(tint, radius = 1.4f * u, center = Offset(14.8f * u, 10.6f * u))
            val smile = Path().apply {
                moveTo(10.6f * u, 13.2f * u)
                quadraticTo(12f * u, 14.4f * u, 13.4f * u, 13.2f * u)
            }
            drawPath(smile, tint, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        } else {
            val arrow = Path().apply {
                moveTo(12f * u, 13.5f * u)
                lineTo(12f * u, 8.2f * u)
                moveTo(9.2f * u, 10.8f * u)
                lineTo(12f * u, 8f * u)
                lineTo(14.8f * u, 10.8f * u)
            }
            drawPath(arrow, tint, style = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun YunaSettingsIcon(
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val cx = 12f * u
        val cy = 12f * u
        val star = Path()
        for (i in 0 until 12) {
            val angle = i * (PI / 6.0)
            val r = if (i % 2 == 0) 9.2f * u else 6.8f * u
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, YunaStarGold.copy(alpha = 0.72f))
        drawPath(star, tint, style = Stroke(1.7f * u, join = StrokeJoin.Round))
        drawCircle(Color.White.copy(alpha = 0.9f), radius = 3.2f * u, center = Offset(cx, cy))
        drawCircle(tint, radius = 3.2f * u, center = Offset(cx, cy), style = Stroke(1.7f * u))
    }
}

@Composable
fun YunaSleepIcon(
    isSleeping: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        val moon = Path().apply {
            moveTo(15.5f * u, 4.2f * u)
            cubicTo(8.5f * u, 4f * u, 4.5f * u, 10f * u, 6.2f * u, 15.8f * u)
            cubicTo(7.8f * u, 21f * u, 14.5f * u, 22f * u, 18.8f * u, 17.5f * u)
            cubicTo(13.2f * u, 18f * u, 9.8f * u, 13.5f * u, 11.4f * u, 8.6f * u)
            cubicTo(12.1f * u, 6.5f * u, 13.6f * u, 5f * u, 15.5f * u, 4.2f * u)
            close()
        }
        val fill = if (isSleeping) YunaHairBase else YunaStarGold.copy(alpha = 0.6f)
        drawPath(moon, fill)
        drawPath(moon, tint, style = Stroke(1.7f * u, join = StrokeJoin.Round))
        // Tiny Z sparkle
        val z = Path().apply {
            moveTo(15.5f * u, 6.5f * u)
            lineTo(19.5f * u, 6.5f * u)
            lineTo(15.5f * u, 10.5f * u)
            lineTo(19.5f * u, 10.5f * u)
        }
        drawPath(z, tint, style = Stroke(1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun YunaPopOutIcon(
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = YunaOutline
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val u = size.minDimension / 24f
        drawRoundRect(
            color = YunaHairBase.copy(alpha = 0.25f),
            topLeft = Offset(3.5f * u, 4.5f * u),
            size = Size(17f * u, 15f * u),
            cornerRadius = CornerRadius(3f * u, 3f * u)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.5f * u, 4.5f * u),
            size = Size(17f * u, 15f * u),
            cornerRadius = CornerRadius(3f * u, 3f * u),
            style = Stroke(1.7f * u)
        )
        // Mini floating window
        drawRoundRect(
            color = YunaHoodieMint,
            topLeft = Offset(11.5f * u, 11.2f * u),
            size = Size(7f * u, 5.8f * u),
            cornerRadius = CornerRadius(1.6f * u, 1.6f * u)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(11.5f * u, 11.2f * u),
            size = Size(7f * u, 5.8f * u),
            cornerRadius = CornerRadius(1.6f * u, 1.6f * u),
            style = Stroke(1.5f * u)
        )
    }
}
