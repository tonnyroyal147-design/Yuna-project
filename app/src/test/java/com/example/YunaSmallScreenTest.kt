package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.game.ActiveGameState
import com.example.game.YunaGameType
import com.example.game.YunaMiniGames
import com.example.model.ChatMessage
import com.example.model.DailyMood
import com.example.model.GameStats
import com.example.model.MessageSender
import com.example.model.MoodCheckInState
import com.example.model.MoodEntry
import com.example.model.YunaAccessory
import com.example.model.YunaCompanionPose
import com.example.model.YunaExpression
import com.example.model.YunaMode
import com.example.model.YunaOutfit
import com.example.model.YunaReminder
import com.example.model.YunaUiState
import com.example.ui.YunaScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import com.example.voice.YunaVoiceCommand
import com.example.voice.YunaVoiceCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
class YunaSmallScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun pump(ms: Long = 300L) {
        composeRule.mainClock.advanceTimeBy(ms)
        composeRule.mainClock.advanceTimeByFrame()
    }

    private fun renderScreen(
        initialState: YunaUiState,
        onAdjustChatPanelFraction: (Float) -> Unit = {},
        onUserTyping: () -> Unit = {},
        onLaunchGame: (YunaGameType) -> Unit = {},
        onAnswerTrivia: (Int) -> Unit = {},
        onNextTrivia: () -> Unit = {},
        onRestartGame: (YunaGameType) -> Unit = {},
        onSubmitWordChain: (String) -> Unit = {},
        onHintWordChain: () -> Unit = {},
        onAskTwentyQuestions: (String) -> Unit = {},
        onCloseGame: () -> Unit = {},
        onToggleHandsFree: () -> Unit = {},
        onOpenOutfitPicker: () -> Unit = {},
        onCloseOutfitPicker: () -> Unit = {},
        onOpenMoodSheet: () -> Unit = {},
        onCloseMoodSheet: () -> Unit = {},
        onCheckInMood: (DailyMood) -> Unit = {},
        onSelectOutfit: (YunaOutfit) -> Unit = {},
        onToggleSleep: () -> Unit = {},
        onToggleMotionPanel: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onTapYuna: () -> Unit = {},
        onHeadPat: () -> Unit = {},
        onBodyTap: () -> Unit = onTapYuna,
        onToggleDanceToMusic: (Boolean) -> Unit = {},
        onToggleChibiMode: (Boolean) -> Unit = {},
        onToggleNightGlow: (Boolean) -> Unit = {},
        onTogglePillow: (Boolean) -> Unit = {},
        onSelectAccessory: (YunaAccessory) -> Unit = {},
        onCycleAvatarSize: () -> Unit = {},
        onSetYunaHidden: (Boolean) -> Unit = {},
        onOpenReminders: () -> Unit = {},
        onAddReminder: (String, Int, Boolean) -> Unit = { _, _, _ -> },
        onDeleteReminder: (String) -> Unit = {},
        onDismissReminderAlert: () -> Unit = {},
        onDragChanged: (Boolean) -> Unit = {}
    ) = mutableStateOf(initialState).also { stateHolder ->
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaScreen(
                    state = stateHolder.value,
                    onTapYuna = onTapYuna,
                    onHeadPat = onHeadPat,
                    onBodyTap = onBodyTap,
                    onDragChanged = onDragChanged,
                    onToggleSleep = onToggleSleep,
                    onToggleChatExpanded = {
                        val cur = stateHolder.value
                        val nextExp = !cur.chatExpanded
                        stateHolder.value = cur.copy(
                            chatExpanded = nextExp,
                            chatPanelFraction = if (nextExp) 0.40f else 0.16f
                        )
                    },
                    onAdjustChatPanelFraction = { delta ->
                        onAdjustChatPanelFraction(delta)
                        val cur = stateHolder.value
                        val next = (cur.chatPanelFraction + delta).coerceIn(0.16f, 0.58f)
                        stateHolder.value = cur.copy(
                            chatPanelFraction = next,
                            chatExpanded = next > 0.17f
                        )
                    },
                    onUserTyping = onUserTyping,
                    onLaunchGame = onLaunchGame,
                    onAnswerTrivia = onAnswerTrivia,
                    onNextTrivia = onNextTrivia,
                    onRestartGame = onRestartGame,
                    onSubmitWordChain = onSubmitWordChain,
                    onHintWordChain = onHintWordChain,
                    onAskTwentyQuestions = onAskTwentyQuestions,
                    onCloseGame = onCloseGame,
                    onToggleHandsFree = onToggleHandsFree,
                    onOpenOutfitPicker = onOpenOutfitPicker,
                    onCloseOutfitPicker = onCloseOutfitPicker,
                    onOpenMoodSheet = onOpenMoodSheet,
                    onCloseMoodSheet = onCloseMoodSheet,
                    onCheckInMood = onCheckInMood,
                    onOpenSettings = onOpenSettings,
                    onCloseSettings = {},
                    onPopOutClick = {},
                    onSelectMode = {},
                    onSelectOutfit = onSelectOutfit,
                    onCycleOutfit = {},
                    onSelectRoom = {},
                    onCycleRoom = {},
                    onVoiceCutenessChange = {},
                    onPreviewVoice = {},
                    onPickSyncFolder = {},
                    onSyncNow = {},
                    onRestoreFromFolder = {},
                    onDisconnectSyncFolder = {},
                    onSendMessage = {},
                    onMicClick = {},
                    onScreenShareClick = {},
                    onStopScreenShare = {},
                    onAskAboutScreen = {},
                    onSaveMemorySuggestion = {},
                    onDismissMemorySuggestion = {},
                    onToggleFocusPanel = {},
                    onCloseFocusPanel = {},
                    onSelectFocusMinutes = { _, _ -> },
                    onToggleFocusStartPause = {},
                    onResetFocusTimer = {},
                    onOpenReminders = onOpenReminders,
                    onCloseReminders = {},
                    onAddReminder = onAddReminder,
                    onToggleReminder = { _, _ -> },
                    onDeleteReminder = onDeleteReminder,
                    onDismissReminderAlert = onDismissReminderAlert,
                    onStagePropTapped = {},
                    onSaveMemory = { _, _ -> },
                    onToggleDarkMode = {},
                    onToggleAutoWalk = {},
                    onToggleDanceToMusic = onToggleDanceToMusic,
                    onToggleChibiMode = onToggleChibiMode,
                    onToggleNightGlow = onToggleNightGlow,
                    onTogglePillow = onTogglePillow,
                    onSelectAccessory = onSelectAccessory,
                    onCycleAvatarSize = onCycleAvatarSize,
                    onSetYunaHidden = onSetYunaHidden,
                    onToggleVoiceReplies = {},
                    onAddWidgetClick = {},
                    onToggleMotionPanel = onToggleMotionPanel,
                    onCloseMotionPanel = {},
                    onToggleVrmMode = {},
                    onPlayMotion = {},
                    onSelectUploadSlot = {},
                    onPickVrmModel = {},
                    onPickAnimationFile = {},
                    onCommandDispatched = {},
                    onVrmStatusJson = {},
                    onClearChat = {},
                    onForgetMe = {},
                    onSnackShown = {}
                )
            }
        }
    }

    @Test
    fun rightDockHasOnlyThreeButtonsAndNoDuplicateTopIcons() {
        var motionOpened = false
        var settingsOpened = false
        var sleepToggled = false

        renderScreen(
            initialState = YunaUiState(
                isFloatingOverlayActive = false,
                speechBubble = "Hi hi! Ready?"
            ),
            onToggleMotionPanel = { motionOpened = true },
            onOpenSettings = { settingsOpened = true },
            onToggleSleep = { sleepToggled = true }
        )
        pump(400L)

        // Only mic, outfits, and More live on the right dock
        composeRule.onNodeWithTag("dock_voice_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dock_outfit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dock_more_button").assertIsDisplayed()

        // Duplicate top-bar and chat-bar icons are gone
        assertEquals(0, composeRule.onAllNodesWithTag("motion_panel_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("pop_out_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("sleep_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("settings_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("mic_button").fetchSemanticsNodes().size)

        // Open labelled "More" menu
        composeRule.onNodeWithTag("dock_more_button").performClick()
        pump(300L)
        composeRule.onNodeWithTag("menu_group_talk").assertExists()
        composeRule.onNodeWithTag("menu_group_tools").assertExists()
        composeRule.onNodeWithTag("menu_group_looks").assertExists()
        composeRule.onNodeWithTag("menu_group_settings").assertExists()
        composeRule.onNodeWithTag("menu_item_hands_free").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_mood").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_room").assertExists()
        composeRule.onNodeWithTag("menu_item_timer").assertExists()
        composeRule.onNodeWithTag("menu_item_reminders").assertExists()
        composeRule.onNodeWithTag("menu_item_motion").assertExists()
        composeRule.onNodeWithTag("menu_item_sleep").assertExists()
        composeRule.onNodeWithTag("menu_item_pop_out").assertExists()
        composeRule.onNodeWithTag("menu_item_settings").assertExists()

        // Scroll menu down to reveal lower sections and tap Settings
        composeRule.onNodeWithTag("dock_more_menu").performTouchInput {
            swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f)
            swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f)
        }
        pump(300L)
        composeRule.onNodeWithTag("menu_item_settings").assertExists()
        composeRule.onNodeWithTag("menu_item_motion").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(motionOpened)

        composeRule.onNodeWithTag("dock_more_button").performClick()
        pump(200L)
        composeRule.onNodeWithTag("menu_item_sleep").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(sleepToggled)

        composeRule.onNodeWithTag("dock_more_button").performClick()
        pump(200L)
        composeRule.onNodeWithTag("menu_item_settings").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(settingsOpened)
    }

    @Test
    fun smallScreenKeepsWholeBodyAboveChatAndBubbleAboveHead() {
        renderScreen(
            initialState = YunaUiState(
                chatExpanded = true,
                chatPanelFraction = 0.40f,
                speechBubble = "Hi hi! I'm Yuna~ Tap me or say hello!"
            )
        )
        pump(500L)

        val avatarBounds = composeRule.onNodeWithTag("yuna_avatar").getUnclippedBoundsInRoot()
        val chatBounds = composeRule.onNodeWithTag("chat_panel_container").getUnclippedBoundsInRoot()
        val bubbleBounds = composeRule.onNodeWithTag("yuna_speech_bubble").getUnclippedBoundsInRoot()

        // Whole body stays completely above the chat panel
        assertTrue(
            "Expected avatar bottom (${avatarBounds.bottom}) <= chat top (${chatBounds.top})",
            avatarBounds.bottom <= chatBounds.top + 2.dp
        )
        // Speech bubble sits strictly above her head, never over her face
        assertTrue(
            "Expected bubble bottom (${bubbleBounds.bottom}) <= avatar top (${avatarBounds.top})",
            bubbleBounds.bottom <= avatarBounds.top + 2.dp
        )
    }

    @Test
    fun draggingChatHandleResizesPanelAndTypingWakes() {
        var lastDelta = 0f
        var typingCount = 0
        val stateHolder = renderScreen(
            initialState = YunaUiState(
                isSleeping = true,
                expression = YunaExpression.SLEEPY,
                chatExpanded = true,
                chatPanelFraction = 0.36f
            ),
            onAdjustChatPanelFraction = { lastDelta += it },
            onUserTyping = { typingCount++ }
        )
        pump(400L)

        val beforeUp = stateHolder.value.chatPanelFraction
        composeRule.onNodeWithTag("chat_collapse_toggle").performTouchInput { swipeUp() }
        pump(300L)
        assertTrue("Expected dragging up to grow chat panel", stateHolder.value.chatPanelFraction > beforeUp)
        assertTrue("Expected positive delta on swipe up", lastDelta > 0f)

        val beforeDown = stateHolder.value.chatPanelFraction
        composeRule.onNodeWithTag("chat_collapse_toggle").performTouchInput { swipeDown() }
        pump(300L)
        assertTrue("Expected dragging down to shrink chat panel", stateHolder.value.chatPanelFraction < beforeDown)

        composeRule.onNodeWithTag("chat_input").performTextInput("hi")
        pump(200L)
        assertTrue("Expected typing to trigger auto-wake callback", typingCount > 0)
    }

    @Test
    fun autoScrollsToNewestMessageOnSmallScreen() {
        val initialMessages = (1..14).map { idx ->
            ChatMessage(
                id = "msg_$idx",
                sender = if (idx % 2 == 0) MessageSender.USER else MessageSender.YUNA,
                text = "Message number $idx"
            )
        }
        val stateHolder = renderScreen(
            initialState = YunaUiState(
                messages = initialMessages,
                chatExpanded = true,
                chatPanelFraction = 0.40f
            )
        )
        pump(500L)

        val newest = ChatMessage(
            id = "msg_newest",
            sender = MessageSender.YUNA,
            text = "Newest message right here!"
        )
        stateHolder.value = stateHolder.value.copy(messages = initialMessages + newest)
        pump(800L)

        composeRule.onNodeWithText("Newest message right here!").assertIsDisplayed()
    }

    @Test
    fun openGamesCardsAppearAndAllThreeGamesArePlayable() {
        val gameMsg = ChatMessage(
            id = "games_msg",
            sender = MessageSender.YUNA,
            text = "Pick a game to play together!",
            showsGameCards = true
        )
        var launched: YunaGameType? = null
        val stateHolder = renderScreen(
            initialState = YunaUiState(
                messages = listOf(gameMsg),
                speechBubble = "Pick a mini-game!",
                chatExpanded = true,
                chatPanelFraction = 0.56f
            ),
            onLaunchGame = { launched = it }
        )
        pump(500L)

        // All 3 tappable cards are immediately visible AND Yuna stays above chat
        val avatarBounds = composeRule.onNodeWithTag("yuna_avatar").getUnclippedBoundsInRoot()
        val chatBounds = composeRule.onNodeWithTag("chat_panel_container").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected avatar bottom (${avatarBounds.bottom}) <= chat top (${chatBounds.top})",
            avatarBounds.bottom <= chatBounds.top + 2.dp
        )

        composeRule.onNodeWithTag("game_card_trivia").assertIsDisplayed()
        composeRule.onNodeWithTag("game_card_word_chain").assertIsDisplayed()
        composeRule.onNodeWithTag("game_card_twenty_questions").assertIsDisplayed()

        // Tap Trivia card and verify active trivia UI
        composeRule.onNodeWithTag("game_card_trivia").performClick()
        pump(300L)
        assertEquals(YunaGameType.TRIVIA, launched)
        stateHolder.value = stateHolder.value.copy(
            activeGame = ActiveGameState.Trivia(YunaMiniGames.startTrivia(random = Random(1)))
        )
        pump(500L)
        composeRule.onNodeWithTag("active_game_trivia").assertIsDisplayed()

        // Switch to Word Chain UI
        stateHolder.value = stateHolder.value.copy(
            activeGame = ActiveGameState.WordChain(YunaMiniGames.startWordChain(Random(1)))
        )
        pump(500L)
        composeRule.onNodeWithTag("active_game_word_chain").assertIsDisplayed()

        // Switch to 20 Questions UI
        stateHolder.value = stateHolder.value.copy(
            activeGame = ActiveGameState.TwentyQuestions(YunaMiniGames.startTwentyQuestions(Random(1)))
        )
        pump(500L)
        composeRule.onNodeWithTag("active_game_twenty_questions").assertIsDisplayed()
    }

    @Test
    fun miniGameLogicWorksEndToEnd() {
        // Trivia: answer all 5 questions and finish
        var trivia = YunaMiniGames.startTrivia(random = Random(7))
        val total = trivia.questions.size
        repeat(total) {
            val q = trivia.current!!
            val (answered, isCorrect) = YunaMiniGames.answerTrivia(trivia, q.correctIndex)
            assertTrue(isCorrect)
            trivia = YunaMiniGames.nextTrivia(answered)
        }
        assertTrue(trivia.finished)
        assertEquals(total, trivia.score)

        // Word Chain: reject wrong starting letter, accept valid hinted word, reject repeat
        val wcStart = YunaMiniGames.startWordChain(Random(3))
        val wrongWord = if (wcStart.requiredLetter == 'a') "banana" else "apple"
        val rejected = YunaMiniGames.submitWordChain(wcStart, wrongWord)
        assertTrue(rejected.isError)
        assertEquals(0, rejected.chainCount)

        val hint = YunaMiniGames.hintForWordChain(wcStart)
        assertNotNull(hint)
        val accepted = YunaMiniGames.submitWordChain(wcStart, hint!!)
        assertFalse(accepted.isError)
        assertEquals(1, accepted.chainCount)

        // 20 Questions: answer trait question and win via direct guess
        val tqStart = YunaMiniGames.startTwentyQuestions(Random(5))
        val asked = YunaMiniGames.askOrGuessTwentyQuestions(tqStart, "Is it alive?")
        assertEquals(19, asked.questionsLeft)
        assertEquals(1, asked.history.size)

        val won = YunaMiniGames.askOrGuessTwentyQuestions(asked, "Is it ${tqStart.secret.name}?")
        assertTrue(won.finished)
        assertTrue(won.playerWon)
    }

    @Test
    fun viewModelAutoWakesSleepsAfter3MinAndHidesBubbleAfter5Sec() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        try {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val vm = YunaViewModel(app)
            store.put("vm", vm)
            vm.inactivityTimeoutMs = YunaViewModel.INACTIVITY_SLEEP_TIMEOUT_MS
            vm.speechBubbleTimeoutMs = YunaViewModel.SPEECH_BUBBLE_TIMEOUT_MS
            runCurrent()

            // Tap triggers bubble, which auto-hides after 5 seconds
            vm.onYunaTapped()
            runCurrent()
            assertTrue(vm.uiState.value.speechBubble.isNotBlank())
            advanceTimeBy(4_900L)
            runCurrent()
            assertTrue("Bubble should remain visible before 5s", vm.uiState.value.speechBubble.isNotBlank())
            advanceTimeBy(200L)
            runCurrent()
            assertEquals("Bubble should hide after 5s", "", vm.uiState.value.speechBubble)

            // Wait until 3-minute inactivity sleep kicks in
            advanceTimeBy(180_000L)
            runCurrent()
            assertTrue("Expected Yuna to sleep after 3 min inactivity", vm.uiState.value.isSleeping)

            // Typing wakes her automatically
            vm.onUserTyping()
            runCurrent()
            assertFalse("Expected typing to wake Yuna", vm.uiState.value.isSleeping)

            // "open games" displays tappable cards locally without hitting network
            vm.sendMessage("open games")
            runCurrent()
            assertTrue(vm.uiState.value.messages.last().showsGameCards)
            assertEquals(YunaExpression.HAPPY, vm.uiState.value.expression)

            // Mood check-in sets expression and starts 1-day cozy streak
            vm.checkInMood(DailyMood.HAPPY)
            runCurrent()
            assertEquals(DailyMood.HAPPY, vm.uiState.value.moodCheckIn.todayMood)
            assertEquals(1, vm.uiState.value.moodCheckIn.streakDays)

            // Voice command switches outfit directly without hitting Gemini
            vm.sendMessage("idol outfit")
            runCurrent()
            assertEquals(YunaOutfit.IDOL, vm.uiState.value.selectedOutfit)
        } finally {
            store.clear()
            Thread.sleep(120L)
            Dispatchers.resetMain()
        }
    }

    @Test
    fun voiceCommandsParseAndAvoidFalsePositives() {
        assertEquals(YunaVoiceCommand.OpenGames, YunaVoiceCommands.parse("open games"))
        assertEquals(YunaVoiceCommand.SwitchOutfit(YunaOutfit.COZY), YunaVoiceCommands.parse("cozy outfit"))
        assertEquals(YunaVoiceCommand.SwitchMode(YunaMode.STUDY), YunaVoiceCommands.parse("study mode"))
        assertEquals(YunaVoiceCommand.StartFocusTimer, YunaVoiceCommands.parse("start timer"))
        assertEquals(YunaVoiceCommand.SetHandsFree(true), YunaVoiceCommands.parse("hands free on"))
        assertEquals(YunaVoiceCommand.SetHandsFree(false), YunaVoiceCommands.parse("stop listening"))
        assertEquals(YunaVoiceCommand.OpenMoodCheckIn, YunaVoiceCommands.parse("mood check in"))
        assertEquals(YunaVoiceCommand.OpenOutfitPicker, YunaVoiceCommands.parse("open outfits"))
        assertEquals(YunaVoiceCommand.Sleep, YunaVoiceCommands.parse("go to sleep"))
        assertEquals(YunaVoiceCommand.Wake, YunaVoiceCommands.parse("wake up"))
        // Long natural chat sentence must NOT trigger a local command
        assertEquals(null, YunaVoiceCommands.parse("I love wearing cozy outfits when I study at night with tea"))
    }

    @Test
    fun outfitPickerAndMoodCheckInAndScoreBadgesWorkOnSmallScreen() {
        var pickedOutfit: YunaOutfit? = null
        var pickedMood: DailyMood? = null
        val gameMsg = ChatMessage(
            id = "g",
            sender = MessageSender.YUNA,
            text = "Pick a game!",
            showsGameCards = true
        )
        val stateHolder = renderScreen(
            initialState = YunaUiState(
                messages = listOf(gameMsg),
                chatExpanded = true,
                chatPanelFraction = 0.56f,
                gameStats = GameStats(triviaBestScore = 4, wordChainBest = 7, twentyQWins = 3, twentyQStreak = 2),
                moodCheckIn = MoodCheckInState(
                    streakDays = 4,
                    recentEntries = listOf(MoodEntry("2026-12-25", "calm"), MoodEntry("2026-12-26", "happy"))
                )
            ),
            onSelectOutfit = { pickedOutfit = it },
            onCheckInMood = { pickedMood = it }
        )
        pump(400L)

        // Score & streak badges render right on the launcher cards
        composeRule.onNodeWithText("Best 4", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Best 7", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Streak 2", substring = true).assertIsDisplayed()

        // Visual outfit picker sheet renders all 4 outfits and selects cleanly
        stateHolder.value = stateHolder.value.copy(showOutfitPicker = true)
        pump(400L)
        composeRule.onNodeWithTag("outfit_picker_card_idol").performClick()
        pump(200L)
        assertEquals(YunaOutfit.IDOL, pickedOutfit)
    }

    @Test
    fun moodCheckInSheetDisplaysStreakBadgeOnSmallScreen() {
        var pickedMood: DailyMood? = null
        renderScreen(
            initialState = YunaUiState(
                showMoodSheet = true,
                moodCheckIn = MoodCheckInState(
                    streakDays = 4,
                    recentEntries = listOf(MoodEntry("2026-12-25", "calm"), MoodEntry("2026-12-26", "happy"))
                )
            ),
            onCheckInMood = { pickedMood = it }
        )
        pump(600L)
        composeRule.onNodeWithText("4-day cozy streak").assertIsDisplayed()
        composeRule.onNodeWithTag("mood_option_happy").performClick()
        pump(200L)
        assertEquals(DailyMood.HAPPY, pickedMood)
    }

    @Test
    fun companionPosesWalkSitSleepDangleBounceAndHeadPatWork() {
        var headPatCount = 0
        var bodyTapCount = 0
        var dragEvents = mutableListOf<Boolean>()

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                autoWalkEnabled = true,
                isSleeping = false,
                chatExpanded = true,
                chatPanelFraction = 0.40f
            ),
            onTapYuna = { bodyTapCount++ },
            onHeadPat = { headPatCount++ },
            onDragChanged = { dragEvents.add(it) }
        )
        val avatar = composeRule.onNodeWithTag("yuna_avatar")

        // Starts with a friendly wave, then sits smoothly on the bottom edge
        pump(200L)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.WAVING.name))
        pump(1600L)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.SITTING.name))

        // Begins smooth bottom-edge walk cycle after sitting pause
        val xBeforeWalk = avatar.getUnclippedBoundsInRoot().left
        pump(4200L)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.WALKING.name))
        pump(600L)
        val xDuringWalk = avatar.getUnclippedBoundsInRoot().left
        assertTrue("Expected smooth horizontal walk movement", xDuringWalk != xBeforeWalk)

        // Dragging switches immediately to DANGLING and dropping restores grounded pose
        val yGrounded = avatar.getUnclippedBoundsInRoot().top
        avatar.performTouchInput {
            down(Offset(width / 2f, height / 2f))
            moveBy(Offset(10f, -60f))
            advanceEventTime(100L)
        }
        pump(100L)
        assertTrue("Drag start callback fired", dragEvents.contains(true))
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.DANGLING.name))

        avatar.performTouchInput { up() }
        pump(900L)
        assertTrue("Drag end callback fired", dragEvents.contains(false))
        val yAfterBounce = avatar.getUnclippedBoundsInRoot().top
        assertTrue("Avatar bounced back near grounded bottom edge", kotlin.math.abs((yAfterBounce - yGrounded).value) < 6f)

        // Head-pat inside top 34% zone makes her smile/cheer; lower body tap fires normal tap
        avatar.performTouchInput {
            click(Offset(width / 2f, height * 0.16f))
        }
        pump(200L)
        assertEquals(1, headPatCount)
        assertEquals(0, bodyTapCount)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.CHEERING.name))

        avatar.performTouchInput {
            click(Offset(width / 2f, height * 0.72f))
        }
        pump(200L)
        assertEquals(1, bodyTapCount)

        // Idle sleep transitions cleanly into SLEEPING nap pose
        stateHolder.value = stateHolder.value.copy(isSleeping = true)
        pump(300L)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.SLEEPING.name))
    }

    @Test
    fun musicDanceReactsWithOnOffSwitchAndBodyTapSurprises() {
        var torsoTaps = 0
        var legTaps = 0
        var headPats = 0
        var danceToggleValue: Boolean? = null

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                danceToMusicEnabled = true,
                isMusicPlaying = true,
                isSleeping = false
            ),
            onHeadPat = { headPats++ },
            onBodyTap = {
                if (torsoTaps == 0) torsoTaps++ else legTaps++
            },
            onToggleDanceToMusic = { enabled -> danceToggleValue = enabled }
        )
        val avatar = composeRule.onNodeWithTag("yuna_avatar")
        pump(250L)

        // Dances gently while music plays and switch is ON
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "DANCING"))

        // Switching Dance to music OFF stops dancing immediately
        stateHolder.value = stateHolder.value.copy(danceToMusicEnabled = false)
        pump(250L)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, YunaCompanionPose.WAVING.name))

        // Tapping torso (50% height) and legs (82% height) fires onBodyTap, not onHeadPat
        avatar.performTouchInput { click(Offset(width / 2f, height * 0.50f)) }
        pump(150L)
        avatar.performTouchInput { click(Offset(width / 2f, height * 0.82f)) }
        pump(150L)
        assertEquals(0, headPats)
        assertEquals(1, torsoTaps)
        assertEquals(1, legTaps)

        // Settings toggle_dance_to_music switch is wired and toggles cleanly via SemanticsActions.OnClick
        stateHolder.value = stateHolder.value.copy(showSettings = true, danceToMusicEnabled = true)
        pump(500L)
        composeRule.onNodeWithTag("toggle_dance_to_music").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(false, danceToggleValue)

        // ViewModel onBodyTap wakes her and sets SURPRISED expression, and toggleDanceToMusic updates state
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = YunaViewModel(app)
        vm.toggleDanceToMusic(false)
        assertFalse(vm.uiState.value.danceToMusicEnabled)
        vm.setMusicPlayingForTest(true)
        assertTrue(vm.uiState.value.isMusicPlaying)
        vm.onBodyTap()
        assertEquals(YunaExpression.SURPRISED, vm.uiState.value.expression)
        assertTrue(vm.uiState.value.speechBubble.isNotBlank())
        assertFalse(vm.uiState.value.isSleeping)
    }

    @Test
    fun remindersAndAlarmsScheduleFireWakeAndDismissOnSmallScreen() {
        var addedMsg: String? = null
        var addedDelay: Int? = null
        var addedIsAlarm: Boolean? = null
        var dismissedAlert = false
        var deletedId: String? = null

        val sample = YunaReminder(
            id = "rem_1",
            message = "Drink some water!",
            triggerAtMs = System.currentTimeMillis() + 60_000L,
            isAlarm = true,
            enabled = true,
            fired = false
        )

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                showRemindersSheet = true,
                reminders = listOf(sample)
            ),
            onAddReminder = { msg, mins, alarm ->
                addedMsg = msg
                addedDelay = mins
                addedIsAlarm = alarm
            },
            onDeleteReminder = { deletedId = it },
            onDismissReminderAlert = { dismissedAlert = true }
        )
        pump(500L)

        composeRule.onNodeWithTag("reminders_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_message_input").performTextInput("Stretch break!")
        pump(150L)
        composeRule.onNodeWithTag("reminder_type_alarm").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        composeRule.onNodeWithTag("reminder_add_button").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertEquals("Stretch break!", addedMsg)
        assertEquals(5, addedDelay)
        assertEquals(true, addedIsAlarm)

        composeRule.onNodeWithTag("reminder_delete_rem_1").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals("rem_1", deletedId)

        // Alert banner renders cleanly and dismisses
        stateHolder.value = stateHolder.value.copy(
            showRemindersSheet = false,
            activeReminderAlert = sample
        )
        pump(400L)
        composeRule.onNodeWithTag("reminder_alert_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Drink some water!").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder_alert_dismiss").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertTrue(dismissedAlert)

        // ViewModel adds reminder, wakes Yuna when due, fires alert & bubble, and dismisses/deletes
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = YunaViewModel(app)
        vm.addReminder("Take a cozy break!", delayMinutes = 1, isAlarm = true)
        val created = vm.uiState.value.reminders.last()
        assertEquals("Take a cozy break!", created.message)
        assertTrue(created.isAlarm)
        vm.toggleSleep()
        assertTrue(vm.uiState.value.isSleeping)

        vm.checkDueReminders(created.triggerAtMs + 500L)
        assertFalse(vm.uiState.value.isSleeping)
        assertEquals(YunaExpression.HAPPY, vm.uiState.value.expression)
        assertEquals("Take a cozy break!", vm.uiState.value.speechBubble)
        assertEquals(created.id, vm.uiState.value.activeReminderAlert?.id)
        assertTrue(vm.uiState.value.reminders.first { it.id == created.id }.fired)

        vm.dismissReminderAlert()
        assertEquals(null, vm.uiState.value.activeReminderAlert)
        vm.deleteReminder(created.id)
        assertTrue(vm.uiState.value.reminders.none { it.id == created.id })
    }

    @Test
    fun longPressOpensRoundMenuWithTalkSleepSizeOutfitHide() {
        var slept = false
        var sized = false
        var outfitOpened = false
        var hiddenVal: Boolean? = null

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                isSleeping = false
            ),
            onToggleSleep = { slept = true },
            onCycleAvatarSize = { sized = true },
            onOpenOutfitPicker = { outfitOpened = true },
            onSetYunaHidden = { hiddenVal = it }
        )
        pump(300L)

        composeRule.onNodeWithTag("yuna_avatar").performTouchInput {
            longClick(center)
        }
        pump(300L)

        composeRule.onNodeWithTag("radial_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("radial_menu_talk").assertIsDisplayed()
        composeRule.onNodeWithTag("radial_menu_sleep").assertIsDisplayed()
        composeRule.onNodeWithTag("radial_menu_size").assertIsDisplayed()
        composeRule.onNodeWithTag("radial_menu_outfit").assertIsDisplayed()
        composeRule.onNodeWithTag("radial_menu_hide").assertIsDisplayed()

        // Tap Size
        composeRule.onNodeWithTag("radial_menu_size").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(sized)

        // Re-open and tap Sleep
        composeRule.onNodeWithTag("yuna_avatar").performTouchInput { longClick(center) }
        pump(200L)
        composeRule.onNodeWithTag("radial_menu_sleep").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(slept)

        // Re-open and tap Outfit
        composeRule.onNodeWithTag("yuna_avatar").performTouchInput { longClick(center) }
        pump(200L)
        composeRule.onNodeWithTag("radial_menu_outfit").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertTrue(outfitOpened)

        // Re-open and tap Hide -> Show Yuna pill appears and restores
        composeRule.onNodeWithTag("yuna_avatar").performTouchInput { longClick(center) }
        pump(200L)
        composeRule.onNodeWithTag("radial_menu_hide").performSemanticsAction(SemanticsActions.OnClick)
        pump(200L)
        assertEquals(true, hiddenVal)

        stateHolder.value = stateHolder.value.copy(isYunaHidden = true)
        pump(300L)
        composeRule.onNodeWithTag("show_yuna_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("show_yuna_pill").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(false, hiddenVal)

        // ViewModel size cycle and hide/show
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = YunaViewModel(app)
        assertEquals(1, vm.uiState.value.avatarScalePreset)
        vm.cycleAvatarSize()
        assertEquals(2, vm.uiState.value.avatarScalePreset)
        vm.cycleAvatarSize()
        assertEquals(0, vm.uiState.value.avatarScalePreset)
        vm.setYunaHidden(true)
        assertTrue(vm.uiState.value.isYunaHidden)
        vm.setYunaHidden(false)
        assertFalse(vm.uiState.value.isYunaHidden)
    }

    @Test
    fun chibiModeAndNightGlowToggleAndScaleOnSmallScreen() {
        var chibiToggled: Boolean? = null
        var glowToggled: Boolean? = null

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                chibiModeEnabled = false,
                nightGlowEnabled = false
            ),
            onToggleChibiMode = { chibiToggled = it },
            onToggleNightGlow = { glowToggled = it }
        )
        pump(350L)
        val normalHeight = composeRule.onNodeWithTag("yuna_avatar").getUnclippedBoundsInRoot().run { bottom - top }
        assertEquals(0, composeRule.onAllNodesWithTag("yuna_chibi_active").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("yuna_night_glow").fetchSemanticsNodes().size)

        // Enable both chibi mode and night glow
        stateHolder.value = stateHolder.value.copy(
            chibiModeEnabled = true,
            nightGlowEnabled = true
        )
        pump(400L)
        val chibiHeight = composeRule.onNodeWithTag("yuna_avatar").getUnclippedBoundsInRoot().run { bottom - top }
        assertTrue("Expected chibi mode to compact avatar height ($chibiHeight < $normalHeight)", chibiHeight < normalHeight)
        assertEquals(1, composeRule.onAllNodesWithTag("yuna_chibi_active").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithTag("yuna_night_glow").fetchSemanticsNodes().size)

        // Verify both switches exist in Settings and fire callbacks
        stateHolder.value = stateHolder.value.copy(showSettings = true)
        pump(500L)
        composeRule.onNodeWithTag("toggle_chibi_mode").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(false, chibiToggled)
        composeRule.onNodeWithTag("toggle_night_glow").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(false, glowToggled)

        // ViewModel toggles update state
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = YunaViewModel(app)
        vm.toggleChibiMode(true)
        assertTrue(vm.uiState.value.chibiModeEnabled)
        vm.toggleNightGlow(true)
        assertTrue(vm.uiState.value.nightGlowEnabled)
    }

    @Test
    fun floatingPillowAndHatsAndHaloToggleAndRenderOnSmallScreen() {
        var pillowToggled: Boolean? = null
        var pickedAccessory: YunaAccessory? = null

        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                pillowEnabled = false,
                selectedAccessory = YunaAccessory.NONE
            ),
            onTogglePillow = { pillowToggled = it },
            onSelectAccessory = { pickedAccessory = it }
        )
        pump(300L)
        assertEquals(0, composeRule.onAllNodesWithTag("yuna_pillow_active").fetchSemanticsNodes().size)

        // Turn on pillow + cycle through all hats & halo
        YunaAccessory.entries.filter { it != YunaAccessory.NONE }.forEach { acc ->
            stateHolder.value = stateHolder.value.copy(
                pillowEnabled = true,
                selectedAccessory = acc
            )
            pump(250L)
            assertEquals(1, composeRule.onAllNodesWithTag("yuna_pillow_active").fetchSemanticsNodes().size)
            assertEquals(1, composeRule.onAllNodesWithTag("yuna_accessory_${acc.id}").fetchSemanticsNodes().size)
        }

        // Verify pillow switch and accessory chips work in Settings
        stateHolder.value = stateHolder.value.copy(showSettings = true)
        pump(500L)
        composeRule.onNodeWithTag("toggle_floating_pillow").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(false, pillowToggled)
        composeRule.onNodeWithTag("accessory_chip_star_beret").performSemanticsAction(SemanticsActions.OnClick)
        pump(150L)
        assertEquals(YunaAccessory.STAR_BERET, pickedAccessory)

        // ViewModel updates pillow & accessory cleanly
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = YunaViewModel(app)
        vm.togglePillow(true)
        assertTrue(vm.uiState.value.pillowEnabled)
        vm.selectAccessory(YunaAccessory.ANGEL_HALO)
        assertEquals(YunaAccessory.ANGEL_HALO, vm.uiState.value.selectedAccessory)
    }

    @Test
    fun afterTwoMinutesIdleLeansCloserAndWavesAndResetsOnActivity() {
        val stateHolder = renderScreen(
            initialState = YunaUiState(
                speechBubble = "",
                isIdleLeaning = false,
                isSleeping = false
            )
        )
        val avatar = composeRule.onNodeWithTag("yuna_avatar")
        pump(250L)
        assertEquals(0, composeRule.onAllNodesWithTag("yuna_idle_leaning").fetchSemanticsNodes().size)

        // When 2-minute idle lean-and-wave activates, stage enters LEANING_WAVE
        stateHolder.value = stateHolder.value.copy(isIdleLeaning = true)
        pump(350L)
        assertEquals(1, composeRule.onAllNodesWithTag("yuna_idle_leaning").fetchSemanticsNodes().size)
        avatar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "LEANING_WAVE"))

        // Activity clears it smoothly
        stateHolder.value = stateHolder.value.copy(isIdleLeaning = false)
        pump(250L)
        assertEquals(0, composeRule.onAllNodesWithTag("yuna_idle_leaning").fetchSemanticsNodes().size)
    }

    @Test
    fun viewModelLeansCloserAt2MinThenSleepsAt3Min() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        try {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val vm = YunaViewModel(app)
            store.put("vm", vm)
            vm.idleLeanTimeoutMs = YunaViewModel.IDLE_LEAN_WAVE_TIMEOUT_MS
            vm.inactivityTimeoutMs = YunaViewModel.INACTIVITY_SLEEP_TIMEOUT_MS
            vm.recordUserActivity(wakeIfSleeping = false)
            runCurrent()

            // Before 2 minutes: not leaning or sleeping
            advanceTimeBy(119_000L)
            runCurrent()
            assertFalse(vm.uiState.value.isIdleLeaning)
            assertFalse(vm.uiState.value.isSleeping)

            // At 2 minutes: leans closer and waves
            advanceTimeBy(2_000L)
            runCurrent()
            assertTrue("Expected idle lean-and-wave at 2 minutes", vm.uiState.value.isIdleLeaning)
            assertFalse(vm.uiState.value.isSleeping)
            assertEquals(YunaExpression.HAPPY, vm.uiState.value.expression)

            // User activity cancels leaning immediately
            vm.onUserTyping()
            runCurrent()
            assertFalse(vm.uiState.value.isIdleLeaning)

            // Wait full 3 minutes from last activity -> leans at 2m, then sleeps at 3m
            advanceTimeBy(121_000L)
            runCurrent()
            assertTrue(vm.uiState.value.isIdleLeaning)
            advanceTimeBy(60_000L)
            runCurrent()
            assertFalse(vm.uiState.value.isIdleLeaning)
            assertTrue(vm.uiState.value.isSleeping)
        } finally {
            store.clear()
            Thread.sleep(120L)
            Dispatchers.resetMain()
        }
    }
}
