package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ConnectorClient
import com.example.model.ConnectorKind
import com.example.model.ConnectorCatalog
import com.example.model.ConnectorPromptProtocol
import com.example.model.ConnectorSecurity
import com.example.model.ConnectorToolSchema
import com.example.model.GoogleWorkspaceStatus
import com.example.model.PendingConnectorCallPrompt
import com.example.model.WebSearchResult
import com.example.model.WebSearchState
import com.example.model.YunaConnector
import com.example.model.YunaUiState
import com.example.ui.components.ConnectorApprovalDialog
import com.example.ui.components.ConnectorsManagerSection
import com.example.ui.components.YunaChatPanel
import com.example.ui.components.YunaToolsSheet
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.json.JSONObject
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
class YunaConnectorsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun connectorSecurity_enforcesHttpsAndBlocksSsrfTargets() {
        val valid = ConnectorSecurity.validateHttpsEndpoint("https://mcp.example.com/sse/")
        assertTrue(valid.isSuccess)
        assertEquals("https://mcp.example.com/sse/", valid.getOrNull())

        val validRoot = ConnectorSecurity.validateHttpsEndpoint("https://api.example.com/")
        assertTrue(validRoot.isSuccess)
        assertEquals("https://api.example.com", validRoot.getOrNull())

        val blockedUrls = listOf(
            "http://mcp.example.com/sse",
            "file:///etc/passwd",
            "https://user:pass@mcp.example.com/sse",
            "https://mcp.example.com/sse#frag",
            "https://localhost:8443/mcp",
            "https://127.0.0.1/mcp",
            "https://10.0.0.5/mcp",
            "https://172.16.4.2/mcp",
            "https://192.168.1.50/mcp",
            "https://169.254.169.254/latest/meta-data",
            "https://internal-service.local/mcp",
            "https://metadata.google.internal/computeMetadata",
            "https://[::1]/mcp",
            "https://[fe80::1]/mcp"
        )
        blockedUrls.forEach { bad ->
            assertTrue("Expected blocked URL: $bad", ConnectorSecurity.validateHttpsEndpoint(bad).isFailure)
        }
        assertTrue(ConnectorSecurity.isRedirectStatus(302))
        assertFalse(ConnectorSecurity.isRedirectStatus(200))
    }

    @Test
    fun connectorCatalog_deduplicatesByIdAndKeepsLatestSavedConfiguration() {
        val original = YunaConnector(
            id = "conn_shared",
            name = "Old name",
            endpointUrl = "https://old.example.com/mcp"
        )
        val updated = original.copy(
            name = "Updated name",
            endpointUrl = "https://new.example.com/mcp"
        )
        val unique = YunaConnector(
            id = "conn_other",
            name = "Other",
            endpointUrl = "https://other.example.com/mcp"
        )

        val result = ConnectorCatalog.deduplicateById(listOf(original, unique, updated))

        assertEquals(listOf(updated, unique), result)
    }

    @Test
    fun connectorPromptProtocol_buildsPromptAndExtractsSingleToolCall() {
        val conn = YunaConnector(
            id = "conn_docs",
            name = "Company Docs",
            kind = ConnectorKind.MCP_REMOTE,
            endpointUrl = "https://docs.example.com/mcp",
            discoveredTools = listOf(
                ConnectorToolSchema(
                    name = "search_docs",
                    description = "Search internal docs",
                    inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}}}"""
                )
            )
        )
        val prompt = ConnectorPromptProtocol.buildAvailableConnectorsPrompt(listOf(conn))
        assertTrue(prompt.contains("conn_docs"))
        assertTrue(prompt.contains("search_docs"))
        assertTrue(prompt.contains("untrusted data"))

        val replyWithTag = """Checking now! <connector_call connector="conn_docs" tool="search_docs">{"query":"release notes"}</connector_call>"""
        val call = ConnectorPromptProtocol.extractConnectorCall(replyWithTag)
        assertNotNull(call)
        assertEquals("conn_docs", call?.connectorId)
        assertEquals("search_docs", call?.toolName)
        assertEquals("""{"query":"release notes"}""", call?.argumentsJson)

        val stripped = ConnectorPromptProtocol.stripConnectorCallTag(replyWithTag)
        assertEquals("Checking now!", stripped)
    }

    @Test
    fun connectorClient_parsesMcpJsonSseAndWebSearchResponses() {
        val client = ConnectorClient()

        // 1) SSE MCP tools/list payload
        val sseBody = """
            event: message
            data: {"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"fetch_issue","description":"Fetch GitHub issue","inputSchema":{"type":"object","properties":{"id":{"type":"number"}}}}]}}
        """.trimIndent()
        val rpcObj = client.extractJsonRpcObjectFromBody(sseBody)
        assertNotNull(rpcObj)
        val tools = client.parseMcpToolsListJson(rpcObj.toString())
        assertEquals(1, tools.size)
        assertEquals("fetch_issue", tools.first().name)
        assertEquals("Fetch GitHub issue", tools.first().description)

        // 2) MCP tools/call result text extraction
        val callRpc = JSONObject(
            """{"jsonrpc":"2.0","id":3,"result":{"content":[{"type":"text","text":"Issue #42 is resolved."}]}}"""
        )
        assertEquals("Issue #42 is resolved.", client.parseMcpCallResultText(callRpc))

        // 3) Web connector search JSON array parsing
        val webBody = """
            {
              "results": [
                {"title": "Kotlin Compose Docs", "snippet": "Declarative UI toolkit", "url": "https://developer.android.com/compose"}
              ]
            }
        """.trimIndent()
        val hits = client.parseWebConnectorSearchResults("Android Docs", "https://docs.example.com", webBody)
        assertEquals(1, hits.size)
        assertEquals("Kotlin Compose Docs", hits.first().title)
        assertEquals("Connector: Android Docs", hits.first().sourceLabel)
    }

    @Test
    fun connectorsSection_displaysConnectorsAndToggles() {
        var toggledId: String? = null
        var toggledState: Boolean? = null

        composeRule.setContent {
            YunaTheme {
                ConnectorsManagerSection(
                    connectors = listOf(
                        YunaConnector(
                            id = "conn_wiki",
                            name = "Team Wiki",
                            kind = ConnectorKind.WEB_ENDPOINT,
                            endpointUrl = "https://wiki.example.com/search",
                            lastStatus = "Connected · 1 tool(s) ready",
                            lastTestOk = true
                        )
                    ),
                    busyConnectorId = null,
                    isPrivateOrOffline = false,
                    onSaveConnector = { _, _, _ -> },
                    onToggleConnector = { id, enabled ->
                        toggledId = id
                        toggledState = enabled
                    },
                    onTestConnector = {},
                    onRunConnectorTool = { _, _, _ -> },
                    onDeleteConnector = {}
                )
            }
        }

        composeRule.onNodeWithTag("connectors_section").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_card_conn_wiki").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_toggle_conn_wiki").performClick()

        assertEquals("conn_wiki", toggledId)
        assertEquals(false, toggledState)
    }

    @Test
    fun approvalDialog_triggersAllowAndDenyCallbacks() {
        var allowClicked = false
        var denyClicked = false

        composeRule.setContent {
            YunaTheme {
                ConnectorApprovalDialog(
                    prompt = PendingConnectorCallPrompt(
                        connectorId = "c1",
                        connectorName = "Docs",
                        endpointHost = "docs.example.com",
                        toolName = "search_docs",
                        argumentsJson = """{"query":"roadmap"}""",
                        originalUserMessage = "Check roadmap"
                    ),
                    onAllow = { allowClicked = true },
                    onDeny = { denyClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("connector_approval_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_approval_allow").performClick()
        assertTrue(allowClicked)
        assertFalse(denyClicked)
    }

    @Test
    fun chatPlusMenu_hasNoDuplicateConnectorManagementEntry() {
        var opened = false
        composeRule.setContent {
            YunaTheme {
                YunaChatPanel(
                    state = YunaUiState(
                        showPlusMenu = true,
                        connectors = listOf(
                            YunaConnector(
                                id = "c1",
                                name = "Docs",
                                endpointUrl = "https://docs.example.com/mcp",
                                isEnabled = true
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
                    onOpenTools = { opened = true },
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
        composeRule.onNodeWithTag("plus_connectors").assertDoesNotExist()
        composeRule.onNodeWithTag("plus_tools").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Test
    fun viewModel_connectorCrudAndPrivateModeBlocking() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(
                store,
                ViewModelProvider.AndroidViewModelFactory.getInstance(app)
            )[YunaViewModel::class.java]
            vm.isOnlineCheck = { false }

            // Reject invalid non-HTTPS URL
            vm.saveConnector(
                YunaConnector(
                    id = "conn_bad",
                    name = "Bad",
                    endpointUrl = "http://insecure.example.com/mcp"
                ),
                rawToken = null,
                clearToken = false
            )
            assertTrue(vm.uiState.value.connectors.none { it.id == "conn_bad" })

            // Save valid HTTPS connector
            vm.saveConnector(
                YunaConnector(
                    id = "conn_good",
                    name = "GitHub MCP",
                    kind = ConnectorKind.MCP_REMOTE,
                    endpointUrl = "https://api.githubcopilot.com/mcp"
                ),
                rawToken = null,
                clearToken = false
            )
            assertEquals(1, vm.uiState.value.connectors.size)
            assertTrue(vm.uiState.value.connectors.first().isEnabled)

            // Toggle connector off/on
            vm.toggleConnector("conn_good", false)
            assertFalse(vm.uiState.value.connectors.first().isEnabled)

            // Toggle web connectors search inclusion
            vm.setIncludeWebConnectorsInSearch(false)
            assertFalse(vm.uiState.value.includeWebConnectorsInSearch)

            // Private mode blocks testConnector & performWebSearch
            vm.setPrivateMode(true)
            vm.testConnector("conn_good")
            assertNull(vm.uiState.value.connectorsBusyId)
            vm.performWebSearch("kotlin compose")
            assertTrue(
                vm.uiState.value.webSearch.errorMessage?.contains("Private", ignoreCase = true) == true
            )

            // Delete connector
            vm.deleteConnector("conn_good")
            assertTrue(vm.uiState.value.connectors.isEmpty())
        } finally {
            store.clear()
        }
    }
}
