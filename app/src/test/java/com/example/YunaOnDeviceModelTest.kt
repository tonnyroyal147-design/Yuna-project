package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.OnDeviceModelUtils
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderCapabilities
import com.example.model.AiTaskSlot
import com.example.model.OnDeviceModelState
import com.example.model.PendingOnlineSendPrompt
import com.example.ui.components.OnlineSendConfirmDialog
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaOnDeviceModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onDeviceProvider_hasExpectedDefaultsAndNoCloudCapabilities() {
        val provider = AiProvider.ON_DEVICE
        assertTrue(provider.isOnDevice)
        assertFalse(provider.supportsListModels)
        assertFalse(provider.requiresCustomBaseUrl)
        assertEquals("", provider.defaultBaseUrl)
        assertTrue(
            AiProviderCapabilities.supportedCapabilities(provider, "gemma-3-1b.litertlm").isEmpty()
        )
        val unsupported = AiProviderCapabilities.unsupportedFor(
            provider,
            "gemma-3-1b.litertlm",
            listOf(AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH)
        )
        assertEquals(listOf(AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH), unsupported)
    }

    @Test
    fun effectiveModel_usesImportedFileNameWhenOnDeviceSelected() {
        val state = AiModelsState(
            quickProvider = AiProvider.ON_DEVICE,
            hardProvider = AiProvider.GEMINI,
            onDevice = OnDeviceModelState(
                fileName = "gemma3-1b-it-int4.litertlm",
                filePath = "/files/litertlm/gemma3-1b-it-int4.litertlm",
                fileSizeBytes = 550L * 1024L * 1024L
            )
        )
        assertEquals("gemma3-1b-it-int4.litertlm", state.effectiveModel(AiTaskSlot.QUICK_CHAT))
        assertEquals(AiProvider.GEMINI.defaultQuickModel, state.effectiveModel(AiTaskSlot.HARD_TASKS))
    }

    @Test
    fun validationHelpers_checkExtensionSanitizeAndStorageBuffer() {
        assertTrue(OnDeviceModelUtils.isValidModelFileName("gemma.litertlm"))
        assertTrue(OnDeviceModelUtils.isValidModelFileName("GEMMA.LITERTLM"))
        assertFalse(OnDeviceModelUtils.isValidModelFileName("model.onnx"))
        assertFalse(OnDeviceModelUtils.isValidModelFileName("model.bin"))

        assertEquals("my_model.litertlm", OnDeviceModelUtils.sanitizeFileName("../dir/my model.litertlm"))
        assertEquals("custom.litertlm", OnDeviceModelUtils.sanitizeFileName("custom"))

        assertTrue(OnDeviceModelUtils.hasEnoughStorage(500L * 1024 * 1024, 900L * 1024 * 1024))
        assertFalse(OnDeviceModelUtils.hasEnoughStorage(500L * 1024 * 1024, 550L * 1024 * 1024))

        assertEquals("512.0 MB", OnDeviceModelUtils.formatBytes(512L * 1024 * 1024))
        assertEquals("1.50 GB", OnDeviceModelUtils.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("0 MB", OnDeviceModelUtils.formatBytes(0L))
    }

    @Test
    fun aiModelsScreen_onDeviceTab_showsImportStorageProgressErrorAndHidesApiKey() {
        var importClicks = 0
        var deleteClicks = 0
        val state = AiModelsState(
            quickProvider = AiProvider.ON_DEVICE,
            hardProvider = AiProvider.GEMINI,
            onDevice = OnDeviceModelState(
                fileName = "gemma-3-1b.litertlm",
                filePath = "/tmp/gemma-3-1b.litertlm",
                fileSizeBytes = 640L * 1024 * 1024,
                freeStorageBytes = 4L * 1024 * 1024 * 1024,
                isCopying = true,
                copyProgress = 0.45f,
                statusMessage = "Copying model into app storage… 45%",
                errorMessage = "Sample error banner"
            )
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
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
                    onImportOnDeviceModel = { importClicks++ },
                    onDeleteOnDeviceModel = { deleteClicks++ },
                    initialSelectedProvider = AiProvider.ON_DEVICE
                )
            }
        }

        composeRule.onNodeWithTag("ai_ondevice_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_no_key_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_storage_info").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_progress_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_error_text").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_api_key_input").assertDoesNotExist()
        composeRule.onNodeWithTag("ai_load_models_button").assertDoesNotExist()
        composeRule.onNodeWithText("Model size: 640.0 MB", substring = true).assertExists()
        composeRule.onNodeWithText("Free storage: 4.00 GB", substring = true).assertExists()

        // While copying, import & delete are disabled
        composeRule.onNodeWithTag("ai_ondevice_import_button").performClick()
        composeRule.onNodeWithTag("ai_ondevice_delete_button").performClick()
        assertEquals(0, importClicks)
        assertEquals(0, deleteClicks)
    }

    @Test
    fun onlineSendConfirmDialog_triggersSendKeepLocalAndCancel() {
        var sentOnline = 0
        var keptLocal = 0
        var cancelled = 0

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                OnlineSendConfirmDialog(
                    prompt = PendingOnlineSendPrompt(
                        targetProvider = AiProvider.OPENAI,
                        targetModel = "gpt-4.1",
                        reasonLabel = "hard task",
                        pendingUserMessage = "Explain quantum tunneling",
                        canAnswerOnDevice = true
                    ),
                    onSendOnline = { sentOnline++ },
                    onKeepOnDevice = { keptLocal++ },
                    onCancel = { cancelled++ }
                )
            }
        }

        composeRule.onNodeWithTag("online_send_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("OpenAI", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("online_send_keep_local").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("online_send_confirm").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("online_send_cancel").assertIsDisplayed().performClick()

        assertEquals(1, keptLocal)
        assertEquals(1, sentOnline)
        assertEquals(1, cancelled)
    }
}
