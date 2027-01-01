package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.model.InboxDraftChannel
import com.example.model.LifeGoal
import com.example.model.LifeGoalArea
import com.example.model.MainTab
import com.example.model.YunaUiState
import com.example.service.AssistContextHolder
import com.example.service.AssistContextSnapshot
import com.example.service.YunaVoiceInteractionService
import com.example.service.YunaVoiceInteractionSessionService
import com.example.ui.YunaChatActions
import com.example.ui.YunaLibraryActions
import com.example.ui.YunaScreen
import com.example.ui.YunaScreenActions
import com.example.ui.YunaSettingsActions
import com.example.ui.components.YunaSettingsCatalog
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaDigitalAssistantAndTabsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        AssistContextHolder.clear()
    }

    @Test
    fun manifest_registersDigitalAssistantServicesAndAvoidsProhibitedPermissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val pm = app.packageManager

        val assistIntent = Intent(Intent.ACTION_ASSIST).apply {
            setPackage(app.packageName)
        }
        val assistActivities = pm.queryIntentActivities(assistIntent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(
            "MainActivity should resolve ACTION_ASSIST",
            assistActivities.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val voiceServiceInfo = pm.getServiceInfo(
            ComponentName(app, YunaVoiceInteractionService::class.java),
            PackageManager.GET_META_DATA
        )
        assertEquals(
            android.Manifest.permission.BIND_VOICE_INTERACTION,
            voiceServiceInfo.permission
        )
        assertNotNull(voiceServiceInfo.metaData?.get("android.voice_interaction"))

        val sessionServiceInfo = pm.getServiceInfo(
            ComponentName(app, YunaVoiceInteractionSessionService::class.java),
            0
        )
        assertNotNull(sessionServiceInfo)

        val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(android.Manifest.permission.READ_SMS in perms)
        assertFalse(android.Manifest.permission.SEND_SMS in perms)
        assertFalse(android.Manifest.permission.RECEIVE_SMS in perms)
        assertFalse(android.Manifest.permission.READ_CALL_LOG in perms)
        assertFalse(android.Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE in perms)
    }

    @Test
    fun assistContextHolder_andViewModelAssistantLaunchSwitchTabAndDismissCleanly() {
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        AssistContextHolder.setSnapshot(
            AssistContextSnapshot(
                sourcePackage = "com.example.notes",
                title = "Sprint Notes",
                extractedText = "Finish Android Digital Assistant release",
                webUri = "https://example.org/notes"
            ),
            bitmap = bmp
        )
        assertTrue(AssistContextHolder.snapshot.value?.hasScreenshot == true)
        assertNotNull(AssistContextHolder.getScreenshotCopy())

        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(
                store,
                ViewModelProvider.AndroidViewModelFactory.getInstance(app)
            )[YunaViewModel::class.java]

            vm.selectMainTab(MainTab.ME)
            assertEquals(MainTab.ME, vm.uiState.value.selectedMainTab)

            vm.onLaunchedAsDigitalAssistant()
            assertEquals(MainTab.YUNA, vm.uiState.value.selectedMainTab)
            assertTrue(vm.uiState.value.chatExpanded)
            assertEquals("Sprint Notes", vm.uiState.value.assistContext?.title)

            vm.dismissAssistContext()
            assertNull(vm.uiState.value.assistContext)
            assertNull(AssistContextHolder.snapshot.value)
        } finally {
            store.clear()
        }
    }

    @Test
    fun viewModel_managesLifeGoalsAndInboxDraftsLifecycle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(
                store,
                ViewModelProvider.AndroidViewModelFactory.getInstance(app)
            )[YunaViewModel::class.java]

            vm.addLifeGoal("Ship Yuna Assistant", LifeGoalArea.CAREER, "Run test suite")
            val addedGoal = vm.uiState.value.lifeGoals.firstOrNull()
            assertNotNull(addedGoal)
            assertEquals("Ship Yuna Assistant", addedGoal!!.title)
            assertEquals(0, addedGoal.progressPercent)

            vm.updateLifeGoalProgress(addedGoal.id, 50)
            assertEquals(50, vm.uiState.value.lifeGoals.first { it.id == addedGoal.id }.progressPercent)

            vm.toggleLifeGoalActive(addedGoal.id, false)
            assertFalse(vm.uiState.value.lifeGoals.first { it.id == addedGoal.id }.isActive)

            vm.saveInboxDraft(
                channel = InboxDraftChannel.SMS,
                recipient = "Alex",
                handle = "+254700000111",
                subject = "",
                body = "On my way!"
            )
            val savedDraft = vm.uiState.value.inboxDrafts.firstOrNull()
            assertNotNull(savedDraft)
            assertEquals("Alex", savedDraft!!.recipient)

            vm.deleteInboxDraft(savedDraft.id)
            assertTrue(vm.uiState.value.inboxDrafts.isEmpty())

            vm.forgetMe()
            assertTrue(vm.uiState.value.lifeGoals.isEmpty())
            assertTrue(vm.uiState.value.inboxDrafts.isEmpty())
        } finally {
            store.clear()
        }
    }

    @Test
    fun bottomNavigation_switchesTabsAndShowsAssistBannerAndLifeGoals() {
        val snap = AssistContextSnapshot(
            title = "Recipe Page",
            extractedText = "Mix flour and warm water for 3 minutes"
        )
        val initialGoal = LifeGoal(
            id = "goal_1",
            title = "Learn Japanese N4",
            area = LifeGoalArea.LEARNING,
            nextStep = "Review 15 kanji",
            progressPercent = 25
        )
        val stateHolder = mutableStateOf(
            YunaUiState(
                selectedMainTab = MainTab.YUNA,
                assistContext = snap,
                lifeGoals = listOf(initialGoal)
            )
        )
        var askedQuestion = ""

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaScreen(
                    state = stateHolder.value,
                    actions = YunaScreenActions(
                        chat = YunaChatActions(
                            onAskAssistContext = { askedQuestion = it },
                            onDismissAssistContext = {
                                stateHolder.value = stateHolder.value.copy(assistContext = null)
                            }
                        ),
                        settings = YunaSettingsActions(
                            onSelectMainTab = { tab ->
                                stateHolder.value = stateHolder.value.copy(selectedMainTab = tab)
                            }
                        ),
                        library = YunaLibraryActions(
                            onUpdateLifeGoalProgress = { id, pct ->
                                stateHolder.value = stateHolder.value.copy(
                                    lifeGoals = stateHolder.value.lifeGoals.map {
                                        if (it.id == id) it.copy(progressPercent = pct) else it
                                    }
                                )
                            }
                        )
                    )
                )
            }
        }

        fun pump(ms: Long = 300L) {
            composeRule.mainClock.advanceTimeBy(ms)
            composeRule.mainClock.advanceTimeByFrame()
        }

        pump()

        // Yuna tab shows assist banner
        composeRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
        composeRule.onNodeWithTag("assist_context_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("assist_context_ask_button").performClick()
        pump()
        assertTrue(askedQuestion.isNotBlank())

        composeRule.onNodeWithTag("assist_context_dismiss_button").performClick()
        pump()
        composeRule.onNodeWithTag("assist_context_banner").assertDoesNotExist()

        // Switch to Messages tab
        composeRule.onNodeWithTag("nav_tab_messages").performClick()
        pump()
        composeRule.onNodeWithTag("messages_tab_screen").assertIsDisplayed()

        // Switch to Me tab -> verify Digital Assistant card & LifeOS Goal stepper
        composeRule.onNodeWithTag("nav_tab_me").performClick()
        pump()
        composeRule.onNodeWithTag("me_tab_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("me_digital_assistant_card").assertIsDisplayed()
        composeRule.onNodeWithTag("life_goals_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Learn Japanese N4").assertIsDisplayed()

        composeRule.onNodeWithTag("life_goal_plus_goal_1").performScrollTo().performClick()
        pump()
        assertEquals(50, stateHolder.value.lifeGoals.first().progressPercent)

        // Back to Yuna tab
        composeRule.onNodeWithTag("nav_tab_yuna").performClick()
        pump()
        composeRule.onNodeWithTag("chat_panel_container").assertIsDisplayed()
    }

    @Test
    fun settingsCatalog_searchesDigitalAssistantAndLifeOsGoals() {
        val assistResults = YunaSettingsCatalog.filter("assistant")
        assertTrue(assistResults.any { it.id == "digital_assistant" })

        val goalResults = YunaSettingsCatalog.filter("lifeos")
        assertTrue(goalResults.any { it.id == "life_goals" })
    }
}
