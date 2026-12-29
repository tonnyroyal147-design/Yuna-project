package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import com.example.R
import com.example.animation.YunaAnimFrameLoader
import com.example.animation.YunaProceduralMotion
import com.example.model.YunaAnimationSet
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure transparent overlay view drawing ONLY Yuna's transparent RGBA character frames
 * (no card, no box, no background fill, no glow circle, no shadow oval).
 * Loads only ONE WebP animation set at a time via [YunaAnimFrameLoader] and frees it when switching
 * or detaching, with smooth 160ms crossfades, breathing, blinking, squash & stretch, and music dances.
 */
class FloatingYunaView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val crossfadePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 62, 43, 86)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val lidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 252, 233, 230)
        style = Paint.Style.FILL
    }
    private val blinkPath = Path()
    private val dstRect = RectF()
    private val frameLoader = YunaAnimFrameLoader(context.assets)

    private var nonSignatureResId: Int? = null
    private var nonSignatureBitmap: Bitmap? = null

    private var activeAnimSet: YunaAnimationSet? = null
    private var animSetStartMs: Long = SystemClock.uptimeMillis()
    private var lastFrameIndex: Int = 0
    private var transitionSnapshot: Bitmap? = null
    private var crossfadeStartMs: Long = 0L
    private var squashStartMs: Long = 0L

    private val animHandler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            invalidate()
            animHandler.postDelayed(this, 32L)
        }
    }

    var outfit: YunaOutfit = YunaOutfit.SIGNATURE
        set(value) {
            if (field != value) {
                field = value
                if (value != YunaOutfit.SIGNATURE) {
                    frameLoader.release()
                    activeAnimSet = null
                } else {
                    recycleNonSignatureBitmap()
                }
                triggerSquash()
                invalidate()
            }
        }

    var pose: YunaCompanionPose = YunaCompanionPose.SITTING
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var motionState: FloatingMotionState = FloatingMotionState.SIT
        set(value) {
            if (field != value) {
                val landed = field == FloatingMotionState.JUMP || field == FloatingMotionState.FALL
                field = value
                if (landed && value == FloatingMotionState.SIT) {
                    triggerSquash()
                }
                invalidate()
            }
        }

    var expression: YunaExpression = YunaExpression.IDLE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var activeReaction: YunaAnimationSet? = null
        set(value) {
            if (field != value) {
                field = value
                triggerSquash()
                invalidate()
            }
        }

    var isMusicDancing: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var isFastStride: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var walkFrame: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var facingRight: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var spriteOpacity: Float = 1.0f
        set(value) {
            val clamped = value.coerceIn(0.35f, 1.0f)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    var tiltDeg: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var chibiMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        setWillNotDraw(false)
    }

    fun triggerSquash() {
        squashStartMs = SystemClock.uptimeMillis()
    }

    val loadedAnimationSetCount: Int get() = frameLoader.loadedSetCount
    val activeFrameBitmapCount: Int get() = frameLoader.activeBitmapCount
    val currentAnimationSet: YunaAnimationSet? get() = activeAnimSet

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimTicker()
    }

    override fun onDetachedFromWindow() {
        stopAnimTicker()
        releaseBitmaps()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            startAnimTicker()
        } else {
            stopAnimTicker()
        }
    }

    private fun startAnimTicker() {
        animHandler.removeCallbacks(tickRunnable)
        if (isAttachedToWindow && visibility == VISIBLE) {
            animHandler.post(tickRunnable)
        }
    }

    private fun stopAnimTicker() {
        animHandler.removeCallbacks(tickRunnable)
    }

    internal fun resolveTargetSet(nowMs: Long = SystemClock.uptimeMillis()): YunaAnimationSet? {
        if (outfit != YunaOutfit.SIGNATURE) return null
        if (pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG || motionState == FloatingMotionState.FALL) {
            return null
        }
        return when {
            pose == YunaCompanionPose.SLEEPING || expression == YunaExpression.SLEEPY -> YunaAnimationSet.SLEEPY
            motionState == FloatingMotionState.CLIMB -> YunaAnimationSet.CLIMB
            motionState == FloatingMotionState.JUMP -> YunaAnimationSet.JUMP
            pose == YunaCompanionPose.WALKING || motionState == FloatingMotionState.WALK ->
                if (isFastStride) YunaAnimationSet.RUN else YunaAnimationSet.WALK
            activeReaction != null -> activeReaction
            expression == YunaExpression.SURPRISED -> YunaAnimationSet.SURPRISED
            expression == YunaExpression.TALKING -> YunaAnimationSet.NOD
            pose == YunaCompanionPose.WAVING || motionState == FloatingMotionState.PEEK -> YunaAnimationSet.WAVE
            pose == YunaCompanionPose.CHEERING -> YunaAnimationSet.CLAP
            isMusicDancing -> YunaAnimationSet.danceForClockSeconds(nowMs / 1000f)
            pose == YunaCompanionPose.SITTING || motionState == FloatingMotionState.SIT -> YunaAnimationSet.SIT
            expression == YunaExpression.HAPPY -> YunaAnimationSet.HAPPY
            else -> YunaAnimationSet.STAND
        }
    }

    private fun resolveNonSignatureRes(): Int {
        if (outfit == YunaOutfit.SIGNATURE) return R.drawable.yuna_pose_dangling
        return when {
            pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG || motionState == FloatingMotionState.FALL || expression == YunaExpression.SURPRISED ->
                outfit.surprisedRes
            pose == YunaCompanionPose.SLEEPING || expression == YunaExpression.SLEEPY ->
                outfit.sleepyRes
            pose == YunaCompanionPose.CHEERING || pose == YunaCompanionPose.WAVING || motionState == FloatingMotionState.JUMP || motionState == FloatingMotionState.PEEK || expression == YunaExpression.HAPPY || isMusicDancing ->
                outfit.happyRes
            expression == YunaExpression.TALKING ->
                outfit.talkingRes
            else -> outfit.previewRes
        }
    }

    private fun bitmapForSingleRes(resId: Int): Bitmap? {
        if (nonSignatureResId == resId) {
            nonSignatureBitmap?.takeIf { !it.isRecycled }?.let { return it }
        }
        recycleNonSignatureBitmap()
        val decoded = BitmapFactory.decodeResource(resources, resId) ?: return null
        nonSignatureResId = resId
        nonSignatureBitmap = decoded
        return decoded
    }

    private fun recycleNonSignatureBitmap() {
        nonSignatureBitmap?.let { if (!it.isRecycled) it.recycle() }
        nonSignatureBitmap = null
        nonSignatureResId = null
    }

    private fun recycleTransitionSnapshot() {
        transitionSnapshot?.let { if (!it.isRecycled) it.recycle() }
        transitionSnapshot = null
    }

    override fun onDraw(canvas: Canvas) {
        val nowMs = SystemClock.uptimeMillis()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val nextSet = resolveTargetSet(nowMs)
        val bmp: Bitmap?
        var supportsBlink = false

        if (nextSet != null) {
            recycleNonSignatureBitmap()
            if (activeAnimSet != nextSet) {
                val prevSet = activeAnimSet
                val snap = if (prevSet != null) {
                    frameLoader.copyFrameSnapshot(prevSet, lastFrameIndex)
                } else {
                    null
                }
                recycleTransitionSnapshot()
                transitionSnapshot = snap
                crossfadeStartMs = nowMs
                activeAnimSet = nextSet
                animSetStartMs = nowMs
                lastFrameIndex = 0
                triggerSquash()
            }
            val frameIdx = YunaProceduralMotion.frameIndexForElapsed(nowMs - animSetStartMs, nextSet)
            lastFrameIndex = frameIdx
            bmp = frameLoader.getFrame(nextSet, frameIdx)
            supportsBlink = nextSet.supportsBlink
        } else {
            val prevSet = activeAnimSet
            if (prevSet != null) {
                val snap = frameLoader.copyFrameSnapshot(prevSet, lastFrameIndex)
                recycleTransitionSnapshot()
                transitionSnapshot = snap
                crossfadeStartMs = nowMs
                activeAnimSet = null
                frameLoader.release()
            }
            bmp = bitmapForSingleRes(resolveNonSignatureRes())
        }

        if (bmp == null || bmp.isRecycled) return

        val cfProgress = if (transitionSnapshot != null) {
            YunaProceduralMotion.crossfadeProgress(nowMs - crossfadeStartMs)
        } else {
            1f
        }
        if (cfProgress >= 1f && transitionSnapshot != null) {
            recycleTransitionSnapshot()
        }

        val scale = min(w / bmp.width.toFloat(), h / bmp.height.toFloat())
        val baseW = bmp.width * scale
        val baseH = bmp.height * scale
        val drawW = if (chibiMode) min(w, baseW * 1.04f) else baseW
        val drawH = if (chibiMode) baseH * 0.92f else baseH
        val left = (w - drawW) / 2f
        val top = h - drawH
        dstRect.set(left, top, left + drawW, top + drawH)

        val timeSec = nowMs / 1000f
        val (breathSx, breathSy) = YunaProceduralMotion.breathingOffset(timeSec, 0.25f)
        val squashElapsed = nowMs - squashStartMs
        val squashDelta = if (squashElapsed in 0L..240L) {
            val norm = squashElapsed / 240f
            (-0.06f * kotlin.math.sin(norm * Math.PI * 1.5)).toFloat()
        } else 0f
        val (squashSx, squashSy) = YunaProceduralMotion.squashStretchScale(squashDelta)

        val masterAlpha = (spriteOpacity * 255f).roundToInt().coerceIn(80, 255)
        val save = canvas.save()
        val cx = w / 2f
        val isHanging = pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG
        val pivotY = if (isHanging) h * 0.14f else top + drawH * YunaAnimationSet.GROUNDED_FOOT_Y_FRACTION
        val climbTilt = if (motionState == FloatingMotionState.CLIMB) {
            if (facingRight) 8f else -8f
        } else 0f
        val effectiveTilt = (tiltDeg + climbTilt).coerceIn(-20f, 20f)
        if (effectiveTilt != 0f) {
            canvas.rotate(effectiveTilt, cx, pivotY)
        }
        canvas.scale(breathSx * squashSx, breathSy * squashSy, cx, pivotY)

        val shouldFlip = !facingRight && (
            motionState == FloatingMotionState.WALK ||
                motionState == FloatingMotionState.CLIMB ||
                motionState == FloatingMotionState.PEEK ||
                pose == YunaCompanionPose.WALKING
            )
        if (shouldFlip) {
            canvas.scale(-1f, 1f, cx, h / 2f)
        }

        transitionSnapshot?.let { snap ->
            if (!snap.isRecycled && cfProgress < 1f) {
                crossfadePaint.alpha = (masterAlpha * (1f - cfProgress)).roundToInt().coerceIn(0, 255)
                canvas.drawBitmap(snap, null, dstRect, crossfadePaint)
            }
        }

        paint.alpha = (masterAlpha * cfProgress).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, null, dstRect, paint)

        val blink = YunaProceduralMotion.blinkClosureAt(
            timeSec = timeSec,
            supportsBlink = supportsBlink && !isHanging && motionState != FloatingMotionState.WALK
        )
        if (blink > 0.08f) {
            val eyeY = top + drawH * 0.171f
            val leftCx = left + drawW * 0.450f
            val rightCx = left + drawW * 0.550f
            val eyeHalfW = drawW * 0.036f
            val lidH = drawH * 0.020f * blink
            lidPaint.alpha = (masterAlpha * 0.72f * blink).roundToInt().coerceIn(0, 220)
            lashPaint.alpha = (masterAlpha * 0.80f * blink).roundToInt().coerceIn(0, 235)
            lashPaint.strokeWidth = (drawW * 0.011f).coerceAtLeast(1.6f)
            listOf(leftCx, rightCx).forEach { ecx ->
                canvas.drawOval(ecx - eyeHalfW, eyeY - lidH * 0.65f, ecx + eyeHalfW, eyeY + lidH * 0.65f, lidPaint)
                blinkPath.reset()
                blinkPath.moveTo(ecx - eyeHalfW, eyeY)
                blinkPath.quadTo(ecx, eyeY + lidH * 0.7f, ecx + eyeHalfW, eyeY)
                canvas.drawPath(blinkPath, lashPaint)
            }
        }

        canvas.restoreToCount(save)
    }

    fun releaseBitmaps() {
        stopAnimTicker()
        recycleTransitionSnapshot()
        recycleNonSignatureBitmap()
        frameLoader.release()
        activeAnimSet = null
    }
}
