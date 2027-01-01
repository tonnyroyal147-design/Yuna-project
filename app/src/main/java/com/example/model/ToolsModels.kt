package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Stage 6: Tools, web search sources, read-only Google Workspace status, and "What I did" action log.
 */

enum class ActionLogCategory(val label: String) {
    TOOL("Tool"),
    CALENDAR("Calendar"),
    COMMUNICATION("Draft"),
    NAVIGATION("Navigation"),
    APP("App"),
    WEB_SEARCH("Web search"),
    MEMORY("Memory"),
    KNOWLEDGE("Knowledge"),
    WATCH("Watch"),
    HANDS("Hands"),
    SKILL("Skill"),
    IDEA_LAB("Idea Lab"),
    CONNECTOR("Connector"),
    STREAMING("Streaming"),
    MUSIC("Music"),
    AEGIS("Aegis"),
    SWARM("Swarm")
}

data class ActionLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val category: ActionLogCategory,
    val title: String,
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun formattedTime(): String =
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}

object ActionLogSanitizer {
    private val SECRET_PATTERNS = listOf(
        Regex("(?i)(api[_-]?key|token|password|passwd|pin|otp|passcode|cvv|card\\s*number|iban|routing)\\s*[:=]?\\s*\\S+"),
        Regex("\\bAIza[0-9A-Za-z_-]{20,}\\b"),
        Regex("\\bsk-[0-9A-Za-z_-]{16,}\\b"),
        Regex("\\b(?:\\d[ -]*?){13,19}\\b")
    )

    fun sanitize(raw: String): String {
        var result = raw.trim()
        for (pattern in SECRET_PATTERNS) {
            result = pattern.replace(result, "[redacted]")
        }
        return result.take(180)
    }

    fun appendEntry(
        current: List<ActionLogEntry>,
        category: ActionLogCategory,
        title: String,
        detail: String = "",
        timestampMs: Long = System.currentTimeMillis(),
        maxEntries: Int = 100
    ): List<ActionLogEntry> {
        val entry = ActionLogEntry(
            category = category,
            title = sanitize(title),
            detail = sanitize(detail),
            timestampMs = timestampMs
        )
        return (listOf(entry) + current).take(maxEntries)
    }
}

data class WebSearchResult(
    val title: String,
    val snippet: String,
    val url: String,
    val sourceLabel: String = "Web"
)

data class WebSearchState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<WebSearchResult> = emptyList(),
    val errorMessage: String? = null
)

data class GoogleWorkspaceStatus(
    val isConnected: Boolean = false,
    val isReadOnly: Boolean = true,
    val calendarScope: String = "https://www.googleapis.com/auth/calendar.readonly",
    val driveScope: String = "https://www.googleapis.com/auth/drive.readonly",
    val statusNote: String = "Not connected yet. Google Sign-In OAuth client setup is required before reading Calendar or Drive."
)

sealed interface PreparedToolDraft {
    data class Call(val phoneNumber: String, val contactLabel: String = "") : PreparedToolDraft
    data class Email(val to: String, val subject: String, val body: String) : PreparedToolDraft
    data class Sms(val to: String, val body: String) : PreparedToolDraft
    data class CalendarEvent(
        val title: String,
        val location: String = "",
        val description: String = "",
        val startMs: Long = System.currentTimeMillis() + 3_600_000L,
        val durationMinutes: Int = 30
    ) : PreparedToolDraft
}

/**
 * Parses natural-language tool intents into safe, user-confirmed actions.
 * Never executes calls, sends emails/texts, or deletes data automatically.
 */
sealed interface ParsedToolIntent {
    data class OpenApp(val appName: String) : ParsedToolIntent
    data class Navigate(val destination: String) : ParsedToolIntent
    data class PrepareCall(val target: String) : ParsedToolIntent
    data class PrepareEmail(val to: String, val subject: String, val body: String) : ParsedToolIntent
    data class PrepareSms(val to: String, val body: String) : ParsedToolIntent
    data class AddCalendarEvent(val title: String) : ParsedToolIntent
    data class WebSearch(val query: String) : ParsedToolIntent
    data class GoogleSearch(val query: String) : ParsedToolIntent
    data class GoogleMapsSearch(val query: String) : ParsedToolIntent
}

object YunaToolCommandParser {
    private val OPEN_APP_REGEX = Regex("^(?:open|launch|start)\\s+(.+?)$", RegexOption.IGNORE_CASE)
    private val NAV_REGEX = Regex("^(?:navigate|directions|route|take me)\\s+(?:to\\s+)?(.+?)$", RegexOption.IGNORE_CASE)
    private val GOOGLE_MAPS_REGEX = Regex("^(?:maps|google maps|search maps|find on maps|find place)\\s+(?:for\\s+|to\\s+)?(.+?)$", RegexOption.IGNORE_CASE)
    private val GOOGLE_SEARCH_REGEX = Regex("^(?:google search|search google(?: for)?)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val CALL_REGEX = Regex("^(?:call|dial|prepare call(?: to)?)\\s+(.+?)$", RegexOption.IGNORE_CASE)
    private val SMS_REGEX = Regex("^(?:text|sms|message|prepare text(?: to)?)\\s+(\\+?[\\d\\s-]+?)\\s*(?::|saying|that)?\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("^(?:email|mail|draft email(?: to)?|prepare email(?: to)?)\\s+([^\\s]+@[^\\s]+)(?:\\s+(?:subject|about)\\s+(.+))?$", RegexOption.IGNORE_CASE)
    private val CALENDAR_REGEX = Regex("^(?:add to calendar|calendar event|schedule|create event)\\s*[:\\-]?\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val SEARCH_REGEX = Regex("^(?:search(?: the web)?(?: for)?|look up|google)\\s+(.+)$", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ParsedToolIntent? {
        val text = raw.trim().trimEnd('.', '!')
        if (text.isBlank()) return null

        GOOGLE_MAPS_REGEX.find(text)?.let { m ->
            val place = m.groupValues[1].trim()
            if (place.length >= 2) return ParsedToolIntent.GoogleMapsSearch(place)
        }
        GOOGLE_SEARCH_REGEX.find(text)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.length >= 2) return ParsedToolIntent.GoogleSearch(q)
        }
        SEARCH_REGEX.find(text)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.length >= 2) return ParsedToolIntent.WebSearch(q)
        }
        CALENDAR_REGEX.find(text)?.let { m ->
            val title = m.groupValues[1].trim()
            if (title.isNotBlank()) return ParsedToolIntent.AddCalendarEvent(title)
        }
        NAV_REGEX.find(text)?.let { m ->
            val dest = m.groupValues[1].trim()
            if (dest.isNotBlank()) return ParsedToolIntent.Navigate(dest)
        }
        EMAIL_REGEX.find(text)?.let { m ->
            val to = m.groupValues[1].trim()
            val subject = m.groupValues.getOrNull(2)?.trim().orEmpty()
            return ParsedToolIntent.PrepareEmail(to = to, subject = subject, body = "")
        }
        SMS_REGEX.find(text)?.let { m ->
            val to = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (to.isNotBlank() && body.isNotBlank()) {
                return ParsedToolIntent.PrepareSms(to = to, body = body)
            }
        }
        CALL_REGEX.find(text)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotBlank()) return ParsedToolIntent.PrepareCall(target)
        }
        OPEN_APP_REGEX.find(text)?.let { m ->
            val name = m.groupValues[1].trim()
            val lower = name.lowercase()
            // Don't hijack "open settings" / timer / game commands handled elsewhere
            if (name.length in 2..32 && !lower.contains("timer") && !lower.contains("alarm")) {
                return ParsedToolIntent.OpenApp(name)
            }
        }
        return null
    }
}
