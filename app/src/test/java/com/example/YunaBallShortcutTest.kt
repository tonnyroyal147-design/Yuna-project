package com.example

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.model.YunaUiState
import com.example.service.BallPinnedShortcut
import com.example.service.FloatingChatInputBar
import com.example.service.PinnedBallActionResolver
import com.example.service.RecentBallTool
import com.example.service.ResolvedBallAction
import com.example.service.ResolvedBallActionKind
import com.example.service.YunaBallGeometry
import com.example.ui.components.YunaSettingsSheet
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaBallShortcutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ballPinnedShortcut_toggleCapsAtThreeAndRoundTripsJson() {
        val initial = BallPinnedShortcut.DEFAULT_PINNED_IDS
        assertEquals(listOf("recent_tool", "quick_call"), initial)

        val step1 = BallPinnedShortcut.togglePinnedId(initial, BallPinnedShortcut.TORCH.id)
        assertEquals(listOf("recent_tool", "quick_call", "torch"), step1)

        // Adding a 4th item drops oldest to cap cleanly at MAX_PINNED_COUNT (3)
        val step2 = BallPinnedShortcut.togglePinnedId(step1, BallPinnedShortcut.TIMER_5M.id)
        assertEquals(listOf("quick_call", "torch", "timer_5m"), step2)

        // Toggling an existing item removes it
        val step3 = BallPinnedShortcut.togglePinnedId(step2, BallPinnedShortcut.TORCH.id)
        assertEquals(listOf("quick_call", "timer_5m"), step3)

        val encoded = PinnedBallActionResolver.encodePinnedIds(step3)
        val decoded = PinnedBallActionResolver.decodePinnedIds(encoded)
        assertEquals(step3, decoded)
    }

    @Test
    fun pinnedActionResolver_resolvesRecentToolQuickCallAndLiveScreenActions() {
        val recent = RecentBallTool(
            id = "timer_5m",
            label = "5m Timer",
            commandText = "start a 5 minute timer",
            category = "Timer"
        )
        val knownPeople = listOf(
            CallerPersonProfile(
                id = "p1",
                displayName = "Mom",
                phoneOrHandle = "+254700111222",
                relationship = "Mother",
                preferredPlatform = CallPlatform.WHATSAPP.displayName,
                callCount = 6,
                lastCalledAtMs = 5_000L
            ),
            CallerPersonProfile(
                id = "p2",
                displayName = "Private Caller",
                phoneOrHandle = "",
                callCount = 20,
                lastCalledAtMs = 9_000L
            )
        )

        val resolved = PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = listOf(
                BallPinnedShortcut.RECENT_TOOL.id,
                BallPinnedShortcut.QUICK_CALL.id,
                BallPinnedShortcut.TORCH.id
            ),
            recentTool = recent,
            knownPeople = knownPeople,
            callLogs = emptyList(),
            isSharingScreen = true,
            isTorchOn = true
        )

        assertEquals(3, resolved.size)
        assertEquals("5m Timer · Recent", resolved[0].chipLabel)
        assertEquals(ResolvedBallActionKind.RUN_COMMAND, resolved[0].kind)

        // Skips "Private Caller" and selects "Mom" on WhatsApp
        assertEquals("Call Mom · WhatsApp", resolved[1].chipLabel)
        assertEquals(ResolvedBallActionKind.CALL_PERSON, resolved[1].kind)
        assertEquals(CallPlatform.WHATSAPP, resolved[1].platform)
        assertEquals("+254700111222", resolved[1].target)

        // Torch reflects active state
        assertEquals("Light Off · Offline", resolved[2].chipLabel)
        assertEquals("turn off flashlight", resolved[2].commandText)

        // Fallback when no knownPeople and no recentTool
        val fallback = PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = listOf(
                BallPinnedShortcut.RECENT_TOOL.id,
                BallPinnedShortcut.QUICK_CALL.id,
                BallPinnedShortcut.READ_SCREEN.id
            ),
            recentTool = null,
            knownPeople = emptyList(),
            callLogs = listOf(
                CallEventLog(
                    id = "log1",
                    timestampMs = 1_000L,
                    callerLabel = "Alex Kim",
                    phoneNumber = "@alexk",
                    languageCode = "en-US",
                    languageName = "English",
                    actionTaken = "Answered",
                    greetingUsed = "Hello!",
                    platform = CallPlatform.TELEGRAM.displayName
                )
            ),
            isSharingScreen = false,
            isTorchOn = false
        )
        assertEquals("Battery · Recent", fallback[0].chipLabel)
        assertEquals("Call Alex · Telegram", fallback[1].chipLabel)
        assertEquals("Read Screen · Capture", fallback[2].chipLabel)
    }

    @Test
    fun ballFanOut_sixItemsStayWithinBoundsAndDoNotOverlap() {
        val screenW = 1080
        val screenH = 2200
        val itemSize = 116
        val radius = 156

        listOf(true to (screenW - 70), false to 70).forEach { (onRight, centerX) ->
            val layout = YunaBallGeometry.computeFanOutLayout(
                ballCenterX = centerX,
                ballCenterY = 1200,
                onRightEdge = onRight,
                screenW = screenW,
                screenH = screenH,
                itemCount = 6,
                radiusPx = radius,
                itemSizePx = itemSize,
                edgeMarginPx = 16
            )
            assertEquals(6, layout.itemOffsets.size)
            val screenCenters = layout.itemOffsets.map { (ox, oy) ->
                val sx = layout.windowX + ox
                val sy = layout.windowY + oy
                assertTrue(sx in 0..(screenW - itemSize))
                assertTrue(sy in 0..(screenH - itemSize))
                (sx + itemSize / 2f) to (sy + itemSize / 2f)
            }
            for (i in 0 until screenCenters.size - 1) {
                val dist = hypot(
                    (screenCenters[i + 1].first - screenCenters[i].first).toDouble(),
                    (screenCenters[i + 1].second - screenCenters[i].second).toDouble()
                )
                assertTrue(
                    "Adjacent radial buttons $i and ${i + 1} overlapped (dist=$dist < $itemSize)",
                    dist >= itemSize.toDouble() - 1.0
                )
            }
        }
    }

    @Test
    fun floatingChatInputBar_rendersPinnedAndScreenChipsAndFiresCallbacks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clickedActions = mutableListOf<ResolvedBallAction>()
        val sentPrompts = mutableListOf<String>()

        val pinned = listOf(
            ResolvedBallAction(
                id = "pinned_call_p1",
                shortcutId = BallPinnedShortcut.QUICK_CALL.id,
                label = "Call Mom",
                subtitle = "WhatsApp",
                kind = ResolvedBallActionKind.CALL_PERSON,
                target = "+254700111222",
                platform = CallPlatform.WHATSAPP
            ),
            ResolvedBallAction(
                id = "pinned_timer",
                shortcutId = BallPinnedShortcut.TIMER_5M.id,
                label = "5m Timer",
                subtitle = "Offline",
                kind = ResolvedBallActionKind.RUN_COMMAND,
                commandText = "start a 5 minute timer"
            )
        )

        val bar = FloatingChatInputBar(
            context = context,
            hint = "Message Yuna…",
            sendCd = "Send",
            closeCd = "Close",
            pinnedActions = pinned,
            isScreenSharing = true,
            onPinnedActionClick = { clickedActions.add(it) },
            onSend = { sentPrompts.add(it) },
            onClose = {}
        )

        val textViews = collectTextViews(bar)
        val callChip = textViews.first { it.text.toString() == "Call Mom · WhatsApp" }
        val timerChip = textViews.first { it.text.toString() == "5m Timer · Offline" }
        val screenChip = textViews.first { it.text.toString() == "What's on screen?" }

        assertTrue(callChip.performClick())
        assertTrue(timerChip.performClick())
        assertTrue(screenChip.performClick())

        assertEquals(2, clickedActions.size)
        assertEquals("Call Mom", clickedActions[0].label)
        assertEquals(listOf("What's on my screen?"), sentPrompts)
    }

    @Test
    fun settingsSheet_rendersPinnedShortcutChipsAndUpdatesPreviewOnClick() {
        var toggledShortcut: String? = null
        composeRule.setContent {
            YunaTheme {
                YunaSettingsSheet(
                    initialPage = com.example.ui.components.SettingsPage.FLOATING,
                    state = YunaUiState(
                        isFloatingOverlayActive = true,
                        isSharingScreen = true,
                        pinnedBallShortcuts = listOf(
                            BallPinnedShortcut.RECENT_TOOL.id,
                            BallPinnedShortcut.QUICK_CALL.id
                        ),
                        recentBallTool = RecentBallTool(
                            id = "battery",
                            label = "Battery",
                            commandText = "check battery"
                        )
                    ),
                    onDismiss = {},
                    onSelectOutfit = {},
                    onSelectRoom = {},
                    onVoiceCutenessChange = {},
                    onPreviewVoice = {},
                    onPickSyncFolder = {},
                    onSyncNow = {},
                    onRestoreFromFolder = {},
                    onDisconnectSyncFolder = {},
                    onSaveMemory = { _, _ -> },
                    onToggleDarkMode = {},
                    onToggleAutoWalk = {},
                    onToggleVoiceReplies = {},
                    onAddWidgetClick = {},
                    onToggleBallPinnedShortcut = { toggledShortcut = it },
                    onClearChat = {},
                    onForgetMe = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_screen_status_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Screen awareness active")

        composeRule.onNodeWithTag("ball_pinned_preview")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Battery · Recent", substring = true)

        composeRule.onNodeWithTag("ball_pin_chip_${BallPinnedShortcut.TORCH.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(BallPinnedShortcut.TORCH.id, toggledShortcut)
        assertFalse(BallPinnedShortcut.DEFAULT_PINNED_IDS.isEmpty())
    }

    private fun collectTextViews(root: View): List<TextView> {
        val result = mutableListOf<TextView>()
        if (root is TextView) result.add(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                result.addAll(collectTextViews(root.getChildAt(i)))
            }
        }
        return result
    }
}
