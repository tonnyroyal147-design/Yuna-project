package com.example.data

import com.example.model.AiUrlValidator
import com.example.model.ConnectorCallResult
import com.example.model.ConnectorDiagnosticReport
import com.example.model.ConnectorDiagnosticStep
import com.example.model.ConnectorKind
import com.example.model.ConnectorSecurity
import com.example.model.ConnectorToolSchema
import com.example.model.DiagnosticStepStatus
import com.example.model.WebSearchResult
import com.example.model.YunaConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Executes real HTTPS calls for Yuna Connectors:
 * - Remote MCP Servers (Streamable HTTP JSON-RPC 2.0: initialize with protocol negotiation,
 *   notifications/initialized, Mcp-Session-Id caching, paginated tools/list, tools/call;
 *   supports JSON and multi-line CRLF/LF SSE responses)
 * - Web Search / Reference APIs (used directly inside Tools > Web and chat)
 * - HTTPS REST APIs / Webhooks
 *
 * Security safeguards:
 * - HTTPS only, public IPs only (SSRF & redirect hop re-validation)
 * - Auth headers stripped automatically if a redirect switches hosts
 * - Auth tokens injected strictly at request time from Android Keystore
 * - Response bodies capped and error strings sanitized so tokens never appear in logs or UI
 */
class ConnectorClient internal constructor(
    private val allowInsecureLocalForTests: Boolean
) {
    constructor() : this(allowInsecureLocalForTests = false)

    private data class CachedSession(
        val sessionId: String?,
        val protocolVersion: String
    )

    private val sessionCache = ConcurrentHashMap<String, CachedSession>()

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 18_000
        private const val MAX_RESPONSE_BYTES = 512 * 1024
        private const val MAX_REDIRECTS = 3
        private const val MAX_TOOL_PAGES = 5
        private const val MAX_DISCOVERED_TOOLS = 100
        const val LATEST_MCP_PROTOCOL_VERSION = "2025-03-26"
        const val FALLBACK_MCP_PROTOCOL_VERSION = "2024-11-05"
    }

    fun clearSession(connectorId: String) {
        val prefix = "$connectorId|"
        sessionCache.keys.filter { it.startsWith(prefix) }.forEach { sessionCache.remove(it) }
    }

    private fun validateEndpoint(url: String): String =
        if (allowInsecureLocalForTests) {
            url.trim()
        } else {
            val safeUrl = ConnectorSecurity.validateHttpsEndpoint(url).getOrThrow()
            ConnectorSecurity.resolveAndVerifyPublicHost(URL(safeUrl)).getOrThrow()
            safeUrl
        }

    private fun verifyHostIfNeeded(url: URL) {
        if (!allowInsecureLocalForTests) {
            ConnectorSecurity.resolveAndVerifyPublicHost(url).getOrThrow()
        }
    }

    suspend fun discoverConnector(
        connector: YunaConnector,
        token: String?
    ): Result<List<ConnectorToolSchema>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = validateEndpoint(connector.endpointUrl)

            when (connector.kind) {
                ConnectorKind.MCP_REMOTE -> {
                    clearSession(connector.id)
                    discoverMcpTools(safeUrl, connector, token)
                }
                ConnectorKind.WEB_ENDPOINT -> {
                    val testUrl = buildQueryUrl(safeUrl, "hello")
                    val resp = executeHttp(
                        urlString = testUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    if (resp.code !in 200..299) {
                        error(formatHttpError("Web connector", resp.code, resp.body))
                    }
                    listOf(
                        ConnectorToolSchema(
                            name = "web_search",
                            description = connector.description.ifBlank { "Search ${connector.name} live web source" },
                            inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
                            enabled = true
                        )
                    )
                }
                ConnectorKind.REST_WEBHOOK -> {
                    var resp = executeHttp(
                        urlString = safeUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    if (resp.code == 405) {
                        resp = executeHttp(
                            urlString = safeUrl,
                            method = "OPTIONS",
                            connector = connector,
                            token = token,
                            jsonBody = null,
                            extraHeaders = emptyMap()
                        )
                    }
                    if (resp.code !in 200..299 && resp.code != 405) {
                        error(formatHttpError("Endpoint", resp.code, resp.body))
                    }
                    val maybeTools = parseMcpToolsListJson(resp.body)
                    if (maybeTools.isNotEmpty()) {
                        maybeTools
                    } else {
                        listOf(
                            ConnectorToolSchema(
                                name = "call_endpoint",
                                description = connector.description.ifBlank { "Send HTTPS request to ${connector.name}" },
                                inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}}}""",
                                enabled = true
                            )
                        )
                    }
                }
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(IllegalStateException(AiUrlValidator.sanitizeErrorText(err.message, token)))
            }
        )
    }

    suspend fun callTool(
        connector: YunaConnector,
        token: String?,
        toolName: String,
        argumentsJson: String
    ): Result<ConnectorCallResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = validateEndpoint(connector.endpointUrl)
            val argsObj = parseArgsObject(argumentsJson)

            when (connector.kind) {
                ConnectorKind.MCP_REMOTE -> callMcpToolWithSessionRetry(
                    safeUrl = safeUrl,
                    connector = connector,
                    token = token,
                    toolName = toolName,
                    argsObj = argsObj
                )
                ConnectorKind.WEB_ENDPOINT -> {
                    val query = argsObj.optString("query")
                        .ifBlank { argsObj.optString("q") }
                        .ifBlank { argumentsJson.trim() }
                    val targetUrl = buildQueryUrl(safeUrl, query)
                    val resp = executeHttp(
                        urlString = targetUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    if (resp.code !in 200..299) {
                        error(formatHttpError("Web connector", resp.code, resp.body))
                    }
                    val hits = parseWebConnectorSearchResults(connector.name, targetUrl, resp.body, maxResults = 6)
                    val formatted = if (hits.isNotEmpty()) {
                        hits.joinToString("\n") { hit ->
                            "- ${hit.title} (${hit.url}): ${hit.snippet}"
                        }
                    } else {
                        ConnectorSecurity.sanitizeExternalText(resp.body, maxChars = 10_000)
                    }
                    ConnectorCallResult(
                        connectorName = connector.name,
                        toolName = toolName,
                        outputText = formatted,
                        sourceUrl = targetUrl
                    )
                }
                ConnectorKind.REST_WEBHOOK -> {
                    val resp = executeHttp(
                        urlString = safeUrl,
                        method = "POST",
                        connector = connector,
                        token = token,
                        jsonBody = argsObj.toString(),
                        extraHeaders = emptyMap()
                    )
                    if (resp.code !in 200..299) {
                        error(formatHttpError("API endpoint", resp.code, resp.body))
                    }
                    ConnectorCallResult(
                        connectorName = connector.name,
                        toolName = toolName,
                        outputText = ConnectorSecurity.sanitizeExternalText(resp.body, maxChars = 10_000),
                        sourceUrl = safeUrl
                    )
                }
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(IllegalStateException(AiUrlValidator.sanitizeErrorText(err.message, token)))
            }
        )
    }

    suspend fun searchWebConnector(
        connector: YunaConnector,
        token: String?,
        query: String,
        maxResults: Int = 4
    ): Result<List<WebSearchResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = validateEndpoint(connector.endpointUrl)

            when (connector.kind) {
                ConnectorKind.WEB_ENDPOINT -> {
                    val targetUrl = buildQueryUrl(safeUrl, query)
                    val resp = executeHttp(
                        urlString = targetUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    if (resp.code !in 200..299) {
                        error(formatHttpError(connector.name, resp.code, resp.body))
                    }
                    parseWebConnectorSearchResults(connector.name, targetUrl, resp.body, maxResults)
                }
                ConnectorKind.MCP_REMOTE -> {
                    val preferredTool = connector.activeToolsForChat().firstOrNull { t ->
                        val n = t.name.lowercase()
                        n.contains("search") || n.contains("web") || n.contains("find") || n.contains("query")
                    } ?: connector.activeToolsForChat().firstOrNull()
                        ?: return@runCatching emptyList()
                    val args = JSONObject().put("query", query).toString()
                    val callRes = callTool(connector, token, preferredTool.name, args).getOrThrow()
                    if (callRes.outputText.isBlank()) {
                        emptyList()
                    } else {
                        listOf(
                            WebSearchResult(
                                title = "${connector.name} · ${preferredTool.name}",
                                snippet = callRes.outputText.take(260),
                                url = connector.endpointUrl,
                                sourceLabel = "Connector: ${connector.name}"
                            )
                        )
                    }
                }
                ConnectorKind.REST_WEBHOOK -> emptyList()
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(IllegalStateException(AiUrlValidator.sanitizeErrorText(err.message, token)))
            }
        )
    }

    suspend fun runConnectorDiagnostic(
        connector: YunaConnector,
        token: String?,
        probeToolName: String? = null,
        probeArgumentsJson: String = """{"query":"ping"}"""
    ): ConnectorDiagnosticReport = withContext(Dispatchers.IO) {
        val startedNs = System.nanoTime()
        val testedAtMs = System.currentTimeMillis()
        val steps = mutableListOf<ConnectorDiagnosticStep>()
        var initLatencyMs: Long? = null
        var listLatencyMs: Long? = null
        var callLatencyMs: Long? = null
        var lastHttpStatus: Int? = null
        var negotiatedProtocol = ""
        var sessionIdPresent = false
        var discoveredTools: List<ConnectorToolSchema> = emptyList()
        var reqPreview = ""
        var respPreview = ""

        fun elapsedSince(markNs: Long): Long =
            ((System.nanoTime() - markNs) / 1_000_000L).coerceAtLeast(1L)

        fun formatPayload(raw: String): String {
            val cleaned = ConnectorSecurity.sanitizeExternalText(
                AiUrlValidator.sanitizeErrorText(raw, token),
                maxChars = 2400
            )
            val pretty = runCatching { JSONObject(cleaned).toString(2) }.getOrNull()
            return (pretty ?: cleaned).take(2400)
        }

        val dnsStartNs = System.nanoTime()
        val safeUrl = runCatching { validateEndpoint(connector.endpointUrl) }.getOrElse { err ->
            val dnsMs = elapsedSince(dnsStartNs)
            val msg = AiUrlValidator.sanitizeErrorText(err.message ?: "Endpoint validation failed.", token)
            steps += ConnectorDiagnosticStep(
                name = "Endpoint & DNS",
                detail = msg,
                latencyMs = dnsMs,
                status = DiagnosticStepStatus.FAIL
            )
            return@withContext ConnectorDiagnosticReport(
                connectorId = connector.id,
                connectorName = connector.name,
                connectorKind = connector.kind,
                endpointHost = connector.hostLabel(),
                testedAtMs = testedAtMs,
                totalLatencyMs = elapsedSince(startedNs),
                steps = steps,
                success = false,
                summary = msg
            )
        }
        steps += ConnectorDiagnosticStep(
            name = "Endpoint & DNS",
            detail = "HTTPS & public host verified (${connector.hostLabel()})",
            latencyMs = elapsedSince(dnsStartNs),
            status = DiagnosticStepStatus.PASS
        )

        val cleanTool = probeToolName?.trim()?.takeIf { it.isNotBlank() }
        val argsObj = parseArgsObject(probeArgumentsJson)

        val outcome = runCatching {
            when (connector.kind) {
                ConnectorKind.MCP_REMOTE -> {
                    clearSession(connector.id)
                    val initStartNs = System.nanoTime()
                    val initReqJson = buildInitializeJson(LATEST_MCP_PROTOCOL_VERSION)
                    var initResp = executeHttp(
                        urlString = safeUrl,
                        method = "POST",
                        connector = connector,
                        token = token,
                        jsonBody = initReqJson,
                        extraHeaders = emptyMap()
                    )
                    if (initResp.code == 400 && initResp.body.contains("protocol", ignoreCase = true)) {
                        initResp = executeHttp(
                            urlString = safeUrl,
                            method = "POST",
                            connector = connector,
                            token = token,
                            jsonBody = buildInitializeJson(FALLBACK_MCP_PROTOCOL_VERSION),
                            extraHeaders = emptyMap()
                        )
                    }
                    initLatencyMs = elapsedSince(initStartNs)
                    lastHttpStatus = initResp.code
                    reqPreview = formatPayload(initReqJson)
                    respPreview = formatPayload(initResp.body)

                    val session: CachedSession
                    if (initResp.code == 404 || initResp.code == 405) {
                        negotiatedProtocol = LATEST_MCP_PROTOCOL_VERSION
                        session = CachedSession(sessionId = null, protocolVersion = negotiatedProtocol)
                        steps += ConnectorDiagnosticStep(
                            name = "MCP initialize",
                            detail = "Stateless mode (HTTP ${initResp.code}) — proceeding to tools/list",
                            latencyMs = initLatencyMs!!,
                            httpStatus = initResp.code,
                            status = DiagnosticStepStatus.WARN
                        )
                    } else if (initResp.code !in 200..299) {
                        val errMsg = formatHttpError("MCP initialize", initResp.code, initResp.body)
                        steps += ConnectorDiagnosticStep(
                            name = "MCP initialize",
                            detail = errMsg,
                            latencyMs = initLatencyMs!!,
                            httpStatus = initResp.code,
                            status = DiagnosticStepStatus.FAIL
                        )
                        error(errMsg)
                    } else {
                        val initRpc = extractJsonRpcObjectFromBody(initResp.body, expectedId = 1)
                        negotiatedProtocol = initRpc?.optJSONObject("result")
                            ?.optString("protocolVersion")
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?: LATEST_MCP_PROTOCOL_VERSION
                        sessionIdPresent = !initResp.sessionId.isNullOrBlank()
                        session = CachedSession(initResp.sessionId, negotiatedProtocol)
                        sessionCache[sessionKey(connector, safeUrl)] = session
                        runCatching {
                            val notif = JSONObject().apply {
                                put("jsonrpc", "2.0")
                                put("method", "notifications/initialized")
                            }.toString()
                            executeHttp(
                                initResp.finalUrl.ifBlank { safeUrl },
                                "POST",
                                connector,
                                token,
                                notif,
                                sessionHeaders(session)
                            )
                        }
                        steps += ConnectorDiagnosticStep(
                            name = "MCP initialize",
                            detail = "Protocol $negotiatedProtocol" +
                                if (sessionIdPresent) " • Session ID issued" else " • Stateless session",
                            latencyMs = initLatencyMs!!,
                            httpStatus = initResp.code,
                            status = DiagnosticStepStatus.PASS
                        )
                    }

                    // Step 2: tools/list
                    val listStartNs = System.nanoTime()
                    val headers = sessionHeaders(session)
                    val listReqJson = JSONObject().apply {
                        put("jsonrpc", "2.0")
                        put("id", 2)
                        put("method", "tools/list")
                        put("params", JSONObject())
                    }.toString()
                    val listResp = executeHttp(
                        urlString = safeUrl,
                        method = "POST",
                        connector = connector,
                        token = token,
                        jsonBody = listReqJson,
                        extraHeaders = headers
                    )
                    listLatencyMs = elapsedSince(listStartNs)
                    lastHttpStatus = listResp.code
                    reqPreview = formatPayload(listReqJson)
                    respPreview = formatPayload(listResp.body)

                    if (listResp.code !in 200..299) {
                        val errMsg = formatHttpError("MCP tools/list", listResp.code, listResp.body)
                        steps += ConnectorDiagnosticStep(
                            name = "MCP tools/list",
                            detail = errMsg,
                            latencyMs = listLatencyMs!!,
                            httpStatus = listResp.code,
                            status = DiagnosticStepStatus.FAIL
                        )
                        error(errMsg)
                    }
                    val listRpc = extractJsonRpcObjectFromBody(listResp.body, expectedId = 2)
                        ?: run {
                            val msg = "tools/list returned a non-JSON response."
                            steps += ConnectorDiagnosticStep(
                                name = "MCP tools/list",
                                detail = msg,
                                latencyMs = listLatencyMs!!,
                                httpStatus = listResp.code,
                                status = DiagnosticStepStatus.FAIL
                            )
                            error(msg)
                        }
                    if (listRpc.has("error") && !listRpc.isNull("error")) {
                        val msg = listRpc.optJSONObject("error")?.optString("message").orEmpty()
                            .ifBlank { "MCP tools/list returned an error." }
                        steps += ConnectorDiagnosticStep(
                            name = "MCP tools/list",
                            detail = msg,
                            latencyMs = listLatencyMs!!,
                            httpStatus = listResp.code,
                            status = DiagnosticStepStatus.FAIL
                        )
                        error(msg)
                    }
                    discoveredTools = parseMcpToolsListJson(listRpc.toString())
                    steps += ConnectorDiagnosticStep(
                        name = "MCP tools/list",
                        detail = "Discovered ${discoveredTools.size} tool(s)",
                        latencyMs = listLatencyMs!!,
                        httpStatus = listResp.code,
                        status = DiagnosticStepStatus.PASS
                    )

                    // Step 3: Live tools/call payload verification (when requested)
                    if (cleanTool != null) {
                        val callStartNs = System.nanoTime()
                        val rpcReq = JSONObject().apply {
                            put("jsonrpc", "2.0")
                            put("id", 3)
                            put("method", "tools/call")
                            put(
                                "params",
                                JSONObject().apply {
                                    put("name", cleanTool)
                                    put("arguments", argsObj)
                                }
                            )
                        }.toString()
                        val callResp = executeHttp(
                            urlString = safeUrl,
                            method = "POST",
                            connector = connector,
                            token = token,
                            jsonBody = rpcReq,
                            extraHeaders = headers
                        )
                        callLatencyMs = elapsedSince(callStartNs)
                        lastHttpStatus = callResp.code
                        reqPreview = formatPayload(rpcReq)
                        respPreview = formatPayload(callResp.body)

                        if (callResp.code !in 200..299) {
                            val errMsg = formatHttpError("MCP tools/call", callResp.code, callResp.body)
                            steps += ConnectorDiagnosticStep(
                                name = "Live payload ($cleanTool)",
                                detail = errMsg,
                                latencyMs = callLatencyMs!!,
                                httpStatus = callResp.code,
                                status = DiagnosticStepStatus.FAIL
                            )
                            error(errMsg)
                        }
                        val callRpc = extractJsonRpcObjectFromBody(callResp.body, expectedId = 3)
                            ?: run {
                                val msg = "tools/call returned a non-JSON response."
                                steps += ConnectorDiagnosticStep(
                                    name = "Live payload ($cleanTool)",
                                    detail = msg,
                                    latencyMs = callLatencyMs!!,
                                    httpStatus = callResp.code,
                                    status = DiagnosticStepStatus.FAIL
                                )
                                error(msg)
                            }
                        if (callRpc.has("error") && !callRpc.isNull("error")) {
                            val msg = callRpc.optJSONObject("error")?.optString("message").orEmpty()
                                .ifBlank { "MCP tools/call returned JSON-RPC error." }
                            steps += ConnectorDiagnosticStep(
                                name = "Live payload ($cleanTool)",
                                detail = msg,
                                latencyMs = callLatencyMs!!,
                                httpStatus = callResp.code,
                                status = DiagnosticStepStatus.FAIL
                            )
                            error(msg)
                        }
                        val parsedOut = parseMcpCallResultText(callRpc)
                        val isToolErr = callRpc.optJSONObject("result")?.optBoolean("isError", false) == true
                        steps += ConnectorDiagnosticStep(
                            name = "Live payload ($cleanTool)",
                            detail = if (isToolErr) {
                                "Tool returned error payload (${parsedOut.take(80)})"
                            } else {
                                "Verified live JSON-RPC exchange (${callResp.body.length} bytes)"
                            },
                            latencyMs = callLatencyMs!!,
                            httpStatus = callResp.code,
                            status = if (isToolErr) DiagnosticStepStatus.WARN else DiagnosticStepStatus.PASS
                        )
                        if (isToolErr) {
                            error(parsedOut.ifBlank { "Tool returned isError=true." })
                        }
                        "Verified MCP + $cleanTool in ${elapsedSince(startedNs)} ms"
                    } else {
                        "MCP ready · ${discoveredTools.size} tool(s) in ${elapsedSince(startedNs)} ms"
                    }
                }

                ConnectorKind.WEB_ENDPOINT -> {
                    val query = argsObj.optString("query")
                        .ifBlank { argsObj.optString("q") }
                        .ifBlank { "hello" }
                    val testUrl = buildQueryUrl(safeUrl, query)
                    val callStartNs = System.nanoTime()
                    val resp = executeHttp(
                        urlString = testUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    callLatencyMs = elapsedSince(callStartNs)
                    lastHttpStatus = resp.code
                    reqPreview = "GET ${AiUrlValidator.sanitizeErrorText(testUrl, token)}"
                    respPreview = formatPayload(resp.body)
                    if (resp.code !in 200..299) {
                        val errMsg = formatHttpError("Web endpoint", resp.code, resp.body)
                        steps += ConnectorDiagnosticStep(
                            name = "Live GET probe",
                            detail = errMsg,
                            latencyMs = callLatencyMs!!,
                            httpStatus = resp.code,
                            status = DiagnosticStepStatus.FAIL
                        )
                        error(errMsg)
                    }
                    val hits = parseWebConnectorSearchResults(connector.name, testUrl, resp.body, maxResults = 6)
                    discoveredTools = listOf(
                        ConnectorToolSchema(
                            name = "web_search",
                            description = connector.description.ifBlank { "Search ${connector.name} live web source" },
                            inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
                            enabled = true
                        )
                    )
                    steps += ConnectorDiagnosticStep(
                        name = "Live GET probe",
                        detail = "HTTP ${resp.code} · ${hits.size} parsed item(s)",
                        latencyMs = callLatencyMs!!,
                        httpStatus = resp.code,
                        status = DiagnosticStepStatus.PASS
                    )
                    "Web endpoint OK (${resp.code}) in ${elapsedSince(startedNs)} ms"
                }

                ConnectorKind.REST_WEBHOOK -> {
                    val pingStartNs = System.nanoTime()
                    var pingResp = executeHttp(
                        urlString = safeUrl,
                        method = "GET",
                        connector = connector,
                        token = token,
                        jsonBody = null,
                        extraHeaders = emptyMap()
                    )
                    if (pingResp.code == 405) {
                        pingResp = executeHttp(
                            urlString = safeUrl,
                            method = "OPTIONS",
                            connector = connector,
                            token = token,
                            jsonBody = null,
                            extraHeaders = emptyMap()
                        )
                    }
                    listLatencyMs = elapsedSince(pingStartNs)
                    lastHttpStatus = pingResp.code
                    reqPreview = "${if (pingResp.code == 405) "OPTIONS" else "GET"} $safeUrl"
                    respPreview = formatPayload(pingResp.body)
                    if (pingResp.code !in 200..299 && pingResp.code != 405) {
                        val errMsg = formatHttpError("Endpoint", pingResp.code, pingResp.body)
                        steps += ConnectorDiagnosticStep(
                            name = "Endpoint reachability",
                            detail = errMsg,
                            latencyMs = listLatencyMs!!,
                            httpStatus = pingResp.code,
                            status = DiagnosticStepStatus.FAIL
                        )
                        error(errMsg)
                    }
                    val maybeTools = parseMcpToolsListJson(pingResp.body)
                    discoveredTools = if (maybeTools.isNotEmpty()) {
                        maybeTools
                    } else {
                        listOf(
                            ConnectorToolSchema(
                                name = "call_endpoint",
                                description = connector.description.ifBlank { "Send HTTPS request to ${connector.name}" },
                                inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}}}""",
                                enabled = true
                            )
                        )
                    }
                    steps += ConnectorDiagnosticStep(
                        name = "Endpoint reachability",
                        detail = "HTTP ${pingResp.code} · ${discoveredTools.size} endpoint tool(s)",
                        latencyMs = listLatencyMs!!,
                        httpStatus = pingResp.code,
                        status = DiagnosticStepStatus.PASS
                    )
                    if (cleanTool != null) {
                        val callStartNs = System.nanoTime()
                        val bodyJson = argsObj.toString()
                        val callResp = executeHttp(
                            urlString = safeUrl,
                            method = "POST",
                            connector = connector,
                            token = token,
                            jsonBody = bodyJson,
                            extraHeaders = emptyMap()
                        )
                        callLatencyMs = elapsedSince(callStartNs)
                        lastHttpStatus = callResp.code
                        reqPreview = formatPayload(bodyJson)
                        respPreview = formatPayload(callResp.body)
                        if (callResp.code !in 200..299) {
                            val errMsg = formatHttpError("API POST payload", callResp.code, callResp.body)
                            steps += ConnectorDiagnosticStep(
                                name = "Live POST payload",
                                detail = errMsg,
                                latencyMs = callLatencyMs!!,
                                httpStatus = callResp.code,
                                status = DiagnosticStepStatus.FAIL
                            )
                            error(errMsg)
                        }
                        steps += ConnectorDiagnosticStep(
                            name = "Live POST payload",
                            detail = "HTTP ${callResp.code} · ${callResp.body.length} bytes received",
                            latencyMs = callLatencyMs!!,
                            httpStatus = callResp.code,
                            status = DiagnosticStepStatus.PASS
                        )
                        "Verified REST payload in ${elapsedSince(startedNs)} ms"
                    } else {
                        "Endpoint reachable (${pingResp.code}) in ${elapsedSince(startedNs)} ms"
                    }
                }
            }
        }

        val totalMs = elapsedSince(startedNs)
        outcome.fold(
            onSuccess = { summaryText ->
                ConnectorDiagnosticReport(
                    connectorId = connector.id,
                    connectorName = connector.name,
                    connectorKind = connector.kind,
                    endpointHost = connector.hostLabel(),
                    testedAtMs = testedAtMs,
                    totalLatencyMs = totalMs,
                    initLatencyMs = initLatencyMs,
                    listLatencyMs = listLatencyMs,
                    callLatencyMs = callLatencyMs,
                    httpStatus = lastHttpStatus,
                    negotiatedProtocol = negotiatedProtocol,
                    sessionIdPresent = sessionIdPresent,
                    discoveredToolCount = discoveredTools.size,
                    discoveredTools = discoveredTools,
                    requestPayloadPreview = reqPreview,
                    responsePayloadPreview = respPreview,
                    steps = steps,
                    success = true,
                    summary = summaryText
                )
            },
            onFailure = { err ->
                val cleanMsg = AiUrlValidator.sanitizeErrorText(err.message ?: "Diagnostic failed.", token)
                ConnectorDiagnosticReport(
                    connectorId = connector.id,
                    connectorName = connector.name,
                    connectorKind = connector.kind,
                    endpointHost = connector.hostLabel(),
                    testedAtMs = testedAtMs,
                    totalLatencyMs = totalMs,
                    initLatencyMs = initLatencyMs,
                    listLatencyMs = listLatencyMs,
                    callLatencyMs = callLatencyMs,
                    httpStatus = lastHttpStatus,
                    negotiatedProtocol = negotiatedProtocol,
                    sessionIdPresent = sessionIdPresent,
                    discoveredToolCount = discoveredTools.size,
                    discoveredTools = discoveredTools,
                    requestPayloadPreview = reqPreview,
                    responsePayloadPreview = respPreview,
                    steps = steps,
                    success = false,
                    summary = cleanMsg
                )
            }
        )
    }

    private fun sessionKey(connector: YunaConnector, safeUrl: String): String =
        "${connector.id}|$safeUrl"

    private fun getOrInitSession(
        safeUrl: String,
        connector: YunaConnector,
        token: String?,
        forceRefresh: Boolean
    ): CachedSession {
        val key = sessionKey(connector, safeUrl)
        if (!forceRefresh) {
            sessionCache[key]?.let { return it }
        }
        val initialized = initializeMcpSession(safeUrl, connector, token)
        sessionCache[key] = initialized
        return initialized
    }

    private fun sessionHeaders(session: CachedSession): Map<String, String> = buildMap {
        if (!session.sessionId.isNullOrBlank()) {
            put("Mcp-Session-Id", session.sessionId)
        }
        if (session.protocolVersion.isNotBlank()) {
            put("MCP-Protocol-Version", session.protocolVersion)
        }
    }

    private fun callMcpToolWithSessionRetry(
        safeUrl: String,
        connector: YunaConnector,
        token: String?,
        toolName: String,
        argsObj: JSONObject
    ): ConnectorCallResult {
        var retried = false
        var lastSession: CachedSession? = null
        while (true) {
            val session = getOrInitSession(safeUrl, connector, token, forceRefresh = retried)
            lastSession = session
            val reqId = 3
            val rpcReq = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", reqId)
                put("method", "tools/call")
                put(
                    "params",
                    JSONObject().apply {
                        put("name", toolName)
                        put("arguments", argsObj)
                    }
                )
            }.toString()
            val resp = executeHttp(
                urlString = safeUrl,
                method = "POST",
                connector = connector,
                token = token,
                jsonBody = rpcReq,
                extraHeaders = sessionHeaders(session)
            )
            // Retry once if server reports an expired/unknown session ID
            if (resp.code == 404 && !retried && !session.sessionId.isNullOrBlank()) {
                sessionCache.remove(sessionKey(connector, safeUrl))
                retried = true
                continue
            }
            if (resp.code !in 200..299) {
                error(formatHttpError("MCP server", resp.code, resp.body))
            }
            val rpcObj = extractJsonRpcObjectFromBody(resp.body, expectedId = reqId)
                ?: error("MCP server returned a non-JSON response.")
            if (rpcObj.has("error") && !rpcObj.isNull("error")) {
                val errObj = rpcObj.optJSONObject("error")
                val msg = errObj?.optString("message").orEmpty().ifBlank { "MCP tool error." }
                if (!retried && !lastSession.sessionId.isNullOrBlank() && msg.contains("session", ignoreCase = true)) {
                    sessionCache.remove(sessionKey(connector, safeUrl))
                    retried = true
                    continue
                }
                error(msg)
            }
            val text = parseMcpCallResultText(rpcObj)
            return ConnectorCallResult(
                connectorName = connector.name,
                toolName = toolName,
                outputText = ConnectorSecurity.sanitizeExternalText(text),
                sourceUrl = resp.finalUrl.ifBlank { safeUrl },
                isError = rpcObj.optJSONObject("result")?.optBoolean("isError", false) == true
            )
        }
    }

    private fun discoverMcpTools(
        safeUrl: String,
        connector: YunaConnector,
        token: String?
    ): List<ConnectorToolSchema> {
        val session = getOrInitSession(safeUrl, connector, token, forceRefresh = true)
        val headers = sessionHeaders(session)
        val allTools = mutableListOf<ConnectorToolSchema>()
        val seenNames = mutableSetOf<String>()
        var cursor: String? = null
        var reqId = 2

        for (page in 0 until MAX_TOOL_PAGES) {
            val params = JSONObject().apply {
                if (!cursor.isNullOrBlank()) put("cursor", cursor)
            }
            val listReq = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", reqId)
                put("method", "tools/list")
                put("params", params)
            }.toString()
            val resp = executeHttp(
                urlString = safeUrl,
                method = "POST",
                connector = connector,
                token = token,
                jsonBody = listReq,
                extraHeaders = headers
            )
            if (resp.code !in 200..299) {
                error(formatHttpError("MCP server tools/list", resp.code, resp.body))
            }
            val rpcObj = extractJsonRpcObjectFromBody(resp.body, expectedId = reqId)
                ?: error("Could not parse MCP tools/list JSON response.")
            if (rpcObj.has("error") && !rpcObj.isNull("error")) {
                val msg = rpcObj.optJSONObject("error")?.optString("message").orEmpty()
                    .ifBlank { "MCP tools/list returned an error." }
                error(msg)
            }
            val pageTools = parseMcpToolsListJson(rpcObj.toString())
            for (t in pageTools) {
                if (seenNames.add(t.name) && allTools.size < MAX_DISCOVERED_TOOLS) {
                    allTools += t
                }
            }
            val nextCursor = rpcObj.optJSONObject("result")?.optString("nextCursor").orEmpty().trim()
            if (nextCursor.isBlank() || nextCursor == cursor || allTools.size >= MAX_DISCOVERED_TOOLS) {
                break
            }
            cursor = nextCursor
            reqId++
        }
        return allTools
    }

    private fun initializeMcpSession(
        safeUrl: String,
        connector: YunaConnector,
        token: String?
    ): CachedSession {
        val initResp = sendInitialize(safeUrl, connector, token, LATEST_MCP_PROTOCOL_VERSION)
            ?: return CachedSession(sessionId = null, protocolVersion = LATEST_MCP_PROTOCOL_VERSION)

        val effectiveInitResp = if (initResp.code == 400 &&
            initResp.body.contains("protocol", ignoreCase = true)
        ) {
            sendInitialize(safeUrl, connector, token, FALLBACK_MCP_PROTOCOL_VERSION) ?: initResp
        } else {
            initResp
        }

        // Stateless MCP servers that do not expose initialize (404/405) may still answer tools/list directly.
        if (effectiveInitResp.code == 404 || effectiveInitResp.code == 405) {
            return CachedSession(sessionId = null, protocolVersion = LATEST_MCP_PROTOCOL_VERSION)
        }
        if (effectiveInitResp.code !in 200..299) {
            error(formatHttpError("MCP initialize", effectiveInitResp.code, effectiveInitResp.body))
        }

        val initRpc = extractJsonRpcObjectFromBody(effectiveInitResp.body, expectedId = 1)
        val negotiatedVersion = initRpc
            ?.optJSONObject("result")
            ?.optString("protocolVersion")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: LATEST_MCP_PROTOCOL_VERSION
        val sessionId = effectiveInitResp.sessionId

        // Best-effort notifications/initialized (HTTP 200, 202, and 204 are all valid per spec).
        runCatching {
            val notif = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }.toString()
            val extra = sessionHeaders(CachedSession(sessionId, negotiatedVersion))
            executeHttp(effectiveInitResp.finalUrl.ifBlank { safeUrl }, "POST", connector, token, notif, extra)
        }

        return CachedSession(sessionId = sessionId, protocolVersion = negotiatedVersion)
    }

    private fun buildInitializeJson(protocolVersion: String): String = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", 1)
        put("method", "initialize")
        put(
            "params",
            JSONObject().apply {
                put("protocolVersion", protocolVersion)
                put("capabilities", JSONObject())
                put(
                    "clientInfo",
                    JSONObject().apply {
                        put("name", "Yuna")
                        put("version", "1.0")
                    }
                )
            }
        )
    }.toString()

    private fun sendInitialize(
        safeUrl: String,
        connector: YunaConnector,
        token: String?,
        protocolVersion: String
    ): HttpResp? {
        val initReq = buildInitializeJson(protocolVersion)
        return executeHttp(
            urlString = safeUrl,
            method = "POST",
            connector = connector,
            token = token,
            jsonBody = initReq,
            extraHeaders = emptyMap()
        )
    }

    private data class HttpResp(
        val code: Int,
        val body: String,
        val sessionId: String?,
        val finalUrl: String = ""
    )

    private fun executeHttp(
        urlString: String,
        method: String,
        connector: YunaConnector,
        token: String?,
        jsonBody: String?,
        extraHeaders: Map<String, String>
    ): HttpResp {
        var currentUrl = urlString
        var currentMethod = method
        var currentBody = jsonBody
        val originHost = runCatching { URL(urlString).host.lowercase() }.getOrDefault("")
        var sendAuth = !token.isNullOrBlank()

        for (hop in 0..MAX_REDIRECTS) {
            val url = URL(currentUrl)
            verifyHostIfNeeded(url)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = currentMethod
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json, text/event-stream")
                setRequestProperty("User-Agent", "YunaConnector/1.0")
                if (sendAuth && !token.isNullOrBlank()) {
                    val hdr = ConnectorSecurity.sanitizeHeaderName(connector.authHeaderName)
                    val prefix = connector.authPrefix.trim()
                    val headerValue = if (prefix.isNotBlank()) "$prefix $token" else token
                    setRequestProperty(hdr, headerValue)
                }
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                if (currentBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            val result = try {
                if (currentBody != null) {
                    conn.outputStream.use { it.write(currentBody.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank() && hop < MAX_REDIRECTS) {
                        val resolved = URI(currentUrl).resolve(location).toString()
                        val safeNext = validateEndpoint(resolved)
                        val nextHost = runCatching { URL(safeNext).host.lowercase() }.getOrDefault("")
                        if (nextHost != originHost) {
                            // Never leak tokens across redirect hosts.
                            sendAuth = false
                        }
                        if (code == 303 || (code in setOf(301, 302) && currentMethod != "POST")) {
                            currentMethod = "GET"
                            currentBody = null
                        }
                        currentUrl = safeNext
                        null
                    } else {
                        val body = conn.errorStream?.use { readCappedString(it) }.orEmpty()
                        HttpResp(code = code, body = body, sessionId = null, finalUrl = currentUrl)
                    }
                } else {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.use { readCappedString(it) }.orEmpty()
                    val sessionId = conn.getHeaderField("Mcp-Session-Id")
                        ?: conn.getHeaderField("mcp-session-id")
                    HttpResp(code = code, body = body, sessionId = sessionId, finalUrl = currentUrl)
                }
            } finally {
                conn.disconnect()
            }
            if (result != null) return result
        }
        error("Too many redirects while connecting to ${connector.hostLabel()}.")
    }

    private fun formatHttpError(label: String, code: Int, body: String): String {
        val detail = extractErrorDetailFromBody(body)
        return if (detail.isNotBlank()) {
            "$label returned HTTP $code: $detail"
        } else {
            "$label returned HTTP $code."
        }
    }

    internal fun extractErrorDetailFromBody(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return ""
        val parsed = runCatching { JSONObject(trimmed) }.getOrNull()
        if (parsed != null) {
            val rpcErr = parsed.optJSONObject("error")?.optString("message").orEmpty().trim()
            if (rpcErr.isNotBlank()) return ConnectorSecurity.sanitizeExternalText(rpcErr, 180)
            val errStr = parsed.optString("error").trim()
            if (errStr.isNotBlank() && !errStr.startsWith("{")) return ConnectorSecurity.sanitizeExternalText(errStr, 180)
            val msgStr = parsed.optString("message").trim()
            if (msgStr.isNotBlank()) return ConnectorSecurity.sanitizeExternalText(msgStr, 180)
        }
        val clean = trimmed.replace(Regex("\\s+"), " ")
        if (clean.startsWith("<")) return "" // Skip raw HTML error pages
        return ConnectorSecurity.sanitizeExternalText(clean, 140)
    }

    private fun readCappedString(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < MAX_RESPONSE_BYTES) {
            val read = input.read(buf, 0, minOf(buf.size, MAX_RESPONSE_BYTES - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun buildQueryUrl(baseUrl: String, query: String): String {
        val cleanQ = query.trim()
        if (cleanQ.isBlank()) return baseUrl
        val encoded = URLEncoder.encode(cleanQ, "UTF-8")
        return when {
            baseUrl.contains("{query}") -> baseUrl.replace("{query}", encoded)
            baseUrl.contains("?") -> "$baseUrl&q=$encoded"
            else -> "$baseUrl?q=$encoded"
        }
    }

    private fun parseArgsObject(raw: String): JSONObject {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return JSONObject()
        if (trimmed.startsWith("{")) {
            runCatching { return JSONObject(trimmed) }
        }
        return JSONObject().put("query", trimmed)
    }

    /**
     * Parses either a direct JSON-RPC object or an SSE event stream (`text/event-stream`).
     * Supports CRLF/LF line endings, multi-line `data:` events, and skips server notifications
     * when matching an expected JSON-RPC request `id`.
     */
    fun extractJsonRpcObjectFromBody(rawBody: String, expectedId: Int? = null): JSONObject? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed) }.getOrNull()
        }

        val normalized = trimmed.replace("\r\n", "\n").replace("\r", "\n")
        val events = normalized.split(Regex("\n\\s*\n"))
        val candidates = mutableListOf<JSONObject>()

        for (eventBlock in events) {
            val dataLines = eventBlock.lines()
                .map { it.trimStart() }
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").removePrefix(" ") }
            if (dataLines.isEmpty()) continue
            val payload = dataLines.joinToString("\n").trim()
            if (!payload.startsWith("{")) continue
            runCatching { JSONObject(payload) }.getOrNull()?.let { candidates.add(it) }
        }

        // Also handle streams that omit blank lines between consecutive data: lines.
        if (candidates.isEmpty()) {
            normalized.lines()
                .map { it.trim() }
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .filter { it.startsWith("{") }
                .forEach { line ->
                    runCatching { JSONObject(line) }.getOrNull()?.let { candidates.add(it) }
                }
        }

        if (candidates.isEmpty()) return null
        if (expectedId != null) {
            candidates.lastOrNull { it.optInt("id", Int.MIN_VALUE) == expectedId }?.let { return it }
        }
        candidates.lastOrNull { it.has("result") || it.has("error") }?.let { return it }
        return candidates.last()
    }

    fun parseMcpToolsListJson(rawJson: String): List<ConnectorToolSchema> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONObject("result")?.optJSONArray("tools")
            ?: root.optJSONArray("tools")
            ?: return emptyList()
        val out = mutableListOf<ConnectorToolSchema>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            if (name.isBlank()) continue
            val desc = o.optString("description").trim().take(240)
            val schema = o.optJSONObject("inputSchema")?.toString() ?: "{}"
            out += ConnectorToolSchema(
                name = name,
                description = desc,
                inputSchemaJson = schema.take(600),
                enabled = true
            )
        }
        return out
    }

    fun parseMcpCallResultText(rpcObj: JSONObject): String {
        val result = rpcObj.optJSONObject("result") ?: return rpcObj.toString()
        val contentArr = result.optJSONArray("content")
        if (contentArr != null && contentArr.length() > 0) {
            val parts = mutableListOf<String>()
            for (i in 0 until contentArr.length()) {
                val item = contentArr.optJSONObject(i) ?: continue
                val type = item.optString("type").lowercase()
                when (type) {
                    "text" -> item.optString("text").trim().takeIf { it.isNotBlank() }?.let { parts.add(it) }
                    "resource" -> {
                        val resObj = item.optJSONObject("resource")
                        val txt = resObj?.optString("text").orEmpty().trim()
                        if (txt.isNotBlank()) parts.add(txt)
                    }
                    else -> {
                        val fallback = item.toString()
                        if (fallback.isNotBlank()) parts.add(fallback)
                    }
                }
            }
            if (parts.isNotEmpty()) return parts.joinToString("\n\n")
        }
        val structured = result.optJSONObject("structuredContent")?.toString()
        if (!structured.isNullOrBlank()) return structured
        return result.toString()
    }

    fun parseWebConnectorSearchResults(
        connectorName: String,
        fallbackUrl: String,
        rawBody: String,
        maxResults: Int = 4
    ): List<WebSearchResult> {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return emptyList()

        val root = runCatching { JSONObject(trimmed) }.getOrNull()
        if (root != null) {
            val arr = root.optJSONArray("results")
                ?: root.optJSONArray("items")
                ?: root.optJSONArray("data")
                ?: root.optJSONArray("hits")
            if (arr != null && arr.length() > 0) {
                val out = mutableListOf<WebSearchResult>()
                for (i in 0 until minOf(arr.length(), maxResults)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title")
                        .ifBlank { o.optString("name") }
                        .ifBlank { connectorName }
                        .trim()
                    val snippet = o.optString("snippet")
                        .ifBlank { o.optString("description") }
                        .ifBlank { o.optString("summary") }
                        .ifBlank { o.optString("content") }
                        .trim()
                        .take(240)
                    val url = o.optString("url")
                        .ifBlank { o.optString("link") }
                        .ifBlank { fallbackUrl }
                        .trim()
                    if (title.isNotBlank() || snippet.isNotBlank()) {
                        out += WebSearchResult(
                            title = title,
                            snippet = snippet.ifBlank { url },
                            url = url,
                            sourceLabel = "Connector: $connectorName"
                        )
                    }
                }
                if (out.isNotEmpty()) return out
            }

            // Fallback single JSON object summary
            val summary = root.optString("summary")
                .ifBlank { root.optString("answer") }
                .ifBlank { root.optString("AbstractText") }
                .ifBlank { ConnectorSecurity.sanitizeExternalText(root.toString(), 240) }
            return listOf(
                WebSearchResult(
                    title = root.optString("title").ifBlank { connectorName },
                    snippet = summary.take(240),
                    url = root.optString("url").ifBlank { fallbackUrl },
                    sourceLabel = "Connector: $connectorName"
                )
            )
        }

        val jsonArr = runCatching { JSONArray(trimmed) }.getOrNull()
        if (jsonArr != null && jsonArr.length() > 0) {
            val out = mutableListOf<WebSearchResult>()
            for (i in 0 until minOf(jsonArr.length(), maxResults)) {
                val o = jsonArr.optJSONObject(i) ?: continue
                val title = o.optString("title").ifBlank { o.optString("name") }.ifBlank { connectorName }
                val snippet = o.optString("snippet").ifBlank { o.optString("description") }.ifBlank { o.toString() }.take(240)
                val url = o.optString("url").ifBlank { o.optString("link") }.ifBlank { fallbackUrl }
                out += WebSearchResult(
                    title = title,
                    snippet = snippet,
                    url = url,
                    sourceLabel = "Connector: $connectorName"
                )
            }
            if (out.isNotEmpty()) return out
        }

        return listOf(
            WebSearchResult(
                title = connectorName,
                snippet = ConnectorSecurity.sanitizeExternalText(trimmed, 240),
                url = fallbackUrl,
                sourceLabel = "Connector: $connectorName"
            )
        )
    }
}
