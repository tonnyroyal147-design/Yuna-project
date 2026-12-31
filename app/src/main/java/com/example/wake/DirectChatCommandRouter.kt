package com.example.wake

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import com.example.model.CallPlatform
import com.example.service.CallAssistantManager
import com.example.service.CallJournalDocumentStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles direct chat/voice commands without needing to visit Tools:
 * - Web search ("search for ...", "google ...", "look up ...")
 * - Google Maps / navigation ("directions to ...", "navigate to ...", "open map for ...")
 * - Calendar event draft ("add calendar event ...", "schedule event ...")
 * - SMS draft ("sms <number> <msg>", "text <number> <msg>")
 * - Phone dialer ("call <number>", "dial <number>")
 * - Email draft ("email <address> <subject/body>")
 *
 * Uses zero dangerous permissions — hands off to the user's real Android apps to confirm & send.
 */
object DirectChatCommandRouter {

    private val webSearchRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:search(?: the web)? for|google|look up)\\s+(.{2,})$",
        RegexOption.IGNORE_CASE
    )
    private val mapsRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:directions to|navigate to|open (?:google )?maps? (?:for|to)|show map (?:of|for)|take me to)\\s+(.{2,})$",
        RegexOption.IGNORE_CASE
    )
    private val calendarRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:add (?:a )?calendar event|create (?:a )?calendar event|schedule (?:an? )?event|add event)\\s*:?\\s*(.{2,})$",
        RegexOption.IGNORE_CASE
    )
    private val socialCallRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:video\\s+|voice\\s+)?(?:call|dial|ring)\\s+(.+?)\\s+(?:on|via|using)\\s+(whatsapp|whats app|wa|telegram|tg|instagram|insta|ig|facebook messenger|fb messenger|messenger|facebook|signal|discord|viber|line|zoom|google meet|meet)$",
        RegexOption.IGNORE_CASE
    )
    private val callRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:call|dial|ring)\\s+([+\\d][\\d\\s\\-()]{4,}|@[\\w._]{2,})$",
        RegexOption.IGNORE_CASE
    )
    private val whoCalledRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:who called(?: me)?|show(?: my)? call (?:log|journal|history)|recent calls|my calls)$",
        RegexOption.IGNORE_CASE
    )
    private val whoIsRegex = Regex(
        "^(?:hey yuna[, ]+)?who (?:is|was)\\s+([A-Za-z0-9@_+\\- ]{2,40})$",
        RegexOption.IGNORE_CASE
    )
    private val smsRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:send (?:an? )?(?:sms|text)(?: to)?|sms|text)\\s+([+\\d][\\d\\-()]{4,})(?:\\s+saying|\\s*:)?\\s*(.*)$",
        RegexOption.IGNORE_CASE
    )
    private val emailRegex = Regex(
        "^(?:hey yuna[, ]+)?(?:please )?(?:send (?:an? )?email(?: to)?|email)\\s+([A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,})(?:\\s+about|\\s*:)?\\s*(.*)$",
        RegexOption.IGNORE_CASE
    )

    fun handle(context: Context, rawText: String, isLocked: Boolean): String? {
        val text = rawText.trim().trimEnd('.', '!', '?')
        if (text.length < 4) return null

        webSearchRegex.find(text)?.let { match ->
            val query = match.groupValues[1].trim()
            if (isLocked) return "Unlock your phone first to search the web."
            return openWebSearch(context, query)
        }

        mapsRegex.find(text)?.let { match ->
            val place = match.groupValues[1].trim()
            if (isLocked) return "Unlock your phone first to open Google Maps."
            return openMaps(context, place)
        }

        calendarRegex.find(text)?.let { match ->
            val title = match.groupValues[1].trim()
            if (isLocked) return "Unlock your phone first to draft a calendar event."
            return openCalendarDraft(context, title)
        }

        socialCallRegex.find(text)?.let { match ->
            val target = match.groupValues[1].trim()
            val platformRaw = match.groupValues[2].trim()
            if (isLocked) return "Unlock your phone first to place a call."
            val platform = CallPlatform.parseFromText(platformRaw) ?: CallPlatform.PHONE
            return CallAssistantManager.placeCallAndLog(context, platform, target).statusMessage
        }

        callRegex.find(text)?.let { match ->
            val rawTarget = match.groupValues[1].trim()
            if (isLocked) return "Unlock your phone first to place a call."
            val platform = if (rawTarget.startsWith("@")) CallPlatform.TELEGRAM else CallPlatform.PHONE
            val cleaned = if (platform == CallPlatform.PHONE) rawTarget.replace(Regex("[\\s\\-()]"), "") else rawTarget
            return CallAssistantManager.placeCallAndLog(context, platform, cleaned).statusMessage
        }

        whoCalledRegex.find(text)?.let {
            val snap = CallJournalDocumentStore.loadSnapshot(context)
            if (snap.entries.isEmpty()) return "Your Call Journal document has no recorded calls yet."
            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
            return buildString {
                append("Recent calls saved in your Call Journal (${snap.entries.size} total):\n")
                snap.entries.take(5).forEach { e ->
                    append("• ${e.direction} ${e.callerLabel}")
                    if (e.relationship.isNotBlank()) append(" (${e.relationship})")
                    append(" on ${e.platform} — ${fmt.format(Date(e.timestampMs))}")
                    if (e.notes.isNotBlank()) append(" · ${e.notes}")
                    append("\n")
                }
            }.trimEnd()
        }

        whoIsRegex.find(text)?.let { match ->
            val query = match.groupValues[1].trim()
            val person = CallJournalDocumentStore.findMatchingPerson(context, query)
            if (person != null) {
                val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                return buildString {
                    append(person.displayName)
                    if (person.relationship.isNotBlank()) append(" is your ${person.relationship}")
                    append(". Preferred platform: ${person.preferredPlatform}.")
                    if (person.phoneOrHandle.isNotBlank()) append(" Contact: ${person.phoneOrHandle}.")
                    append(" ${person.callCount} call(s), last on ${fmt.format(Date(person.lastCalledAtMs))}.")
                    if (person.notes.isNotBlank()) append(" Notes: ${person.notes}")
                }
            }
        }

        smsRegex.find(text)?.let { match ->
            val number = match.groupValues[1].replace(Regex("[\\s\\-()]"), "")
            val body = match.groupValues[2].trim()
            if (isLocked) return "Unlock your phone first to draft a text message."
            return openSmsDraft(context, number, body)
        }

        emailRegex.find(text)?.let { match ->
            val address = match.groupValues[1].trim()
            val message = match.groupValues[2].trim()
            if (isLocked) return "Unlock your phone first to draft an email."
            return openEmailDraft(context, address, message)
        }

        return null
    }

    private fun openWebSearch(context: Context, query: String): String {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Searching the web for \"$query\"."
        }.getOrElse {
            val url = "https://www.google.com/search?q=" + Uri.encode(query)
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
                "Opening web search for \"$query\"."
            }.getOrElse { "Couldn't open a browser for \"$query\"." }
        }
    }

    private fun openMaps(context: Context, place: String): String {
        val uri = Uri.parse("geo:0,0?q=" + Uri.encode(place))
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opening Maps for \"$place\"."
        }.getOrElse { "Couldn't open Maps on this device." }
    }

    private fun openCalendarDraft(context: Context, title: String): String {
        val start = System.currentTimeMillis() + 60 * 60 * 1000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 60 * 60 * 1000L)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opened Calendar draft for \"$title\"."
        }.getOrElse { "Couldn't open your Calendar app on this device." }
    }

    private fun openSmsDraft(context: Context, number: String, body: String): String {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            if (body.isNotBlank()) putExtra("sms_body", body)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opened SMS draft to $number."
        }.getOrElse { "Couldn't open Messages on this device." }
    }

    private fun openEmailDraft(context: Context, address: String, body: String): String {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address")).apply {
            if (body.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, body.take(60))
                putExtra(Intent.EXTRA_TEXT, body)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opened email draft to $address."
        }.getOrElse { "Couldn't open an email app on this device." }
    }
}
