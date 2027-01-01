package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.LifeGoal
import com.example.model.LifeGoalArea
import com.example.model.YunaAccessory
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import com.example.model.YunaUiState

@Composable
fun YunaMeTab(
    state: YunaUiState,
    onOpenDigitalAssistantSettings: () -> Unit,
    onAddLifeGoal: (String, LifeGoalArea, String) -> Unit,
    onUpdateLifeGoalProgress: (String, Int) -> Unit,
    onToggleLifeGoalActive: (String, Boolean) -> Unit,
    onDeleteLifeGoal: (String) -> Unit,
    onOpenAiModels: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenConnectorDiagnostics: () -> Unit,
    onOpenCallAssistant: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenMultiAgentSheet: () -> Unit = {},
    onSelectOutfit: (YunaOutfit) -> Unit,
    onSelectRoom: (YunaRoom) -> Unit,
    onVoiceCutenessChange: (Float) -> Unit,
    onPreviewVoice: (YunaExpression) -> Unit,
    onPickSyncFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromFolder: () -> Unit,
    onDisconnectSyncFolder: () -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoWalk: (Boolean) -> Unit,
    onToggleDanceToMusic: (Boolean) -> Unit,
    onToggleChibiMode: (Boolean) -> Unit,
    onToggleNightGlow: (Boolean) -> Unit,
    onTogglePillow: (Boolean) -> Unit,
    onToggleChattyMode: (Boolean) -> Unit,
    onSelectAccessory: (YunaAccessory) -> Unit,
    onToggleVoiceReplies: (Boolean) -> Unit,
    onAddWidgetClick: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onOverlaySizeChange: (Float) -> Unit,
    onOverlayOpacityChange: (Float) -> Unit,
    onBubbleDurationChange: (Int) -> Unit,
    onBubbleOpacityChange: (Float) -> Unit,
    onToggleBallPinnedShortcut: (String) -> Unit,
    onCalmModeChange: (Boolean) -> Unit,
    onClimbObjectsChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onClearChat: () -> Unit,
    onForgetMe: () -> Unit,
    onOpenHandsMode: () -> Unit,
    onToggleUse2dYuna: (Boolean) -> Unit,
    updateActions: YunaUpdateActions,
    modifier: Modifier = Modifier
) {
    var settingsPage by remember { mutableStateOf(SettingsPage.HOME) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    val scrollState = remember(settingsPage) { ScrollState(0) }

    BackHandler(enabled = settingsPage != SettingsPage.HOME) {
        settingsPage = SettingsPage.HOME
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .testTag("me_tab_screen")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            if (settingsPage == SettingsPage.HOME) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nav_tab_me),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.me_tab_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Companion Profile & Stats Card
                MeProfileHeroCard(
                    state = state,
                    onEditAccount = { settingsPage = SettingsPage.ACCOUNT }
                )

                // Android Digital Assistant Setup Card
                DigitalAssistantSetupCard(
                    isDefaultAssistant = state.isDefaultAssistant,
                    onOpenSettings = onOpenDigitalAssistantSettings
                )

                // LifeOS Goals & Focus Section
                LifeGoalsSectionCard(
                    goals = state.lifeGoals,
                    onOpenAddDialog = { showAddGoalDialog = true },
                    onUpdateProgress = onUpdateLifeGoalProgress,
                    onToggleActive = onToggleLifeGoalActive,
                    onDeleteGoal = onDeleteLifeGoal
                )

                // Quick Studios & Shortcuts strip
                Text(
                    text = "Studios & memory",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.Tune,
                        label = "AI Models",
                        tag = "me_shortcut_ai_models",
                        onClick = onOpenAiModels
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.GraphicEq,
                        label = "Voice Studio",
                        tag = "me_shortcut_voice",
                        onClick = onOpenVoice
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.Psychology,
                        label = "Memory",
                        tag = "me_shortcut_memory",
                        onClick = onOpenMemory
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.NetworkCheck,
                        label = "MCP Check",
                        tag = "me_shortcut_mcp_diag",
                        onClick = onOpenConnectorDiagnostics
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.Call,
                        label = "Calls",
                        tag = "me_shortcut_calls",
                        onClick = onOpenCallAssistant
                    )
                    MeStudioShortcutPill(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        label = "Knowledge",
                        tag = "me_shortcut_knowledge",
                        onClick = onOpenKnowledge
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.Extension,
                        label = "Skills",
                        tag = "me_shortcut_skills",
                        onClick = onOpenSkills
                    )
                    MeStudioShortcutPill(
                        icon = Icons.Rounded.Shield,
                        label = "Swarm & Aegis",
                        tag = "me_shortcut_swarm_aegis",
                        onClick = onOpenMultiAgentSheet
                    )
                }
            }

            // Embedded Searchable Settings Hub
            YunaSettingsHubContent(
                state = state,
                page = settingsPage,
                onPageChange = { settingsPage = it },
                embeddedInTab = true,
                onDismiss = {},
                onSelectOutfit = onSelectOutfit,
                onSelectRoom = onSelectRoom,
                onVoiceCutenessChange = onVoiceCutenessChange,
                onPreviewVoice = onPreviewVoice,
                onPickSyncFolder = onPickSyncFolder,
                onSyncNow = onSyncNow,
                onRestoreFromFolder = onRestoreFromFolder,
                onDisconnectSyncFolder = onDisconnectSyncFolder,
                onSaveMemory = onSaveMemory,
                onToggleDarkMode = onToggleDarkMode,
                onToggleAutoWalk = onToggleAutoWalk,
                onToggleDanceToMusic = onToggleDanceToMusic,
                onToggleChibiMode = onToggleChibiMode,
                onToggleNightGlow = onToggleNightGlow,
                onTogglePillow = onTogglePillow,
                onToggleChattyMode = onToggleChattyMode,
                onSelectAccessory = onSelectAccessory,
                onToggleVoiceReplies = onToggleVoiceReplies,
                onAddWidgetClick = onAddWidgetClick,
                onOpenAiModels = onOpenAiModels,
                onOpenVoice = onOpenVoice,
                onOpenCallAssistant = onOpenCallAssistant,
                onOpenAppSettings = onOpenAppSettings,
                onToggleFloatingOverlay = onToggleFloatingOverlay,
                onOverlaySizeChange = onOverlaySizeChange,
                onOverlayOpacityChange = onOverlayOpacityChange,
                onBubbleDurationChange = onBubbleDurationChange,
                onBubbleOpacityChange = onBubbleOpacityChange,
                onToggleBallPinnedShortcut = onToggleBallPinnedShortcut,
                onCalmModeChange = onCalmModeChange,
                onClimbObjectsChange = onClimbObjectsChange,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onClearChat = onClearChat,
                onForgetMe = onForgetMe,
                onOpenMemory = onOpenMemory,
                onOpenHandsMode = onOpenHandsMode,
                onOpenConnectorDiagnostics = onOpenConnectorDiagnostics,
                onOpenDigitalAssistantSettings = onOpenDigitalAssistantSettings,
                onOpenMultiAgentSheet = onOpenMultiAgentSheet,
                onToggleUse2dYuna = onToggleUse2dYuna,
                updateActions = updateActions
            )
        }
    }

    if (showAddGoalDialog) {
        AddLifeGoalDialog(
            onConfirm = { title, area, nextStep ->
                onAddLifeGoal(title, area, nextStep)
                showAddGoalDialog = false
            },
            onDismiss = { showAddGoalDialog = false }
        )
    }
}

@Composable
private fun MeProfileHeroCard(
    state: YunaUiState,
    onEditAccount: () -> Unit
) {
    val activeGoalsCount = state.lifeGoals.count { it.isActive }
    val modeLabel = if (state.aiModels.privateModeEnabled) {
        stringResource(R.string.ai_private_mode_active_badge)
    } else {
        stringResource(state.aiModels.brainMode.labelRes)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditAccount)
            .testTag("me_profile_hero_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.memory.userName.ifBlank { stringResource(R.string.app_name) },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$modeLabel • ${stringResource(state.selectedMode.labelRes)} mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MeStatPill(
                    label = "Streak",
                    value = "${state.focusTimer.currentStreakDays}d",
                    modifier = Modifier.weight(1f)
                )
                MeStatPill(
                    label = "Memories",
                    value = "${state.memoryRecords.size}",
                    modifier = Modifier.weight(1f)
                )
                MeStatPill(
                    label = "Goals",
                    value = "$activeGoalsCount",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MeStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DigitalAssistantSetupCard(
    isDefaultAssistant: Boolean,
    onOpenSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isDefaultAssistant) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
        },
        border = BorderStroke(
            1.dp,
            if (isDefaultAssistant) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("me_digital_assistant_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDefaultAssistant) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
            ) {
                Icon(
                    imageVector = if (isDefaultAssistant) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (isDefaultAssistant) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.digital_assistant_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        if (isDefaultAssistant) {
                            R.string.digital_assistant_active
                        } else {
                            R.string.digital_assistant_inactive
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("me_digital_assistant_button")
            ) {
                Text(
                    text = stringResource(
                        if (isDefaultAssistant) {
                            R.string.digital_assistant_manage
                        } else {
                            R.string.digital_assistant_cta
                        }
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LifeGoalsSectionCard(
    goals: List<LifeGoal>,
    onOpenAddDialog: () -> Unit,
    onUpdateProgress: (String, Int) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    val sorted = remember(goals) {
        goals.sortedWith(compareByDescending<LifeGoal> { it.isActive }.thenByDescending { it.updatedAtMs })
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("life_goals_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.life_goals_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onOpenAddDialog,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("life_goals_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.life_goals_add), maxLines = 1)
                }
            }

            if (sorted.isEmpty()) {
                Text(
                    text = stringResource(R.string.life_goals_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("life_goals_empty_text")
                )
            } else {
                sorted.forEachIndexed { idx, goal ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                    LifeGoalRow(
                        goal = goal,
                        onStepProgress = { delta ->
                            onUpdateProgress(goal.id, (goal.progressPercent + delta).coerceIn(0, 100))
                        },
                        onToggleActive = { onToggleActive(goal.id, !goal.isActive) },
                        onDelete = { onDeleteGoal(goal.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LifeGoalRow(
    goal: LifeGoal,
    onStepProgress: (Int) -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("life_goal_item_${goal.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (goal.isActive) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = goal.area.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (goal.isActive) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = goal.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (goal.isActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${goal.progressPercent}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (goal.nextStep.isNotBlank()) {
            Text(
                text = "Next: ${goal.nextStep}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        LinearProgressIndicator(
            progress = { goal.progressPercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onStepProgress(-25) },
                    modifier = Modifier.testTag("life_goal_minus_${goal.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease goal progress"
                    )
                }
                IconButton(
                    onClick = { onStepProgress(25) },
                    modifier = Modifier.testTag("life_goal_plus_${goal.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase goal progress"
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleActive,
                    modifier = Modifier.testTag("life_goal_toggle_${goal.id}")
                ) {
                    Icon(
                        imageVector = if (goal.isActive) Icons.Rounded.CheckCircle else Icons.Rounded.PauseCircleOutline,
                        contentDescription = if (goal.isActive) "Pause goal" else "Resume goal",
                        tint = if (goal.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("life_goal_delete_${goal.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete goal",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun MeStudioShortcutPill(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLifeGoalDialog(
    onConfirm: (String, LifeGoalArea, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var nextStep by remember { mutableStateOf("") }
    var area by remember { mutableStateOf(LifeGoalArea.PERSONAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 480.dp),
        title = { Text(stringResource(R.string.life_goals_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal") },
                    placeholder = { Text("Ship app update, pass exam, 5k run…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("life_goal_title_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LifeGoalArea.entries.forEach { entry ->
                        FilterChip(
                            selected = area == entry,
                            onClick = { area = entry },
                            label = { Text(entry.label) },
                            modifier = Modifier.testTag("life_goal_area_${entry.id}")
                        )
                    }
                }
                OutlinedTextField(
                    value = nextStep,
                    onValueChange = { nextStep = it },
                    label = { Text("Next tiny step (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("life_goal_next_step_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onConfirm(title, area, nextStep)
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("life_goal_save_button")
            ) {
                Text("Save goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        }
    )
}
