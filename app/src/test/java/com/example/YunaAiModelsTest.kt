package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.KeyCipher
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderCapabilities
import com.example.model.AiProviderConfig
import com.example.model.AiUrlValidator
import com.example.model.PendingGeminiFallbackPrompt
import com.example.ui.components.GeminiFallbackDialog
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
class YunaAiModelsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun pump(ms: Long = 200L) {
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.waitForIdle()
    }

    @Test
    fun urlValidator_requiresStrictHttps() {
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("https://api.openai.com/v1/").isSuccess)
        assertEquals(
            "https://api.openai.com/v1",
            AiUrlValidator.validateHttpsBaseUrl("https://api.openai.com/v1/").getOrNull()
        )
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("http://api.openai.com/v1").isFailure)
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("").isFailure)
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("https://user:pass@api.example.com/v1").isFailure)
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("https://api.example.com/v1?key=123").isFailure)
        assertTrue(AiUrlValidator.validateHttpsBaseUrl("https://api.example.com/v1#frag").isFailure)
    }

    @Test
    fun errorSanitizer_redactsApiKey() {
        val secret = "sk-test-secret-123456"
        val cleaned = AiUrlValidator.sanitizeErrorText("Failed auth with $secret", secret)
        assertFalse(cleaned.contains(secret))
        assertTrue(cleaned.contains("[REDACTED]"))

        val shortToken = AiUrlValidator.sanitizeErrorText("Authorization: abc failed", "abc")
        assertFalse(shortToken.contains("abc"))
        assertTrue(shortToken.contains("[REDACTED]"))
    }

    @Test
    fun aiKeyStore_encryptsAndDeletesKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeCipher = object : KeyCipher {
            override fun encrypt(plainText: String): String {
                val xored = plainText.toByteArray(Charsets.UTF_8).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
                return "enc:" + Base64.getEncoder().encodeToString(xored)
            }

            override fun decrypt(cipherBlob: String): String? {
                if (!cipherBlob.startsWith("enc:")) return null
                val raw = Base64.getDecoder().decode(cipherBlob.removePrefix("enc:"))
                val plain = raw.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
                return String(plain, Charsets.UTF_8)
            }
        }
        val store = AiKeyStore(context, fakeCipher)
        store.deleteAllKeys()

        val rawSecret = "sk-live-secret-987654"
        assertTrue(store.saveKey(AiProvider.GROQ, rawSecret))
        assertTrue(store.hasKey(AiProvider.GROQ))

        val prefs = context.getSharedPreferences(AiKeyStore.PREFS_NAME, Context.MODE_PRIVATE)
        val storedBlob = prefs.getString("enc_key_groq", null)
        assertNotEquals(rawSecret, storedBlob)
        assertEquals(rawSecret, store.getKey(AiProvider.GROQ))

        store.deleteKey(AiProvider.GROQ)
        assertFalse(store.hasKey(AiProvider.GROQ))
        assertNull(store.getKey(AiProvider.GROQ))
    }

    @Test
    fun parseModelsResponse_handlesOpenAiAndGeminiFormats() {
        val client = AiProviderClient()
        val openAiJson = """{"data":[{"id":"gpt-4.1"},{"id":"gpt-4o-mini"},{"id":"gpt-4.1"}]}"""
        assertEquals(
            listOf("gpt-4.1", "gpt-4o-mini"),
            client.parseModelsResponse(AiProvider.OPENAI, openAiJson)
        )

        val geminiJson = """{"models":[{"name":"models/gemini-3.5-flash-lite"},{"name":"models/gemini-4-hydrogen"}]}"""
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen"),
            client.parseModelsResponse(AiProvider.GEMINI, geminiJson)
        )
    }

    @Test
    fun capabilityChecks_flagUnsupportedModelsCorrectly() {
        val all = AiFeatureCapability.entries
        assertTrue(AiProviderCapabilities.unsupportedFor(AiProvider.GEMINI, "gemini-3.5-flash-lite", all).isEmpty())

        val groqMissing = AiProviderCapabilities.unsupportedFor(
            AiProvider.GROQ,
            "llama-3.1-8b-instant",
            listOf(AiFeatureCapability.VOICE, AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH)
        )
        assertEquals(
            listOf(AiFeatureCapability.VOICE, AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH),
            groqMissing
        )

        val anthropicMissing = AiProviderCapabilities.unsupportedFor(
            AiProvider.ANTHROPIC,
            "claude-sonnet-4-20250514",
            listOf(AiFeatureCapability.VOICE, AiFeatureCapability.IMAGES)
        )
        assertEquals(listOf(AiFeatureCapability.VOICE), anthropicMissing)

        val customMissing = AiProviderCapabilities.unsupportedFor(AiProvider.CUSTOM, "my-model", all)
        assertEquals(all, customMissing)
    }

    @Test
    fun aiModelsScreen_showsAllProvidersAndHandlesCustomUrlAndKeyActions() {
        var quickSelected: AiProvider? = null
        var hardSelected: AiProvider? = null
        var savedKey: Pair<AiProvider, String>? = null
        var deletedProvider: AiProvider? = null
        var loadCalled: AiProvider? = null
        var testCalled: AiProvider? = null

        val state = AiModelsState(
            quickProvider = AiProvider.GEMINI,
            hardProvider = AiProvider.OPENAI,
            configs = AiProvider.entries.associateWith { p ->
                AiProviderConfig(
                    modelName = p.defaultQuickModel,
                    customBaseUrl = if (p == AiProvider.CUSTOM) "http://insecure.example/v1" else p.defaultBaseUrl,
                    hasSavedKey = p == AiProvider.OPENAI,
                    availableModels = if (p == AiProvider.CUSTOM) listOf("local-llama-3") else emptyList(),
                    testStatusMessage = "Connected!",
                    testSucceeded = true
                )
            }
        )

        composeRule.setContent {
            YunaTheme(darkTheme = true) {
                YunaAiModelsScreen(
                    aiModels = state,
                    onClose = {},
                    onSelectQuickProvider = { quickSelected = it },
                    onSelectHardProvider = { hardSelected = it },
                    onUpdateModelName = { _, _ -> },
                    onUpdateBaseUrl = { _, _ -> },
                    onSaveApiKey = { p, k -> savedKey = p to k },
                    onDeleteApiKey = { deletedProvider = it },
                    onLoadModels = { p, _ -> loadCalled = p },
                    onTestConnection = { p, _ -> testCalled = p }
                )
            }
        }
        composeRule.waitForIdle()

        // All 6 provider tabs exist
        AiProvider.entries.forEach { provider ->
            assertEquals(1, composeRule.onAllNodesWithTag("ai_provider_tab_${provider.id}").fetchSemanticsNodes().size)
        }

        // Routing chips fire callbacks
        composeRule.onNodeWithTag("ai_quick_provider_groq").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("ai_hard_provider_anthropic").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiProvider.GROQ, quickSelected)
        assertEquals(AiProvider.ANTHROPIC, hardSelected)

        // Switch to Custom and verify HTTP URL error is shown
        composeRule.onNodeWithTag("ai_provider_tab_custom").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, composeRule.onAllNodesWithTag("ai_base_url_input", useUnmergedTree = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("HTTPS is required", substring = true).assertExists()

        // Key field toggles visibility, saves, and deletes
        composeRule.onNodeWithTag("ai_api_key_input").performTextInput("sk-custom-key-123")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_toggle_key_visibility").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_api_key_input").assertTextContains("sk-custom-key-123")

        composeRule.onNodeWithTag("ai_save_key_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(AiProvider.CUSTOM to "sk-custom-key-123", savedKey)

        composeRule.onNodeWithTag("ai_load_models_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("ai_test_connection_button").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiProvider.CUSTOM, loadCalled)
        assertEquals(AiProvider.CUSTOM, testCalled)

        composeRule.onNodeWithTag("ai_delete_key_button").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiProvider.CUSTOM, deletedProvider)
    }

    @Test
    fun geminiFallbackDialog_promptsInsteadOfSilentSwitch() {
        composeRule.mainClock.autoAdvance = false
        var confirmed = false
        var cancelled = false

        val prompt = PendingGeminiFallbackPrompt(
            unsupportedFeatures = listOf(AiFeatureCapability.VOICE, AiFeatureCapability.SEARCH),
            provider = AiProvider.GROQ,
            modelName = "llama-3.1-8b-instant",
            pendingUserMessage = "What is the latest news?",
            pendingIncludeScreenHint = false,
            isVoiceRequest = true
        )

        composeRule.setContent {
            YunaTheme(darkTheme = true) {
                GeminiFallbackDialog(
                    prompt = prompt,
                    onUseGemini = { confirmed = true },
                    onCancel = { cancelled = true }
                )
            }
        }
        pump()

        composeRule.onNodeWithTag("gemini_fallback_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Groq", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Voice, Search", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("gemini_fallback_confirm").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("gemini_fallback_cancel").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(confirmed)
        assertTrue(cancelled)
    }

    @Test
    fun viewModel_offersGeminiInsteadOfSilentFallbackForUnsupportedVoiceRequest() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        try {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val vm = YunaViewModel(app)
            store.put("vm", vm)
            vm.selectQuickProvider(AiProvider.GROQ)
            vm.sendMessage("Tell me a joke", fromVoice = true)

            val offer = vm.uiState.value.pendingGeminiOffer
            assertEquals(AiProvider.GROQ, offer?.provider)
            assertTrue(offer?.unsupportedFeatures?.contains(AiFeatureCapability.VOICE) == true)

            vm.dismissGeminiFallback()
            assertNull(vm.uiState.value.pendingGeminiOffer)
        } finally {
            store.clear()
            Thread.sleep(120L)
            Dispatchers.resetMain()
        }
    }
}
