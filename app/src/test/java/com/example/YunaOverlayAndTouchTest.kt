package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.YunaCompanionPose
import com.example.model.YunaTouchZone
import com.example.model.YunaUiState
import com.example.model.detectYunaTouchZone
import com.example.service.FloatingYunaStateHolder
import com.example.service.FloatingYunaView
import com.example.service.YunaNotificationHelper
import com.example.service.YunaReminderReceiver
import com.example.service.YunaTouchReactions
import com.example.ui.components.YunaSettingsSheet
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaOverlayAndTouchTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun detectYunaTouchZone_mapsAllFiveBodyPartsAndClampsBounds() {
        assertEquals(YunaTouchZone.HEAD, detectYunaTouchZone(0.50f, 0.12f))
        assertEquals(YunaTouchZone.HEAD, detectYunaTouchZone(0.10f, 0.30f))
        assertEquals(YunaTouchZone.FACE, detectYunaTouchZone(0.50f, 0.30f))
        assertEquals(YunaTouchZone.ARMS, detectYunaTouchZone(0.15f, 0.50f))
        assertEquals(YunaTouchZone.ARMS, detectYunaTouchZone(0.85f, 0.50f))
        assertEquals(YunaTouchZone.TORSO, detectYunaTouchZone(0.50f, 0.50f))
        assertEquals(YunaTouchZone.LEGS, detectYunaTouchZone(0.50f, 0.82f))

        // Out-of-bounds clamping
        assertEquals(YunaTouchZone.HEAD, detectYunaTouchZone(-1f, -0.5f))
        assertEquals(YunaTouchZone.LEGS, detectYunaTouchZone(2.5f, 3.0f))
    }

    @Test
    fun touchReactions_areDistinctForEveryBodyPart() {
        val reactions = YunaTouchZone.entries.associateWith { YunaTouchReactions.forZone(it) }
        // Every zone has unique line options and non-empty lines
        val firstLines = reactions.values.map { it.lines.first() }.toSet()
        assertEquals(YunaTouchZone.entries.size, firstLines.size)

        // Distinct behavioral signatures per body part
        assertEquals(YunaCompanionPose.CHEERING, reactions[YunaTouchZone.HEAD]!!.pose)
        assertFalse(reactions[YunaTouchZone.HEAD]!!.wiggle)

        assertTrue(reactions[YunaTouchZone.FACE]!!.wiggle)
        assertEquals(YunaCompanionPose.IDLE, reactions[YunaTouchZone.FACE]!!.pose)

        assertEquals(YunaCompanionPose.WAVING, reactions[YunaTouchZone.ARMS]!!.pose)
        assertFalse(reactions[YunaTouchZone.ARMS]!!.wiggle)

        assertTrue(reactions[YunaTouchZone.TORSO]!!.wiggle)

        assertEquals(YunaCompanionPose.WALKING, reactions[YunaTouchZone.LEGS]!!.pose)
        assertTrue(reactions[YunaTouchZone.LEGS]!!.wiggle)
    }

    @Test
    fun floatingPositionMath_preservesNormalizedPositionAcrossRotation() {
        val portraitW = 1080
        val portraitH = 2200
        val landscapeW = 2200
        val landscapeH = 1080
        val winW = 240
        val winH = 360

        val (fx, fy) = FloatingYunaStateHolder.toNormalizedFraction(
            xPx = 630,
            yPx = 1380,
            screenW = portraitW,
            screenH = portraitH,
            windowW = winW,
            windowH = winH
        )
        assertTrue(fx in 0f..1f)
        assertTrue(fy in 0f..1f)

        val (landX, landY) = FloatingYunaStateHolder.clampPositionForScreen(
            xFraction = fx,
            yFraction = fy,
            screenW = landscapeW,
            screenH = landscapeH,
            windowW = winW,
            windowH = winH
        )
        assertTrue(landX in 0..(landscapeW - winW))
        assertTrue(landY in 0..(landscapeH - winH))

        // Extreme fractions stay safely inside bounds
        val (clampedX, clampedY) = FloatingYunaStateHolder.clampPositionForScreen(
            xFraction = 5.0f,
            yFraction = -2.0f,
            screenW = landscapeW,
            screenH = landscapeH,
            windowW = winW,
            windowH = winH
        )
        assertEquals(landscapeW - winW, clampedX)
        assertEquals(0, clampedY)
    }

    @Test
    fun reminderNotificationHelper_andReceiver_postHeadsUpAndDismiss() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        val posted = YunaNotificationHelper.postReminderNotification(
            context = app,
            message = "Call Savanna Bakery at 3pm",
            isAlarm = true,
            notifId = 7001
        )
        assertTrue(posted)
        assertEquals(1, shadowNm.allNotifications.size)
        val notif = shadowNm.getNotification(7001)
        assertNotNull(notif)
        assertEquals("Call Savanna Bakery at 3pm", notif.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, notif.visibility)
        assertNotNull(notif.publicVersion)
        assertEquals(1, notif.actions.size)

        val receiver = YunaReminderReceiver()
        // Broadcast firing a second reminder
        receiver.onReceive(
            app,
            Intent(app, YunaReminderReceiver::class.java).apply {
                putExtra(YunaReminderReceiver.EXTRA_MESSAGE, "Stretch and drink water")
                putExtra(YunaReminderReceiver.EXTRA_IS_ALARM, false)
                putExtra(YunaReminderReceiver.EXTRA_NOTIF_ID, 7002)
            }
        )
        assertNotNull(shadowNm.getNotification(7002))

        // Broadcast dismiss action cancels only the targeted notification
        receiver.onReceive(
            app,
            Intent(app, YunaReminderReceiver::class.java).apply {
                action = YunaReminderReceiver.ACTION_DISMISS_REMINDER
                putExtra(YunaReminderReceiver.EXTRA_NOTIF_ID, 7002)
            }
        )
        assertEquals(null, shadowNm.getNotification(7002))
        assertNotNull(shadowNm.getNotification(7001))
    }

    @Test
    fun floatingYunaView_usesTransparentBackgroundAndClampsOpacity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = FloatingYunaView(context)
        val bg = view.background as? ColorDrawable
        assertNotNull(bg)
        assertEquals(Color.TRANSPARENT, bg!!.color)

        view.spriteOpacity = 0.1f
        assertEquals(0.35f, view.spriteOpacity, 0.001f)

        view.spriteOpacity = 1.5f
        assertEquals(1.0f, view.spriteOpacity, 0.001f)

        view.pose = YunaCompanionPose.WALKING
        view.facingRight = true
        assertTrue(view.facingRight)
    }

    @Test
    fun settingsSheet_displaysFloatingCompanionSectionAndSliders() {
        composeRule.setContent {
            YunaTheme {
                YunaSettingsSheet(
                    initialPage = com.example.ui.components.SettingsPage.FLOATING,
                    state = YunaUiState(
                        isFloatingOverlayActive = true,
                        overlaySizeScale = 1.0f,
                        overlayOpacity = 0.9f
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
                    onClearChat = {},
                    onForgetMe = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_companion_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("floating_toggle_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("floating_size_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("floating_opacity_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_ball_duration_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_ball_duration_chip_30").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_ball_bubble_opacity_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_ball_bubble_preview").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun quickBallBubbleSettings_clampBoundsAndPresetChipUpdatesDuration() {
        assertEquals(5, FloatingYunaStateHolder.clampBubbleDurationSeconds(1))
        assertEquals(60, FloatingYunaStateHolder.clampBubbleDurationSeconds(120))
        assertEquals(30_000L, FloatingYunaStateHolder.bubbleTimeoutMs(30))
        assertEquals(0.35f, FloatingYunaStateHolder.clampBubbleOpacity(0.1f), 0.001f)
        assertEquals(1.0f, FloatingYunaStateHolder.clampBubbleOpacity(1.8f), 0.001f)

        var selectedDuration = 30
        composeRule.setContent {
            YunaTheme {
                YunaSettingsSheet(
                    initialPage = com.example.ui.components.SettingsPage.FLOATING,
                    state = YunaUiState(
                        isFloatingOverlayActive = true,
                        bubbleDurationSeconds = 30,
                        bubbleOpacity = 0.75f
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
                    onBubbleDurationChange = { selectedDuration = it },
                    onClearChat = {},
                    onForgetMe = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick_ball_bubble_preview").performScrollTo()
        composeRule.onNodeWithTag("quick_ball_duration_chip_60").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(60, selectedDuration)
    }

    @Test
    fun floatingOverlay_usesBallOnlyDuringScreenShareAndPreservesCompanionOtherwise() {
        assertTrue(
            com.example.service.FloatingYunaStateHolder.shouldUseBallOnly(
                extraBallOnly = true,
                isSharingScreen = false,
                isWatchWithMeActive = false
            )
        )
        assertTrue(
            com.example.service.FloatingYunaStateHolder.shouldUseBallOnly(
                extraBallOnly = false,
                isSharingScreen = true,
                isWatchWithMeActive = false
            )
        )
        assertFalse(
            com.example.service.FloatingYunaStateHolder.shouldUseBallOnly(
                extraBallOnly = false,
                isSharingScreen = false,
                isWatchWithMeActive = false
            )
        )
        assertFalse(
            com.example.service.FloatingYunaStateHolder.shouldUseBallOnly(
                extraBallOnly = false,
                isSharingScreen = true,
                isWatchWithMeActive = true
            )
        )
    }

    @Test
    fun floatingWatchHud_autoCollapsesAfterFiveSecondsAndExpandsOnTap() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val hud = com.example.service.FloatingWatchHudView(
            context = context,
            onPauseResume = {},
            onToggleMute = {},
            onReconnect = {},
            onStop = {},
            onDragDelta = { _, _ -> }
        )

        assertTrue(hud.isExpanded)

        // Advance past the 5-second auto-collapse delay
        val mainLooper = Shadows.shadowOf(android.os.Looper.getMainLooper())
        mainLooper.idleFor(java.time.Duration.ofMillis(com.example.service.FloatingWatchHudView.AUTO_COLLAPSE_DELAY_MS + 500L))
        assertFalse(hud.isExpanded)

        // Tap the collapsed pill to expand controls again
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        val up = android.view.MotionEvent.obtain(0L, 50L, android.view.MotionEvent.ACTION_UP, 10f, 10f, 0)
        hud.dispatchTouchEvent(down)
        hud.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        assertTrue(hud.isExpanded)

        // Stays open before 5s, collapses again after 5s
        mainLooper.idleFor(java.time.Duration.ofMillis(3_000L))
        assertTrue(hud.isExpanded)
        mainLooper.idleFor(java.time.Duration.ofMillis(3_000L))
        assertFalse(hud.isExpanded)
    }
}
