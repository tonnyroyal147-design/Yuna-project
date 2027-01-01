package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
import com.example.model.BuiltInSkillPresets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PendingSkillProposal
import com.example.model.SkillPolicyGuard
import com.example.model.SkillStep
import com.example.model.SkillToolType
import com.example.model.YunaSkill
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YunaSkillsScreen(
    skills: List<YunaSkill>,
    onProposeSkill: (YunaSkill, isEdit: Boolean) -> Unit,
    onImportSkillFile: () -> Unit,
    onToggleSkillEnabled: (String, Boolean) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onRunSkill: (YunaSkill) -> Unit,
    onOpenMultiAgentSheet: () -> Unit = {},
    onInstallMultiAgentSkill: () -> Unit = {},
    onInstallCreatorSkills: () -> Unit = {},
    onOpenHandsMode: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingSkill by remember { mutableStateOf<YunaSkill?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var pendingDeleteSkill by remember { mutableStateOf<YunaSkill?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("skills_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.skills_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.skills_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("skills_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.skills_safety_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            val hasSwarmPreset = skills.any { it.id == BuiltInSkillPresets.MULTI_AGENT_SWARM_ID }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skills_multi_agent_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Multi-Agent Swarm + Aegis",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasSwarmPreset) {
                                "Say \"swarm <task>\" or launch parallel agents here"
                            } else {
                                "Add parallel Scout, Analyst, Builder & Aegis agents"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (hasSwarmPreset) {
                                onDismiss()
                                onOpenMultiAgentSheet()
                            } else {
                                onInstallMultiAgentSkill()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("skills_multi_agent_action")
                    ) {
                        Text(if (hasSwarmPreset) "Open Hub" else "Install", maxLines = 1)
                    }
                }
            }

            val hasCreatorPreset = skills.any { it.id == BuiltInSkillPresets.CREATOR_STUDIO_SKILL_ID }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skills_creator_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PanTool,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Creator Studio & Skydive",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasCreatorPreset) {
                                "Say \"hands: edit video\" or tap Quick Ball to control"
                            } else {
                                "Install Video Editing, Music & Screen Learner skills"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (hasCreatorPreset) {
                                onDismiss()
                                onOpenHandsMode()
                            } else {
                                onInstallCreatorSkills()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("skills_creator_action")
                    ) {
                        Text(if (hasCreatorPreset) "Hands Mode" else "Install", maxLines = 1)
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        isCreatingNew = true
                        editingSkill = YunaSkill(
                            name = "",
                            triggerPhrases = emptyList(),
                            instructions = "",
                            steps = listOf(SkillStep(SkillToolType.REPLY, "")),
                            source = "Manual"
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skills_new_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.skills_new_button), maxLines = 1)
                }

                OutlinedButton(
                    onClick = onImportSkillFile,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skills_import_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.skills_import_button), maxLines = 1)
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
            ) {
                if (skills.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.skills_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(skills, key = { it.id }) { skill ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (skill.enabled) 0.55f else 0.28f
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_card_${skill.id}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = skill.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${skill.steps.size} step(s) · ${skill.source} · ${skill.formattedDate()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = skill.enabled,
                                        onCheckedChange = { onToggleSkillEnabled(skill.id, it) },
                                        modifier = Modifier.testTag("skill_toggle_${skill.id}")
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    skill.triggerPhrases.forEach { trig ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        ) {
                                            Text(
                                                text = "\"$trig\"",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = skill.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilledTonalButton(
                                        onClick = { onRunSkill(skill) },
                                        enabled = skill.enabled,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("skill_run_${skill.id}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.skills_run_button), maxLines = 1)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = {
                                            isCreatingNew = false
                                            editingSkill = skill
                                        },
                                        modifier = Modifier.testTag("skill_edit_${skill.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = stringResource(R.string.cd_edit_skill)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteSkill = skill },
                                        modifier = Modifier.testTag("skill_delete_${skill.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.cd_delete_skill),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingSkill?.let { target ->
        SkillEditorDialog(
            initial = target,
            isNew = isCreatingNew,
            onDismiss = { editingSkill = null },
            onPreviewAndApprove = { candidate ->
                editingSkill = null
                onProposeSkill(candidate, !isCreatingNew)
            }
        )
    }

    pendingDeleteSkill?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSkill = null },
            title = { Text(stringResource(R.string.skills_delete_title)) },
            text = { Text(stringResource(R.string.skills_delete_body, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteSkill = null
                        onDeleteSkill(target.id)
                    },
                    modifier = Modifier.testTag("skills_confirm_delete_button")
                ) {
                    Text(stringResource(R.string.skills_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSkill = null }) {
                    Text(stringResource(R.string.update_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SkillEditorDialog(
    initial: YunaSkill,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onPreviewAndApprove: (YunaSkill) -> Unit
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var triggersText by remember(initial.id) { mutableStateOf(initial.triggerPhrases.joinToString(", ")) }
    var instructions by remember(initial.id) { mutableStateOf(initial.instructions) }
    val steps = remember(initial.id) {
        mutableStateListOf<SkillStep>().apply {
            addAll(initial.steps.ifEmpty { listOf(SkillStep(SkillToolType.REPLY, "")) })
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (isNew) R.string.skills_create_title else R.string.skills_edit_title)
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.skills_name_label)) },
                    placeholder = { Text(stringResource(R.string.skills_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_editor_name")
                )

                OutlinedTextField(
                    value = triggersText,
                    onValueChange = {
                        triggersText = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.skills_triggers_label)) },
                    placeholder = { Text(stringResource(R.string.skills_triggers_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_editor_triggers")
                )

                OutlinedTextField(
                    value = instructions,
                    onValueChange = {
                        instructions = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.skills_instructions_label)) },
                    placeholder = { Text(stringResource(R.string.skills_instructions_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_editor_instructions")
                )

                HorizontalDivider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.skills_steps_label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (steps.size < SkillPolicyGuard.MAX_STEPS) {
                        TextButton(
                            onClick = { steps.add(SkillStep(SkillToolType.REPLY, "")) },
                            modifier = Modifier.testTag("skill_editor_add_step")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.skills_add_step))
                        }
                    }
                }

                steps.forEachIndexed { idx, step ->
                    var toolMenuExpanded by remember(idx, steps.size) { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = { toolMenuExpanded = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${step.tool.title}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = toolMenuExpanded,
                                        onDismissRequest = { toolMenuExpanded = false }
                                    ) {
                                        SkillToolType.entries.forEach { toolOption ->
                                            DropdownMenuItem(
                                                text = { Text(toolOption.title) },
                                                onClick = {
                                                    steps[idx] = step.copy(tool = toolOption)
                                                    toolMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                if (steps.size > 1) {
                                    IconButton(onClick = { steps.removeAt(idx) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.cd_delete_step),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = step.argumentTemplate,
                                onValueChange = { next ->
                                    steps[idx] = step.copy(argumentTemplate = next)
                                    validationError = null
                                },
                                label = { Text(step.tool.argumentHint) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val triggerList = triggersText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val candidate = initial.copy(
                        id = if (isNew) UUID.randomUUID().toString() else initial.id,
                        name = name.trim(),
                        triggerPhrases = triggerList,
                        instructions = instructions.trim(),
                        steps = steps.toList()
                    )
                    SkillPolicyGuard.validate(candidate)
                        .onSuccess { onPreviewAndApprove(it) }
                        .onFailure { validationError = it.message ?: "Check skill fields." }
                },
                modifier = Modifier.testTag("skill_editor_preview_button")
            ) {
                Text(stringResource(R.string.skills_preview_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.update_action_cancel))
            }
        }
    )
}

/**
 * Plain-words approval modal shown BEFORE any new, edited, imported, or Idea Lab skill is saved.
 */
@Composable
fun SkillApprovalDialog(
    proposal: PendingSkillProposal,
    onApproveSave: () -> Unit,
    onReject: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReject,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(
                    if (proposal.isEdit) R.string.skills_approve_edit_title else R.string.skills_approve_title
                )
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = proposal.plainWordsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(12.dp)
                            .testTag("skill_approval_plain_words")
                    )
                }
                Text(
                    text = proposal.safetyNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onApproveSave,
                modifier = Modifier.testTag("skill_approval_confirm_button")
            ) {
                Text(stringResource(R.string.skills_approve_save_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onReject,
                modifier = Modifier.testTag("skill_approval_reject_button")
            ) {
                Text(stringResource(R.string.skills_reject_button))
            }
        }
    )
}
