package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.service.QuickDockUsageStore
import com.example.ui.theme.LocalYunaColors

/**
 * Clean 3-button right-side dock: Microphone, Outfits, and a labelled "More" menu
 * containing Room backdrop, Focus timer, Motion test panel, Sleep/Wake, Pop out, and Settings.
 * Eliminates duplicate icons across the stage and keeps small screens uncluttered.
 */
@Composable
fun YunaQuickDock(
    isListening: Boolean,
    handsFreeMode: Boolean,
    isSleeping: Boolean,
    floatingOverlayActive: Boolean = false,
    showMotionPanel: Boolean,
    showFocusPanel: Boolean,
    timerActive: Boolean,
    moodStreakDays: Int,
    onVoiceClick: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenOutfitPicker: () -> Unit,
    onOpenMoodSheet: () -> Unit,
    onCycleRoom: () -> Unit,
    onToggleFocusPanel: () -> Unit,
    onOpenMorningBriefing: () -> Unit = {},
    onOpenOutreach: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    onOpenKnowledge: () -> Unit = {},
    onOpenSkills: () -> Unit = {},
    onOpenIdeaLab: () -> Unit = {},
    onToggleMotionPanel: () -> Unit,
    onToggleSleep: () -> Unit,
    onPopOutClick: () -> Unit,
    onOpenSettings: () -> Unit,
    quickShortcutIds: List<String> = listOf(
        QuickDockUsageStore.TOOL_TIMER,
        QuickDockUsageStore.TOOL_MEMORY,
        QuickDockUsageStore.TOOL_REMINDERS
    ),
    onRecordToolUse: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = modifier.testTag("stage_quick_dock")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
        ) {
            // 1. Microphone (shows live ring/tint when Hands-free mode is active)
            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            isListening -> extras.pinkPill
                            handsFreeMode -> extras.mintPill.copy(alpha = 0.65f)
                            else -> extras.lavenderPill.copy(alpha = 0.35f)
                        }
                    )
                    .testTag("dock_voice_button")
            ) {
                Icon(
                    imageVector = when {
                        isListening -> Icons.Rounded.Stop
                        handsFreeMode -> Icons.Rounded.GraphicEq
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = stringResource(
                        if (handsFreeMode) R.string.cd_dock_voice_hands_free else R.string.cd_dock_voice
                    ),
                    tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }

            // 2. Outfits (opens visual 2x2 outfit picker sheet)
            IconButton(
                onClick = onOpenOutfitPicker,
                modifier = Modifier.testTag("dock_outfit_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Checkroom,
                    contentDescription = stringResource(R.string.cd_dock_outfit),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            // 3. More (labelled dropdown menu with all secondary tools)
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (showFocusPanel || showMotionPanel || timerActive || handsFreeMode) {
                                extras.mintPill.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            }
                        )
                        .testTag("dock_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_dock_more),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.testTag("dock_more_menu")
                ) {
                    // ── Smart Quick Shortcuts (top 3 most-used tools) ──
                    val launchTool: (String, () -> Unit) -> Unit = { id, action ->
                        menuExpanded = false
                        onRecordToolUse(id)
                        action()
                    }
                    val shortcutItems = quickShortcutIds.take(3).mapNotNull { id ->
                        when (id) {
                            QuickDockUsageStore.TOOL_TIMER -> Triple(id, "Pomodoro", Icons.Rounded.Timer to onToggleFocusPanel)
                            QuickDockUsageStore.TOOL_MEMORY -> Triple(id, "Memory", Icons.Rounded.Psychology to onOpenMemory)
                            QuickDockUsageStore.TOOL_REMINDERS -> Triple(id, "Reminders", Icons.Rounded.Alarm to onOpenReminders)
                            QuickDockUsageStore.TOOL_BRIEFING -> Triple(id, "Briefing", Icons.Rounded.WbSunny to onOpenMorningBriefing)
                            QuickDockUsageStore.TOOL_TOOLS -> Triple(id, "Tools", Icons.Rounded.Build to onOpenTools)
                            QuickDockUsageStore.TOOL_KNOWLEDGE -> Triple(id, "Library", Icons.Rounded.AutoStories to onOpenKnowledge)
                            QuickDockUsageStore.TOOL_SKILLS -> Triple(id, "Skills", Icons.Rounded.AutoFixHigh to onOpenSkills)
                            QuickDockUsageStore.TOOL_IDEA_LAB -> Triple(id, "Ideas", Icons.Rounded.Lightbulb to onOpenIdeaLab)
                            QuickDockUsageStore.TOOL_OUTREACH -> Triple(id, "Outreach", Icons.Rounded.BusinessCenter to onOpenOutreach)
                            QuickDockUsageStore.TOOL_MOOD -> Triple(id, "Mood", Icons.Rounded.SentimentSatisfiedAlt to onOpenMoodSheet)
                            else -> null
                        }
                    }
                    if (shortcutItems.isNotEmpty()) {
                        MenuSectionHeader(
                            label = "Quick shortcuts",
                            tag = "menu_group_quick"
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .widthIn(max = 260.dp)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("dock_smart_shortcuts_row")
                        ) {
                            shortcutItems.forEach { (id, label, iconAndAction) ->
                                val icon: ImageVector = iconAndAction.first
                                val action: () -> Unit = iconAndAction.second
                                FilterChip(
                                    selected = id == QuickDockUsageStore.TOOL_TIMER && (timerActive || showFocusPanel),
                                    onClick = { launchTool(id, action) },
                                    leadingIcon = {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("quick_shortcut_$id")
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    }

                    // ── Settings (pinned near top so it's never buried) ──
                    MenuSectionHeader(
                        label = stringResource(R.string.menu_group_settings),
                        tag = "menu_group_settings"
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_settings)) },
                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("menu_item_settings")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    // ── Talk ──
                    MenuSectionHeader(
                        label = stringResource(R.string.menu_group_talk),
                        tag = "menu_group_talk"
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (handsFreeMode) R.string.menu_hands_free_on else R.string.menu_hands_free
                                )
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onToggleHandsFree()
                        },
                        modifier = Modifier.testTag("menu_item_hands_free")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (moodStreakDays > 0) {
                                    stringResource(R.string.menu_mood_streak, moodStreakDays)
                                } else {
                                    stringResource(R.string.menu_mood_check_in)
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.SentimentSatisfiedAlt, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_MOOD)
                            onOpenMoodSheet()
                        },
                        modifier = Modifier.testTag("menu_item_mood")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (isSleeping) R.string.menu_wake else R.string.menu_sleep
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isSleeping) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleSleep()
                        },
                        modifier = Modifier.testTag("menu_item_sleep")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    // ── Tools ──
                    MenuSectionHeader(
                        label = stringResource(R.string.menu_group_tools),
                        tag = "menu_group_tools"
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_morning_briefing)) },
                        leadingIcon = { Icon(Icons.Rounded.WbSunny, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_BRIEFING)
                            onOpenMorningBriefing()
                        },
                        modifier = Modifier.testTag("menu_item_briefing")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_reminders)) },
                        leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_REMINDERS)
                            onOpenReminders()
                        },
                        modifier = Modifier.testTag("menu_item_reminders")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_focus_timer)) },
                        leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_TIMER)
                            onToggleFocusPanel()
                        },
                        modifier = Modifier.testTag("menu_item_timer")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_outreach_helper)) },
                        leadingIcon = { Icon(Icons.Rounded.BusinessCenter, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_OUTREACH)
                            onOpenOutreach()
                        },
                        modifier = Modifier.testTag("menu_item_outreach")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_tools_hub)) },
                        leadingIcon = { Icon(Icons.Rounded.Build, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_TOOLS)
                            onOpenTools()
                        },
                        modifier = Modifier.testTag("menu_item_tools")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_memory_screen)) },
                        leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_MEMORY)
                            onOpenMemory()
                        },
                        modifier = Modifier.testTag("menu_item_memory")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_knowledge_library)) },
                        leadingIcon = { Icon(Icons.Rounded.AutoStories, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_KNOWLEDGE)
                            onOpenKnowledge()
                        },
                        modifier = Modifier.testTag("menu_item_knowledge")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_skills)) },
                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_SKILLS)
                            onOpenSkills()
                        },
                        modifier = Modifier.testTag("menu_item_skills")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_idea_lab)) },
                        leadingIcon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRecordToolUse(QuickDockUsageStore.TOOL_IDEA_LAB)
                            onOpenIdeaLab()
                        },
                        modifier = Modifier.testTag("menu_item_idea_lab")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (floatingOverlayActive) R.string.floating_stop_button else R.string.menu_pop_out
                                )
                            )
                        },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onPopOutClick()
                        },
                        modifier = Modifier.testTag("menu_item_pop_out")
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    // ── Looks ──
                    MenuSectionHeader(
                        label = stringResource(R.string.menu_group_looks),
                        tag = "menu_group_looks"
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_room)) },
                        leadingIcon = { Icon(Icons.Rounded.MeetingRoom, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCycleRoom()
                        },
                        modifier = Modifier.testTag("menu_item_room")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_motion_panel)) },
                        leadingIcon = { Icon(Icons.Rounded.AccessibilityNew, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onToggleMotionPanel()
                        },
                        modifier = Modifier.testTag("menu_item_motion")
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuSectionHeader(label: String, tag: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 0.dp)
            .testTag(tag)
    )
}
