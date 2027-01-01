package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.avatar.AvatarMaskRenderer
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.AvatarMaskState
import com.example.model.AvatarMaskStateHolder
import com.example.model.StreamCaptureSource
import com.example.service.BallPinnedShortcut
import com.example.service.PinnedBallActionResolver
import com.example.service.ResolvedBallActionKind
import com.example.ui.components.AvatarIdentityMaskCard
import com.example.ui.components.YunaLiveAvatarStageSheet
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaAvatarMaskTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        AvatarMaskStateHolder.update { AvatarMaskState() }
    }

    @Test
    fun avatarMaskRenderer_computesPcmRmsAndDrawsAllPersonasAndBackdrops() {
        val silence = ByteArray(512) { 0 }
        val loud = ByteArray(512) { idx -> if (idx % 2 == 0) 0x55.toByte() else 0xAA.toByte() }

        val quietLevel = AvatarMaskRenderer.computePcmRmsNormalized(silence, silence.size)
        val loudLevel = AvatarMaskRenderer.computePcmRmsNormalized(loud, loud.size)
        assertTrue(quietLevel < 0.05f)
        assertTrue(loudLevel > 0.35f)

        val bmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        AvatarMaskPersona.entries.forEachIndexed { idx, persona ->
            val backdrop = AvatarMaskBackdrop.entries[idx % AvatarMaskBackdrop.entries.size]
            val expr = AvatarMaskExpression.entries[idx % AvatarMaskExpression.entries.size]
            val state = AvatarMaskState(
                isActive = true,
                persona = persona,
                backdrop = backdrop,
                expression = expr,
                voiceLevel = if (idx % 2 == 0) 0.72f else 0.05f,
                headTiltDeg = -8f + idx * 4f,
                headOffsetX = 0.25f,
                headOffsetY = -0.15f,
                isFaceDetected = true
            )
            AvatarMaskRenderer.drawScene(
                canvas = canvas,
                width = bmp.width,
                height = bmp.height,
                state = state,
                timeSec = idx * 0.4f,
                yunaFrameLoader = null,
                showOverlayBadge = true
            )
        }
        AvatarMaskRenderer.drawScene(
            canvas = canvas,
            width = 320,
            height = 240,
            state = AvatarMaskState(isActive = true, backdrop = AvatarMaskBackdrop.CHROMA_GREEN),
            timeSec = 1.2f,
            yunaFrameLoader = null,
            showOverlayBadge = false
        )
        assertFalse(bmp.isRecycled)
    }

    @Test
    fun quickBallPinnedShortcut_supportsAvatarMaskToggleAndResolution() {
        val toggled = BallPinnedShortcut.togglePinnedId(
            BallPinnedShortcut.DEFAULT_PINNED_IDS,
            BallPinnedShortcut.AVATAR_MASK.id
        )
        assertTrue(toggled.contains(BallPinnedShortcut.AVATAR_MASK.id))

        val roundTrip = PinnedBallActionResolver.decodePinnedIds(
            PinnedBallActionResolver.encodePinnedIds(toggled)
        )
        assertEquals(toggled, roundTrip)

        val standbyActions = PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = listOf(BallPinnedShortcut.AVATAR_MASK.id),
            recentTool = null,
            knownPeople = emptyList(),
            callLogs = emptyList(),
            isSharingScreen = false,
            isTorchOn = false,
            isAvatarMaskActive = false
        )
        assertEquals(1, standbyActions.size)
        assertEquals(ResolvedBallActionKind.TOGGLE_AVATAR_MASK, standbyActions[0].kind)
        assertEquals("Avatar Mask · Hide Face", standbyActions[0].chipLabel)

        val activeActions = PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = listOf(BallPinnedShortcut.AVATAR_MASK.id),
            recentTool = null,
            knownPeople = emptyList(),
            callLogs = emptyList(),
            isSharingScreen = false,
            isTorchOn = false,
            isAvatarMaskActive = true
        )
        assertEquals(ResolvedBallActionKind.TOGGLE_AVATAR_MASK, activeActions[0].kind)
        assertEquals("Mask Off · Active", activeActions[0].chipLabel)
    }

    @Test
    fun viewModel_controlsAvatarMaskAndAutoArmsForVtuberStreamSource() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        try {
            vm.selectAvatarMaskPersona(AvatarMaskPersona.KITSUNE_FOX)
            vm.selectAvatarMaskBackdrop(AvatarMaskBackdrop.SAKURA_NIGHT)
            vm.selectAvatarMaskExpression(AvatarMaskExpression.HYPE)
            vm.setAvatarMaskActive(true, forCalls = true)
            ShadowLooper.runUiThreadTasks()

            val afterActive = vm.uiState.value.avatarMask
            assertTrue(afterActive.isActive)
            assertTrue(afterActive.activeForCalls)
            assertEquals(AvatarMaskPersona.KITSUNE_FOX, afterActive.persona)
            assertEquals(AvatarMaskBackdrop.SAKURA_NIGHT, afterActive.backdrop)
            assertEquals(AvatarMaskExpression.HYPE, afterActive.expression)

            vm.setAvatarStageScreenVisible(true)
            ShadowLooper.runUiThreadTasks()
            assertTrue(vm.uiState.value.showAvatarStageScreen)
            vm.setAvatarStageScreenVisible(false)
            ShadowLooper.runUiThreadTasks()
            assertFalse(vm.uiState.value.showAvatarStageScreen)

            vm.setAvatarMaskActive(false)
            ShadowLooper.runUiThreadTasks()
            assertFalse(vm.uiState.value.avatarMask.isActive)

            vm.selectStreamCaptureSource(StreamCaptureSource.AVATAR_VTUBER)
            ShadowLooper.runUiThreadTasks()
            assertEquals(StreamCaptureSource.AVATAR_VTUBER, vm.uiState.value.streaming.captureSource)
            assertTrue(vm.uiState.value.avatarMask.isActive)
            assertTrue(vm.uiState.value.avatarMask.activeForStream)
        } finally {
            store.clear()
        }
    }

    @Test
    fun avatarIdentityMaskCard_triggersToggleAndCallButtons() {
        var toggled = false
        var openedStage = false
        var pinnedFloat = false

        composeRule.setContent {
            YunaTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AvatarIdentityMaskCard(
                        state = AvatarMaskState(isActive = true),
                        showCallButtons = true,
                        onToggleMask = { toggled = it },
                        onSelectPersona = {},
                        onSelectBackdrop = {},
                        onSelectExpression = {},
                        onToggleFaceTracking = {},
                        onOpenCallAvatarStage = { openedStage = true },
                        onPinFloatingAvatar = { pinnedFloat = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("avatar_identity_mask_card").assertIsDisplayed()
        composeRule.onNodeWithTag("avatar_mask_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("avatar_mask_toggle").performClick()
        assertFalse(toggled)

        composeRule.onNodeWithTag("btn_open_avatar_stage").performScrollTo().performClick()
        assertTrue(openedStage)

        composeRule.onNodeWithTag("btn_pin_floating_avatar").performScrollTo().performClick()
        assertTrue(pinnedFloat)
    }

    @Test
    fun liveAvatarStage_togglesCleanShareViewAndCloses() {
        var closed = false
        composeRule.setContent {
            YunaTheme {
                YunaLiveAvatarStageSheet(
                    state = AvatarMaskState(isActive = true, persona = AvatarMaskPersona.SHADOW_NINJA),
                    onSelectPersona = {},
                    onSelectBackdrop = {},
                    onSelectExpression = {},
                    onToggleMaskActive = {},
                    onClose = { closed = true }
                )
            }
        }

        composeRule.onNodeWithTag("live_avatar_stage_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("stage_toggle_clean_view").performClick()
        composeRule.onNodeWithTag("stage_close_button").performClick()
        assertTrue(closed)
    }
}
