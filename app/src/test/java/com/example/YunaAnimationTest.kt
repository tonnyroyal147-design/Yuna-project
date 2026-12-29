package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.animation.YunaAnimFrameLoader
import com.example.animation.YunaProceduralMotion
import com.example.model.ChatToneAnalyzer
import com.example.model.VrmStageState
import com.example.model.YunaAnimationSet
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaMode
import com.example.model.YunaOutfit
import com.example.service.FloatingMotionState
import com.example.service.FloatingYunaView
import com.example.ui.components.YunaAvatar
import com.example.ui.components.YunaMotionTestPanel
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun appContext(): Application = ApplicationProvider.getApplicationContext()

    private fun parseWebpSizeAndAlpha(bytes: ByteArray): Triple<Int, Int, Boolean> {
        // Check RIFF....WEBP container header
        require(bytes.size >= 30) { "Too small for WebP" }
        val riff = String(bytes, 0, 4)
        val webp = String(bytes, 8, 4)
        require(riff == "RIFF" && webp == "WEBP") { "Invalid WebP header: $riff/$webp" }
        val chunkTag = String(bytes, 12, 4)
        if (chunkTag == "VP8X") {
            val flags = bytes[20].toInt() and 0xFF
            val hasAlpha = (flags and 0x10) != 0
            val w = 1 + ((bytes[24].toInt() and 0xFF) or ((bytes[25].toInt() and 0xFF) shl 8) or ((bytes[26].toInt() and 0xFF) shl 16))
            val h = 1 + ((bytes[27].toInt() and 0xFF) or ((bytes[28].toInt() and 0xFF) shl 8) or ((bytes[29].toInt() and 0xFF) shl 16))
            return Triple(w, h, hasAlpha)
        }
        error("Expected VP8X extended chunk with alpha, got $chunkTag")
    }

    @Test
    fun catalog_hasAll26SetsWith6To8SmallTransparentWebPFrames() {
        val assets = appContext().assets
        assertEquals(14, YunaAnimationSet.REACTIONS.size)
        assertEquals(7, YunaAnimationSet.ACTIONS.size)
        assertEquals(5, YunaAnimationSet.DANCES.size)
        assertEquals(26, YunaAnimationSet.entries.size)

        var totalBytes = 0L
        var totalFrames = 0
        YunaAnimationSet.entries.forEach { set ->
            assertTrue("Set ${set.id} must have 6..8 frames", set.frameCount in 6..8)
            for (i in 0 until set.frameCount) {
                val path = set.assetPathForFrame(i)
                val bytes = assets.open(path).use { it.readBytes() }
                assertTrue("Frame $path too large: ${bytes.size} bytes", bytes.size in 2_000..45_000)
                val (w, h, hasAlpha) = parseWebpSizeAndAlpha(bytes)
                assertEquals("Unexpected width for $path", YunaAnimationSet.FRAME_WIDTH, w)
                assertEquals("Unexpected height for $path", YunaAnimationSet.FRAME_HEIGHT, h)
                assertTrue("Expected alpha channel in $path", hasAlpha)
                totalBytes += bytes.size
                totalFrames++
            }
        }
        assertTrue("Expected compact total WebP pack (< 4.5 MB), was $totalBytes", totalBytes < 4_500_000L)
        assertEquals(188, totalFrames)
    }

    @Test
    fun redrawnWalkSprites_areTransparentAlignedAndFreeOfBlackLegArtifact() {
        // Locate actual PNG files in res/drawable via JVM ImageIO to inspect true pixel data (not Robolectric shadow stub)
        val candidates = listOf(
            File("src/main/res/drawable/yuna_body_walk1.png"),
            File("app/src/main/res/drawable/yuna_body_walk1.png")
        ).firstOrNull { it.exists() }
        requireNotNull(candidates) { "Could not locate yuna_body_walk1.png from cwd=${File(".").absolutePath}" }
        val drawableDir = candidates.parentFile

        val soleYs = mutableListOf<Int>()
        listOf("yuna_body_walk1.png", "yuna_body_walk2.png").forEach { name ->
            val img = ImageIO.read(File(drawableDir, name))
            assertEquals(512, img.width)
            assertEquals(768, img.height)
            // Corner must be transparent
            assertEquals(0, (img.getRGB(0, 0) ushr 24) and 0xFF)

            var brightSockPixels = 0
            var opaqueLegPixels = 0
            for (y in (img.height * 0.62).toInt()..(img.height * 0.80).toInt()) {
                for (x in (img.width * 0.25).toInt()..(img.width * 0.75).toInt()) {
                    val argb = img.getRGB(x, y)
                    val a = (argb ushr 24) and 0xFF
                    if (a > 200) {
                        opaqueLegPixels++
                        val r = (argb ushr 16) and 0xFF
                        val g = (argb ushr 8) and 0xFF
                        val b = argb and 0xFF
                        if (r > 180 && g > 180 && b > 190) {
                            brightSockPixels++
                        }
                    }
                }
            }
            assertTrue("$name leg sock region lacked bright pastel pixels ($brightSockPixels / $opaqueLegPixels)",
                brightSockPixels > opaqueLegPixels * 0.35f)

            var maxY = -1
            for (y in (img.height - 1) downTo 600) {
                for (x in 0 until img.width) {
                    if (((img.getRGB(x, y) ushr 24) and 0xFF) >= 32) {
                        maxY = y
                        break
                    }
                }
                if (maxY >= 0) break
            }
            soleYs.add(maxY)
        }
        assertTrue("Walk sprites foot soles should stay closely grounded: $soleYs",
            abs(soleYs[0] - soleYs[1]) <= 6)
    }

    @Test
    fun frameLoader_keepsOnlyOneSetLoadedAndFreesPreviousBitmaps() {
        val loader = YunaAnimFrameLoader(appContext().assets)

        val happyFrames = loader.getOrLoadSet(YunaAnimationSet.HAPPY)
        assertEquals(8, happyFrames.size)
        assertEquals(1, loader.loadedSetCount)
        assertEquals(8, loader.activeBitmapCount)
        assertEquals(0, loader.recycledBitmapCount)

        // Switching to WALK must immediately recycle all 8 HAPPY bitmaps before decoding WALK
        val walkFrames = loader.getOrLoadSet(YunaAnimationSet.WALK)
        assertEquals(8, walkFrames.size)
        assertTrue(happyFrames.all { it.isRecycled })
        assertEquals(1, loader.loadedSetCount)
        assertEquals(8, loader.activeBitmapCount)
        assertEquals(8, loader.recycledBitmapCount)

        // Releasing frees everything
        loader.release()
        assertTrue(walkFrames.all { it.isRecycled })
        assertEquals(0, loader.loadedSetCount)
        assertEquals(0, loader.activeBitmapCount)
        assertEquals(16, loader.recycledBitmapCount)
    }

    @Test
    fun chatToneAnalyzer_mapsAll14ReactionsAndAll5DancesRotate() {
        val expectedSamples = listOf(
            "Yay! That's awesome!" to YunaAnimationSet.HAPPY,
            "Haha that was hilarious!" to YunaAnimationSet.LAUGH,
            "Whoa, omg no way!" to YunaAnimationSet.SURPRISED,
            "Aww stop, you're making me blush!" to YunaAnimationSet.SHY,
            "Oh no, sorry to hear you had a tough day." to YunaAnimationSet.SAD,
            "Ugh, that bug is really frustrating!" to YunaAnimationSet.ANNOYED,
            "Wait—what? I'm not sure what you mean." to YunaAnimationSet.CONFUSED,
            "Hmm, let me check step 1 carefully." to YunaAnimationSet.THINKING,
            "*sobbing* tears everywhere waah" to YunaAnimationSet.CRYING,
            "Goodnight~ sweet dreams zzz" to YunaAnimationSet.SLEEPY,
            "*yawns* feeling so sleepy now" to YunaAnimationSet.YAWN,
            "Congratulations! Bravo, well done!" to YunaAnimationSet.CLAP,
            "Got it, understood—yes!" to YunaAnimationSet.NOD,
            "Nope, you cannot do that right now." to YunaAnimationSet.SHAKE_HEAD
        )

        expectedSamples.forEach { (text, expected) ->
            assertEquals("For text: $text", expected, ChatToneAnalyzer.detectReplyReaction(text, YunaMode.CHAT))
        }

        val seenDances = (0 until 25 step 4).map { YunaAnimationSet.danceForClockSeconds(it.toFloat()) }.toSet()
        assertEquals(YunaAnimationSet.DANCES.toSet(), seenDances)
    }

    @Test
    fun proceduralMotion_validatesBlinkBreathSquashAndCrossfade() {
        assertEquals(0f, YunaProceduralMotion.blinkClosureAt(0.07f, supportsBlink = false), 0.001f)
        assertTrue(YunaProceduralMotion.blinkClosureAt(0.07f, supportsBlink = true) > 0.85f)
        assertEquals(0f, YunaProceduralMotion.blinkClosureAt(1.5f, supportsBlink = true), 0.001f)

        val (sx, sy) = YunaProceduralMotion.squashStretchScale(-0.08f)
        assertTrue(sy < 1f && sx > 1f)
        assertTrue(abs(sx * sx * sy - 1f) < 0.005f)

        val (bx, by) = YunaProceduralMotion.breathingOffset(0.85f, 1f)
        assertTrue(by in 0.985f..1.015f && bx in 0.985f..1.015f)

        assertEquals(0f, YunaProceduralMotion.crossfadeProgress(0L), 0.001f)
        assertEquals(0.5f, YunaProceduralMotion.crossfadeProgress(80L), 0.01f)
        assertEquals(1f, YunaProceduralMotion.crossfadeProgress(160L), 0.001f)
    }

    @Test
    fun floatingYunaView_resolvesAllActionsDancesReactionsAndFreesOnDetach() {
        val ctx = appContext()
        val view = FloatingYunaView(ctx)
        view.layout(0, 0, 220, 330)

        view.motionState = FloatingMotionState.WALK
        view.isFastStride = false
        assertEquals(YunaAnimationSet.WALK, view.resolveTargetSet(0L))
        view.isFastStride = true
        assertEquals(YunaAnimationSet.RUN, view.resolveTargetSet(0L))

        view.motionState = FloatingMotionState.JUMP
        assertEquals(YunaAnimationSet.JUMP, view.resolveTargetSet(0L))

        view.motionState = FloatingMotionState.CLIMB
        assertEquals(YunaAnimationSet.CLIMB, view.resolveTargetSet(0L))

        view.motionState = FloatingMotionState.SIT
        view.isMusicDancing = true
        assertEquals(YunaAnimationSet.SIDE_STEP, view.resolveTargetSet(1000L))
        assertEquals(YunaAnimationSet.SPIN, view.resolveTargetSet(5000L))

        view.activeReaction = YunaAnimationSet.CLAP
        val canvas = Canvas(Bitmap.createBitmap(220, 330, Bitmap.Config.ARGB_8888))
        view.draw(canvas)
        assertEquals(1, view.loadedAnimationSetCount)
        assertEquals(YunaAnimationSet.CLAP, view.currentAnimationSet)

        view.releaseBitmaps()
        assertEquals(0, view.loadedAnimationSetCount)
        assertEquals(0, view.activeFrameBitmapCount)
    }

    @Test
    fun composeAvatarAndMotionPanel_previewAndCleanupSingleSetLoader() {
        composeRule.mainClock.autoAdvance = false
        val ctx = appContext()
        val sharedLoader = YunaAnimFrameLoader(ctx.assets)
        val previewState = mutableStateOf<YunaAnimationSet?>(null)

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                Box(modifier = Modifier.size(300.dp, 460.dp)) {
                    YunaAvatar(
                        expression = YunaExpression.IDLE,
                        outfit = YunaOutfit.SIGNATURE,
                        isTalking = false,
                        isListening = false,
                        isSharingScreen = false,
                        isDragged = false,
                        lookTargetX = 0f,
                        lookTargetY = 0f,
                        liveMotionEnabled = true,
                        reactionBurstId = 0L,
                        pose = YunaCompanionPose.IDLE,
                        previewAnimationSet = previewState.value,
                        externalLoader = sharedLoader
                    )
                    YunaMotionTestPanel(
                        vrmState = VrmStageState(),
                        onToggleVrmMode = {},
                        onPlayMotion = {},
                        onSelectUploadSlot = {},
                        onPickVrmModel = {},
                        onPickAnimationFile = {},
                        onClose = {},
                        previewAnimationSet = previewState.value,
                        onPreviewAnimationSet = { previewState.value = it }
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(150L)
        assertEquals(1, sharedLoader.loadedSetCount)
        composeRule.onNodeWithTag("yuna_anim_set_stand").assertExists()

        // Directly drive preview changes via state + chips to verify live crossfade & single-set swap
        composeRule.onNodeWithTag("anim_set_chip_happy").performClick()
        composeRule.mainClock.advanceTimeBy(220L)
        assertEquals(1, sharedLoader.loadedSetCount)

        previewState.value = YunaAnimationSet.SPIN
        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.onNodeWithTag("yuna_anim_set_spin").assertExists()
        assertEquals(1, sharedLoader.loadedSetCount)
        assertTrue(sharedLoader.recycledBitmapCount >= 6)

        previewState.value = YunaAnimationSet.CRYING
        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.onNodeWithTag("yuna_anim_set_crying").assertExists()
        assertEquals(1, sharedLoader.loadedSetCount)

        sharedLoader.release()
        assertFalse(sharedLoader.activeBitmapCount > 0)
    }
}
