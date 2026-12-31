package com.example.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.FaceDetector
import android.os.SystemClock
import com.example.animation.YunaAnimFrameLoader
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.AvatarMaskState
import com.example.model.YunaAnimationSet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-craft Android Canvas VTuber character renderer used by:
 * 1) RTMP/RTMPS live stream H.264 encoder Surface (Avatar Cam broadcasts — real camera never broadcast),
 * 2) Live Call Avatar Stage & Screen-Share overlay sheet,
 * 3) Floating Call/Stream Avatar Mask preview.
 *
 * All motion (breathing, blinking, lip-sync mouth, voice EQ halo, head tracking) runs locally in RAM.
 */
object AvatarMaskRenderer {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rectTmp = RectF()
    private val pathTmp = Path()

    /**
     * Computes normalized microphone RMS speech amplitude in [0f, 1f] from 16-bit PCM bytes.
     */
    fun computePcmRmsNormalized(pcmBytes: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        val safeLen = length.coerceAtMost(pcmBytes.size)
        var sumSq = 0.0
        var count = 0
        var i = 0
        while (i + 1 < safeLen) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sumSq += sample * sample
            count++
            i += 2
        }
        if (count == 0) return 0f
        val rms = sqrt(sumSq / count)
        // Map typical speech PCM (~450..8500) cleanly to [0..1]
        val normalized = ((rms - 280.0) / 5200.0).toFloat()
        return normalized.coerceIn(0f, 1f)
    }

    /**
     * Lightweight on-device face center/tilt estimation used purely in RAM to puppet the avatar.
     * Raw camera pixels are never displayed, stored, or encoded.
     */
    data class TrackedHeadPose(
        val offsetX: Float,
        val offsetY: Float,
        val tiltDeg: Float,
        val detected: Boolean
    )

    fun estimateHeadPoseFromRgb565Bitmap(bitmap: Bitmap, mirrorX: Boolean = true): TrackedHeadPose {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return TrackedHeadPose(0f, 0f, 0f, false)
        val faces = arrayOfNulls<FaceDetector.Face>(1)
        val detector = FaceDetector(w, h, 1)
        val found = runCatching { detector.findFaces(bitmap, faces) }.getOrDefault(0)
        val face = faces.firstOrNull()
        if (found <= 0 || face == null || face.confidence() < 0.25f) {
            return TrackedHeadPose(0f, 0f, 0f, false)
        }
        val mid = PointF()
        face.getMidPoint(mid)
        val rawNormX = ((mid.x / w.toFloat()) - 0.5f) * 2f
        val normX = (if (mirrorX) -rawNormX else rawNormX).coerceIn(-1f, 1f)
        val normY = (((mid.y / h.toFloat()) - 0.5f) * 2f).coerceIn(-1f, 1f)
        val tilt = (-face.pose(FaceDetector.Face.EULER_Z)).coerceIn(-22f, 22f)
        return TrackedHeadPose(normX, normY, tilt, true)
    }

    fun drawScene(
        canvas: Canvas,
        width: Int,
        height: Int,
        state: AvatarMaskState,
        timeSec: Float,
        yunaFrameLoader: YunaAnimFrameLoader? = null,
        showOverlayBadge: Boolean = false
    ) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val backdrop = state.backdrop
        val persona = state.persona

        // 1. Backdrop
        if (backdrop.isChromaGreen) {
            canvas.drawColor(Color.GREEN)
        } else {
            bgPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                backdrop.topHex.toInt(),
                backdrop.bottomHex.toInt(),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, bgPaint)
            bgPaint.shader = null

            val accent = backdrop.accentHex.toInt()
            // Ambient glow behind stage
            auraPaint.shader = RadialGradient(
                w * 0.5f,
                h * 0.48f,
                min(w, h) * 0.65f,
                intArrayOf(
                    Color.argb(105, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Color.argb(0, Color.red(accent), Color.green(accent), Color.blue(accent))
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.5f, h * 0.48f, min(w, h) * 0.65f, auraPaint)
            auraPaint.shader = null

            // Subtle studio horizon lines
            gridPaint.color = Color.argb(38, Color.red(accent), Color.green(accent), Color.blue(accent))
            val step = min(w, h) / 7f
            var gx = -((timeSec * 18f) % step)
            while (gx < w) {
                canvas.drawLine(gx, h * 0.68f, gx + (gx - w * 0.5f) * 0.35f, h, gridPaint)
                gx += step
            }
            for (row in 1..4) {
                val ry = h * 0.68f + (row / 4f) * (h * 0.32f)
                canvas.drawLine(0f, ry, w, ry, gridPaint)
            }
        }

        // 2. Reactive Voice Ring behind avatar
        val voice = if (state.voiceLipSyncEnabled) state.voiceLevel.coerceIn(0f, 1f) else 0f
        val minDim = min(w, h)
        val cx = w * 0.5f + state.headOffsetX * (minDim * 0.08f)
        val cy = h * 0.52f + state.headOffsetY * (minDim * 0.06f)

        if (!backdrop.isChromaGreen) {
            val primaryInt = persona.primaryColorHex.toInt()
            val ringRadius = minDim * (0.29f + voice * 0.09f)
            strokePaint.color = Color.argb((110 + (voice * 130)).roundToInt().coerceIn(0, 255), Color.red(primaryInt), Color.green(primaryInt), Color.blue(primaryInt))
            strokePaint.strokeWidth = minDim * 0.012f
            canvas.drawCircle(cx, cy - minDim * 0.03f, ringRadius, strokePaint)

            // Equalizer bars arcing around avatar when speaking
            val barCount = 16
            for (i in 0 until barCount) {
                val angle = (i.toFloat() / barCount) * (2f * PI.toFloat()) + timeSec * 0.6f
                val pulse = (sin(timeSec * 8f + i * 0.9f) * 0.5f + 0.5f) * voice
                val rInner = ringRadius * 1.03f
                val rOuter = rInner + minDim * (0.015f + pulse * 0.065f)
                strokePaint.strokeWidth = minDim * 0.008f
                canvas.drawLine(
                    cx + cos(angle) * rInner,
                    (cy - minDim * 0.03f) + sin(angle) * rInner,
                    cx + cos(angle) * rOuter,
                    (cy - minDim * 0.03f) + sin(angle) * rOuter,
                    strokePaint
                )
            }
        }

        // 3. Draw Character Avatar (breathing, blinking, head-tilt, mouth lip-sync)
        val breathY = sin(timeSec * 2.4f) * (minDim * 0.011f)
        val voiceBounceY = -voice * (minDim * 0.022f) * abs(sin(timeSec * 14f))
        val effectiveTilt = (state.headTiltDeg + sin(timeSec * 1.5f) * 2.2f).coerceIn(-25f, 25f)

        val save = canvas.save()
        canvas.translate(cx, cy + breathY + voiceBounceY)
        canvas.rotate(effectiveTilt)

        val usedWebpSprite = if (persona == AvatarMaskPersona.YUNA_CLASSIC && yunaFrameLoader != null) {
            drawYunaSpriteBody(canvas, minDim, state, timeSec, voice, yunaFrameLoader)
        } else {
            false
        }
        if (!usedWebpSprite) {
            drawStylizedCharacterPersona(canvas, minDim, persona, state.expression, timeSec, voice, state.headOffsetX, state.headOffsetY)
        }
        canvas.restoreToCount(save)

        // 4. Optional status pill on screen previews
        if (showOverlayBadge && !backdrop.isChromaGreen) {
            val pillW = minDim * 0.58f
            val pillH = minDim * 0.085f
            val px = (w - pillW) / 2f
            val py = h - pillH - minDim * 0.04f
            rectTmp.set(px, py, px + pillW, py + pillH)
            fillPaint.color = Color.argb(175, 16, 14, 28)
            canvas.drawRoundRect(rectTmp, pillH * 0.5f, pillH * 0.5f, fillPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = pillH * 0.45f
            textPaint.textAlign = Paint.Align.CENTER
            val label = "${persona.shortLabel} Mask • Identity Hidden"
            canvas.drawText(label, w * 0.5f, py + pillH * 0.66f, textPaint)
        }
    }

    /**
     * Renders Yuna's crisp WebP character animation frame with real-time glowing lip-sync overlay
     * and natural expression switching.
     */
    private fun drawYunaSpriteBody(
        canvas: Canvas,
        minDim: Float,
        state: AvatarMaskState,
        timeSec: Float,
        voice: Float,
        loader: YunaAnimFrameLoader
    ): Boolean {
        val animSet = when (state.expression) {
            AvatarMaskExpression.HYPE -> YunaAnimationSet.HAPPY
            AvatarMaskExpression.HAPPY -> if (voice > 0.14f) YunaAnimationSet.NOD else YunaAnimationSet.HAPPY
            AvatarMaskExpression.SURPRISED -> YunaAnimationSet.SURPRISED
            AvatarMaskExpression.THINKING -> YunaAnimationSet.THINKING
            AvatarMaskExpression.WAVE -> YunaAnimationSet.WAVE
            AvatarMaskExpression.NEUTRAL -> if (voice > 0.14f) YunaAnimationSet.NOD else YunaAnimationSet.STAND
        }
        val frameIndex = ((timeSec * animSet.fps).toInt()).let { idx ->
            if (animSet.frameCount > 0) idx % animSet.frameCount else 0
        }
        val bmp = runCatching { loader.getFrame(animSet, frameIndex) }.getOrNull() ?: return false
        if (bmp.isRecycled) return false

        val spriteH = minDim * 0.86f
        val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
        val spriteW = spriteH * aspect
        rectTmp.set(-spriteW / 2f, -spriteH * 0.50f, spriteW / 2f, spriteH * 0.50f)
        canvas.drawBitmap(bmp, null, rectTmp, spritePaint)

        // Subtle live voice ring/mouth glow indicator on Yuna chin/mic when voice active
        if (voice > 0.1f) {
            val primaryInt = state.persona.primaryColorHex.toInt()
            fillPaint.color = Color.argb((voice * 165).roundToInt(), Color.red(primaryInt), Color.green(primaryInt), Color.blue(primaryInt))
            canvas.drawCircle(0f, -spriteH * 0.23f, minDim * (0.014f + voice * 0.018f), fillPaint)
        }
        return true
    }

    /**
     * Stylized procedural character avatar renderer supporting all personas (plus Yuna fallback).
     * Features reactive ear wiggle, glowing visor/eyes with natural blink, blush, and voice lip-sync.
     */
    private fun drawStylizedCharacterPersona(
        canvas: Canvas,
        minDim: Float,
        persona: AvatarMaskPersona,
        expression: AvatarMaskExpression,
        timeSec: Float,
        voice: Float,
        lookX: Float,
        lookY: Float
    ) {
        val primary = persona.primaryColorHex.toInt()
        val secondary = persona.secondaryColorHex.toInt()
        val accent = persona.accentColorHex.toInt()
        val shell = persona.hairOrShellHex.toInt()

        val headR = minDim * 0.23f
        val headY = -minDim * 0.07f

        // 1. Shoulders / Hoodie / Armor bust
        pathTmp.reset()
        pathTmp.moveTo(-headR * 1.45f, minDim * 0.42f)
        pathTmp.quadTo(-headR * 1.32f, headY + headR * 0.92f, -headR * 0.48f, headY + headR * 0.85f)
        pathTmp.lineTo(headR * 0.48f, headY + headR * 0.85f)
        pathTmp.quadTo(headR * 1.32f, headY + headR * 0.92f, headR * 1.45f, minDim * 0.42f)
        pathTmp.close()
        fillPaint.color = primary
        canvas.drawPath(pathTmp, fillPaint)

        // Hoodie collar accent
        strokePaint.color = secondary
        strokePaint.strokeWidth = headR * 0.14f
        canvas.drawArc(
            RectF(-headR * 0.6f, headY + headR * 0.68f, headR * 0.6f, headY + headR * 1.12f),
            0f,
            180f,
            false,
            strokePaint
        )

        // 2. Ears / Hood / Helmet accents (behind face)
        val earTwitch = sin(timeSec * 3.8f) * 0.04f + voice * 0.08f
        when (persona) {
            AvatarMaskPersona.KITSUNE_FOX, AvatarMaskPersona.COZY_CAT -> {
                // Left & Right pointed ears
                listOf(-1f, 1f).forEach { side ->
                    pathTmp.reset()
                    pathTmp.moveTo(side * headR * 0.35f, headY - headR * 0.72f)
                    pathTmp.lineTo(side * headR * (0.98f + earTwitch), headY - headR * (1.42f + earTwitch))
                    pathTmp.lineTo(side * headR * 0.92f, headY - headR * 0.30f)
                    pathTmp.close()
                    fillPaint.color = shell
                    canvas.drawPath(pathTmp, fillPaint)

                    // Inner ear
                    pathTmp.reset()
                    pathTmp.moveTo(side * headR * 0.48f, headY - headR * 0.70f)
                    pathTmp.lineTo(side * headR * (0.86f + earTwitch), headY - headR * (1.20f + earTwitch))
                    pathTmp.lineTo(side * headR * 0.82f, headY - headR * 0.42f)
                    pathTmp.close()
                    fillPaint.color = primary
                    canvas.drawPath(pathTmp, fillPaint)
                }
            }
            AvatarMaskPersona.CYBER_BOT -> {
                // Tech antenna & glowing ear pods
                listOf(-1f, 1f).forEach { side ->
                    rectTmp.set(
                        side * headR * 0.96f - headR * 0.16f,
                        headY - headR * 0.28f,
                        side * headR * 0.96f + headR * 0.16f,
                        headY + headR * 0.28f
                    )
                    fillPaint.color = accent
                    canvas.drawRoundRect(rectTmp, headR * 0.1f, headR * 0.1f, fillPaint)
                }
                strokePaint.color = secondary
                strokePaint.strokeWidth = headR * 0.09f
                canvas.drawLine(0f, headY - headR * 0.95f, 0f, headY - headR * 1.42f, strokePaint)
                fillPaint.color = accent
                canvas.drawCircle(0f, headY - headR * 1.46f, headR * 0.13f * (1f + voice * 0.35f), fillPaint)
            }
            AvatarMaskPersona.SHADOW_NINJA, AvatarMaskPersona.YUNA_CLASSIC -> {
                // Hair/Hood silhouette crown
                fillPaint.color = shell
                canvas.drawCircle(0f, headY - headR * 0.06f, headR * 1.12f, fillPaint)
            }
        }

        // 3. Head Base / Mask Shell
        val isMaskFace = persona == AvatarMaskPersona.CYBER_BOT || persona == AvatarMaskPersona.SHADOW_NINJA
        fillPaint.color = if (isMaskFace) shell else Color.parseColor("#FFE8DF")
        canvas.drawRoundRect(
            RectF(-headR, headY - headR * 0.92f, headR, headY + headR * 0.95f),
            headR * 0.88f,
            headR * 0.88f,
            fillPaint
        )

        // Ninja scarf / Kitsune forehead crest
        if (persona == AvatarMaskPersona.KITSUNE_FOX) {
            strokePaint.color = primary
            strokePaint.strokeWidth = headR * 0.09f
            canvas.drawLine(0f, headY - headR * 0.72f, 0f, headY - headR * 0.40f, strokePaint)
            canvas.drawLine(-headR * 0.26f, headY - headR * 0.56f, -headR * 0.42f, headY - headR * 0.42f, strokePaint)
            canvas.drawLine(headR * 0.26f, headY - headR * 0.56f, headR * 0.42f, headY - headR * 0.42f, strokePaint)
        } else if (persona == AvatarMaskPersona.YUNA_CLASSIC) {
            // Side hair locks + star hairpin
            fillPaint.color = shell
            canvas.drawArc(
                RectF(-headR * 1.06f, headY - headR * 1.02f, headR * 1.06f, headY + headR * 0.12f),
                180f,
                180f,
                true,
                fillPaint
            )
            fillPaint.color = accent
            canvas.drawCircle(headR * 0.52f, headY - headR * 0.56f, headR * 0.14f, fillPaint)
        }

        // 4. Eyes with natural periodic blinking & gaze offset
        val blinkCycle = timeSec % 3.6f
        val isBlinking = blinkCycle > 3.44f
        val eyeY = headY - headR * 0.05f + lookY * headR * 0.07f
        val eyeOffsetX = headR * 0.40f
        val gazeDx = lookX * headR * 0.08f

        if (persona == AvatarMaskPersona.CYBER_BOT) {
            // Glowing LED visor strip
            rectTmp.set(-headR * 0.78f, eyeY - headR * 0.22f, headR * 0.78f, eyeY + headR * 0.22f)
            fillPaint.color = Color.argb(230, 12, 16, 28)
            canvas.drawRoundRect(rectTmp, headR * 0.18f, headR * 0.18f, fillPaint)

            fillPaint.color = accent
            val barH = if (isBlinking) headR * 0.04f else headR * 0.18f
            listOf(-1f, 1f).forEach { side ->
                val ex = side * eyeOffsetX + gazeDx
                canvas.drawRoundRect(
                    RectF(ex - headR * 0.16f, eyeY - barH, ex + headR * 0.16f, eyeY + barH),
                    headR * 0.08f,
                    headR * 0.08f,
                    fillPaint
                )
            }
        } else {
            listOf(-1f, 1f).forEach { side ->
                val ex = side * eyeOffsetX + gazeDx
                when {
                    isBlinking || expression == AvatarMaskExpression.HAPPY || expression == AvatarMaskExpression.HYPE -> {
                        if (isBlinking) {
                            strokePaint.color = if (isMaskFace) accent else Color.parseColor("#32224A")
                            strokePaint.strokeWidth = headR * 0.08f
                            canvas.drawLine(ex - headR * 0.16f, eyeY, ex + headR * 0.16f, eyeY, strokePaint)
                        } else {
                            // Crisp anime eye with pupil & sparkle
                            fillPaint.color = if (isMaskFace) secondary else Color.parseColor("#2B1E44")
                            val eyeH = if (expression == AvatarMaskExpression.HYPE) headR * 0.24f else headR * 0.20f
                            canvas.drawOval(RectF(ex - headR * 0.15f, eyeY - eyeH, ex + headR * 0.15f, eyeY + eyeH), fillPaint)
                            fillPaint.color = if (isMaskFace) accent else primary
                            canvas.drawCircle(ex, eyeY + eyeH * 0.25f, headR * 0.075f, fillPaint)
                            fillPaint.color = Color.WHITE
                            canvas.drawCircle(ex - headR * 0.045f, eyeY - eyeH * 0.35f, headR * 0.055f, fillPaint)
                        }
                    }
                    else -> {
                        fillPaint.color = if (isMaskFace) accent else Color.parseColor("#2B1E44")
                        val r = if (expression == AvatarMaskExpression.SURPRISED) headR * 0.21f else headR * 0.17f
                        canvas.drawCircle(ex, eyeY, r, fillPaint)
                        fillPaint.color = Color.WHITE
                        canvas.drawCircle(ex - r * 0.28f, eyeY - r * 0.3f, r * 0.32f, fillPaint)
                    }
                }
            }
        }

        // Cheeks blush (non-robot)
        if (!isMaskFace) {
            fillPaint.color = Color.argb(95, Color.red(primary), Color.green(primary), Color.blue(primary))
            canvas.drawOval(RectF(-headR * 0.68f, eyeY + headR * 0.18f, -headR * 0.34f, eyeY + headR * 0.34f), fillPaint)
            canvas.drawOval(RectF(headR * 0.34f, eyeY + headR * 0.18f, headR * 0.68f, eyeY + headR * 0.34f), fillPaint)
        }

        // 5. Lip-Sync Mouth driven by real mic amplitude + expression
        val mouthY = headY + headR * 0.44f
        if (persona == AvatarMaskPersona.SHADOW_NINJA) {
            // Sleek face wrap + glowing speech VU wave bar
            pathTmp.reset()
            pathTmp.moveTo(-headR * 0.96f, headY + headR * 0.18f)
            pathTmp.quadTo(0f, headY + headR * 0.34f, headR * 0.96f, headY + headR * 0.18f)
            pathTmp.lineTo(headR * 0.92f, headY + headR * 0.92f)
            pathTmp.quadTo(0f, headY + headR * 1.05f, -headR * 0.92f, headY + headR * 0.92f)
            pathTmp.close()
            fillPaint.color = Color.parseColor("#242838")
            canvas.drawPath(pathTmp, fillPaint)

            if (voice > 0.06f) {
                strokePaint.color = accent
                strokePaint.strokeWidth = headR * 0.065f
                val wHalf = headR * (0.18f + voice * 0.25f)
                canvas.drawLine(-wHalf, mouthY + headR * 0.05f, wHalf, mouthY + headR * 0.05f, strokePaint)
            }
        } else if (persona == AvatarMaskPersona.CYBER_BOT) {
            // Multi-bar LED mouth EQ
            val bars = 5
            val totalW = headR * 0.72f
            val bw = totalW / (bars * 1.6f)
            fillPaint.color = secondary
            for (b in 0 until bars) {
                val bx = -totalW / 2f + b * (bw * 1.6f)
                val centerWeight = 1f - (abs(b - 2) * 0.22f)
                val bh = headR * (0.04f + voice * 0.24f * centerWeight)
                canvas.drawRoundRect(
                    RectF(bx, mouthY - bh, bx + bw, mouthY + bh),
                    bw * 0.5f,
                    bw * 0.5f,
                    fillPaint
                )
            }
        } else {
            val openH = when {
                voice > 0.08f -> headR * (0.05f + voice * 0.22f)
                expression == AvatarMaskExpression.SURPRISED -> headR * 0.16f
                expression == AvatarMaskExpression.HYPE -> headR * 0.14f
                else -> 0f
            }
            if (openH > headR * 0.04f) {
                fillPaint.color = Color.parseColor("#D64B6E")
                val mw = headR * (0.16f + voice * 0.12f)
                canvas.drawOval(RectF(-mw, mouthY - openH * 0.45f, mw, mouthY + openH * 0.85f), fillPaint)
            } else {
                strokePaint.color = Color.parseColor("#4B2A48")
                strokePaint.strokeWidth = headR * 0.06f
                when (expression) {
                    AvatarMaskExpression.THINKING -> {
                        canvas.drawLine(-headR * 0.14f, mouthY, headR * 0.14f, mouthY - headR * 0.04f, strokePaint)
                    }
                    else -> {
                        canvas.drawArc(
                            RectF(-headR * 0.18f, mouthY - headR * 0.08f, headR * 0.18f, mouthY + headR * 0.12f),
                            10f,
                            160f,
                            false,
                            strokePaint
                        )
                    }
                }
            }
        }

        // 6. Optional cheerful waving hand when WAVE expression selected
        if (expression == AvatarMaskExpression.WAVE || expression == AvatarMaskExpression.HYPE) {
            val waveAngle = sin(timeSec * 8f) * 0.2f
            val hx = headR * 1.15f
            val hy = headY + headR * (0.65f + waveAngle * 0.4f)
            fillPaint.color = if (isMaskFace) primary else Color.parseColor("#FFE8DF")
            canvas.drawCircle(hx, hy, headR * 0.24f, fillPaint)
        }
    }
}
