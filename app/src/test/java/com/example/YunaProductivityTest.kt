package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.example.data.WeatherBriefingClient
import com.example.model.DailyTask
import com.example.model.FocusPhase
import com.example.model.FocusTimerState
import com.example.model.LeadStage
import com.example.model.MorningBriefingFormatter
import com.example.model.OutreachEmailDraft
import com.example.model.OutreachEmailDrafter
import com.example.model.OutreachLead
import com.example.model.WeatherSnapshot
import com.example.model.YunaReminder
import com.example.ui.components.YunaFocusStatusPill
import com.example.ui.components.YunaMorningBriefingSheet
import com.example.ui.components.YunaOutreachSheet
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
class YunaProductivityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun outreachDrafter_buildsStageSpecificDraftsAndPreservesSavedEdits() {
        val newLead = OutreachLead(
            company = "Savanna Bakery",
            contactName = "Amina",
            email = "amina@savanna.co",
            servicePitch = "online cake ordering",
            stage = LeadStage.NEW
        )
        val draftNew = OutreachEmailDrafter.buildLocalDraft(newLead, "Brian")
        assertEquals("amina@savanna.co", draftNew.toEmail)
        assertTrue(draftNew.subject.contains("Savanna Bakery"))
        assertTrue(draftNew.body.contains("Amina"))
        assertTrue(draftNew.body.contains("online cake ordering"))
        assertTrue(draftNew.body.contains("Brian"))

        val followLead = newLead.copy(stage = LeadStage.FOLLOW_UP)
        val draftFollow = OutreachEmailDrafter.buildLocalDraft(followLead, "Brian")
        assertTrue(draftFollow.subject.startsWith("Following up:"))

        val editedLead = newLead.copy(
            draftSubject = "Custom Subject",
            draftBody = "Custom Body"
        )
        val draftEdited = OutreachEmailDrafter.buildLocalDraft(editedLead, "Brian")
        assertEquals("Custom Subject", draftEdited.subject)
        assertEquals("Custom Body", draftEdited.body)
    }

    @Test
    fun outreachDrafter_countsOnlyDueActiveLeads() {
        val now = 1_000_000_000L
        val leads = listOf(
            OutreachLead(company = "Due New", stage = LeadStage.NEW, followUpAtMs = now - 5_000L),
            OutreachLead(company = "Due Follow", stage = LeadStage.FOLLOW_UP, followUpAtMs = now),
            OutreachLead(company = "Future", stage = LeadStage.CONTACTED, followUpAtMs = now + 60_000L),
            OutreachLead(company = "Won Past", stage = LeadStage.WON, followUpAtMs = now - 5_000L),
            OutreachLead(company = "Paused Past", stage = LeadStage.PAUSED, followUpAtMs = now - 5_000L),
            OutreachLead(company = "Unscheduled", stage = LeadStage.NEW, followUpAtMs = 0L)
        )
        assertEquals(2, OutreachEmailDrafter.dueOrOverdueCount(leads, now))
        assertTrue(OutreachEmailDrafter.isDueNow(leads[0], now))
        assertTrue(OutreachEmailDrafter.isDueNow(leads[1], now))
        assertFalse(OutreachEmailDrafter.isDueNow(leads[2], now))
        assertFalse(OutreachEmailDrafter.isDueNow(leads[3], now))
        assertFalse(OutreachEmailDrafter.isDueNow(leads[4], now))
        assertFalse(OutreachEmailDrafter.isDueNow(leads[5], now))
    }

    @Test
    fun weatherClient_parsesForecastJsonAndHandlesInvalidData() {
        val client = WeatherBriefingClient()
        val okJson = """{"current":{"temperature_2m":23.6,"weather_code":2}}"""
        val ok = client.parseForecastJson("Nairobi", okJson)
        assertEquals("Nairobi", ok.cityLabel)
        assertEquals(24, ok.tempC)
        assertEquals("Partly cloudy", ok.condition)
        assertFalse(ok.isOfflineFallback)

        val rainJson = """{"current":{"temperature_2m":17.1,"weather_code":63}}"""
        val rain = client.parseForecastJson("Mombasa", rainJson)
        assertEquals(17, rain.tempC)
        assertEquals("Rain", rain.condition)

        val missing = client.parseForecastJson("Kampala", "{}")
        assertNull(missing.tempC)
        assertTrue(missing.isOfflineFallback)
    }

    @Test
    fun morningBriefingFormatter_includesOnlineAndOfflineStates() {
        val tasks = listOf(
            DailyTask(title = "Send proposal", done = false),
            DailyTask(title = "Book call", done = true),
            DailyTask(title = "Review landing page", done = false)
        )
        val reminders = listOf(
            YunaReminder(message = "Follow up with Acme", triggerAtMs = 100L, enabled = true, fired = false),
            YunaReminder(message = "Old reminder", triggerAtMs = 50L, enabled = false, fired = true)
        )

        val online = MorningBriefingFormatter.buildSpokenText(
            userName = "Alex",
            timeLabel = "8:15 AM",
            weather = WeatherSnapshot(cityLabel = "Nairobi", tempC = 22, condition = "Clear", isOfflineFallback = false),
            tasks = tasks,
            activeReminders = reminders
        )
        assertTrue(online.contains("Good morning, Alex!"))
        assertTrue(online.contains("8:15 AM"))
        assertTrue(online.contains("22 degrees"))
        assertTrue(online.contains("Send proposal"))
        assertFalse(online.contains("Book call"))
        assertTrue(online.contains("Review landing page"))
        assertTrue(online.contains("Follow up with Acme"))

        val offline = MorningBriefingFormatter.buildSpokenText(
            userName = "",
            timeLabel = "7:30 AM",
            weather = WeatherSnapshot(cityLabel = "Nairobi", tempC = null, condition = "Offline", isOfflineFallback = true),
            tasks = emptyList(),
            activeReminders = emptyList()
        )
        assertTrue(offline.contains("Weather is offline right now."))
        assertTrue(offline.contains("No top tasks listed yet."))
        assertTrue(offline.contains("No pending reminders."))
    }

    @Test
    fun outreachSheet_addLeadAndApprovalDialogRequireExplicitApproval() {
        var addedCompany = ""
        var addedDays = 0
        var approvedDraft: OutreachEmailDraft? = null
        var draftOpenedFor: OutreachLead? = null

        val lead = OutreachLead(
            company = "Kora Studios",
            contactName = "Zuri",
            email = "zuri@kora.io",
            servicePitch = "website refresh",
            stage = LeadStage.NEW,
            followUpAtMs = System.currentTimeMillis() - 10_000L
        )
        val initialDraft = OutreachEmailDrafter.buildLocalDraft(lead, "Sam")

        var activeDraftState by androidx.compose.runtime.mutableStateOf<OutreachEmailDraft?>(null)

        composeRule.setContent {
            YunaTheme {
                YunaOutreachSheet(
                    leads = listOf(lead),
                    activeDraft = activeDraftState,
                    onAddLead = { company, _, _, _, _, days ->
                        addedCompany = company
                        addedDays = days
                    },
                    onCycleStage = {},
                    onScheduleFollowUp = { _, _ -> },
                    onOpenDraft = {
                        draftOpenedFor = it
                    },
                    onUpdateDraft = { _, _, _ -> },
                    onPolishDraftWithAi = {},
                    onCopyDraft = {},
                    onApproveAndSendDraft = { approvedDraft = it },
                    onDismissDraft = { activeDraftState = null },
                    onDeleteLead = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Add lead flow
        composeRule.onNodeWithTag("add_lead_toggle_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lead_company_input").performTextInput("Atlas Labs")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_lead_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("Atlas Labs", addedCompany)
        assertEquals(2, addedDays)

        // Open draft does NOT auto-send
        composeRule.onNodeWithTag("draft_email_button_0")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("Kora Studios", draftOpenedFor?.company)
        assertNull(approvedDraft)

        // Show approval dialog and verify explicit approval gate
        composeRule.runOnIdle { activeDraftState = initialDraft }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("email_approval_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Yuna never sends automatically", substring = true).assertIsDisplayed()
        assertNull(approvedDraft)

        composeRule.onNodeWithTag("approve_open_email_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(lead.id, approvedDraft?.leadId)
    }

    @Test
    fun morningBriefingSheet_showsWeatherTasksAndSpeaks() {
        var addedTask = ""
        var toggledId = ""
        var speakCalls = 0
        val existingTasks = listOf(
            DailyTask(id = "t1", title = "Call client", done = false),
            DailyTask(id = "t2", title = "Draft pitch", done = true)
        )
        var tasksState by androidx.compose.runtime.mutableStateOf(existingTasks)

        composeRule.setContent {
            YunaTheme {
                YunaMorningBriefingSheet(
                    userName = "Jordan",
                    cityInput = "Nairobi",
                    weather = WeatherSnapshot("Nairobi", 23, "Clear", isOfflineFallback = false),
                    isLoadingWeather = false,
                    tasks = tasksState,
                    reminders = listOf(YunaReminder(message = "Drink water", triggerAtMs = 123L)),
                    dueLeadsCount = 2,
                    onRefreshWeather = {},
                    onAddTask = { addedTask = it },
                    onToggleTask = { toggledId = it },
                    onDeleteTask = {},
                    onSpeakBriefing = { speakCalls++ },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Good morning, Jordan!").assertIsDisplayed()
        composeRule.onNodeWithText("23°C • Clear").assertIsDisplayed()
        composeRule.onNodeWithTag("briefing_task_check_0")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("t1", toggledId)

        composeRule.onNodeWithTag("briefing_new_task_input")
            .performScrollTo()
            .performTextInput("Ship mockup")
        composeRule.onNodeWithTag("briefing_add_task_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("Ship mockup", addedTask)

        composeRule.onNodeWithTag("briefing_speak_button")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, speakCalls)

        // With 3 tasks, input disappears
        composeRule.runOnIdle {
            tasksState = existingTasks + DailyTask(id = "t3", title = "Ship mockup", done = false)
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("briefing_new_task_input").fetchSemanticsNodes().size)
    }

    @Test
    fun focusStatusPill_showsWorkingBesideYouOnlyDuringActiveFocus() {
        var timerState by androidx.compose.runtime.mutableStateOf(
            FocusTimerState(
                isRunning = true,
                phase = FocusPhase.FOCUS,
                remainingSeconds = 25 * 60
            )
        )

        composeRule.setContent {
            YunaTheme {
                YunaFocusStatusPill(
                    timer = timerState,
                    onClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Round 1/4").assertExists()

        composeRule.runOnIdle {
            timerState = FocusTimerState(
                isRunning = true,
                phase = FocusPhase.BREAK,
                remainingSeconds = 5 * 60
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Round 1/4").assertDoesNotExist()
        composeRule.onNodeWithText("Breathe").assertExists()
    }
}
