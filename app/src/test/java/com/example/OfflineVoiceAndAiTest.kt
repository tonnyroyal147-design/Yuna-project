package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.OnDeviceModelUtils
import com.example.data.YunaPreferencesRepository
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.OnDeviceModelState
import com.example.model.VoiceSettingsState
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.components.YunaVoiceScreen
import com.example.ui.theme.YunaTheme
import com.example.voice.OfflineVoiceDiagnostics
import com.example.wake.MediaAction
import com.example.wake.OfflineAiToolBridge
import com.example.wake.OfflineCommand
import com.example.wake.OfflineCommandRouter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class OfflineVoiceAndAiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun offlineCommandRouter_parsesWordNumbersSpacedAlarmsAndUnmute() {
        val timer = OfflineCommandRouter.parse("set a timer for five minutes")
        assertEquals(OfflineCommand.Timer(300, "Yuna timer"), timer)

        val alarm = OfflineCommandRouter.parse("wake me up at 6 30 am")
        assertEquals(OfflineCommand.Alarm(6, 30, "Yuna alarm"), alarm)

        val unmute = OfflineCommandRouter.parse("please turn off mute")
        assertEquals(OfflineCommand.Media(MediaAction.UNMUTE), unmute)
    }

    @Test
    fun offlineAiToolBridge_parsesAndExecutesReminderTagRespectfullyOfLockState() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = YunaPreferencesRepository(context)
        prefs.saveReminders(emptyList())

        val lockedResult = OfflineAiToolBridge.executeIfPresent(
            context = context,
            rawReply = "[MOOD:HAPPY] I'll save that! [TOOL:REMIND|15|Take vitamins]",
            prefsRepo = prefs,
            isLocked = true
        )
        assertTrue(lockedResult.cleanReply.contains("Unlock", ignoreCase = true))
        assertEquals(0, prefs.storedData.first().reminders.size)

        val unlockedResult = OfflineAiToolBridge.executeIfPresent(
            context = context,
            rawReply = "[MOOD:HAPPY] Got it, setting your reminder! [TOOL:REMIND|15|Take vitamins]",
            prefsRepo = prefs,
            isLocked = false
        )
        assertTrue(unlockedResult.updatedReminders)
        assertTrue(unlockedResult.cleanReply.contains("Take vitamins"))
        val saved = prefs.storedData.first().reminders
        assertEquals(1, saved.size)
        assertTrue(saved.first().message.contains("Take vitamins", ignoreCase = true))
    }

    @Test
    fun onDeviceModelUtils_validateModelFileDetectsBlankOrValidHeader() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dir = File(context.cacheDir, "test_litert").apply { mkdirs() }
        val blankFile = File(dir, "blank.litertlm").apply {
            writeBytes(ByteArray(2048))
        }
        val blankErr = OnDeviceModelUtils.validateModelFile(blankFile)
        assertNotNull(blankErr)
        assertTrue(blankErr!!.contains("blank", ignoreCase = true))

        val goodFile = File(dir, "valid.litertlm").apply {
            val bytes = ByteArray(2048) { 0x2A }
            writeBytes(bytes)
        }
        assertNull(OnDeviceModelUtils.validateModelFile(goodFile))
        dir.deleteRecursively()
    }

    @Test
    fun offlineVoiceDiagnostics_reportsReadyVsMissingOfflineSetup() {
        val ready = OfflineVoiceDiagnostics.evaluateCounts(
            isDeviceOnline = false,
            androidOnDeviceSttReady = true,
            systemSpeechRecognizerReady = true,
            voskModelInstalled = false,
            offlinePhoneVoiceCount = 2,
            piperVoicesCount = 0,
            preferredLanguageTag = "sw-KE",
            preferredLanguageOfflineTtsReady = true
        )
        assertTrue(ready.offlineSttReady)
        assertTrue(ready.offlineTtsReady)
        assertEquals("Offline Voice Ready", ready.summaryBadge)

        val needsPack = OfflineVoiceDiagnostics.evaluateCounts(
            isDeviceOnline = false,
            androidOnDeviceSttReady = false,
            systemSpeechRecognizerReady = true,
            voskModelInstalled = false,
            offlinePhoneVoiceCount = 0,
            piperVoicesCount = 0,
            preferredLanguageTag = "auto",
            preferredLanguageOfflineTtsReady = true
        )
        assertEquals("Offline Voice Setup Needed", needsPack.summaryBadge)
        assertTrue(needsPack.detailMessage.contains("Vosk", ignoreCase = true))
    }

    @Test
    fun voiceScreen_showsOfflineCheckCardAndTriggersTestCallback() {
        var checkClicks = 0
        val settings = VoiceSettingsState(
            offlineReadinessBadge = "Offline Voice Ready",
            offlineReadinessMessage = "Offline Voice Ready — Android on-device STT + 2 offline voices ready.",
            offlineReadinessReady = true
        )
        composeRule.setContent {
            YunaTheme {
                YunaVoiceScreen(
                    voiceSettings = settings,
                    onClose = {},
                    onSelectVoice = {},
                    onPreviewVoice = {},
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
                    onRunOfflineVoiceTest = { checkClicks++ }
                )
            }
        }
        composeRule.onNodeWithTag("voice_offline_check_card").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_offline_check_status").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_run_offline_check_button").performClick()
        assertEquals(1, checkClicks)
    }

    @Test
    fun aiModelsScreen_showsOfflineDeviceTasksBadgeOnOnDeviceTab() {
        val state = AiModelsState(
            quickProvider = AiProvider.ON_DEVICE,
            hardProvider = AiProvider.ON_DEVICE,
            onDevice = OnDeviceModelState(
                fileName = "gemma-3-1b.litertlm",
                filePath = "/tmp/gemma-3-1b.litertlm",
                fileSizeBytes = 500L * 1024L * 1024L,
                isLoaded = true,
                statusMessage = "Ready on-device! 2048-token context (320ms load, 180ms reply)"
            )
        )
        composeRule.setContent {
            YunaTheme {
                YunaAiModelsScreen(
                    aiModels = state,
                    onClose = {},
                    onSelectQuickProvider = {},
                    onSelectHardProvider = {},
                    onUpdateModelName = { _, _ -> },
                    onUpdateBaseUrl = { _, _ -> },
                    onSaveApiKey = { _, _ -> },
                    onDeleteApiKey = {},
                    onLoadModels = { _, _ -> },
                    onTestConnection = { _, _ -> },
                    initialSelectedProvider = AiProvider.ON_DEVICE
                )
            }
        }
        composeRule.onNodeWithTag("ai_ondevice_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_offline_tasks_badge").assertExists()
        composeRule.onNodeWithText("Offline device tasks enabled", substring = true).assertExists()
    }
}
