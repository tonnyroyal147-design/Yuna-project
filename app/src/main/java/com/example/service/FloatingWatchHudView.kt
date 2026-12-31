package com.example.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.model.WatchConnectionStatus
import com.example.model.WatchWithMeState
import kotlin.math.roundToInt

/**
 * Sleek floating navigation pill for "Watch with me".
 * Auto-collapses after 5 seconds down to the compact "Live" pill,
 * and smoothly re-expands when tapped to reveal pause, mic, restart, and close controls.
 */
@SuppressLint("ViewConstructor")
class FloatingWatchHudView(
    context: Context,
    private val onPauseResume: () -> Unit,
    private val onToggleMute: () -> Unit,
    private val onReconnect: () -> Unit,
    private val onStop: () -> Unit,
    private val onDragDelta: (dx: Float, dy: Float) -> Unit
) : FrameLayout(context) {

    companion object {
        const val AUTO_COLLAPSE_DELAY_MS = 5_000L
        private const val MORPH_DURATION_MS = 280L
    }

    private val capsuleLayout: LinearLayout
    private val liveHeaderGroup: LinearLayout
    private val statusHalo: View
    private val statusDot: View
    private val statusText: TextView
    private val controlsContainer: LinearLayout
    private val dividerView: View
    private val pauseBtn: ImageButton
    private val muteBtn: ImageButton
    private val reconnectBtn: ImageButton
    private val stopBtn: ImageButton

    private val handler = Handler(Looper.getMainLooper())
    private val collapseRunnable = Runnable {
        if (isExpanded && !isDragging) {
            collapseControls(animated = true)
        }
    }

    private var morphAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null
    private var currentIsPaused = false
    private var currentIsMuted = false
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    var isExpanded: Boolean = true
        private set

    init {
        clipChildren = false
        clipToPadding = false
        minimumHeight = dp(48f)

        capsuleLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), 0, dp(4f), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.argb(232, 22, 19, 32))
                setStroke(dp(0.9f).coerceAtLeast(1), Color.argb(88, 255, 255, 255))
            }
            elevation = dp(6f).toFloat()
        }
        addView(
            capsuleLayout,
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(42f), Gravity.CENTER_VERTICAL)
        )

        // Compact "Live" pill header (always visible; tapping toggles expand/collapse)
        liveHeaderGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6f), dp(8f), dp(6f))
            contentDescription = "Live watch bar. Tap to show or hide controls."
        }

        val dotContainer = FrameLayout(context)
        statusHalo = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(64, 52, 211, 153))
            }
        }
        statusDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(255, 52, 211, 153))
            }
        }
        dotContainer.addView(statusHalo, LayoutParams(dp(14f), dp(14f), Gravity.CENTER))
        dotContainer.addView(statusDot, LayoutParams(dp(7f), dp(7f), Gravity.CENTER))
        liveHeaderGroup.addView(
            dotContainer,
            LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(6f) }
        )

        statusText = TextView(context).apply {
            text = "Live"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.02f
            setTextColor(Color.argb(245, 246, 244, 252))
            maxLines = 1
        }
        liveHeaderGroup.addView(
            statusText,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        capsuleLayout.addView(
            liveHeaderGroup,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Collapsible navigation controls container
        controlsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = true
            clipToPadding = true
        }

        dividerView = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(1f).toFloat()
                setColor(Color.argb(46, 255, 255, 255))
            }
        }
        controlsContainer.addView(
            dividerView,
            LinearLayout.LayoutParams(dp(1f), dp(16f)).apply {
                marginStart = dp(2f)
                marginEnd = dp(4f)
            }
        )

        val btnWidth = dp(40f)
        val btnHeight = dp(42f)

        pauseBtn = createActionButton(
            iconRes = R.drawable.ic_hud_pause,
            tintColor = Color.argb(240, 244, 242, 252),
            fillColor = Color.argb(26, 255, 255, 255),
            strokeColor = Color.argb(30, 255, 255, 255),
            contentDesc = "Pause or resume screen watching"
        ) {
            scheduleAutoCollapse()
            onPauseResume()
        }
        controlsContainer.addView(pauseBtn, LinearLayout.LayoutParams(btnWidth, btnHeight))

        muteBtn = createActionButton(
            iconRes = R.drawable.ic_hud_mic,
            tintColor = Color.argb(240, 244, 242, 252),
            fillColor = Color.argb(26, 255, 255, 255),
            strokeColor = Color.argb(30, 255, 255, 255),
            contentDesc = "Mute or unmute microphone"
        ) {
            scheduleAutoCollapse()
            onToggleMute()
        }
        controlsContainer.addView(muteBtn, LinearLayout.LayoutParams(btnWidth, btnHeight))

        reconnectBtn = createActionButton(
            iconRes = R.drawable.ic_hud_refresh,
            tintColor = Color.argb(225, 214, 206, 245),
            fillColor = Color.argb(26, 255, 255, 255),
            strokeColor = Color.argb(30, 255, 255, 255),
            contentDesc = "Reconnect watch session"
        ) {
            scheduleAutoCollapse()
            onReconnect()
        }
        controlsContainer.addView(reconnectBtn, LinearLayout.LayoutParams(btnWidth, btnHeight))

        stopBtn = createActionButton(
            iconRes = R.drawable.ic_hud_close,
            tintColor = Color.argb(255, 255, 134, 150),
            fillColor = Color.argb(42, 244, 84, 110),
            strokeColor = Color.argb(56, 244, 84, 110),
            contentDesc = "Stop watch session"
        ) {
            cancelAutoCollapse()
            onStop()
        }
        controlsContainer.addView(stopBtn, LinearLayout.LayoutParams(btnWidth, btnHeight))

        capsuleLayout.addView(
            controlsContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )

        setupTouchAndDrag()
        scheduleAutoCollapse()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startPulseAnimation()
        if (isExpanded) {
            scheduleAutoCollapse()
        }
    }

    override fun onDetachedFromWindow() {
        cancelAutoCollapse()
        morphAnimator?.cancel()
        morphAnimator = null
        pulseAnimator?.cancel()
        pulseAnimator = null
        super.onDetachedFromWindow()
    }

    fun updateState(state: WatchWithMeState) {
        currentIsPaused = state.isPaused
        currentIsMuted = state.isMuted

        val dotColor = when {
            state.isPaused -> Color.argb(255, 250, 190, 68)
            state.status == WatchConnectionStatus.CONNECTED ->
                if (state.isOnlineMode) Color.argb(255, 52, 211, 153) else Color.argb(255, 96, 192, 248)
            state.status == WatchConnectionStatus.CONNECTING || state.status == WatchConnectionStatus.RECONNECTING ->
                Color.argb(255, 184, 152, 255)
            else -> Color.argb(255, 158, 158, 172)
        }
        (statusDot.background as? GradientDrawable)?.setColor(dotColor)
        (statusHalo.background as? GradientDrawable)?.setColor(
            Color.argb(64, Color.red(dotColor), Color.green(dotColor), Color.blue(dotColor))
        )

        statusText.text = when {
            state.isPaused -> "Paused"
            state.isMuted -> "Muted"
            state.isOnlineMode -> "Live"
            else -> "Offline"
        }

        pauseBtn.setImageResource(
            if (state.isPaused) R.drawable.ic_hud_play else R.drawable.ic_hud_pause
        )
        pauseBtn.setColorFilter(
            if (state.isPaused) Color.argb(255, 255, 212, 118) else Color.argb(240, 244, 242, 252)
        )
        pauseBtn.background = pillCircleBackground(
            fillColor = if (state.isPaused) Color.argb(42, 250, 190, 68) else Color.argb(26, 255, 255, 255),
            strokeColor = if (state.isPaused) Color.argb(64, 250, 190, 68) else Color.argb(30, 255, 255, 255)
        )

        muteBtn.setImageResource(
            if (state.isMuted) R.drawable.ic_hud_mic_off else R.drawable.ic_hud_mic
        )
        muteBtn.setColorFilter(
            if (state.isMuted) Color.argb(255, 255, 134, 150) else Color.argb(240, 244, 242, 252)
        )
        muteBtn.background = pillCircleBackground(
            fillColor = if (state.isMuted) Color.argb(42, 244, 84, 110) else Color.argb(26, 255, 255, 255),
            strokeColor = if (state.isMuted) Color.argb(64, 244, 84, 110) else Color.argb(30, 255, 255, 255)
        )
    }

    fun expandControls(animated: Boolean = true) {
        morphAnimator?.cancel()
        isExpanded = true

        // Update trailing padding for expanded pill symmetry
        capsuleLayout.setPadding(dp(12f), 0, dp(4f), 0)

        controlsContainer.visibility = View.VISIBLE
        val targetWidth = measureControlsWidth()

        if (!animated) {
            controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                width = LinearLayout.LayoutParams.WRAP_CONTENT
            }
            controlsContainer.alpha = 1f
            controlsContainer.scaleX = 1f
            controlsContainer.scaleY = 1f
            scheduleAutoCollapse()
            return
        }

        val startWidth = controlsContainer.layoutParams.width.let {
            if (it >= 0) it else 0
        }
        morphAnimator = ValueAnimator.ofInt(startWidth, targetWidth).apply {
            duration = MORPH_DURATION_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                val value = anim.animatedValue as Int
                val fraction = anim.animatedFraction
                controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                    width = value
                }
                controlsContainer.alpha = fraction.coerceIn(0f, 1f)
                val scale = 0.9f + 0.1f * fraction
                controlsContainer.scaleX = scale
                controlsContainer.scaleY = scale
                controlsContainer.requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (isExpanded) {
                        controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                            width = LinearLayout.LayoutParams.WRAP_CONTENT
                        }
                        controlsContainer.alpha = 1f
                        controlsContainer.scaleX = 1f
                        controlsContainer.scaleY = 1f
                    }
                }
            })
            start()
        }
        scheduleAutoCollapse()
    }

    fun collapseControls(animated: Boolean = true) {
        morphAnimator?.cancel()
        cancelAutoCollapse()
        isExpanded = false

        if (!animated) {
            controlsContainer.visibility = View.GONE
            controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                width = 0
            }
            controlsContainer.alpha = 0f
            capsuleLayout.setPadding(dp(12f), 0, dp(4f), 0)
            return
        }

        val startWidth = controlsContainer.width.takeIf { it > 0 } ?: measureControlsWidth()
        morphAnimator = ValueAnimator.ofInt(startWidth, 0).apply {
            duration = MORPH_DURATION_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                val value = anim.animatedValue as Int
                val remain = (1f - anim.animatedFraction).coerceIn(0f, 1f)
                controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                    width = value
                }
                controlsContainer.alpha = remain
                val scale = 0.9f + 0.1f * remain
                controlsContainer.scaleX = scale
                controlsContainer.scaleY = scale
                controlsContainer.requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!isExpanded) {
                        controlsContainer.visibility = View.GONE
                        controlsContainer.layoutParams = controlsContainer.layoutParams.apply {
                            width = LinearLayout.LayoutParams.WRAP_CONTENT
                        }
                        controlsContainer.alpha = 1f
                        controlsContainer.scaleX = 1f
                        controlsContainer.scaleY = 1f
                        capsuleLayout.setPadding(dp(12f), 0, dp(4f), 0)
                    }
                }
            })
            start()
        }
    }

    fun scheduleAutoCollapse() {
        cancelAutoCollapse()
        handler.postDelayed(collapseRunnable, AUTO_COLLAPSE_DELAY_MS)
    }

    private fun cancelAutoCollapse() {
        handler.removeCallbacks(collapseRunnable)
    }

    private fun measureControlsWidth(): Int {
        val prevWidth = controlsContainer.layoutParams.width
        controlsContainer.layoutParams.width = LinearLayout.LayoutParams.WRAP_CONTENT
        controlsContainer.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(dp(42f), MeasureSpec.EXACTLY)
        )
        val measured = controlsContainer.measuredWidth
        controlsContainer.layoutParams.width = prevWidth
        return measured.coerceAtLeast(dp(160f))
    }

    private fun startPulseAnimation() {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0.28f, 0.92f).apply {
            duration = 950L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                if (currentIsPaused) {
                    statusHalo.alpha = 0f
                    statusDot.alpha = 0.85f
                } else {
                    statusHalo.alpha = v * 0.65f
                    statusDot.alpha = 0.72f + v * 0.28f
                }
            }
            start()
        }
    }

    private fun createActionButton(
        iconRes: Int,
        tintColor: Int,
        fillColor: Int,
        strokeColor: Int,
        contentDesc: String,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setColorFilter(tintColor)
            contentDescription = contentDesc
            background = pillCircleBackground(fillColor, strokeColor)
            setPadding(dp(12f), dp(13f), dp(12f), dp(13f))
            setOnClickListener { onClick() }
        }
    }

    private fun pillCircleBackground(fillColor: Int, strokeColor: Int): InsetDrawable {
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(dp(0.8f).coerceAtLeast(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val ripple = RippleDrawable(ColorStateList.valueOf(Color.argb(90, 255, 255, 255)), oval, mask)
        return InsetDrawable(ripple, dp(4f), dp(5f), dp(4f), dp(5f))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchAndDrag() {
        val touchSlopSq = (dp(6f) * dp(6f)).toFloat()
        val touchListener = OnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    isDragging = false
                    cancelAutoCollapse()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (isDragging || dx * dx + dy * dy > touchSlopSq) {
                        isDragging = true
                        onDragDelta(dx, dy)
                        downX = event.rawX
                        downY = event.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val wasDragging = isDragging
                    isDragging = false
                    if (!wasDragging) {
                        v.performClick()
                        if (isExpanded) {
                            collapseControls(animated = true)
                        } else {
                            expandControls(animated = true)
                        }
                    } else if (isExpanded) {
                        scheduleAutoCollapse()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    if (isExpanded) {
                        scheduleAutoCollapse()
                    }
                    true
                }
                else -> false
            }
        }
        setOnTouchListener(touchListener)
        liveHeaderGroup.setOnTouchListener(touchListener)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}
