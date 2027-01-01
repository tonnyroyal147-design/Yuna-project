package com.example.service

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PomodoroSessionEntry(
    val id: String = UUID.randomUUID().toString(),
    val topic: String = "",
    val durationMinutes: Int = 25,
    val completedAtMillis: Long = System.currentTimeMillis()
)

data class PomodoroPersistedData(
    val dailyGoalMinutes: Int = 60,
    val totalFocusMinutesToday: Int = 0,
    val completedSessionsToday: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val lastStudyDateIso: String = "",
    val lastFocusMinutes: Int = 25,
    val lastShortBreakMinutes: Int = 5,
    val lastLongBreakMinutes: Int = 15,
    val recentSessions: List<PomodoroSessionEntry> = emptyList()
)

/**
 * Lightweight SharedPreferences store for Study Pomodoro streaks, daily goal progress,
 * last selected preset, and recent completed sessions.
 */
class PomodoroStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(nowMillis: Long = System.currentTimeMillis()): PomodoroPersistedData {
        val today = dayIso(nowMillis)
        val yesterday = previousDayIso(nowMillis)
        val storedDate = prefs.getString(KEY_LAST_DATE, "") ?: ""
        val storedStreak = prefs.getInt(KEY_STREAK, 0).coerceAtLeast(0)
        val bestStreak = prefs.getInt(KEY_BEST_STREAK, storedStreak).coerceAtLeast(storedStreak)
        val isToday = storedDate == today
        val isRecentStreak = storedDate == today || storedDate == yesterday

        return PomodoroPersistedData(
            dailyGoalMinutes = prefs.getInt(KEY_DAILY_GOAL, 60).coerceIn(10, 360),
            totalFocusMinutesToday = if (isToday) prefs.getInt(KEY_TODAY_MINUTES, 0).coerceAtLeast(0) else 0,
            completedSessionsToday = if (isToday) prefs.getInt(KEY_TODAY_SESSIONS, 0).coerceAtLeast(0) else 0,
            currentStreakDays = if (isRecentStreak) storedStreak else 0,
            bestStreakDays = bestStreak,
            lastStudyDateIso = storedDate,
            lastFocusMinutes = prefs.getInt(KEY_LAST_FOCUS_MIN, 25).coerceIn(1, 180),
            lastShortBreakMinutes = prefs.getInt(KEY_LAST_SHORT_BREAK, 5).coerceIn(1, 60),
            lastLongBreakMinutes = prefs.getInt(KEY_LAST_LONG_BREAK, 15).coerceIn(1, 90),
            recentSessions = parseHistory(prefs.getString(KEY_HISTORY_JSON, null))
        )
    }

    fun recordCompletedFocus(
        topic: String,
        durationMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): PomodoroPersistedData {
        val current = load(nowMillis)
        val today = dayIso(nowMillis)
        val yesterday = previousDayIso(nowMillis)
        val safeMinutes = durationMinutes.coerceAtLeast(1)

        val nextStreak = when (current.lastStudyDateIso) {
            today -> current.currentStreakDays.coerceAtLeast(1)
            yesterday -> current.currentStreakDays + 1
            else -> 1
        }
        val nextBest = maxOf(current.bestStreakDays, nextStreak)
        val entry = PomodoroSessionEntry(
            topic = topic.trim().take(60),
            durationMinutes = safeMinutes,
            completedAtMillis = nowMillis
        )
        val nextHistory = (listOf(entry) + current.recentSessions).take(MAX_HISTORY)
        val next = current.copy(
            totalFocusMinutesToday = current.totalFocusMinutesToday + safeMinutes,
            completedSessionsToday = current.completedSessionsToday + 1,
            currentStreakDays = nextStreak,
            bestStreakDays = nextBest,
            lastStudyDateIso = today,
            recentSessions = nextHistory
        )
        save(next)
        return next
    }

    fun updateDailyGoal(minutes: Int, nowMillis: Long = System.currentTimeMillis()): PomodoroPersistedData {
        val next = load(nowMillis).copy(dailyGoalMinutes = minutes.coerceIn(10, 360))
        prefs.edit().putInt(KEY_DAILY_GOAL, next.dailyGoalMinutes).apply()
        return next
    }

    fun savePreset(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
        prefs.edit()
            .putInt(KEY_LAST_FOCUS_MIN, focusMinutes.coerceIn(1, 180))
            .putInt(KEY_LAST_SHORT_BREAK, shortBreakMinutes.coerceIn(1, 60))
            .putInt(KEY_LAST_LONG_BREAK, longBreakMinutes.coerceIn(1, 90))
            .apply()
    }

    fun clearHistory(nowMillis: Long = System.currentTimeMillis()): PomodoroPersistedData {
        prefs.edit().remove(KEY_HISTORY_JSON).apply()
        return load(nowMillis)
    }

    private fun save(data: PomodoroPersistedData) {
        val array = JSONArray()
        data.recentSessions.take(MAX_HISTORY).forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("topic", entry.topic)
                    .put("durationMinutes", entry.durationMinutes)
                    .put("completedAtMillis", entry.completedAtMillis)
            )
        }
        prefs.edit()
            .putInt(KEY_DAILY_GOAL, data.dailyGoalMinutes)
            .putInt(KEY_TODAY_MINUTES, data.totalFocusMinutesToday)
            .putInt(KEY_TODAY_SESSIONS, data.completedSessionsToday)
            .putInt(KEY_STREAK, data.currentStreakDays)
            .putInt(KEY_BEST_STREAK, data.bestStreakDays)
            .putString(KEY_LAST_DATE, data.lastStudyDateIso)
            .putString(KEY_HISTORY_JSON, array.toString())
            .apply()
    }

    private fun parseHistory(raw: String?): List<PomodoroSessionEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        PomodoroSessionEntry(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            topic = obj.optString("topic", ""),
                            durationMinutes = obj.optInt("durationMinutes", 25).coerceAtLeast(1),
                            completedAtMillis = obj.optLong("completedAtMillis", 0L)
                        )
                    )
                }
            }.take(MAX_HISTORY)
        }.getOrDefault(emptyList())
    }

    private fun dayIso(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    private fun previousDayIso(millis: Long): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    companion object {
        private const val PREFS_NAME = "yuna_pomodoro_store"
        private const val KEY_DAILY_GOAL = "daily_goal_minutes"
        private const val KEY_TODAY_MINUTES = "today_minutes"
        private const val KEY_TODAY_SESSIONS = "today_sessions"
        private const val KEY_STREAK = "streak_days"
        private const val KEY_BEST_STREAK = "best_streak_days"
        private const val KEY_LAST_DATE = "last_study_date_iso"
        private const val KEY_LAST_FOCUS_MIN = "last_focus_min"
        private const val KEY_LAST_SHORT_BREAK = "last_short_break_min"
        private const val KEY_LAST_LONG_BREAK = "last_long_break_min"
        private const val KEY_HISTORY_JSON = "history_json"
        private const val MAX_HISTORY = 12
    }
}
