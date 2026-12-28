package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainMode
import com.example.model.AiBrainRouter
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderConfig
import com.example.model.AiTaskSlot
import com.example.model.AiUrlValidator
import com.example.model.BrainRouteDecision
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.OnDeviceModelState
import com.example.model.PendingOnlineSendPrompt
import com.example.model.YunaUiState
import com.example.ui.components.OnlineSendConfirmDialog
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.components.YunaChatPanel
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaStage3BrainsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val importedModel = OnDeviceModelState(
        fileName = "gemma-3-1b.litertlm",
        filePath = "/data/local/tmp/gemma-3-1b.litertlm",
        fileSizeBytes = 512L * 1024 * 1024
    )

    @Test
    fun nvidiaBaseUrl_passesStrictHttpsValidation() {
        val validated = AiUrlValidator.validateHttpsBaseUrl(AiProvider.NVIDIA_NIM_BASE_URL)
        assertTrue(validated.isSuccess)
        assertEquals("https://integrate.api.nvidia.com/v1", validated.getOrNull())
    }

    @Test
    fun brainRouter_enforcesPrivateOfflineOnlineAndAutoOfflineOriginRules() {
        val cloudStateWithModel = AiModelsState(
            quickProvider = AiProvider.OPENAI,
            hardProvider = AiProvider.ANTHROPIC,
            brainMode = AiBrainMode.AUTO,
            privateModeEnabled = false,
            onDevice = importedModel
        )

        // 1. Auto + offline -> falls back to on-device and marks offline origin
        val autoOffline = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = false,
            startedOfflineInAuto = false,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )
        assertEquals(BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true), autoOffline)

        // 2. Auto + back online after offline start -> asks before sending online
        val autoBackOnline = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = true,
            startedOfflineInAuto = true,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )
        assertTrue(autoBackOnline is BrainRouteDecision.AskOnlineConfirmation)
        val confirm = autoBackOnline as BrainRouteDecision.AskOnlineConfirmation
        assertTrue(confirm.startedOfflineWarning)
        assertEquals(AiProvider.OPENAI, confirm.targetProvider)

        // 3. After user approves sending online -> executes chosen cloud provider
        val approvedOnline = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = true,
            startedOfflineInAuto = true,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = true,
            forceGemini = false,
            forceOnDevice = false
        )
        assertTrue(approvedOnline is BrainRouteDecision.ExecuteCloud)

        // 4. Online mode when offline -> honest Blocked (no silent fallback)
        val onlineWhenOffline = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel.copy(brainMode = AiBrainMode.ONLINE),
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = false,
            startedOfflineInAuto = false,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )
        assertTrue(onlineWhenOffline is BrainRouteDecision.Blocked)

        // 5. Offline mode -> stays on-device even if internet exists
        val forcedOffline = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel.copy(brainMode = AiBrainMode.OFFLINE),
            taskSlot = AiTaskSlot.HARD_TASKS,
            isOnline = true,
            startedOfflineInAuto = false,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = true,
            forceGemini = true,
            forceOnDevice = false
        )
        assertEquals(BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true), forcedOffline)

        // 6. Private mode -> never hits cloud even with online connection or forceGemini, and blocks images
        val privateText = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel.copy(
                brainMode = AiBrainMode.ONLINE,
                privateModeEnabled = true
            ),
            taskSlot = AiTaskSlot.HARD_TASKS,
            isOnline = true,
            startedOfflineInAuto = false,
            hasImageAttachment = false,
            requestedCapabilities = listOf(AiFeatureCapability.VOICE),
            allowOnlineOnce = true,
            forceGemini = true,
            forceOnDevice = false
        )
        assertEquals(BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true), privateText)

        val privateImage = AiBrainRouter.resolveRoute(
            aiModels = cloudStateWithModel.copy(privateModeEnabled = true),
            taskSlot = AiTaskSlot.HARD_TASKS,
            isOnline = true,
            startedOfflineInAuto = false,
            hasImageAttachment = true,
            requestedCapabilities = listOf(AiFeatureCapability.IMAGES),
            allowOnlineOnce = true,
            forceGemini = true,
            forceOnDevice = false
        )
        assertTrue(privateImage is BrainRouteDecision.Blocked)

        // Badge formatting
        assertEquals("Groq · llama-3.1-8b-instant", AiBrainRouter.formatModelBadge("Groq", "llama-3.1-8b-instant"))
    }

    @Test
    fun preferences_persistBrainModePrivateModeStartedOfflineAndModelLabel() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = YunaPreferencesRepository(context)
        repo.forgetMe()

        val stateToSave = AiModelsState(
            quickProvider = AiProvider.CUSTOM,
            hardProvider = AiProvider.OPENROUTER,
            brainMode = AiBrainMode.OFFLINE,
            privateModeEnabled = true
        )
        repo.saveAiModelsMeta(stateToSave)
        repo.saveStartedOfflineInAuto(true)
        repo.saveMessages(
            listOf(
                ChatMessage(id = "u1", sender = MessageSender.USER, text = "Hello"),
                ChatMessage(
                    id = "y1",
                    sender = MessageSender.YUNA,
                    text = "Hi there!",
                    modelLabel = "On-device · gemma-3-1b.litertlm"
                )
            )
        )

        val loaded = repo.storedData.first()
        assertEquals(AiBrainMode.OFFLINE, loaded.aiModels.brainMode)
        assertTrue(loaded.aiModels.privateModeEnabled)
        assertTrue(loaded.startedOfflineInAuto)
        assertEquals(2, loaded.messages.size)
        assertEquals("On-device · gemma-3-1b.litertlm", loaded.messages[1].modelLabel)

        repo.forgetMe()
    }

    @Test
    fun viewModel_privateAndOfflineGuards_blockCloudAndAnnotateMessages() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        try {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val vm = YunaViewModel(app)
            store.put("vm", vm)
            vm.isOnlineCheck = { false }

            // Offline Auto without imported model blocks cleanly with modelLabel
            vm.setBrainMode(AiBrainMode.AUTO)
            vm.sendMessage("Summarize my schedule")
            val blockedReply = vm.uiState.value.messages.lastOrNull()
            assertEquals(MessageSender.YUNA, blockedReply?.sender)
            assertEquals("On-device · Guard", blockedReply?.modelLabel)

            // Private mode blocks MediaProjection screen reading, model fetch, and connection test
            vm.setPrivateMode(true)
            assertTrue(vm.uiState.value.aiModels.privateModeEnabled)
            val beforeSeq = vm.readScreenRequestSeq.value
            vm.requestReadScreen()
            assertEquals(beforeSeq, vm.readScreenRequestSeq.value)
            assertTrue(vm.uiState.value.snackMessage?.contains("Private", ignoreCase = true) == true)

            vm.loadProviderModels(AiProvider.OPENAI, "sk-fake-test")
            assertFalse(vm.uiState.value.aiModels.configFor(AiProvider.OPENAI).isLoadingModels)
            assertTrue(
                vm.uiState.value.aiModels.configFor(AiProvider.OPENAI)
                    .testStatusMessage?.contains("Private", ignoreCase = true) == true
            )

            // Local command adds "On-device · Local command" modelLabel
            vm.sendMessage("play games")
            val gameReply = vm.uiState.value.messages.lastOrNull()
            assertEquals("On-device · Local command", gameReply?.modelLabel)
        } finally {
            store.clear()
            Thread.sleep(120L)
            Dispatchers.resetMain()
        }
    }

    @Test
    fun aiModelsScreen_rendersBrainModesPrivateSwitchAndNvidiaPreset() {
        var selectedMode: AiBrainMode? = null
        var privateToggled: Boolean? = null
        var updatedUrl: Pair<AiProvider, String>? = null
        var updatedModel: Pair<AiProvider, String>? = null

        val state = AiModelsState(
            brainMode = AiBrainMode.AUTO,
            privateModeEnabled = false,
            configs = AiProvider.entries.associateWith { p ->
                AiProviderConfig(
                    modelName = if (p == AiProvider.CUSTOM) "" else p.defaultQuickModel,
                    customBaseUrl = if (p == AiProvider.CUSTOM) "" else p.defaultBaseUrl
                )
            }
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaAiModelsScreen(
                    aiModels = state,
                    onClose = {},
                    onSelectQuickProvider = {},
                    onSelectHardProvider = {},
                    onUpdateModelName = { p, m -> updatedModel = p to m },
                    onUpdateBaseUrl = { p, u -> updatedUrl = p to u },
                    onSaveApiKey = { _, _ -> },
                    onDeleteApiKey = {},
                    onLoadModels = { _, _ -> },
                    onTestConnection = { _, _ -> },
                    onSelectBrainMode = { selectedMode = it },
                    onTogglePrivateMode = { privateToggled = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Brain modes & Private switch are rendered and interactive
        composeRule.onNodeWithTag("ai_brain_mode_auto").assertExists()
        composeRule.onNodeWithTag("ai_brain_mode_online").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiBrainMode.ONLINE, selectedMode)
        composeRule.onNodeWithTag("ai_brain_mode_offline").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiBrainMode.OFFLINE, selectedMode)

        composeRule.onNodeWithTag("ai_private_mode_switch").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(true, privateToggled)

        // Custom tab exposes NVIDIA NIM preset chip
        composeRule.onNodeWithTag("ai_provider_tab_custom").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_nvidia_preset_chip").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(AiProvider.CUSTOM to AiProvider.NVIDIA_NIM_BASE_URL, updatedUrl)
        assertEquals(AiProvider.CUSTOM to AiProvider.NVIDIA_DEFAULT_MODEL, updatedModel)
    }

    @Test
    fun onlineSendDialogAndChatPanel_showOfflineOriginWarningAndModelLabels() {
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaChatPanel(
                    state = YunaUiState(
                        chatExpanded = true,
                        messages = listOf(
                            ChatMessage(id = "u1", sender = MessageSender.USER, text = "Hello Yuna"),
                            ChatMessage(
                                id = "y1",
                                sender = MessageSender.YUNA,
                                text = "Here is your answer!",
                                modelLabel = "OpenAI · gpt-4o-mini"
                            ),
                            ChatMessage(
                                id = "e1",
                                sender = MessageSender.YUNA,
                                text = "Network error",
                                isError = true,
                                modelLabel = "OpenAI · gpt-4o-mini"
                            )
                        )
                    ),
                    showCollapseHandle = false,
                    onToggleExpand = {},
                    onDragPanelDeltaPx = {},
                    onSelectMode = {},
                    onSendMessage = {},
                    onUserTyping = {},
                    onScreenShareClick = {},
                    onStopScreenShare = {},
                    onAskAboutScreen = {},
                    onSaveMemorySuggestion = {},
                    onDismissMemorySuggestion = {},
                    onLaunchGame = {},
                    onAnswerTrivia = {},
                    onNextTrivia = {},
                    onRestartGame = {},
                    onSubmitWordChain = {},
                    onHintWordChain = {},
                    onAskTwentyQuestions = {},
                    onCloseGame = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Exactly 1 model label (non-error Yuna message only; not user or error bubble)
        assertEquals(1, composeRule.onAllNodesWithTag("chat_message_model_label", useUnmergedTree = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Answered by OpenAI · gpt-4o-mini", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun onlineSendConfirmDialog_displaysOfflineOriginWarningWhenFlagged() {
        composeRule.setContent {
            YunaTheme(darkTheme = true) {
                OnlineSendConfirmDialog(
                    prompt = PendingOnlineSendPrompt(
                        targetProvider = AiProvider.GEMINI,
                        targetModel = "gemini-3.5-flash-lite",
                        reasonLabel = "chat that started offline",
                        pendingUserMessage = "Continue offline thread",
                        canAnswerOnDevice = true,
                        startedOfflineWarning = true
                    ),
                    onSendOnline = {},
                    onKeepOnDevice = {},
                    onCancel = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("online_send_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("started offline", substring = true).assertIsDisplayed()
    }
}
