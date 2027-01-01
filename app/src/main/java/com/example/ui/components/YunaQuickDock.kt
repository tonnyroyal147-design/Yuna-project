package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.ui.theme.LocalYunaColors

private data class QuickAction(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val action: () -> Unit
)

private data class QuickActionCategory(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val tag: String,
    val actions: List<QuickAction>
)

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
    onOpenAiModels: () -> Unit = {},
    onToggleMotionPanel: () -> Unit,
    onToggleSleep: () -> Unit,
    onPopOutClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    var sheetExpanded by remember { mutableStateOf(false) }
    var expandedCategory by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val categories = listOf(
        QuickActionCategory(
            title = "Tools",
            summary = "Search, connectors, calendar and activity",
            icon = Icons.Rounded.Build,
            tag = "menu_group_tools",
            actions = listOf(
                QuickAction("Web Search", Icons.Rounded.Search, "menu_item_web_search", onOpenTools),
                QuickAction("Connectors", Icons.Rounded.Extension, "menu_item_connectors", onOpenTools),
                QuickAction("Google Services", Icons.Rounded.Folder, "menu_item_google_services", onOpenTools),
                QuickAction("Calendar", Icons.Rounded.CalendarMonth, "menu_item_calendar", onOpenTools),
                QuickAction("Drive", Icons.Rounded.Folder, "menu_item_drive", onOpenTools),
                QuickAction("Maps", Icons.Rounded.Map, "menu_item_maps", onOpenTools),
                QuickAction("Tools & Activity Log", Icons.Rounded.History, "menu_item_tools", onOpenTools)
            )
        ),
        QuickActionCategory(
            title = "Settings",
            summary = "Appearance, personality, models and privacy",
            icon = Icons.Rounded.Settings,
            tag = "menu_group_settings",
            actions = listOf(
                QuickAction("Appearance", Icons.Rounded.Checkroom, "menu_item_appearance", onOpenOutfitPicker),
                QuickAction("Yuna's Personality", Icons.Rounded.SentimentSatisfiedAlt, "menu_item_personality", onOpenMoodSheet),
                QuickAction("AI Models", Icons.Rounded.Psychology, "menu_item_ai_models", onOpenAiModels),
                QuickAction("Memory", Icons.Rounded.Psychology, "menu_item_memory", onOpenMemory),
                QuickAction("Notifications", Icons.Rounded.Notifications, "menu_item_notifications", onOpenReminders),
                QuickAction("Privacy", Icons.Rounded.Security, "menu_item_privacy", onOpenSettings),
                QuickAction("App Preferences", Icons.Rounded.Settings, "menu_item_settings", onOpenSettings)
            )
        ),
        QuickActionCategory(
            title = "Account",
            summary = "Profile, security and preferences",
            icon = Icons.Rounded.AccountCircle,
            tag = "menu_group_account",
            actions = listOf(
                QuickAction("Profile", Icons.Rounded.AccountCircle, "menu_item_profile", onOpenSettings),
                QuickAction("Sign-in and Security", Icons.Rounded.Security, "menu_item_sign_in", onOpenSettings),
                QuickAction("Connected Devices", Icons.Rounded.Extension, "menu_item_devices", onOpenSettings),
                QuickAction("Account Preferences", Icons.Rounded.Settings, "menu_item_account_preferences", onOpenSettings)
            )
        ),
        QuickActionCategory(
            title = "More options",
            summary = "Advanced, help, about and diagnostics",
            icon = Icons.Rounded.MoreVert,
            tag = "menu_group_more",
            actions = listOf(
                QuickAction("Advanced Settings", Icons.Rounded.Settings, "menu_item_advanced", onOpenSettings),
                QuickAction("Help and Support", Icons.Rounded.HelpOutline, "menu_item_help", onOpenSettings),
                QuickAction("About Yuna", Icons.Rounded.Info, "menu_item_about", onOpenSettings),
                QuickAction("Diagnostics", Icons.Rounded.AccessibilityNew, "menu_item_diagnostics", onOpenTools),
                QuickAction(
                    if (handsFreeMode) "Turn hands-free off" else "Turn hands-free on",
                    Icons.Rounded.GraphicEq,
                    "menu_item_hands_free",
                    onToggleHandsFree
                ),
                QuickAction(
                    if (isSleeping) "Wake Yuna" else "Sleep",
                    if (isSleeping) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                    "menu_item_sleep",
                    onToggleSleep
                ),
                QuickAction("Room", Icons.Rounded.WbSunny, "menu_item_room", onCycleRoom),
                QuickAction(
                    if (timerActive) "Focus Timer · Running" else "Focus Timer",
                    Icons.Rounded.Timer,
                    "menu_item_timer",
                    onToggleFocusPanel
                ),
                QuickAction(
                    if (moodStreakDays > 0) "Mood check-in · $moodStreakDays-day streak" else "Mood check-in",
                    Icons.Rounded.SentimentSatisfiedAlt,
                    "menu_item_mood",
                    onOpenMoodSheet
                ),
                QuickAction("Morning Briefing", Icons.Rounded.WbSunny, "menu_item_briefing", onOpenMorningBriefing),
                QuickAction("Reminders", Icons.Rounded.Alarm, "menu_item_reminders", onOpenReminders),
                QuickAction("Outreach Helper", Icons.Rounded.BusinessCenter, "menu_item_outreach", onOpenOutreach),
                QuickAction("Knowledge Library", Icons.Rounded.AutoStories, "menu_item_knowledge", onOpenKnowledge),
                QuickAction("Skills", Icons.Rounded.AutoFixHigh, "menu_item_skills", onOpenSkills),
                QuickAction("Idea Lab", Icons.Rounded.Lightbulb, "menu_item_idea_lab", onOpenIdeaLab),
                QuickAction("Motion Panel", Icons.Rounded.AccessibilityNew, "menu_item_motion", onToggleMotionPanel),
                QuickAction(
                    if (floatingOverlayActive) "Stop floating overlay" else "Pop out",
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    "menu_item_pop_out",
                    onPopOutClick
                )
            )
        )
    )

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
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (handsFreeMode) R.string.cd_dock_voice_hands_free else R.string.cd_dock_voice
                    ),
                    tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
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
            IconButton(
                onClick = {
                    expandedCategory = null
                    sheetExpanded = true
                },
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
        }
    }

    if (sheetExpanded) {
        BackHandler(enabled = sheetExpanded) {
            if (expandedCategory != null) expandedCategory = null else sheetExpanded = false
        }
        ModalBottomSheet(
            onDismissRequest = { sheetExpanded = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("dock_more_menu")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Yuna quick actions",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                categories.forEach { category ->
                    val expanded = expandedCategory == category.title
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (expanded) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                expandedCategory = if (expanded) null else category.title
                            }
                            .testTag(category.tag)
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(category.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        category.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(
                                visible = expanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                                ) {
                                    category.actions.forEach { action ->
                                        QuickActionRow(action) {
                                            sheetExpanded = false
                                            action.action()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun QuickActionRow(action: QuickAction, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(action.tag)
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = action.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp)
        )
    }
}
