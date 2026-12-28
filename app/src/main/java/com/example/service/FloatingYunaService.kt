package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.detectYunaTouchZone
import com.example.widget.YunaWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground service hosting a true, fully transparent floating Yuna overlay via WindowManager.
 * - Uses PixelFormat.TRANSLUCENT with NO card, box, glow, shadow, or stars.
 * - Window is sized ONLY as big as Yuna so touches around her reach the app underneath.
 * - Walks/sits along screen edges by updating WindowManager.LayoutParams.
 * - Supports drag (dangling pose + bounce), per-zone tap reactions with a small floating chat bubble,
 *   long-press quick action menu, Hide/Close notification actions, size/opacity sliders,
 *   and restores normalized position after rotation.
 */
class FloatingYunaService : Service() {

    companion object {
        const val CHANNEL_ID = "yuna_floating_overlay"
        const val NOTIFICATION_ID = 4088
        const val ACTION_START = "com.example.floating.START"
        const val ACTION_TOGGLE_HIDE = "com.example.floating.TOGGLE_HIDE"
        const val ACTION_CLOSE = "com.example.floating.CLOSE"
        const val ACTION_REFRESH_STYLE = "com.example.floating.REFRESH_STYLE"
        const val ACTION_SET_TEMP_HIDDEN = "com.example.floating.SET_TEMP_HIDDEN"
        const val EXTRA_TEMP_HIDDEN = "extra_temp_hidden"
        const val ACTION_SET_LOOKING = "com.example.floating.SET_LOOKING"
        const val EXTRA_LOOKING = "extra_looking"
        const val EXTRA_REQUEST_READ_SCREEN = "com.example.extra.REQUEST_READ_SCREEN"

        private const val BASE_HEIGHT_DP = 148f
        private const val WALK_TICK_MS = 34L
        private const val BUBBLE_TIMEOUT_MS = 4500L

        fun start(context: Context) {
            val intent = Intent(context, FloatingYunaService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingYunaService::class.java))
        }

        fun refreshStyle(context: Context) {
            if (!FloatingYunaStateHolder.state.value.isRunning) return
            val intent = Intent(context, FloatingYunaService::class.java).setAction(ACTION_REFRESH_STYLE)
            runCatching { context.startService(intent) }
        }

        fun setTempHiddenForCapture(context: Context, hidden: Boolean) {
            FloatingYunaStateHolder.update { it.copy(tempHiddenForCapture = hidden) }
            if (!FloatingYunaStateHolder.state.value.isRunning) return
            val intent = Intent(context, FloatingYunaService::class.java).apply {
                action = ACTION_SET_TEMP_HIDDEN
                putExtra(EXTRA_TEMP_HIDDEN, hidden)
            }
            runCatching { context.startService(intent) }
        }

        fun setLookingAtScreen(context: Context, looking: Boolean) {
            FloatingYunaStateHolder.update { it.copy(isLookingAtScreen = looking) }
            if (!FloatingYunaStateHolder.state.value.isRunning) return
            val intent = Intent(context, FloatingYunaService::class.java).apply {
                action = ACTION_SET_LOOKING
                putExtra(EXTRA_LOOKING, looking)
            }
            runCatching { context.startService(intent) }
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefsRepo: YunaPreferencesRepository
    private lateinit var aiKeyStore: AiKeyStore
    private val aiClient = AiProviderClient()
    private val aiRepo = YunaAiRepository()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var avatarView: FloatingYunaView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var keyboardButtonView: FloatingKeyboardButtonView? = null
    private var keyboardButtonParams: WindowManager.LayoutParams? = null
    private var chatBarView: FloatingChatInputBar? = null
    private var bubbleView: TextView? = null
    private var menuView: FloatingRadialMenuView? = null

    private var isHidden = false
    private var isTempHidden = false
    private var isDragging = false
    private var isReacting = false
    private var currentScreenW = 1080
    private var currentScreenH = 2200
    private val pathPlanner = FloatingPathPlanner()
    private var lastMotionState: FloatingMotionState = FloatingMotionState.SIT

    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val longPressTimeout by lazy { ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(450L) }

    private val motionBehaviorRunnable = object : Runnable {
        override fun run() {
            val snap = FloatingYunaStateHolder.state.value
            val av = avatarView
            val lp = avatarParams
            if (av == null || lp == null || isHidden || isTempHidden || isDragging || isReacting || snap.isSleeping || !snap.autoWalkEnabled) {
                handler.postDelayed(this, 600L)
                return
            }
            updateScreenBounds()
            pathPlanner.updateBounds(currentScreenW, currentScreenH, lp.width, lp.height)
            val prevState = lastMotionState
            val activeLedges = if (snap.climbObjectsEnabled && !snap.calmModeEnabled) {
                ScreenLedgeHolder.ledges.value
            } else {
                emptyList()
            }
            val stepSnap = pathPlanner.step(
                currentX = lp.x,
                currentY = lp.y,
                calmMode = snap.calmModeEnabled,
                nowMs = System.currentTimeMillis(),
                ledges = activeLedges
            )
            lastMotionState = stepSnap.state
            lp.x = stepSnap.x
            lp.y = stepSnap.y
            av.motionState = stepSnap.state
            av.facingRight = stepSnap.facingRight
            av.tiltDeg = stepSnap.tiltDeg
            av.walkFrame = stepSnap.walkFrame
            av.pose = poseForMotionState(stepSnap.state)
            av.expression = when (stepSnap.state) {
                FloatingMotionState.FALL, FloatingMotionState.HANG -> YunaExpression.SURPRISED
                FloatingMotionState.JUMP, FloatingMotionState.PEEK -> YunaExpression.HAPPY
                else -> YunaExpression.IDLE
            }
            safeUpdateLayout(av, lp)
            syncKeyboardButtonPosition()

            val maxX = (currentScreenW - lp.width).coerceAtLeast(0)
            val maxY = (currentScreenH - lp.height).coerceAtLeast(0)
            val isInsideScreen = lp.x in 0..maxX && lp.y in 0..maxY
            if (prevState != stepSnap.state && stepSnap.state == FloatingMotionState.SIT && isInsideScreen) {
                saveCurrentNormalizedPosition()
            }

            val nextDelay = when (stepSnap.state) {
                FloatingMotionState.SIT, FloatingMotionState.PEEK -> 180L
                FloatingMotionState.HANG -> 55L
                else -> WALK_TICK_MS
            }
            handler.postDelayed(this, nextDelay)
        }
    }

    private fun poseForMotionState(motion: FloatingMotionState): YunaCompanionPose = when (motion) {
        FloatingMotionState.WALK, FloatingMotionState.CLIMB -> YunaCompanionPose.WALKING
        FloatingMotionState.HANG, FloatingMotionState.FALL -> YunaCompanionPose.DANGLING
        FloatingMotionState.JUMP -> YunaCompanionPose.CHEERING
        FloatingMotionState.PEEK -> YunaCompanionPose.WAVING
        FloatingMotionState.SIT -> YunaCompanionPose.SITTING
    }

    private val hideBubbleRunnable = Runnable { removeBubbleView() }

    private val resetReactionRunnable = Runnable {
        isReacting = false
        val av = avatarView ?: return@Runnable
        if (!isDragging) {
            val sleeping = FloatingYunaStateHolder.state.value.isSleeping
            av.expression = if (sleeping) YunaExpression.SLEEPY else YunaExpression.IDLE
            av.pose = if (sleeping) YunaCompanionPose.SLEEPING else poseForMotionState(lastMotionState)
            av.tiltDeg = 0f
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefsRepo = YunaPreferencesRepository(applicationContext)
        aiKeyStore = AiKeyStore(applicationContext)
        ensureNotificationChannel()
        updateScreenBounds()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> {
                FloatingYunaStateHolder.update { it.copy(isRunning = false, isHidden = false) }
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_HIDE -> {
                isHidden = !isHidden
                FloatingYunaStateHolder.update { it.copy(isHidden = isHidden) }
                if (isHidden) {
                    removeBubbleView()
                    removeMenuView()
                    removeChatBarView()
                    avatarView?.visibility = View.GONE
                    keyboardButtonView?.visibility = View.GONE
                } else {
                    avatarView?.visibility = View.VISIBLE
                    keyboardButtonView?.visibility = View.VISIBLE
                    syncKeyboardButtonPosition()
                }
                updateNotification()
                return START_STICKY
            }
            ACTION_REFRESH_STYLE -> {
                applyOverlayStyleFromState()
                return START_STICKY
            }
            ACTION_SET_TEMP_HIDDEN -> {
                isTempHidden = intent.getBooleanExtra(EXTRA_TEMP_HIDDEN, false)
                if (isTempHidden) {
                    removeBubbleView()
                    removeMenuView()
                    removeChatBarView()
                    avatarView?.visibility = View.GONE
                    keyboardButtonView?.visibility = View.GONE
                } else if (!isHidden) {
                    avatarView?.visibility = View.VISIBLE
                    keyboardButtonView?.visibility = View.VISIBLE
                    syncKeyboardButtonPosition()
                }
                return START_STICKY
            }
            ACTION_SET_LOOKING -> {
                val looking = intent.getBooleanExtra(EXTRA_LOOKING, false)
                if (looking && !isHidden && !isTempHidden) {
                    showSpeechBubble(getString(R.string.screen_looking_status), autoDismiss = false)
                } else if (!looking) {
                    removeBubbleView()
                }
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            FloatingYunaStateHolder.update { it.copy(isRunning = false) }
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat(buildNotification())
        FloatingYunaStateHolder.update { it.copy(isRunning = true, isHidden = isHidden) }
        if (avatarView == null) {
            attachAvatarOverlay()
            handler.removeCallbacks(motionBehaviorRunnable)
            handler.postDelayed(motionBehaviorRunnable, 1800L)
        } else {
            applyOverlayStyleFromState()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        removeBubbleView()
        removeMenuView()
        removeChatBarView()
        val av = avatarView ?: return
        val lp = avatarParams ?: return
        updateScreenBounds()
        val snap = FloatingYunaStateHolder.state.value
        val (nx, ny) = FloatingYunaStateHolder.clampPositionForScreen(
            xFraction = snap.posXFraction,
            yFraction = snap.posYFraction,
            screenW = currentScreenW,
            screenH = currentScreenH,
            windowW = lp.width,
            windowH = lp.height
        )
        lp.x = nx
        lp.y = ny
        safeUpdateLayout(av, lp)
        syncKeyboardButtonPosition()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachAvatarOverlay() {
        val snap = FloatingYunaStateHolder.state.value
        val (widthPx, heightPx) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = snap.sizeScale,
            chibiMode = snap.chibiModeEnabled,
            density = resources.displayMetrics.density
        )

        val (startX, startY) = FloatingYunaStateHolder.clampPositionForScreen(
            xFraction = snap.posXFraction,
            yFraction = snap.posYFraction,
            screenW = currentScreenW,
            screenH = currentScreenH,
            windowW = widthPx,
            windowH = heightPx
        )

        val view = FloatingYunaView(this).apply {
            outfit = snap.outfit
            spriteOpacity = snap.opacity
            chibiMode = snap.chibiModeEnabled
            pose = if (snap.isSleeping) YunaCompanionPose.SLEEPING else YunaCompanionPose.SITTING
            expression = if (snap.isSleeping) YunaExpression.SLEEPY else YunaExpression.IDLE
            visibility = if (isHidden) View.GONE else View.VISIBLE
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var moved = false
        var longPressed = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                showActionMenu()
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startWinX = params.x
                    startWinY = params.y
                    moved = false
                    longPressed = false
                    handler.postDelayed(longPressRunnable, longPressTimeout)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                        handler.removeCallbacks(longPressRunnable)
                        removeBubbleView()
                        removeMenuView()
                        removeChatBarView()
                        isDragging = true
                        isReacting = false
                        view.motionState = FloatingMotionState.FALL
                        view.pose = YunaCompanionPose.DANGLING
                        view.expression = YunaExpression.SURPRISED
                        view.facingRight = false
                    }
                    if (moved) {
                        updateScreenBounds()
                        val maxX = (currentScreenW - params.width).coerceAtLeast(0)
                        val maxY = (currentScreenH - params.height).coerceAtLeast(0)
                        params.x = (startWinX + dx).roundToInt().coerceIn(0, maxX)
                        params.y = (startWinY + dy).roundToInt().coerceIn(0, maxY)
                        view.tiltDeg = (-dx * 0.08f).coerceIn(-16f, 16f)
                        safeUpdateLayout(v, params)
                        syncKeyboardButtonPosition()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    if (moved) {
                        isDragging = false
                        updateScreenBounds()
                        pathPlanner.updateBounds(currentScreenW, currentScreenH, params.width, params.height)
                        val snapped = pathPlanner.snapAfterDragOrDrop(
                            params.x,
                            params.y,
                            System.currentTimeMillis()
                        )
                        lastMotionState = snapped.state
                        params.x = snapped.x
                        params.y = snapped.y
                        safeUpdateLayout(v, params)
                        syncKeyboardButtonPosition()
                        val sleeping = FloatingYunaStateHolder.state.value.isSleeping
                        view.tiltDeg = snapped.tiltDeg
                        view.motionState = snapped.state
                        view.pose = if (sleeping) YunaCompanionPose.SLEEPING else poseForMotionState(snapped.state)
                        view.expression = when {
                            sleeping -> YunaExpression.SLEEPY
                            snapped.state == FloatingMotionState.FALL || snapped.state == FloatingMotionState.HANG -> YunaExpression.SURPRISED
                            else -> YunaExpression.IDLE
                        }
                        saveCurrentNormalizedPosition()
                        handler.removeCallbacks(motionBehaviorRunnable)
                        handler.postDelayed(motionBehaviorRunnable, WALK_TICK_MS)
                    } else if (!longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        removeMenuView()
                        val zone = detectYunaTouchZone(
                            xFraction = if (v.width > 0) event.x / v.width.toFloat() else 0.5f,
                            yFraction = if (v.height > 0) event.y / v.height.toFloat() else 0.5f
                        )
                        handleAvatarZoneTap(zone)
                    }
                    true
                }
                else -> false
            }
        }

        avatarView = view
        avatarParams = params
        runCatching { windowManager.addView(view, params) }
        attachKeyboardButton()
    }

    private fun handleAvatarZoneTap(zone: com.example.model.YunaTouchZone) {
        val av = avatarView ?: return
        isReacting = true
        val reaction = YunaTouchReactions.forZone(zone)
        FloatingYunaStateHolder.update { it.copy(isSleeping = false) }
        av.expression = reaction.expression
        reaction.pose?.let { av.pose = it }
        av.tiltDeg = if (reaction.wiggle) 7f else 0f
        if (reaction.wiggle) {
            handler.postDelayed({ av.tiltDeg = -6f }, 90L)
            handler.postDelayed({ av.tiltDeg = 4f }, 180L)
            handler.postDelayed({ av.tiltDeg = 0f }, 270L)
        }
        val line = reaction.lines.random()
        showSpeechBubble(line)
        handler.removeCallbacks(resetReactionRunnable)
        handler.postDelayed(resetReactionRunnable, 2000L)
    }

    private fun showSpeechBubble(text: String, autoDismiss: Boolean = true) {
        removeBubbleView()
        val avParams = avatarParams ?: return
        val bubble = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor("#2A223A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxWidth = dp(186f)
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f).toFloat()
                setColor(Color.argb(242, 255, 250, 255))
                setStroke(dp(1f), Color.argb(90, 148, 122, 210))
            }
            setOnClickListener {
                removeBubbleView()
                showChatInputBar()
            }
        }
        bubble.measure(
            View.MeasureSpec.makeMeasureSpec(dp(190f), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val bw = bubble.measuredWidth.coerceAtLeast(dp(80f))
        val bh = bubble.measuredHeight.coerceAtLeast(dp(34f))
        val targetX = (avParams.x + (avParams.width - bw) / 2)
            .coerceIn(dp(6f), (currentScreenW - bw - dp(6f)).coerceAtLeast(dp(6f)))
        val targetY = (avParams.y - bh - dp(4f)).coerceAtLeast(dp(24f))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }
        bubbleView = bubble
        runCatching { windowManager.addView(bubble, lp) }
        handler.removeCallbacks(hideBubbleRunnable)
        if (autoDismiss) {
            handler.postDelayed(hideBubbleRunnable, BUBBLE_TIMEOUT_MS)
        }
    }

    private fun attachKeyboardButton() {
        removeKeyboardButtonView()
        val avParams = avatarParams ?: return
        val btnSize = dp(FloatingOverlayGeometry.KEYBOARD_SIZE_DP)
        val (kx, ky) = FloatingOverlayGeometry.computeKeyboardAnchor(
            avatarX = avParams.x,
            avatarY = avParams.y,
            avatarW = avParams.width,
            avatarH = avParams.height,
            buttonSizePx = btnSize,
            gapPx = dp(4f),
            screenW = currentScreenW,
            screenH = currentScreenH,
            marginPx = dp(6f)
        )
        val button = FloatingKeyboardButtonView(
            context = this,
            contentDesc = getString(R.string.floating_keyboard_cd),
            onClick = { showChatInputBar() }
        ).apply {
            visibility = if (isHidden || isTempHidden) View.GONE else View.VISIBLE
        }
        val lp = WindowManager.LayoutParams(
            btnSize,
            btnSize,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = kx
            y = ky
        }
        keyboardButtonView = button
        keyboardButtonParams = lp
        runCatching { windowManager.addView(button, lp) }
    }

    private fun syncKeyboardButtonPosition() {
        val btn = keyboardButtonView ?: return
        val btnLp = keyboardButtonParams ?: return
        val avLp = avatarParams ?: return
        val (kx, ky) = FloatingOverlayGeometry.computeKeyboardAnchor(
            avatarX = avLp.x,
            avatarY = avLp.y,
            avatarW = avLp.width,
            avatarH = avLp.height,
            buttonSizePx = btnLp.width,
            gapPx = dp(4f),
            screenW = currentScreenW,
            screenH = currentScreenH,
            marginPx = dp(6f)
        )
        if (btnLp.x != kx || btnLp.y != ky) {
            btnLp.x = kx
            btnLp.y = ky
            safeUpdateLayout(btn, btnLp)
        }
    }

    private fun showChatInputBar() {
        removeMenuView()
        removeChatBarView()
        keyboardButtonView?.visibility = View.GONE
        val bar = FloatingChatInputBar(
            context = this,
            hint = getString(R.string.floating_type_hint),
            sendCd = getString(R.string.floating_send_cd),
            closeCd = getString(R.string.floating_close_bar_cd),
            onSend = { msg -> sendInlineFloatingMessage(msg) },
            onClose = { removeChatBarView() }
        )
        val barWidth = (currentScreenW - dp(24f)).coerceAtLeast(dp(220f))
        val lp = WindowManager.LayoutParams(
            barWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(18f)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }
        chatBarView = bar
        runCatching { windowManager.addView(bar, lp) }
        bar.input.requestFocus()
        handler.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(bar.input, InputMethodManager.SHOW_IMPLICIT)
        }, 120L)
    }

    private fun sendInlineFloatingMessage(text: String) {
        removeChatBarView()
        val av = avatarView
        FloatingYunaStateHolder.update { it.copy(isSleeping = false) }
        av?.expression = YunaExpression.THINKING
        av?.pose = YunaCompanionPose.IDLE
        showSpeechBubble(getString(R.string.floating_chat_thinking), autoDismiss = false)
        serviceScope.launch {
            val reply = withContext(Dispatchers.IO) {
                FloatingQuickReplyRouter.reply(
                    context = applicationContext,
                    message = text,
                    prefsRepo = prefsRepo,
                    aiKeyStore = aiKeyStore,
                    aiClient = aiClient,
                    aiRepo = aiRepo
                )
            }
            if (!isHidden && !isTempHidden) {
                avatarView?.expression = YunaExpression.TALKING
                avatarView?.pose = YunaCompanionPose.WAVING
                showSpeechBubble(reply, autoDismiss = true)
                handler.removeCallbacks(resetReactionRunnable)
                handler.postDelayed(resetReactionRunnable, 3600L)
            }
        }
    }

    private fun showActionMenu() {
        removeMenuView()
        removeBubbleView()
        removeChatBarView()
        val avParams = avatarParams ?: return
        keyboardButtonView?.visibility = View.GONE
        val sleeping = FloatingYunaStateHolder.state.value.isSleeping
        val actions = listOf(
            RadialMenuAction(
                id = "talk",
                label = getString(R.string.radial_talk),
                iconRes = android.R.drawable.ic_btn_speak_now,
                accentColor = Color.argb(238, 126, 87, 194),
                onClick = { openMainApp(openVoice = true) }
            ),
            RadialMenuAction(
                id = "type",
                label = getString(R.string.radial_type),
                iconRes = android.R.drawable.ic_menu_edit,
                accentColor = Color.argb(238, 92, 132, 214),
                onClick = { showChatInputBar() }
            ),
            RadialMenuAction(
                id = "read",
                label = getString(R.string.radial_read),
                iconRes = android.R.drawable.ic_menu_view,
                accentColor = Color.argb(238, 72, 166, 152),
                onClick = { openMainApp(openVoice = false, requestReadScreen = true) }
            ),
            RadialMenuAction(
                id = "sleep",
                label = getString(if (sleeping) R.string.radial_wake else R.string.radial_sleep),
                iconRes = if (sleeping) android.R.drawable.ic_menu_day else android.R.drawable.ic_lock_idle_alarm,
                accentColor = Color.argb(238, 146, 108, 188),
                onClick = {
                    val next = !FloatingYunaStateHolder.state.value.isSleeping
                    FloatingYunaStateHolder.update { it.copy(isSleeping = next) }
                    avatarView?.pose = if (next) YunaCompanionPose.SLEEPING else poseForMotionState(lastMotionState)
                    avatarView?.expression = if (next) YunaExpression.SLEEPY else YunaExpression.IDLE
                    isReacting = false
                }
            ),
            RadialMenuAction(
                id = "hide",
                label = getString(R.string.floating_action_hide),
                iconRes = android.R.drawable.ic_menu_revert,
                accentColor = Color.argb(238, 118, 110, 142),
                onClick = {
                    isHidden = true
                    FloatingYunaStateHolder.update { it.copy(isHidden = true) }
                    avatarView?.visibility = View.GONE
                    keyboardButtonView?.visibility = View.GONE
                    updateNotification()
                }
            ),
            RadialMenuAction(
                id = "close",
                label = getString(R.string.floating_action_close),
                iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                accentColor = Color.argb(238, 198, 86, 112),
                onClick = {
                    FloatingYunaStateHolder.update { it.copy(isRunning = false, isHidden = false) }
                    stopForegroundCompat()
                    stopSelf()
                }
            )
        )
        updateScreenBounds()
        val itemSizePx = dp(58f)
        val radiusPx = dp(82f)
        val layout = RadialMenuGeometry.computeLayout(
            anchorCenterX = avParams.x + avParams.width / 2,
            anchorCenterY = avParams.y + avParams.height / 2,
            screenW = currentScreenW,
            screenH = currentScreenH,
            itemCount = actions.size,
            radiusPx = radiusPx,
            itemSizePx = itemSizePx,
            edgeMarginPx = dp(8f)
        )
        val radial = FloatingRadialMenuView(
            context = this,
            actions = actions,
            layout = layout,
            itemSizePx = itemSizePx,
            closeIconRes = android.R.drawable.ic_menu_close_clear_cancel,
            closeContentDescription = getString(R.string.floating_radial_close_cd),
            onDismiss = { removeMenuView() }
        )
        val lp = WindowManager.LayoutParams(
            layout.windowSizePx,
            layout.windowSizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = layout.windowX
            y = layout.windowY
        }
        menuView = radial
        runCatching { windowManager.addView(radial, lp) }
    }

    private fun applyOverlayStyleFromState() {
        val av = avatarView ?: return
        val lp = avatarParams ?: return
        val snap = FloatingYunaStateHolder.state.value
        val (nextW, nextH) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = snap.sizeScale,
            chibiMode = snap.chibiModeEnabled,
            density = resources.displayMetrics.density
        )
        av.outfit = snap.outfit
        av.spriteOpacity = snap.opacity
        av.chibiMode = snap.chibiModeEnabled
        if (lp.width != nextW || lp.height != nextH) {
            lp.width = nextW
            lp.height = nextH
            updateScreenBounds()
            val (nx, ny) = FloatingYunaStateHolder.clampPositionForScreen(
                xFraction = snap.posXFraction,
                yFraction = snap.posYFraction,
                screenW = currentScreenW,
                screenH = currentScreenH,
                windowW = nextW,
                windowH = nextH
            )
            lp.x = nx
            lp.y = ny
            safeUpdateLayout(av, lp)
            syncKeyboardButtonPosition()
        }
    }

    private fun saveCurrentNormalizedPosition() {
        val lp = avatarParams ?: return
        updateScreenBounds()
        val (fx, fy) = FloatingYunaStateHolder.toNormalizedFraction(
            xPx = lp.x,
            yPx = lp.y,
            screenW = currentScreenW,
            screenH = currentScreenH,
            windowW = lp.width,
            windowH = lp.height
        )
        FloatingYunaStateHolder.update { it.copy(posXFraction = fx, posYFraction = fy) }
        serviceScope.launch(Dispatchers.IO) {
            prefsRepo.saveOverlayPosition(fx, fy)
        }
    }

    private fun openMainApp(openVoice: Boolean, requestReadScreen: Boolean = false) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openVoice) {
                putExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, true)
            }
            if (requestReadScreen) {
                putExtra(EXTRA_REQUEST_READ_SCREEN, true)
            }
        }
        runCatching { startActivity(intent) }
    }

    private fun updateScreenBounds() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            currentScreenW = bounds.width().coerceAtLeast(320)
            currentScreenH = bounds.height().coerceAtLeast(480)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.getRealMetrics(metrics)
            currentScreenW = metrics.widthPixels.coerceAtLeast(320)
            currentScreenH = metrics.heightPixels.coerceAtLeast(480)
        }
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun safeUpdateLayout(view: View, lp: WindowManager.LayoutParams) {
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun removeBubbleView() {
        handler.removeCallbacks(hideBubbleRunnable)
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
    }

    private fun removeMenuView() {
        menuView?.let { runCatching { windowManager.removeView(it) } }
        menuView = null
        if (!isHidden && !isTempHidden && chatBarView == null) {
            keyboardButtonView?.visibility = View.VISIBLE
        }
    }

    private fun removeKeyboardButtonView() {
        keyboardButtonView?.let { runCatching { windowManager.removeView(it) } }
        keyboardButtonView = null
        keyboardButtonParams = null
    }

    private fun removeChatBarView() {
        chatBarView?.let { bar ->
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(bar.input.windowToken, 0)
            runCatching { windowManager.removeView(bar) }
        }
        chatBarView = null
        if (!isHidden && !isTempHidden && menuView == null) {
            keyboardButtonView?.visibility = View.VISIBLE
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val openAppPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )
        val hidePi = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingYunaService::class.java).setAction(ACTION_TOGGLE_HIDE),
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )
        val closePi = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingYunaService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )
        val hideLabel = getString(if (isHidden) R.string.floating_action_show else R.string.floating_action_hide)
        val content = getString(if (isHidden) R.string.floating_notif_hidden_text else R.string.floating_notif_text)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.floating_notif_title))
            .setContentText(content)
            .setContentIntent(openAppPi)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, hideLabel, hidePi)
            .addAction(0, getString(R.string.floating_action_close), closePi)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        removeBubbleView()
        removeMenuView()
        removeChatBarView()
        removeKeyboardButtonView()
        avatarView?.let {
            runCatching { windowManager.removeView(it) }
            it.releaseBitmaps()
        }
        avatarView = null
        avatarParams = null
        FloatingYunaStateHolder.update {
            it.copy(
                isRunning = false,
                isHidden = false,
                tempHiddenForCapture = false,
                isLookingAtScreen = false
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
