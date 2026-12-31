package com.example.service

import com.example.model.CallPlatform
import java.util.Locale

data class ExtractedCallMemo(
    val callerName: String,
    val relationship: String,
    val platform: CallPlatform?,
    val phoneOrHandle: String,
    val notes: String,
    val rawMemo: String
) {
    fun hasAnyField(): Boolean =
        callerName.isNotBlank() || relationship.isNotBlank() || notes.isNotBlank() || phoneOrHandle.isNotBlank()

    fun summaryLabel(): String = buildList {
        if (callerName.isNotBlank()) add("Name: $callerName")
        if (relationship.isNotBlank()) add("Who: $relationship")
        platform?.let { add("App: ${it.displayName}") }
        if (notes.isNotBlank()) add("Notes: ${notes.take(40)}${if (notes.length > 40) "…" else ""}")
    }.joinToString(" • ").ifBlank { "No call details detected" }
}

/**
 * Extracts caller name, relationship ("who they are"), platform, phone/@handle, and call notes
 * completely offline from spoken or typed call memos such as:
 * - "Sarah, my sister, called on WhatsApp about picking up groceries at 5pm"
 * - "Spoke with David Kim who is our client about revising the design invoice"
 * - "Mom called, dinner is at 7"
 */
object CallMemoExtractor {

    private val knownRelationships = listOf(
        "mother", "mom", "mum", "father", "dad", "sister", "brother", "wife", "husband",
        "spouse", "partner", "girlfriend", "boyfriend", "fiance", "fiancee",
        "daughter", "son", "cousin", "aunt", "uncle", "grandma", "grandmother",
        "grandpa", "grandfather", "niece", "nephew", "family", "relative",
        "friend", "best friend", "roommate", "neighbor", "neighbour", "classmate",
        "boss", "manager", "supervisor", "coworker", "co-worker", "colleague", "teammate",
        "client", "customer", "vendor", "contractor", "recruiter", "mentor", "teacher",
        "professor", "tutor", "doctor", "dentist", "nurse", "therapist", "Coach",
        "lawyer", "accountant", "landlord", "driver", "delivery", "courier", "support"
    )

    private val knownRelRegex = Regex(
        "\\b(?:my|our|the|a)?\\s*(${knownRelationships.joinToString("|") { Regex.escape(it) }})\\b",
        RegexOption.IGNORE_CASE
    )

    private val explicitRelRegex = Regex(
        "(?:who\\s+is|that\\s+is|that's|is)\\s+(?:my|our)\\s+([A-Za-z][A-Za-z\\s-]{1,28}?)(?=[,\\.]|\\s+(?:called|rang|phoned|texted|spoke|talking|about|regarding|for|to|on|via|from|and|said|asked)\\b|$)",
        RegexOption.IGNORE_CASE
    )

    private val appositiveRelRegex = Regex(
        "^([A-Z][A-Za-z'.-]+(?:\\s+[A-Z][A-Za-z'.-]+){0,2})\\s*,\\s*(?:my|our)\\s+([A-Za-z][A-Za-z\\s-]{1,26})\\s*,",
        RegexOption.IGNORE_CASE
    )

    private val leadingActionRegex = Regex(
        "^(?:i\\s+)?(?:just\\s+)?(?:called|dialed|rang|phoned|spoke\\s+(?:with|to)|talked\\s+(?:with|to)|chatted\\s+(?:with|to)|met\\s+(?:with)?|answered|missed\\s+(?:a\\s+)?call\\s+from|got\\s+(?:a\\s+)?call\\s+from|had\\s+(?:a\\s+)?call\\s+(?:from|with)|call\\s+from|with)\\s+([A-Za-z][A-Za-z'.-]+(?:\\s+[A-Za-z][A-Za-z'.-]+){0,2}?)(?=\\s*(?:,|\\b(?:is|was|who|that|my|our|called|rang|phoned|about|regarding|on|via|using|said|asked|wants|needs)\\b|$))",
        RegexOption.IGNORE_CASE
    )

    private val directNameRegex = Regex(
        "^([A-Za-z][A-Za-z'.-]+(?:\\s+[A-Za-z][A-Za-z'.-]+){0,2}?)(?=\\s*(?:,|\\b(?:is|was|who|that|my|our|called|rang|phoned|about|regarding|on|via|using|said|asked|wants|needs)\\b|$))",
        RegexOption.IGNORE_CASE
    )

    private val platformClauseRegex = Regex(
        "\\b(?:on|via|using|through|over)\\s+(whatsapp|whats\\s*app|telegram|instagram|insta|ig|facebook\\s+messenger|fb\\s+messenger|messenger|facebook|signal|discord|viber|line|zoom|google\\s+meet|meet|phone)\\b",
        RegexOption.IGNORE_CASE
    )

    private val phoneRegex = Regex("(\\+?\\d[\\d\\s\\-()]{5,18}\\d)")
    private val handleRegex = Regex("(@[A-Za-z0-9._]{2,40})")

    private val aboutNotesRegex = Regex(
        "\\b(?:about|regarding|re:|saying|said|asked\\s+(?:me\\s+)?(?:to|if)?|wants\\s+to|wanted\\s+to|needs?\\s+to|remind(?:ing|ed)?\\s+me\\s+(?:to|about)?|discussing)\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private val notANameWords = setOf(
        "i", "me", "my", "our", "the", "a", "an", "she", "he", "they", "someone",
        "somebody", "unknown", "caller", "call", "called", "calling", "spoke", "talked",
        "answered", "missed", "phone", "note", "memo", "today", "yesterday", "just",
        "hello", "hi", "hey", "yuna", "please", "with", "to", "from", "for", "at", "on", "via",
        "who", "that", "that's", "is", "was"
    )

    fun extract(rawMemo: String): ExtractedCallMemo {
        val raw = rawMemo.trim().replace(Regex("\\s+"), " ")
        if (raw.isBlank()) {
            return ExtractedCallMemo("", "", null, "", "", "")
        }

        // 1. Phone or @handle
        val handle = handleRegex.find(raw)?.groupValues?.get(1)?.trim().orEmpty()
        val phone = phoneRegex.find(raw)?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val phoneOrHandle = handle.ifBlank { phone }

        // 2. Platform mention
        var platform: CallPlatform? = null
        platformClauseRegex.find(raw)?.let { m ->
            platform = CallPlatform.parseFromText(m.groupValues[1])
        }
        if (platform == null) {
            CallPlatform.entries.firstOrNull { p ->
                p != CallPlatform.PHONE &&
                    (raw.contains(p.displayName, ignoreCase = true) ||
                        p.aliases.any { a -> a.length >= 4 && raw.contains(a, ignoreCase = true) })
            }?.let { platform = it }
        }

        // 3. Name + Relationship
        var callerName = ""
        var relationship = ""

        appositiveRelRegex.find(raw)?.let { m ->
            callerName = cleanNameCandidate(m.groupValues[1])
            relationship = formatRelationship(m.groupValues[2])
        }

        if (relationship.isBlank()) {
            explicitRelRegex.find(raw)?.let { m ->
                relationship = formatRelationship(m.groupValues[1])
            }
        }
        if (relationship.isBlank()) {
            knownRelRegex.find(raw)?.let { m ->
                relationship = formatRelationship(m.groupValues[1])
            }
        }

        if (callerName.isBlank()) {
            val cleanedStart = raw
                .replace(Regex("^(?:note|memo|call note|log call)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
            val candidate = leadingActionRegex.find(cleanedStart)?.groupValues?.get(1)
                ?: directNameRegex.find(cleanedStart)?.groupValues?.get(1).orEmpty()
            val cleanCand = cleanNameCandidate(candidate)
            if (cleanCand.isNotBlank() && !cleanCand.equals(relationship, ignoreCase = true)) {
                callerName = cleanCand
            }
        }

        // If caller is known purely by role like "Mom called about dinner" -> use role as callerName too if name blank
        if (callerName.isBlank() && relationship.isNotBlank()) {
            val leadWord = raw.substringBefore(' ').trim(',', '.', ':')
            if (leadWord.equals(relationship, ignoreCase = true)) {
                callerName = formatRelationship(leadWord)
            }
        }
        if (callerName.isBlank() && phoneOrHandle.isNotBlank()) {
            callerName = phoneOrHandle
        }

        // 4. Clean notes
        val extractedNotes = aboutNotesRegex.find(raw)?.groupValues?.get(1)
            ?.trim()
            ?.trimEnd('.')
            ?.let { stripTrailingPlatformClause(it) }
            .orEmpty()

        val notes = if (extractedNotes.isNotBlank()) {
            capitalizeSentence(extractedNotes)
        } else {
            val remainder = stripLeadingScaffolding(
                raw = raw,
                callerName = callerName,
                relationship = relationship
            )
            if (remainder.isNotBlank()) capitalizeSentence(remainder) else raw
        }

        return ExtractedCallMemo(
            callerName = callerName,
            relationship = relationship,
            platform = platform,
            phoneOrHandle = phoneOrHandle,
            notes = notes,
            rawMemo = raw
        )
    }

    private fun cleanNameCandidate(rawName: String): String {
        val trimmed = rawName.trim(' ', ',', '.', ':', '-')
        if (trimmed.isBlank()) return ""
        val tokens = trimmed.split(Regex("\\s+"))
            .filter { tok -> tok.lowercase(Locale.US) !in notANameWords }
        if (tokens.isEmpty()) return ""
        return tokens.take(3).joinToString(" ") { tok ->
            if (tok.startsWith("@")) tok
            else tok.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString() }
        }
    }

    private fun formatRelationship(rawRel: String): String {
        val cleaned = rawRel.trim(' ', ',', '.', ':')
            .replace(Regex("^(?:my|our|the|a)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return ""
        return cleaned.replaceFirstChar { c ->
            if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString()
        }.take(60)
    }

    private fun stripTrailingPlatformClause(text: String): String =
        text.replace(
            Regex("\\s+\\b(?:on|via|using|over)\\s+(?:whatsapp|whats\\s*app|telegram|instagram|insta|facebook\\s+messenger|messenger|signal|discord|viber|line|zoom|google\\s+meet|meet|phone)\\b$", RegexOption.IGNORE_CASE),
            ""
        ).trim()

    private fun stripLeadingScaffolding(
        raw: String,
        callerName: String,
        relationship: String
    ): String {
        var out = raw
        if (callerName.isNotBlank()) {
            out = out.replaceFirst(Regex("^.*?\\b${Regex.escape(callerName)}\\b[,\\s]*", RegexOption.IGNORE_CASE), "")
        }
        if (relationship.isNotBlank()) {
            out = out.replaceFirst(
                Regex("^(?:(?:who\\s+is|that's|is)\\s+)?(?:my|our|the|a)?\\s*${Regex.escape(relationship)}[,\\s]*", RegexOption.IGNORE_CASE),
                ""
            )
        }
        out = out.replaceFirst(
            Regex("^(?:called|phoned|rang|texted|spoke\\s+(?:with|to)|talked\\s+(?:with|to))(?:\\s+me)?(?:\\s+(?:on|via|using)\\s+[A-Za-z ]+?)?[,\\s]*", RegexOption.IGNORE_CASE),
            ""
        )
        out = platformClauseRegex.replace(out, "").trim(' ', ',', '.', '-', ':')
        return out
    }

    private fun capitalizeSentence(input: String): String {
        val t = input.trim()
        return if (t.isBlank()) "" else t.replaceFirstChar { c ->
            if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString()
        }
    }
}
