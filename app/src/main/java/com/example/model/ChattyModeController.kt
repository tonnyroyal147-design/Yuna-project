package com.example.model

/**
 * Stage 8: Chatty mode rate limiter.
 * - Off by default.
 * - At most one short, friendly comment every 10 minutes.
 * - Never speaks during games, sleep, voice interaction, or active AI generation.
 */
object ChattyModeController {
    const val MIN_INTERVAL_MS = 10 * 60 * 1000L // 10 minutes strictly

    private val COMMENTS = listOf(
        "Quick stretch break? I'm here whenever you're ready!",
        "Sip of water check~ Keep up the steady pace.",
        "Need a hand organizing anything today? Just ask!",
        "Friendly reminder to blink and rest your eyes for a second.",
        "Ready for a quick Trivia round if you want a short break!",
        "Hope your day is flowing smoothly — I'm cheering from the corner!"
    )

    fun shouldEmitComment(
        enabled: Boolean,
        isGameActive: Boolean,
        isSleeping: Boolean,
        isBusy: Boolean,
        lastCommentAtMs: Long,
        nowMs: Long
    ): Boolean {
        if (!enabled || isGameActive || isSleeping || isBusy) return false
        if (lastCommentAtMs <= 0L) return true
        return (nowMs - lastCommentAtMs) >= MIN_INTERVAL_MS
    }

    fun pickComment(seedIndex: Int): String {
        val safe = ((seedIndex % COMMENTS.size) + COMMENTS.size) % COMMENTS.size
        return COMMENTS[safe]
    }
}
