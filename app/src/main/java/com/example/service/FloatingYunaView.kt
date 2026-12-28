package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.example.R
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure transparent overlay view that draws ONLY Yuna's RGBA sprite bitmap.
 * No card, no box, no background fill, no glow circle, no shadow oval, and no stars.
 * Renders matching transparent-background frames for WALK, CLIMB, HANG, JUMP, FALL, SIT, and PEEK.
 */
class FloatingYunaView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dstRect = RectF()
    private val bitmapCache = mutableMapOf<Int, Bitmap>()

    var outfit: YunaOutfit = YunaOutfit.SIGNATURE
        set(value) {
            if (field != value) {
                field = value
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
                field = value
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

    private fun resolveDrawableRes(): Int {
        if (outfit == YunaOutfit.SIGNATURE) {
            return when {
                pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG || motionState == FloatingMotionState.FALL ->
                    R.drawable.yuna_pose_dangling
                pose == YunaCompanionPose.SLEEPING || expression == YunaExpression.SLEEPY ->
                    R.drawable.yuna_pose_sleeping
                expression == YunaExpression.SURPRISED ->
                    R.drawable.yuna_body_surprised
                expression == YunaExpression.TALKING ->
                    R.drawable.yuna_body_talking
                pose == YunaCompanionPose.CHEERING || motionState == FloatingMotionState.JUMP ->
                    R.drawable.yuna_pose_cheering
                pose == YunaCompanionPose.WAVING || motionState == FloatingMotionState.PEEK ->
                    R.drawable.yuna_pose_waving
                pose == YunaCompanionPose.WALKING || motionState == FloatingMotionState.WALK || motionState == FloatingMotionState.CLIMB -> {
                    if (walkFrame % 2 == 0) R.drawable.yuna_body_walk1 else R.drawable.yuna_body_walk2
                }
                pose == YunaCompanionPose.SITTING || motionState == FloatingMotionState.SIT ->
                    R.drawable.yuna_pose_sitting
                expression == YunaExpression.HAPPY ->
                    R.drawable.yuna_body_happy
                else -> R.drawable.yuna_body_idle
            }
        }
        return when {
            pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG || motionState == FloatingMotionState.FALL || expression == YunaExpression.SURPRISED ->
                outfit.surprisedRes
            pose == YunaCompanionPose.SLEEPING || expression == YunaExpression.SLEEPY ->
                outfit.sleepyRes
            pose == YunaCompanionPose.CHEERING || pose == YunaCompanionPose.WAVING || motionState == FloatingMotionState.JUMP || motionState == FloatingMotionState.PEEK || expression == YunaExpression.HAPPY ->
                outfit.happyRes
            expression == YunaExpression.TALKING ->
                outfit.talkingRes
            else -> outfit.previewRes
        }
    }

    private fun bitmapFor(resId: Int): Bitmap? {
        bitmapCache[resId]?.let { return it }
        val decoded = BitmapFactory.decodeResource(resources, resId) ?: return null
        bitmapCache[resId] = decoded
        return decoded
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = bitmapFor(resolveDrawableRes()) ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val scale = min(w / bmp.width.toFloat(), h / bmp.height.toFloat())
        val baseW = bmp.width * scale
        val baseH = bmp.height * scale
        val drawW = if (chibiMode) min(w, baseW * 1.04f) else baseW
        val drawH = if (chibiMode) baseH * 0.92f else baseH
        val left = (w - drawW) / 2f
        val top = (h - drawH)
        dstRect.set(left, top, left + drawW, top + drawH)

        paint.alpha = (spriteOpacity * 255f).roundToInt().coerceIn(80, 255)

        val save = canvas.save()
        val cx = w / 2f
        val isHanging = pose == YunaCompanionPose.DANGLING || motionState == FloatingMotionState.HANG
        val pivotY = if (isHanging) h * 0.14f else h * 0.94f
        val climbTilt = if (motionState == FloatingMotionState.CLIMB) {
            if (facingRight) 10f else -10f
        } else 0f
        val effectiveTilt = (tiltDeg + climbTilt).coerceIn(-20f, 20f)
        if (effectiveTilt != 0f) {
            canvas.rotate(effectiveTilt, cx, pivotY)
        }
        val shouldFlip = facingRight && (
            motionState == FloatingMotionState.WALK ||
                motionState == FloatingMotionState.CLIMB ||
                motionState == FloatingMotionState.PEEK ||
                pose == YunaCompanionPose.WALKING
            )
        if (shouldFlip) {
            // Flip sprite horizontally so she faces direction of travel or peeks inward
            canvas.scale(-1f, 1f, cx, h / 2f)
        }
        canvas.drawBitmap(bmp, null, dstRect, paint)
        canvas.restoreToCount(save)
    }

    fun releaseBitmaps() {
        bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
        bitmapCache.clear()
    }
}
