package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.YunaPreferencesRepository
import com.example.model.YunaReminder
import com.example.model.YunaUiState
import com.example.ui.components.YunaWakeWordSection
import com.example.ui.theme.YunaTheme
import com.example.wake.BlockedLockReason
import com.example.wake.DeviceActionExecutor
import com.example.wake.LockScreenGuard
import com.example.wake.MediaAction
import com.example.wake.OfflineCommand
import com.example.wake.OfflineCommandRouter
import com.example.wake.WakeWordDetectorCore
import com.example.wake.WakeWordPolicy
import com.example.wake.WakeWordRuntimeStatus
import com.example.wake.WakeWordStateHolder
import kotlinx.coroutines.runBlocking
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
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
class YunaWakeWordTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun toneFrame(amp: Int, freqHz: Double = 600.0, sampleRate: Int = 16000, size: Int = 1600): ShortArray =
        ShortArray(size) { i ->
            (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toInt().coerceIn(-32767, 32767).toShort()
        }

    @Test
    fun defaults_wakeWordIsOffByDefault() {
        val state = YunaUiState()
        assertFalse(state.wakeWordEnabled)
        assertTrue(state.wakeWordPauseLowBattery)
        assertEquals(WakeWordRuntimeStatus.OFF, state.wakeWordStatus)
    }

    @Test
    fun voskPhraseMatcher_matchesOnlyTargetWakePhrases() {
        assertTrue(WakeWordDetectorCore.isWakePhraseMatch("""{"text":"hey yuna"}"""))
        assertTrue(WakeWordDetectorCore.isWakePhraseMatch("""{"partial":"ok yuna"}"""))
        assertTrue(WakeWordDetectorCore.isWakePhraseMatch("""{"text":"hi yuna"}"""))
        assertFalse(WakeWordDetectorCore.isWakePhraseMatch("""{"text":"[unk]"}"""))
        assertFalse(WakeWordDetectorCore.isWakePhraseMatch("""{"text":"hello everyone"}"""))
        assertFalse(WakeWordDetectorCore.isWakePhraseMatch("""{"partial":""}"""))
    }

    @Test
    fun acousticDetector_triggersInQuietRoomAndResistsSteadyNoisyRoom() {
        val sampleRate = 16000
        val quiet = toneFrame(amp = 100, freqHz = 300.0)
        val speech = toneFrame(amp = 4200, freqHz = 650.0)

        // Quiet room: two clear syllables ("Hey" + "Yuna") trigger wake word
        val quietDetector = WakeWordDetectorCore(sensitivity = 0.5f)
        var t = 0L
        var triggered = false
        val sequence = listOf(quiet, quiet, speech, speech, quiet, speech, speech, quiet)
        for (frame in sequence) {
            if (quietDetector.processPcmFrame(frame, sampleRate, t)) triggered = true
            t += 100L
        }
        assertTrue("Expected two-syllable speech to trigger wake word in quiet room", triggered)

        // Steady loud noisy room (e.g. fan/TV chatter) must NOT false-trigger at balanced sensitivity
        val noisyDetector = WakeWordDetectorCore(sensitivity = 0.4f)
        val loudSteady = toneFrame(amp = 2200, freqHz = 700.0)
        var noisyTriggers = 0
        t = 0L
        repeat(40) {
            if (noisyDetector.processPcmFrame(loudSteady, sampleRate, t)) noisyTriggers++
            t += 100L
        }
        assertEquals("Steady room noise should not trigger wake word", 0, noisyTriggers)

        // Strict sensitivity (0.0) rejects softer burst that high sensitivity (1.0) accepts
        val moderateBurst = toneFrame(amp = 1550, freqHz = 620.0)
        val strictDet = WakeWordDetectorCore(sensitivity = 0.0f)
        val highDet = WakeWordDetectorCore(sensitivity = 1.0f)
        var strictHit = false
        var highHit = false
        t = 0L
        for (frame in listOf(quiet, moderateBurst, moderateBurst, quiet, moderateBurst, moderateBurst, quiet)) {
            if (strictDet.processPcmFrame(frame, sampleRate, t)) strictHit = true
            if (highDet.processPcmFrame(frame, sampleRate, t)) highHit = true
            t += 100L
        }
        assertFalse(strictHit)
        assertTrue(highHit)

        // Cooldown prevents immediate re-trigger
        var secondHit = false
        for (frame in listOf(speech, speech, quiet, speech, speech, quiet)) {
            if (quietDetector.processPcmFrame(frame, sampleRate, t)) secondHit = true
            t += 100L
        }
        assertFalse("Cooldown should suppress back-to-back triggers", secondHit)
    }

    @Test
    fun offlineCommandRouter_parsesAllOfflineCommands() {
        assertEquals(OfflineCommand.Time, OfflineCommandRouter.parse("What time is it?"))
        assertEquals(OfflineCommand.Date, OfflineCommandRouter.parse("What's the date today"))
        assertEquals(OfflineCommand.Battery, OfflineCommandRouter.parse("How much battery do I have?"))
        assertEquals(OfflineCommand.Torch(true), OfflineCommandRouter.parse("Turn on flashlight"))
        assertEquals(OfflineCommand.Torch(false), OfflineCommandRouter.parse("Torch off"))
        assertEquals(OfflineCommand.Timer(300, "Yuna timer"), OfflineCommandRouter.parse("Set a timer for 5 minutes"))
        assertEquals(OfflineCommand.Alarm(7, 30, "Yuna alarm"), OfflineCommandRouter.parse("Set an alarm for 7:30 am"))
        assertEquals(OfflineCommand.Alarm(18, 0, "Yuna alarm"), OfflineCommandRouter.parse("Wake me up at 6 pm"))
        assertEquals(OfflineCommand.ReadReminders, OfflineCommandRouter.parse("Read my reminders"))
        assertEquals(
            OfflineCommand.AddReminder("drink water", 10),
            OfflineCommandRouter.parse("Remind me to drink water in 10 minutes")
        )
        assertEquals(OfflineCommand.Media(MediaAction.PLAY_PAUSE), OfflineCommandRouter.parse("Pause music"))
        assertEquals(OfflineCommand.Media(MediaAction.NEXT), OfflineCommandRouter.parse("Next song"))
        assertEquals(OfflineCommand.Media(MediaAction.PREVIOUS), OfflineCommandRouter.parse("Previous track"))
        assertEquals(OfflineCommand.Media(MediaAction.VOLUME_UP), OfflineCommandRouter.parse("Volume up"))
        assertEquals(OfflineCommand.Media(MediaAction.VOLUME_DOWN), OfflineCommandRouter.parse("Turn it down"))
        assertEquals(OfflineCommand.Media(MediaAction.MUTE), OfflineCommandRouter.parse("Mute"))
        assertEquals(OfflineCommand.OpenApp("google"), OfflineCommandRouter.parse("open google"))
        assertEquals(OfflineCommand.OpenApp("camera"), OfflineCommandRouter.parse("Hey Yuna launch the camera app"))
        assertNull(OfflineCommandRouter.parse("open games"))
        assertNull(OfflineCommandRouter.parse("Explain quantum computing"))
    }

    @Test
    fun lockScreenGuard_blocksPrivateInfoMessagesPurchasesAndDeletes() {
        assertEquals(BlockedLockReason.PRIVATE_INFO, LockScreenGuard.classify("Read my reminders"))
        assertEquals(BlockedLockReason.PRIVATE_INFO, LockScreenGuard.classify("What do you remember about me"))
        assertEquals(BlockedLockReason.SEND_MESSAGE, LockScreenGuard.classify("Send a message to Sam"))
        assertEquals(BlockedLockReason.SEND_MESSAGE, LockScreenGuard.classify("Call Mom"))
        assertEquals(BlockedLockReason.PURCHASE, LockScreenGuard.classify("Buy new headphones"))
        assertEquals(BlockedLockReason.PURCHASE, LockScreenGuard.classify("Order dinner"))
        assertEquals(BlockedLockReason.DELETE, LockScreenGuard.classify("Delete my reminders"))
        assertEquals(BlockedLockReason.DELETE, LockScreenGuard.classify("Clear chat history"))

        // Safe offline actions stay allowed on lock screen
        assertNull(LockScreenGuard.classify("What time is it"))
        assertNull(LockScreenGuard.classify("Battery level"))
        assertNull(LockScreenGuard.classify("Turn on flashlight"))
        assertNull(LockScreenGuard.classify("Set a timer for 5 minutes"))
        assertNull(LockScreenGuard.classify("Pause music"))
    }

    @Test
    fun lowBatteryPolicy_pausesOnlyWhenLowAndUnplugged() {
        assertTrue(WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery = true, batteryPercent = 12, isCharging = false))
        assertTrue(WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery = true, batteryPercent = 15, isCharging = false))
        assertFalse(WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery = true, batteryPercent = 10, isCharging = true))
        assertFalse(WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery = true, batteryPercent = 50, isCharging = false))
        assertFalse(WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery = false, batteryPercent = 5, isCharging = false))
    }

    @Test
    fun airplaneModeAndLockScreenReminders_behaveSafely() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
            assertTrue(DeviceActionExecutor.isAirplaneModeOn(context))
            assertFalse(DeviceActionExecutor.isOnline(context))

            val prefs = YunaPreferencesRepository(context)
            prefs.saveReminders(
                listOf(
                    YunaReminder(
                        message = "Take vitamins",
                        triggerAtMs = System.currentTimeMillis() + 60_000L,
                        enabled = true,
                        fired = false
                    )
                )
            )

            // Time works offline in airplane mode
            val timeReply = DeviceActionExecutor.executeOffline(context, OfflineCommand.Time, prefs, isLocked = true)
            assertTrue(timeReply.startsWith("It's "))

            // Reminders MUST NOT be read on lock screen
            val lockedReply = DeviceActionExecutor.executeOffline(context, OfflineCommand.ReadReminders, prefs, isLocked = true)
            assertTrue(lockedReply.contains("locked", ignoreCase = true))
            assertFalse(lockedReply.contains("vitamins", ignoreCase = true))

            // Reminders work offline when unlocked
            val unlockedReply = DeviceActionExecutor.executeOffline(context, OfflineCommand.ReadReminders, prefs, isLocked = false)
            assertTrue(unlockedReply.contains("Take vitamins"))

            // OpenApp respects lock screen and opens fallback website when unlocked
            val openLocked = DeviceActionExecutor.executeOffline(context, OfflineCommand.OpenApp("google"), prefs, isLocked = true)
            assertTrue(openLocked.contains("Unlock", ignoreCase = true))
            val openUnlocked = DeviceActionExecutor.executeOffline(context, OfflineCommand.OpenApp("google"), prefs, isLocked = false)
            assertTrue(openUnlocked.startsWith("Opening "))

            Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        }
    }

    @Test
    fun notificationStop_updatesSharedHolder() {
        WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.LISTENING_LOCAL)
        WakeWordStateHolder.notifyStoppedFromNotification()
        assertEquals(WakeWordRuntimeStatus.OFF, WakeWordStateHolder.status.value)
        assertTrue(WakeWordStateHolder.stopRequestedByNotif.value > 0L)
    }

    @Test
    fun wakeWordSettingsUi_showsAllControlsAndBackgroundGuide() {
        var toggled: Boolean? = null
        var lowBatteryToggled: Boolean? = null
        var importClicked = false
        var openedSettings = false

        composeRule.setContent {
            YunaTheme(darkTheme = true) {
                YunaWakeWordSection(
                    enabled = false,
                    sensitivity = 0.25f,
                    pauseOnLowBattery = true,
                    runtimeStatus = WakeWordRuntimeStatus.OFF,
                    voskInstalled = false,
                    onToggleEnabled = { toggled = it },
                    onSensitivityChange = {},
                    onTogglePauseLowBattery = { lowBatteryToggled = it },
                    onImportVoskModel = { importClicked = true },
                    onOpenAppSettings = { openedSettings = true }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(1, composeRule.onAllNodesWithTag("toggle_wake_word").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithTag("wake_word_sensitivity_slider").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithTag("toggle_wake_word_low_battery").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithTag("import_vosk_model_button").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Strict (noisy)").assertExists()

        composeRule.onNodeWithTag("toggle_wake_word").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("toggle_wake_word_low_battery").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("import_vosk_model_button").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(true, toggled)
        assertEquals(false, lowBatteryToggled)
        assertTrue(importClicked)

        // Background activity guide dialog
        composeRule.onNodeWithTag("open_battery_guide_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wake_bg_guide_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("wake_bg_guide_open_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(openedSettings)
        assertNotNull(DeviceActionExecutor)
    }
}
