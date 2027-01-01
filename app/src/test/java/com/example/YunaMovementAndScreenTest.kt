package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.YunaUiState
import com.example.service.FloatingMotionState
import com.example.service.FloatingPathPlanner
import com.example.service.FloatingYunaView
import com.example.service.ScreenEdge
import com.example.service.ScreenFrameHolder
import com.example.service.ScreenLedge
import com.example.service.ScreenLedgeHolder
import com.example.ui.components.YunaSettingsSheet
import com.example.ui.theme.YunaTheme
import com.example.voice.YunaVoiceCommand
import com.example.voice.YunaVoiceCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaMovementAndScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pathPlanner_visitsAllSevenMovementStates() {
        val planner = FloatingPathPlanner(Random(42))
        val screenW = 1080
        val screenH = 2200
        val winW = 220
        val winH = 330
        planner.updateBounds(screenW, screenH, winW, winH)

        val visited = mutableSetOf<FloatingMotionState>()
        var x = screenW - winW
        var y = screenH - winH
        var nowMs = 1_000L

        repeat(4500) {
            val snap = planner.step(x, y, calmMode = false, nowMs = nowMs)
            visited.add(snap.state)
            x = snap.x
            y = snap.y
            nowMs += 40L
        }

        assertEquals(
            "Expected all 7 states to be visited, got $visited",
            FloatingMotionState.entries.toSet(),
            visited
        )
    }

    @Test
    fun pathPlanner_calmMode_staysOnEdgesWithoutJumpingOrHanging() {
        val planner = FloatingPathPlanner(Random(99))
        val screenW = 1080
        val screenH = 2200
        val winW = 220
        val winH = 330
        planner.updateBounds(screenW, screenH, winW, winH)

        val visited = mutableSetOf<FloatingMotionState>()
        var x = screenW - winW
        var y = screenH - winH
        var nowMs = 1_000L

        repeat(800) {
            val snap = planner.step(x, y, calmMode = true, nowMs = nowMs)
            visited.add(snap.state)
            x = snap.x
            y = snap.y
            nowMs += 45L
        }

        assertFalse("Calm mode must not JUMP across center", FloatingMotionState.JUMP in visited)
        assertFalse("Calm mode must not HANG from top", FloatingMotionState.HANG in visited)
        assertFalse("Calm mode must not FALL", FloatingMotionState.FALL in visited)
        assertTrue(FloatingMotionState.SIT in visited)
        assertTrue(FloatingMotionState.PEEK in visited || FloatingMotionState.CLIMB in visited || FloatingMotionState.WALK in visited)
    }

    @Test
    fun pathPlanner_snapAfterDragOrDrop_handlesTopHangAndMidScreenFall() {
        val planner = FloatingPathPlanner(Random(7))
        planner.updateBounds(1080, 2200, 220, 330)

        val hang = planner.snapAfterDragOrDrop(x = 400, y = 12, nowMs = 1_000L)
        assertEquals(FloatingMotionState.HANG, hang.state)
        assertEquals(ScreenEdge.TOP, hang.edge)
        assertEquals(0, hang.y)

        val fall = planner.snapAfterDragOrDrop(x = 400, y = 900, nowMs = 2_000L)
        assertEquals(FloatingMotionState.FALL, fall.state)
        assertEquals(ScreenEdge.BOTTOM, fall.edge)

        val sit = planner.snapAfterDragOrDrop(x = 400, y = 1860, nowMs = 3_000L)
        assertEquals(FloatingMotionState.SIT, sit.state)
    }

    @Test
    fun voiceCommands_parseReadScreenVariations() {
        val queries = listOf(
            "What's on my screen?",
            "read my screen",
            "explain my screen",
            "look at my screen",
            "describe my screen",
            "can you see my screen"
        )
        queries.forEach { q ->
            assertEquals("Failed to parse: $q", YunaVoiceCommand.ReadScreen, YunaVoiceCommands.parse(q))
        }
    }

    @Test
    fun screenFrameHolder_oneShotFrameIsConsumedOnceAndCleared() {
        ScreenFrameHolder.clearAllFrames()
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val seqBefore = ScreenFrameHolder.oneShotFrameSeq.value

        ScreenFrameHolder.deliverOneShotFrame(bmp)
        assertTrue(ScreenFrameHolder.oneShotFrameSeq.value > seqBefore)

        val first = ScreenFrameHolder.consumeOneShotFrameAndClear()
        assertNotNull(first)
        assertNull("One-shot frame must be cleared immediately after consumption", ScreenFrameHolder.consumeOneShotFrameAndClear())

        first?.recycle()
        ScreenFrameHolder.clearAllFrames()
    }

    @Test
    fun floatingYunaView_supportsAllSevenStatesWithTransparentBackground() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = FloatingYunaView(context)
        val bg = view.background as? ColorDrawable
        assertNotNull(bg)
        assertEquals(Color.TRANSPARENT, bg!!.color)

        FloatingMotionState.entries.forEach { state ->
            view.motionState = state
            assertEquals(state, view.motionState)
        }
    }

    @Test
    fun settingsSheet_showsCalmAndClimbObjectsSwitches() {
        var calmValue = false
        var climbValue = false
        composeRule.setContent {
            YunaTheme {
                YunaSettingsSheet(
                    initialPage = com.example.ui.components.SettingsPage.FLOATING,
                    state = YunaUiState(
                        calmModeEnabled = calmValue,
                        climbObjectsEnabled = climbValue,
                        ledgeServiceConnected = false
                    ),
                    onDismiss = {},
                    onSelectOutfit = {},
                    onSelectRoom = {},
                    onVoiceCutenessChange = {},
                    onPreviewVoice = {},
                    onPickSyncFolder = {},
                    onSyncNow = {},
                    onRestoreFromFolder = {},
                    onDisconnectSyncFolder = {},
                    onSaveMemory = { _, _ -> },
                    onToggleDarkMode = {},
                    onToggleAutoWalk = {},
                    onToggleVoiceReplies = {},
                    onAddWidgetClick = {},
                    onCalmModeChange = { calmValue = it },
                    onClimbObjectsChange = { climbValue = it },
                    onClearChat = {},
                    onForgetMe = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_calm_mode_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(calmValue)

        composeRule.onNodeWithTag("floating_climb_objects_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(climbValue)
    }

    @Test
    fun screenLedgeHolder_filtersToValidButtonBoundsAndClearsWhenOff() {
        ScreenLedgeHolder.setServiceConnected(true)
        ScreenLedgeHolder.setClimbingEnabled(true)

        val validButton = ScreenLedge(left = 120, top = 760, right = 420, bottom = 880)
        val tooTiny = ScreenLedge(left = 50, top = 700, right = 70, bottom = 720)
        val statusBar = ScreenLedge(left = 100, top = 20, right = 300, bottom = 90)
        val fullScreen = ScreenLedge(left = 0, top = 0, right = 1080, bottom = 2200)

        ScreenLedgeHolder.updateLedges(
            rawLedges = listOf(validButton, tooTiny, statusBar, fullScreen),
            screenW = 1080,
            screenH = 2200
        )
        assertEquals(listOf(validButton), ScreenLedgeHolder.ledges.value)

        // Turning off clears immediately
        ScreenLedgeHolder.setClimbingEnabled(false)
        assertTrue(ScreenLedgeHolder.ledges.value.isEmpty())
    }

    @Test
    fun pathPlanner_canTargetLedgeWhenEnabledAndIgnoresInCalmMode() {
        val ledge = ScreenLedge(left = 300, top = 1200, right = 600, bottom = 1320)
        val planner = FloatingPathPlanner(Random(1))
        planner.updateBounds(1080, 2200, 220, 330)

        var sawMidScreenJumpTarget = false
        var nowMs = 1_000L
        repeat(60) {
            val snap = planner.nextAction(
                currentX = 800,
                currentY = 1870,
                calmMode = false,
                nowMs = nowMs,
                ledges = listOf(ledge)
            )
            if (snap.state == FloatingMotionState.JUMP) {
                sawMidScreenJumpTarget = true
            }
            nowMs += 100L
        }
        assertTrue("Expected planner to jump onto ledge when enabled", sawMidScreenJumpTarget)

        // In Calm mode, no JUMP should happen even when ledges are supplied
        repeat(60) {
            val snap = planner.nextAction(
                currentX = 800,
                currentY = 1870,
                calmMode = true,
                nowMs = nowMs,
                ledges = listOf(ledge)
            )
            assertFalse("Calm mode must ignore ledges and never JUMP", snap.state == FloatingMotionState.JUMP)
            nowMs += 100L
        }
    }

    @Test
    fun manifestAndConfig_declareReadOnlyLedgeAccessibilityService() {
        val manifest = java.io.File("src/main/AndroidManifest.xml")
            .takeIf { it.exists() }
            ?: java.io.File("app/src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml must exist", manifest.exists())
        val manifestContent = manifest.readText()
        assertTrue(manifestContent.contains("YunaLedgeAccessibilityService"))
        assertTrue(manifestContent.contains("BIND_ACCESSIBILITY_SERVICE"))

        val xml = java.io.File("src/main/res/xml/yuna_ledge_accessibility_service.xml")
            .takeIf { it.exists() }
            ?: java.io.File("app/src/main/res/xml/yuna_ledge_accessibility_service.xml")
        assertTrue("yuna_ledge_accessibility_service.xml must exist", xml.exists())
        val xmlContent = xml.readText()
        assertTrue(xmlContent.contains("android:canPerformGestures=\"false\""))
        assertTrue(xmlContent.contains("android:canRetrieveWindowContent=\"true\""))
    }
}
