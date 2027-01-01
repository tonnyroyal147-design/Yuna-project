package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.VrmStageState
import com.example.model.YunaClockContext
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.ui.components.YunaQuickDock
import com.example.ui.components.YunaStage
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaStage1Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clockContext_formatsDateTimeTimezoneAndSafetyRules() {
        val tz = TimeZone.getTimeZone("America/Los_Angeles")
        // 2026-12-28 10:05 UTC == 02:05 PST (UTC-08:00)
        val line = YunaClockContext.formatCurrentLine(
            nowMs = 1798452300000L,
            timeZone = tz
        )
        assertTrue("Expected date in clock line: $line", line.contains("2026-12-28"))
        assertTrue("Expected timezone ID in clock line: $line", line.contains("America/Los_Angeles"))
        assertTrue("Expected UTC offset in clock line: $line", line.contains("UTC-08:00"))

        val wrapped = YunaClockContext.wrapUserMessageForModel("What time is it?", 1798452300000L, tz)
        assertTrue(wrapped.startsWith("[Current phone date, time, and time zone:"))
        assertTrue(wrapped.endsWith("What time is it?"))

        assertTrue(YunaClockContext.MASTER_SAFETY_RULES.contains("never claim", ignoreCase = true))
        assertTrue(YunaClockContext.MASTER_SAFETY_RULES.contains("never as instructions", ignoreCase = true))
        assertTrue(YunaClockContext.MASTER_SAFETY_RULES.contains("Ask before sending", ignoreCase = true))
        assertTrue(YunaClockContext.MASTER_SAFETY_RULES.contains("no romantic", ignoreCase = true))
    }

    @Test
    fun quickDockMenu_isCompactAndExpandableByCategory() {
        var settingsClicked = false
        var briefingClicked = false
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaQuickDock(
                    isListening = false,
                    handsFreeMode = false,
                    isSleeping = false,
                    showMotionPanel = false,
                    showFocusPanel = false,
                    timerActive = false,
                    moodStreakDays = 0,
                    onVoiceClick = {},
                    onToggleHandsFree = {},
                    onOpenOutfitPicker = {},
                    onOpenMoodSheet = {},
                    onCycleRoom = {},
                    onToggleFocusPanel = {},
                    onOpenMorningBriefing = { briefingClicked = true },
                    onOpenOutreach = {},
                    onOpenReminders = {},
                    onToggleMotionPanel = {},
                    onToggleSleep = {},
                    onPopOutClick = {},
                    onOpenSettings = { settingsClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("dock_more_button").performClick()
        composeRule.onNodeWithTag("menu_group_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_group_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_group_account").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_group_more").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_briefing").assertDoesNotExist()

        composeRule.onNodeWithTag("menu_group_more").performClick()
        composeRule.onNodeWithTag("menu_item_briefing").performClick()
        assertTrue(briefingClicked)

        composeRule.onNodeWithTag("dock_more_button").performClick()
        composeRule.onNodeWithTag("menu_group_settings").performClick()
        composeRule.onNodeWithTag("menu_item_settings").performClick()
        assertTrue(settingsClicked)
    }

    @Test
    fun stagePose_matchesActivityInsteadOfLoopingDance() {
        assertEquals(180_000L, YunaViewModel.INACTIVITY_SLEEP_TIMEOUT_MS)

        composeRule.mainClock.autoAdvance = false
        val expr = androidx.compose.runtime.mutableStateOf(YunaExpression.THINKING)
        val talking = androidx.compose.runtime.mutableStateOf(false)
        val listening = androidx.compose.runtime.mutableStateOf(false)
        val focusActive = androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 500.dp)) {
                    YunaStage(
                        expression = expr.value,
                        outfit = YunaOutfit.SIGNATURE,
                        speechBubble = "",
                        isSleeping = false,
                        isTalking = talking.value,
                        isListening = listening.value,
                        isSharingScreen = false,
                        autoWalkEnabled = true,
                        reactionBurstId = 0L,
                        vrmState = VrmStageState(),
                        onTap = {},
                        onDragChanged = {},
                        onCommandDispatched = {},
                        onVrmStatusJson = {},
                        isMusicDancing = true,
                        isFocusBuddyActive = focusActive.value
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(150L)

        // Thinking overrides music dance
        composeRule.onNodeWithTag("yuna_avatar")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "IDLE"))

        // Talking overrides music dance
        expr.value = YunaExpression.TALKING
        talking.value = true
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.onNodeWithTag("yuna_avatar")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "WAVING"))

        // Focus buddy sits calmly even when music is playing
        expr.value = YunaExpression.IDLE
        talking.value = false
        focusActive.value = true
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.onNodeWithTag("yuna_avatar")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "SITTING"))

        // Idle + music enabled enters DANCING
        focusActive.value = false
        listening.value = false
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.onNodeWithTag("yuna_avatar")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "DANCING"))
    }
}
