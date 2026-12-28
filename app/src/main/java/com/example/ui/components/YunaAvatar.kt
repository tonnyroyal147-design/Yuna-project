package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.YunaAccessory
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.ui.theme.YunaEyeMintSpark
import com.example.ui.theme.YunaHairBase
import com.example.ui.theme.YunaHoodieMint
import com.example.ui.theme.YunaHoodiePink
import com.example.ui.theme.YunaStarGold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Subtle chest breathing & weight shift grid (zero arm/leg rotation or invented walk)
private const val MESH_COLS = 8
private const val MESH_ROWS = 12
private const val VERTEX_COUNT = (MESH_COLS + 1) * (MESH_ROWS + 1)
private const val SPRITE_W = 512f
private const val SPRITE_H = 768f

/**
 * Lively 2D Yuna companion avatar supporting the original standing expressions plus
 * dedicated companion poses: walking (2-frame stride), sitting, sleeping, waving,
 * cheering, and dangling while dragged.
 */
@Composable
fun YunaAvatar(
    expression: YunaExpression,
    outfit: YunaOutfit = YunaOutfit.SIGNATURE,
    isTalking: Boolean,
    isListening: Boolean,
    isSharingScreen: Boolean,
    isDragged: Boolean,
    voiceVolume: Float = 0f,
    lookTargetX: Float,
    lookTargetY: Float,
    liveMotionEnabled: Boolean,
    reactionBurstId: Long,
    modifier: Modifier = Modifier,
    accessibilityLabel: String = "Yuna companion avatar",
    pose: YunaCompanionPose = YunaCompanionPose.IDLE,
    walkFrame: Int = 0,
    facingRight: Boolean = false,
    dragTiltDeg: Float = 0f,
    wiggleBurstId: Long = 0L,
    isDancingToMusic: Boolean = false,
    chibiModeEnabled: Boolean = false,
    nightGlowEnabled: Boolean = false,
    pillowEnabled: Boolean = false,
    selectedAccessory: YunaAccessory = YunaAccessory.NONE,
    isIdleLeaning: Boolean = false
) {
    val context = LocalContext.current
    val smoothVoice by animateFloatAsState(
        targetValue = voiceVolume.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "voice_vol"
    )
    val mouthActive = isTalking && smoothVoice > 0.14f
    val effectiveTalking = isTalking || expression == YunaExpression.TALKING

    // Single monotonic clock — never resets on expression or state changes
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    timeSec += dt
                }
                lastNanos = nanos
            }
        }
    }

    val motionGain by animateFloatAsState(
        targetValue = if (liveMotionEnabled) 1f else 0.25f,
        animationSpec = tween(350),
        label = "motion_gain"
    )
    val eqGain by animateFloatAsState(
        targetValue = if (effectiveTalking || isListening) (0.35f + smoothVoice * 0.65f) else 0f,
        animationSpec = tween(180),
        label = "eq_gain"
    )

    // Limited, smooth gaze target
    val smoothLookX = remember { Animatable(0f) }
    val smoothLookY = remember { Animatable(0f) }
    LaunchedEffect(lookTargetX, lookTargetY) {
        launch {
            smoothLookX.animateTo(
                lookTargetX.coerceIn(-1f, 1f),
                spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow)
            )
        }
        launch {
            smoothLookY.animateTo(
                lookTargetY.coerceIn(-1f, 1f),
                spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow)
            )
        }
    }

    // Gentle vertical tap reaction cushion
    val jumpY = remember { Animatable(0f) }
    LaunchedEffect(reactionBurstId) {
        if (reactionBurstId > 0L) {
            jumpY.animateTo(-12f, tween(130, easing = FastOutSlowInEasing))
            jumpY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    // Playful surprised wiggle (gentle side-to-side sway + tilt) on torso/leg taps
    val wiggleAmount = remember { Animatable(0f) }
    LaunchedEffect(wiggleBurstId) {
        if (wiggleBurstId > 0L) {
            val targets = listOf(-1f, 0.92f, -0.72f, 0.50f, -0.26f, 0f)
            targets.forEach { target ->
                wiggleAmount.animateTo(target, tween(durationMillis = 72, easing = FastOutSlowInEasing))
            }
        }
    }

    // Load calm expression sprites + Signature's new companion pose set
    val bitmaps = remember(context) {
        mapOf(
            R.drawable.yuna_body_idle to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_idle),
            R.drawable.yuna_body_happy to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_happy),
            R.drawable.yuna_body_thinking to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_thinking),
            R.drawable.yuna_body_talking to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_talking),
            R.drawable.yuna_body_surprised to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_surprised),
            R.drawable.yuna_body_sleepy to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_sleepy),
            R.drawable.yuna_body_walk1 to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_walk1),
            R.drawable.yuna_body_walk2 to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_body_walk2),
            R.drawable.yuna_pose_sitting to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_pose_sitting),
            R.drawable.yuna_pose_sleeping to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_pose_sleeping),
            R.drawable.yuna_pose_waving to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_pose_waving),
            R.drawable.yuna_pose_cheering to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_pose_cheering),
            R.drawable.yuna_pose_dangling to BitmapFactory.decodeResource(context.resources, R.drawable.yuna_pose_dangling),
            R.drawable.img_yuna_outfit_idol to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_outfit_idol),
            R.drawable.img_yuna_idol_happy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_idol_happy),
            R.drawable.img_yuna_idol_talking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_idol_talking),
            R.drawable.img_yuna_idol_sleepy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_idol_sleepy),
            R.drawable.img_yuna_idol_thinking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_idol_thinking),
            R.drawable.img_yuna_idol_surprised to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_idol_surprised),
            R.drawable.img_yuna_outfit_cozy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_outfit_cozy),
            R.drawable.img_yuna_cozy_happy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cozy_happy),
            R.drawable.img_yuna_cozy_talking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cozy_talking),
            R.drawable.img_yuna_cozy_sleepy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cozy_sleepy),
            R.drawable.img_yuna_cozy_thinking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cozy_thinking),
            R.drawable.img_yuna_cozy_surprised to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cozy_surprised),
            R.drawable.img_yuna_outfit_cyber to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_outfit_cyber),
            R.drawable.img_yuna_cyber_happy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cyber_happy),
            R.drawable.img_yuna_cyber_talking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cyber_talking),
            R.drawable.img_yuna_cyber_sleepy to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cyber_sleepy),
            R.drawable.img_yuna_cyber_thinking to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cyber_thinking),
            R.drawable.img_yuna_cyber_surprised to BitmapFactory.decodeResource(context.resources, R.drawable.img_yuna_cyber_surprised)
        )
    }

    val effectivePose = when {
        isDragged -> YunaCompanionPose.DANGLING
        pose == YunaCompanionPose.SLEEPING || expression == YunaExpression.SLEEPY -> YunaCompanionPose.SLEEPING
        else -> pose
    }

    val canDanceNow = isDancingToMusic &&
        !isDragged &&
        !isListening &&
        !mouthActive &&
        expression != YunaExpression.THINKING &&
        expression != YunaExpression.SURPRISED &&
        expression != YunaExpression.TALKING &&
        effectivePose != YunaCompanionPose.SLEEPING &&
        effectivePose != YunaCompanionPose.DANGLING &&
        effectivePose != YunaCompanionPose.WALKING &&
        effectivePose != YunaCompanionPose.SITTING

    // Use full custom companion pose sprites for Signature outfit; fallback gracefully for other outfits
    val activeRes = if (outfit == YunaOutfit.SIGNATURE) {
        when {
            effectivePose == YunaCompanionPose.DANGLING -> R.drawable.yuna_pose_dangling
            effectivePose == YunaCompanionPose.SLEEPING -> R.drawable.yuna_pose_sleeping
            expression == YunaExpression.SURPRISED -> R.drawable.yuna_body_surprised
            expression == YunaExpression.THINKING -> R.drawable.yuna_body_thinking
            mouthActive || expression == YunaExpression.TALKING -> R.drawable.yuna_body_talking
            effectivePose == YunaCompanionPose.CHEERING -> R.drawable.yuna_pose_cheering
            effectivePose == YunaCompanionPose.WAVING -> R.drawable.yuna_pose_waving
            effectivePose == YunaCompanionPose.SITTING -> R.drawable.yuna_pose_sitting
            effectivePose == YunaCompanionPose.WALKING -> {
                if (walkFrame % 2 == 0) R.drawable.yuna_body_walk1 else R.drawable.yuna_body_walk2
            }
            canDanceNow || expression == YunaExpression.HAPPY -> R.drawable.yuna_body_happy
            else -> R.drawable.yuna_body_idle
        }
    } else {
        when {
            isDragged || expression == YunaExpression.SURPRISED -> outfit.surprisedRes
            expression == YunaExpression.THINKING -> outfit.thinkingRes
            mouthActive || expression == YunaExpression.TALKING -> outfit.talkingRes
            expression == YunaExpression.SLEEPY || effectivePose == YunaCompanionPose.SLEEPING -> outfit.sleepyRes
            canDanceNow || expression == YunaExpression.HAPPY || effectivePose == YunaCompanionPose.CHEERING || effectivePose == YunaCompanionPose.WAVING -> outfit.happyRes
            else -> outfit.previewRes
        }
    }

    // Soft opacity/scale cushion on pose change so transitions never snap harshly (skip pop mid-walk stride)
    val swapPop = remember { Animatable(1f) }
    var lastPoseRes by remember { mutableIntStateOf(activeRes) }
    LaunchedEffect(activeRes) {
        if (activeRes != lastPoseRes) {
            val isStrideSwap = (activeRes == R.drawable.yuna_body_walk1 || activeRes == R.drawable.yuna_body_walk2) &&
                (lastPoseRes == R.drawable.yuna_body_walk1 || lastPoseRes == R.drawable.yuna_body_walk2)
            lastPoseRes = activeRes
            if (!isStrideSwap) {
                swapPop.snapTo(0.98f)
                swapPop.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    // Tap sparkle burst
    var burstAlpha by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reactionBurstId) {
        if (reactionBurstId > 0L) {
            for (step in 1..20) {
                burstAlpha = 1f - (step / 20f)
                delay(36L)
            }
            burstAlpha = 0f
        }
    }

    val verts = remember { FloatArray(VERTEX_COUNT * 2) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    val accentColor = when {
        isSharingScreen -> YunaHoodieMint
        isListening -> YunaHoodiePink
        effectiveTalking -> YunaEyeMintSpark
        expression == YunaExpression.HAPPY -> YunaStarGold
        else -> YunaHairBase
    }

    val breathFreq = 2.0f * PI.toFloat() / 3.4f
    val weightShiftFreq = 2.0f * PI.toFloat() / 7.2f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = accessibilityLabel }
    ) {
        // Ambient aura glow, sneaker contact shadow, and voice-volume equalizer ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleFit = min(size.width / SPRITE_W, size.height / SPRITE_H)
            val drawW = SPRITE_W * scaleFit
            val drawH = SPRITE_H * scaleFit
            val left = (size.width - drawW) / 2f
            val top = (size.height - drawH) / 2f
            val cx = size.width / 2f

            if (nightGlowEnabled) {
                val glowPulse = 0.85f + 0.15f * sin(timeSec * 1.8f)
                val glowRadius = drawW * 0.92f * glowPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFEAB8).copy(alpha = 0.42f * glowPulse),
                            Color(0xFFD6C2FF).copy(alpha = 0.24f * glowPulse),
                            Color.Transparent
                        ),
                        center = Offset(cx, top + drawH * 0.42f),
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = Offset(cx, top + drawH * 0.42f)
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.14f + eqGain * 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(cx, top + drawH * 0.34f),
                    radius = drawW * 0.65f
                ),
                radius = drawW * 0.65f,
                center = Offset(cx, top + drawH * 0.34f)
            )

            val liftFactor = (abs(jumpY.value) / 90f + if (isDragged) 0.28f else 0f).coerceIn(0f, 0.5f)
            val shadowW = drawW * 0.52f * (1f - liftFactor * 0.4f)
            val shadowH = (14f * scaleFit).coerceAtLeast(8f) * (1f - liftFactor * 0.3f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A1030).copy(alpha = 0.40f * (1f - liftFactor)),
                        accentColor.copy(alpha = 0.12f * (1f - liftFactor)),
                        Color.Transparent
                    ),
                    center = Offset(cx, top + drawH * 0.945f),
                    radius = shadowW * 0.55f
                ),
                topLeft = Offset(cx - shadowW / 2f, top + drawH * 0.945f - shadowH / 2f),
                size = Size(shadowW, shadowH)
            )

            if (pillowEnabled && effectivePose != YunaCompanionPose.DANGLING) {
                val pillowBob = sin(timeSec * 2.2f) * 3.5f * scaleFit
                val pillowY = top + drawH * (
                    when (effectivePose) {
                        YunaCompanionPose.SLEEPING -> 0.80f
                        YunaCompanionPose.SITTING -> 0.84f
                        else -> 0.92f
                    }
                ) + pillowBob
                drawFloatingPillow(
                    cx = cx,
                    cy = pillowY,
                    width = drawW * 0.78f,
                    height = (26f * scaleFit).coerceAtLeast(14f)
                )
            }

            if (eqGain > 0.02f) {
                val barCount = 14
                val ringR = drawW * 0.44f
                val headCy = top + drawH * 0.22f
                for (i in 0 until barCount) {
                    val angleDeg = i * (360f / barCount) + timeSec * 14f
                    val rad = Math.toRadians(angleDeg.toDouble())
                    val wave = ((sin(timeSec * 7.5f + i * 0.95f) + 1f) * 0.5f)
                    val len = (2.dp.toPx() + wave * (4.dp.toPx() + smoothVoice * 8.dp.toPx())) * eqGain
                    drawLine(
                        color = accentColor.copy(alpha = (0.28f + wave * 0.36f) * eqGain),
                        start = Offset(
                            cx + (cos(rad) * ringR).toFloat(),
                            headCy + (sin(rad) * ringR * 0.65f).toFloat()
                        ),
                        end = Offset(
                            cx + (cos(rad) * (ringR + len)).toFloat(),
                            headCy + (sin(rad) * (ringR + len) * 0.65f).toFloat()
                        ),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            if (burstAlpha > 0.02f) {
                val rise = (1f - burstAlpha) * 20.dp.toPx()
                drawCleanSpark(Offset(left + drawW * 0.16f, top + drawH * 0.18f - rise), 9.dp.toPx(), YunaStarGold.copy(alpha = burstAlpha))
                drawCleanSpark(Offset(left + drawW * 0.84f, top + drawH * 0.15f - rise * 1.1f), 8.dp.toPx(), YunaHoodieMint.copy(alpha = burstAlpha))
                drawCleanSpark(Offset(left + drawW * 0.72f, top + drawH * 0.08f - rise * 0.8f), 6.dp.toPx(), YunaHoodiePink.copy(alpha = burstAlpha))
            }

            // Gentle drifting music notes only when actively grooving to music
            if (canDanceNow) {
                val noteCycle1 = (timeSec * 0.55f) % 1f
                val noteCycle2 = (timeSec * 0.55f + 0.5f) % 1f
                val n1Alpha = sin(noteCycle1 * PI).toFloat().coerceIn(0f, 1f) * 0.88f
                val n2Alpha = sin(noteCycle2 * PI).toFloat().coerceIn(0f, 1f) * 0.82f
                drawMusicNote(
                    center = Offset(left + drawW * (0.14f + sin(timeSec * 2.2f) * 0.04f), top + drawH * (0.28f - noteCycle1 * 0.18f)),
                    sizePx = 11.dp.toPx(),
                    color = YunaHoodieMint.copy(alpha = n1Alpha)
                )
                drawMusicNote(
                    center = Offset(left + drawW * (0.86f - sin(timeSec * 2.0f) * 0.04f), top + drawH * (0.24f - noteCycle2 * 0.18f)),
                    sizePx = 10.dp.toPx(),
                    color = YunaHoodiePink.copy(alpha = n2Alpha)
                )
            }
        }

        // Smooth pose rendering matched to what Yuna is doing right now:
        // collar-anchored pendulum sway when dangling, directional flip when walking,
        // varied multi-phrase groove only when idle with music playing, subtle nod when talking,
        // slight curious tilt when thinking, and damped wiggle on torso/leg taps.
        val isDangling = effectivePose == YunaCompanionPose.DANGLING
        val musicPhase = ((timeSec / 4.2f).toInt() % 3)
        val flipX = if (outfit == YunaOutfit.SIGNATURE && effectivePose == YunaCompanionPose.WALKING && facingRight) -1f else 1f
        val walkBobY = if (effectivePose == YunaCompanionPose.WALKING) abs(sin(timeSec * 7.2f)) * -5.5f else 0f
        val talkBobY = if (mouthActive && !isDangling && effectivePose != YunaCompanionPose.SLEEPING) abs(sin(timeSec * 6.0f)) * -2.5f else 0f
        val musicBobY = if (canDanceNow) {
            when (musicPhase) {
                0 -> abs(sin(timeSec * 4.4f)) * -3.5f // soft side-sway groove
                1 -> abs(sin(timeSec * 5.6f)) * -7.0f // upbeat bounce
                else -> abs(sin(timeSec * 3.1f)) * -2.0f // calm chill nod
            }
        } else 0f
        val musicTiltDeg = if (canDanceNow) {
            when (musicPhase) {
                0 -> sin(timeSec * 2.2f) * 3.6f
                1 -> sin(timeSec * 2.8f) * 2.2f
                else -> sin(timeSec * 1.6f) * 1.4f
            }
        } else 0f
        val activityTiltDeg = when {
            isDangling || effectivePose == YunaCompanionPose.SLEEPING -> 0f
            expression == YunaExpression.THINKING -> -2.6f + sin(timeSec * 1.4f) * 0.7f
            isListening -> 1.5f
            else -> 0f
        }
        val wiggleTiltDeg = wiggleAmount.value * 7.5f
        val wiggleShiftDp = wiggleAmount.value * 8f
        val chibiScaleX by animateFloatAsState(
            targetValue = if (chibiModeEnabled) 1.05f else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "chibi_scale_x"
        )
        val chibiScaleY by animateFloatAsState(
            targetValue = if (chibiModeEnabled) 0.94f else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "chibi_scale_y"
        )
        val leanScale by animateFloatAsState(
            targetValue = if (isIdleLeaning && !isDangling && effectivePose != YunaCompanionPose.SLEEPING) 1.08f else 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
            label = "idle_lean_scale"
        )
        val leanTiltDeg by animateFloatAsState(
            targetValue = if (isIdleLeaning && !isDangling && effectivePose != YunaCompanionPose.SLEEPING) 2.6f else 0f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
            label = "idle_lean_tilt"
        )
        if (nightGlowEnabled) {
            Box(modifier = Modifier.testTag("yuna_night_glow"))
        }
        if (chibiModeEnabled) {
            Box(modifier = Modifier.testTag("yuna_chibi_active"))
        }
        if (pillowEnabled) {
            Box(modifier = Modifier.testTag("yuna_pillow_active"))
        }
        if (selectedAccessory != YunaAccessory.NONE) {
            Box(modifier = Modifier.testTag("yuna_accessory_${selectedAccessory.id}"))
        }
        if (isIdleLeaning) {
            Box(modifier = Modifier.testTag("yuna_idle_leaning"))
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = swapPop.value * chibiScaleY * leanScale
                    scaleX = swapPop.value * flipX * chibiScaleX * leanScale
                    translationX = if (isDangling) 0f else wiggleShiftDp.dp.toPx()
                    rotationZ = if (isDangling) dragTiltDeg.coerceIn(-18f, 18f) else (musicTiltDeg + activityTiltDeg + wiggleTiltDeg + leanTiltDeg)
                    transformOrigin = if (isDangling) TransformOrigin(0.5f, 0.14f) else TransformOrigin(0.5f, 0.94f)
                }
        ) {
            val bmp: Bitmap = bitmaps[activeRes] ?: return@Canvas
            val scaleFit = min(size.width / SPRITE_W, size.height / SPRITE_H)
            val drawW = SPRITE_W * scaleFit
            val drawH = SPRITE_H * scaleFit
            val left = (size.width - drawW) / 2f
            val top = (size.height - drawH) / 2f

            val breath = sin(timeSec * breathFreq) * motionGain
            val weightShift = if (effectivePose == YunaCompanionPose.SITTING || effectivePose == YunaCompanionPose.SLEEPING || isDangling) {
                0f
            } else {
                sin(timeSec * weightShiftFreq) * motionGain
            }
            val gazeX = smoothLookX.value.coerceIn(-1f, 1f) * if (flipX < 0f) -1f else 1f
            val gazeY = (smoothLookY.value + if (effectivePose == YunaCompanionPose.SLEEPING) 0.14f else 0f).coerceIn(-1f, 1f)

            var idx = 0
            for (row in 0..MESH_ROWS) {
                val v = row.toFloat() / MESH_ROWS
                val baseY = top + v * drawH
                val heightAboveFeet = (1f - v).pow(1.0f)
                val headEnv = exp(-((v - 0.14f) / 0.16f).pow(2f))
                val chestEnv = exp(-((v - 0.34f) / 0.16f).pow(2f))

                for (col in 0..MESH_COLS) {
                    val u = col.toFloat() / MESH_COLS
                    val baseX = left + u * drawW
                    val cu = u - 0.5f

                    // Slight relaxed weight shift anchored at feet
                    var dx = weightShift * 2.4f * heightAboveFeet
                    var dy = (jumpY.value + walkBobY + talkBobY + musicBobY) * scaleFit

                    // Soft chest breathing only (zero arm/leg swing rotations)
                    dy -= breath * 3.0f * chestEnv
                    dx += cu * breath * 4.5f * chestEnv

                    // Smooth, clamped head gaze tracking
                    dx += gazeX * 4.2f * headEnv
                    dy += gazeY * 2.8f * headEnv

                    verts[idx++] = baseX + dx * scaleFit
                    verts[idx++] = baseY + dy * scaleFit
                }
            }

            paint.alpha = 255
            drawContext.canvas.nativeCanvas.drawBitmapMesh(
                bmp,
                MESH_COLS,
                MESH_ROWS,
                verts,
                0,
                null,
                0,
                paint
            )

            // Draw selected original hat or halo aligned above Yuna's crown
            if (selectedAccessory != YunaAccessory.NONE) {
                val crownFraction = when (effectivePose) {
                    YunaCompanionPose.SLEEPING -> 0.28f
                    YunaCompanionPose.SITTING -> 0.14f
                    YunaCompanionPose.DANGLING -> 0.08f
                    else -> 0.09f
                }
                val crownX = (size.width / 2f) + gazeX * 4.2f * scaleFit
                val crownY = top + drawH * crownFraction + (jumpY.value + walkBobY + musicBobY) * scaleFit
                drawYunaAccessory(
                    accessory = selectedAccessory,
                    crownX = crownX,
                    crownY = crownY,
                    headW = drawW * 0.44f,
                    bobOffset = sin(timeSec * 2.8f) * 2.5f * scaleFit
                )
            }
        }
    }
}

private fun DrawScope.drawCleanSpark(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawMusicNote(center: Offset, sizePx: Float, color: Color) {
    val headR = sizePx * 0.28f
    val headCenter = Offset(center.x - headR * 0.35f, center.y + sizePx * 0.25f)
    drawCircle(color = color, radius = headR, center = headCenter)
    val stemTop = Offset(headCenter.x + headR * 0.85f, center.y - sizePx * 0.42f)
    drawLine(
        color = color,
        start = Offset(headCenter.x + headR * 0.85f, headCenter.y - headR * 0.1f),
        end = stemTop,
        strokeWidth = (sizePx * 0.16f).coerceAtLeast(2f),
        cap = StrokeCap.Round
    )
    val flag = Path().apply {
        moveTo(stemTop.x, stemTop.y)
        quadraticTo(
            stemTop.x + sizePx * 0.42f, stemTop.y + sizePx * 0.08f,
            stemTop.x + sizePx * 0.26f, stemTop.y + sizePx * 0.42f
        )
    }
    drawPath(flag, color = color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = (sizePx * 0.15f).coerceAtLeast(2f), cap = StrokeCap.Round))
}
