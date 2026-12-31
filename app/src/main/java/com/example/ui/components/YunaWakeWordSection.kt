package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.wake.WakeWordRuntimeStatus

@Composable
fun YunaWakeWordSection(
    enabled: Boolean,
    sensitivity: Float,
    pauseOnLowBattery: Boolean,
    runtimeStatus: WakeWordRuntimeStatus,
    voskInstalled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onTogglePauseLowBattery: (Boolean) -> Unit,
    onImportVoskModel: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    var showGuide by remember { mutableStateOf(false) }

    val statusTextRes = when (runtimeStatus) {
        WakeWordRuntimeStatus.OFF -> R.string.wake_status_off
        WakeWordRuntimeStatus.LISTENING_VOSK -> R.string.wake_status_listening_vosk
        WakeWordRuntimeStatus.LISTENING_LOCAL -> R.string.wake_status_listening_local
        WakeWordRuntimeStatus.HEARING_COMMAND -> R.string.wake_status_hearing_command
        WakeWordRuntimeStatus.PAUSED_LOW_BATTERY -> R.string.wake_status_paused_battery
        WakeWordRuntimeStatus.ERROR -> R.string.wake_status_error
    }
    val sensitivityLabelRes = when {
        sensitivity < 0.34f -> R.string.wake_sensitivity_strict
        sensitivity > 0.67f -> R.string.wake_sensitivity_sensitive
        else -> R.string.wake_sensitivity_balanced
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wake_word_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.wake_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (enabled && runtimeStatus != WakeWordRuntimeStatus.PAUSED_LOW_BATTERY) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.testTag("wake_word_status_badge")
                ) {
                    Text(
                        text = if (enabled) "On" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled && runtimeStatus != WakeWordRuntimeStatus.PAUSED_LOW_BATTERY) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Off-by-default wake word toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wake_enable_label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(statusTextRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("toggle_wake_word")
                )
            }

            Text(
                text = stringResource(R.string.wake_enable_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Sensitivity slider (helps noisy vs quiet rooms)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.wake_sensitivity_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(sensitivityLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("wake_sensitivity_label")
                    )
                }
                Slider(
                    value = sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wake_word_sensitivity_slider")
                )
            }

            // Pause on low battery toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (runtimeStatus == WakeWordRuntimeStatus.PAUSED_LOW_BATTERY) {
                        Icons.Rounded.BatteryAlert
                    } else {
                        Icons.Rounded.BatterySaver
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.wake_low_battery_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = pauseOnLowBattery,
                    onCheckedChange = onTogglePauseLowBattery,
                    modifier = Modifier.testTag("toggle_wake_word_low_battery")
                )
            }

            // Vosk offline model status + import button (zero-permission SAF)
            Text(
                text = stringResource(
                    if (voskInstalled) R.string.wake_vosk_ready
                    else R.string.wake_vosk_missing
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onImportVoskModel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_vosk_model_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wake_import_vosk), maxLines = 1)
                }
            }

            // Background activity guide button
            OutlinedButton(
                onClick = { showGuide = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_battery_guide_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.wake_bg_guide_button), maxLines = 1)
            }

            // Lock-screen privacy reminder
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.wake_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showGuide) {
        AlertDialog(
            onDismissRequest = { showGuide = false },
            modifier = Modifier.testTag("wake_bg_guide_dialog"),
            title = { Text(stringResource(R.string.wake_bg_guide_title)) },
            text = { Text(stringResource(R.string.wake_bg_guide_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showGuide = false
                        onOpenAppSettings()
                    },
                    modifier = Modifier.testTag("wake_bg_guide_open_settings")
                ) {
                    Text(stringResource(R.string.wake_bg_guide_open_settings))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGuide = false },
                    modifier = Modifier.testTag("wake_bg_guide_done")
                ) {
                    Text(stringResource(R.string.wake_bg_guide_done))
                }
            }
        )
    }
}
