package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.animation.YunaAnimFrameLoader
import com.example.animation.YunaProceduralMotion
import com.example.model.YunaAccessory
import com.example.model.YunaAnimationSet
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
import kotlin.math.roundToInt
import kotlin.math.sin

// Subtle chest breathing & gaze mesh (all frames aligned cleanly to 2:3 bounds & grounded feet)
private const val MESH_COLS = 8
private const val MESH_ROWS = 12
private const val VERTEX_COUNT = (MESH_COLS + 1) * (MESH_ROWS + 1)
private const val DESIGN_W = 320f
private const val DESIGN_H = 480f

/**
 * Lively 2D Yuna companion avatar powered by on-demand single-set WebP frame sequences
 * (`assets/yuna_anims/<set>/frame_<i>.webp`), procedural breathing, eye blinking,
 * volume-preserving squash & stretch anchored at Yuna's feet, and short 160ms crossfades.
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
    isIdleLeaning: Boolean = false,
    activeReaction: YunaAnimationSet? = null,
    previewAnimationSet: YunaAnimationSet? = null,
    externalLoader: YunaAnimFrameLoader? = null
) {
    val context = LocalContext.current
    val smoothVoice by animateFloatAsState(
        targetValue = voiceVolume.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "voice_vol"
    )
    val mouthActive = isTalking && smoothVoice > 0.14f
    val effectiveTalking = isTalking || expression == YunaExpression.TALKING

    // Single monotonic clock — drives breathing, blinking, and music dance rotation smoothly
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

    // Smooth head/eye gaze tracking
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

    // Volume-preserving squash & stretch impulse + gentle jump on taps & landing
    val jumpY = remember { Animatable(0f) }
    val squashDelta = remember { Animatable(0f) }
    LaunchedEffect(reactionBurstId) {
        if (reactionBurstId > 0L) {
            launch {
                squashDelta.snapTo(-0.075f)
                squashDelta.animateTo(0.055f, tween(110, easing = FastOutSlowInEasing))
                squashDelta.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium))
            }
            launch {
                jumpY.animateTo(-12f, tween(120, easing = FastOutSlowInEasing))
                jumpY.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    // Playful surprised wiggle on torso/face/leg taps
    val wiggleAmount = remember { Animatable(0f) }
    LaunchedEffect(wiggleBurstId) {
        if (wiggleBurstId > 0L) {
            launch {
                squashDelta.snapTo(-0.05f)
                squashDelta.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
            }
            val targets = listOf(-1f, 0.92f, -0.72f, 0.50f, -0.26f, 0f)
            targets.forEach { target ->
                wiggleAmount.animateTo(target, tween(durationMillis = 72, easing = FastOutSlowInEasing))
            }
        }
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
        effectivePose != YunaCompanionPose.SITTING &&
        previewAnimationSet == null

    val danceSet = if (canDanceNow) YunaAnimationSet.danceForClockSeconds(timeSec) else null

    val targetAnimSet: YunaAnimationSet? = if (outfit == YunaOutfit.SIGNATURE && effectivePose != YunaCompanionPose.DANGLING) {
        when {
            previewAnimationSet != null -> previewAnimationSet
            effectivePose == YunaCompanionPose.SLEEPING -> YunaAnimationSet.SLEEPY
            expression == YunaExpression.THINKING -> YunaAnimationSet.THINKING
            expression == YunaExpression.SURPRISED -> YunaAnimationSet.SURPRISED
            effectivePose == YunaCompanionPose.WALKING -> YunaAnimationSet.WALK
            activeReaction != null && !mouthActive && !isListening -> activeReaction
            mouthActive || expression == YunaExpression.TALKING -> YunaAnimationSet.NOD
            danceSet != null -> danceSet
            effectivePose == YunaCompanionPose.CHEERING -> YunaAnimationSet.CLAP
            effectivePose == YunaCompanionPose.WAVING -> YunaAnimationSet.WAVE
            effectivePose == YunaCompanionPose.SITTING -> YunaAnimationSet.SIT
            expression == YunaExpression.HAPPY -> YunaAnimationSet.HAPPY
            else -> YunaAnimationSet.STAND
        }
    } else {
        null
    }

    // Load ONLY ONE WebP animation set at a time; previous set is recycled immediately on switch or unmount
    val frameLoader = remember(context, externalLoader) {
        externalLoader ?: YunaAnimFrameLoader(context.assets)
    }
    DisposableEffect(frameLoader, externalLoader) {
        onDispose {
            if (externalLoader == null) {
                frameLoader.release()
            }
        }
    }

    // Single-bitmap fallback for non-Signature outfits OR DANGLING pose (recycles prior bitmap immediately)
    val singleFallbackRes: Int? = when {
        outfit == YunaOutfit.SIGNATURE && effectivePose == YunaCompanionPose.DANGLING -> R.drawable.yuna_pose_dangling
        outfit != YunaOutfit.SIGNATURE -> when {
            isDragged || expression == YunaExpression.SURPRISED -> outfit.surprisedRes
            expression == YunaExpression.THINKING -> outfit.thinkingRes
            mouthActive || expression == YunaExpression.TALKING -> outfit.talkingRes
            expression == YunaExpression.SLEEPY || effectivePose == YunaCompanionPose.SLEEPING -> outfit.sleepyRes
            canDanceNow || expression == YunaExpression.HAPPY || effectivePose == YunaCompanionPose.CHEERING || effectivePose == YunaCompanionPose.WAVING -> outfit.happyRes
            else -> outfit.previewRes
        }
        else -> null
    }

    var singleFallbackBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(singleFallbackRes) {
        val prev = singleFallbackBitmap
        singleFallbackBitmap = if (singleFallbackRes != null) {
            BitmapFactory.decodeResource(context.resources, singleFallbackRes)
        } else {
            null
        }
        if (prev != null && !prev.isRecycled) {
            prev.recycle()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            singleFallbackBitmap?.let { if (!it.isRecycled) it.recycle() }
            singleFallbackBitmap = null
        }
    }

    // Frame stepping + 160ms crossfade snapshot lifecycle
    var currentFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var activeSetShown by remember { mutableStateOf<YunaAnimationSet?>(null) }
    var currentFrameIdx by remember { mutableIntStateOf(0) }
    var crossfadePrevBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val crossfadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(targetAnimSet) {
        val nextSet = targetAnimSet
        if (nextSet == null) {
            crossfadePrevBitmap?.let { if (!it.isRecycled) it.recycle() }
            crossfadePrevBitmap = null
            currentFrames = emptyList()
            activeSetShown = null
            return@LaunchedEffect
        }

        val prevSet = activeSetShown
        val isSetSwitch = prevSet != null && prevSet != nextSet
        val snap = if (isSetSwitch && prevSet != null) {
            frameLoader.copyFrameSnapshot(prevSet, currentFrameIdx)
        } else {
            null
        }

        // Recycle any lingering crossfade snapshot first
        crossfadePrevBitmap?.let { if (!it.isRecycled) it.recycle() }
        crossfadePrevBitmap = snap

        val decoded = frameLoader.getOrLoadSet(nextSet)
        currentFrames = decoded
        activeSetShown = nextSet
        currentFrameIdx = 0

        if (snap != null) {
            launch {
                crossfadeAlpha.snapTo(0f)
                crossfadeAlpha.animateTo(
                    1f,
                    tween(durationMillis = YunaProceduralMotion.CROSSFADE_DURATION_MS.toInt(), easing = LinearEasing)
                )
                if (crossfadePrevBitmap === snap) {
                    crossfadePrevBitmap = null
                }
                if (!snap.isRecycled) snap.recycle()
            }
            launch {
                squashDelta.snapTo(-0.042f)
                squashDelta.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))
            }
        } else {
            crossfadeAlpha.snapTo(1f)
        }

        if (decoded.size > 1) {
            val startMs = System.currentTimeMillis()
            while (true) {
                delay(nextSet.frameDurationMs)
                val elapsed = System.currentTimeMillis() - startMs
                val nextIdx = YunaProceduralMotion.frameIndexForElapsed(elapsed, nextSet)
                if (nextIdx != currentFrameIdx) {
                    currentFrameIdx = nextIdx
                }
                if (!nextSet.looping && nextIdx >= decoded.size - 1) {
                    break
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            crossfadePrevBitmap?.let { if (!it.isRecycled) it.recycle() }
            crossfadePrevBitmap = null
        }
    }

    // Gentle sparkle burst on tap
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
    val crossfadePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val dstRect = remember { RectF() }

    val accentColor = when {
        isSharingScreen -> YunaHoodieMint
        isListening -> YunaHoodiePink
        effectiveTalking -> YunaEyeMintSpark
        expression == YunaExpression.HAPPY || danceSet != null -> YunaStarGold
        else -> YunaHairBase
    }

    val breathFreq = 2.0f * PI.toFloat() / 3.4f
    val weightShiftFreq = 2.0f * PI.toFloat() / 7.2f
    val footPinRatio = YunaAnimationSet.GROUNDED_FOOT_Y_FRACTION

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = accessibilityLabel }
    ) {
        // Ambient aura glow, sneaker contact shadow, floating pillow, and voice equalizer
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleFit = min(size.width / DESIGN_W, size.height / DESIGN_H)
            val drawW = DESIGN_W * scaleFit
            val drawH = DESIGN_H * scaleFit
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
            val shadowH = (10f * scaleFit).coerceAtLeast(6f) * (1f - liftFactor * 0.3f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A1030).copy(alpha = 0.40f * (1f - liftFactor)),
                        accentColor.copy(alpha = 0.12f * (1f - liftFactor)),
                        Color.Transparent
                    ),
                    center = Offset(cx, top + drawH * footPinRatio),
                    radius = shadowW * 0.55f
                ),
                topLeft = Offset(cx - shadowW / 2f, top + drawH * footPinRatio - shadowH / 2f),
                size = Size(shadowW, shadowH)
            )

            if (pillowEnabled && effectivePose != YunaCompanionPose.DANGLING) {
                val pillowBob = sin(timeSec * 2.2f) * 3.0f * scaleFit
                val pillowY = top + drawH * (
                    when (effectivePose) {
                        YunaCompanionPose.SLEEPING -> 0.80f
                        YunaCompanionPose.SITTING -> 0.85f
                        else -> 0.93f
                    }
                ) + pillowBob
                drawFloatingPillow(
                    cx = cx,
                    cy = pillowY,
                    width = drawW * 0.78f,
                    height = (18f * scaleFit).coerceAtLeast(12f)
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

        val isDangling = effectivePose == YunaCompanionPose.DANGLING
        val isWalkingSet = activeSetShown == YunaAnimationSet.WALK || activeSetShown == YunaAnimationSet.RUN || effectivePose == YunaCompanionPose.WALKING
        val flipX = if (outfit == YunaOutfit.SIGNATURE && isWalkingSet && !facingRight) -1f else 1f
        val walkBobY = if (isWalkingSet) abs(sin(timeSec * 7.2f)) * -2.2f else 0f
        val talkBobY = if (mouthActive && !isDangling && effectivePose != YunaCompanionPose.SLEEPING) abs(sin(timeSec * 6.0f)) * -2.0f else 0f
        val (breathSx, breathSy) = YunaProceduralMotion.breathingOffset(timeSec, motionGain * 0.2f)
        val (squashSx, squashSy) = YunaProceduralMotion.squashStretchScale(squashDelta.value)

        val activityTiltDeg = when {
            isDangling || effectivePose == YunaCompanionPose.SLEEPING || danceSet != null -> 0f
            expression == YunaExpression.THINKING -> -2.0f + sin(timeSec * 1.4f) * 0.6f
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

        if (nightGlowEnabled) Box(modifier = Modifier.testTag("yuna_night_glow"))
        if (chibiModeEnabled) Box(modifier = Modifier.testTag("yuna_chibi_active"))
        if (pillowEnabled) Box(modifier = Modifier.testTag("yuna_pillow_active"))
        if (selectedAccessory != YunaAccessory.NONE) Box(modifier = Modifier.testTag("yuna_accessory_${selectedAccessory.id}"))
        if (isIdleLeaning) Box(modifier = Modifier.testTag("yuna_idle_leaning"))
        activeSetShown?.let { setShown ->
            Box(modifier = Modifier.testTag("yuna_anim_set_${setShown.id}"))
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = chibiScaleY * leanScale * squashSy * breathSy
                    scaleX = flipX * chibiScaleX * leanScale * squashSx * breathSx
                    translationX = if (isDangling) 0f else wiggleShiftDp.dp.toPx()
                    rotationZ = if (isDangling) dragTiltDeg.coerceIn(-18f, 18f) else (activityTiltDeg + wiggleTiltDeg + leanTiltDeg)
                    transformOrigin = if (isDangling) TransformOrigin(0.5f, 0.14f) else TransformOrigin(0.5f, footPinRatio)
                }
        ) {
            val activeBitmap: Bitmap? = if (targetAnimSet != null && currentFrames.isNotEmpty()) {
                val safeIdx = currentFrameIdx.coerceIn(0, currentFrames.lastIndex)
                currentFrames[safeIdx].takeIf { !it.isRecycled }
            } else {
                singleFallbackBitmap?.takeIf { !it.isRecycled }
            }
            val bmp = activeBitmap ?: return@Canvas

            val scaleFit = min(size.width / DESIGN_W, size.height / DESIGN_H)
            val drawW = DESIGN_W * scaleFit
            val drawH = DESIGN_H * scaleFit
            val left = (size.width - drawW) / 2f
            val top = (size.height - drawH) / 2f

            // Draw outgoing transition frame fading out briefly during 160ms crossfade
            val prevSnap = crossfadePrevBitmap
            val cfAlpha = crossfadeAlpha.value
            if (prevSnap != null && !prevSnap.isRecycled && cfAlpha < 0.99f) {
                crossfadePaint.alpha = ((1f - cfAlpha) * 255f).roundToInt().coerceIn(0, 255)
                dstRect.set(left, top, left + drawW, top + drawH)
                drawContext.canvas.nativeCanvas.drawBitmap(prevSnap, null, dstRect, crossfadePaint)
            }

            val breath = sin(timeSec * breathFreq) * motionGain * 0.15f
            val weightShift = if (effectivePose == YunaCompanionPose.SITTING || effectivePose == YunaCompanionPose.SLEEPING || isDangling || danceSet != null) {
                0f
            } else {
                sin(timeSec * weightShiftFreq) * motionGain * 0.15f
            }
            val gazeX = smoothLookX.value.coerceIn(-1f, 1f) * if (flipX < 0f) -1f else 1f
            val gazeY = (smoothLookY.value + if (effectivePose == YunaCompanionPose.SLEEPING) 0.14f else 0f).coerceIn(-1f, 1f)

            var idx = 0
            for (row in 0..MESH_ROWS) {
                val v = row.toFloat() / MESH_ROWS
                val baseY = top + v * drawH
                val heightAboveFeet = (footPinRatio - v).coerceAtLeast(0f)
                val headEnv = exp(-((v - 0.15f) / 0.16f).pow(2f))
                val chestEnv = exp(-((v - 0.34f) / 0.16f).pow(2f))

                for (col in 0..MESH_COLS) {
                    val u = col.toFloat() / MESH_COLS
                    val baseX = left + u * drawW
                    val cu = u - 0.5f

                    var dx = weightShift * 0.4f * heightAboveFeet
                    var dy = ((jumpY.value * 0.65f) + walkBobY + talkBobY) * scaleFit

                    dy -= breath * 0.3f * chestEnv
                    dx += cu * breath * 0.4f * chestEnv

                    dx += gazeX * 2.8f * headEnv
                    dy += gazeY * 1.9f * headEnv

                    verts[idx++] = baseX + dx * scaleFit
                    verts[idx++] = baseY + dy * scaleFit
                }
            }

            paint.alpha = (cfAlpha * 255f).roundToInt().coerceIn(0, 255)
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

            // Procedural blinking on open-eye frontal poses (skipped when sleeping/laughing/crying/yawning/spinning)
            val supportsBlink = outfit == YunaOutfit.SIGNATURE &&
                (activeSetShown?.supportsBlink == true) &&
                !isDangling &&
                !isWalkingSet
            val blink = YunaProceduralMotion.blinkClosureAt(timeSec, supportsBlink)
            if (blink > 0.08f) {
                drawSoftEyelidBlink(
                    left = left,
                    top = top,
                    drawW = drawW,
                    drawH = drawH,
                    gazeOffsetX = gazeX * 2.8f * scaleFit,
                    gazeOffsetY = (gazeY * 1.9f + (jumpY.value * 0.65f) + talkBobY) * scaleFit,
                    closure = blink
                )
            }

            // Draw selected hat or halo aligned above Yuna's crown
            if (selectedAccessory != YunaAccessory.NONE) {
                val crownFraction = when (effectivePose) {
                    YunaCompanionPose.SLEEPING -> 0.28f
                    YunaCompanionPose.SITTING -> 0.14f
                    YunaCompanionPose.DANGLING -> 0.08f
                    else -> 0.09f
                }
                val crownX = (size.width / 2f) + gazeX * 2.8f * scaleFit
                val crownY = top + drawH * crownFraction + ((jumpY.value * 0.65f) + walkBobY + talkBobY) * scaleFit
                drawYunaAccessory(
                    accessory = selectedAccessory,
                    crownX = crownX,
                    crownY = crownY,
                    headW = drawW * 0.44f,
                    bobOffset = sin(timeSec * 2.8f) * 2.0f * scaleFit
                )
            }
        }
    }
}

internal fun DrawScope.drawSoftEyelidBlink(
    left: Float,
    top: Float,
    drawW: Float,
    drawH: Float,
    gazeOffsetX: Float,
    gazeOffsetY: Float,
    closure: Float
) {
    val eyeY = top + drawH * 0.171f + gazeOffsetY
    val leftEyeCx = left + drawW * 0.450f + gazeOffsetX
    val rightEyeCx = left + drawW * 0.550f + gazeOffsetX
    val eyeHalfW = drawW * 0.036f
    val lidH = drawH * 0.020f * closure
    val lashColor = Color(0xFF3E2B56).copy(alpha = (0.72f * closure).coerceIn(0f, 0.85f))
    val lidFill = Color(0xFFFCE9E6).copy(alpha = (0.72f * closure).coerceIn(0f, 0.82f))

    listOf(leftEyeCx, rightEyeCx).forEach { ecx ->
        drawOval(
            color = lidFill,
            topLeft = Offset(ecx - eyeHalfW, eyeY - lidH * 0.65f),
            size = Size(eyeHalfW * 2f, lidH * 1.3f)
        )
        val arc = Path().apply {
            moveTo(ecx - eyeHalfW, eyeY)
            quadraticTo(ecx, eyeY + lidH * 0.7f, ecx + eyeHalfW, eyeY)
        }
        drawPath(
            path = arc,
            color = lashColor,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = (drawW * 0.011f).coerceAtLeast(1.8f),
                cap = StrokeCap.Round
            )
        )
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
