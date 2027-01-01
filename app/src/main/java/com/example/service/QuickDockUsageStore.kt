package com.example.service

import android.content.Context

/**
 * Tracks how frequently each quick-dock tool is opened so Yuna's More menu can pin
 * the user's top 3 smart shortcuts right at the top for 1-tap reach.
 */
class QuickDockUsageStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordUse(toolId: String): List<String> {
        if (toolId !in VALID_TOOL_IDS) return topShortcutIds()
        val nextCount = prefs.getInt(KEY_PREFIX + toolId, 0) + 1
        prefs.edit().putInt(KEY_PREFIX + toolId, nextCount).apply()
        return topShortcutIds()
    }

    fun topShortcutIds(limit: Int = 3): List<String> {
        val ranked = VALID_TOOL_IDS
            .map { id -> id to prefs.getInt(KEY_PREFIX + id, 0) }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { it.second }
                    .thenBy { DEFAULT_ORDER.indexOf(it.first).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } }
            )
            .map { it.first }
        return ranked.take(limit.coerceIn(1, VALID_TOOL_IDS.size))
    }

    companion object {
        private const val PREFS_NAME = "yuna_quick_dock_usage"
        private const val KEY_PREFIX = "count_"

        const val TOOL_TIMER = "timer"
        const val TOOL_MEMORY = "memory"
        const val TOOL_REMINDERS = "reminders"
        const val TOOL_BRIEFING = "briefing"
        const val TOOL_TOOLS = "tools"
        const val TOOL_KNOWLEDGE = "knowledge"
        const val TOOL_SKILLS = "skills"
        const val TOOL_IDEA_LAB = "idea_lab"
        const val TOOL_OUTREACH = "outreach"
        const val TOOL_MOOD = "mood"

        val DEFAULT_ORDER: List<String> = listOf(
            TOOL_TIMER,
            TOOL_MEMORY,
            TOOL_REMINDERS,
            TOOL_BRIEFING,
            TOOL_TOOLS,
            TOOL_KNOWLEDGE,
            TOOL_SKILLS,
            TOOL_IDEA_LAB,
            TOOL_OUTREACH,
            TOOL_MOOD
        )

        private val VALID_TOOL_IDS: Set<String> = DEFAULT_ORDER.toSet()
    }
}
