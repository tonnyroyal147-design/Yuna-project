package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.model.ScreenSessionNote
import com.example.model.WatchConnectionStatus
import com.example.model.WatchSessionNotesManager
import com.example.model.WatchWithMeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Stage 5: Eyes and ears - "Watch with me" orchestrator.
 * - Manages foreground session with rate-limited frames (at most 1 frame per second).
 * - Delivers spoken replies and floating bubbles over the active app.
 * - Maintains transient in-memory session notes ("did you see that?").
 * - Prompts to save or discard notes when session ends (never saving raw images/audio).
 */
object WatchWithMeManager {
    private const val TAG = "WatchWithMeManager"
    const val MIN_FRAME_INTERVAL_MS = 1000L // 1 FPS maximum

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(WatchWithMeState())
    val state: StateFlow<WatchWithMeState> = _state.asStateFlow()

    private val lastFrameProcessedAt = AtomicLong(0L)

    // Callbacks for UI and service integration
    var onSpeakReply: ((text: String) -> Unit)? = null
    var onShowSpeechBubble: ((text: String) -> Unit)? = null
    var onNotesSavedToMemory: ((notes: List<ScreenSessionNote>) -> Unit)? = null

    fun startSession(isOnline: Boolean) {
        _state.update {
            it.copy(
                isActive = true,
                isPaused = false,
                isMuted = false,
                isOnlineMode = isOnline,
                status = WatchConnectionStatus.CONNECTED,
                statusMessage = if (isOnline) "Watching with you (Online Live)" else "Watching with you (Offline OCR)",
                sessionNotes = emptyList(),
                pendingSavePrompt = false
            )
        }
        lastFrameProcessedAt.set(0L)
    }

    fun pauseSession() {
        if (!_state.value.isActive) return
        _state.update {
            it.copy(
                isPaused = true,
                status = WatchConnectionStatus.PAUSED,
                statusMessage = "Paused"
            )
        }
    }

    fun resumeSession() {
        if (!_state.value.isActive) return
        _state.update {
            it.copy(
                isPaused = false,
                status = WatchConnectionStatus.CONNECTED,
                statusMessage = if (it.isOnlineMode) "Watching with you (Online Live)" else "Watching with you (Offline OCR)"
            )
        }
    }

    fun toggleMute() {
        if (!_state.value.isActive) return
        _state.update {
            val nextMuted = !it.isMuted
            it.copy(
                isMuted = nextMuted,
                statusMessage = if (nextMuted) "Mic muted" else (if (it.isOnlineMode) "Watching with you (Online Live)" else "Watching with you (Offline OCR)")
            )
        }
    }

    fun reconnect() {
        if (!_state.value.isActive) return
        _state.update {
            it.copy(
                status = WatchConnectionStatus.RECONNECTING,
                statusMessage = "Reconnecting…"
            )
        }
        scope.launch {
            kotlinx.coroutines.delay(600L)
            _state.update {
                it.copy(
                    status = WatchConnectionStatus.CONNECTED,
                    statusMessage = if (it.isOnlineMode) "Watching with you (Online Live)" else "Watching with you (Offline OCR)"
                )
            }
        }
    }

    fun stopSession() {
        val currentNotes = _state.value.sessionNotes
        _state.update {
            it.copy(
                isActive = false,
                isPaused = false,
                status = WatchConnectionStatus.DISCONNECTED,
                statusMessage = "Session ended",
                pendingSavePrompt = currentNotes.isNotEmpty()
            )
        }
        ScreenFrameHolder.clearAllFrames()
    }

    fun approveSavingNotes() {
        val notes = _state.value.sessionNotes
        if (notes.isNotEmpty()) {
            onNotesSavedToMemory?.invoke(notes)
        }
        _state.update {
            it.copy(
                sessionNotes = emptyList(),
                pendingSavePrompt = false
            )
        }
    }

    fun discardNotes() {
        _state.update {
            it.copy(
                sessionNotes = emptyList(),
                pendingSavePrompt = false
            )
        }
    }

    fun shouldProcessNextFrame(nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = _state.value
        if (!current.isActive || current.isPaused) return false
        val last = lastFrameProcessedAt.get()
        return (nowMs - last) >= MIN_FRAME_INTERVAL_MS
    }

    fun markFrameProcessed(nowMs: Long = System.currentTimeMillis()) {
        lastFrameProcessedAt.set(nowMs)
    }

    fun recordNote(summary: String, ocrSnippet: String = "") {
        _state.update { current ->
            current.copy(
                sessionNotes = WatchSessionNotesManager.addNote(
                    currentList = current.sessionNotes,
                    summary = summary,
                    ocrSnippet = ocrSnippet
                )
            )
        }
    }

    fun deliverReply(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        onShowSpeechBubble?.invoke(clean)
        onSpeakReply?.invoke(clean)
    }
}
