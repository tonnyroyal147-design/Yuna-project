package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Stage 5: Eyes and ears - "Watch with me" models.
 */

enum class WatchConnectionStatus {
    CONNECTED,
    CONNECTING,
    RECONNECTING,
    PAUSED,
    DISCONNECTED
}

data class ScreenSessionNote(
    val timestampMs: Long = System.currentTimeMillis(),
    val summary: String,
    val ocrSnippet: String = ""
) {
    fun formatDisplayTime(): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return sdf.format(Date(timestampMs))
    }
}

data class WatchWithMeState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val isMuted: Boolean = false,
    val isOnlineMode: Boolean = true,
    val status: WatchConnectionStatus = WatchConnectionStatus.DISCONNECTED,
    val statusMessage: String = "",
    val sessionNotes: List<ScreenSessionNote> = emptyList(),
    val pendingSavePrompt: Boolean = false
)

object WatchSessionNotesManager {
    private const val MAX_NOTES = 25

    fun addNote(
        currentList: List<ScreenSessionNote>,
        summary: String,
        ocrSnippet: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ): List<ScreenSessionNote> {
        if (summary.isBlank() && ocrSnippet.isBlank()) return currentList
        val cleanSummary = summary.trim()
        val cleanOcr = ocrSnippet.trim().take(300)
        val note = ScreenSessionNote(
            timestampMs = timestampMs,
            summary = cleanSummary,
            ocrSnippet = cleanOcr
        )
        val updated = currentList + note
        return if (updated.size > MAX_NOTES) {
            updated.takeLast(MAX_NOTES)
        } else {
            updated
        }
    }

    /**
     * Formats recent visual context into prompt memory so Yuna can answer "did you see that?"
     * or "what was I reading earlier?" accurately without saving any raw images.
     */
    fun buildRecentVisualContextPrompt(notes: List<ScreenSessionNote>): String {
        if (notes.isEmpty()) return ""
        val sb = StringBuilder("[Recent screen moments during this 'Watch with me' session:\n")
        notes.takeLast(8).forEach { note ->
            sb.append("- ").append(note.formatDisplayTime()).append(": ").append(note.summary)
            if (note.ocrSnippet.isNotBlank()) {
                sb.append(" (text seen: \"").append(note.ocrSnippet.replace("\n", " ").take(100)).append("\")")
            }
            sb.append("\n")
        }
        sb.append("End of recent screen moments]")
        return sb.toString()
    }
}
