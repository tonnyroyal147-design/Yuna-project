package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.UserVoiceProfile
import com.example.model.VoicePresets
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.voice.LanguageDetector

@Composable
fun AutoLanguageSwitcherCard(
    autoSwitchEnabled: Boolean,
    preferredLanguageTag: String,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectPreferredLanguage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_language_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-switch language",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Match the target's text, speech, or caller country code automatically",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoSwitchEnabled,
                    onCheckedChange = onToggleAutoSwitch,
                    modifier = Modifier.testTag("auto_language_switch")
                )
            }

            if (autoSwitchEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = preferredLanguageTag == "auto",
                        onClick = { onSelectPreferredLanguage("auto") },
                        label = { Text("Auto detect") },
                        modifier = Modifier.testTag("voice_lang_chip_auto")
                    )
                    LanguageDetector.SUPPORTED_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = preferredLanguageTag.equals(lang.bcp47Tag, ignoreCase = true),
                            onClick = { onSelectPreferredLanguage(lang.bcp47Tag) },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("voice_lang_chip_${lang.iso639}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyVoiceCloneTab(
    voiceSettings: VoiceSettingsState,
    privateModeEnabled: Boolean,
    onStartRecordSample: (String, Boolean) -> Unit,
    onStopRecordSample: (String, Boolean) -> Unit,
    onImportVoiceSample: (String, Boolean) -> Unit,
    onCloneVoiceOnline: (UserVoiceProfile) -> Unit,
    onPlayVoiceSample: (UserVoiceProfile) -> Unit,
    onDeleteUserVoice: (UserVoiceProfile) -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onOpenCallAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    var profileName by remember { mutableStateOf("My Voice") }
    var consentChecked by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Record or Import card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Load your voice",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Record 10–60s of clear speech or import a WAV/M4A/MP3 clip.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it.take(40) },
                    label = { Text("Voice profile name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("my_voice_name_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = consentChecked,
                        onCheckedChange = { consentChecked = it },
                        modifier = Modifier.testTag("my_voice_consent_checkbox")
                    )
                    Text(
                        text = "This is my own voice, or I have explicit permission to use and clone it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (voiceSettings.isRecordingVoiceSample) {
                        Button(
                            onClick = { onStopRecordSample(profileName, consentChecked) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("my_voice_stop_record_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop & Save")
                        }
                    } else {
                        Button(
                            onClick = { onStartRecordSample(profileName, consentChecked) },
                            enabled = consentChecked && !voiceSettings.isCloningVoice,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("my_voice_record_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Record")
                        }
                    }

                    OutlinedButton(
                        onClick = { onImportVoiceSample(profileName, consentChecked) },
                        enabled = consentChecked && !voiceSettings.isRecordingVoiceSample && !voiceSettings.isCloningVoice,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("my_voice_import_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load Audio")
                    }
                }

                if (voiceSettings.isCloningVoice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Uploading sample to create your cloned voice…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = when {
                        privateModeEnabled ->
                            "Private mode is ON: samples stay strictly on-device for pitch calibration. Turn off Private mode to clone with ElevenLabs."
                        voiceSettings.elevenLabsKeySaved ->
                            "ElevenLabs key ready: tap Clone on any saved sample to create a real multilingual clone of your voice."
                        else ->
                            "Samples calibrate Yuna's pitch locally. Add your ElevenLabs API key in the Online tab for full neural voice cloning."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Saved user voices list
        if (voiceSettings.userVoiceProfiles.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No personal voice samples yet. Confirm consent above, then record or import a clip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            voiceSettings.userVoiceProfiles.forEach { uv ->
                val profile = VoicePresets.toUserVoiceProfile(uv)
                val isSelected = voiceSettings.selectedVoiceId == profile.id
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_voice_card_${uv.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (uv.isClonedOnline) Icons.Rounded.AutoAwesome else Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uv.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(VoicePresets.formatDuration(uv.durationSec))
                                        if (uv.estimatedPitchHz != null) {
                                            append(" • ~${uv.estimatedPitchHz.toInt()} Hz")
                                        }
                                        append(if (uv.isClonedOnline) " • Cloned online" else " • Local calibrated")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Active voice",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteUserVoice(uv) },
                                modifier = Modifier.testTag("delete_user_voice_${uv.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete voice profile",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(
                                onClick = { onPlayVoiceSample(uv) },
                                modifier = Modifier.testTag("play_sample_${uv.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sample")
                            }
                            TextButton(
                                onClick = { onPreviewVoice(profile) },
                                modifier = Modifier.testTag("preview_user_voice_${uv.id}")
                            ) {
                                Text("Test Speak")
                            }
                            if (!isSelected) {
                                Button(
                                    onClick = { onSelectVoice(profile) },
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("select_user_voice_${uv.id}")
                                ) {
                                    Text("Use Voice")
                                }
                            }
                            if (!uv.isClonedOnline && voiceSettings.elevenLabsKeySaved && !privateModeEnabled) {
                                OutlinedButton(
                                    onClick = { onCloneVoiceOnline(uv) },
                                    enabled = !voiceSettings.isCloningVoice,
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("clone_user_voice_${uv.id}")
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clone (ElevenLabs)")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Shortcut into Call Assistant
        OutlinedButton(
            onClick = onOpenCallAssistant,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("open_call_assistant_from_voice")
        ) {
            Text("Set up Call Assistant with My Voice")
        }
    }
}
