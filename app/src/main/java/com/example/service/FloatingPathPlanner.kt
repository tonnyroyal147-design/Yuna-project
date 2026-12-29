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

data class BallAvoidRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    fun overlaps(x: Int, y: Int, w: Int, h: Int): Boolean =
        x < right && (x + w) > left && y < bottom && (y + h) > top
}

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

    fun snapAfterDragOrDrop(
        x: Int,
        y: Int,
        nowMs: Long,
        avoidRect: BallAvoidRect? = null
    ): FloatingMotionSnapshot {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)
        val (clampedX, clampedY) = resolveClearPosition(
            x.coerceIn(0, maxX),
            y.coerceIn(0, maxY),
            avoidRect
        )
        startX = clampedX
        startY = clampedY
        targetX = clampedX
        targetY = clampedY
        exitingToEdge = null
        pendingReappearEdge = null
        tiltDeg = 0f

        val snap = when {
            clampedY <= 48 && avoidRect?.overlaps(clampedX, 0, winW, winH) != true -> {
                edge = ScreenEdge.TOP
                state = FloatingMotionState.HANG
                pauseUntilMs = nowMs + random.nextLong(1600L, 2800L)
                FloatingMotionSnapshot(state, edge, clampedX, 0, facingRight, 0f, walkFrame)
            }
            clampedY >= maxY - 24 && avoidRect?.overlaps(clampedX, maxY, winW, winH) != true -> {
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.SIT
                pauseUntilMs = nowMs + random.nextLong(2200L, 4200L)
                FloatingMotionSnapshot(state, edge, clampedX, maxY, facingRight, 0f, walkFrame)
            }
            else -> {
                // Dropped mid-screen or side edge -> fall down to bottom edge cleanly without touching ball
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.FALL
                val rawTx = when {
                    clampedX <= 40 -> 0
                    clampedX >= maxX - 40 -> maxX
                    else -> clampedX
                }
                val (clearTx, clearTy) = resolveClearPosition(rawTx, maxY, avoidRect)
                targetX = clearTx
                targetY = clearTy
                progress = 0f
                FloatingMotionSnapshot(state, edge, clampedX, clampedY, facingRight, 0f, walkFrame)
            }
        }
        return ensureNoBallOverlap(snap, avoidRect)
    }

    fun nudgeClearOfBall(
        currentX: Int,
        currentY: Int,
        avoidRect: BallAvoidRect?
    ): FloatingMotionSnapshot? {
        if (avoidRect == null || !avoidRect.overlaps(currentX, currentY, winW, winH)) return null
        val (cx, cy) = resolveClearPosition(currentX, currentY, avoidRect)
        startX = cx
        startY = cy
        targetX = cx
        targetY = cy
        progress = 1f
        state = FloatingMotionState.SIT
        return FloatingMotionSnapshot(state, edge, cx, cy, facingRight, 0f, walkFrame)
    }

    private fun resolveVerticalClearY(
        pinnedX: Int,
        desiredY: Int,
        avoidRect: BallAvoidRect?
    ): Int {
        val maxY = (screenH - winH).coerceAtLeast(0)
        val cy = desiredY.coerceIn(0, maxY)
        if (avoidRect == null || !avoidRect.overlaps(pinnedX, cy, winW, winH)) return cy
        val candidates = listOfNotNull(
            (avoidRect.top - winH).takeIf { it >= 0 },
            avoidRect.bottom.takeIf { it <= maxY }
        )
        return candidates.minByOrNull { kotlin.math.abs(it - cy) } ?: cy
    }

    private fun resolveHorizontalClearX(
        desiredX: Int,
        pinnedY: Int,
        avoidRect: BallAvoidRect?
    ): Int {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val cx = desiredX.coerceIn(0, maxX)
        if (avoidRect == null || !avoidRect.overlaps(cx, pinnedY, winW, winH)) return cx
        val candidates = listOfNotNull(
            (avoidRect.left - winW).takeIf { it >= 0 },
            avoidRect.right.takeIf { it <= maxX }
        )
        return candidates.minByOrNull { kotlin.math.abs(it - cx) } ?: cx
    }

    private fun ensureNoBallOverlap(
        snapshot: FloatingMotionSnapshot,
        avoidRect: BallAvoidRect?
    ): FloatingMotionSnapshot {
        if (avoidRect == null || !avoidRect.overlaps(snapshot.x, snapshot.y, winW, winH)) {
            return snapshot
        }
        val (cx, cy) = resolveClearPosition(snapshot.x, snapshot.y, avoidRect)
        return snapshot.copy(x = cx, y = cy)
    }

    fun resolveClearPosition(
        desiredX: Int,
        desiredY: Int,
        avoidRect: BallAvoidRect?
    ): Pair<Int, Int> {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)
        val cx = desiredX.coerceIn(0, maxX)
        val cy = desiredY.coerceIn(0, maxY)
        if (avoidRect == null || !avoidRect.overlaps(cx, cy, winW, winH)) {
            return cx to cy
        }
        val candidates = mutableListOf<Pair<Int, Int>>()
        val aboveY = avoidRect.top - winH
        if (aboveY >= 0) candidates.add(cx to aboveY)
        val belowY = avoidRect.bottom
        if (belowY <= maxY) candidates.add(cx to belowY)
        val leftX = avoidRect.left - winW
        if (leftX >= 0) candidates.add(leftX to cy)
        val rightX = avoidRect.right
        if (rightX <= maxX) candidates.add(rightX to cy)

        val valid = candidates.filter { (px, py) -> !avoidRect.overlaps(px, py, winW, winH) }
        if (valid.isNotEmpty()) {
            return valid.minByOrNull { (px, py) ->
                val dx = (px - cx).toLong()
                val dy = (py - cy).toLong()
                dx * dx + dy * dy
            } ?: (cx to cy)
        }
        val oppX = if (cx + winW / 2 >= screenW / 2) 0 else maxX
        return oppX to cy
    }

    fun nextAction(
        currentX: Int,
        currentY: Int,
        calmMode: Boolean,
        nowMs: Long,
        ledges: List<ScreenLedge> = emptyList(),
        avoidRect: BallAvoidRect? = null
    ): FloatingMotionSnapshot {
        val maxX = (screenW - winW).coerceAtLeast(0)
        val maxY = (screenH - winH).coerceAtLeast(0)
        val (safeCurrX, safeCurrY) = resolveClearPosition(currentX, currentY, avoidRect)
        startX = safeCurrX
        startY = safeCurrY
        progress = 0f
        stepTicks = 0
        exitingToEdge = null
        pendingReappearEdge = null
        tiltDeg = 0f

        if (calmMode) {
            // Calm mode: stay tucked on edges with gentle peeks, short edge strolls, and quiet sits
            val roll = random.nextInt(100)
            val calmSnap = when {
                roll < 42 -> {
                    state = FloatingMotionState.SIT
                    pauseUntilMs = nowMs + random.nextLong(3500L, 6500L)
                    val (sx, sy) = resolveClearPosition(
                        safeCurrX,
                        if (edge == ScreenEdge.BOTTOM) maxY else safeCurrY,
                        avoidRect
                    )
                    FloatingMotionSnapshot(state, edge, sx, sy, facingRight, 0f, walkFrame)
                }
                roll < 72 -> {
                    // Gentle peek on nearest side edge
                    val side = if (safeCurrX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    edge = side
                    state = FloatingMotionState.PEEK
                    facingRight = side == ScreenEdge.LEFT
                    val rawPeekX = if (side == ScreenEdge.LEFT) -(winW * 0.42f).roundToInt() else screenW - (winW * 0.58f).roundToInt()
                    val rawPeekY = safeCurrY.coerceIn((screenH * 0.25f).roundToInt(), maxY)
                    val safePeekY = resolveVerticalClearY(rawPeekX, rawPeekY, avoidRect)
                    val (finalX, finalY) = if (avoidRect != null && avoidRect.overlaps(rawPeekX, safePeekY, winW, winH)) {
                        resolveClearPosition(if (side == ScreenEdge.LEFT) 0 else maxX, safePeekY, avoidRect)
                    } else {
                        rawPeekX to safePeekY
                    }
                    targetX = finalX
                    targetY = finalY
                    pauseUntilMs = nowMs + random.nextLong(2200L, 3800L)
                    FloatingMotionSnapshot(state, side, finalX, finalY, facingRight, if (side == ScreenEdge.LEFT) 10f else -10f, walkFrame)
                }
                roll < 88 -> {
                    // Short calm climb on current left/right edge
                    val side = if (safeCurrX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    edge = side
                    state = FloatingMotionState.CLIMB
                    facingRight = side == ScreenEdge.LEFT
                    val rawTx = if (side == ScreenEdge.LEFT) 0 else maxX
                    val rawTy = random.nextInt((maxY * 0.25f).roundToInt(), maxY.coerceAtLeast((maxY * 0.25f).roundToInt() + 1))
                    val (cx, cy) = resolveClearPosition(rawTx, rawTy, avoidRect)
                    targetX = cx
                    targetY = cy
                    FloatingMotionSnapshot(state, side, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
                }
                else -> {
                    // Short walk along bottom edge
                    edge = ScreenEdge.BOTTOM
                    state = FloatingMotionState.WALK
                    val delta = (maxX * (0.18f + random.nextFloat() * 0.22f)).roundToInt()
                    val goRight = if (safeCurrX > maxX * 0.7f) false else if (safeCurrX < maxX * 0.3f) true else random.nextBoolean()
                    val rawTx = (if (goRight) safeCurrX + delta else safeCurrX - delta).coerceIn(0, maxX)
                    val (cx, cy) = resolveClearPosition(rawTx, maxY, avoidRect)
                    targetX = cx
                    targetY = cy
                    facingRight = targetX > safeCurrX
                    FloatingMotionSnapshot(state, edge, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
                }
            }
            return ensureNoBallOverlap(calmSnap, avoidRect)
        }

        // Lively full choreography: varied non-repeating edge transitions + optional UI ledges!
        val usableLedges = ledges.filter { ledge ->
            val lx = (ledge.centerX - winW / 2).coerceIn(0, maxX)
            val ly = (ledge.top - winH).coerceIn(0, maxY)
            ledge.top >= winH / 2 && avoidRect?.overlaps(lx, ly, winW, winH) != true
        }
        val roll = random.nextInt(100)
        if (usableLedges.isNotEmpty() && roll < 34) {
            val ledge = usableLedges.random(random)
            state = FloatingMotionState.JUMP
            edge = ScreenEdge.BOTTOM
            targetX = (ledge.centerX - winW / 2).coerceIn(0, maxX)
            targetY = (ledge.top - winH).coerceIn(0, maxY)
            facingRight = targetX > safeCurrX
            jumpPeakHeightPx = (screenH * (0.08f + random.nextFloat() * 0.10f)).coerceIn(90f, 260f)
            return ensureNoBallOverlap(
                FloatingMotionSnapshot(state, edge, safeCurrX, safeCurrY, facingRight, if (facingRight) -8f else 8f, walkFrame),
                avoidRect
            )
        }
        val nextSnap = when {
            edge == ScreenEdge.TOP && roll < 75 -> {
                // Hanging on top -> drop down with gravity!
                state = FloatingMotionState.FALL
                edge = ScreenEdge.BOTTOM
                val (cx, cy) = resolveClearPosition(safeCurrX, maxY, avoidRect)
                targetX = cx
                targetY = cy
                FloatingMotionSnapshot(state, edge, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
            }
            roll < 22 -> {
                // Varied bottom-edge walk (not straight end-to-end every time)
                edge = ScreenEdge.BOTTOM
                state = FloatingMotionState.WALK
                val candidate = (maxX * (0.06f + random.nextFloat() * 0.88f)).roundToInt()
                val rawTx = if (kotlin.math.abs(candidate - safeCurrX) < maxX / 6) maxX - candidate else candidate
                val (cx, cy) = resolveClearPosition(rawTx, maxY, avoidRect)
                targetX = cx
                targetY = cy
                facingRight = targetX > safeCurrX
                FloatingMotionSnapshot(state, edge, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
            }
            roll < 42 -> {
                // Climb left or right edge vertically
                val climbEdge = if (safeCurrX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                edge = climbEdge
                state = FloatingMotionState.CLIMB
                facingRight = climbEdge == ScreenEdge.LEFT
                val rawTx = if (climbEdge == ScreenEdge.LEFT) 0 else maxX
                val goHigh = safeCurrY > maxY / 2
                val rawTy = if (goHigh) {
                    (maxY * (0.02f + random.nextFloat() * 0.28f)).roundToInt()
                } else {
                    (maxY * (0.55f + random.nextFloat() * 0.42f)).roundToInt()
                }
                val (cx, cy) = resolveClearPosition(rawTx, rawTy, avoidRect)
                targetX = cx
                targetY = cy
                FloatingMotionSnapshot(state, climbEdge, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
            }
            roll < 56 -> {
                // Hang from top edge
                edge = ScreenEdge.TOP
                state = FloatingMotionState.HANG
                val rawTx = (maxX * (0.12f + random.nextFloat() * 0.76f)).roundToInt()
                val (cx, cy) = resolveClearPosition(rawTx, 0, avoidRect)
                targetX = cx
                targetY = cy
                facingRight = targetX > safeCurrX
                pauseUntilMs = nowMs + random.nextLong(1700L, 3000L)
                FloatingMotionSnapshot(state, edge, targetX, targetY, facingRight, 0f, walkFrame)
            }
            roll < 72 -> {
                // Parabolic jump across or up to another spot/edge
                state = FloatingMotionState.JUMP
                val rawDestX = (maxX * (0.08f + random.nextFloat() * 0.84f)).roundToInt()
                val rawDestY = if (random.nextFloat() < 0.4f) {
                    edge = ScreenEdge.BOTTOM
                    maxY
                } else {
                    edge = if (rawDestX < maxX / 2) ScreenEdge.LEFT else ScreenEdge.RIGHT
                    (maxY * (0.35f + random.nextFloat() * 0.62f)).roundToInt()
                }
                val (cx, cy) = resolveClearPosition(rawDestX, rawDestY, avoidRect)
                targetX = cx
                targetY = cy
                facingRight = targetX > safeCurrX
                jumpPeakHeightPx = (screenH * (0.10f + random.nextFloat() * 0.12f)).coerceIn(110f, 340f)
                FloatingMotionSnapshot(state, edge, safeCurrX, safeCurrY, facingRight, if (facingRight) -8f else 8f, walkFrame)
            }
            roll < 88 -> {
                // Exit current edge and reappear from another edge (often peeking first!)
                val exit = when {
                    safeCurrX < maxX * 0.3f -> ScreenEdge.LEFT
                    safeCurrX > maxX * 0.7f -> ScreenEdge.RIGHT
                    safeCurrY < maxY * 0.25f -> ScreenEdge.TOP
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
                    else -> resolveHorizontalClearX(safeCurrX, if (exit == ScreenEdge.TOP) 0 else maxY, avoidRect)
                }
                targetY = when (exit) {
                    ScreenEdge.TOP -> -winH - 12
                    ScreenEdge.BOTTOM -> screenH + 12
                    else -> resolveVerticalClearY(if (exit == ScreenEdge.LEFT) 0 else maxX, safeCurrY, avoidRect)
                }
                FloatingMotionSnapshot(state, exit, safeCurrX, safeCurrY, facingRight, 0f, walkFrame)
            }
            else -> {
                // Cozy sit rest
                state = FloatingMotionState.SIT
                pauseUntilMs = nowMs + random.nextLong(2400L, 4800L)
                val (sx, sy) = resolveClearPosition(safeCurrX, safeCurrY, avoidRect)
                FloatingMotionSnapshot(state, edge, sx, sy, facingRight, 0f, walkFrame)
            }
        }
        return ensureNoBallOverlap(nextSnap, avoidRect)
    }

    fun step(
        currentX: Int,
        currentY: Int,
        calmMode: Boolean,
        nowMs: Long,
        ledges: List<ScreenLedge> = emptyList(),
        avoidRect: BallAvoidRect? = null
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
                val (sx, sy) = if (state == FloatingMotionState.PEEK) {
                    if (avoidRect != null && avoidRect.overlaps(currentX, currentY, winW, winH)) {
                        resolveClearPosition(currentX.coerceIn(0, maxX), currentY, avoidRect)
                    } else currentX to currentY
                } else {
                    resolveClearPosition(currentX, currentY, avoidRect)
                }
                return ensureNoBallOverlap(
                    FloatingMotionSnapshot(state, edge, sx, sy, facingRight, sway, walkFrame),
                    avoidRect
                )
            }
            // If peeking, enter fully onto the screen edge first!
            if (state == FloatingMotionState.PEEK) {
                state = if (edge == ScreenEdge.TOP) FloatingMotionState.HANG else FloatingMotionState.SIT
                val rawEnterX = when (edge) {
                    ScreenEdge.LEFT -> 0
                    ScreenEdge.RIGHT -> maxX
                    else -> currentX.coerceIn(0, maxX)
                }
                val rawEnterY = when (edge) {
                    ScreenEdge.TOP -> 0
                    ScreenEdge.BOTTOM -> maxY
                    else -> currentY.coerceIn(0, maxY)
                }
                val (enterX, enterY) = resolveClearPosition(rawEnterX, rawEnterY, avoidRect)
                tiltDeg = 0f
                pauseUntilMs = nowMs + random.nextLong(1400L, 2600L)
                return ensureNoBallOverlap(
                    FloatingMotionSnapshot(state, edge, enterX, enterY, facingRight, 0f, walkFrame),
                    avoidRect
                )
            }
            return nextAction(currentX, currentY, calmMode, nowMs, ledges, avoidRect)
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

        var nx: Int
        var ny: Int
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

        // Never walk over or cover the Yuna Ball on any tick (even during edge exit)
        if (avoidRect != null && avoidRect.overlaps(nx, ny, winW, winH)) {
            if (exitingToEdge == ScreenEdge.LEFT || exitingToEdge == ScreenEdge.RIGHT) {
                ny = resolveVerticalClearY(nx, ny, avoidRect)
            }
            if (avoidRect.overlaps(nx, ny, winW, winH)) {
                val (cx, cy) = resolveClearPosition(nx, ny, avoidRect)
                nx = cx
                ny = cy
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
                    val baseRx = when (reappear) {
                        ScreenEdge.LEFT -> -(winW * 0.42f).roundToInt()
                        ScreenEdge.RIGHT -> screenW - (winW * 0.58f).roundToInt()
                        else -> (maxX * (0.18f + random.nextFloat() * 0.64f)).roundToInt()
                    }
                    val baseRy = when (reappear) {
                        ScreenEdge.TOP -> -(winH * 0.36f).roundToInt()
                        ScreenEdge.BOTTOM -> screenH - (winH * 0.62f).roundToInt()
                        else -> (maxY * (0.22f + random.nextFloat() * 0.56f)).roundToInt()
                    }
                    if (avoidRect != null && avoidRect.overlaps(baseRx, baseRy, winW, winH)) {
                        when (reappear) {
                            ScreenEdge.LEFT, ScreenEdge.RIGHT -> {
                                val clearY = resolveVerticalClearY(baseRx, baseRy, avoidRect)
                                if (!avoidRect.overlaps(baseRx, clearY, winW, winH)) {
                                    rx = baseRx
                                    ry = clearY
                                } else {
                                    val safe = resolveClearPosition(baseRx.coerceIn(0, maxX), clearY, avoidRect)
                                    rx = safe.first
                                    ry = safe.second
                                }
                            }
                            ScreenEdge.TOP, ScreenEdge.BOTTOM -> {
                                val clearX = resolveHorizontalClearX(baseRx, baseRy, avoidRect)
                                if (!avoidRect.overlaps(clearX, baseRy, winW, winH)) {
                                    rx = clearX
                                    ry = baseRy
                                } else {
                                    val safe = resolveClearPosition(clearX, baseRy.coerceIn(0, maxY), avoidRect)
                                    rx = safe.first
                                    ry = safe.second
                                }
                            }
                        }
                    } else {
                        rx = baseRx
                        ry = baseRy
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
                    val rawRx = when (reappear) {
                        ScreenEdge.LEFT -> 0
                        ScreenEdge.RIGHT -> maxX
                        else -> (maxX * (0.15f + random.nextFloat() * 0.70f)).roundToInt()
                    }
                    val rawRy = when (reappear) {
                        ScreenEdge.TOP -> 0
                        ScreenEdge.BOTTOM -> maxY
                        else -> (maxY * (0.25f + random.nextFloat() * 0.55f)).roundToInt()
                    }
                    val (safeX, safeY) = resolveClearPosition(rawRx, rawRy, avoidRect)
                    rx = safeX
                    ry = safeY
                    facingRight = reappear == ScreenEdge.LEFT
                    tiltDeg = 0f
                    pauseUntilMs = nowMs + random.nextLong(1800L, 3200L)
                }
                return ensureNoBallOverlap(
                    FloatingMotionSnapshot(state, edge, rx, ry, facingRight, tiltDeg, walkFrame),
                    avoidRect
                )
            }

            // Landed / finished normal step
            tiltDeg = 0f
            state = when (state) {
                FloatingMotionState.FALL -> FloatingMotionState.SIT
                FloatingMotionState.JUMP -> if (edge == ScreenEdge.TOP) FloatingMotionState.HANG else FloatingMotionState.SIT
                else -> FloatingMotionState.SIT
            }
            pauseUntilMs = nowMs + random.nextLong(1800L, 3800L)
            val (safeEndX, safeEndY) = resolveClearPosition(targetX.coerceIn(0, maxX), targetY.coerceIn(0, maxY), avoidRect)
            return ensureNoBallOverlap(
                FloatingMotionSnapshot(state, edge, safeEndX, safeEndY, facingRight, 0f, walkFrame),
                avoidRect
            )
        }

        return ensureNoBallOverlap(
            FloatingMotionSnapshot(state, edge, nx, ny, facingRight, tiltDeg, walkFrame),
            avoidRect
        )
    }
}
