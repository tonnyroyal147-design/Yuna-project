package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
import com.example.model.AiBrainRouter
import com.example.model.ScreenSessionNote
import com.example.model.WatchConnectionStatus
import com.example.model.WatchSessionNotesManager
import com.example.service.FloatingOverlayGeometry
import com.example.service.OnDeviceScreenOcr
import com.example.service.ScreenFrameHolder
import com.example.service.WatchWithMeManager
import com.example.service.YunaBallGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YunaStage5VisionTest {

    @Test
    fun screenFrameHolder_deliversContinuousAndOneShotFrames() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val bmp = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)

        // Test continuous screen share state
        ScreenFrameHolder.setSharing(true)
        assertTrue(ScreenFrameHolder.isSharing.value)

        ScreenFrameHolder.updateFrame(bmp)
        assertTrue(ScreenFrameHolder.hasFrame.value)

        val copy = ScreenFrameHolder.getLatestFrameCopy()
        assertNotNull(copy)
        assertEquals(320, copy?.width)
        assertEquals(480, copy?.height)
        copy?.recycle()

        // Test one-shot delivery and cleanup
        val oneShotBmp = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
        ScreenFrameHolder.deliverOneShotFrame(oneShotBmp)
        assertTrue(ScreenFrameHolder.oneShotFrameSeq.value > 0L)

        val consumed = ScreenFrameHolder.consumeOneShotFrameAndClear()
        assertNotNull(consumed)
        assertNull(ScreenFrameHolder.consumeOneShotFrameAndClear())
        consumed?.recycle()

        ScreenFrameHolder.clearAllFrames()
        assertFalse(ScreenFrameHolder.hasFrame.value)
        assertFalse(ScreenFrameHolder.isLooking.value)
    }

    @Test
    fun ballGeometry_handlesEdgeSnapAndTuckTransitions() {
        val screenW = 1080
        val screenH = 2400
        val ballSize = 136

        // Untucked position on right edge
        val (unTuckedX, unTuckedY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = true,
            yFraction = 0.5f,
            tucked = false,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = 16,
            topBottomMarginPx = 140
        )
        assertEquals(screenW - ballSize - 16, unTuckedX)

        // Tucked position on right edge (halfway offscreen)
        val (tuckedX, tuckedY) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = true,
            yFraction = 0.5f,
            tucked = true,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = 16,
            topBottomMarginPx = 140
        )
        assertEquals(screenW - ballSize / 2, tuckedX)
        assertEquals(unTuckedY, tuckedY)

        // Tucked position on left edge (halfway offscreen)
        val (leftTuckedX, _) = YunaBallGeometry.computeAnchoredPosition(
            onRightEdge = false,
            yFraction = 0.5f,
            tucked = true,
            ballSizePx = ballSize,
            screenW = screenW,
            screenH = screenH,
            edgeMarginPx = 16,
            topBottomMarginPx = 140
        )
        assertEquals(-(ballSize / 2), leftTuckedX)
    }

    @Test
    fun brainRouter_routesMultimodalRequestsToGeminiWhenScreenAttached() {
        val aiModels = AiModelsState()
        val decision = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = AiTaskSlot.HARD_TASKS,
            isOnline = true,
            startedOfflineInAuto = false,
            hasImageAttachment = true,
            requestedCapabilities = listOf(AiFeatureCapability.IMAGES),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )
        assertTrue(decision is BrainRouteDecision.ExecuteCloud)
        val cloud = decision as BrainRouteDecision.ExecuteCloud
        assertEquals(AiProvider.GEMINI, cloud.provider)
    }

    @Test
    fun ballFanOutLayout_fansInwardTowardsScreenCenter() {
        val screenW = 1080
        val screenH = 2400
        val itemSize = 120
        val radius = 180
        val margin = 24

        // Anchored on the right edge -> should fan inward toward screen center
        val layoutRight = YunaBallGeometry.computeFanOutLayout(
            ballCenterX = screenW - 60,
            ballCenterY = 1200,
            onRightEdge = true,
            screenW = screenW,
            screenH = screenH,
            itemCount = 4,
            radiusPx = radius,
            itemSizePx = itemSize,
            edgeMarginPx = margin
        )
        assertEquals(4, layoutRight.itemOffsets.size)
        // Window should be clamped within screen
        assertTrue(layoutRight.windowX >= 0)
        assertTrue(layoutRight.windowX + layoutRight.windowSizePx <= screenW)

        // Anchored on the left edge -> should fan inward toward screen center
        val layoutLeft = YunaBallGeometry.computeFanOutLayout(
            ballCenterX = 60,
            ballCenterY = 1200,
            onRightEdge = false,
            screenW = screenW,
            screenH = screenH,
            itemCount = 4,
            radiusPx = radius,
            itemSizePx = itemSize,
            edgeMarginPx = margin
        )
        assertEquals(4, layoutLeft.itemOffsets.size)
        assertTrue(layoutLeft.windowX >= 0)
        assertTrue(layoutLeft.windowX + layoutLeft.windowSizePx <= screenW)
    }

    @Test
    fun watchSessionNotes_capsAt25AndBuildsDidYouSeeThatPrompt() {
        var list = emptyList<ScreenSessionNote>()
        for (i in 1..30) {
            list = WatchSessionNotesManager.addNote(
                currentList = list,
                summary = "Moment $i",
                ocrSnippet = "Text $i",
                timestampMs = 1_700_000_000_000L + (i * 1000L)
            )
        }
        assertEquals(25, list.size)
        assertEquals("Moment 6", list.first().summary)
        assertEquals("Moment 30", list.last().summary)

        val prompt = WatchSessionNotesManager.buildRecentVisualContextPrompt(list)
        assertTrue(prompt.contains("Recent screen moments"))
        assertTrue(prompt.contains("Moment 30"))
        assertTrue(prompt.contains("Text 30"))
        assertFalse(prompt.contains("Moment 10:"))
    }

    @Test
    fun watchWithMeManager_enforcesOneFpsAndPromptsBeforeSavingNotes() {
        WatchWithMeManager.onNotesSavedToMemory = null
        WatchWithMeManager.onShowSpeechBubble = null
        WatchWithMeManager.onSpeakReply = null
        WatchWithMeManager.discardNotes()

        WatchWithMeManager.startSession(isOnline = false)
        assertTrue(WatchWithMeManager.state.value.isActive)
        assertFalse(WatchWithMeManager.state.value.isOnlineMode)
        assertEquals(WatchConnectionStatus.CONNECTED, WatchWithMeManager.state.value.status)

        // Rate limit: strictly <= 1 frame per second
        val t0 = 10_000L
        assertTrue(WatchWithMeManager.shouldProcessNextFrame(t0))
        WatchWithMeManager.markFrameProcessed(t0)
        assertFalse(WatchWithMeManager.shouldProcessNextFrame(t0 + 500L))
        assertFalse(WatchWithMeManager.shouldProcessNextFrame(t0 + 999L))
        assertTrue(WatchWithMeManager.shouldProcessNextFrame(t0 + 1000L))

        // Pause blocks frame processing
        WatchWithMeManager.pauseSession()
        assertTrue(WatchWithMeManager.state.value.isPaused)
        assertFalse(WatchWithMeManager.shouldProcessNextFrame(t0 + 5000L))
        WatchWithMeManager.resumeSession()
        assertFalse(WatchWithMeManager.state.value.isPaused)
        assertTrue(WatchWithMeManager.shouldProcessNextFrame(t0 + 5000L))

        // Mute toggle
        WatchWithMeManager.toggleMute()
        assertTrue(WatchWithMeManager.state.value.isMuted)
        WatchWithMeManager.toggleMute()
        assertFalse(WatchWithMeManager.state.value.isMuted)

        // Notes recorded & stop triggers approval prompt
        WatchWithMeManager.recordNote("Offline OCR noted", "Hello world screen")
        WatchWithMeManager.stopSession()
        assertFalse(WatchWithMeManager.state.value.isActive)
        assertTrue(WatchWithMeManager.state.value.pendingSavePrompt)
        assertEquals(1, WatchWithMeManager.state.value.sessionNotes.size)

        // Approve invokes callback and clears notes
        var savedCount = 0
        WatchWithMeManager.onNotesSavedToMemory = { notes -> savedCount = notes.size }
        WatchWithMeManager.approveSavingNotes()
        assertEquals(1, savedCount)
        assertFalse(WatchWithMeManager.state.value.pendingSavePrompt)
        assertTrue(WatchWithMeManager.state.value.sessionNotes.isEmpty())

        // Discard also clears notes without saving
        WatchWithMeManager.startSession(isOnline = true)
        WatchWithMeManager.recordNote("Screen text noted", "Temp note")
        WatchWithMeManager.stopSession()
        assertTrue(WatchWithMeManager.state.value.pendingSavePrompt)
        WatchWithMeManager.onNotesSavedToMemory = { _ -> savedCount = 99 }
        WatchWithMeManager.discardNotes()
        assertEquals(1, savedCount)
        assertFalse(WatchWithMeManager.state.value.pendingSavePrompt)
        assertTrue(WatchWithMeManager.state.value.sessionNotes.isEmpty())
        WatchWithMeManager.onNotesSavedToMemory = null
    }

    @Test
    fun onDeviceScreenOcr_summarizesAndTruncatesText() {
        val raw = "\n  OK  \nChapter 1\n\n  Intro to Compose  \n"
        val summary = OnDeviceScreenOcr.summarizeOcrText(raw, maxChars = 180)
        assertEquals("Chapter 1 • Intro to Compose", summary)

        val longText = "A".repeat(250)
        val truncated = OnDeviceScreenOcr.summarizeOcrText(longText, maxChars = 40)
        assertTrue(truncated.endsWith("…"))
        assertEquals(41, truncated.length)
        assertEquals("", OnDeviceScreenOcr.summarizeOcrText("   \n  "))
    }
}
