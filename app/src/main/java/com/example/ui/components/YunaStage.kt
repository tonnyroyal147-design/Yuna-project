package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VrmStageState
import com.example.model.YunaAccessory
import com.example.model.YunaAnimationSet
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.model.YunaTouchZone
import com.example.model.detectYunaTouchZone
import com.example.ui.theme.LocalYunaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dreamy animated pastel cyber-studio backdrop with drifting stars & subtle grid.
 */
@Composable
fun YunaPastelBackdrop(modifier: Modifier = Modifier) {
    val extras = LocalYunaColors.current
    val infinite = rememberInfiniteTransition(label = "bg_drift")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(extras.bgTop, extras.bgMid, extras.bgBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                color = extras.lavenderPill.copy(alpha = 0.34f),
                radius = w * 0.42f,
                center = Offset(w * 0.18f + sin(drift) * 16f, h * 0.16f)
            )
            drawCircle(
                color = extras.pinkPill.copy(alpha = 0.28f),
                radius = w * 0.36f,
                center = Offset(w * 0.84f - sin(drift) * 14f, h * 0.24f)
            )
            drawCircle(
                color = extras.mintPill.copy(alpha = 0.26f),
                radius = w * 0.44f,
                center = Offset(w * 0.52f, h * 0.82f + sin(drift * 0.8f) * 14f)
            )

            val step = 52.dp.toPx()
            val dotColor = extras.sparkleColor.copy(alpha = 0.08f)
            var gx = step / 2f
            while (gx < w) {
                var gy = step / 2f
                while (gy < h) {
                    drawCircle(color = dotColor, radius = 1.6f, center = Offset(gx, gy))
                    gy += step
                }
                gx += step
            }

            val starCoords = listOf(
                0.12f to 0.14f, 0.28f to 0.08f, 0.72f to 0.12f,
                0.88f to 0.22f, 0.16f to 0.42f, 0.82f to 0.46f,
                0.44f to 0.18f, 0.62f to 0.32f
            )
            starCoords.forEachIndexed { idx, (fx, fy) ->
                val twinkle = 0.35f + 0.65f * ((sin(drift * 2f + idx * 1.1f) + 1f) * 0.5f)
                val r = (5f + (idx % 3) * 3f) * (0.7f + twinkle * 0.4f)
                val cx = w * fx
                val cy = h * fy + sin(drift + idx) * 6f
                val star = Path().apply {
                    moveTo(cx, cy - r)
                    quadraticTo(cx, cy, cx + r, cy)
                    quadraticTo(cx, cy, cx, cy + r)
                    quadraticTo(cx, cy, cx - r, cy)
                    quadraticTo(cx, cy, cx, cy - r)
                    close()
                }
                drawPath(star, extras.sparkleColor.copy(alpha = twinkle * 0.75f))
            }
        }
    }
}

/**
 * Interactive stage hosting either the Three.js + @pixiv/three-vrm 3D WebView stage
 * (when [VrmStageState.useVrmMode] is enabled) or the lively 2D Yuna companion who
 * walks smoothly along the edges, sits on the bottom edge, naps when idle, dangles
 * with soft pendulum sway while dragged, bounces softly when dropped, and smiles on head pats.
 */
@Composable
fun YunaStage(
    expression: YunaExpression,
    outfit: YunaOutfit = YunaOutfit.SIGNATURE,
    speechBubble: String,
    autoWalkEnabled: Boolean,
    isSleeping: Boolean,
    isTalking: Boolean,
    isListening: Boolean,
    isSharingScreen: Boolean,
    reactionBurstId: Long,
    vrmState: VrmStageState,
    onCommandDispatched: (Long) -> Unit,
    onVrmStatusJson: (String) -> Unit,
    onTap: () -> Unit,
    onDragChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    compactAvatar: Boolean = false,
    onHeadPat: () -> Unit = onTap,
    onBodyTap: () -> Unit = onTap,
    onTouchZone: ((YunaTouchZone) -> Unit)? = null,
    isMusicDancing: Boolean = false,
    avatarScaleMultiplier: Float = 1f,
    isHidden: Boolean = false,
    onRestoreHidden: () -> Unit = {},
    onRadialTalk: () -> Unit = {},
    onRadialSleep: () -> Unit = {},
    onRadialSize: () -> Unit = {},
    onRadialOutfit: () -> Unit = {},
    onRadialHide: () -> Unit = {},
    chibiModeEnabled: Boolean = false,
    nightGlowEnabled: Boolean = false,
    pillowEnabled: Boolean = false,
    selectedAccessory: YunaAccessory = YunaAccessory.NONE,
    isIdleLeaning: Boolean = false,
    isFocusBuddyActive: Boolean = false,
    activeReaction: YunaAnimationSet? = null,
    previewAnimationSet: YunaAnimationSet? = null
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val extras = LocalYunaColors.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        // Reserve clean headroom above Yuna's head so top bar + speech bubble never overlap her face
        val hasBubble = speechBubble.isNotBlank()
        val bubbleHeadroomDp = if (maxH < with(density) { 360.dp.toPx() }) 68.dp else 84.dp
        val topReserve = with(density) { (if (hasBubble) bubbleHeadroomDp else 48.dp).toPx() }
        val bottomReserve = with(density) { 4.dp.toPx() }
        val availableForBody = (maxH - topReserve - bottomReserve).coerceAtLeast(with(density) { 100.dp.toPx() })
        // Keep full body height inside the available stage height AND width on small screens
        val maxByWidth = ((maxW - with(density) { 78.dp.toPx() }) * 1.5f).coerceAtLeast(with(density) { 100.dp.toPx() })
        val baseHeightPx = availableForBody
            .coerceAtMost(maxByWidth)
            .coerceAtMost(with(density) { if (compactAvatar) 380.dp.toPx() else 520.dp.toPx() })
        val effectiveScale = avatarScaleMultiplier.coerceIn(0.75f, 1.18f) * if (chibiModeEnabled) 0.78f else 1f
        val targetHeightPx = (baseHeightPx * effectiveScale)
            .coerceAtMost(availableForBody)
            .coerceAtMost(maxByWidth)
            .coerceAtLeast(with(density) { 88.dp.toPx() })
        val avatarHeightDp = with(density) { targetHeightPx.toDp() }
        val avatarWidthDp = avatarHeightDp * (2f / 3f)
        val avatarWPx = with(density) { avatarWidthDp.toPx() }
        val avatarHPx = targetHeightPx

        val minX = with(density) { 6.dp.toPx() }
        val maxX = (maxW - avatarWPx - with(density) { 62.dp.toPx() }).coerceAtLeast(minX)
        val groundedY = (maxH - avatarHPx - bottomReserve).coerceAtLeast(topReserve)
        val minY = topReserve.coerceAtMost(groundedY)
        val maxY = groundedY
        val homeX = ((maxW - avatarWPx) / 2f).coerceIn(minX, maxX)

        val offsetX = remember { Animatable(homeX) }
        val offsetY = remember { Animatable(groundedY) }
        val dragTilt = remember { Animatable(0f) }

        var isDragged by remember { mutableStateOf(false) }
        var companionPose by remember { mutableStateOf(YunaCompanionPose.IDLE) }
        var tempReactionPose by remember { mutableStateOf<YunaCompanionPose?>(null) }
        var walkFrame by remember { mutableIntStateOf(0) }
        var facingRight by remember { mutableStateOf(false) }
        var wiggleBurstId by remember { mutableLongStateOf(0L) }
        var lookTargetX by remember { mutableFloatStateOf(0f) }
        var lookTargetY by remember { mutableFloatStateOf(0f) }
        var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
        var showRadialMenu by remember { mutableStateOf(false) }

        val reactionPose = tempReactionPose
        val isThinkingNow = expression == YunaExpression.THINKING
        val isActivelyBusy = isTalking || isListening || isThinkingNow || expression == YunaExpression.SURPRISED
        val activePose = when {
            isDragged -> YunaCompanionPose.DANGLING
            isSleeping -> YunaCompanionPose.SLEEPING
            isListening || isThinkingNow -> YunaCompanionPose.IDLE
            isFocusBuddyActive && !isTalking -> YunaCompanionPose.SITTING
            isTalking || expression == YunaExpression.TALKING -> YunaCompanionPose.WAVING
            isIdleLeaning -> YunaCompanionPose.WAVING
            reactionPose != null -> reactionPose
            isFocusBuddyActive -> YunaCompanionPose.SITTING
            else -> companionPose
        }

        // Briefly celebrate/wave on happy bursts (keep SURPRISED sprite clear on torso/leg wiggles)
        LaunchedEffect(reactionBurstId) {
            if (reactionBurstId > 0L && !isDragged && !isSleeping && expression != YunaExpression.SURPRISED) {
                tempReactionPose = if (expression == YunaExpression.HAPPY) {
                    YunaCompanionPose.CHEERING
                } else {
                    YunaCompanionPose.WAVING
                }
                delay(1600L)
                tempReactionPose = null
            }
        }

        // Keep Yuna cleanly inside bounds when stage resizes (smooth, never teleports)
        LaunchedEffect(minX, maxX, groundedY) {
            if (!isDragged) {
                val clampedX = offsetX.value.coerceIn(minX, maxX)
                if (clampedX != offsetX.value) {
                    launch {
                        offsetX.animateTo(
                            clampedX,
                            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
                        )
                    }
                }
                if (abs(offsetY.value - groundedY) > 1f) {
                    launch {
                        offsetY.animateTo(
                            groundedY,
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                }
            }
        }

        // Reset gaze gently toward user when sleeping
        LaunchedEffect(isSleeping) {
            if (isSleeping) {
                lookTargetX = 0f
                lookTargetY = 0.18f
                companionPose = YunaCompanionPose.SLEEPING
                if (!isDragged && abs(offsetY.value - groundedY) > 1f) {
                    offsetY.animateTo(
                        groundedY,
                        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow)
                    )
                }
            } else if (!isDragged && companionPose == YunaCompanionPose.SLEEPING) {
                companionPose = YunaCompanionPose.WAVING
                delay(1200L)
                companionPose = YunaCompanionPose.IDLE
            }
        }

        // Stride frame toggle while smoothly walking
        LaunchedEffect(activePose) {
            if (activePose == YunaCompanionPose.WALKING) {
                while (true) {
                    delay(260L)
                    walkFrame = (walkFrame + 1) % 2
                }
            } else {
                walkFrame = 0
            }
        }

        // Smooth autonomous edge walking & sitting loop (never teleports!)
        LaunchedEffect(
            autoWalkEnabled,
            isSleeping,
            isDragged,
            isTalking,
            isListening,
            isThinkingNow,
            isFocusBuddyActive,
            isMusicDancing,
            isIdleLeaning,
            vrmState.useVrmMode,
            minX,
            maxX,
            groundedY
        ) {
            if (vrmState.useVrmMode || isDragged || isSleeping || isTalking || isListening || isThinkingNow || isMusicDancing || isIdleLeaning) {
                return@LaunchedEffect
            }
            if (isFocusBuddyActive || !autoWalkEnabled || (maxX - minX) < with(density) { 18.dp.toPx() }) {
                companionPose = YunaCompanionPose.SITTING
                return@LaunchedEffect
            }
            val waypoints = if (abs(offsetX.value - maxX) < abs(offsetX.value - minX)) {
                listOf(minX, maxX)
            } else {
                listOf(maxX, minX)
            }
            var stepIndex = 0
            companionPose = YunaCompanionPose.WAVING
            delay(1400L)
            while (true) {
                // Sit calmly on the bottom edge between strolls
                companionPose = YunaCompanionPose.SITTING
                delay(3800L)

                // Pick next edge waypoint smoothly (always move to the opposite edge if close to current)
                var targetX = waypoints[stepIndex % waypoints.size].coerceIn(minX, maxX)
                stepIndex++
                if (abs(targetX - offsetX.value) <= 6f) {
                    targetX = if (abs(offsetX.value - minX) > abs(offsetX.value - maxX)) minX else maxX
                }
                val distPx = abs(targetX - offsetX.value)
                if (distPx > 6f) {
                    facingRight = targetX > offsetX.value
                    companionPose = YunaCompanionPose.WALKING
                    val speedPxPerSec = with(density) { 46.dp.toPx() }.coerceAtLeast(32f)
                    val durationMs = ((distPx / speedPxPerSec) * 1000f).roundToInt().coerceIn(900, 4200)
                    offsetX.animateTo(
                        targetValue = targetX,
                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                    )
                }

                // Pause briefly at the edge with a friendly wave before sitting again
                facingRight = false
                companionPose = if (stepIndex % 2 == 0) YunaCompanionPose.WAVING else YunaCompanionPose.SITTING
                delay(if (companionPose == YunaCompanionPose.WAVING) 1600L else 2800L)
            }
        }

        // Track pointer position for smooth head/eye gaze tracking
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(maxW, maxH) {
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent()
                            val p = event.changes.firstOrNull()
                            if (p != null && p.pressed) {
                                val cx = if (vrmState.useVrmMode) maxW / 2f else offsetX.value + avatarWPx / 2f
                                val cy = if (vrmState.useVrmMode) maxH * 0.28f else offsetY.value + avatarHPx * 0.18f
                                lookTargetX = ((p.position.x - cx) / (maxW * 0.45f)).coerceIn(-1f, 1f)
                                lookTargetY = ((p.position.y - cy) / (maxH * 0.55f)).coerceIn(-1f, 1f)
                            } else {
                                break
                            }
                        }
                    }
                }
        ) {
            if (vrmState.useVrmMode && !isHidden) {
                // Full-stage Three.js + @pixiv/three-vrm + @pixiv/three-vrm-animation canvas
                YunaVrmWebView(
                    lookTargetX = lookTargetX,
                    lookTargetY = lookTargetY,
                    voiceVolume = vrmState.voiceVolume,
                    moodName = when {
                        isSleeping -> "sleepy"
                        else -> expression.name.lowercase()
                    },
                    bottomInsetFraction = if (compactAvatar) 0.04f else 0.02f,
                    pendingCommand = vrmState.pendingCommand,
                    onCommandDispatched = onCommandDispatched,
                    onVrmStatusJson = onVrmStatusJson,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("yuna_vrm_webview")
                )
            } else if (isHidden) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    onClick = onRestoreHidden,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .testTag("show_yuna_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.show_yuna_pill),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                // Lively 2D companion: drags with dangling sway, bounces softly on drop, smiles on head pat,
                // and opens a round quick-action menu on long-press
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                        .size(width = avatarWidthDp, height = avatarHeightDp)
                        .semantics {
                            stateDescription = when {
                                isIdleLeaning && !isDragged && !isSleeping -> "LEANING_WAVE"
                                isMusicDancing && !isDragged && !isSleeping && !isActivelyBusy && !isFocusBuddyActive && tempReactionPose == null -> "DANCING"
                                else -> activePose.name
                            }
                        }
                        .testTag("yuna_avatar")
                        .pointerInput(minX, maxX, minY, maxY, groundedY) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragged = true
                                    tempReactionPose = null
                                    facingRight = false
                                    onDragChanged(true)
                                },
                                onDragEnd = {
                                    isDragged = false
                                    onDragChanged(false)
                                    scope.launch {
                                        dragTilt.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                    scope.launch {
                                        offsetY.animateTo(
                                            groundedY,
                                            spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                        if (!isSleeping) {
                                            tempReactionPose = YunaCompanionPose.SITTING
                                        }
                                    }
                                },
                                onDragCancel = {
                                    isDragged = false
                                    onDragChanged(false)
                                    scope.launch {
                                        dragTilt.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                    scope.launch {
                                        offsetY.animateTo(
                                            groundedY,
                                            spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val targetTilt = (-dragAmount.x * 1.15f).coerceIn(-18f, 18f)
                                    scope.launch {
                                        offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minX, maxX))
                                        offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minY, maxY))
                                    }
                                    scope.launch {
                                        dragTilt.snapTo(dragTilt.value * 0.65f + targetTilt * 0.35f)
                                    }
                                }
                            )
                        }
                        .pointerInput(avatarWPx, avatarHPx) {
                            detectTapGestures(
                                onLongPress = {
                                    showRadialMenu = true
                                },
                                onTap = { localOffset ->
                                    if (showRadialMenu) {
                                        showRadialMenu = false
                                        return@detectTapGestures
                                    }
                                    val xFrac = if (avatarWPx > 0f) localOffset.x / avatarWPx else 0.5f
                                    val yFrac = if (avatarHPx > 0f) localOffset.y / avatarHPx else 0.5f
                                    val zone = detectYunaTouchZone(xFrac, yFrac)
                                    if (onTouchZone != null) {
                                        onTouchZone(zone)
                                    } else if (zone == YunaTouchZone.HEAD) {
                                        onHeadPat()
                                    } else {
                                        onBodyTap()
                                    }
                                    when (zone) {
                                        YunaTouchZone.HEAD -> {
                                            scope.launch {
                                                tempReactionPose = YunaCompanionPose.CHEERING
                                                delay(1800L)
                                                if (tempReactionPose == YunaCompanionPose.CHEERING) {
                                                    tempReactionPose = null
                                                }
                                            }
                                        }
                                        YunaTouchZone.ARMS -> {
                                            scope.launch {
                                                tempReactionPose = YunaCompanionPose.WAVING
                                                delay(1800L)
                                                if (tempReactionPose == YunaCompanionPose.WAVING) {
                                                    tempReactionPose = null
                                                }
                                            }
                                        }
                                        YunaTouchZone.FACE -> {
                                            tempReactionPose = null
                                            wiggleBurstId += 1L
                                        }
                                        YunaTouchZone.TORSO -> {
                                            tempReactionPose = null
                                            wiggleBurstId += 1L
                                        }
                                        YunaTouchZone.LEGS -> {
                                            tempReactionPose = YunaCompanionPose.WALKING
                                            wiggleBurstId += 1L
                                            scope.launch {
                                                delay(1100L)
                                                if (tempReactionPose == YunaCompanionPose.WALKING) {
                                                    tempReactionPose = null
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    YunaAvatar(
                        expression = expression,
                        outfit = outfit,
                        isTalking = isTalking,
                        isListening = isListening,
                        isSharingScreen = isSharingScreen,
                        isDragged = isDragged,
                        voiceVolume = vrmState.voiceVolume,
                        lookTargetX = lookTargetX,
                        lookTargetY = lookTargetY,
                        liveMotionEnabled = autoWalkEnabled,
                        reactionBurstId = reactionBurstId,
                        accessibilityLabel = stringResource(R.string.cd_yuna_avatar),
                        pose = activePose,
                        walkFrame = walkFrame,
                        facingRight = facingRight,
                        dragTiltDeg = dragTilt.value,
                        wiggleBurstId = wiggleBurstId,
                        isDancingToMusic = isMusicDancing,
                        chibiModeEnabled = chibiModeEnabled,
                        nightGlowEnabled = nightGlowEnabled,
                        pillowEnabled = pillowEnabled,
                        selectedAccessory = selectedAccessory,
                        isIdleLeaning = isIdleLeaning,
                        activeReaction = activeReaction,
                        previewAnimationSet = previewAnimationSet
                    )
                }
            }

            // Long-press circular radial menu (Talk, Sleep/Wake, Size, Outfit, Hide)
            if (showRadialMenu && !isHidden) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("radial_menu_scrim")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showRadialMenu = false }
                        )
                )
                val radiusPx = with(density) { 68.dp.toPx() }
                val btnPx = with(density) { 52.dp.toPx() }
                val edgePadPx = with(density) { 10.dp.toPx() }
                val centerMinX = edgePadPx + radiusPx + btnPx / 2f
                val centerMaxX = (maxW - edgePadPx - radiusPx - btnPx / 2f).coerceAtLeast(centerMinX)
                val centerMinY = edgePadPx + radiusPx + btnPx / 2f
                val centerMaxY = (maxH - edgePadPx - radiusPx - btnPx / 2f).coerceAtLeast(centerMinY)
                val menuCx = (offsetX.value + avatarWPx / 2f).coerceIn(centerMinX, centerMaxX)
                val menuCy = (offsetY.value + avatarHPx * 0.45f).coerceIn(centerMinY, centerMaxY)

                val items = listOf(
                    Triple("radial_menu_talk", stringResource(R.string.radial_talk), Icons.Rounded.Mic) to { onRadialTalk() },
                    Triple(
                        "radial_menu_sleep",
                        stringResource(if (isSleeping) R.string.radial_wake else R.string.radial_sleep),
                        if (isSleeping) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
                    ) to { onRadialSleep() },
                    Triple("radial_menu_size", stringResource(R.string.radial_size), Icons.Rounded.ZoomIn) to { onRadialSize() },
                    Triple("radial_menu_outfit", stringResource(R.string.radial_outfit), Icons.Rounded.Checkroom) to { onRadialOutfit() },
                    Triple("radial_menu_hide", stringResource(R.string.radial_hide), Icons.Rounded.VisibilityOff) to { onRadialHide() }
                )

                Box(modifier = Modifier.fillMaxSize().testTag("radial_menu")) {
                    items.forEachIndexed { idx, (meta, action) ->
                        val (tag, label, icon) = meta
                        val angleRad = (-90.0 + idx * (360.0 / items.size)) * PI / 180.0
                        val bx = menuCx + (cos(angleRad) * radiusPx).toFloat() - btnPx / 2f
                        val by = menuCy + (sin(angleRad) * radiusPx).toFloat() - btnPx / 2f
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            onClick = {
                                showRadialMenu = false
                                action()
                            },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                                .size(52.dp)
                                .testTag(tag)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }
                }
            }

            // Floating frosted speech bubble placed strictly ABOVE her head, never over her face
            val marginPx = with(density) { 8.dp.toPx() }
            val gapAboveHeadPx = with(density) { 6.dp.toPx() }
            val measuredW = if (bubbleSize.width > 0) bubbleSize.width.toFloat() else with(density) { 188.dp.toPx() }
            val measuredH = if (bubbleSize.height > 0) bubbleSize.height.toFloat() else with(density) { 42.dp.toPx() }
            val anchorX = if (vrmState.useVrmMode) maxW / 2f else offsetX.value + avatarWPx / 2f
            val headTopY = if (vrmState.useVrmMode) topReserve + with(density) { 16.dp.toPx() } else offsetY.value

            AnimatedVisibility(
                visible = !isHidden && speechBubble.isNotBlank(),
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .onSizeChanged { bubbleSize = it }
                    .offset {
                        val bx = (anchorX - measuredW / 2f)
                            .coerceIn(marginPx, (maxW - measuredW - marginPx).coerceAtLeast(marginPx))
                        val by = (headTopY - gapAboveHeadPx - measuredH)
                            .coerceAtLeast(with(density) { 4.dp.toPx() })
                        IntOffset(bx.roundToInt(), by.roundToInt())
                    }
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)),
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 216.dp)
                        .shadow(8.dp, RoundedCornerShape(18.dp), ambientColor = extras.shadowTint, spotColor = extras.shadowTint)
                        .testTag("yuna_speech_bubble")
                ) {
                    Text(
                        text = speechBubble,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
