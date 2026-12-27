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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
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
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefsRepo: YunaPreferencesRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var avatarView: FloatingYunaView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var bubbleView: TextView? = null
    private var menuView: LinearLayout? = null

    private var isHidden = false
    private var isDragging = false
    private var isWalking = false
    private var walkTargetX = 0
    private var walkFrameTick = 0
    private var walkDirRight = false
    private var currentScreenW = 1080
    private var currentScreenH = 2200

    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val longPressTimeout by lazy { ViewConfiguration.getLongPressTimeout().toLong().coerceAtLeast(450L) }

    private val walkBehaviorRunnable = object : Runnable {
        override fun run() {
            val snap = FloatingYunaStateHolder.state.value
            val av = avatarView
            val lp = avatarParams
            if (av == null || lp == null || isHidden || isDragging || snap.isSleeping || !snap.autoWalkEnabled) {
                handler.postDelayed(this, 1800L)
                return
            }
            if (!isWalking) {
                // Alternate walking toward the opposite edge or sitting comfortably
                updateScreenBounds()
                val maxX = (currentScreenW - lp.width).coerceAtLeast(0)
                if (maxX > 24 && Math.random() < 0.65) {
                    walkTargetX = if (lp.x > maxX / 2) {
                        (maxX * 0.04f).roundToInt()
                    } else {
                        (maxX * 0.94f).roundToInt()
                    }
                    walkDirRight = walkTargetX > lp.x
                    isWalking = true
                    av.facingRight = walkDirRight
                    av.pose = YunaCompanionPose.WALKING
                    av.expression = YunaExpression.IDLE
                    handler.postDelayed(this, WALK_TICK_MS)
                } else {
                    av.facingRight = false
                    av.pose = YunaCompanionPose.SITTING
                    handler.postDelayed(this, 3600L)
                }
            } else {
                val stepPx = dp(2.4f).coerceAtLeast(3)
                val dx = walkTargetX - lp.x
                if (abs(dx) <= stepPx) {
                    lp.x = walkTargetX
                    safeUpdateLayout(av, lp)
                    saveCurrentNormalizedPosition()
                    isWalking = false
                    av.facingRight = false
                    av.pose = YunaCompanionPose.SITTING
                    handler.postDelayed(this, 4200L)
                } else {
                    lp.x += if (dx > 0) stepPx else -stepPx
                    walkFrameTick++
                    if (walkFrameTick % 7 == 0) {
                        av.walkFrame = (av.walkFrame + 1) % 2
                    }
                    safeUpdateLayout(av, lp)
                    handler.postDelayed(this, WALK_TICK_MS)
                }
            }
        }
    }

    private val hideBubbleRunnable = Runnable { removeBubbleView() }

    private val resetReactionRunnable = Runnable {
        val av = avatarView ?: return@Runnable
        if (!isDragging && !isWalking) {
            av.expression = if (FloatingYunaStateHolder.state.value.isSleeping) {
                YunaExpression.SLEEPY
            } else {
                YunaExpression.IDLE
            }
            av.pose = if (FloatingYunaStateHolder.state.value.isSleeping) {
                YunaCompanionPose.SLEEPING
            } else {
                YunaCompanionPose.SITTING
            }
            av.tiltDeg = 0f
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefsRepo = YunaPreferencesRepository(applicationContext)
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
                    avatarView?.visibility = View.GONE
                } else {
                    avatarView?.visibility = View.VISIBLE
                }
                updateNotification()
                return START_STICKY
            }
            ACTION_REFRESH_STYLE -> {
                applyOverlayStyleFromState()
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
            handler.removeCallbacks(walkBehaviorRunnable)
            handler.postDelayed(walkBehaviorRunnable, 2800L)
        } else {
            applyOverlayStyleFromState()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        removeBubbleView()
        removeMenuView()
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
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachAvatarOverlay() {
        val snap = FloatingYunaStateHolder.state.value
        val heightPx = computeAvatarHeightPx(snap.sizeScale)
        val widthPx = (heightPx * (2f / 3f)).roundToInt().coerceAtLeast(dp(56f))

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
            pose = if (snap.isSleeping) YunaCompanionPose.SLEEPING else YunaCompanionPose.SITTING
            expression = if (snap.isSleeping) YunaExpression.SLEEPY else YunaExpression.IDLE
            visibility = if (isHidden) View.GONE else View.VISIBLE
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
                        isDragging = true
                        isWalking = false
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
                        view.tiltDeg = 0f
                        view.pose = if (FloatingYunaStateHolder.state.value.isSleeping) {
                            YunaCompanionPose.SLEEPING
                        } else {
                            YunaCompanionPose.SITTING
                        }
                        view.expression = if (FloatingYunaStateHolder.state.value.isSleeping) {
                            YunaExpression.SLEEPY
                        } else {
                            YunaExpression.IDLE
                        }
                        saveCurrentNormalizedPosition()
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
    }

    private fun handleAvatarZoneTap(zone: com.example.model.YunaTouchZone) {
        val av = avatarView ?: return
        isWalking = false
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

    private fun showSpeechBubble(text: String) {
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
                openMainApp(openVoice = false)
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
        handler.postDelayed(hideBubbleRunnable, BUBBLE_TIMEOUT_MS)
    }

    private fun showActionMenu() {
        removeMenuView()
        removeBubbleView()
        val avParams = avatarParams ?: return
        val sleeping = FloatingYunaStateHolder.state.value.isSleeping
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.argb(246, 36, 30, 52))
                setStroke(dp(1f), Color.argb(110, 198, 178, 255))
            }
        }
        val items = listOf(
            getString(R.string.radial_talk) to { openMainApp(openVoice = true) },
            getString(if (sleeping) R.string.radial_wake else R.string.radial_sleep) to {
                val next = !FloatingYunaStateHolder.state.value.isSleeping
                FloatingYunaStateHolder.update { it.copy(isSleeping = next) }
                avatarView?.pose = if (next) YunaCompanionPose.SLEEPING else YunaCompanionPose.SITTING
                avatarView?.expression = if (next) YunaExpression.SLEEPY else YunaExpression.IDLE
                isWalking = false
            },
            "Open Yuna" to { openMainApp(openVoice = false) },
            getString(R.string.floating_action_hide) to {
                isHidden = true
                FloatingYunaStateHolder.update { it.copy(isHidden = true) }
                avatarView?.visibility = View.GONE
                updateNotification()
            },
            getString(R.string.floating_action_close) to {
                FloatingYunaStateHolder.update { it.copy(isRunning = false, isHidden = false) }
                stopForegroundCompat()
                stopSelf()
            }
        )
        items.forEach { (label, action) ->
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setPadding(dp(14f), dp(10f), dp(18f), dp(10f))
                setOnClickListener {
                    removeMenuView()
                    action()
                }
            }
            container.addView(tv)
        }
        container.measure(
            View.MeasureSpec.makeMeasureSpec(dp(180f), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val mw = container.measuredWidth.coerceAtLeast(dp(120f))
        val mh = container.measuredHeight.coerceAtLeast(dp(100f))
        val targetX = if (avParams.x > currentScreenW / 2) {
            (avParams.x - mw - dp(6f)).coerceAtLeast(dp(6f))
        } else {
            (avParams.x + avParams.width + dp(6f)).coerceAtMost((currentScreenW - mw - dp(6f)).coerceAtLeast(dp(6f)))
        }
        val targetY = avParams.y.coerceIn(dp(24f), (currentScreenH - mh - dp(24f)).coerceAtLeast(dp(24f)))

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
        menuView = container
        runCatching { windowManager.addView(container, lp) }
    }

    private fun applyOverlayStyleFromState() {
        val av = avatarView ?: return
        val lp = avatarParams ?: return
        val snap = FloatingYunaStateHolder.state.value
        val nextH = computeAvatarHeightPx(snap.sizeScale)
        val nextW = (nextH * (2f / 3f)).roundToInt().coerceAtLeast(dp(56f))
        av.outfit = snap.outfit
        av.spriteOpacity = snap.opacity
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

    private fun openMainApp(openVoice: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openVoice) {
                putExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, true)
            }
        }
        runCatching { startActivity(intent) }
    }

    private fun computeAvatarHeightPx(sizeScale: Float): Int =
        dp(BASE_HEIGHT_DP * sizeScale.coerceIn(0.6f, 1.4f)).coerceAtLeast(dp(84f))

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
        avatarView?.let {
            runCatching { windowManager.removeView(it) }
            it.releaseBitmaps()
        }
        avatarView = null
        avatarParams = null
        FloatingYunaStateHolder.update { it.copy(isRunning = false, isHidden = false) }
        serviceScope.cancel()
        super.onDestroy()
    }
}
