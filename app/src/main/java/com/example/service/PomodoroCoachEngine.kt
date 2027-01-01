package com.example.service

import com.example.model.BreakActivity
import com.example.model.FocusPhase
import com.example.model.FocusTimerState
import com.example.model.YunaExpression

data class PomodoroCoachMessage(
    val text: String,
    val expression: YunaExpression,
    val shouldSpeak: Boolean = true
)

/**
 * Generates warm, energizing Study Pomodoro countdown encouragement and break cues
 * tailored to the current round, remaining time, optional study goal, and break activity.
 */
object PomodoroCoachEngine {

    private val cheerBoostLines = listOf(
        "You've got this! One tiny paragraph at a time~",
        "Stay steady — your future self is already cheering for you!",
        "Look how focused you are! Keep that cozy momentum going.",
        "Deep breath, clear mind. Let's crush the next few minutes!",
        "I'm right here beside you — progress beats perfection every time."
    )

    private val focusStartLines = listOf(
        "Study round started! Let's stay cozy and focused together.",
        "Timer's rolling! Clear your mind — I'll watch the clock for you.",
        "Deep focus time! One step at a time, I'm cheering right here."
    )

    private val halfwayLines = listOf(
        "Halfway there! You're doing amazing — keep your rhythm!",
        "50% done already! Unclench your jaw and glide through the rest.",
        "Midpoint check-in: awesome focus! We're on the home stretch now."
    )

    private val fiveMinuteLines = listOf(
        "Five minutes left! Wrap up the idea you're working on.",
        "Final 5 minutes — sprint softly, your break is right ahead!"
    )

    private val oneMinuteLines = listOf(
        "One minute to go! Save your notes and finish strong!",
        "Last 60 seconds! Almost time to stretch and recharge~"
    )

    private val pauseLines = listOf(
        "Paused gently — take what you need, I'll hold your spot.",
        "Quick breather! Tap resume whenever you're ready."
    )

    private val resumeLines = listOf(
        "Welcome back! Right back into our cozy study flow.",
        "Picking up where we left off — you've got this!"
    )

    fun onPhaseStart(state: FocusTimerState, seed: Long = System.currentTimeMillis()): PomodoroCoachMessage {
        val goal = state.studyGoalLabel.trim()
        return when (state.phase) {
            FocusPhase.FOCUS -> {
                val line = if (goal.isNotBlank()) {
                    "Round ${state.currentCycleIndex}: focusing on \"$goal\"! I'll keep time for you."
                } else {
                    pick(focusStartLines, seed)
                }
                PomodoroCoachMessage(line, YunaExpression.THINKING, shouldSpeak = true)
            }
            FocusPhase.BREAK -> {
                val line = "Short break! ${state.activeBreakActivity.guideLine}"
                PomodoroCoachMessage(line, YunaExpression.HAPPY, shouldSpeak = true)
            }
            FocusPhase.LONG_BREAK -> {
                val line = "Big break unlocked! Walk around, hydrate, and let your brain sparkle~"
                PomodoroCoachMessage(line, YunaExpression.HAPPY, shouldSpeak = true)
            }
        }
    }

    fun onPause(seed: Long = System.currentTimeMillis()): PomodoroCoachMessage =
        PomodoroCoachMessage(pick(pauseLines, seed), YunaExpression.IDLE, shouldSpeak = false)

    fun onResume(state: FocusTimerState, seed: Long = System.currentTimeMillis()): PomodoroCoachMessage =
        if (state.isBreakPhase) {
            PomodoroCoachMessage("Break resumed — ${state.activeBreakActivity.guideLine}", YunaExpression.HAPPY, shouldSpeak = false)
        } else {
            PomodoroCoachMessage(pick(resumeLines, seed), YunaExpression.THINKING, shouldSpeak = false)
        }

    fun onCheerBoost(state: FocusTimerState, seed: Long = System.currentTimeMillis()): PomodoroCoachMessage {
        val goal = state.studyGoalLabel.trim()
        val line = if (!state.isBreakPhase && goal.isNotBlank() && (seed % 2L == 0L)) {
            "Cheering you on with \"$goal\"! Keep going, you're doing great~"
        } else if (state.isBreakPhase) {
            "Enjoy every second of your break — you earned this rest!"
        } else {
            pick(cheerBoostLines, seed)
        }
        return PomodoroCoachMessage(line, YunaExpression.HAPPY, shouldSpeak = true)
    }

    fun milestoneForTick(
        state: FocusTimerState,
        nextRemainingSeconds: Int,
        seed: Long = nextRemainingSeconds.toLong()
    ): PomodoroCoachMessage? {
        if (state.totalSeconds <= 0 || nextRemainingSeconds <= 0) return null

        if (state.isBreakPhase) {
            return when (nextRemainingSeconds) {
                30 -> if (state.totalSeconds >= 90) {
                    PomodoroCoachMessage(
                        "30 seconds left on your break — gently get ready for the next round!",
                        YunaExpression.TALKING,
                        shouldSpeak = true
                    )
                } else null
                10 -> PomodoroCoachMessage(
                    "10 seconds left! Shake out your shoulders and let's dive back in~",
                    YunaExpression.HAPPY,
                    shouldSpeak = false
                )
                else -> null
            }
        }

        val halfway = state.totalSeconds / 2
        return when {
            state.totalSeconds >= 120 && nextRemainingSeconds == halfway -> {
                PomodoroCoachMessage(pick(halfwayLines, seed), YunaExpression.HAPPY, shouldSpeak = true)
            }
            state.totalSeconds > 360 && nextRemainingSeconds == 300 -> {
                PomodoroCoachMessage(pick(fiveMinuteLines, seed), YunaExpression.TALKING, shouldSpeak = true)
            }
            state.totalSeconds > 90 && nextRemainingSeconds == 60 -> {
                PomodoroCoachMessage(pick(oneMinuteLines, seed), YunaExpression.SURPRISED, shouldSpeak = true)
            }
            state.totalSeconds >= 30 && nextRemainingSeconds == 10 -> {
                PomodoroCoachMessage("Final 10 seconds! You made it — finish strong!", YunaExpression.HAPPY, shouldSpeak = false)
            }
            else -> null
        }
    }

    fun onPhaseComplete(
        finishedPhase: FocusPhase,
        nextPhase: FocusPhase,
        completedSessions: Int,
        nextBreakActivity: BreakActivity
    ): PomodoroCoachMessage = when {
        finishedPhase == FocusPhase.FOCUS && nextPhase == FocusPhase.LONG_BREAK -> {
            PomodoroCoachMessage(
                "Amazing! $completedSessions study rounds done! You unlocked a cozy long break — ${nextBreakActivity.title.lowercase()} time!",
                YunaExpression.HAPPY,
                shouldSpeak = true
            )
        }
        finishedPhase == FocusPhase.FOCUS -> {
            PomodoroCoachMessage(
                "Session #$completedSessions complete! Time for a short break — let's try ${nextBreakActivity.title.lowercase()}~",
                YunaExpression.HAPPY,
                shouldSpeak = true
            )
        }
        else -> {
            PomodoroCoachMessage(
                "Break's complete! Feeling refreshed? Ready for the next study round!",
                YunaExpression.HAPPY,
                shouldSpeak = true
            )
        }
    }

    fun nextBreakActivityAfter(current: BreakActivity): BreakActivity {
        val all = BreakActivity.entries
        return all[(current.ordinal + 1) % all.size]
    }

    /**
     * 12-second guided box breathing cycle: 0-4s Inhale, 4-8s Hold, 8-12s Exhale.
     */
    fun breathingCueForProgress(cycle01: Float): Pair<String, Float> {
        val p = cycle01.coerceIn(0f, 1f)
        return when {
            p < 1f / 3f -> {
                val t = p * 3f
                "Breathe In…" to t
            }
            p < 2f / 3f -> {
                "Hold Gently…" to 1f
            }
            else -> {
                val t = (p - 2f / 3f) * 3f
                "Breathe Out…" to (1f - t)
            }
        }
    }

    private fun pick(options: List<String>, seed: Long): String {
        if (options.isEmpty()) return ""
        val idx = kotlin.math.abs(seed.hashCode()) % options.size
        return options[idx]
    }
}
