package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.ConnectorClient
import com.example.model.ChatMessage
import com.example.model.ConnectorDiagnosticReport
import com.example.model.ConnectorDiagnosticStep
import com.example.model.ConnectorKind
import com.example.model.ConnectorPromptProtocol
import com.example.model.ConnectorSecurity
import com.example.model.ConnectorToolCardData
import com.example.model.ConnectorToolSchema
import com.example.model.DiagnosticStepStatus
import com.example.model.GoogleWorkspaceStatus
import com.example.model.MessageSender
import com.example.model.PendingConnectorCallPrompt
import com.example.model.WebSearchResult
import com.example.model.WebSearchState
import com.example.model.YunaConnector
import com.example.model.YunaUiState
import com.example.ui.components.ConnectorApprovalDialog
import com.example.ui.components.ConnectorsManagerSection
import com.example.ui.components.YunaChatPanel
import com.example.ui.components.YunaConnectorDiagnosticsScreen
import com.example.ui.components.YunaSettingsSheet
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
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
    fun chatPlusMenu_connectorsTileOpensTools() {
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
        composeRule.onNodeWithTag("plus_connectors").assertIsDisplayed().performClick()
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

    @Test
    fun connectorClient_handlesMultiLineCrlfSseAndSkipsTrailingNotifications() {
        val client = ConnectorClient()
        val sse = "event: message\r\n" +
            "data: {\"jsonrpc\":\"2.0\",\"id\":2,\r\n" +
            "data: \"result\":{\"tools\":[{\"name\":\"ask_wiki\",\"description\":\"Query wiki\"}]}}\r\n\r\n" +
            "event: message\r\n" +
            "data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/message\",\"params\":{\"level\":\"info\"}}\r\n\r\n"
        val rpc = client.extractJsonRpcObjectFromBody(sse, expectedId = 2)
        assertNotNull(rpc)
        assertEquals(2, rpc?.optInt("id"))
        val tools = client.parseMcpToolsListJson(rpc.toString())
        assertEquals(1, tools.size)
        assertEquals("ask_wiki", tools.first().name)
    }

    @Test
    fun connectorClient_endToEndMcpSessionPaginationRedirectAndRetry() = runBlocking {
        val initCount = AtomicInteger(0)
        val toolCallCount = AtomicInteger(0)
        val expireNextSession = AtomicBoolean(false)
        val currentSessionId = arrayOf("sess_1")
        val seenProtocols = mutableListOf<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port

        server.createContext("/old-mcp") { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:$port/mcp")
            exchange.sendResponseHeaders(308, -1)
            exchange.close()
        }

        server.createContext("/auth-fail") { exchange ->
            val errBytes = """{"error":{"message":"missing Authorization header"}}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(401, errBytes.size.toLong())
            exchange.responseBody.use { it.write(errBytes) }
        }

        server.createContext("/mcp") { exchange ->
            val body = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val reqJson = JSONObject(body)
            val method = reqJson.optString("method")
            val id = reqJson.optInt("id", -1)
            val sessionHeader = exchange.requestHeaders.getFirst("Mcp-Session-Id")
            val protoHeader = exchange.requestHeaders.getFirst("MCP-Protocol-Version")
            if (!protoHeader.isNullOrBlank()) seenProtocols.add(protoHeader)

            when (method) {
                "initialize" -> {
                    val count = initCount.incrementAndGet()
                    val newSid = "sess_$count"
                    currentSessionId[0] = newSid
                    val resp = JSONObject()
                        .put("jsonrpc", "2.0")
                        .put("id", id)
                        .put(
                            "result",
                            JSONObject()
                                .put("protocolVersion", ConnectorClient.LATEST_MCP_PROTOCOL_VERSION)
                                .put("capabilities", JSONObject().put("tools", JSONObject()))
                        )
                        .toString()
                    val bytes = resp.toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.responseHeaders.add("Mcp-Session-Id", newSid)
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "notifications/initialized" -> {
                    exchange.sendResponseHeaders(202, -1)
                    exchange.close()
                }
                "tools/list" -> {
                    val cursor = reqJson.optJSONObject("params")?.optString("cursor").orEmpty()
                    val sse = if (cursor.isBlank()) {
                        "event: message\r\n" +
                            "data: {\"jsonrpc\":\"2.0\",\"id\":$id,\"result\":{\"tools\":[{\"name\":\"search_docs\",\"description\":\"Search docs\",\"inputSchema\":{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"}},\"required\":[\"query\"]}}],\"nextCursor\":\"page2\"}}\r\n\r\n"
                    } else {
                        "event: message\r\n" +
                            "data: {\"jsonrpc\":\"2.0\",\"id\":$id,\"result\":{\"tools\":[{\"name\":\"get_doc\",\"description\":\"Get doc\"}]}}\r\n\r\n" +
                            "event: message\r\n" +
                            "data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\",\"params\":{\"progress\":1}}\r\n\r\n"
                    }
                    val bytes = sse.toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "text/event-stream")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "tools/call" -> {
                    toolCallCount.incrementAndGet()
                    if (expireNextSession.compareAndSet(true, false) || sessionHeader != currentSessionId[0]) {
                        val bytes = """{"error":"session expired"}""".toByteArray(Charsets.UTF_8)
                        exchange.responseHeaders.add("Content-Type", "application/json")
                        exchange.sendResponseHeaders(404, bytes.size.toLong())
                        exchange.responseBody.use { it.write(bytes) }
                        return@createContext
                    }
                    val q = reqJson.optJSONObject("params")?.optJSONObject("arguments")?.optString("query").orEmpty()
                    val resp = JSONObject()
                        .put("jsonrpc", "2.0")
                        .put("id", id)
                        .put(
                            "result",
                            JSONObject().put(
                                "content",
                                org.json.JSONArray().put(
                                    JSONObject().put("type", "text").put("text", "Found docs for: $q")
                                )
                            )
                        )
                        .toString()
                    val bytes = resp.toByteArray(Charsets.UTF_8)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                else -> {
                    exchange.sendResponseHeaders(400, -1)
                    exchange.close()
                }
            }
        }

        server.start()
        try {
            val client = ConnectorClient(allowInsecureLocalForTests = true)
            val connector = YunaConnector(
                id = "conn_local",
                name = "Local MCP",
                kind = ConnectorKind.MCP_REMOTE,
                endpointUrl = "http://127.0.0.1:$port/old-mcp"
            )

            // 1) Discovery follows 308 redirect, negotiates 2025-03-26, accepts 202 notification, paginates SSE tools/list
            val toolsRes = client.discoverConnector(connector, token = null)
            assertTrue("Expected discover success, got: ${toolsRes.exceptionOrNull()}", toolsRes.isSuccess)
            val tools = toolsRes.getOrThrow()
            assertEquals(listOf("search_docs", "get_doc"), tools.map { it.name })
            assertEquals(1, initCount.get())
            assertTrue(seenProtocols.contains(ConnectorClient.LATEST_MCP_PROTOCOL_VERSION))

            // 2) Calling tool reuses cached session (initCount stays 1!)
            val call1 = client.callTool(connector, token = null, "search_docs", """{"query":"compose"}""")
            assertTrue("Expected call1 success, got: ${call1.exceptionOrNull()}", call1.isSuccess)
            assertEquals("Found docs for: compose", call1.getOrThrow().outputText)
            assertEquals(1, initCount.get())

            // 3) Expired session (HTTP 404) automatically re-initializes once and succeeds
            expireNextSession.set(true)
            val call2 = client.callTool(connector, token = null, "search_docs", """{"query":"litert"}""")
            assertTrue("Expected retry success, got: ${call2.exceptionOrNull()}", call2.isSuccess)
            assertEquals("Found docs for: litert", call2.getOrThrow().outputText)
            assertEquals(2, initCount.get())

            // 4) Clear human-readable error detail extracted on 401
            val failConn = connector.copy(id = "conn_fail", endpointUrl = "http://127.0.0.1:$port/auth-fail")
            val failRes = client.discoverConnector(failConn, token = "super-secret-tok")
            assertTrue(failRes.isFailure)
            val errMsg = failRes.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected 401 detail in: $errMsg", errMsg.contains("401") && errMsg.contains("Authorization"))
            assertFalse("Token must never leak in error", errMsg.contains("super-secret-tok"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun connectorToolResultCard_expandsOutputShowsSourceAndRetries() {
        var retriedCard: ConnectorToolCardData? = null
        val card = ConnectorToolCardData(
            connectorId = "conn_docs",
            connectorName = "Docs MCP",
            toolName = "search_docs",
            argumentsJson = """{"query":"litert"}""",
            sourceUrl = "https://docs.example.com/search?q=litert",
            outputText = "Result line 1: LiteRT-LM setup guide.",
            isError = false
        )
        val msg = ChatMessage(
            id = "msg_conn_1",
            sender = MessageSender.YUNA,
            text = "Here is what I found.",
            connectorCard = card
        )

        composeRule.setContent {
            YunaTheme {
                YunaChatPanel(
                    state = YunaUiState(
                        chatExpanded = true,
                        messages = listOf(msg)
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
                    onCloseGame = {},
                    onRetryConnectorTool = { retriedCard = it }
                )
            }
        }

        // Starts collapsed
        composeRule.onNodeWithTag("connector_card_msg_conn_1").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_card_output_msg_conn_1").assertDoesNotExist()

        // Expand and inspect output, source pill, and Retry button
        composeRule.onNodeWithTag("connector_card_toggle_msg_conn_1").performClick()
        composeRule.onNodeWithTag("connector_card_output_msg_conn_1").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_card_source_msg_conn_1").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_card_retry_msg_conn_1").assertIsDisplayed().performClick()

        assertEquals(card, retriedCard)
    }

    @Test
    fun connectorClient_runConnectorDiagnostic_measuresLatencyAndVerifiesLivePayload(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        server.createContext("/mcp") { exchange ->
            val reqBody = exchange.requestBody.bufferedReader().readText()
            val req = JSONObject(reqBody)
            when (req.optString("method")) {
                "initialize" -> {
                    exchange.responseHeaders.add("Mcp-Session-Id", "diag-sess-99")
                    val res = """{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-03-26","capabilities":{"tools":{}}}}"""
                    val bytes = res.toByteArray()
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "notifications/initialized" -> {
                    exchange.sendResponseHeaders(204, -1)
                    exchange.close()
                }
                "tools/list" -> {
                    val res = """{"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"echo_ping","description":"Ping tool","inputSchema":{"type":"object","properties":{"query":{"type":"string"}}}}]}}"""
                    val bytes = res.toByteArray()
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                "tools/call" -> {
                    val q = req.optJSONObject("params")?.optJSONObject("arguments")?.optString("query").orEmpty()
                    val res = """{"jsonrpc":"2.0","id":3,"result":{"content":[{"type":"text","text":"pong:$q"}]}}"""
                    val bytes = res.toByteArray()
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                }
                else -> exchange.sendResponseHeaders(404, -1)
            }
        }
        server.createContext("/fail") { exchange ->
            val bytes = """{"error":"service unavailable"}""".toByteArray()
            exchange.sendResponseHeaders(503, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val client = ConnectorClient(allowInsecureLocalForTests = true)
            val mcpConn = YunaConnector(
                id = "conn_diag",
                name = "Echo MCP",
                kind = ConnectorKind.MCP_REMOTE,
                endpointUrl = "http://127.0.0.1:$port/mcp"
            )
            val report = client.runConnectorDiagnostic(
                connector = mcpConn,
                token = "secret-diag-tok",
                probeToolName = "echo_ping",
                probeArgumentsJson = """{"query":"healthcheck"}"""
            )
            assertTrue("Expected diagnostic pass, got: ${report.summary}", report.success)
            assertTrue(report.totalLatencyMs >= 1L)
            assertNotNull(report.initLatencyMs)
            assertNotNull(report.listLatencyMs)
            assertNotNull(report.callLatencyMs)
            assertEquals(200, report.httpStatus)
            assertEquals("2025-03-26", report.negotiatedProtocol)
            assertTrue(report.sessionIdPresent)
            assertEquals(1, report.discoveredToolCount)
            assertTrue(report.requestPayloadPreview.contains("echo_ping"))
            assertTrue(report.requestPayloadPreview.contains("healthcheck"))
            assertTrue(report.responsePayloadPreview.contains("pong:healthcheck"))
            assertFalse(report.requestPayloadPreview.contains("secret-diag-tok"))
            assertFalse(report.responsePayloadPreview.contains("secret-diag-tok"))
            assertEquals(4, report.steps.size)
            assertTrue(report.steps.all { it.status == DiagnosticStepStatus.PASS })

            // Verify 503 failure produces structured error report without throwing
            val failConn = mcpConn.copy(id = "conn_fail_diag", endpointUrl = "http://127.0.0.1:$port/fail")
            val failReport = client.runConnectorDiagnostic(failConn, token = "secret-diag-tok")
            assertFalse(failReport.success)
            assertEquals(503, failReport.httpStatus)
            assertTrue(failReport.summary.contains("503"))
            assertFalse(failReport.summary.contains("secret-diag-tok"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun connectorDiagnosticsScreen_displaysLatencyStepsPayloadAndTriggersLiveTest() {
        var ranConnectorId: String? = null
        var ranToolName: String? = null
        var ranArgs: String? = null
        var ranAll = false

        val connector = YunaConnector(
            id = "conn_wiki",
            name = "DeepWiki MCP",
            kind = ConnectorKind.MCP_REMOTE,
            endpointUrl = "https://mcp.deepwiki.com/mcp",
            discoveredTools = listOf(
                ConnectorToolSchema(
                    name = "ask_question",
                    description = "Ask about a repo",
                    inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}"""
                )
            )
        )
        val report = ConnectorDiagnosticReport(
            connectorId = "conn_wiki",
            connectorName = "DeepWiki MCP",
            connectorKind = ConnectorKind.MCP_REMOTE,
            endpointHost = "mcp.deepwiki.com",
            testedAtMs = 1_700_000_000_000L,
            totalLatencyMs = 148L,
            initLatencyMs = 52L,
            listLatencyMs = 44L,
            callLatencyMs = 50L,
            httpStatus = 200,
            negotiatedProtocol = "2025-03-26",
            sessionIdPresent = true,
            discoveredToolCount = 1,
            requestPayloadPreview = """{"method":"tools/call","params":{"name":"ask_question"}}""",
            responsePayloadPreview = """{"result":{"content":[{"type":"text","text":"Live MCP ok"}]}}""",
            steps = listOf(
                ConnectorDiagnosticStep("Endpoint & DNS", "HTTPS verified", 2L, status = DiagnosticStepStatus.PASS),
                ConnectorDiagnosticStep("MCP initialize", "Protocol 2025-03-26", 52L, 200, DiagnosticStepStatus.PASS),
                ConnectorDiagnosticStep("MCP tools/list", "Discovered 1 tool(s)", 44L, 200, DiagnosticStepStatus.PASS),
                ConnectorDiagnosticStep("Live payload (ask_question)", "Verified live JSON-RPC", 50L, 200, DiagnosticStepStatus.PASS)
            ),
            success = true,
            summary = "Verified MCP + ask_question in 148 ms"
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaConnectorDiagnosticsScreen(
                    connectors = listOf(connector),
                    reports = mapOf("conn_wiki" to report),
                    runningConnectorId = null,
                    runningAll = false,
                    isPrivateOrOffline = false,
                    onRunDiagnostic = { id, tool, args ->
                        ranConnectorId = id
                        ranToolName = tool
                        ranArgs = args
                    },
                    onRunAllDiagnostics = { ranAll = true },
                    onSaveConnector = { _, _, _ -> },
                    onToggleConnector = { _, _ -> },
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("connector_diagnostics_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_diag_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_diag_latency_conn_wiki").assertIsDisplayed()
        composeRule.onNodeWithText("148 ms").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_diag_steps_conn_wiki").assertIsDisplayed()
        composeRule.onNodeWithTag("connector_diag_payload_conn_wiki").assertIsDisplayed()
        composeRule.onNodeWithText("Live MCP ok", substring = true).assertIsDisplayed()

        // Switch payload inspector tab to Request
        composeRule.onNodeWithTag("connector_diag_tab_req_conn_wiki").performClick()
        composeRule.onNodeWithText("tools/call", substring = true).assertIsDisplayed()

        // Open Live Payload Verifier, enter custom JSON payload, and trigger live send
        composeRule.onNodeWithTag("connector_diag_verify_conn_wiki").performClick()
        composeRule.onNodeWithTag("connector_diag_args_conn_wiki")
            .performTextReplacement("""{"query":"compose"}""")
        composeRule.onNodeWithTag("connector_diag_send_conn_wiki").performClick()
        assertEquals("conn_wiki", ranConnectorId)
        assertEquals("ask_question", ranToolName)
        assertEquals("""{"query":"compose"}""", ranArgs)

        // Trigger Test All
        composeRule.onNodeWithTag("connector_diag_test_all").performClick()
        assertTrue(ranAll)
    }

    @Test
    fun settingsHub_exposesAndSearchesMcpConnectorDiagnostics() {
        var openedDiagCount = 0
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaSettingsSheet(
                    state = YunaUiState(
                        connectors = listOf(
                            YunaConnector(
                                id = "c1",
                                name = "Docs MCP",
                                endpointUrl = "https://docs.example.com/mcp"
                            )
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
                    onOpenConnectorDiagnostics = { openedDiagCount++ },
                    onClearChat = {},
                    onForgetMe = {}
                )
            }
        }

        // Row present in Tools & System section of Settings hub
        composeRule.onNodeWithTag("settings_open_connector_diagnostics")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, openedDiagCount)

        // Also discoverable via Settings search bar
        composeRule.onNodeWithTag("settings_search_input").performTextReplacement("latency")
        composeRule.onNodeWithTag("settings_search_result_connector_diagnostics")
            .assertIsDisplayed()
            .performClick()
        assertEquals(2, openedDiagCount)
    }
}
