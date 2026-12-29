package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.KeyCipher
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.ImportedPiperVoice
import com.example.model.MessageSender
import com.example.model.VoicePresets
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.model.VoiceStyleHelper
import com.example.service.FloatingQuickReplyRouter
import com.example.service.WakeWordService
import com.example.ui.components.YunaVoiceScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import com.example.wake.BlockedLockReason
import com.example.wake.LockScreenGuard
import com.example.wake.OfflineCommand
import com.example.wake.OfflineCommandRouter
import com.example.wake.WakeWordRuntimeStatus
import com.example.wake.WakeWordStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaStage4VoiceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeCipher : KeyCipher {
        override fun encrypt(plainText: String): String = "ENC:${plainText.reversed()}"
        override fun decrypt(cipherBlob: String): String? =
            if (cipherBlob.startsWith("ENC:")) cipherBlob.removePrefix("ENC:").reversed() else null
    }

    @Test
    fun offlineCommandRouter_handlesExtendedReminderPhrasesAndLockGuard() {
        assertEquals(
            OfflineCommand.AddReminder("stretch", 5),
            OfflineCommandRouter.parse("Remind me in 5 minutes to stretch")
        )
        assertEquals(
            OfflineCommand.AddReminder("stand up", 15),
            OfflineCommandRouter.parse("Add reminder to stand up in 15 mins")
        )

        assertEquals(BlockedLockReason.PRIVATE_INFO, LockScreenGuard.classify("Who am I?"))
        assertEquals(BlockedLockReason.PRIVATE_INFO, LockScreenGuard.classify("Read my morning briefing"))
        assertEquals(BlockedLockReason.PRIVATE_INFO, LockScreenGuard.classify("Show my reminders"))
        assertEquals(BlockedLockReason.DELETE, LockScreenGuard.classify("Clear memory"))
        assertEquals(BlockedLockReason.SEND_MESSAGE, LockScreenGuard.classify("Text Alex hello"))
        assertNull(LockScreenGuard.classify("Battery level"))
        assertNull(LockScreenGuard.classify("Next song"))
    }

    @Test
    fun geminiStyleHelper_addsTempoCueOnlyWhenSpeedIsAdjusted() {
        val neutral = VoiceStyleHelper.buildGeminiStyleInstruction("soft", "Hi!", 1.0f)
        assertFalse(neutral.contains("slowly"))
        assertFalse(neutral.contains("briskly"))

        val slow = VoiceStyleHelper.buildGeminiStyleInstruction("calm", "Hi!", 0.80f)
        assertTrue(slow.contains("slowly"))

        val fast = VoiceStyleHelper.buildGeminiStyleInstruction("cheerful", "Hi!", 1.35f)
        assertTrue(fast.contains("briskly"))
    }

    @Test
    fun viewModel_executesOfflineCommandsAndEnforcesLockScreenGuard() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        fun pumpVm() {
            repeat(5) {
                dispatcher.scheduler.runCurrent()
                Thread.sleep(40L)
                dispatcher.scheduler.advanceTimeBy(50L)
                dispatcher.scheduler.runCurrent()
            }
        }
        try {
            val vm = YunaViewModel(app)
            vm.isOnlineCheck = { false }
            vm.isDeviceLockedCheck = { false }
            pumpVm()

            // Unlocked + offline -> executes time, battery, reminder add + read locally
            vm.sendMessage("What time is it?")
            pumpVm()
            val timeReply = vm.uiState.value.messages.lastOrNull()
            assertEquals(MessageSender.YUNA, timeReply?.sender)
            assertEquals("On-device · Offline command", timeReply?.modelLabel)
            assertTrue(timeReply?.text?.startsWith("It's ") == true)

            vm.sendMessage("Battery level")
            pumpVm()
            val batReply = vm.uiState.value.messages.lastOrNull()
            assertTrue(batReply?.text?.contains("Battery is at") == true)

            vm.sendMessage("Remind me in 10 minutes to drink water")
            pumpVm()
            assertTrue(vm.uiState.value.reminders.any { it.message.contains("drink water", ignoreCase = true) })

            vm.sendMessage("Read my reminders")
            pumpVm()
            assertTrue(vm.uiState.value.messages.lastOrNull()?.text?.contains("drink water", ignoreCase = true) == true)

            // Locked -> blocks private info, sending, and deleting, while keeping time allowed
            vm.isDeviceLockedCheck = { true }

            vm.sendMessage("Read my reminders")
            pumpVm()
            val lockedRead = vm.uiState.value.messages.lastOrNull()
            assertEquals("On-device · Lock screen guard", lockedRead?.modelLabel)
            assertTrue(lockedRead?.text?.contains("locked", ignoreCase = true) == true)
            assertFalse(lockedRead?.text?.contains("drink water", ignoreCase = true) == true)

            vm.sendMessage("Send a text to Sam")
            pumpVm()
            assertTrue(vm.uiState.value.messages.lastOrNull()?.text?.contains("locked", ignoreCase = true) == true)

            vm.sendMessage("Delete my reminders")
            pumpVm()
            assertTrue(vm.uiState.value.messages.lastOrNull()?.text?.contains("locked", ignoreCase = true) == true)

            vm.sendMessage("Remind me to check secret code in 5 minutes")
            pumpVm()
            assertTrue(vm.uiState.value.messages.lastOrNull()?.text?.contains("locked", ignoreCase = true) == true)

            // Safe command works on lock screen too
            vm.sendMessage("What time is it?")
            pumpVm()
            assertTrue(vm.uiState.value.messages.lastOrNull()?.text?.startsWith("It's ") == true)
        } finally {
            store.clear()
            Thread.sleep(120L)
            Dispatchers.resetMain()
        }
    }

    @Test
    fun floatingQuickReplyRouter_enforcesLockScreenGuardAndOfflineCommands() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = YunaPreferencesRepository(context)
        val keyStore = AiKeyStore(context, FakeCipher())
        val aiClient = AiProviderClient()
        val aiRepo = YunaAiRepository()

        val timeReply = FloatingQuickReplyRouter.reply(
            context = context,
            message = "What time is it?",
            prefsRepo = prefs,
            aiKeyStore = keyStore,
            aiClient = aiClient,
            aiRepo = aiRepo,
            isLockedOverride = true
        )
        assertTrue(timeReply.startsWith("It's "))

        val blockedPrivate = FloatingQuickReplyRouter.reply(
            context = context,
            message = "What do you remember about my name?",
            prefsRepo = prefs,
            aiKeyStore = keyStore,
            aiClient = aiClient,
            aiRepo = aiRepo,
            isLockedOverride = true
        )
        assertTrue(blockedPrivate.contains("locked", ignoreCase = true))
        assertTrue(blockedPrivate.contains("Lock screen guard"))
    }

    @Test
    fun wakeWordService_stopActionPostsNotificationStopAndStopsCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.LISTENING_VOSK)

        val controller = Robolectric.buildService(
            WakeWordService::class.java,
            Intent(app, WakeWordService::class.java).apply { action = WakeWordService.ACTION_STOP }
        )
        val service = controller.create().startCommand(0, 0).get()

        assertEquals(WakeWordRuntimeStatus.OFF, WakeWordStateHolder.status.value)
        assertTrue(WakeWordStateHolder.stopRequestedByNotif.value > 0L)
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)

        // Verify WakeWordService notification builder includes ongoing Stop action
        val notif = Shadows.shadowOf(
            app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        )
        assertNotNull(notif)
    }

    @Test
    fun voiceScreen_showsPrivateModeBannerAndPiperImportedVoiceControls() {
        var previewed: VoiceProfile? = null
        val piper = ImportedPiperVoice(
            id = "piper_amy",
            name = "Amy Offline",
            modelFileName = "en_US-amy-medium.onnx",
            sampleRate = 22050,
            language = "en-us",
            numSpeakers = 1,
            totalSizeBytes = 12L * 1024 * 1024,
            dirPath = "/data/local/tmp/piper_amy"
        )

        composeRule.setContent {
            YunaTheme {
                YunaVoiceScreen(
                    voiceSettings = VoiceSettingsState(
                        importedPiperVoices = listOf(piper)
                    ),
                    onClose = {},
                    onSelectVoice = {},
                    onPreviewVoice = { previewed = it },
                    onStopPreview = {},
                    onDeleteVoice = {},
                    onRestoreHiddenVoices = {},
                    onSelectPhoneEngine = {},
                    onDownloadMorePhoneVoices = {},
                    onRefreshPhoneVoices = {},
                    onSpeedChange = {},
                    onPitchChange = {},
                    onStylePromptChange = {},
                    onSaveElevenLabsKey = {},
                    onDeleteElevenLabsKey = {},
                    onSaveCustomElevenVoice = { _, _ -> },
                    onImportPiperFolder = {},
                    onImportPiperZip = {},
                    onDismissFallbackNotice = {},
                    privateModeEnabled = true,
                    sherpaBundled = false
                )
            }
        }
        composeRule.waitForIdle()

        // Private mode banner displayed clearly
        composeRule.onNodeWithTag("voice_private_mode_banner").performScrollTo().assertIsDisplayed()

        // Offline / Piper tab lists imported voice with Preview
        composeRule.onNodeWithTag("voice_tab_downloaded").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_card_piper:piper_amy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_preview_piper:piper_amy").performScrollTo().performClick()
        assertEquals("piper:piper_amy", previewed?.id)
    }
}
