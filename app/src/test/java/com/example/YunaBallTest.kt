package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.example.data.YunaPreferencesRepository
import com.example.service.BallAvoidRect
import com.example.service.FloatingChatInputBar
import com.example.service.FloatingChatOverlayContainer
import com.example.service.FloatingPathPlanner
import com.example.service.YunaBallGeometry
import com.example.service.YunaBallView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaBallTest {

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun yunaBallView_drawsFaceGlowRingAndKeyboardBadgeWithNoPencil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ball = YunaBallView(
            context = context,
            contentDesc = context.getString(R.string.floating_ball_cd)
        )
        val size = 120
        ball.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(size, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(size, android.view.View.MeasureSpec.EXACTLY)
        )
        ball.layout(0, 0, size, size)

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        ball.draw(canvas)

        // Verify center has non-transparent rendered face/ring pixels and bottom-right badge area has pixels
        var centerNonZero = 0
        for (y in 40..80) {
            for (x in 40..80) {
                if (Color.alpha(bmp.getPixel(x, y)) > 0) centerNonZero++
            }
        }
        var badgeNonZero = 0
        for (y in 88 until size) {
            for (x in 88 until size) {
                if (Color.alpha(bmp.getPixel(x, y)) > 0) badgeNonZero++
            }
        }
        assertTrue("Expected drawn face portrait inside Yuna Ball", centerNonZero > 400)
        assertTrue("Expected drawn mini keyboard badge at bottom-right", badgeNonZero > 120)

        ball.releaseBitmap()
        bmp.recycle()
    }

    @Test
    fun ballGeometry_snapsNearestEdgeAndTucksHalfwayAt50PercentOpacityAfter3Seconds() {
        assertEquals(3_000L, YunaBallGeometry.IDLE_TUCK_DELAY_MS)
        assertEquals(0.5f, YunaBallGeometry.IDLE_TUCK_ALPHA, 0.001f)

        val screenW = 1080
        val screenH = 2200
        val ballSize = 116
        val edgeMargin = 12
        val vertMargin = 72

        // Dragged left of screen midpoint -> snaps left
        val leftSnap = YunaBallGeometry.snapToNearestEdge(
            currentX = 240,
            currentY = 900,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = edgeMargin,
            topBottomMarginPx = vertMargin
        )
        assertFalse(leftSnap.onRightEdge)
        assertEquals(edgeMargin, leftSnap.x)
        assertEquals(900, leftSnap.y)

        // Half-tuck on left edge puts x at -ballSize / 2
        val (leftTuckX, leftTuckY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = leftSnap.onRightEdge,
            yFraction = leftSnap.yFraction,
            tucked = true,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = edgeMargin,
            topBottomMarginPx = vertMargin
        )
        assertEquals(-ballSize / 2, leftTuckX)
        assertEquals(900, leftTuckY)

        // Dragged right of screen midpoint -> snaps right
        val rightSnap = YunaBallGeometry.snapToNearestEdge(
            currentX = 680,
            currentY = 1400,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = edgeMargin,
            topBottomMarginPx = vertMargin
        )
        assertTrue(rightSnap.onRightEdge)
        assertEquals(screenW - ballSize - edgeMargin, rightSnap.x)

        // Half-tuck on right edge puts x at screenW - ballSize / 2
        val (rightTuckX, _) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = rightSnap.onRightEdge,
            yFraction = rightSnap.yFraction,
            tucked = true,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = edgeMargin,
            topBottomMarginPx = vertMargin
        )
        assertEquals(screenW - ballSize / 2, rightTuckX)
    }

    @Test
    fun ballFanOut_fansFourButtonsInwardWithinScreenOnBothEdges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Mic", context.getString(R.string.ball_fan_mic))
        assertEquals("Look", context.getString(R.string.ball_fan_look))
        assertEquals("Hide", context.getString(R.string.ball_fan_hide))
        assertEquals("Close", context.getString(R.string.ball_fan_close))

        val screenW = 1080
        val screenH = 2200
        val itemSize = 116
        val radius = 156

        // Right-anchored ball fans inward (item screen X centers should be left of ball center)
        val rightLayout = YunaBallGeometry.computeFanOutLayout(
            ballCenterX = screenW - 70,
            ballCenterY = 1200,
            onRightEdge = true,
            screenW = screenW,
            screenH = screenH,
            itemCount = 4,
            radiusPx = radius,
            itemSizePx = itemSize,
            edgeMarginPx = 16
        )
        assertEquals(4, rightLayout.itemOffsets.size)
        rightLayout.itemOffsets.forEach { (ox, oy) ->
            val sx = rightLayout.windowX + ox
            val sy = rightLayout.windowY + oy
            assertTrue(sx in 0..(screenW - itemSize))
            assertTrue(sy in 0..(screenH - itemSize))
            assertTrue("Right edge fan item must open inward", sx + itemSize / 2 < screenW - 70)
        }

        // Left-anchored ball fans inward (item screen X centers should be right of ball center)
        val leftLayout = YunaBallGeometry.computeFanOutLayout(
            ballCenterX = 70,
            ballCenterY = 1200,
            onRightEdge = false,
            screenW = screenW,
            screenH = screenH,
            itemCount = 4,
            radiusPx = radius,
            itemSizePx = itemSize,
            edgeMarginPx = 16
        )
        assertEquals(4, leftLayout.itemOffsets.size)
        leftLayout.itemOffsets.forEach { (ox, oy) ->
            val sx = leftLayout.windowX + ox
            val sy = leftLayout.windowY + oy
            assertTrue(sx in 0..(screenW - itemSize))
            assertTrue(sy in 0..(screenH - itemSize))
            assertTrue("Left edge fan item must open inward", sx + itemSize / 2 > 70)
        }
    }

    @Test
    fun chatOverlayContainer_closesOnOutsideTapAndBackKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var dismissedCount = 0
        var sentMessage: String? = null
        val bar = FloatingChatInputBar(
            context = context,
            hint = "Message Yuna…",
            sendCd = "Send",
            closeCd = "Close",
            onSend = { sentMessage = it },
            onClose = { dismissedCount++ }
        )
        val container = FloatingChatOverlayContainer(
            context = context,
            bar = bar,
            onDismissOutside = { dismissedCount++ }
        )

        assertTrue(container.performClick())
        assertEquals(1, dismissedCount)

        assertTrue(container.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))
        assertEquals(2, dismissedCount)

        bar.input.setText("Hello Yuna")
        bar.input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND)
        assertEquals("Hello Yuna", sentMessage)
    }

    @Test
    fun pathPlanner_neverWalksOverOrCoversBallAcrossStatesAndDrops() {
        val avoidBall = BallAvoidRect(
            left = 930,
            top = 1240,
            right = 1074,
            bottom = 1384
        )
        val planner = FloatingPathPlanner(Random(123))
        val winW = 200
        val winH = 300
        planner.updateBounds(screenW = 1080, screenH = 2200, winW = winW, winH = winH)

        // Dropping directly on top of the ball must snap/resolve outside avoidBall
        val dropSnap = planner.snapAfterDragOrDrop(
            x = 900,
            y = 1200,
            nowMs = 1_000L,
            avoidRect = avoidBall
        )
        assertFalse(
            "Dropped Yuna must not overlap the ball",
            avoidBall.overlaps(dropSnap.x, dropSnap.y, winW, winH)
        )

        // Explicit nudge must clear an existing overlap
        val nudged = planner.nudgeClearOfBall(890, 1180, avoidBall)
        assertTrue(nudged != null && !avoidBall.overlaps(nudged.x, nudged.y, winW, winH))

        // Walking/climbing/peeking/jumping for 500 lively steps + 120 calm steps must never overlap
        var x = dropSnap.x
        var y = dropSnap.y
        var now = 2_000L
        repeat(500) {
            val s = planner.step(x, y, calmMode = false, nowMs = now, avoidRect = avoidBall)
            assertFalse(
                "Lively motion overlapped ball at (${s.x}, ${s.y}) state=${s.state}",
                avoidBall.overlaps(s.x, s.y, winW, winH)
            )
            x = s.x
            y = s.y
            now += 320L
        }

        val calmPlanner = FloatingPathPlanner(Random(99))
        calmPlanner.updateBounds(screenW = 1080, screenH = 2200, winW = winW, winH = winH)
        var cx = 880
        var cy = 1900
        var cNow = 1_000L
        repeat(120) {
            val s = calmPlanner.step(cx, cy, calmMode = true, nowMs = cNow, avoidRect = avoidBall)
            assertFalse(
                "Calm mode overlapped ball at (${s.x}, ${s.y}) state=${s.state}",
                avoidBall.overlaps(s.x, s.y, winW, winH)
            )
            cx = s.x
            cy = s.y
            cNow += 900L
        }
    }

    @Test
    fun preferencesRepository_persistsAndRestoresBallEdgeAndYFraction() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = YunaPreferencesRepository(context)
        repo.saveBallPosition(onRightEdge = false, yFraction = 0.34f)
        val restored = repo.storedData.first()
        assertFalse(restored.ballOnRightEdge)
        assertEquals(0.34f, restored.ballPosYFraction, 0.001f)

        repo.saveBallPosition(onRightEdge = true, yFraction = 0.78f)
        val updated = repo.storedData.first()
        assertTrue(updated.ballOnRightEdge)
        assertEquals(0.78f, updated.ballPosYFraction, 0.001f)
    }
}
