package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.MemoryKind
import com.example.model.MemorySuggestion
import com.example.model.MessageSender
import com.example.model.YunaClockContext
import com.example.model.YunaExpression
import com.example.model.YunaMemory
import com.example.model.YunaMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

class YunaAiRepository {

    companion object {
        internal const val MEMORY_INSTRUCTION =
            "You keep your own short memory. Whenever the user tells you something lasting about themselves, " +
                "such as their name, likes, goals, projects, people or routines, add one tag at the very end: " +
                "[MEM_NAME:TheirName] or [MEM_PREF:short note]. Start the note with 'topic:' for interests or " +
                "'area:' for ongoing projects. Keep notes under 10 words and never invent them. Never note passwords, " +
                "PINs, keys, money or bank details, ID numbers, health or other sensitive matters. "
        private const val TAG = "YunaAiRepo"
        private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
        private const val FALLBACK_MODEL = "gemini-4-hydrogen"
        private const val FIRST_TIMEOUT_MS = 25_000L
        private const val SECOND_TIMEOUT_MS = 35_000L
        private val RETRY_STATUS_PATTERN = Regex("\\b(429|503|504)\\b")
        private val FATAL_STATUS_PATTERN = Regex("\\b(400|401|403)\\b")
        private val RETRY_KEYWORDS = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
        private val MOOD_TAG_REGEX = Regex("\\[MOOD:(HAPPY|THINKING|SURPRISED|SLEEPY|TALKING)\\]", RegexOption.IGNORE_CASE)
        private val MEM_NAME_REGEX = Regex("\\[MEM_NAME:([^\\]]+)\\]", RegexOption.IGNORE_CASE)
        private val MEM_PREF_REGEX = Regex("\\[MEM_PREF:([^\\]]+)\\]", RegexOption.IGNORE_CASE)
    }

    private fun composePersona(mode: YunaMode, memory: YunaMemory): Content {
        val builder = StringBuilder()
        builder.append("Your name is Yuna. You are a friendly, cheerful, playful, and honest companion app helper. ")
        builder.append("Reply briefly in 1 to 3 short sentences by default unless the user asks for code or detail. ")
        builder.append("When unsure or unable to complete something, state that plainly. ")
        builder.append("Start every reply with exactly one mood tag on the first token chosen from: ")
        builder.append("[MOOD:HAPPY], [MOOD:THINKING], [MOOD:SURPRISED], [MOOD:SLEEPY], or [MOOD:TALKING]. ")
        builder.append(MEMORY_INSTRUCTION)
        builder.append("Active mode instruction: ").append(mode.promptGuidance).append(' ')
        builder.append(YunaClockContext.MASTER_SAFETY_RULES).append(' ')
        builder.append(YunaClockContext.formatCurrentLine())
        if (memory.userName.isNotBlank()) {
            builder.append(" The user prefers to be called ").append(memory.userName.trim()).append(".")
        }
        if (memory.preferences.isNotBlank()) {
            builder.append(" Saved local preferences: ").append(memory.preferences.trim()).append(".")
        }
        return content { text(builder.toString()) }
    }

    data class ParsedAiReply(
        val cleanText: String,
        val mood: YunaExpression?,
        val memorySuggestions: List<MemorySuggestion>
    )

    fun stripControlTags(raw: String): String {
        return raw
            .replace(MOOD_TAG_REGEX, "")
            .replace(MEM_NAME_REGEX, "")
            .replace(MEM_PREF_REGEX, "")
            // Hide incomplete trailing bracket tag while streaming
            .replace(Regex("\\[(MOOD|MEM_NAME|MEM_PREF)[^\\]]*$"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun parseReplyTags(raw: String): ParsedAiReply {
        val moodMatch = MOOD_TAG_REGEX.find(raw)?.groupValues?.getOrNull(1)?.uppercase()
        val mood = when (moodMatch) {
            "HAPPY" -> YunaExpression.HAPPY
            "THINKING" -> YunaExpression.THINKING
            "SURPRISED" -> YunaExpression.SURPRISED
            "SLEEPY" -> YunaExpression.SLEEPY
            "TALKING" -> YunaExpression.TALKING
            else -> null
        }
        val suggestions = buildList<MemorySuggestion> {
            MEM_NAME_REGEX.findAll(raw).forEach { m ->
                val v = m.groupValues[1].trim().take(32)
                if (v.isNotBlank()) add(MemorySuggestion(kind = MemoryKind.NAME, value = v))
            }
            MEM_PREF_REGEX.findAll(raw).forEach { m ->
                val v = m.groupValues[1].trim().take(90)
                if (v.isNotBlank()) add(MemorySuggestion(kind = MemoryKind.PREFERENCE, value = v))
            }
        }
        return ParsedAiReply(
            cleanText = stripControlTags(raw),
            mood = mood,
            memorySuggestions = suggestions
        )
    }

    private fun buildModel(name: String, thinking: ThinkingLevel, persona: Content): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = thinking }
            },
            systemInstruction = persona
        )

    private fun shouldRetryOnFallback(error: Exception): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) return true
        if (error is ServerException) {
            val detail = error.message.orEmpty().lowercase()
            if ("app check" in detail || FATAL_STATUS_PATTERN.containsMatchIn(detail)) return false
            return RETRY_STATUS_PATTERN.containsMatchIn(detail) ||
                RETRY_KEYWORDS.any { it in detail }
        }
        return false
    }

    data class GeminiStreamResult(
        val rawText: String,
        val usedModel: String
    )

    private suspend fun <R> executeWithFailover(
        mode: YunaMode,
        memory: YunaMemory,
        action: suspend (GenerativeModel, String) -> R
    ): R {
        val persona = composePersona(mode, memory)
        val primary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, persona)
        val backup = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, persona)
        try {
            return withTimeout(FIRST_TIMEOUT_MS) { action(primary, PRIMARY_MODEL) }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out, switching to fallback", timeout)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Exception) {
            if (!shouldRetryOnFallback(err)) throw err
            Log.w(TAG, "Primary model transient failure, switching to fallback", err)
        }
        return withTimeout(SECOND_TIMEOUT_MS) { action(backup, FALLBACK_MODEL) }
    }

    suspend fun streamReply(
        history: List<ChatMessage>,
        userMessage: String,
        mode: YunaMode,
        memory: YunaMemory,
        screenFrame: Bitmap? = null,
        onPartial: (String) -> Unit
    ): String = streamReplyWithModel(
        history = history,
        userMessage = userMessage,
        mode = mode,
        memory = memory,
        screenFrame = screenFrame,
        onPartial = onPartial
    ).rawText

    suspend fun streamReplyWithModel(
        history: List<ChatMessage>,
        userMessage: String,
        mode: YunaMode,
        memory: YunaMemory,
        screenFrame: Bitmap? = null,
        onPartial: (String) -> Unit
    ): GeminiStreamResult {
        val turns = history
            .filterNot { it.isError }
            .takeLast(18)
            .map { entry ->
                val role = if (entry.sender == MessageSender.USER) "user" else "model"
                content(role) { text(entry.text) }
            }

        val timedMessage = YunaClockContext.wrapUserMessageForModel(userMessage)
        val payload = content("user") {
            if (screenFrame != null) {
                image(screenFrame)
                text("Attached is the user's current shared screen. $timedMessage")
            } else {
                text(timedMessage)
            }
        }

        return executeWithFailover(mode, memory) { model, usedModel ->
            val session = model.startChat(history = turns)
            val result = StringBuilder()
            session.sendMessageStream(payload).collect { part ->
                val chunk = part.text
                if (!chunk.isNullOrEmpty()) {
                    result.append(chunk)
                    val clean = stripControlTags(result.toString())
                    if (clean.isNotBlank()) {
                        onPartial(clean)
                    }
                }
            }
            GeminiStreamResult(
                rawText = result.toString().trim(),
                usedModel = usedModel
            )
        }
    }

    suspend fun generateStructuredReply(
        systemPrompt: String,
        userPrompt: String
    ): String {
        val systemContent = content { text(systemPrompt) }
        val primary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemContent)
        val backup = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemContent)
        val payload = content("user") { text(userPrompt) }
        try {
            return withTimeout(FIRST_TIMEOUT_MS) {
                primary.generateContent(payload).text.orEmpty().trim()
            }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Structured primary timed out, switching to fallback", timeout)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Exception) {
            if (!shouldRetryOnFallback(err)) throw err
            Log.w(TAG, "Structured primary transient failure, switching to fallback", err)
        }
        return withTimeout(SECOND_TIMEOUT_MS) {
            backup.generateContent(payload).text.orEmpty().trim()
        }
    }
}
