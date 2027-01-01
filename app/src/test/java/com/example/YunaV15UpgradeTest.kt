package com.example

import com.example.data.AppCheckSafeguards
import com.example.model.YunaIntentKind
import com.example.model.YunaIntentPlanner
import com.example.model.YunaMemory
import com.example.model.YunaMemoryAwareResponse
import com.example.model.YunaToolSelection
import com.example.model.YunaTaskPlanner
import com.example.model.ParsedToolIntent
import com.example.ui.components.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YunaV15UpgradeTest {
    @Test
    fun appCheckDebugTokenSafeguardsRejectInvalidTokens() {
        assertNull(AppCheckSafeguards.normalizeDebugToken(""))
        assertNull(AppCheckSafeguards.normalizeDebugToken("short"))
        assertNull(AppCheckSafeguards.normalizeDebugToken("not a valid token"))
        assertNotNull(AppCheckSafeguards.normalizeDebugToken("01234567-89ab-cdef-0123-456789abcdef"))
        assertFalse(AppCheckSafeguards.canInstallDebugProvider(false, "01234567-89ab-cdef-0123-456789abcdef"))
        assertTrue(AppCheckSafeguards.canInstallDebugProvider(true, "01234567-89ab-cdef-0123-456789abcdef"))
    }

    @Test
    fun intentPlannerDetectsToolsMemoryAndChat() {
        val tool = YunaIntentPlanner.plan("navigate to Nairobi")
        assertEquals(YunaIntentKind.TOOL, tool.kind)
        assertNotNull(tool.toolIntent)
        assertEquals(
            ParsedToolIntent.Navigate("Nairobi"),
            YunaToolSelection.select("navigate to Nairobi", listOf(ParsedToolIntent.Navigate("placeholder")))
        )
        assertNull(YunaToolSelection.select("navigate to Nairobi", emptyList()))

        val memory = YunaIntentPlanner.plan("my name is Alex")
        assertEquals(YunaIntentKind.MEMORY, memory.kind)

        val chat = YunaIntentPlanner.plan("tell me a short joke")
        assertEquals(YunaIntentKind.CHAT, chat.kind)
    }

    @Test
    fun memoryAwareContextOnlyIncludesKnownMemory() {
        assertEquals("", YunaMemoryAwareResponse.buildContext(YunaMemory()))
        val context = YunaMemoryAwareResponse.buildContext(
            YunaMemory(userName = "Alex", preferences = "topic: Kotlin\narea: Android")
        )
        assertTrue(context.contains("preferred name=Alex"))
        assertTrue(context.contains("Android"))
    }

    @Test
    fun taskPlannerProducesConfirmationAndRecoverySteps() {
        val connectorPlan = YunaTaskPlanner.plan("check github in my connected tools")
        assertTrue(connectorPlan.any { it.requiresConfirmation })
        assertTrue(connectorPlan.any { it.title.contains("once") })

        val chatPlan = YunaTaskPlanner.plan("tell me a short joke")
        assertTrue(chatPlan.isNotEmpty())
    }

    @Test
    fun settingsIncludesV15NavigationPages() {
        assertTrue(SettingsPage.entries.contains(SettingsPage.PRIVACY))
        assertTrue(SettingsPage.entries.contains(SettingsPage.NOTIFICATIONS))
        assertTrue(SettingsPage.entries.contains(SettingsPage.CONNECTORS))
    }
}
