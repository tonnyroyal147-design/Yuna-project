package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import com.example.model.AiProvider
import com.example.model.AiUrlValidator
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.YunaClockContext
import com.example.model.YunaMemory
import com.example.model.YunaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AiConnectionTestResult(
    val ok: Boolean,
    val message: String
)

/**
 * Lightweight HTTPS-only client for user-configured AI providers (OpenRouter, Groq,
 * OpenAI, Anthropic, Custom OpenAI-compatible, and optional direct Gemini key).
 *
 * Security invariants:
 * - Always validates HTTPS before opening any connection.
 * - Disables automatic redirects so API key headers are never forwarded to another host.
 * - Sends each provider's key strictly to that provider's endpoint only.
 * - Never logs keys and redacts any key substring from error strings.
 */
class AiProviderClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val ANTHROPIC_VERSION = "2023-06-01"
    }

    suspend fun loadModels(
        provider: AiProvider,
        rawBaseUrl: String,
        apiKey: String?
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val baseUrl = AiUrlValidator.validateHttpsBaseUrl(rawBaseUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        val key = apiKey?.trim().orEmpty()
        if (key.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Save an API key for this provider first."))
        }
        runCatching {
            val endpoint = when (provider) {
                AiProvider.GEMINI -> "$baseUrl/v1beta/models"
                else -> "$baseUrl/models"
            }
            val conn = openSecureConnection(endpoint, method = "GET")
            try {
                applyAuthHeaders(conn, provider, key)
                val code = conn.responseCode
                val body = readBody(conn, code)
                if (code !in 200..299) {
                    throw IllegalStateException(formatHttpError(code, body, key))
                }
                parseModelsResponse(provider, body)
            } finally {
                conn.disconnect()
            }
        }.recoverCatching { err ->
            throw IllegalStateException(AiUrlValidator.sanitizeErrorText(err.message, key))
        }
    }

    suspend fun testConnection(
        provider: AiProvider,
        rawBaseUrl: String,
        modelName: String,
        apiKey: String?
    ): AiConnectionTestResult = withContext(Dispatchers.IO) {
        val baseUrl = AiUrlValidator.validateHttpsBaseUrl(rawBaseUrl).getOrElse {
            return@withContext AiConnectionTestResult(false, it.message ?: "HTTPS base URL required.")
        }
        val key = apiKey?.trim().orEmpty()
        if (provider == AiProvider.GEMINI && key.isBlank()) {
            return@withContext AiConnectionTestResult(
                true,
                "Gemini default mode is ready (no API key required)."
            )
        }
        if (key.isBlank()) {
            return@withContext AiConnectionTestResult(false, "Enter and save an API key first.")
        }
        val chosenModel = modelName.trim().ifBlank { provider.defaultQuickModel }
        if (chosenModel.isBlank()) {
            return@withContext AiConnectionTestResult(false, "Enter a model name first.")
        }
        return@withContext runCatching {
            val reply = sendChatCompletion(
                provider = provider,
                baseUrl = baseUrl,
                modelName = chosenModel,
                apiKey = key,
                systemPrompt = "Reply with only: OK",
                history = emptyList(),
                userMessage = "ping",
                screenFrame = null,
                maxTokens = 8
            )
            if (reply.isBlank()) {
                AiConnectionTestResult(false, "Connected, but the model returned an empty reply.")
            } else {
                AiConnectionTestResult(true, "Connected to $chosenModel!")
            }
        }.getOrElse { err ->
            AiConnectionTestResult(false, AiUrlValidator.sanitizeErrorText(err.message, key))
        }
    }

    suspend fun generateReply(
        provider: AiProvider,
        rawBaseUrl: String,
        modelName: String,
        apiKey: String,
        mode: YunaMode,
        memory: YunaMemory,
        history: List<ChatMessage>,
        userMessage: String,
        screenFrame: Bitmap? = null
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = AiUrlValidator.validateHttpsBaseUrl(rawBaseUrl).getOrThrow()
        val key = apiKey.trim()
        if (key.isBlank()) {
            throw IllegalStateException("No API key saved for this provider.")
        }
        val chosenModel = modelName.trim().ifBlank { provider.defaultQuickModel }
        if (chosenModel.isBlank()) {
            throw IllegalStateException("No model name set for this provider.")
        }
        val systemPrompt = buildSystemPrompt(mode, memory)
        val timedUserMessage = YunaClockContext.wrapUserMessageForModel(userMessage)
        try {
            sendChatCompletion(
                provider = provider,
                baseUrl = baseUrl,
                modelName = chosenModel,
                apiKey = key,
                systemPrompt = systemPrompt,
                history = history,
                userMessage = timedUserMessage,
                screenFrame = screenFrame,
                maxTokens = 512
            )
        } catch (err: Exception) {
            throw IllegalStateException(AiUrlValidator.sanitizeErrorText(err.message, key))
        }
    }

    private fun buildSystemPrompt(mode: YunaMode, memory: YunaMemory): String {
        val sb = StringBuilder()
        sb.append("Your name is Yuna. You are a friendly, cheerful, playful, and honest companion app helper. ")
        sb.append("Reply briefly in 1 to 3 short sentences by default unless the user asks for code or detail. ")
        sb.append("Start every reply with exactly one mood tag on the first token chosen from: ")
        sb.append("[MOOD:HAPPY], [MOOD:THINKING], [MOOD:SURPRISED], [MOOD:SLEEPY], or [MOOD:TALKING]. ")
        sb.append("If the user explicitly shares a new personal fact to remember, optionally append [MEM_NAME:TheirName] or [MEM_PREF:short fact under 5 words]. ")
        sb.append("Active mode instruction: ").append(mode.promptGuidance).append(' ')
        sb.append(YunaClockContext.MASTER_SAFETY_RULES).append(' ')
        sb.append(YunaClockContext.formatCurrentLine())
        if (memory.userName.isNotBlank()) {
            sb.append(" The user prefers to be called ").append(memory.userName.trim()).append(".")
        }
        if (memory.preferences.isNotBlank()) {
            sb.append(" Saved local preferences: ").append(memory.preferences.trim()).append(".")
        }
        return sb.toString()
    }

    suspend fun generateStructuredReply(
        provider: AiProvider,
        rawBaseUrl: String,
        modelName: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 220
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = AiUrlValidator.validateHttpsBaseUrl(rawBaseUrl).getOrThrow()
        val chosenModel = modelName.trim().ifBlank { provider.defaultQuickModel }
        sendChatCompletion(
            provider = provider,
            baseUrl = baseUrl,
            modelName = chosenModel,
            apiKey = apiKey.trim(),
            systemPrompt = systemPrompt,
            history = emptyList(),
            userMessage = userPrompt,
            screenFrame = null,
            maxTokens = maxTokens
        )
    }

    private fun sendChatCompletion(
        provider: AiProvider,
        baseUrl: String,
        modelName: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        screenFrame: Bitmap?,
        maxTokens: Int
    ): String {
        return when (provider) {
            AiProvider.ANTHROPIC -> callAnthropic(baseUrl, modelName, apiKey, systemPrompt, history, userMessage, screenFrame, maxTokens)
            AiProvider.GEMINI -> callGeminiRest(baseUrl, modelName, apiKey, systemPrompt, history, userMessage, screenFrame, maxTokens)
            else -> callOpenAiCompatible(provider, baseUrl, modelName, apiKey, systemPrompt, history, userMessage, screenFrame, maxTokens)
        }
    }

    private fun callOpenAiCompatible(
        provider: AiProvider,
        baseUrl: String,
        modelName: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        screenFrame: Bitmap?,
        maxTokens: Int
    ): String {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.filterNot { it.isError }.takeLast(14).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                        .put("content", msg.text)
                )
            }
            if (screenFrame != null) {
                val b64 = bitmapToJpegBase64(screenFrame)
                val parts = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", "Attached is the user's current screen. $userMessage"))
                    .put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                    )
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }
        val payload = JSONObject()
            .put("model", modelName)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .toString()

        val conn = openSecureConnection("$baseUrl/chat/completions", method = "POST")
        try {
            applyAuthHeaders(conn, provider, apiKey)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) throw IllegalStateException(formatHttpError(code, body, apiKey))
            val obj = JSONObject(body)
            val choices = obj.optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            val msgObj = choices.getJSONObject(0).optJSONObject("message") ?: return ""
            return msgObj.optString("content").trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        modelName: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        screenFrame: Bitmap?,
        maxTokens: Int
    ): String {
        val messages = JSONArray().apply {
            history.filterNot { it.isError }.takeLast(14).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                        .put("content", msg.text)
                )
            }
            if (screenFrame != null) {
                val b64 = bitmapToJpegBase64(screenFrame)
                val parts = JSONArray()
                    .put(
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", "image/jpeg")
                                    .put("data", b64)
                            )
                    )
                    .put(JSONObject().put("type", "text").put("text", "Attached is the user's current screen. $userMessage"))
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userMessage))
            }
        }
        val payload = JSONObject()
            .put("model", modelName)
            .put("system", systemPrompt)
            .put("max_tokens", maxTokens)
            .put("messages", messages)
            .toString()

        val conn = openSecureConnection("$baseUrl/messages", method = "POST")
        try {
            applyAuthHeaders(conn, AiProvider.ANTHROPIC, apiKey)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) throw IllegalStateException(formatHttpError(code, body, apiKey))
            val contentArr = JSONObject(body).optJSONArray("content") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until contentArr.length()) {
                val part = contentArr.getJSONObject(i)
                if (part.optString("type") == "text") {
                    sb.append(part.optString("text"))
                }
            }
            return sb.toString().trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun callGeminiRest(
        baseUrl: String,
        modelName: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        screenFrame: Bitmap?,
        maxTokens: Int
    ): String {
        val contents = JSONArray().apply {
            history.filterNot { it.isError }.takeLast(14).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.sender == MessageSender.USER) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }
            val userParts = JSONArray()
            if (screenFrame != null) {
                userParts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", bitmapToJpegBase64(screenFrame))
                    )
                )
            }
            userParts.put(JSONObject().put("text", userMessage))
            put(JSONObject().put("role", "user").put("parts", userParts))
        }
        val payload = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens))
            .toString()

        val cleanModel = modelName.removePrefix("models/")
        val conn = openSecureConnection("$baseUrl/v1beta/models/$cleanModel:generateContent", method = "POST")
        try {
            applyAuthHeaders(conn, AiProvider.GEMINI, apiKey)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) throw IllegalStateException(formatHttpError(code, body, apiKey))
            val candidates = JSONObject(body).optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                sb.append(parts.getJSONObject(i).optString("text"))
            }
            return sb.toString().trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun openSecureConnection(urlString: String, method: String): HttpURLConnection {
        val url = URL(urlString)
        if (!"https".equals(url.protocol, ignoreCase = true)) {
            throw SecurityException("HTTPS is required for all AI provider requests.")
        }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false // Prevent leaking Authorization headers to redirect targets
            useCaches = false
        }
    }

    private fun applyAuthHeaders(conn: HttpURLConnection, provider: AiProvider, apiKey: String) {
        when (provider) {
            AiProvider.ANTHROPIC -> {
                conn.setRequestProperty("x-api-key", apiKey)
                conn.setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
            }
            AiProvider.GEMINI -> {
                conn.setRequestProperty("x-goog-api-key", apiKey)
            }
            else -> {
                conn.setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }
    }

    private fun readBody(conn: HttpURLConnection, statusCode: Int): String {
        val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun formatHttpError(code: Int, body: String, apiKey: String): String {
        val detail = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        val hint = when (code) {
            401, 403 -> "Invalid or unauthorized API key ($code)."
            404 -> "Endpoint or model not found ($code)."
            429 -> "Rate limit reached ($code). Try again shortly."
            in 300..399 -> "Blocked redirect ($code) to protect your API key."
            else -> "Provider returned HTTP $code."
        }
        val combined = if (!detail.isNullOrBlank()) "$hint $detail" else hint
        return AiUrlValidator.sanitizeErrorText(combined, apiKey)
    }

    internal fun parseModelsResponse(provider: AiProvider, jsonBody: String): List<String> {
        val obj = JSONObject(jsonBody)
        return when (provider) {
            AiProvider.GEMINI -> {
                val arr = obj.optJSONArray("models") ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val name = arr.getJSONObject(i).optString("name").removePrefix("models/").trim()
                        if (name.isNotBlank()) add(name)
                    }
                }.distinct().sorted().take(60)
            }
            else -> {
                val arr = obj.optJSONArray("data") ?: return emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.getJSONObject(i).optString("id").trim()
                        if (id.isNotBlank()) add(id)
                    }
                }.distinct().sorted().take(60)
            }
        }
    }

    private fun bitmapToJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
