package com.example.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.OnDeviceLiteRtRepository
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainRouter
import com.example.model.AiFeatureCapability
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
import com.example.model.YunaMemory
import com.example.wake.DeviceActionExecutor
import com.example.wake.LockScreenGuard
import com.example.wake.OfflineCommandRouter
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin sizing and anchor geometry for floating Yuna.
 */
object FloatingOverlayGeometry {
    const val BASE_HEIGHT_DP = 148f
    const val NORMAL_ASPECT = 2f / 3f
    const val CHIBI_HEIGHT_FACTOR = 0.78f
    const val CHIBI_ASPECT = 0.76f
    const val KEYBOARD_SIZE_DP = 48f

    fun computeAvatarSizePx(
        sizeScale: Float,
        chibiMode: Boolean,
        density: Float
    ): Pair<Int, Int> {
        val safeScale = sizeScale.coerceIn(0.6f, 1.4f)
        val safeDensity = density.coerceAtLeast(0.5f)
        val heightFactor = if (chibiMode) CHIBI_HEIGHT_FACTOR else 1.0f
        val aspect = if (chibiMode) CHIBI_ASPECT else NORMAL_ASPECT
        val minHeightPx = (68f * safeDensity).roundToInt()
        val minWidthPx = (52f * safeDensity).roundToInt()
        val heightPx = (BASE_HEIGHT_DP * safeScale * heightFactor * safeDensity).roundToInt()
            .coerceAtLeast(minHeightPx)
        val widthPx = (heightPx * aspect).roundToInt().coerceAtLeast(minWidthPx)
        return widthPx to heightPx
    }

    fun computeKeyboardAnchor(
        avatarX: Int,
        avatarY: Int,
        avatarW: Int,
        avatarH: Int,
        buttonSizePx: Int,
        gapPx: Int,
        screenW: Int,
        screenH: Int,
        marginPx: Int
    ): Pair<Int, Int> {
        val placeLeft = avatarX + avatarW / 2 > screenW / 2
        val rawX = if (placeLeft) {
            avatarX - buttonSizePx - gapPx
        } else {
            avatarX + avatarW + gapPx
        }
        val rawY = avatarY + avatarH - buttonSizePx
        val maxX = (screenW - buttonSizePx - marginPx).coerceAtLeast(marginPx)
        val maxY = (screenH - buttonSizePx - marginPx).coerceAtLeast(marginPx)
        return rawX.coerceIn(marginPx, maxX) to rawY.coerceIn(marginPx, maxY)
    }
}

data class YunaBallSnapResult(
    val onRightEdge: Boolean,
    val x: Int,
    val y: Int,
    val yFraction: Float
)

/**
 * Pure Kotlin geometry for the polished Yuna Ball:
 * - Snaps to nearest left or right edge after drag and persists vertical fraction.
 * - Tucks halfway into the snapped edge at 50% opacity after 3s idle.
 * - Fans out 4 labelled actions (Mic, Look, Hide, Close) inward toward the screen center.
 */
object YunaBallGeometry {
    const val BALL_SIZE_DP = 58f
    const val IDLE_TUCK_DELAY_MS = 3_000L
    const val IDLE_TUCK_ALPHA = 0.5f

    fun snapToNearestEdge(
        currentX: Int,
        currentY: Int,
        ballSizePx: Int,
        screenW: Int,
        screenH: Int,
        edgeMarginPx: Int,
        topBottomMarginPx: Int
    ): YunaBallSnapResult {
        val centerX = currentX + ballSizePx / 2
        val onRightEdge = centerX >= screenW / 2
        val maxX = (screenW - ballSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val snappedX = if (onRightEdge) maxX else edgeMarginPx
        val minY = topBottomMarginPx.coerceAtLeast(0)
        val maxY = (screenH - ballSizePx - topBottomMarginPx).coerceAtLeast(minY)
        val clampedY = currentY.coerceIn(minY, maxY)
        val span = (maxY - minY).coerceAtLeast(1)
        val yFraction = ((clampedY - minY).toFloat() / span).coerceIn(0f, 1f)
        return YunaBallSnapResult(
            onRightEdge = onRightEdge,
            x = snappedX,
            y = clampedY,
            yFraction = yFraction
        )
    }

    fun computeAnchoredPosition(
        onRightEdge: Boolean,
        yFraction: Float,
        tucked: Boolean,
        ballSizePx: Int,
        screenW: Int,
        screenH: Int,
        edgeMarginPx: Int,
        topBottomMarginPx: Int
    ): Pair<Int, Int> {
        val minY = topBottomMarginPx.coerceAtLeast(0)
        val maxY = (screenH - ballSizePx - topBottomMarginPx).coerceAtLeast(minY)
        val y = (minY + yFraction.coerceIn(0f, 1f) * (maxY - minY)).roundToInt().coerceIn(minY, maxY)
        val x = if (tucked) {
            if (onRightEdge) {
                screenW - (ballSizePx / 2)
            } else {
                -(ballSizePx / 2)
            }
        } else {
            if (onRightEdge) {
                (screenW - ballSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
            } else {
                edgeMarginPx
            }
        }
        return x to y
    }

    fun computeFanOutLayout(
        ballCenterX: Int,
        ballCenterY: Int,
        onRightEdge: Boolean,
        screenW: Int,
        screenH: Int,
        itemCount: Int,
        radiusPx: Int,
        itemSizePx: Int,
        edgeMarginPx: Int
    ): RadialLayoutResult {
        val pad = edgeMarginPx.coerceAtLeast(4)
        val maxItemCoordW = (screenW - itemSizePx).coerceAtLeast(0)
        val maxItemCoordH = (screenH - itemSizePx).coerceAtLeast(0)

        val itemScreenPositions = if (itemCount <= 0) {
            emptyList()
        } else {
            // Fan strictly inward toward the screen center (leftward if anchored right, rightward if anchored left)
            val startDeg = if (onRightEdge) 114.0 else -66.0
            val endDeg = if (onRightEdge) 246.0 else 66.0
            List(itemCount) { idx ->
                val frac = if (itemCount == 1) 0.5 else idx.toDouble() / (itemCount - 1)
                val angleRad = Math.toRadians(startDeg + (endDeg - startDeg) * frac)
                val ix = (ballCenterX + cos(angleRad) * radiusPx - itemSizePx / 2.0)
                    .roundToInt()
                    .coerceIn(pad.coerceAtMost(maxItemCoordW), (maxItemCoordW - pad).coerceAtLeast(0))
                val iy = (ballCenterY + sin(angleRad) * radiusPx - itemSizePx / 2.0)
                    .roundToInt()
                    .coerceIn(pad.coerceAtMost(maxItemCoordH), (maxItemCoordH - pad).coerceAtLeast(0))
                ix to iy
            }
        }

        val allXs = itemScreenPositions.map { it.first } + (ballCenterX - itemSizePx / 2).coerceIn(0, maxItemCoordW)
        val allYs = itemScreenPositions.map { it.second } + (ballCenterY - itemSizePx / 2).coerceIn(0, maxItemCoordH)
        val minLeft = ((allXs.minOrNull() ?: 0) - pad).coerceAtLeast(0)
        val minTop = ((allYs.minOrNull() ?: 0) - pad).coerceAtLeast(0)
        val maxRight = ((allXs.maxOrNull() ?: 0) + itemSizePx + pad).coerceAtMost(screenW)
        val maxBottom = ((allYs.maxOrNull() ?: 0) + itemSizePx + pad).coerceAtMost(screenH)

        val winSize = maxOf(
            maxRight - minLeft,
            maxBottom - minTop,
            itemSizePx * 2
        ).coerceAtMost(minOf(screenW, screenH).coerceAtLeast(itemSizePx * 2))

        val winX = minLeft.coerceIn(0, (screenW - winSize).coerceAtLeast(0))
        val winY = minTop.coerceIn(0, (screenH - winSize).coerceAtLeast(0))
        val localOffsets = itemScreenPositions.map { (sx, sy) ->
            (sx - winX).coerceIn(0, (winSize - itemSizePx).coerceAtLeast(0)) to
                (sy - winY).coerceIn(0, (winSize - itemSizePx).coerceAtLeast(0))
        }
        val localCenterX = (ballCenterX - winX).coerceIn(itemSizePx / 2, (winSize - itemSizePx / 2).coerceAtLeast(itemSizePx / 2))
        val localCenterY = (ballCenterY - winY).coerceIn(itemSizePx / 2, (winSize - itemSizePx / 2).coerceAtLeast(itemSizePx / 2))

        return RadialLayoutResult(
            windowX = winX,
            windowY = winY,
            windowSizePx = winSize,
            centerX = localCenterX,
            centerY = localCenterY,
            itemOffsets = localOffsets
        )
    }
}

/**
 * Polished circular "Yuna Ball" overlay control:
 * - Features Yuna's face portrait inside a round avatar button (replacing any pencil icon).
 * - Surrounded by a soft neon lavender ring and subtle outer glow.
 * - Includes a compact mini-keyboard badge at the bottom-right corner.
 */
class YunaBallView(
    context: Context,
    contentDesc: String,
    onClick: (() -> Unit)? = null
) : View(context) {

    private val faceBitmap: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.yuna_expr_idle)
    private val circlePath = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val badgeRect = RectF()
    private val keyRect = RectF()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val innerHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(115, 255, 255, 255)
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(245, 36, 24, 62)
    }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#E3C7FF")
    }
    private val badgeKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F5EBFF")
    }
    private var lastGlowSize = 0

    init {
        setBackgroundColor(Color.TRANSPARENT)
        contentDescription = contentDesc
        isClickable = true
        isFocusable = true
        foreground = RippleDrawable(
            ColorStateList.valueOf(Color.argb(80, 232, 204, 255)),
            null,
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        )
        if (onClick != null) {
            setOnClickListener { onClick() }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) / 2f
        val avatarR = (outerR - dp(4.2f)).coerceAtLeast(outerR * 0.78f)
        val ringStroke = dp(2.4f)

        if (lastGlowSize != width) {
            lastGlowSize = width
            glowPaint.shader = RadialGradient(
                cx,
                cy,
                outerR,
                intArrayOf(
                    Color.argb(165, 194, 138, 255),
                    Color.argb(95, 178, 114, 255),
                    Color.argb(0, 178, 114, 255)
                ),
                floatArrayOf(0.68f, 0.86f, 1.0f),
                Shader.TileMode.CLAMP
            )
            backdropPaint.shader = RadialGradient(
                cx,
                cy - avatarR * 0.2f,
                avatarR,
                intArrayOf(Color.parseColor("#44316B"), Color.parseColor("#21163A")),
                null,
                Shader.TileMode.CLAMP
            )
            ringPaint.shader = SweepGradient(
                cx,
                cy,
                intArrayOf(
                    Color.parseColor("#F0DCFF"),
                    Color.parseColor("#C284FF"),
                    Color.parseColor("#9B5CFF"),
                    Color.parseColor("#DFC0FF"),
                    Color.parseColor("#F0DCFF")
                ),
                null
            )
            val m = Matrix()
            m.postRotate(-35f, cx, cy)
            ringPaint.shader.setLocalMatrix(m)
        }

        // 1. Soft neon lavender outer glow
        canvas.drawCircle(cx, cy, outerR, glowPaint)

        // 2. Twilight backdrop + circularly masked Yuna face portrait
        canvas.drawCircle(cx, cy, avatarR, backdropPaint)
        faceBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            val save = canvas.save()
            circlePath.reset()
            circlePath.addCircle(cx, cy, avatarR - dp(0.6f), Path.Direction.CW)
            canvas.clipPath(circlePath)

            // Crop tightly on Yuna's face, eyes, smile, and star hairclip
            val bw = bmp.width
            val bh = bmp.height
            srcRect.set(
                (bw * 0.19f).roundToInt(),
                (bh * 0.04f).roundToInt(),
                (bw * 0.81f).roundToInt(),
                (bh * 0.62f).roundToInt()
            )
            dstRect.set(cx - avatarR, cy - avatarR, cx + avatarR, cy + avatarR)
            canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)
            canvas.restoreToCount(save)
        }

        // 3. Soft neon lavender ring + inner rim highlight
        ringPaint.strokeWidth = ringStroke
        canvas.drawCircle(cx, cy, avatarR, ringPaint)
        innerHighlightPaint.strokeWidth = dp(0.8f)
        canvas.drawCircle(cx, cy, (avatarR - ringStroke * 0.65f).coerceAtLeast(1f), innerHighlightPaint)

        // 4. Compact mini-keyboard badge on the bottom-right rim
        val badgeSize = dp(18.5f)
        val badgeR = badgeSize / 2f
        val bx = w - badgeR - dp(1.5f)
        val by = h - badgeR - dp(1.5f)
        canvas.drawCircle(bx, by, badgeR, badgeBgPaint)
        badgeBorderPaint.strokeWidth = dp(1.2f)
        canvas.drawCircle(bx, by, badgeR - dp(0.5f), badgeBorderPaint)

        // Vector keyboard keycaps inside the badge
        val kbW = badgeSize * 0.56f
        val kbH = badgeSize * 0.38f
        val kbL = bx - kbW / 2f
        val kbT = by - kbH / 2f
        badgeRect.set(kbL, kbT, kbL + kbW, kbT + kbH)
        val keyW = kbW / 4.4f
        val keyH = kbH / 3.4f
        val gapX = (kbW - keyW * 3f) / 4f
        val gapY = (kbH - keyH * 2f) / 3f
        for (col in 0..2) {
            val kx = kbL + gapX + col * (keyW + gapX)
            keyRect.set(kx, kbT + gapY, kx + keyW, kbT + gapY + keyH)
            canvas.drawRoundRect(keyRect, dp(0.6f), dp(0.6f), badgeKeyPaint)
        }
        // Spacebar row
        keyRect.set(
            kbL + gapX * 1.4f,
            kbT + gapY * 2f + keyH,
            kbL + kbW - gapX * 1.4f,
            kbT + kbH - gapY * 0.7f
        )
        canvas.drawRoundRect(keyRect, dp(0.6f), dp(0.6f), badgeKeyPaint)
    }

    fun releaseBitmap() {
        if (faceBitmap != null && !faceBitmap.isRecycled) {
            faceBitmap.recycle()
        }
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}

typealias FloatingKeyboardButtonView = YunaBallView

/**
 * Full-screen transparent container around [FloatingChatInputBar] so tapping anywhere outside
 * the typing box (or pressing Back) cleanly closes it while leaving the soft keyboard usable.
 */
class FloatingChatOverlayContainer(
    context: Context,
    val bar: FloatingChatInputBar,
    private val onDismissOutside: () -> Unit
) : FrameLayout(context) {

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
        isFocusableInTouchMode = true

        val barParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            val horiz = dp(12f)
            val bot = dp(14f)
            setMargins(horiz, dp(16f), horiz, bot)
        }
        bar.setOnTouchListener { _, _ -> true }
        addView(bar, barParams)

        setOnClickListener { onDismissOutside() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onDismissOutside()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}

/**
 * Compact floating input bar for typing to Yuna directly over another app.
 */
class FloatingChatInputBar(
    context: Context,
    hint: String,
    sendCd: String,
    closeCd: String,
    onSend: (String) -> Unit,
    onClose: () -> Unit
) : LinearLayout(context) {

    val input: EditText

    init {
        orientation = VERTICAL
        setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22f).toFloat()
            setColor(Color.argb(246, 38, 30, 56))
            setStroke(dp(1.2f), Color.argb(175, 214, 184, 255))
        }

        if (ScreenFrameHolder.isSharing.value || ScreenFrameHolder.hasFrame.value) {
            val chipRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                setPadding(dp(6f), dp(2f), dp(6f), dp(6f))
            }
            val chips = listOf(
                "✨ What's on screen?",
                "📄 Summarize page",
                "🔍 Explain this"
            )
            chips.forEach { chipText ->
                val tv = TextView(context).apply {
                    text = chipText
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(Color.argb(240, 230, 215, 255))
                    setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12f).toFloat()
                        setColor(Color.argb(90, 134, 96, 224))
                        setStroke(dp(0.8f), Color.argb(120, 214, 184, 255))
                    }
                    isClickable = true
                    setOnClickListener {
                        val prompt = chipText.substringAfter(" ")
                        onSend(prompt)
                    }
                }
                chipRow.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6f)
                })
            }
            addView(chipRow)
        }

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        input = EditText(context).apply {
            this.hint = hint
            setHintTextColor(Color.argb(175, 220, 210, 240))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = null
            maxLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit(onSend)
                    true
                } else {
                    false
                }
            }
        }
        row.addView(input, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4f)
            marginEnd = dp(4f)
        })

        val btnSize = dp(48f)
        val sendBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_send)
            setColorFilter(Color.WHITE)
            contentDescription = sendCd
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = circleRipple(Color.argb(245, 134, 96, 224))
            setOnClickListener { submit(onSend) }
        }
        row.addView(sendBtn, LayoutParams(btnSize, btnSize))

        val closeBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.argb(225, 240, 232, 255))
            contentDescription = closeCd
            setPadding(dp(13f), dp(13f), dp(13f), dp(13f))
            background = circleRipple(Color.argb(80, 255, 255, 255))
            setOnClickListener { onClose() }
        }
        row.addView(closeBtn, LayoutParams(btnSize, btnSize).apply {
            marginStart = dp(2f)
        })

        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun submit(onSend: (String) -> Unit) {
        val text = input.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            input.setText("")
            onSend(text)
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
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(90, 255, 255, 255)),
            oval,
            mask
        )
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}

/**
 * Handles messages typed directly into floating Yuna's inline keyboard bar over other apps.
 * Reuses offline commands, on-device LiteRT-LM, and configured provider routing with zero
 * silent cloud fallbacks.
 */
object FloatingQuickReplyRouter {
    suspend fun reply(
        context: Context,
        message: String,
        prefsRepo: YunaPreferencesRepository,
        aiKeyStore: AiKeyStore,
        aiClient: AiProviderClient,
        aiRepo: YunaAiRepository,
        isLockedOverride: Boolean? = null
    ): String {
        val isLocked = isLockedOverride ?: DeviceActionExecutor.isDeviceLocked(context)
        if (isLocked) {
            LockScreenGuard.classify(message)?.let { blocked ->
                return "${blocked.userMessage}\n— On-device · Lock screen guard"
            }
        }

        Skydive.handle(context, message, isLocked)?.let { return "$it\n— Hands mode" }

        val offlineCmd = OfflineCommandRouter.parse(message)
        if (offlineCmd != null) {
            val out = DeviceActionExecutor.executeOffline(
                context = context,
                command = offlineCmd,
                prefsRepo = prefsRepo,
                isLocked = isLocked
            )
            return "$out\n— On-device · Local command"
        }

        val stored = prefsRepo.storedData.first()
        val safeMemory = if (isLocked) YunaMemory() else stored.memory
        val safeHistory = if (isLocked) emptyList() else stored.messages.takeLast(6)
        val aiModels = stored.aiModels
        val isOnline = DeviceActionExecutor.isOnline(context)
        fun route(withImage: Boolean) = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = isOnline,
            startedOfflineInAuto = stored.startedOfflineInAuto,
            hasImageAttachment = withImage,
            requestedCapabilities = if (withImage) listOf(AiFeatureCapability.IMAGES) else emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )

        // While I am sharing, a typed message carries the latest screen frame (never when locked).
        var frame = if (!isLocked && ScreenFrameHolder.isSharing.value) {
            runCatching { ScreenFrameHolder.getLatestFrameCopy() }.getOrNull()
        } else {
            null
        }
        var screenNote = ""
        var decision = route(withImage = frame != null)
        if (frame != null && decision !is BrainRouteDecision.ExecuteCloud) {
            frame?.let { if (!it.isRecycled) it.recycle() }
            frame = null
            decision = route(withImage = false)
            screenNote = "\n(I couldn't use your screen with the current model or mode.)"
        }

        try {
            return when (decision) {
                is BrainRouteDecision.Blocked -> decision.message
                is BrainRouteDecision.AskOnlineConfirmation -> {
                    if (decision.startedOfflineWarning) {
                        "This chat started offline — open Yuna to confirm before sending online."
                    } else {
                        "Quick chat is on-device — open Yuna to approve sending online."
                    }
                }
                is BrainRouteDecision.AskGeminiFallback -> {
                    "That request needs Gemini features — open Yuna to approve."
                }
                is BrainRouteDecision.ExecuteOnDevice -> {
                    val modelPath = aiModels.onDevice.filePath
                    val localRepo = OnDeviceLiteRtRepository(context.applicationContext)
                    if (!localRepo.hasExistingModel(modelPath)) {
                        return "No on-device model imported yet. Open AI Models in Yuna to add a .litertlm file."
                    }
                    if (decision.markStartedOffline) {
                        prefsRepo.saveStartedOfflineInAuto(true)
                    }
                    try {
                        val raw = localRepo.streamReply(
                            modelPath = modelPath,
                            mode = stored.selectedMode,
                            memory = safeMemory,
                            history = if (isLocked) emptyList() else safeHistory.takeLast(4),
                            userMessage = message,
                            onPartial = {}
                        )
                        val clean = aiRepo.parseReplyTags(raw).cleanText.ifBlank {
                            "I didn't get a reply. Try again in a moment."
                        }
                        val badge = AiBrainRouter.formatModelBadge(
                            context.getString(AiProvider.ON_DEVICE.labelRes),
                            aiModels.onDevice.fileName.ifBlank { AiProvider.ON_DEVICE.defaultQuickModel }
                        )
                        "$clean$screenNote\n— $badge"
                    } catch (_: Exception) {
                        "I couldn't run your on-device model right now. Open Yuna to check it."
                    } finally {
                        localRepo.unloadBlocking()
                    }
                }
                is BrainRouteDecision.ExecuteCloud -> {
                    val provider = decision.provider
                    val model = decision.modelName
                    runCatching {
                        val (raw, actualModel) = if (provider == AiProvider.GEMINI && !aiKeyStore.hasKey(AiProvider.GEMINI)) {
                            val res = aiRepo.streamReplyWithModel(
                                history = safeHistory,
                                userMessage = message,
                                mode = stored.selectedMode,
                                memory = safeMemory,
                                screenFrame = frame,
                                onPartial = {}
                            )
                            res.rawText to res.usedModel
                        } else {
                            val key = aiKeyStore.getKey(provider).orEmpty()
                            if (key.isBlank()) {
                                return "No API key saved for ${context.getString(provider.labelRes)}. Open AI Models in Yuna to add one."
                            }
                            val out = aiClient.generateReply(
                                provider = provider,
                                rawBaseUrl = aiModels.effectiveBaseUrl(provider),
                                modelName = model,
                                apiKey = key,
                                mode = stored.selectedMode,
                                memory = safeMemory,
                                history = safeHistory,
                                userMessage = message,
                                screenFrame = frame
                            )
                            out to model
                        }
                        val clean = aiRepo.parseReplyTags(raw).cleanText
                        if (clean.isBlank()) {
                            "I didn't get a reply. Try again."
                        } else {
                            val badge = AiBrainRouter.formatModelBadge(
                                context.getString(provider.labelRes),
                                actualModel
                            )
                            "$clean$screenNote\n— $badge"
                        }
                    }.getOrElse {
                        "Couldn't reach ${context.getString(provider.labelRes)} right now."
                    }
                }
            }
        } finally {
            frame?.let { if (!it.isRecycled) it.recycle() }
        }
    }
}
