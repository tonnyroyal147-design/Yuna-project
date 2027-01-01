package com.example.ui.components

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.HandsModeSafetyPolicy
import com.example.model.HandsModeUiState
import com.example.model.HandsTaskStatus

data class HandsModeActions(
    val onToggleEnabled: (Boolean) -> Unit = {},
    val onAddAllowedPackage: (String) -> Unit = {},
    val onRemoveAllowedPackage: (String) -> Unit = {},
    val onStartTask: (String) -> Unit = {},
    val onStopTask: () -> Unit = {},
    val onConfirmAction: () -> Unit = {},
    val onCancelConfirm: () -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {}
)

/**
 * In-app sheet for configuring off-by-default Hands mode, managing allowed apps,
 * running a voice/text task, and inspecting recent step logs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YunaHandsModeSheet(
    handsState: HandsModeUiState,
    actions: HandsModeActions,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var packageInput by remember { mutableStateOf("") }
    var commandInput by remember { mutableStateOf("") }
    var packageError by remember { mutableStateOf<String?>(null) }

    val launchableApps = remember(context) {
        runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    val label = ri.loadLabel(pm).toString()
                    if (pkg == context.packageName) return@mapNotNull null
                    if (HandsModeSafetyPolicy.getHardBlockReason(pkg, label) != null) return@mapNotNull null
                    pkg to label
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PanTool,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.hands_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("hands_close_btn")) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            // Safety explanation card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.hands_safety_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Enable/disable switch (off by default)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.hands_enable_label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (handsState.serviceConnected) {
                                stringResource(R.string.hands_service_connected)
                            } else {
                                stringResource(R.string.hands_service_disconnected)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (handsState.serviceConnected) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    Switch(
                        checked = handsState.enabled,
                        onCheckedChange = actions.onToggleEnabled,
                        modifier = Modifier.testTag("hands_enable_switch")
                    )
                }
            }

            OutlinedButton(
                onClick = actions.onOpenAccessibilitySettings,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hands_open_accessibility_btn")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.hands_open_accessibility))
            }

            // Run a command / Emergency stop
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.hands_run_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                label = { Text(stringResource(R.string.hands_command_label)) },
                placeholder = { Text(stringResource(R.string.hands_command_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hands_command_input")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                listOf(
                    "🎬 Cut on Beat" to "edit video and cut on drum beats with captions",
                    "🎵 Arrange Stems" to "arrange 4/4 drum beat and stem levels in DAW",
                    "👁️ Learn from Video" to "learn from screen tutorial and execute in hands mode",
                    "⚡ Skydive GPT" to "skydive: follow on-screen workflow step-by-step"
                ).forEach { (label, prompt) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { commandInput = prompt }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            actions.onStartTask(commandInput.trim())
                        }
                    },
                    enabled = handsState.enabled && commandInput.isNotBlank() && !handsState.isActiveTask,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hands_start_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hands_start_btn))
                }
                Button(
                    onClick = actions.onStopTask,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hands_stop_btn")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hands_stop_btn))
                }
            }

            if (handsState.currentStepText.isNotBlank() || handsState.lastMessage.isNotBlank()) {
                Text(
                    text = "Step ${handsState.stepNumber}/${handsState.maxSteps}: ${handsState.currentStepText.ifBlank { handsState.lastMessage }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (handsState.status == HandsTaskStatus.AWAITING_CONFIRMATION && handsState.pendingConfirmation != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = actions.onConfirmAction,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hands_confirm_btn")
                    ) {
                        Text(stringResource(R.string.hands_confirm_allow))
                    }
                    OutlinedButton(
                        onClick = actions.onCancelConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hands_cancel_confirm_btn")
                    ) {
                        Text(stringResource(R.string.hands_confirm_cancel))
                    }
                }
            }

            // Allowed apps manager
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.hands_allowed_apps_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.hands_blocked_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = packageInput,
                    onValueChange = {
                        packageInput = it
                        packageError = null
                    },
                    label = { Text(stringResource(R.string.hands_package_label)) },
                    placeholder = { Text("com.example.notes") },
                    singleLine = true,
                    isError = packageError != null,
                    supportingText = packageError?.let { msg -> { Text(msg) } },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hands_package_input")
                )
                FilledTonalButton(
                    onClick = {
                        val pkg = packageInput.trim()
                        val block = HandsModeSafetyPolicy.getHardBlockReason(pkg)
                        when {
                            pkg.isBlank() || !pkg.contains('.') -> packageError = "Enter a valid package name."
                            pkg == context.packageName -> packageError = "Yuna cannot control herself."
                            block != null -> packageError = block
                            else -> {
                                actions.onAddAllowedPackage(pkg)
                                packageInput = ""
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("hands_add_package_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.hands_add_btn))
                }
            }

            if (handsState.allowedPackages.isEmpty()) {
                Text(
                    text = stringResource(R.string.hands_allowed_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                handsState.allowedPackages.sorted().forEach { pkg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = pkg,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { actions.onRemoveAllowedPackage(pkg) },
                                modifier = Modifier.testTag("hands_remove_${pkg}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove $pkg",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (launchableApps.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.hands_pick_installed),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                launchableApps.take(12).forEach { (pkg, label) ->
                    val alreadyAdded = handsState.allowedPackages.contains(pkg)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !alreadyAdded) { actions.onAddAllowedPackage(pkg) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text(
                                pkg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (alreadyAdded) "Allowed" else "Add",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (handsState.recentSteps.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = stringResource(R.string.hands_recent_steps),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                handsState.recentSteps.take(8).forEach { step ->
                    Text(
                        text = "• #${step.stepNumber}: ${step.actionSummary} — ${step.resultSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}
