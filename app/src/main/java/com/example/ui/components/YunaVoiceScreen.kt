package com.example.ui.components

import com.example.model.YunaExpression
import com.example.wake.WakeWordRuntimeStatus
import androidx.compose.material3.Switch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.model.VoiceSource
import com.example.model.VoiceStyleHelper
import com.example.ui.CallAndVoiceCloneActions
import com.example.voice.SherpaOnnxTtsEngine

/** Voice controls that used to sit in Settings; they now live only on this screen. */
data class VoiceHomeControls(
    val voiceRepliesEnabled: Boolean,
    val onToggleVoiceReplies: (Boolean) -> Unit,
    val wakeWordEnabled: Boolean,
    val wakeWordSensitivity: Float,
    val wakeWordPauseLowBattery: Boolean,
    val wakeWordStatus: WakeWordRuntimeStatus,
    val voskModelInstalled: Boolean,
    val onToggleWakeWord: (Boolean) -> Unit,
    val onWakeWordSensitivityChange: (Float) -> Unit,
    val onToggleWakeWordLowBattery: (Boolean) -> Unit,
    val onImportVoskModel: () -> Unit,
    val onOpenAppSettings: () -> Unit,
    val voiceCutenessOffset: Float,
    val onCutenessChange: (Float) -> Unit,
    val onPreviewMood: (YunaExpression) -> Unit
)

@Composable
private fun VoiceGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

private enum class VoiceTab {
    PHONE,
    MY_VOICE,
    ONLINE,
    DOWNLOADED
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YunaVoiceScreen(
    voiceSettings: VoiceSettingsState,
    onClose: () -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onStopPreview: () -> Unit,
    onDeleteVoice: (VoiceProfile) -> Unit,
    onRestoreHiddenVoices: () -> Unit,
    onSelectPhoneEngine: (String) -> Unit,
    onDownloadMorePhoneVoices: () -> Unit,
    onRefreshPhoneVoices: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onStylePromptChange: (String) -> Unit,
    onSaveElevenLabsKey: (String) -> Unit,
    onDeleteElevenLabsKey: () -> Unit,
    onSaveCustomElevenVoice: (String, String) -> Unit,
    onImportPiperFolder: () -> Unit,
    onImportPiperZip: () -> Unit,
    onDismissFallbackNotice: () -> Unit,
    onRunOfflineVoiceTest: () -> Unit = {},
    privateModeEnabled: Boolean = false,
    sherpaBundled: Boolean = remember { SherpaOnnxTtsEngine.isNativeLibraryBundled() },
    callAndCloneActions: CallAndVoiceCloneActions = CallAndVoiceCloneActions(),
    home: VoiceHomeControls? = null
) {
    BackHandler(onBack = onClose)

    var selectedTab by remember { mutableStateOf(VoiceTab.PHONE) }
    var elevenKeyDraft by remember { mutableStateOf("") }
    var elevenKeyVisible by remember { mutableStateOf(false) }
    var customIdDraft by remember(voiceSettings.elevenLabsCustomVoiceId) {
        mutableStateOf(voiceSettings.elevenLabsCustomVoiceId)
    }
    var customNameDraft by remember(voiceSettings.elevenLabsCustomVoiceName) {
        mutableStateOf(voiceSettings.elevenLabsCustomVoiceName)
    }

    val activeProfile = remember(voiceSettings) { voiceSettings.resolveSelectedProfile() }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("voice_settings_screen")
    ) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("voice_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_screen_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Active: ${activeProfile.name} (${activeProfile.localeLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (privateModeEnabled) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_private_mode_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.voice_private_mode_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Fallback warning banner when an online or offline voice fell back to phone TTS
                voiceSettings.lastFallbackNotice?.let { notice ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_fallback_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.voice_fallback_banner_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            IconButton(
                                onClick = onDismissFallbackNotice,
                                modifier = Modifier.testTag("voice_dismiss_fallback_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Lip-sync & hands-free reassurance strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.voice_mouth_sync_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                VoiceGroupHeader("Listening: how she hears you")
                home?.let { h ->
                    YunaWakeWordSection(
                        enabled = h.wakeWordEnabled,
                        sensitivity = h.wakeWordSensitivity,
                        pauseOnLowBattery = h.wakeWordPauseLowBattery,
                        runtimeStatus = h.wakeWordStatus,
                        voskInstalled = h.voskModelInstalled,
                        onToggleEnabled = h.onToggleWakeWord,
                        onSensitivityChange = h.onWakeWordSensitivityChange,
                        onTogglePauseLowBattery = h.onToggleWakeWordLowBattery,
                        onImportVoskModel = h.onImportVoskModel,
                        onOpenAppSettings = h.onOpenAppSettings
                    )
                }

                // Offline Speech & Voice Self-Test Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_offline_check_card")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflineBolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline Mic & Voice Check",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Verify speech input (On-Device / Vosk) and voice replies with no internet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        voiceSettings.offlineReadinessMessage?.let { reportText ->
                            val isReady = voiceSettings.offlineReadinessReady == true
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isReady) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_offline_check_status")
                            ) {
                                Text(
                                    text = reportText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isReady) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onRunOfflineVoiceTest,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("voice_run_offline_check_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Test Offline Mic & Voice")
                        }
                    }
                }

                VoiceGroupHeader("Speaking: how she sounds")
                home?.let { h ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_voice_replies),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = h.voiceRepliesEnabled,
                            onCheckedChange = h.onToggleVoiceReplies,
                            modifier = Modifier.testTag("toggle_voice_replies")
                        )
                    }
                }

                // Speed, pitch, and style card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.voice_controls_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Speed slider
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.voice_speed_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format("%.2fx", voiceSettings.speed),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Slider(
                                value = voiceSettings.speed,
                                onValueChange = onSpeedChange,
                                valueRange = 0.6f..1.6f,
                                modifier = Modifier.testTag("voice_speed_slider")
                            )
                        }

                        // Pitch slider
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.voice_pitch_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format("%.2fx", voiceSettings.pitch),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Slider(
                                value = voiceSettings.pitch,
                                onValueChange = onPitchChange,
                                valueRange = 0.7f..1.5f,
                                modifier = Modifier.testTag("voice_pitch_slider")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Style box (for voices supporting style instructions)
                        OutlinedTextField(
                            value = voiceSettings.stylePrompt,
                            onValueChange = onStylePromptChange,
                            enabled = activeProfile.supportsStyle,
                            label = { Text(stringResource(R.string.voice_style_label)) },
                            placeholder = { Text(stringResource(R.string.voice_style_placeholder)) },
                            supportingText = {
                                if (!activeProfile.supportsStyle) {
                                    Text(stringResource(R.string.voice_style_unsupported))
                                } else {
                                    Text("Applies to Gemini TTS, ElevenLabs, and subtle phone voice tone.")
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_style_input")
                        )

                        if (activeProfile.supportsStyle) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                VoiceStyleHelper.STYLE_SUGGESTIONS.forEach { tag ->
                                    val present = voiceSettings.stylePrompt.lowercase().contains(tag)
                                    FilterChip(
                                        selected = present,
                                        onClick = {
                                            val current = voiceSettings.stylePrompt
                                                .split(",")
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                                .toMutableList()
                                            if (current.any { it.equals(tag, ignoreCase = true) }) {
                                                current.removeAll { it.equals(tag, ignoreCase = true) }
                                            } else {
                                                current.add(tag)
                                            }
                                            onStylePromptChange(current.joinToString(", "))
                                        },
                                        label = { Text(tag) },
                                        modifier = Modifier.testTag("voice_style_chip_$tag")
                                    )
                                }
                            }
                        }
                    }
                }

                home?.let { h ->
                    CuteVoiceSection(
                        voiceCutenessOffset = h.voiceCutenessOffset,
                        onCutenessChange = h.onCutenessChange,
                        onPreviewVoice = h.onPreviewMood
                    )
                }

                // Auto-switch target language card
                AutoLanguageSwitcherCard(
                    autoSwitchEnabled = voiceSettings.autoSwitchLanguage,
                    preferredLanguageTag = voiceSettings.preferredLanguageTag,
                    onToggleAutoSwitch = callAndCloneActions.onToggleVoiceAutoLanguage,
                    onSelectPreferredLanguage = callAndCloneActions.onSelectVoicePreferredLanguage
                )

                VoiceGroupHeader("Choose or import a voice")
                // Category tabs
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = selectedTab == VoiceTab.PHONE,
                        onClick = { selectedTab = VoiceTab.PHONE },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.voice_tab_phone)) },
                        modifier = Modifier.testTag("voice_tab_phone")
                    )
                    FilterChip(
                        selected = selectedTab == VoiceTab.MY_VOICE,
                        onClick = { selectedTab = VoiceTab.MY_VOICE },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("My Voice") },
                        modifier = Modifier.testTag("voice_tab_my_voice")
                    )
                    FilterChip(
                        selected = selectedTab == VoiceTab.ONLINE,
                        onClick = { selectedTab = VoiceTab.ONLINE },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.voice_tab_online)) },
                        modifier = Modifier.testTag("voice_tab_online")
                    )
                    FilterChip(
                        selected = selectedTab == VoiceTab.DOWNLOADED,
                        onClick = { selectedTab = VoiceTab.DOWNLOADED },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.voice_tab_downloaded)) },
                        modifier = Modifier.testTag("voice_tab_downloaded")
                    )
                }

                when (selectedTab) {
                    VoiceTab.PHONE -> PhoneVoicesTab(
                        voiceSettings = voiceSettings,
                        onSelectEngine = onSelectPhoneEngine,
                        onDownloadMore = onDownloadMorePhoneVoices,
                        onRefresh = onRefreshPhoneVoices,
                        onSelectVoice = onSelectVoice,
                        onPreviewVoice = onPreviewVoice,
                        onStopPreview = onStopPreview,
                        onDeleteVoice = onDeleteVoice
                    )

                    VoiceTab.MY_VOICE -> MyVoiceCloneTab(
                        voiceSettings = voiceSettings,
                        privateModeEnabled = privateModeEnabled,
                        onStartRecordSample = callAndCloneActions.onStartRecordVoiceSample,
                        onStopRecordSample = callAndCloneActions.onStopRecordVoiceSample,
                        onImportVoiceSample = callAndCloneActions.onImportVoiceSample,
                        onCloneVoiceOnline = callAndCloneActions.onCloneVoiceOnline,
                        onPlayVoiceSample = callAndCloneActions.onPlayVoiceSample,
                        onDeleteUserVoice = callAndCloneActions.onDeleteUserVoice,
                        onSelectVoice = onSelectVoice,
                        onPreviewVoice = onPreviewVoice,
                        onOpenCallAssistant = callAndCloneActions.onOpenCallAssistant
                    )

                    VoiceTab.ONLINE -> OnlineVoicesTab(
                        voiceSettings = voiceSettings,
                        elevenKeyDraft = elevenKeyDraft,
                        elevenKeyVisible = elevenKeyVisible,
                        customIdDraft = customIdDraft,
                        customNameDraft = customNameDraft,
                        onElevenKeyDraftChange = { elevenKeyDraft = it },
                        onToggleKeyVisible = { elevenKeyVisible = !elevenKeyVisible },
                        onSaveKey = {
                            if (elevenKeyDraft.isNotBlank()) {
                                onSaveElevenLabsKey(elevenKeyDraft.trim())
                                elevenKeyDraft = ""
                            }
                        },
                        onDeleteKey = onDeleteElevenLabsKey,
                        onCustomIdChange = { customIdDraft = it },
                        onCustomNameChange = { customNameDraft = it },
                        onApplyCustomVoice = {
                            onSaveCustomElevenVoice(customIdDraft.trim(), customNameDraft.trim())
                        },
                        onSelectVoice = onSelectVoice,
                        onPreviewVoice = onPreviewVoice,
                        onStopPreview = onStopPreview,
                        onDeleteVoice = onDeleteVoice
                    )

                    VoiceTab.DOWNLOADED -> DownloadedVoicesTab(
                        voiceSettings = voiceSettings,
                        sherpaBundled = sherpaBundled,
                        onImportFolder = onImportPiperFolder,
                        onImportZip = onImportPiperZip,
                        onSelectVoice = onSelectVoice,
                        onPreviewVoice = onPreviewVoice,
                        onStopPreview = onStopPreview,
                        onDeleteVoice = onDeleteVoice
                    )
                }

                if (voiceSettings.hiddenVoiceIds.isNotEmpty()) {
                    TextButton(
                        onClick = onRestoreHiddenVoices,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("voice_restore_hidden_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_restore_presets))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneVoicesTab(
    voiceSettings: VoiceSettingsState,
    onSelectEngine: (String) -> Unit,
    onDownloadMore: () -> Unit,
    onRefresh: () -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onStopPreview: () -> Unit,
    onDeleteVoice: (VoiceProfile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Installed engines selector + Download more button
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.voice_engine_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("voice_refresh_phone_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh voices",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (voiceSettings.installedEngines.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        voiceSettings.installedEngines.forEach { eng ->
                            FilterChip(
                                selected = voiceSettings.selectedPhoneEngine == eng.packageName,
                                onClick = { onSelectEngine(eng.packageName) },
                                label = { Text(eng.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("voice_engine_${eng.packageName}")
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Using system default TextToSpeech engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onDownloadMore,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_download_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.voice_download_more))
                }
            }
        }

        voiceSettings.visiblePhoneVoices().forEach { profile ->
            VoiceItemCard(
                profile = profile,
                isActive = voiceSettings.selectedVoiceId == profile.id,
                isPreviewing = voiceSettings.previewingVoiceId == profile.id,
                onSelect = { onSelectVoice(profile) },
                onPreview = { onPreviewVoice(profile) },
                onStopPreview = onStopPreview,
                onDelete = { onDeleteVoice(profile) }
            )
        }
    }
}

@Composable
private fun OnlineVoicesTab(
    voiceSettings: VoiceSettingsState,
    elevenKeyDraft: String,
    elevenKeyVisible: Boolean,
    customIdDraft: String,
    customNameDraft: String,
    onElevenKeyDraftChange: (String) -> Unit,
    onToggleKeyVisible: () -> Unit,
    onSaveKey: () -> Unit,
    onDeleteKey: () -> Unit,
    onCustomIdChange: (String) -> Unit,
    onCustomNameChange: (String) -> Unit,
    onApplyCustomVoice: () -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onStopPreview: () -> Unit,
    onDeleteVoice: (VoiceProfile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.voice_gemini_section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        voiceSettings.visibleGeminiVoices().forEach { profile ->
            VoiceItemCard(
                profile = profile,
                isActive = voiceSettings.selectedVoiceId == profile.id,
                isPreviewing = voiceSettings.previewingVoiceId == profile.id,
                onSelect = { onSelectVoice(profile) },
                onPreview = { onPreviewVoice(profile) },
                onStopPreview = onStopPreview,
                onDelete = { onDeleteVoice(profile) }
            )
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.voice_eleven_section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // ElevenLabs encrypted API key card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (voiceSettings.elevenLabsKeySaved) Icons.Rounded.Lock else Icons.Rounded.Key,
                        contentDescription = null,
                        tint = if (voiceSettings.elevenLabsKeySaved) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            if (voiceSettings.elevenLabsKeySaved) {
                                R.string.voice_eleven_key_saved
                            } else {
                                R.string.voice_eleven_key_missing
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = elevenKeyDraft,
                    onValueChange = onElevenKeyDraftChange,
                    label = { Text(stringResource(R.string.voice_eleven_key_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (elevenKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(
                            onClick = onToggleKeyVisible,
                            modifier = Modifier.testTag("voice_eleven_toggle_visibility")
                        ) {
                            Icon(
                                imageVector = if (elevenKeyVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = if (elevenKeyVisible) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_eleven_key_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSaveKey,
                        enabled = elevenKeyDraft.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_eleven_save_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_eleven_save_key))
                    }
                    if (voiceSettings.elevenLabsKeySaved) {
                        OutlinedButton(
                            onClick = onDeleteKey,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("voice_eleven_delete_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.voice_eleven_delete_key))
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedTextField(
                    value = customIdDraft,
                    onValueChange = onCustomIdChange,
                    label = { Text(stringResource(R.string.voice_eleven_custom_id_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_eleven_custom_id_input")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = customNameDraft,
                        onValueChange = onCustomNameChange,
                        label = { Text(stringResource(R.string.voice_eleven_custom_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_eleven_custom_name_input")
                    )
                    OutlinedButton(
                        onClick = onApplyCustomVoice,
                        enabled = customIdDraft.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("voice_eleven_apply_custom_button")
                    ) {
                        Text(stringResource(R.string.voice_eleven_apply_custom))
                    }
                }
            }
        }

        voiceSettings.visibleElevenVoices().forEach { profile ->
            VoiceItemCard(
                profile = profile,
                isActive = voiceSettings.selectedVoiceId == profile.id,
                isPreviewing = voiceSettings.previewingVoiceId == profile.id,
                onSelect = { onSelectVoice(profile) },
                onPreview = { onPreviewVoice(profile) },
                onStopPreview = onStopPreview,
                onDelete = { onDeleteVoice(profile) }
            )
        }
    }
}

@Composable
private fun DownloadedVoicesTab(
    voiceSettings: VoiceSettingsState,
    sherpaBundled: Boolean,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onStopPreview: () -> Unit,
    onDeleteVoice: (VoiceProfile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.voice_piper_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.voice_piper_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!sherpaBundled) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.voice_piper_engine_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onImportFolder,
                        enabled = !voiceSettings.isImportingPiper,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_import_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_import_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onImportZip,
                        enabled = !voiceSettings.isImportingPiper,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("voice_import_zip_button")
                    ) {
                        Text(stringResource(R.string.voice_import_zip))
                    }
                }

                if (voiceSettings.isImportingPiper) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Checking voice package files…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                voiceSettings.importErrorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_import_error")
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                voiceSettings.importStatusMessage?.let { ok ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_import_success")
                    ) {
                        Text(
                            text = ok,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        val piperProfiles = voiceSettings.allPiperProfiles()
        if (piperProfiles.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.voice_piper_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            piperProfiles.forEach { profile ->
                VoiceItemCard(
                    profile = profile,
                    isActive = voiceSettings.selectedVoiceId == profile.id,
                    isPreviewing = voiceSettings.previewingVoiceId == profile.id,
                    onSelect = { onSelectVoice(profile) },
                    onPreview = { onPreviewVoice(profile) },
                    onStopPreview = onStopPreview,
                    onDelete = { onDeleteVoice(profile) }
                )
            }
        }
    }
}

@Composable
private fun VoiceItemCard(
    profile: VoiceProfile,
    isActive: Boolean,
    isPreviewing: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_card_${profile.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${profile.localeLabel} • ${profile.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isActive) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.voice_active),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = if (isPreviewing) onStopPreview else onPreview,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("voice_preview_${profile.id}")
                ) {
                    Icon(
                        imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(if (isPreviewing) R.string.voice_stop_preview else R.string.voice_preview),
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onSelect,
                    enabled = !isActive,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_use_${profile.id}")
                ) {
                    Text(
                        stringResource(if (isActive) R.string.voice_active else R.string.voice_use),
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("voice_delete_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.voice_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
