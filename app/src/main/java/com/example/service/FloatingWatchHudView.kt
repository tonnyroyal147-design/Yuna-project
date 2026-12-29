package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.model.WatchConnectionStatus
import com.example.model.WatchWithMeState
import kotlin.math.roundToInt

/**
 * Stage 5: Floating HUD visible indicator for "Watch with me".
 * Contains:
 * - Live indicator dot + status text
 * - Pause / Resume button
 * - Mute / Unmute mic button
 * - Reconnect button
 * - Stop button
 */
@SuppressLint("ViewConstructor")
class FloatingWatchHudView(
    context: Context,
    private val onPauseResume: () -> Unit,
    private val onToggleMute: () -> Unit,
    private val onReconnect: () -> Unit,
    private val onStop: () -> Unit,
    private val onDragDelta: (dx: Float, dy: Float) -> Unit
) : LinearLayout(context) {

    private val statusDot: View
    private val statusText: TextView
    private val pauseBtn: ImageButton
    private val muteBtn: ImageButton
    private val reconnectBtn: ImageButton
    private val stopBtn: ImageButton

    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), dp(6f), dp(8f), dp(6f))

        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24f).toFloat()
            setColor(Color.argb(242, 28, 22, 44))
            setStroke(dp(1.2f), Color.argb(190, 168, 140, 240))
        }

        // 1. Live status dot
        statusDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(255, 80, 220, 160)) // Glowing mint
            }
        }
        val dotSize = dp(9f)
        addView(statusDot, LayoutParams(dotSize, dotSize).apply {
            marginEnd = dp(6f)
        })

        // 2. Status text
        statusText = TextView(context).apply {
            text = "Watch with me"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.argb(245, 240, 230, 255))
        }
        addView(statusText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(10f)
        })

        // 3. Pause / Resume button
        val btnSize = dp(48f)
        pauseBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_media_pause)
            setColorFilter(Color.WHITE)
            contentDescription = "Pause or resume screen watching"
            background = circleRipple(Color.argb(80, 255, 255, 255))
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener { onPauseResume() }
        }
        addView(pauseBtn, LayoutParams(btnSize, btnSize).apply {
            marginEnd = dp(2f)
        })

        // 4. Mute / Unmute mic button
        muteBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.WHITE)
            contentDescription = "Mute or unmute microphone"
            background = circleRipple(Color.argb(80, 255, 255, 255))
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener { onToggleMute() }
        }
        addView(muteBtn, LayoutParams(btnSize, btnSize).apply {
            marginEnd = dp(2f)
        })

        // 5. Reconnect button
        reconnectBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_popup_sync)
            setColorFilter(Color.argb(230, 210, 195, 255))
            contentDescription = "Reconnect watch session"
            background = circleRipple(Color.argb(80, 255, 255, 255))
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener { onReconnect() }
        }
        addView(reconnectBtn, LayoutParams(btnSize, btnSize).apply {
            marginEnd = dp(2f)
        })

        // 6. Stop button
        stopBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.argb(255, 255, 120, 140))
            contentDescription = "Stop watch session"
            background = circleRipple(Color.argb(90, 230, 80, 100))
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener { onStop() }
        }
        addView(stopBtn, LayoutParams(btnSize, btnSize))

        setupDragGestures()
    }

    fun updateState(state: WatchWithMeState) {
        val dotColor = when (state.status) {
            WatchConnectionStatus.CONNECTED -> if (state.isOnlineMode) Color.argb(255, 80, 220, 160) else Color.argb(255, 90, 190, 240)
            WatchConnectionStatus.PAUSED -> Color.argb(255, 250, 190, 60)
            WatchConnectionStatus.CONNECTING, WatchConnectionStatus.RECONNECTING -> Color.argb(255, 180, 140, 255)
            WatchConnectionStatus.DISCONNECTED -> Color.argb(255, 160, 160, 170)
        }
        (statusDot.background as? GradientDrawable)?.setColor(dotColor)

        statusText.text = when {
            state.isPaused -> "Paused"
            state.isMuted -> "Muted"
            state.isOnlineMode -> "Live"
            else -> "Offline OCR"
        }

        pauseBtn.setImageResource(
            if (state.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
        muteBtn.setColorFilter(
            if (state.isMuted) Color.argb(255, 255, 120, 130) else Color.WHITE
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragGestures() {
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (dx * dx + dy * dy > 24f) {
                        isDragging = true
                        onDragDelta(dx, dy)
                        downX = event.rawX
                        downY = event.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun circleRipple(color: Int): RippleDrawable {
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return RippleDrawable(android.content.res.ColorStateList.valueOf(Color.argb(120, 255, 255, 255)), oval, mask)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}
