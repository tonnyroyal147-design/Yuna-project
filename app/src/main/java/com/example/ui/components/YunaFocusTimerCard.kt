package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VoiceOverOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BreakActivity
import com.example.model.FocusPhase
import com.example.model.FocusTimerState
import com.example.model.PomodoroPreset
import com.example.ui.theme.LocalYunaColors

/**
 * Compact floating pill showing live Pomodoro countdown over the stage whenever a study session
 * is active and the expanded studio drawer is closed.
 */
@Composable
fun YunaFocusStatusPill(
    timer: FocusTimerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    val formatted = formatSeconds(timer.remainingSeconds)
    val accent = when (timer.phase) {
        FocusPhase.FOCUS -> MaterialTheme.colorScheme.primary
        FocusPhase.BREAK -> MaterialTheme.colorScheme.tertiary
        FocusPhase.LONG_BREAK -> MaterialTheme.colorScheme.secondary
    }
    val pillTint = when (timer.phase) {
        FocusPhase.FOCUS -> extras.lavenderPill
        FocusPhase.BREAK -> extras.mintPill
        FocusPhase.LONG_BREAK -> extras.pinkPill
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        tonalElevation = 5.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("focus_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(26.dp)) {
                CircularProgressIndicator(
                    progress = { timer.progress },
                    strokeWidth = 2.5.dp,
                    color = accent,
                    trackColor = pillTint.copy(alpha = 0.35f),
                    modifier = Modifier.size(26.dp)
                )
                Icon(
                    imageVector = when (timer.phase) {
                        FocusPhase.FOCUS -> Icons.Rounded.MenuBook
                        FocusPhase.BREAK -> Icons.Rounded.Coffee
                        FocusPhase.LONG_BREAK -> Icons.Rounded.Spa
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
            }
            Column {
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        timer.phase == FocusPhase.LONG_BREAK -> "Long Break"
                        timer.phase == FocusPhase.BREAK -> timer.activeBreakActivity.title
                        timer.studyGoalLabel.isNotBlank() -> timer.studyGoalLabel
                        else -> "Round ${timer.currentCycleIndex}/${timer.cyclesBeforeLongBreak}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Full Study Pomodoro Studio drawer docked over Yuna's stage with animated radial countdown,
 * cycle dots, live Yuna motivational coach bubble, animated break sanctuary, and voice/auto toggles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YunaFocusTimerCard(
    timer: FocusTimerState,
    onSelectMinutes: (Int, FocusPhase) -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectPreset: (Int, Int, Int) -> Unit = { f, _, _ -> onSelectMinutes(f, FocusPhase.FOCUS) },
    onUpdateStudyGoal: (String) -> Unit = {},
    onSkipPhase: () -> Unit = {},
    onSelectBreakActivity: (BreakActivity) -> Unit = {},
    onToggleVoiceCoach: (Boolean) -> Unit = {},
    onToggleAutoAdvance: (Boolean) -> Unit = {},
    onCheer: () -> Unit = {},
    onDismissCelebration: () -> Unit = {},
    onSelectDailyGoal: (Int) -> Unit = {},
    onToggleHistory: () -> Unit = {},
    onClearHistory: () -> Unit = {}
) {
    val extras = LocalYunaColors.current
    val accent = when (timer.phase) {
        FocusPhase.FOCUS -> MaterialTheme.colorScheme.primary
        FocusPhase.BREAK -> MaterialTheme.colorScheme.tertiary
        FocusPhase.LONG_BREAK -> MaterialTheme.colorScheme.secondary
    }
    val secondaryAccent = when (timer.phase) {
        FocusPhase.FOCUS -> MaterialTheme.colorScheme.secondary
        FocusPhase.BREAK -> MaterialTheme.colorScheme.primary
        FocusPhase.LONG_BREAK -> MaterialTheme.colorScheme.tertiary
    }
    val formatted = formatSeconds(timer.remainingSeconds)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .testTag("focus_timer_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Header with phase title, stats badge, and close button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = when (timer.phase) {
                            FocusPhase.FOCUS -> Icons.Rounded.Timer
                            FocusPhase.BREAK -> Icons.Rounded.Coffee
                            FocusPhase.LONG_BREAK -> Icons.Rounded.Spa
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.focus_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (timer.phase) {
                            FocusPhase.FOCUS -> stringResource(R.string.focus_phase_focus)
                            FocusPhase.BREAK -> stringResource(R.string.focus_phase_break)
                            FocusPhase.LONG_BREAK -> stringResource(R.string.focus_phase_long_break)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (timer.completedSessions > 0 || timer.totalFocusMinutesToday > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = extras.mintPill.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = if (timer.totalFocusMinutesToday > 0) {
                                "${timer.completedSessions} • ${timer.totalFocusMinutesToday}m"
                            } else {
                                stringResource(R.string.focus_done_badge, timer.completedSessions)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("focus_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Celebration banner when a round completes
            AnimatedVisibility(
                visible = !timer.celebrationBanner.isNullOrBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = timer.celebrationBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onDismissCelebration,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("OK")
                        }
                    }
                }
            }

            // Custom animated radial countdown arc
            PomodoroRadialCountdown(
                timer = timer,
                formattedTime = formatted,
                accentColor = accent,
                secondaryColor = secondaryAccent
            )

            // 4-round Pomodoro cycle dots
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(timer.cyclesBeforeLongBreak) { index ->
                    val roundNum = index + 1
                    val filled = when {
                        timer.phase == FocusPhase.LONG_BREAK -> true
                        roundNum < timer.currentCycleIndex -> true
                        roundNum == timer.currentCycleIndex && timer.phase == FocusPhase.BREAK -> true
                        else -> false
                    }
                    val current = roundNum == timer.currentCycleIndex && timer.phase == FocusPhase.FOCUS
                    Box(
                        modifier = Modifier
                            .size(if (current) 14.dp else 10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    filled -> accent
                                    current -> accent.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.Spa,
                    contentDescription = "Long break milestone",
                    tint = if (timer.phase == FocusPhase.LONG_BREAK) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Yuna Motivational Coach Encouragement Bubble + 1-tap Cheer
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    AnimatedContent(
                        targetState = timer.encouragementLine,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "pomodoro_coach_line",
                        modifier = Modifier.weight(1f)
                    ) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onCheer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pomodoro_cheer_button")
                    ) {
                        Text(stringResource(R.string.focus_cheer))
                    }
                }
            }

            // Animated Break Sanctuary when on a short or long break
            AnimatedVisibility(
                visible = timer.isBreakPhase,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PomodoroAnimatedBreakStage(
                        activity = timer.activeBreakActivity,
                        isRunning = timer.isRunning,
                        accentColor = accent,
                        secondaryColor = secondaryAccent
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        BreakActivity.entries.forEach { activity ->
                            val icon = when (activity) {
                                BreakActivity.BREATHE -> Icons.Rounded.Spa
                                BreakActivity.STRETCH -> Icons.Rounded.SelfImprovement
                                BreakActivity.EYES -> Icons.Rounded.Visibility
                                BreakActivity.HYDRATE -> Icons.Rounded.WaterDrop
                            }
                            FilterChip(
                                selected = timer.activeBreakActivity == activity,
                                onClick = { onSelectBreakActivity(activity) },
                                leadingIcon = {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(activity.title) },
                                modifier = Modifier.testTag("break_activity_${activity.id}")
                            )
                        }
                    }
                }
            }

            // Study goal topic input (only shown while focusing or idle)
            if (!timer.isBreakPhase) {
                OutlinedTextField(
                    value = timer.studyGoalLabel,
                    onValueChange = onUpdateStudyGoal,
                    placeholder = { Text(stringResource(R.string.focus_goal_hint)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pomodoro_goal_input")
                )
            }

            // Pomodoro preset chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                PomodoroPreset.presets.forEach { preset ->
                    val selected = timer.phase == FocusPhase.FOCUS &&
                        timer.selectedMinutes == preset.focusMinutes &&
                        timer.selectedBreakMinutes == preset.shortBreakMinutes
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectPreset(
                                preset.focusMinutes,
                                preset.shortBreakMinutes,
                                preset.longBreakMinutes
                            )
                        },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("focus_preset_${preset.focusMinutes}m")
                    )
                }
                FilterChip(
                    selected = timer.phase == FocusPhase.BREAK,
                    onClick = { onSelectMinutes(timer.selectedBreakMinutes, FocusPhase.BREAK) },
                    label = { Text("${timer.selectedBreakMinutes}m Break") },
                    modifier = Modifier.testTag("focus_preset_break")
                )
                FilterChip(
                    selected = timer.phase == FocusPhase.LONG_BREAK,
                    onClick = { onSelectMinutes(timer.selectedLongBreakMinutes, FocusPhase.LONG_BREAK) },
                    label = { Text("${timer.selectedLongBreakMinutes}m Long") },
                    modifier = Modifier.testTag("focus_preset_long_break")
                )
            }

            // Primary controls row: Start/Pause + Skip + Reset (all >= 48.dp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onToggleStartPause,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("focus_start_pause_button")
                ) {
                    Icon(
                        imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            when {
                                timer.isRunning -> R.string.focus_pause
                                timer.isPaused -> R.string.focus_resume
                                else -> R.string.focus_start
                            }
                        )
                    )
                }
                OutlinedButton(
                    onClick = onSkipPhase,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("focus_skip_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.focus_skip),
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("focus_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = stringResource(R.string.focus_reset),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Compact coach toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = timer.voiceCoachEnabled,
                    onClick = { onToggleVoiceCoach(!timer.voiceCoachEnabled) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (timer.voiceCoachEnabled) Icons.Rounded.RecordVoiceOver else Icons.Rounded.VoiceOverOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.focus_voice_coach)) },
                    modifier = Modifier.testTag("pomodoro_voice_coach_chip")
                )
                FilterChip(
                    selected = timer.autoAdvanceBreaks,
                    onClick = { onToggleAutoAdvance(!timer.autoAdvanceBreaks) },
                    label = { Text(stringResource(R.string.focus_auto_advance)) },
                    modifier = Modifier.testTag("pomodoro_auto_advance_chip")
                )
            }

            // Saved streaks, daily goal progress, and collapsible session history
            YunaPomodoroStatsCard(
                timer = timer,
                accentColor = accent,
                onSelectDailyGoal = onSelectDailyGoal,
                onToggleHistory = onToggleHistory,
                onClearHistory = onClearHistory
            )
        }
    }
}

private fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return "%02d:%02d".format(m, s)
}
