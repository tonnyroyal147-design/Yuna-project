package com.example

import com.example.service.FloatingMotionState
import com.example.service.FloatingOverlayGeometry
import com.example.service.FloatingOverlaySnapshot
import com.example.service.FloatingPathPlanner
import com.example.service.RadialMenuGeometry
import com.example.service.ScreenLedge
import com.example.service.ScreenLedgeHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class YunaStage2FloatingTest {

    @Test
    fun floatingDefaults_keepSensitiveFeaturesOffAndSizingSafe() {
        val defaults = FloatingOverlaySnapshot()
        assertFalse(defaults.isRunning)
        assertFalse(defaults.chibiModeEnabled)
        assertFalse(defaults.calmModeEnabled)
        assertFalse(defaults.climbObjectsEnabled)

        val (minW, minH) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = 0.2f,
            chibiMode = true,
            density = 2.0f
        )
        assertTrue(minW >= 104)
        assertTrue(minH >= 136)
    }

    @Test
    fun radialMenuGeometry_clampsInsideScreenOnAllEdgesAndCorners() {
        val screenW = 1080
        val screenH = 2200
        val itemSize = 150
        val radius = 210
        val margin = 24
        val anchors = listOf(
            0 to 0,
            screenW to 0,
            0 to screenH,
            screenW to screenH,
            screenW / 2 to screenH / 2
        )

        anchors.forEach { (ax, ay) ->
            val layout = RadialMenuGeometry.computeLayout(
                anchorCenterX = ax,
                anchorCenterY = ay,
                screenW = screenW,
                screenH = screenH,
                itemCount = 6,
                radiusPx = radius,
                itemSizePx = itemSize,
                edgeMarginPx = margin
            )
            assertEquals(6, layout.itemOffsets.size)
            assertTrue(layout.windowX >= 0)
            assertTrue(layout.windowY >= 0)
            assertTrue(layout.windowX + layout.windowSizePx <= screenW)
            assertTrue(layout.windowY + layout.windowSizePx <= screenH)
            layout.itemOffsets.forEach { (ox, oy) ->
                assertTrue(ox >= 0 && ox + itemSize <= layout.windowSizePx)
                assertTrue(oy >= 0 && oy + itemSize <= layout.windowSizePx)
            }
        }
    }

    @Test
    fun avatarSizing_chibiModeIsShorterAndWiderThanNormal() {
        val (normalW, normalH) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = 1.0f,
            chibiMode = false,
            density = 2.0f
        )
        val (chibiW, chibiH) = FloatingOverlayGeometry.computeAvatarSizePx(
            sizeScale = 1.0f,
            chibiMode = true,
            density = 2.0f
        )
        assertTrue(chibiH < normalH)
        val normalRatio = normalW.toFloat() / normalH
        val chibiRatio = chibiW.toFloat() / chibiH
        assertTrue(chibiRatio > normalRatio)
    }

    @Test
    fun keyboardAnchor_placesOnInnerSideAndClampsToScreen() {
        val btn = 96
        val gap = 8
        val margin = 12
        val screenW = 1080
        val screenH = 2200

        // When Yuna is near the right edge, keyboard icon sits to her left
        val (leftX, leftY) = FloatingOverlayGeometry.computeKeyboardAnchor(
            avatarX = 860,
            avatarY = 1500,
            avatarW = 180,
            avatarH = 270,
            buttonSizePx = btn,
            gapPx = gap,
            screenW = screenW,
            screenH = screenH,
            marginPx = margin
        )
        assertTrue(leftX < 860)
        assertTrue(leftX >= margin && leftY >= margin && leftY + btn <= screenH - margin)

        // When Yuna is near the left edge, keyboard icon sits to her right
        val (rightX, rightY) = FloatingOverlayGeometry.computeKeyboardAnchor(
            avatarX = 16,
            avatarY = 1500,
            avatarW = 180,
            avatarH = 270,
            buttonSizePx = btn,
            gapPx = gap,
            screenW = screenW,
            screenH = screenH,
            marginPx = margin
        )
        assertTrue(rightX > 16 + 180)
        assertTrue(rightX + btn <= screenW - margin && rightY >= margin)
    }

    @Test
    fun pathPlanner_exercisesVariedStatesAndCalmModeStaysEdgeTucked() {
        val planner = FloatingPathPlanner(Random(42))
        planner.updateBounds(screenW = 1080, screenH = 2200, winW = 200, winH = 300)
        val seen = mutableSetOf<FloatingMotionState>()
        var x = 800
        var y = 1900
        var now = 1_000L

        repeat(400) {
            val snap = planner.step(x, y, calmMode = false, nowMs = now)
            seen.add(snap.state)
            x = snap.x
            y = snap.y
            now += 650L
        }
        assertTrue("Expected walk/climb/sit/etc., saw $seen", seen.size >= 4)

        // Calm mode should never place Yuna in the center band with both X and Y far from edges
        val calmPlanner = FloatingPathPlanner(Random(7))
        calmPlanner.updateBounds(screenW = 1080, screenH = 2200, winW = 200, winH = 300)
        var cx = 0
        var cy = 1900
        var cNow = 1_000L
        repeat(60) {
            val snap = calmPlanner.step(cx, cy, calmMode = true, nowMs = cNow)
            val nearEdge = snap.x <= 120 || snap.x >= 760 || snap.y >= 1780 || snap.y <= 120
            assertTrue("Calm mode wandered off edge: (${snap.x}, ${snap.y}) state=${snap.state}", nearEdge)
            cx = snap.x
            cy = snap.y
            cNow += 2_000L
        }
    }

    @Test
    fun screenLedgeHolder_filtersOutSystemBarsAndClearsWhenDisabled() {
        ScreenLedgeHolder.setClimbingEnabled(true)
        val usable = ScreenLedgeHolder.filterUsableLedges(
            rawLedges = listOf(
                ScreenLedge(100, 20, 300, 80),      // status bar -> excluded
                ScreenLedge(100, 2000, 300, 2100),  // nav bar -> excluded
                ScreenLedge(0, 400, 1080, 1600),    // full container -> excluded
                ScreenLedge(120, 500, 420, 620),    // valid button -> kept
                ScreenLedge(-20, 700, 200, 780)     // off-screen left -> excluded
            ),
            screenW = 1080,
            screenH = 2200
        )
        assertEquals(1, usable.size)
        assertEquals(500, usable.first().top)

        ScreenLedgeHolder.updateLedges(usable, 1080, 2200)
        assertEquals(1, ScreenLedgeHolder.ledges.value.size)

        ScreenLedgeHolder.setClimbingEnabled(false)
        assertTrue(ScreenLedgeHolder.ledges.value.isEmpty())
    }
}
