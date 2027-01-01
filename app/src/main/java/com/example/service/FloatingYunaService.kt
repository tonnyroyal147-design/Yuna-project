package com.example.service

import android.animation.ValueAnimator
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
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.avatar.AvatarVoiceAndPoseController
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskStateHolder
import com.example.model.ChatToneAnalyzer
import com.example.model.YunaAnimationSet
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.detectYunaTouchZone
import com.example.widget.YunaWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground service hosting a true, fully transparent floating Yuna overlay via WindowManager
 * plus the polished Yuna Ball quick-chat & radial fan control.
 * - Avatar window is sized ONLY as big as Yuna so touches around her reach the app underneath.
 * - Walks/sits/climbs/peeks along screen edges without ever walking over or covering the Yuna Ball.
 * - Yuna Ball shows Yuna's face in a soft neon lavender ring with a mini keyboard badge, snaps to
 *   the nearest left/right edge (persisted), tucks halfway in at 50% opacity after 3s idle, opens
 *   the typing bar with keyboard up on tap (tap outside to close), and fans out Mic/Look/Hide/Close
 *   on long-press.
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
        const val ACTION_SET_BALL_ONLY = "com.example.floating.SET_BALL_ONLY"
        const val EXTRA_BALL_ONLY = "extra_ball_only"
        const val EXTRA_REQUEST_READ_SCREEN = "com.example.extra.REQUEST_READ_SCREEN"
        const val EXTRA_OPEN_CALL_ASSISTANT = "com.example.extra.OPEN_CALL_ASSISTANT"
        const val EXTRA_OPEN_TOOLS = "com.example.extra.OPEN_TOOLS"

        private const val BASE_HEIGHT_DP = 148f
        private const val WALK_TICK_MS = 34L
        private const val BALL_EDGE_MARGIN_DP = 6f
        private const val BALL_VERTICAL_MARGIN_DP = 36f
        private const val BALL_AVOID_PADDING_DP = 6f

        /** True when we may draw over other apps, by either permission. */
        fun hasOverlayAccess(context: Context): Boolean =
            Settings.canDrawOverlays(context) || YunaLedgeAccessibilityService.instance != null

        fun start(context: Context, ballOnly: Boolean = true) {
            if (!hasOverlayAccess(context)) return
            val intent = Intent(context, FloatingYunaService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_BALL_ONLY, ballOnly)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun setBallOnlyMode(context: Context, ballOnly: Boolean) {
            FloatingYunaStateHolder.update { it.copy(isBallOnly = ballOnly) }
            if (!FloatingYunaStateHolder.state.value.isRunning) return
            val intent = Intent(context, FloatingYunaService::class.java).apply {
                action = ACTION_SET_BALL_ONLY
                putExtra(EXTRA_BALL_ONLY, ballOnly)
            }
            runCatching { context.startService(intent) }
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

    private var useAccessibilityOverlay = false

    private var avatarView: FloatingYunaView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var keyboardButtonView: YunaBallView? = null
    private var keyboardButtonParams: WindowManager.LayoutParams? = null
    private var chatOverlayView: FloatingChatOverlayContainer? = null
    private var bubbleView: TextView? = null
    private class ActiveSpeechBubble(
        val view: TextView,
        val params: WindowManager.LayoutParams,
        val dismissRunnable: Runnable
    )
    private val activeBubbles = mutableListOf<ActiveSpeechBubble>()
    private var menuView: FloatingRadialMenuView? = null
    private var watchHudView: FloatingWatchHudView? = null
    private var watchHudParams: WindowManager.LayoutParams? = null

    private var isHidden = false
    private var isTempHidden = false
    private var isBallOnlyMode = false
    private var isDragging = false
    private var isReacting = false

    private var ballOnRightEdge = true
    private var ballPosYFraction = 0.62f
    private var isBallDragging = false
    private var isBallTucked = false
    private var hasMovedBallInSession = false
    private var ballTuckAnimator: ValueAnimator? = null
    private var ballSnapAnimator: ValueAnimator? = null

    private var currentScreenW = 1080
    private var currentScreenH = 2200
    private val pathPlanner = FloatingPathPlanner()
    private var lastMotionState: FloatingMotionState = FloatingMotionState.SIT

    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val longPressTimeout by lazy { ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(450L) }

    private val ballIdleTuckRunnable = Runnable {
        tuckBallIntoEdge()
    }

    private val motionBehaviorRunnable = object : Runnable {
        override fun run() {
            if (isBallOnlyMode) return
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
            val avoidRect = currentBallAvoidRect()
            val stepSnap = pathPlanner.step(
                currentX = lp.x,
                currentY = lp.y,
                calmMode = snap.calmModeEnabled,
                nowMs = System.currentTimeMillis(),
                ledges = activeLedges,
                avoidRect = avoidRect
            )
            lastMotionState = stepSnap.state
            val stepDist = abs(stepSnap.x - lp.x) + abs(stepSnap.y - lp.y)
            lp.x = stepSnap.x
            lp.y = stepSnap.y
            av.motionState = stepSnap.state
            av.isFastStride = stepSnap.state == FloatingMotionState.WALK && stepDist >= 10
            av.isMusicDancing = snap.isMusicDancing
            av.activeReaction = snap.activeReaction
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
            val snap = FloatingYunaStateHolder.state.value
            val sleeping = snap.isSleeping
            av.activeReaction = snap.activeReaction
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
        observeWatchWithMeState()
        observeAvatarMaskState()
    }

    private fun observeAvatarMaskState() {
        serviceScope.launch {
            AvatarMaskStateHolder.state.collect { mask ->
                FloatingYunaStateHolder.update { it.copy(avatarMaskActive = mask.isActive) }
                keyboardButtonView?.isAvatarMaskActive = mask.isActive
                if (mask.isActive && !isDragging && !isReacting) {
                    val av = avatarView
                    if (av != null) {
                        av.expression = when {
                            mask.voiceLevel > 0.14f -> YunaExpression.TALKING
                            mask.expression == AvatarMaskExpression.SURPRISED -> YunaExpression.SURPRISED
                            mask.expression == AvatarMaskExpression.THINKING -> YunaExpression.THINKING
                            else -> YunaExpression.HAPPY
                        }
                        if (mask.faceTrackingEnabled && mask.isFaceDetected) {
                            av.tiltDeg = mask.headTiltDeg
                        }
                    }
                }
            }
        }
    }

    private fun observeWatchWithMeState() {
        WatchWithMeManager.onShowSpeechBubble = { text ->
            handler.post {
                if (!isHidden) {
                    showSpeechBubble(text, autoDismiss = true)
                }
            }
        }
        serviceScope.launch {
            WatchWithMeManager.state.collect { watchState ->
                if (watchState.isActive && Settings.canDrawOverlays(this@FloatingYunaService)) {
                    ensureWatchHudAttached()
                    watchHudView?.updateState(watchState)
                } else {
                    removeWatchHudView()
                }
            }
        }
    }

    private fun ensureWatchHudAttached() {
        if (watchHudView != null) return
        updateScreenBounds()
        val hud = FloatingWatchHudView(
            context = this,
            onPauseResume = {
                val action = if (WatchWithMeManager.state.value.isPaused) {
                    ScreenCaptureService.ACTION_RESUME_WATCH
                } else {
                    ScreenCaptureService.ACTION_PAUSE_WATCH
                }
                ScreenCaptureService.sendWatchAction(this, action)
            },
            onToggleMute = {
                ScreenCaptureService.sendWatchAction(this, ScreenCaptureService.ACTION_TOGGLE_MUTE_WATCH)
            },
            onReconnect = {
                ScreenCaptureService.sendWatchAction(this, ScreenCaptureService.ACTION_RECONNECT_WATCH)
            },
            onStop = {
                ScreenCaptureService.sendWatchAction(this, ScreenCaptureService.ACTION_STOP_WATCH)
            },
            onDragDelta = { dx, dy ->
                val lp = watchHudParams ?: return@FloatingWatchHudView
                val view = watchHudView ?: return@FloatingWatchHudView
                updateScreenBounds()
                val hudWidth = view.width.takeIf { it > 0 } ?: dp(96f)
                lp.x = (lp.x + dx.roundToInt()).coerceIn(dp(4f), (currentScreenW - hudWidth - dp(4f)).coerceAtLeast(dp(4f)))
                lp.y = (lp.y + dy.roundToInt()).coerceIn(dp(24f), (currentScreenH - dp(64f)).coerceAtLeast(dp(24f)))
                safeUpdateLayout(view, lp)
            }
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12f)
            y = dp(42f)
        }
        watchHudView = hud
        watchHudParams = lp
        runCatching { windowManager.addView(hud, lp) }
    }

    private fun removeWatchHudView() {
        watchHudView?.let { runCatching { windowManager.removeView(it) } }
        watchHudView = null
        watchHudParams = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> {
                closeOverlayService()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_HIDE -> {
                if (isHidden) {
                    showOverlayFromControl()
                } else {
                    hideOverlayFromControl()
                }
                return START_STICKY
            }
            ACTION_REFRESH_STYLE -> {
                applyOverlayStyleFromState()
                return START_STICKY
            }
            ACTION_SET_TEMP_HIDDEN -> {
                isTempHidden = intent.getBooleanExtra(EXTRA_TEMP_HIDDEN, false)
                if (isTempHidden) {
                    cancelBallIdleTuck()
                    removeBubbleView()
                    removeMenuView()
                    removeChatBarView()
                    avatarView?.visibility = View.GONE
                    keyboardButtonView?.visibility = View.VISIBLE
                    wakeBallFromIdle(animate = false)
                    scheduleBallIdleTuck()
                } else if (!isHidden) {
                    if (!isBallOnlyMode) {
                        avatarView?.visibility = View.VISIBLE
                        nudgeAvatarClearOfBall()
                    }
                    keyboardButtonView?.visibility = View.VISIBLE
                    wakeBallFromIdle(animate = false)
                    scheduleBallIdleTuck()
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
            ACTION_SET_BALL_ONLY -> {
                val requestedBallOnly = intent.getBooleanExtra(EXTRA_BALL_ONLY, false)
                isBallOnlyMode = requestedBallOnly
                FloatingYunaStateHolder.update { it.copy(isBallOnly = requestedBallOnly) }
                if (avatarView != null || keyboardButtonView != null) {
                    reconcileOverlayMode()
                }
                return START_STICKY
            }
        }

        if (!hasOverlayAccess(this)) {
            // A foreground start must still post its notification, or Android kills the app.
            startForegroundCompat(buildNotification())
            FloatingYunaStateHolder.update { it.copy(isRunning = false) }
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        if (avatarView == null && keyboardButtonView == null) {
            val accessibility = YunaLedgeAccessibilityService.instance
            useAccessibilityOverlay = !Settings.canDrawOverlays(this) && accessibility != null
            // Accessibility windows must be added through the accessibility service's WindowManager.
            val host: Context = if (useAccessibilityOverlay) accessibility!! else this
            windowManager = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }

        val initialSnap = FloatingYunaStateHolder.state.value
        ballOnRightEdge = initialSnap.ballOnRightEdge
        ballPosYFraction = initialSnap.ballPosYFraction
        // Keep only the floating Quick Ball icon (Tiny Yuna roaming avatar removed per user preference).
        isBallOnlyMode = true

        startForegroundCompat(buildNotification())
        FloatingYunaStateHolder.update {
            it.copy(isRunning = true, isHidden = isHidden, isBallOnly = isBallOnlyMode)
        }
        reconcileOverlayMode()
        return START_STICKY
    }

    private fun reconcileOverlayMode() {
        if (isBallOnlyMode) {
            handler.removeCallbacks(motionBehaviorRunnable)
            removeAvatarOnly()
            if (keyboardButtonView == null) {
                attachKeyboardButton()
                syncPersistedBallPositionIfNeeded()
            } else {
                keyboardButtonView?.visibility = if (isHidden) View.GONE else View.VISIBLE
            }
        } else {
            if (avatarView == null) {
                attachAvatarOverlay()
                syncPersistedBallPositionIfNeeded()
            } else {
                avatarView?.visibility = if (isHidden || isTempHidden) View.GONE else View.VISIBLE
                applyOverlayStyleFromState()
            }
            handler.removeCallbacks(motionBehaviorRunnable)
            handler.postDelayed(motionBehaviorRunnable, 1800L)
        }
    }

    private fun removeAvatarOnly() {
        isDragging = false
        isReacting = false
        avatarView?.let {
            runCatching { windowManager.removeView(it) }
            it.releaseBitmaps()
        }
        avatarView = null
        avatarParams = null
    }

    private fun syncPersistedBallPositionIfNeeded() {
        serviceScope.launch {
            val stored = withContext(Dispatchers.IO) { prefsRepo.storedData.first() }
            if (hasMovedBallInSession) return@launch
            val snap = FloatingYunaStateHolder.state.value
            val journalSnap = withContext(Dispatchers.IO) { CallJournalDocumentStore.loadSnapshot(applicationContext) }
            if (CallAssistantManager.state.value.knownPeople.isEmpty() && journalSnap.people.isNotEmpty()) {
                CallAssistantManager.syncJournalSnapshot(applicationContext)
            }
            val changed = ballOnRightEdge != stored.ballOnRightEdge ||
                abs(ballPosYFraction - stored.ballPosYFraction) > 0.001f
            FloatingYunaStateHolder.update {
                it.copy(
                    ballOnRightEdge = if (changed) stored.ballOnRightEdge else it.ballOnRightEdge,
                    ballPosYFraction = if (changed) stored.ballPosYFraction else it.ballPosYFraction,
                    bubbleDurationSeconds = stored.bubbleDurationSeconds,
                    bubbleOpacity = stored.bubbleOpacity,
                    pinnedBallShortcuts = stored.pinnedBallShortcuts,
                    recentBallTool = stored.recentBallTool ?: snap.recentBallTool
                )
            }
            if (!changed) return@launch
            ballOnRightEdge = stored.ballOnRightEdge
            ballPosYFraction = stored.ballPosYFraction
            val ball = keyboardButtonView ?: return@launch
            val ballLp = keyboardButtonParams ?: return@launch
            updateScreenBounds()
            val (bx, by) = YunaBallGeometry.computeAnchoredPosition(
                onRightEdge = ballOnRightEdge,
                yFraction = ballPosYFraction,
                tucked = isBallTucked,
                ballSizePx = ballLp.width,
                screenW = currentScreenW,
                screenH = currentScreenH,
                edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
                topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
            )
            ballLp.x = bx
            ballLp.y = by
            safeUpdateLayout(ball, ballLp)
            nudgeAvatarClearOfBall()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        removeBubbleView()
        removeMenuView()
        removeChatBarView()
        updateScreenBounds()

        keyboardButtonView?.let { ball ->
            keyboardButtonParams?.let { ballLp ->
                wakeBallFromIdle(animate = false)
                val (bx, by) = YunaBallGeometry.computeAnchoredPosition(
                    onRightEdge = ballOnRightEdge,
                    yFraction = ballPosYFraction,
                    tucked = false,
                    ballSizePx = ballLp.width,
                    screenW = currentScreenW,
                    screenH = currentScreenH,
                    edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
                    topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
                )
                ballLp.x = bx
                ballLp.y = by
                safeUpdateLayout(ball, ballLp)
                scheduleBallIdleTuck()
            }
        }

        val av = avatarView ?: return
        val lp = avatarParams ?: return
        val snap = FloatingYunaStateHolder.state.value
        val (nx, ny) = FloatingYunaStateHolder.clampPositionForScreen(
            xFraction = snap.posXFraction,
            yFraction = snap.posYFraction,
            screenW = currentScreenW,
            screenH = currentScreenH,
            windowW = lp.width,
            windowH = lp.height
        )
        pathPlanner.updateBounds(currentScreenW, currentScreenH, lp.width, lp.height)
        val (clearX, clearY) = pathPlanner.resolveClearPosition(nx, ny, currentBallAvoidRect())
        lp.x = clearX
        lp.y = clearY
        safeUpdateLayout(av, lp)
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
            isMusicDancing = snap.isMusicDancing
            activeReaction = snap.activeReaction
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
                            x = params.x,
                            y = params.y,
                            nowMs = System.currentTimeMillis(),
                            avoidRect = currentBallAvoidRect()
                        )
                        lastMotionState = snapped.state
                        params.x = snapped.x
                        params.y = snapped.y
                        safeUpdateLayout(v, params)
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
        Floating3D(this, windowManager, view, params).start()
        if (keyboardButtonView == null) {
            attachKeyboardButton()
        }
        nudgeAvatarClearOfBall()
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
        val anchorParams = when {
            avatarParams != null && avatarView?.visibility == View.VISIBLE -> avatarParams
            watchHudParams != null -> watchHudParams
            keyboardButtonParams != null -> keyboardButtonParams
            else -> return
        } ?: return
        val snap = FloatingYunaStateHolder.state.value
        val resolvedBubbleAlpha = FloatingYunaStateHolder.clampBubbleOpacity(snap.bubbleOpacity)
        val resolvedTimeoutMs = FloatingYunaStateHolder.bubbleTimeoutMs(snap.bubbleDurationSeconds)
        val maskState = AvatarMaskStateHolder.state.value
        val isMaskOn = maskState.isActive
        val primaryColor = if (isMaskOn) maskState.persona.primaryColorHex.toInt() else Color.parseColor("#7C4DFF")

        val bubble = TextView(this).apply {
            this.text = text
            alpha = resolvedBubbleAlpha
            setTextColor(Color.parseColor("#1C1628"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxWidth = dp(216f)
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
                Color.rgb(255, 252, 255),
                Color.rgb(244, 238, 255)
            )).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setStroke(dp(1.6f), primaryColor)
            }
            setShadowLayer(dp(6f).toFloat(), 0f, dp(3f).toFloat(), Color.argb(85, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)))
            setOnClickListener {
                val target = activeBubbles.find { it.view === this }
                if (target != null) {
                    handler.removeCallbacks(target.dismissRunnable)
                    runCatching { windowManager.removeView(target.view) }
                    activeBubbles.remove(target)
                }
                showChatInputBar()
            }
        }
        bubble.measure(
            View.MeasureSpec.makeMeasureSpec(dp(204f), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val bw = bubble.measuredWidth.coerceAtLeast(dp(80f))
        val bh = bubble.measuredHeight.coerceAtLeast(dp(34f))
        val anchorWidth = anchorParams.width.takeIf { it > 0 } ?: dp(180f)
        val targetX = (anchorParams.x + (anchorWidth - bw) / 2)
            .coerceIn(dp(6f), (currentScreenW - bw - dp(6f)).coerceAtLeast(dp(6f)))
        val targetY = if (anchorParams === watchHudParams) {
            (anchorParams.y + dp(60f)).coerceAtMost((currentScreenH - bh - dp(24f)).coerceAtLeast(dp(24f)))
        } else if (anchorParams === keyboardButtonParams && anchorParams.y - bh - dp(6f) < dp(24f)) {
            (anchorParams.y + anchorParams.height + dp(6f)).coerceAtMost((currentScreenH - bh - dp(24f)).coerceAtLeast(dp(24f)))
        } else {
            (anchorParams.y - bh - dp(6f)).coerceAtLeast(dp(24f))
        }

        if (activeBubbles.size >= 2) {
            val oldest = activeBubbles.removeAt(0)
            handler.removeCallbacks(oldest.dismissRunnable)
            runCatching { windowManager.removeView(oldest.view) }
        }

        if (activeBubbles.size == 1) {
            val existing = activeBubbles[0]
            val existingW = existing.view.measuredWidth.coerceAtLeast(dp(80f))
            existing.params.x = ((currentScreenW - existingW) / 2)
                .coerceIn(dp(8f), (currentScreenW - existingW - dp(8f)).coerceAtLeast(dp(8f)))
            existing.params.y = dp(32f)
            safeUpdateLayout(existing.view, existing.params)
        }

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

        val dismissRunnable = Runnable {
            val target = activeBubbles.find { it.view === bubble }
            if (target != null) {
                runCatching { windowManager.removeView(target.view) }
                activeBubbles.remove(target)
            }
        }

        activeBubbles.add(ActiveSpeechBubble(bubble, lp, dismissRunnable))
        bubbleView = bubble
        runCatching { windowManager.addView(bubble, lp) }

        if (autoDismiss) {
            handler.postDelayed(dismissRunnable, resolvedTimeoutMs)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachKeyboardButton() {
        removeKeyboardButtonView()
        updateScreenBounds()
        val ballSize = dp(YunaBallGeometry.BALL_SIZE_DP)
        val (bx, by) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = ballOnRightEdge,
            yFraction = ballPosYFraction,
            tucked = false,
            ballSizePx = ballSize,
            screenW = currentScreenW,
            screenH = currentScreenH,
            edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
            topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
        )

        val ball = YunaBallView(
            context = this,
            contentDesc = getString(R.string.floating_ball_cd)
        ).apply {
            alpha = 1.0f
            visibility = if (isHidden) View.GONE else View.VISIBLE
        }

        val lp = WindowManager.LayoutParams(
            ballSize,
            ballSize,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bx
            y = by
        }

        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var moved = false
        var longPressed = false
        val ballLongPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                showBallFanMenu()
            }
        }

        ball.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    wakeBallFromIdle(animate = false)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startWinX = lp.x
                    startWinY = lp.y
                    moved = false
                    longPressed = false
                    handler.postDelayed(ballLongPressRunnable, longPressTimeout)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                        isBallDragging = true
                        hasMovedBallInSession = true
                        handler.removeCallbacks(ballLongPressRunnable)
                        removeBubbleView()
                        removeMenuView()
                        removeChatBarView()
                    }
                    if (moved) {
                        updateScreenBounds()
                        val maxX = (currentScreenW - lp.width).coerceAtLeast(0)
                        val minY = dp(BALL_VERTICAL_MARGIN_DP)
                        val maxY = (currentScreenH - lp.height - minY).coerceAtLeast(minY)
                        lp.x = (startWinX + dx).roundToInt().coerceIn(0, maxX)
                        lp.y = (startWinY + dy).roundToInt().coerceIn(minY, maxY)
                        safeUpdateLayout(v, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(ballLongPressRunnable)
                    if (moved) {
                        isBallDragging = false
                        updateScreenBounds()
                        val snapped = YunaBallGeometry.snapToNearestEdge(
                            currentX = lp.x,
                            currentY = lp.y,
                            ballSizePx = lp.width,
                            screenW = currentScreenW,
                            screenH = currentScreenH,
                            edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
                            topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
                        )
                        ballOnRightEdge = snapped.onRightEdge
                        ballPosYFraction = snapped.yFraction
                        lp.y = snapped.y
                        animateBallX(lp.x, snapped.x, durationMs = 180L)
                        FloatingYunaStateHolder.update {
                            it.copy(
                                ballOnRightEdge = ballOnRightEdge,
                                ballPosYFraction = ballPosYFraction
                            )
                        }
                        serviceScope.launch(Dispatchers.IO) {
                            prefsRepo.saveBallPosition(ballOnRightEdge, ballPosYFraction)
                        }
                        nudgeAvatarClearOfBall()
                        scheduleBallIdleTuck()
                    } else if (!longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        showChatInputBar()
                    } else if (longPressed) {
                        // Long press already opened fan menu; if dismissed it schedules tuck.
                    }
                    true
                }
                else -> false
            }
        }

        keyboardButtonView = ball
        keyboardButtonParams = lp
        isBallTucked = false
        runCatching { windowManager.addView(ball, lp) }
        scheduleBallIdleTuck()
    }

    private fun scheduleBallIdleTuck() {
        cancelBallIdleTuck()
        if (keyboardButtonView == null || isHidden || isBallDragging || chatOverlayView != null || menuView != null) {
            return
        }
        handler.postDelayed(ballIdleTuckRunnable, YunaBallGeometry.IDLE_TUCK_DELAY_MS)
    }

    private fun cancelBallIdleTuck() {
        handler.removeCallbacks(ballIdleTuckRunnable)
        ballTuckAnimator?.cancel()
        ballTuckAnimator = null
    }

    private fun tuckBallIntoEdge() {
        val ball = keyboardButtonView ?: return
        val lp = keyboardButtonParams ?: return
        if (isHidden || isBallDragging || chatOverlayView != null || menuView != null) return
        updateScreenBounds()
        val (tuckX, tuckY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = ballOnRightEdge,
            yFraction = ballPosYFraction,
            tucked = true,
            ballSizePx = lp.width,
            screenW = currentScreenW,
            screenH = currentScreenH,
            edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
            topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
        )
        lp.y = tuckY
        isBallTucked = true
        val startX = lp.x
        val startAlpha = ball.alpha
        ballTuckAnimator?.cancel()
        ballTuckAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                lp.x = (startX + (tuckX - startX) * f).roundToInt()
                ball.alpha = startAlpha + (YunaBallGeometry.IDLE_TUCK_ALPHA - startAlpha) * f
                safeUpdateLayout(ball, lp)
            }
            start()
        }
    }

    private fun wakeBallFromIdle(animate: Boolean) {
        cancelBallIdleTuck()
        ballSnapAnimator?.cancel()
        ballSnapAnimator = null
        val ball = keyboardButtonView ?: return
        val lp = keyboardButtonParams ?: return
        ball.alpha = 1.0f
        if (!isBallTucked) return
        isBallTucked = false
        updateScreenBounds()
        val (untuckX, untuckY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = ballOnRightEdge,
            yFraction = ballPosYFraction,
            tucked = false,
            ballSizePx = lp.width,
            screenW = currentScreenW,
            screenH = currentScreenH,
            edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
            topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
        )
        lp.y = untuckY
        if (animate) {
            animateBallX(lp.x, untuckX, durationMs = 150L)
        } else {
            lp.x = untuckX
            safeUpdateLayout(ball, lp)
        }
    }

    private fun animateBallX(fromX: Int, toX: Int, durationMs: Long = 180L) {
        val ball = keyboardButtonView ?: return
        val lp = keyboardButtonParams ?: return
        ballSnapAnimator?.cancel()
        if (fromX == toX) {
            lp.x = toX
            safeUpdateLayout(ball, lp)
            return
        }
        ballSnapAnimator = ValueAnimator.ofInt(fromX, toX).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                safeUpdateLayout(ball, lp)
            }
            start()
        }
    }

    private fun currentBallAvoidRect(): BallAvoidRect? {
        if (isHidden || isTempHidden) return null
        val ballLp = keyboardButtonParams ?: return null
        val pad = dp(BALL_AVOID_PADDING_DP)
        val (bx, by) = if (isBallDragging) {
            ballLp.x to ballLp.y
        } else {
            YunaBallGeometry.computeAnchoredPosition(
                onRightEdge = ballOnRightEdge,
                yFraction = ballPosYFraction,
                tucked = false,
                ballSizePx = ballLp.width,
                screenW = currentScreenW,
                screenH = currentScreenH,
                edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
                topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
            )
        }
        return BallAvoidRect(
            left = bx - pad,
            top = by - pad,
            right = bx + ballLp.width + pad,
            bottom = by + ballLp.height + pad
        )
    }

    private fun nudgeAvatarClearOfBall() {
        val av = avatarView ?: return
        val lp = avatarParams ?: return
        val avoid = currentBallAvoidRect() ?: return
        updateScreenBounds()
        pathPlanner.updateBounds(currentScreenW, currentScreenH, lp.width, lp.height)
        val nudged = pathPlanner.nudgeClearOfBall(lp.x, lp.y, avoid) ?: return
        lp.x = nudged.x
        lp.y = nudged.y
        lastMotionState = nudged.state
        safeUpdateLayout(av, lp)
    }

    private fun showChatInputBar(initialText: String = "") {
        wakeBallFromIdle(animate = false)
        cancelBallIdleTuck()
        removeMenuView()
        removeChatBarView()
        keyboardButtonView?.visibility = View.GONE

        val pinnedActions = resolveCurrentPinnedActions()
        val isScreenLive = ScreenFrameHolder.isSharing.value || ScreenFrameHolder.hasFrame.value
        val bar = FloatingChatInputBar(
            context = this,
            hint = getString(R.string.floating_type_hint),
            sendCd = getString(R.string.floating_send_cd),
            closeCd = getString(R.string.floating_close_bar_cd),
            onSend = { msg -> sendInlineFloatingMessage(msg) },
            onClose = { removeChatBarView() },
            onPlusClick = {
                removeChatBarView()
                openMainApp(openVoice = false, openTools = true)
            },
            onMicClick = {
                removeChatBarView()
                openMainApp(openVoice = true)
            },
            pinnedActions = pinnedActions,
            isScreenSharing = isScreenLive,
            onPinnedActionClick = { action ->
                removeChatBarView()
                executeResolvedBallAction(action)
            },
            initialText = initialText
        )
        val overlay = FloatingChatOverlayContainer(
            context = this,
            bar = bar,
            onDismissOutside = { removeChatBarView() }
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            if (useAccessibilityOverlay) {
                WindowManager.LayoutParams.WRAP_CONTENT
            } else {
                WindowManager.LayoutParams.MATCH_PARENT
            },
            overlayWindowType(),
            if (useAccessibilityOverlay) {
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            } else {
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            },
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        }
        if (useAccessibilityOverlay) {
            lp.y = dp(36f)
            overlay.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) {
                    removeChatBarView()
                    true
                } else {
                    false
                }
            }
        }
        chatOverlayView = overlay
        runCatching { windowManager.addView(overlay, lp) }
        bar.input.requestFocus()
        handler.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(bar.input, 0)
        }, 90L)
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
                val reactionSet = ChatToneAnalyzer.detectReplyReaction(reply)
                avatarView?.activeReaction = reactionSet
                avatarView?.expression = reactionSet.fallbackExpression
                avatarView?.pose = reactionSet.fallbackPose
                avatarView?.triggerSquash()
                showSpeechBubble(reply, autoDismiss = true)
                handler.removeCallbacks(resetReactionRunnable)
                handler.postDelayed({
                    avatarView?.activeReaction = FloatingYunaStateHolder.state.value.activeReaction
                    resetReactionRunnable.run()
                }, 3600L)
            }
        }
    }

    private fun showBallFanMenu() {
        wakeBallFromIdle(animate = false)
        cancelBallIdleTuck()
        removeMenuView()
        removeBubbleView()
        removeChatBarView()
        val ballLp = keyboardButtonParams ?: return
        keyboardButtonView?.visibility = View.GONE

        val isAvatarHidden = avatarView?.visibility == View.GONE
        val pinnedExtras = resolveCurrentPinnedActions()
            .filter { it.kind != ResolvedBallActionKind.LOOK_SCREEN }
            .take(2)
            .map { resolved ->
                val iconRes = when (resolved.kind) {
                    ResolvedBallActionKind.CALL_PERSON -> android.R.drawable.ic_menu_call
                    ResolvedBallActionKind.OPEN_CALL_JOURNAL -> android.R.drawable.ic_menu_recent_history
                    ResolvedBallActionKind.TOGGLE_AVATAR_MASK -> android.R.drawable.ic_menu_myplaces
                    ResolvedBallActionKind.RUN_COMMAND -> when {
                        resolved.id.contains("timer", ignoreCase = true) -> android.R.drawable.ic_lock_idle_alarm
                        resolved.id.contains("torch", ignoreCase = true) -> android.R.drawable.ic_menu_compass
                        else -> android.R.drawable.ic_menu_manage
                    }
                    else -> android.R.drawable.ic_menu_manage
                }
                val accent = when (resolved.kind) {
                    ResolvedBallActionKind.CALL_PERSON -> Color.argb(242, 64, 152, 128)
                    ResolvedBallActionKind.OPEN_CALL_JOURNAL -> Color.argb(242, 86, 128, 198)
                    ResolvedBallActionKind.TOGGLE_AVATAR_MASK ->
                        if (AvatarMaskStateHolder.state.value.isActive) Color.argb(245, 0, 184, 148)
                        else Color.argb(242, 186, 85, 211)
                    else -> Color.argb(242, 108, 124, 212)
                }
                RadialMenuAction(
                    id = resolved.id,
                    label = resolved.radialLabel,
                    iconRes = iconRes,
                    accentColor = accent,
                    onClick = { executeResolvedBallAction(resolved) }
                )
            }

        val hasAvatarInPinned = pinnedExtras.any { it.id == "pinned_avatar_mask" }
        val avatarActiveNow = AvatarMaskStateHolder.state.value.isActive

        val actions = buildList {
            add(
                RadialMenuAction(
                    id = "mic",
                    label = getString(R.string.ball_fan_mic),
                    iconRes = android.R.drawable.ic_btn_speak_now,
                    accentColor = Color.argb(242, 132, 92, 224),
                    onClick = { openMainApp(openVoice = true) }
                )
            )
            add(
                RadialMenuAction(
                    id = "look",
                    label = getString(R.string.ball_fan_look),
                    iconRes = android.R.drawable.ic_menu_view,
                    accentColor = Color.argb(242, 72, 166, 152),
                    onClick = {
                        if (ScreenFrameHolder.isSharing.value || ScreenFrameHolder.hasFrame.value) {
                            sendInlineFloatingMessage("What's on my screen?")
                        } else {
                            showSpeechBubble("Opening screen capture prompt…", autoDismiss = true)
                            openMainApp(openVoice = false, requestReadScreen = true)
                        }
                    }
                )
            )
            val isHandsRunning = HandsModeStateHolder.state.value.isActiveTask
            add(
                RadialMenuAction(
                    id = "hands",
                    label = if (isHandsRunning) "Hands Stop" else "Hands",
                    iconRes = android.R.drawable.ic_menu_directions,
                    accentColor = if (isHandsRunning) Color.argb(245, 235, 64, 52) else Color.argb(245, 235, 140, 36),
                    onClick = {
                        if (isHandsRunning) {
                            HandsModeStateHolder.requestStop()
                        } else {
                            showChatInputBar(initialText = "Hands: ")
                        }
                    }
                )
            )
            if (!hasAvatarInPinned) {
                add(
                    RadialMenuAction(
                        id = "avatar_mask",
                        label = if (avatarActiveNow) "Mask Off" else "Avatar",
                        iconRes = android.R.drawable.ic_menu_myplaces,
                        accentColor = if (avatarActiveNow) Color.argb(245, 0, 184, 148) else Color.argb(242, 186, 85, 211),
                        onClick = { toggleAvatarMaskFromQuickBall() }
                    )
                )
            }
            addAll(pinnedExtras)
            add(
                RadialMenuAction(
                    id = "hide",
                    label = if (!isBallOnlyMode && isAvatarHidden) getString(R.string.ball_fan_show) else getString(R.string.ball_fan_hide),
                    iconRes = if (!isBallOnlyMode && isAvatarHidden) android.R.drawable.ic_menu_today else android.R.drawable.ic_menu_revert,
                    accentColor = Color.argb(242, 118, 110, 146),
                    onClick = {
                        if (isBallOnlyMode || avatarView == null) {
                            hideOverlayFromControl()
                        } else {
                            toggleAvatarOnlyHide()
                        }
                    }
                )
            )
            add(
                RadialMenuAction(
                    id = "close",
                    label = getString(R.string.ball_fan_close),
                    iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                    accentColor = Color.argb(242, 198, 86, 112),
                    onClick = { closeOverlayService() }
                )
            )
        }
        updateScreenBounds()
        val (anchorX, anchorY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = ballOnRightEdge,
            yFraction = ballPosYFraction,
            tucked = false,
            ballSizePx = ballLp.width,
            screenW = currentScreenW,
            screenH = currentScreenH,
            edgeMarginPx = dp(BALL_EDGE_MARGIN_DP),
            topBottomMarginPx = dp(BALL_VERTICAL_MARGIN_DP)
        )
        val itemSizePx = dp(if (actions.size > 4) 60f else 58f)
        val radiusPx = dp(if (actions.size > 4) 88f else 78f)
        val layout = YunaBallGeometry.computeFanOutLayout(
            ballCenterX = anchorX + ballLp.width / 2,
            ballCenterY = anchorY + ballLp.height / 2,
            onRightEdge = ballOnRightEdge,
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

    private fun showActionMenu() {
        cancelBallIdleTuck()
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
                onClick = { hideOverlayFromControl() }
            ),
            RadialMenuAction(
                id = "close",
                label = getString(R.string.floating_action_close),
                iconRes = android.R.drawable.ic_menu_close_clear_cancel,
                accentColor = Color.argb(238, 198, 86, 112),
                onClick = { closeOverlayService() }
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

    private fun toggleAvatarOnlyHide() {
        val hide = avatarView?.visibility != View.GONE
        if (hide) {
            avatarView?.visibility = View.GONE
            removeBubbleView()
        } else {
            avatarView?.visibility = View.VISIBLE
            nudgeAvatarClearOfBall()
        }
        keyboardButtonView?.visibility = View.VISIBLE
        wakeBallFromIdle(animate = false)
        scheduleBallIdleTuck()
    }

    private fun hideOverlayFromControl() {
        isHidden = true
        cancelBallIdleTuck()
        removeBubbleView()
        removeMenuView()
        removeChatBarView()
        FloatingYunaStateHolder.update { it.copy(isHidden = true) }
        avatarView?.visibility = View.GONE
        keyboardButtonView?.visibility = View.GONE
        updateNotification()
    }

    private fun showOverlayFromControl() {
        isHidden = false
        FloatingYunaStateHolder.update { it.copy(isHidden = false) }
        if (!isTempHidden) {
            if (!isBallOnlyMode) {
                avatarView?.visibility = View.VISIBLE
                nudgeAvatarClearOfBall()
            }
            keyboardButtonView?.visibility = View.VISIBLE
            wakeBallFromIdle(animate = false)
            scheduleBallIdleTuck()
        }
        updateNotification()
    }

    private fun closeOverlayService() {
        FloatingYunaStateHolder.update {
            it.copy(isRunning = false, isHidden = false, isBallOnly = false, startedByShare = false)
        }
        stopForegroundCompat()
        stopSelf()
    }

    private fun applyOverlayStyleFromState() {
        val snap = FloatingYunaStateHolder.state.value
        val bubbleAlpha = FloatingYunaStateHolder.clampBubbleOpacity(snap.bubbleOpacity)
        activeBubbles.forEach { entry ->
            entry.view.alpha = bubbleAlpha
        }
        val av = avatarView ?: return
        val lp = avatarParams ?: return
        val (nextW, nextH) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = snap.sizeScale,
            chibiMode = snap.chibiModeEnabled,
            density = resources.displayMetrics.density
        )
        av.outfit = snap.outfit
        av.spriteOpacity = snap.opacity
        av.chibiMode = snap.chibiModeEnabled
        av.isMusicDancing = snap.isMusicDancing
        av.activeReaction = snap.activeReaction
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
            pathPlanner.updateBounds(currentScreenW, currentScreenH, nextW, nextH)
            val (clearX, clearY) = pathPlanner.resolveClearPosition(nx, ny, currentBallAvoidRect())
            lp.x = clearX
            lp.y = clearY
            safeUpdateLayout(av, lp)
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

    private fun resolveCurrentPinnedActions(): List<ResolvedBallAction> {
        val snap = FloatingYunaStateHolder.state.value
        val callState = CallAssistantManager.state.value
        val people = callState.knownPeople.ifEmpty {
            CallJournalDocumentStore.loadSnapshot(applicationContext).people
        }
        val logs = callState.callLogs
        return PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = snap.pinnedBallShortcuts,
            recentTool = snap.recentBallTool,
            knownPeople = people,
            callLogs = logs,
            isSharingScreen = ScreenFrameHolder.isSharing.value || ScreenFrameHolder.hasFrame.value,
            isTorchOn = snap.isTorchOn,
            isAvatarMaskActive = AvatarMaskStateHolder.state.value.isActive
        )
    }

    private fun toggleAvatarMaskFromQuickBall() {
        val current = AvatarMaskStateHolder.state.value
        val nextActive = !current.isActive
        AvatarMaskStateHolder.setActive(
            active = nextActive,
            forCalls = nextActive,
            note = if (nextActive) {
                "${current.persona.displayName} active over Quick Ball (identity hidden)"
            } else {
                "Avatar Mask turned off"
            }
        )
        AvatarVoiceAndPoseController.syncWithState(applicationContext)
        FloatingYunaStateHolder.update {
            it.copy(
                avatarMaskActive = nextActive,
                isBallOnly = if (nextActive) false else it.isBallOnly
            )
        }
        keyboardButtonView?.isAvatarMaskActive = nextActive
        if (nextActive) {
            isBallOnlyMode = false
            reconcileOverlayMode()
            avatarView?.pose = YunaCompanionPose.WAVING
            avatarView?.expression = YunaExpression.HAPPY
            showSpeechBubble(
                "Avatar Mask ON — ${current.persona.shortLabel} active!",
                autoDismiss = true
            )
        } else {
            showSpeechBubble("Avatar Mask turned off.", autoDismiss = true)
        }
    }

    private fun executeResolvedBallAction(action: ResolvedBallAction) {
        when (action.kind) {
            ResolvedBallActionKind.CALL_PERSON -> {
                if (com.example.wake.DeviceActionExecutor.isDeviceLocked(this)) {
                    showSpeechBubble(com.example.wake.BlockedLockReason.SEND_MESSAGE.userMessage, autoDismiss = true)
                    return
                }
                val result = CallAssistantManager.placeCallAndLog(
                    context = applicationContext,
                    platform = action.platform,
                    targetInput = action.target
                )
                val tool = RecentBallTool(
                    id = "call_${action.platform.id}_${action.target.take(10)}",
                    label = action.label,
                    commandText = "${action.platform.displayName.lowercase()} ${action.target}",
                    category = "Call"
                )
                FloatingYunaStateHolder.recordRecentTool(tool)
                serviceScope.launch(Dispatchers.IO) { prefsRepo.saveRecentBallTool(tool) }
                showSpeechBubble(result.statusMessage, autoDismiss = true)
            }
            ResolvedBallActionKind.RUN_COMMAND -> {
                sendInlineFloatingMessage(action.commandText)
            }
            ResolvedBallActionKind.LOOK_SCREEN -> {
                if (ScreenFrameHolder.isSharing.value || ScreenFrameHolder.hasFrame.value) {
                    sendInlineFloatingMessage("What's on my screen?")
                } else {
                    showSpeechBubble("Opening screen capture prompt…", autoDismiss = true)
                    openMainApp(openVoice = false, requestReadScreen = true)
                }
            }
            ResolvedBallActionKind.OPEN_CALL_JOURNAL -> {
                openMainApp(openVoice = false, openCallAssistant = true)
            }
            ResolvedBallActionKind.OPEN_TOOLS -> {
                openMainApp(openVoice = false, openTools = true)
            }
            ResolvedBallActionKind.TOGGLE_AVATAR_MASK -> {
                toggleAvatarMaskFromQuickBall()
            }
            ResolvedBallActionKind.TRIGGER_HANDS_MODE -> {
                if (HandsModeStateHolder.state.value.isActiveTask) {
                    HandsModeStateHolder.requestStop()
                } else {
                    showChatInputBar(initialText = action.commandText.ifBlank { "Hands: " })
                }
            }
        }
    }

    private fun openMainApp(
        openVoice: Boolean,
        requestReadScreen: Boolean = false,
        openCallAssistant: Boolean = false,
        openTools: Boolean = false
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openVoice) {
                putExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, true)
            }
            if (requestReadScreen) {
                putExtra(EXTRA_REQUEST_READ_SCREEN, true)
            }
            if (openCallAssistant) {
                putExtra(EXTRA_OPEN_CALL_ASSISTANT, true)
            }
            if (openTools) {
                putExtra(EXTRA_OPEN_TOOLS, true)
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
        if (useAccessibilityOverlay) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
        activeBubbles.forEach { b ->
            handler.removeCallbacks(b.dismissRunnable)
            runCatching { windowManager.removeView(b.view) }
        }
        activeBubbles.clear()
        bubbleView = null
    }

    private fun removeMenuView() {
        menuView?.let { runCatching { windowManager.removeView(it) } }
        menuView = null
        if (!isHidden && !isTempHidden && chatOverlayView == null) {
            keyboardButtonView?.visibility = View.VISIBLE
            wakeBallFromIdle(animate = false)
            scheduleBallIdleTuck()
        }
    }

    private fun removeKeyboardButtonView() {
        cancelBallIdleTuck()
        ballSnapAnimator?.cancel()
        ballSnapAnimator = null
        keyboardButtonView?.let {
            runCatching { windowManager.removeView(it) }
            it.releaseBitmap()
        }
        keyboardButtonView = null
        keyboardButtonParams = null
        isBallTucked = false
    }

    private fun removeChatBarView() {
        chatOverlayView?.let { overlay ->
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlay.bar.input.windowToken, 0)
            runCatching { windowManager.removeView(overlay) }
        }
        chatOverlayView = null
        if (!isHidden && !isTempHidden && menuView == null) {
            keyboardButtonView?.visibility = View.VISIBLE
            wakeBallFromIdle(animate = false)
            scheduleBallIdleTuck()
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
        ballTuckAnimator?.cancel()
        ballSnapAnimator?.cancel()
        WatchWithMeManager.onShowSpeechBubble = null
        removeWatchHudView()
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
                isBallOnly = false,
                startedByShare = false,
                tempHiddenForCapture = false,
                isLookingAtScreen = false
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
