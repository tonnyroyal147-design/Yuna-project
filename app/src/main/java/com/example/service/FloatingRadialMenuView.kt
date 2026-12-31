package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class RadialMenuAction(
    val id: String,
    val label: String,
    val iconRes: Int,
    val accentColor: Int,
    val onClick: () -> Unit
)

data class RadialLayoutResult(
    val windowX: Int,
    val windowY: Int,
    val windowSizePx: Int,
    val centerX: Int,
    val centerY: Int,
    val itemOffsets: List<Pair<Int, Int>>
)

/**
 * Pure geometry helper for the round long-press menu around floating Yuna.
 * Clamps the overlay window squarely inside the screen so no circular button is clipped.
 */
object RadialMenuGeometry {
    fun computeLayout(
        anchorCenterX: Int,
        anchorCenterY: Int,
        screenW: Int,
        screenH: Int,
        itemCount: Int,
        radiusPx: Int,
        itemSizePx: Int,
        edgeMarginPx: Int
    ): RadialLayoutResult {
        val windowSize = (radiusPx * 2 + itemSizePx + edgeMarginPx * 2)
            .coerceAtMost(minOf(screenW, screenH).coerceAtLeast(itemSizePx * 2))
        val effectiveRadius = ((windowSize - itemSizePx - edgeMarginPx * 2) / 2)
            .coerceAtLeast(itemSizePx)
        val cx = windowSize / 2
        val cy = windowSize / 2

        val maxWinX = (screenW - windowSize).coerceAtLeast(0)
        val maxWinY = (screenH - windowSize).coerceAtLeast(0)
        val winX = (anchorCenterX - cx).coerceIn(0, maxWinX)
        val winY = (anchorCenterY - cy).coerceIn(0, maxWinY)

        val offsets = if (itemCount <= 0) {
            emptyList()
        } else {
            List(itemCount) { index ->
                val angleRad = -PI / 2.0 + (2.0 * PI * index / itemCount)
                val ix = (cx + cos(angleRad) * effectiveRadius - itemSizePx / 2f).roundToInt()
                val iy = (cy + sin(angleRad) * effectiveRadius - itemSizePx / 2f).roundToInt()
                ix.coerceIn(0, (windowSize - itemSizePx).coerceAtLeast(0)) to
                    iy.coerceIn(0, (windowSize - itemSizePx).coerceAtLeast(0))
            }
        }
        return RadialLayoutResult(
            windowX = winX,
            windowY = winY,
            windowSizePx = windowSize,
            centerX = cx,
            centerY = cy,
            itemOffsets = offsets
        )
    }
}

/**
 * Fully transparent round (radial) overlay menu shown when long-pressing floating Yuna.
 * No rectangular card background — only soft circular buttons arranged around a center dismiss button.
 */
class FloatingRadialMenuView(
    context: Context,
    actions: List<RadialMenuAction>,
    layout: RadialLayoutResult,
    itemSizePx: Int,
    closeIconRes: Int,
    closeContentDescription: String,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    init {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        setOnClickListener { onDismiss() }

        val centerSize = dp(48f)
        val centerBtn = ImageView(context).apply {
            setImageResource(closeIconRes)
            setColorFilter(Color.WHITE)
            contentDescription = closeContentDescription
            val pad = dp(12f)
            setPadding(pad, pad, pad, pad)
            background = buildCircleRipple(Color.argb(232, 62, 48, 86), Color.argb(140, 214, 198, 255))
            setOnClickListener { onDismiss() }
        }
        addView(
            centerBtn,
            LayoutParams(centerSize, centerSize).apply {
                leftMargin = layout.centerX - centerSize / 2
                topMargin = layout.centerY - centerSize / 2
            }
        )

        actions.forEachIndexed { index, action ->
            val (ox, oy) = layout.itemOffsets.getOrNull(index) ?: return@forEachIndexed
            val pill = buildActionButton(action, itemSizePx)
            addView(
                pill,
                LayoutParams(itemSizePx, itemSizePx).apply {
                    leftMargin = ox
                    topMargin = oy
                }
            )
        }
    }

    private fun buildActionButton(action: RadialMenuAction, sizePx: Int): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = action.label
            background = buildCircleRipple(action.accentColor, Color.argb(175, 255, 255, 255))
            val iconSize = (sizePx * 0.34f).roundToInt().coerceAtLeast(dp(16f))
            val icon = ImageView(context).apply {
                setImageResource(action.iconRes)
                setColorFilter(Color.WHITE)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(icon, LinearLayout.LayoutParams(iconSize, iconSize))

            val label = TextView(context).apply {
                text = action.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setLineSpacing(0f, 0.92f)
                setPadding(dp(4f), dp(1f), dp(4f), 0)
                gravity = Gravity.CENTER
            }
            addView(
                label,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            setOnClickListener {
                onDismiss()
                action.onClick()
            }
        }

    private fun buildCircleRipple(fillColor: Int, strokeColor: Int): RippleDrawable {
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(dp(1.2f), strokeColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(90, 255, 255, 255)),
            oval,
            mask
        )
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}
