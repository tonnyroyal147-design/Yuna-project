package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.model.HandsModeUiState
import com.example.model.HandsTaskStatus
import kotlin.math.roundToInt

/**
 * Floating Hands mode status bubble rendered over allowed apps.
 * Displays the current step (X / 20), action summary, a large STOP button,
 * and Confirm/Cancel controls when paused for a risky action or user question.
 */
@SuppressLint("ViewConstructor")
class HandsModeBubbleView(
    context: Context,
    private val onStop: () -> Unit,
    private val onConfirm: () -> Unit,
    private val onCancelConfirm: () -> Unit,
    private val onDragDelta: (dx: Float, dy: Float) -> Unit
) : LinearLayout(context) {

    private val titleView: TextView
    private val stepView: TextView
    private val confirmRow: LinearLayout
    private val confirmBtn: Button
    private val cancelConfirmBtn: Button
    private val stopBtn: Button

    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    init {
        orientation = VERTICAL
        setPadding(dp(14f), dp(10f), dp(14f), dp(12f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22f).toFloat()
            setColor(Color.argb(242, 26, 17, 46))
            setStroke(dp(1.5f), Color.argb(215, 196, 155, 255))
        }
        elevation = dp(10f).toFloat()

        titleView = TextView(context).apply {
            text = "Hands mode · Step 0 / 20"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.argb(255, 214, 184, 255))
        }
        addView(titleView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        stepView = TextView(context).apply {
            text = "Ready"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.argb(245, 252, 248, 255))
            maxLines = 3
        }
        addView(stepView, LayoutParams(dp(236f), LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4f)
            bottomMargin = dp(8f)
        })

        confirmRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            visibility = View.GONE
        }
        confirmBtn = Button(context).apply {
            text = "Allow"
            isAllCaps = false
            setTextColor(Color.WHITE)
            minimumHeight = dp(48f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.argb(255, 122, 82, 224))
            }
            setOnClickListener { onConfirm() }
        }
        cancelConfirmBtn = Button(context).apply {
            text = "Cancel"
            isAllCaps = false
            setTextColor(Color.argb(240, 238, 228, 255))
            minimumHeight = dp(48f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.argb(200, 62, 48, 92))
            }
            setOnClickListener { onCancelConfirm() }
        }
        confirmRow.addView(confirmBtn, LayoutParams(0, dp(48f), 1f).apply { marginEnd = dp(6f) })
        confirmRow.addView(cancelConfirmBtn, LayoutParams(0, dp(48f), 1f))
        addView(confirmRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8f)
        })

        // Large, unmistakable STOP button
        stopBtn = Button(context).apply {
            text = "STOP"
            isAllCaps = true
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            contentDescription = "Stop Hands mode immediately"
            minimumHeight = dp(52f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.argb(255, 220, 44, 72))
            }
            setOnClickListener { onStop() }
        }
        addView(stopBtn, LayoutParams(LayoutParams.MATCH_PARENT, dp(52f)))
    }

    fun render(state: HandsModeUiState) {
        val label = when (state.status) {
            HandsTaskStatus.AWAITING_CONFIRMATION -> "Confirm · Step ${state.stepNumber}/${state.maxSteps}"
            HandsTaskStatus.ASKING_USER -> "Paused · Step ${state.stepNumber}/${state.maxSteps}"
            HandsTaskStatus.COMPLETED -> "Done · ${state.stepNumber}/${state.maxSteps}"
            HandsTaskStatus.STOPPED -> "Stopped"
            HandsTaskStatus.ERROR -> "Stopped (issue)"
            else -> "Hands mode · Step ${state.stepNumber}/${state.maxSteps}"
        }
        titleView.text = label
        stepView.text = state.pendingConfirmation?.reason
            ?: state.currentStepText.ifBlank { state.lastMessage.ifBlank { "Working…" } }
        confirmRow.visibility = if (state.status == HandsTaskStatus.AWAITING_CONFIRMATION) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastRawX = event.rawX
                lastRawY = event.rawY
                dragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    onDragDelta(dx, dy)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}

class HandsModeOverlayController(private val context: Context) {
    private var windowManager: WindowManager? = null
    private var bubbleView: HandsModeBubbleView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun showOrUpdate(state: HandsModeUiState) {
        // The accessibility helper may draw on screen even where overlays are switched off
        val helper = YunaHandsAccessibilityService.instance
        val owner: Context = helper ?: context
        if (helper == null && !Settings.canDrawOverlays(context)) return
        if (bubbleView == null) windowManager = owner.getSystemService(WindowManager::class.java)
        val windowManager = windowManager ?: return
        if (bubbleView == null) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (helper != null) {
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = (context.resources.displayMetrics.density * 88f).roundToInt()
            }
            val view = HandsModeBubbleView(
                context = owner,
                onStop = { HandsModeStateHolder.requestStop() },
                onConfirm = { HandsModeStateHolder.requestConfirm() },
                onCancelConfirm = { HandsModeStateHolder.requestCancelConfirmation() },
                onDragDelta = { dx, dy ->
                    params.x += dx.roundToInt()
                    params.y = (params.y + dy.roundToInt()).coerceAtLeast(24)
                    runCatching { windowManager.updateViewLayout(bubbleView, params) }
                }
            )
            val added = runCatching {
                windowManager.addView(view, params)
                true
            }.getOrDefault(false)
            if (!added) return
            bubbleView = view
            layoutParams = params
        }
        bubbleView?.render(state)
    }

    fun hide() {
        val view = bubbleView ?: return
        runCatching { windowManager?.removeView(view) }
        bubbleView = null
        layoutParams = null
    }
}
