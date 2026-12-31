package com.example.service

import com.example.model.YunaAnimationSet
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.model.YunaTouchZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FloatingOverlaySnapshot(
    val isRunning: Boolean = false,
    val isHidden: Boolean = false,
    val isBallOnly: Boolean = false,
    val startedByShare: Boolean = false,
    val tempHiddenForCapture: Boolean = false,
    val isLookingAtScreen: Boolean = false,
    val calmModeEnabled: Boolean = false,
    val chibiModeEnabled: Boolean = false,
    val climbObjectsEnabled: Boolean = false,
    val sizeScale: Float = 1.0f,
    val opacity: Float = 1.0f,
    val posXFraction: Float = 0.78f,
    val posYFraction: Float = 0.72f,
    val ballOnRightEdge: Boolean = true,
    val ballPosYFraction: Float = 0.62f,
    val bubbleDurationSeconds: Int = FloatingYunaStateHolder.DEFAULT_BUBBLE_DURATION_SEC,
    val bubbleOpacity: Float = FloatingYunaStateHolder.DEFAULT_BUBBLE_OPACITY,
    val pinnedBallShortcuts: List<String> = BallPinnedShortcut.DEFAULT_PINNED_IDS,
    val recentBallTool: RecentBallTool? = null,
    val isTorchOn: Boolean = false,
    val outfit: YunaOutfit = YunaOutfit.SIGNATURE,
    val autoWalkEnabled: Boolean = true,
    val isSleeping: Boolean = false,
    val isMusicDancing: Boolean = false,
    val avatarMaskActive: Boolean = false,
    val activeReaction: YunaAnimationSet? = null
)

data class TouchZoneReaction(
    val expression: YunaExpression,
    val pose: YunaCompanionPose?,
    val wiggle: Boolean,
    val lines: List<String>
)

object YunaTouchReactions {
    fun forZone(zone: YunaTouchZone): TouchZoneReaction = when (zone) {
        YunaTouchZone.HEAD -> TouchZoneReaction(
            expression = YunaExpression.HAPPY,
            pose = YunaCompanionPose.CHEERING,
            wiggle = false,
            lines = listOf(
                "Hehe, thanks for the head pat~",
                "Aww, that feels cozy! Instant smile boost!",
                "Pat pat! Ready to help with whatever you need!"
            )
        )
        YunaTouchZone.FACE -> TouchZoneReaction(
            expression = YunaExpression.SURPRISED,
            pose = YunaCompanionPose.IDLE,
            wiggle = true,
            lines = listOf(
                "Boop! Got my nose~",
                "Eep! Cheek boop alert!",
                "Hey hey, gentle on the nose!"
            )
        )
        YunaTouchZone.ARMS -> TouchZoneReaction(
            expression = YunaExpression.HAPPY,
            pose = YunaCompanionPose.WAVING,
            wiggle = false,
            lines = listOf(
                "High five! We got this!",
                "Wave wave~ Ready for action!",
                "Tag team buddy reporting in!"
            )
        )
        YunaTouchZone.TORSO -> TouchZoneReaction(
            expression = YunaExpression.SURPRISED,
            pose = null,
            wiggle = true,
            lines = listOf(
                "Eep! My cozy hoodie!",
                "Whoa! Surprise poke!",
                "Tickle alert! Still ready to help though!"
            )
        )
        YunaTouchZone.LEGS -> TouchZoneReaction(
            expression = YunaExpression.SURPRISED,
            pose = YunaCompanionPose.WALKING,
            wiggle = true,
            lines = listOf(
                "Whoa, watch the sneakers!",
                "Hop hop! Want me to take a stroll?",
                "Careful~ ticklish ankles!"
            )
        )
    }
}

object FloatingYunaStateHolder {
    const val MIN_BUBBLE_DURATION_SEC = 5
    const val MAX_BUBBLE_DURATION_SEC = 60
    const val DEFAULT_BUBBLE_DURATION_SEC = 30
    const val MIN_BUBBLE_OPACITY = 0.35f
    const val MAX_BUBBLE_OPACITY = 1.0f
    const val DEFAULT_BUBBLE_OPACITY = 0.95f

    private val _state = MutableStateFlow(FloatingOverlaySnapshot())
    val state: StateFlow<FloatingOverlaySnapshot> = _state.asStateFlow()

    fun clampBubbleDurationSeconds(seconds: Int): Int =
        seconds.coerceIn(MIN_BUBBLE_DURATION_SEC, MAX_BUBBLE_DURATION_SEC)

    fun clampBubbleOpacity(opacity: Float): Float =
        opacity.coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY)

    fun bubbleTimeoutMs(seconds: Int): Long =
        clampBubbleDurationSeconds(seconds) * 1_000L

    fun shouldUseBallOnly(
        extraBallOnly: Boolean,
        isSharingScreen: Boolean,
        isWatchWithMeActive: Boolean
    ): Boolean = extraBallOnly || (isSharingScreen && !isWatchWithMeActive)

    fun recordRecentTool(tool: RecentBallTool) {
        _state.update { it.copy(recentBallTool = tool) }
    }

    fun update(transform: (FloatingOverlaySnapshot) -> FloatingOverlaySnapshot) {
        _state.update(transform)
    }

    fun clampPositionForScreen(
        xFraction: Float,
        yFraction: Float,
        screenW: Int,
        screenH: Int,
        windowW: Int,
        windowH: Int
    ): Pair<Int, Int> {
        val maxX = (screenW - windowW).coerceAtLeast(0)
        val maxY = (screenH - windowH).coerceAtLeast(0)
        val x = (xFraction.coerceIn(0f, 1f) * maxX).toInt().coerceIn(0, maxX)
        val y = (yFraction.coerceIn(0f, 1f) * maxY).toInt().coerceIn(0, maxY)
        return x to y
    }

    fun toNormalizedFraction(
        xPx: Int,
        yPx: Int,
        screenW: Int,
        screenH: Int,
        windowW: Int,
        windowH: Int
    ): Pair<Float, Float> {
        val maxX = (screenW - windowW).coerceAtLeast(1)
        val maxY = (screenH - windowH).coerceAtLeast(1)
        return (xPx.toFloat() / maxX).coerceIn(0f, 1f) to (yPx.toFloat() / maxY).coerceIn(0f, 1f)
    }
}
