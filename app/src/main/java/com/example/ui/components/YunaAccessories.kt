package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.model.YunaAccessory
import com.example.ui.theme.YunaHairBase
import com.example.ui.theme.YunaHoodieMint
import com.example.ui.theme.YunaHoodiePink
import com.example.ui.theme.YunaStarGold

/**
 * Draws a fluffy pastel floating pillow underneath Yuna that bobs gently.
 * Keeps Yuna's original sprite artwork completely untouched.
 */
internal fun DrawScope.drawFloatingPillow(
    cx: Float,
    cy: Float,
    width: Float,
    height: Float
) {
    val pillowLeft = cx - width / 2f
    val pillowTop = cy - height / 2f

    // Soft floating shadow underneath the cushion
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF1A1030).copy(alpha = 0.28f),
                Color.Transparent
            ),
            center = Offset(cx, cy + height * 0.68f),
            radius = width * 0.56f
        ),
        topLeft = Offset(cx - width * 0.44f, cy + height * 0.42f),
        size = Size(width * 0.88f, height * 0.46f)
    )

    // Main cushion body (cream-lavender pastel gradient)
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFF8FF),
                Color(0xFFE7D9FF),
                Color(0xFFCBB8F5)
            ),
            startY = pillowTop,
            endY = pillowTop + height
        ),
        topLeft = Offset(pillowLeft, pillowTop),
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.48f, height * 0.48f)
    )

    // Pastel piping rim
    drawRoundRect(
        color = Color(0xFF9F84D6).copy(alpha = 0.55f),
        topLeft = Offset(pillowLeft, pillowTop),
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.48f, height * 0.48f),
        style = Stroke(width = (height * 0.08f).coerceAtLeast(1.8f))
    )

    // Cute mint corner tassels
    val tasselR = height * 0.16f
    drawCircle(
        color = YunaHoodieMint,
        radius = tasselR,
        center = Offset(pillowLeft + tasselR * 0.35f, cy)
    )
    drawCircle(
        color = YunaHoodiePink,
        radius = tasselR,
        center = Offset(pillowLeft + width - tasselR * 0.35f, cy)
    )

    // Soft stitched dimple dots
    drawCircle(
        color = Color(0xFF9F84D6).copy(alpha = 0.35f),
        radius = height * 0.07f,
        center = Offset(cx - width * 0.2f, cy + height * 0.06f)
    )
    drawCircle(
        color = Color(0xFF9F84D6).copy(alpha = 0.35f),
        radius = height * 0.07f,
        center = Offset(cx + width * 0.2f, cy + height * 0.06f)
    )
}

/**
 * Draws original pastel hats and a floating angel halo aligned precisely above Yuna's crown.
 */
internal fun DrawScope.drawYunaAccessory(
    accessory: YunaAccessory,
    crownX: Float,
    crownY: Float,
    headW: Float,
    bobOffset: Float
) {
    when (accessory) {
        YunaAccessory.NONE -> Unit

        YunaAccessory.ANGEL_HALO -> {
            val haloW = headW * 0.86f
            val haloH = headW * 0.20f
            val hy = crownY - headW * 0.24f + bobOffset
            // Soft outer aura
            drawOval(
                color = YunaStarGold.copy(alpha = 0.34f),
                topLeft = Offset(crownX - haloW * 0.56f, hy - haloH * 0.7f),
                size = Size(haloW * 1.12f, haloH * 1.4f),
                style = Stroke(width = (headW * 0.085f).coerceAtLeast(4f))
            )
            // Crisp golden ring
            drawOval(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFFFFF3B0), YunaStarGold, Color(0xFFFFF8DC))
                ),
                topLeft = Offset(crownX - haloW / 2f, hy - haloH / 2f),
                size = Size(haloW, haloH),
                style = Stroke(width = (headW * 0.042f).coerceAtLeast(2.2f))
            )
            // Tiny twinkle star on halo edge
            drawTinyStar(
                center = Offset(crownX + haloW * 0.42f, hy - haloH * 0.2f),
                radius = headW * 0.07f,
                color = Color(0xFFFFF8DC)
            )
        }

        YunaAccessory.STAR_BERET -> {
            val bw = headW * 1.06f
            val bh = headW * 0.44f
            val by = crownY - headW * 0.02f
            rotate(degrees = -9f, pivot = Offset(crownX, by)) {
                // Soft pastel lavender beret dome
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFD5C2FF), YunaHairBase, Color(0xFF8C73C8)),
                        startY = by - bh * 0.65f,
                        endY = by + bh * 0.35f
                    ),
                    topLeft = Offset(crownX - bw * 0.52f, by - bh * 0.62f),
                    size = Size(bw * 1.04f, bh)
                )
                drawOval(
                    color = Color(0xFF6B53A6).copy(alpha = 0.55f),
                    topLeft = Offset(crownX - bw * 0.52f, by - bh * 0.62f),
                    size = Size(bw * 1.04f, bh),
                    style = Stroke(width = (headW * 0.02f).coerceAtLeast(1.4f))
                )
                // Little stem nub on top
                drawRoundRect(
                    color = Color(0xFF8C73C8),
                    topLeft = Offset(crownX - headW * 0.03f, by - bh * 0.72f),
                    size = Size(headW * 0.06f, headW * 0.10f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                // Mint-gold star badge
                drawTinyStar(
                    center = Offset(crownX + bw * 0.22f, by - bh * 0.18f),
                    radius = headW * 0.095f,
                    color = YunaStarGold
                )
            }
        }

        YunaAccessory.CAT_EARS_CAP -> {
            val earW = headW * 0.28f
            val earH = headW * 0.34f
            val baseY = crownY + headW * 0.08f
            val leftEarX = crownX - headW * 0.30f
            val rightEarX = crownX + headW * 0.30f

            // Cute curved pastel headband
            drawArc(
                color = YunaHoodieMint,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(crownX - headW * 0.50f, baseY - headW * 0.16f),
                size = Size(headW, headW * 0.42f),
                style = Stroke(width = (headW * 0.075f).coerceAtLeast(3.5f), cap = StrokeCap.Round)
            )

            // Left & right cat ears with pink inner triangles
            listOf(leftEarX to -1f, rightEarX to 1f).forEach { (ex, dir) ->
                val outer = Path().apply {
                    moveTo(ex - earW * 0.55f, baseY)
                    lineTo(ex + dir * earW * 0.10f, baseY - earH)
                    lineTo(ex + earW * 0.55f, baseY)
                    close()
                }
                drawPath(outer, Color(0xFFFFF8FF))
                drawPath(outer, Color(0xFF9F84D6).copy(alpha = 0.65f), style = Stroke(width = 2f))

                val inner = Path().apply {
                    moveTo(ex - earW * 0.28f, baseY - earH * 0.12f)
                    lineTo(ex + dir * earW * 0.08f, baseY - earH * 0.68f)
                    lineTo(ex + earW * 0.28f, baseY - earH * 0.12f)
                    close()
                }
                drawPath(inner, YunaHoodiePink.copy(alpha = 0.85f))
            }
        }

        YunaAccessory.SUN_HAT -> {
            val brimW = headW * 1.48f
            val brimH = headW * 0.30f
            val domeW = headW * 0.88f
            val domeH = headW * 0.44f
            val baseY = crownY + headW * 0.06f

            // Straw-cream sun hat brim
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFF2CF), Color(0xFFEED39A))
                ),
                topLeft = Offset(crownX - brimW / 2f, baseY - brimH * 0.45f),
                size = Size(brimW, brimH)
            )
            drawOval(
                color = Color(0xFFBFA069).copy(alpha = 0.6f),
                topLeft = Offset(crownX - brimW / 2f, baseY - brimH * 0.45f),
                size = Size(brimW, brimH),
                style = Stroke(width = 1.8f)
            )
            // Dome
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFF8E2), Color(0xFFF3DAA2))
                ),
                topLeft = Offset(crownX - domeW / 2f, baseY - domeH * 0.85f),
                size = Size(domeW, domeH)
            )
            // Lavender ribbon band + cute side bow
            drawRoundRect(
                color = YunaHairBase,
                topLeft = Offset(crownX - domeW * 0.48f, baseY - domeH * 0.22f),
                size = Size(domeW * 0.96f, domeH * 0.20f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawCircle(
                color = YunaHoodiePink,
                radius = headW * 0.065f,
                center = Offset(crownX + domeW * 0.36f, baseY - domeH * 0.12f)
            )
        }
    }
}

private fun DrawScope.drawTinyStar(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}
