package com.example.model

/**
 * Catches plain sentences such as "my name is ..." on the phone itself, so Memory
 * fills up even when the AI model forgets to write a note or is offline.
 */
object MemoryPhrases {
    private val NAME = Regex("\\b(?:my name is|you can call me) ([\\p{L}'-]{2,30})", RegexOption.IGNORE_CASE)
    private val LIKES = Regex("\\bi (?:really )?(like|love|enjoy|prefer) ([^.,!?\\n]{2,60})", RegexOption.IGNORE_CASE)
    private val PROJECT = Regex("\\bi(?:'m| am) (working on|building|learning|studying) ([^.,!?\\n]{2,60})", RegexOption.IGNORE_CASE)
    private val REMEMBER = Regex("^(?:please )?remember (?:that )?([^?\\n]{4,80})$", RegexOption.IGNORE_CASE)
    private val VAGUE = Regex("^(?:you|it|that|this|them|him|her)\\b", RegexOption.IGNORE_CASE)
    private val SENSITIVE = Regex(
        "\\b(password|passcode|pin|otp|cvv|bank|card|salary|money|debt|loan|m-?pesa|id number|" +
            "health|sick|disease|diagnos\\w*|medication|hiv|pregnan\\w*|depress\\w*|religion|church|mosque|vot\\w*)\\b",
        RegexOption.IGNORE_CASE
    )

    fun extract(message: String): List<MemorySuggestion> {
        val text = message.trim()
        if (text.isEmpty() || text.length > 300 || text.endsWith("?") || SENSITIVE.containsMatchIn(text)) {
            return emptyList()
        }
        val notes = mutableListOf<MemorySuggestion>()
        fun add(kind: MemoryKind, value: String) {
            notes.add(MemorySuggestion(kind = kind, value = value.trim()))
        }
        NAME.find(text)?.let { add(MemoryKind.NAME, it.groupValues[1]) }
        LIKES.find(text)?.let {
            val thing = it.groupValues[2].trim()
            if (!VAGUE.containsMatchIn(thing)) {
                add(MemoryKind.PREFERENCE, "topic: " + it.groupValues[1].lowercase() + "s " + thing)
            }
        }
        PROJECT.find(text)?.let {
            add(MemoryKind.PREFERENCE, "area: " + it.groupValues[1].lowercase() + " " + it.groupValues[2].trim())
        }
        REMEMBER.find(text)?.let {
            val fact = it.groupValues[1].trim()
            if (notes.isEmpty() && !fact.startsWith("to ", ignoreCase = true)) add(MemoryKind.PREFERENCE, fact)
        }
        return notes
    }
}
