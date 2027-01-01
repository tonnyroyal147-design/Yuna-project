package com.example.data

import com.example.model.AiUrlValidator
import com.example.model.ConnectorCallResult
import com.example.model.ConnectorKind
import com.example.model.ConnectorSecurity
import com.example.model.ConnectorToolSchema
import com.example.model.WebSearchResult
import com.example.model.YunaConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Executes real HTTPS calls for Yuna Connectors:
 * - Remote MCP Servers (JSON-RPC 2.0: initialize, tools/list, tools/call; JSON or SSE responses)
 * - Web Search / Reference APIs (used directly inside Tools > Web and chat)
 * - HTTPS REST APIs / Webhooks
 *
 * Security safeguards:
 * - HTTPS only, public IPs only (SSRF & redirect protection)
 * - Auth tokens injected strictly at request time from Android Keystore
 * - Response bodies capped and error strings sanitized so tokens never appear in logs or UI
 */
class ConnectorClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE_BYTES = 512 * 1024
    }

    suspend fun discoverConnector(
        connector: YunaConnector,
        token: String?
    ): Result<List<ConnectorToolSchema>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = ConnectorSecurity.validateHttpsEndpoint(connector.endpointUrl).getOrThrow()
            ConnectorSecurity.resolveAndVerifyPublicHost(URL(safeUrl)).getOrThrow()

            when (connector.kind) {
                ConnectorKind.MCP_REMOTE -> discoverMcpTools(safeUrl, connector, token)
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
                        error("Web connector returned HTTP ${resp.code}.")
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
                        error("Endpoint returned HTTP ${resp.code}.")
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
            val safeUrl = ConnectorSecurity.validateHttpsEndpoint(connector.endpointUrl).getOrThrow()
            ConnectorSecurity.resolveAndVerifyPublicHost(URL(safeUrl)).getOrThrow()

            val argsObj = parseArgsObject(argumentsJson)
            when (connector.kind) {
                ConnectorKind.MCP_REMOTE -> {
                    val sessionId = initializeMcpSession(safeUrl, connector, token)
                    val headers = buildMap {
                        if (!sessionId.isNullOrBlank()) put("Mcp-Session-Id", sessionId)
                    }
                    val rpcReq = JSONObject().apply {
                        put("jsonrpc", "2.0")
                        put("id", 3)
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
                        extraHeaders = headers
                    )
                    if (resp.code !in 200..299) {
                        error("MCP server returned HTTP ${resp.code}.")
                    }
                    val rpcObj = extractJsonRpcObjectFromBody(resp.body)
                        ?: error("MCP server returned a non-JSON response.")
                    if (rpcObj.has("error") && !rpcObj.isNull("error")) {
                        val errObj = rpcObj.optJSONObject("error")
                        val msg = errObj?.optString("message").orEmpty().ifBlank { "MCP tool error." }
                        error(msg)
                    }
                    val text = parseMcpCallResultText(rpcObj)
                    ConnectorCallResult(
                        connectorName = connector.name,
                        toolName = toolName,
                        outputText = ConnectorSecurity.sanitizeExternalText(text),
                        sourceUrl = safeUrl,
                        isError = rpcObj.optJSONObject("result")?.optBoolean("isError", false) == true
                    )
                }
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
                        error("Web connector returned HTTP ${resp.code}.")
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
                        error("API endpoint returned HTTP ${resp.code}.")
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
            val safeUrl = ConnectorSecurity.validateHttpsEndpoint(connector.endpointUrl).getOrThrow()
            ConnectorSecurity.resolveAndVerifyPublicHost(URL(safeUrl)).getOrThrow()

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
                        error("${connector.name} returned HTTP ${resp.code}.")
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

    private fun discoverMcpTools(
        safeUrl: String,
        connector: YunaConnector,
        token: String?
    ): List<ConnectorToolSchema> {
        val sessionId = initializeMcpSession(safeUrl, connector, token)
        val headers = buildMap {
            if (!sessionId.isNullOrBlank()) put("Mcp-Session-Id", sessionId)
        }
        val listReq = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 2)
            put("method", "tools/list")
            put("params", JSONObject())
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
            error("MCP server returned HTTP ${resp.code} while listing tools.")
        }
        val rpcObj = extractJsonRpcObjectFromBody(resp.body)
            ?: error("Could not parse MCP tools/list JSON response.")
        if (rpcObj.has("error") && !rpcObj.isNull("error")) {
            val msg = rpcObj.optJSONObject("error")?.optString("message").orEmpty()
                .ifBlank { "MCP tools/list returned an error." }
            error(msg)
        }
        return parseMcpToolsListJson(rpcObj.toString())
    }

    private fun initializeMcpSession(
        safeUrl: String,
        connector: YunaConnector,
        token: String?
    ): String? {
        val initReq = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "initialize")
            put(
                "params",
                JSONObject().apply {
                    put("protocolVersion", "2024-11-05")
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
        val initResp = executeHttp(
            urlString = safeUrl,
            method = "POST",
            connector = connector,
            token = token,
            jsonBody = initReq,
            extraHeaders = emptyMap()
        )
        if (initResp.code !in 200..299) {
            error("MCP initialize failed with HTTP ${initResp.code}.")
        }
        val sessionId = initResp.sessionId
        // Best-effort notifications/initialized
        runCatching {
            val notif = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }.toString()
            val extra = if (!sessionId.isNullOrBlank()) mapOf("Mcp-Session-Id" to sessionId) else emptyMap()
            executeHttp(safeUrl, "POST", connector, token, notif, extra)
        }
        return sessionId
    }

    private data class HttpResp(
        val code: Int,
        val body: String,
        val sessionId: String?
    )

    private fun executeHttp(
        urlString: String,
        method: String,
        connector: YunaConnector,
        token: String?,
        jsonBody: String?,
        extraHeaders: Map<String, String>
    ): HttpResp {
        val url = URL(urlString)
        ConnectorSecurity.resolveAndVerifyPublicHost(url).getOrThrow()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("User-Agent", "YunaConnector/1.0")
            if (!token.isNullOrBlank()) {
                val hdr = ConnectorSecurity.sanitizeHeaderName(connector.authHeaderName)
                val prefix = ConnectorSecurity.sanitizeAuthPrefix(connector.authPrefix)
                val headerValue = if (prefix.isNotBlank()) "$prefix $token" else token
                setRequestProperty(hdr, headerValue)
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (jsonBody != null) {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (ConnectorSecurity.isRedirectStatus(code)) {
                error(
                    "Connector endpoint returned an HTTP redirect ($code). Update it to the final HTTPS URL; authenticated redirects are not followed."
                )
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { readCappedString(it) }.orEmpty()
            val sessionId = conn.getHeaderField("Mcp-Session-Id")
                ?: conn.getHeaderField("mcp-session-id")
            HttpResp(code = code, body = body, sessionId = sessionId)
        } finally {
            conn.disconnect()
        }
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
        if (trimmed.startsWith("{")) {
            runCatching { return JSONObject(trimmed) }
        }
        return JSONObject().put("query", trimmed)
    }

    fun extractJsonRpcObjectFromBody(rawBody: String): JSONObject? {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed) }.getOrNull()
        }
        // Parse SSE response ("data: {...}")
        val dataLines = trimmed.lines()
            .map { it.trim() }
            .filter { it.startsWith("data:") }
            .map { it.removePrefix("data:").trim() }
            .filter { it.startsWith("{") }
        for (candidate in dataLines.asReversed()) {
            val parsed = runCatching { JSONObject(candidate) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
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
