package com.example.service

import kotlin.math.roundToInt
import kotlin.random.Random

enum class FloatingMotionState {
    WALK,
    CLIMB,
    HANG,
    JUMP,
    FALL,
    SIT,
    PEEK
}

enum class ScreenEdge {
    BOTTOM,
    LEFT,
    RIGHT,
    TOP
}

data class FloatingMotionSnapshot(
    val state: FloatingMotionState = FloatingMotionState.SIT,
    val edge: ScreenEdge = ScreenEdge.BOTTOM,
    val x: Int = 0,
    val y: Int = 0,
    val facingRight: Boolean = false,
    val tiltDeg: Float = 0f,
    val walkFrame: Int = 0
)

/**
 * Pure Kotlin movement planner driving floating Yuna's varied screen-edge choreography:
 * - States: WALK, CLIMB, HANG, JUMP, FALL, SIT, PEEK.
 * - Climbs left/right edges, hangs from top edge and drops down, exits any edge and
 *   reappears from another (often peeking first), and varies paths instead of one straight line.
 * - In Calm mode, keeps Yuna strictly tucked along screen edges without crossing the middle.
 */
class FloatingPathPlanner(
    private val random: Random = Random.Default
) {
    var state: FloatingMotionState = FloatingMotionState.SIT
        private set
    var edge: ScreenEdge = ScreenEdge.BOTTOM
        private set
    var facingRight: Boolean = false
        private set
    var tiltDeg: Float = 0f
        private set
    var walkFrame: Int = 0
        private set

    private var screenW = 1080
    private var screenH = 2200
    private var winW = 220
    private var winH = 330

    private var startX = 0
    private var startY = 0
    private var targetX = 0
    private var targetY = 0
    private var progress = 1f
    private var stepTicks = 0
    private var pauseUntilMs = 0L
    private var exitingToEdge: ScreenEdge? = null
    private var pendingReappearEdge: ScreenEdge? = null
    private var pendingPeekFirst = false
    private var jumpPeakHeightPx = 180f

    fun updateBounds(screenW: Int, screenH: Int, winW: Int, winH: Int) {
        this.screenW = screenW.coerceAtLeast(320)
        this.screenH = screenH.coerceAtLeast(480)
        this.winW = winW.coerceAtLeast(48)
        this.winH = winH.coerceAtLeast(64)
    }

    fun snapAfterDragOrDrop(x: Int, y: Int, nowMs: Long): FloatingMotionSnapshot {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)
        val clampedX = x.coerceIn(0, maxX)
        val clampedY = y.coerceIn(0, maxY)
        startX = clampedX
        startY = clampedY
        targetX = clampedX
        targetY = clampedY
        exitingToEdge = null
        pendingReappearEdge = null
        tiltDeg = 0f

        return when {
            clampedY <= 48 -> {
                edge = ScreenEdge.TOP
                state = FloatingMotionState.HANG
                pauseUntilMs = nowMs + random.nextLong(1600L, 2800L)
                FloatingMotionSnapshot(state, edge, clampedX, 0, facingRight, 0f, walkFrame)
            }
            clampedY >= maxY - 24 -> {
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.SIT
                pauseUntilMs = nowMs + random.nextLong(2200L, 4200L)
                FloatingMotionSnapshot(state, edge, clampedX, maxY, facingRight, 0f, walkFrame)
            }
            else -> {
                // Dropped mid-screen or side edge -> fall down to bottom edge cleanly
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.FALL
                targetX = when {
                    clampedX <= 40 -> 0
                    clampedX >= maxX - 40 -> maxX
                    else -> clampedX
                }
                targetY = maxY
                progress = 0f
                FloatingMotionSnapshot(state, edge, clampedX, clampedY, facingRight, 0f, walkFrame)
            }
        }
    }

    fun nextAction(
        currentX: Int,
        currentY: Int,
        calmMode: Boolean,
        nowMs: Long,
        ledges: List<ScreenLedge> = emptyList()
    ): FloatingMotionSnapshot {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)
        startX = currentX
        startY = currentY
        progress = 0f
        stepTicks = 0
        exitingToEdge = null
        pendingReappearEdge = null
        tiltDeg = 0f

        if (calmMode) {
            // Calm mode: stay tucked on edges with gentle peeks, short edge strolls, and quiet sits
            val roll = random.nextInt(100)
            return when {
                roll < 42 -> {
                    state = FloatingMotionState.SIT
                    pauseUntilMs = nowMs + random.nextLong(3500L, 6500L)
                    FloatingMotionSnapshot(state, edge, currentX.coerceIn(0, maxX), if (edge == ScreenEdge.BOTTOM) maxY else currentY.coerceIn(0, maxY), facingRight, 0f, walkFrame)
                }
                roll < 72 -> {
                    // Gentle peek on nearest side edge
                    val side = if (currentX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    edge = side
                    state = FloatingMotionState.PEEK
                    facingRight = side == ScreenEdge.LEFT
                    val peekX = if (side == ScreenEdge.LEFT) -(winW * 0.42f).roundToInt() else screenW - (winW * 0.58f).roundToInt()
                    val peekY = currentY.coerceIn((screenH * 0.25f).roundToInt(), maxY)
                    targetX = peekX
                    targetY = peekY
                    pauseUntilMs = nowMs + random.nextLong(2200L, 3800L)
                    FloatingMotionSnapshot(state, side, peekX, peekY, facingRight, if (side == ScreenEdge.LEFT) 10f else -10f, walkFrame)
                }
                roll < 88 -> {
                    // Short calm climb on current left/right edge
                    val side = if (currentX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    edge = side
                    state = FloatingMotionState.CLIMB
                    facingRight = side == ScreenEdge.LEFT
                    targetX = if (side == ScreenEdge.LEFT) 0 else maxX
                    targetY = random.nextInt((maxY * 0.25f).roundToInt(), maxY.coerceAtLeast((maxY * 0.25f).roundToInt() + 1))
                    FloatingMotionSnapshot(state, side, currentX, currentY, facingRight, 0f, walkFrame)
                }
                else -> {
                    // Short walk along bottom edge
                    edge = ScreenEdge.BOTTOM
                    state = FloatingMotionState.WALK
                    val delta = (maxX * (0.18f + random.nextFloat() * 0.22f)).roundToInt()
                    val goRight = if (currentX > maxX * 0.7f) false else if (currentX < maxX * 0.3f) true else random.nextBoolean()
                    targetX = (if (goRight) currentX + delta else currentX - delta).coerceIn(0, maxX)
                    targetY = maxY
                    facingRight = targetX > currentX
                    FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, 0f, walkFrame)
                }
            }
        }

        // Lively full choreography: varied non-repeating edge transitions + optional UI ledges!
        val usableLedges = ledges.filter { it.top >= winH / 2 }
        val roll = random.nextInt(100)
        if (usableLedges.isNotEmpty() && roll < 34) {
            val ledge = usableLedges.random(random)
            state = FloatingMotionState.JUMP
            edge = ScreenEdge.BOTTOM
            targetX = (ledge.centerX - winW / 2).coerceIn(0, maxX)
            targetY = (ledge.top - winH).coerceIn(0, maxY)
            facingRight = targetX > currentX
            jumpPeakHeightPx = (screenH * (0.08f + random.nextFloat() * 0.10f)).coerceIn(90f, 260f)
            return FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, if (facingRight) -8f else 8f, walkFrame)
        }
        return when {
            edge == ScreenEdge.TOP && roll < 75 -> {
                // Hanging on top -> drop down with gravity!
                state = FloatingMotionState.FALL
                edge = ScreenEdge.BOTTOM
                targetX = currentX.coerceIn(0, maxX)
                targetY = maxY
                FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, 0f, walkFrame)
            }
            roll < 22 -> {
                // Varied bottom-edge walk (not straight end-to-end every time)
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.WALK
                val candidate = (maxX * (0.06f + random.nextFloat() * 0.88f)).roundToInt()
                targetX = if (kotlin.math.abs(candidate - currentX) < maxX / 6) maxX - candidate else candidate
                targetY = maxY
                facingRight = targetX > currentX
                FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, 0f, walkFrame)
            }
            roll < 42 -> {
                // Climb left or right edge vertically
                val climbEdge = if (currentX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                edge = climbEdge
                state = FloatingMotionState.CLIMB
                facingRight = climbEdge == ScreenEdge.LEFT
                targetX = if (climbEdge == ScreenEdge.LEFT) 0 else maxX
                val goHigh = currentY > maxY / 2
                targetY = if (goHigh) {
                    (maxY * (0.02f + random.nextFloat() * 0.28f)).roundToInt()
                } else {
                    (maxY * (0.55f + random.nextFloat() * 0.42f)).roundToInt()
                }
                FloatingMotionSnapshot(state, climbEdge, currentX, currentY, facingRight, 0f, walkFrame)
            }
            roll < 56 -> {
                // Hang from top edge
                edge = ScreenEdge.TOP
                state = FloatingMotionState.HANG
                targetX = (maxX * (0.12f + random.nextFloat() * 0.76f)).roundToInt()
                targetY = 0
                facingRight = targetX > currentX
                pauseUntilMs = nowMs + random.nextLong(1700L, 3000L)
                FloatingMotionSnapshot(state, edge, targetX, 0, facingRight, 0f, walkFrame)
            }
            roll < 72 -> {
                // Parabolic jump across or up to another spot/edge
                state = FloatingMotionState.JUMP
                val destX = (maxX * (0.08f + random.nextFloat() * 0.84f)).roundToInt()
                val destY = if (random.nextFloat() < 0.4f) {
                    edge = ScreenEdge.BOTTOM
                    maxY
                } else {
                    edge = if (destX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    (maxY * (0.35f + random.nextFloat() * 0.62f)).roundToInt()
                }
                targetX = destX
                targetY = destY
                facingRight = destX > currentX
                jumpPeakHeightPx = (screenH * (0.10f + random.nextFloat() * 0.12f)).coerceIn(110f, 340f)
                FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, if (facingRight) -8f else 8f, walkFrame)
            }
            roll < 88 -> {
                // Exit current edge and reappear from another edge (often peeking first!)
                val exit = when {
                    currentX < maxX * 0.3f -> ScreenEdge.LEFT
                    currentX > maxX * 0.7f -> ScreenEdge.RIGHT
                    currentY < maxY * 0.25f -> ScreenEdge.TOP
                    else -> ScreenEdge.entries.random(random)
                }
                val reappear = ScreenEdge.entries.filter { it != exit }.random(random)
                exitingToEdge = exit
                pendingReappearEdge = reappear
                pendingPeekFirst = random.nextFloat() < 0.72f
                state = if (exit == ScreenEdge.LEFT || exit == ScreenEdge.RIGHT) FloatingMotionState.WALK else FloatingMotionState.CLIMB
                facingRight = exit == ScreenEdge.RIGHT
                targetX = when (exit) {
                    ScreenEdge.LEFT -> -winW - 12
                    ScreenEdge.RIGHT -> screenW + 12
                    else -> currentX
                }
                targetY = when (exit) {
                    ScreenEdge.TOP -> -winH - 12
                    ScreenEdge.BOTTOM -> screenH + 12
                    else -> currentY
                }
                FloatingMotionSnapshot(state, exit, currentX, currentY, facingRight, 0f, walkFrame)
            }
            else -> {
                // Cozy sit rest
                state = FloatingMotionState.SIT
                pauseUntilMs = nowMs + random.nextLong(2400L, 4800L)
                FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, 0f, walkFrame)
            }
        }
    }

    fun step(
        currentX: Int,
        currentY: Int,
        calmMode: Boolean,
        nowMs: Long,
        ledges: List<ScreenLedge> = emptyList()
    ): FloatingMotionSnapshot {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)

        if (state == FloatingMotionState.SIT || state == FloatingMotionState.HANG || state == FloatingMotionState.PEEK) {
            if (nowMs < pauseUntilMs) {
                // Gentle sway while hanging
                val sway = if (state == FloatingMotionState.HANG) {
                    kotlin.math.sin(nowMs / 320.0).toFloat() * 5.5f
                } else {
                    tiltDeg
                }
                return FloatingMotionSnapshot(state, edge, currentX, currentY, facingRight, sway, walkFrame)
            }
            // If peeking, enter fully onto the screen edge first!
            if (state == FloatingMotionState.PEEK) {
                state = if (edge == ScreenEdge.TOP) FloatingMotionState.HANG else FloatingMotionState.SIT
                val enterX = when (edge) {
                    ScreenEdge.LEFT -> 0
                    ScreenEdge.RIGHT -> maxX
                    else -> currentX.coerceIn(0, maxX)
                }
                val enterY = when (edge) {
                    ScreenEdge.TOP -> 0
                    ScreenEdge.BOTTOM -> maxY
                    else -> currentY.coerceIn(0, maxY)
                }
                tiltDeg = 0f
                pauseUntilMs = nowMs + random.nextLong(1400L, 2600L)
                return FloatingMotionSnapshot(state, edge, enterX, enterY, facingRight, 0f, walkFrame)
            }
            return nextAction(currentX, currentY, calmMode, nowMs, ledges)
        }

        stepTicks++
        if (stepTicks % 6 == 0) walkFrame = (walkFrame + 1) % 2

        val speedStep = when (state) {
            FloatingMotionState.FALL -> 0.055f
            FloatingMotionState.JUMP -> 0.042f
            FloatingMotionState.CLIMB -> 0.025f
            else -> if (calmMode) 0.018f else 0.028f
        }
        progress = (progress + speedStep).coerceAtMost(1f)

        val nx: Int
        val ny: Int
        when (state) {
            FloatingMotionState.JUMP -> {
                nx = (startX + (targetX - startX) * progress).roundToInt()
                val base = startY + (targetY - startY) * progress
                val arc = 4f * progress * (1f - progress) * jumpPeakHeightPx
                ny = (base - arc).roundToInt().coerceAtLeast(0)
                tiltDeg = if (facingRight) (progress - 0.5f) * 20f else -(progress - 0.5f) * 20f
            }
            FloatingMotionState.FALL -> {
                // Smooth gravity acceleration (t^2)
                val ease = progress * progress
                nx = targetX
                ny = (startY + (targetY - startY) * ease).roundToInt()
                tiltDeg = 0f
            }
            else -> {
                nx = (startX + (targetX - startX) * progress).roundToInt()
                ny = (startY + (targetY - startY) * progress).roundToInt()
            }
        }

        if (progress >= 1f) {
            // Did we finish exiting an edge? Reappear on the chosen other edge!
            val reappear = pendingReappearEdge
            if (reappear != null) {
                pendingReappearEdge = null
                exitingToEdge = null
                edge = reappear
                val rx: Int
                val ry: Int
                if (pendingPeekFirst) {
                    state = FloatingMotionState.PEEK
                    rx = when (reappear) {
                        ScreenEdge.LEFT -> -(winW * 0.42f).roundToInt()
                        ScreenEdge.RIGHT -> screenW - (winW * 0.58f).roundToInt()
                        else -> (maxX * (0.18f + random.nextFloat() * 0.64f)).roundToInt()
                    }
                    ry = when (reappear) {
                        ScreenEdge.TOP -> -(winH * 0.36f).roundToInt()
                        ScreenEdge.BOTTOM -> screenH - (winH * 0.62f).roundToInt()
                        else -> (maxY * (0.22f + random.nextFloat() * 0.56f)).roundToInt()
                    }
                    facingRight = reappear == ScreenEdge.LEFT
                    tiltDeg = when (reappear) {
                        ScreenEdge.LEFT -> 12f
                        ScreenEdge.RIGHT -> -12f
                        else -> 0f
                    }
                    pauseUntilMs = nowMs + random.nextLong(1500L, 2600L)
                } else {
                    state = if (reappear == ScreenEdge.TOP) FloatingMotionState.HANG else FloatingMotionState.SIT
                    rx = when (reappear) {
                        ScreenEdge.LEFT -> 0
                        ScreenEdge.RIGHT -> maxX
                        else -> (maxX * (0.15f + random.nextFloat() * 0.70f)).roundToInt()
                    }
                    ry = when (reappear) {
                        ScreenEdge.TOP -> 0
                        ScreenEdge.BOTTOM -> maxY
                        else -> (maxY * (0.25f + random.nextFloat() * 0.55f)).roundToInt()
                    }
                    facingRight = reappear == ScreenEdge.LEFT
                    tiltDeg = 0f
                    pauseUntilMs = nowMs + random.nextLong(1800L, 3200L)
                }
                return FloatingMotionSnapshot(state, edge, rx, ry, facingRight, tiltDeg, walkFrame)
            }

            // Landed / finished normal step
            tiltDeg = 0f
            state = when (state) {
                FloatingMotionState.FALL -> FloatingMotionState.SIT
                FloatingMotionState.JUMP -> if (edge == ScreenEdge.TOP) FloatingMotionState.HANG else FloatingMotionState.SIT
                else -> FloatingMotionState.SIT
            }
            pauseUntilMs = nowMs + random.nextLong(1800L, 3800L)
            return FloatingMotionSnapshot(state, edge, targetX.coerceIn(0, maxX), targetY.coerceIn(0, maxY), facingRight, 0f, walkFrame)
        }

        return FloatingMotionSnapshot(state, edge, nx, ny, facingRight, tiltDeg, walkFrame)
    }
}
