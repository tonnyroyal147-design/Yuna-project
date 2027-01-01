package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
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
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.AvatarMaskState
import com.example.model.CallAssistantMode
import com.example.model.CallAssistantState
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.model.VoiceProfile
import com.example.voice.CallerLanguageResolver
import com.example.voice.LanguageDetector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CallSection(val title: String, val hint: String) {
    MENU("Call Assistant", ""),
    SETUP("Setup and rules", "Permissions and how calls are handled"),
    CALL("Make a call", "Phone and social apps, with a memo"),
    GREETING("Greeting and language", "What Yuna says, and the SMS reply"),
    HISTORY("Call history", "Recent calls and the call journal"),
    PEOPLE("People", "Who Yuna knows"),
    AVATAR("Avatar mask", "Hide your face with a character")
}

@Composable
fun YunaCallAssistantScreen(
    state: CallAssistantState,
    activeVoice: VoiceProfile,
    onClose: () -> Unit,
    onOpenVoiceStudio: () -> Unit,
    onRequestScreeningRole: () -> Unit,
    onRequestCallPermissions: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMode: (CallAssistantMode) -> Unit,
    onToggleAutoAnswer: (Boolean) -> Unit,
    onToggleSpeakerphone: (Boolean) -> Unit,
    onToggleAutoLanguage: (Boolean) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onUpdateGreeting: (String) -> Unit,
    onUpdateSmsTemplate: (String) -> Unit,
    onTestGreeting: (String) -> Unit,
    onClearCallLogs: () -> Unit,
    onPlaceSocialCall: (CallPlatform, String, String, String) -> Unit = { _, _, _, _ -> },
    onExportCallJournal: () -> Unit = {},
    onShareCallJournal: () -> Unit = {},
    onSavePersonProfile: (CallerPersonProfile) -> Unit = {},
    onDeletePersonProfile: (String) -> Unit = {},
    onUpdateCallEntryDetails: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onStartCallMemo: (String) -> Unit = {},
    onStopCallMemo: () -> Unit = {},
    onPlayCallMemo: (String) -> Unit = {},
    onDictateCallMemo: ((String) -> Unit) -> Unit = {},
    onCancelMemoDictation: () -> Unit = {},
    onLogCallMemoOnly: (CallPlatform, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    avatarMask: AvatarMaskState = AvatarMaskState(),
    onToggleAvatarMask: (Boolean) -> Unit = {},
    onSelectAvatarPersona: (AvatarMaskPersona) -> Unit = {},
    onSelectAvatarBackdrop: (AvatarMaskBackdrop) -> Unit = {},
    onSelectAvatarExpression: (AvatarMaskExpression) -> Unit = {},
    onToggleAvatarFaceTracking: (Boolean) -> Unit = {},
    onOpenCallAvatarStage: () -> Unit = {},
    onPinFloatingAvatar: () -> Unit = {}
) {
    var section by remember { mutableStateOf(CallSection.MENU) }
    fun goBack() {
        if (section == CallSection.MENU) {
            onClose()
        } else {
            section = CallSection.MENU
        }
    }
    BackHandler { goBack() }
    val pageScroll = remember(section) { ScrollState(0) }

    var testPhoneInput by remember { mutableStateOf("") }
    var greetingDraft by remember(state.defaultGreeting) { mutableStateOf(state.defaultGreeting) }
    var smsDraft by remember(state.smsFallbackTemplate) { mutableStateOf(state.smsFallbackTemplate) }
    var editingCallEntry by remember { mutableStateOf<CallEventLog?>(null) }
    val resolvedPreviewLang = remember(state.targetLanguageOverride, state.autoSwitchLanguage, testPhoneInput) {
        CallerLanguageResolver.resolveTargetLanguage(
            overrideTag = state.targetLanguageOverride,
            autoSwitch = state.autoSwitchLanguage,
            callerNumber = testPhoneInput.ifBlank { null },
            spokenOrTextSample = null
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("call_assistant_screen")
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
                    .verticalScroll(pageScroll)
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
                        onClick = { goBack() },
                        modifier = Modifier.testTag("call_assistant_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (section == CallSection.MENU) "Call Assistant" else section.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Voice: ${activeVoice.name} • Language: ${resolvedPreviewLang.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (section == CallSection.MENU) {
                    // Honest Android telephony audio notice
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = "Android blocks injecting synthetic audio or silent call recording inside cellular/VoIP uplinks. Yuna launches Phone and social app calls, speaks greetings on speakerphone when allowed, and saves every call detail + optional voice memo into your on-device document file.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // Built-in diagnostics + 1-tap voice test
                    YunaCallDiagnosticsCard(
                        state = state,
                        activeVoiceName = activeVoice.name,
                        resolvedLanguageName = resolvedPreviewLang.displayName,
                        onRequestScreeningRole = onRequestScreeningRole,
                        onRequestCallPermissions = onRequestCallPermissions,
                        onTestGreeting = { onTestGreeting(state.defaultGreeting) },
                        onOpenVoiceStudio = onOpenVoiceStudio
                    )

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            CallSection.entries.filter { it != CallSection.MENU }.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { section = item }
                                        .padding(horizontal = 18.dp, vertical = 14.dp)
                                        .testTag("call_section_${item.name.lowercase()}")
                                ) {
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        item.hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (section == CallSection.SETUP) {
                    // Permissions & Setup card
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Setup & Permissions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            PermissionStatusRow(
                                title = "Caller Screening Role",
                                subtitle = "Detects incoming calls without reading call logs",
                                granted = state.hasScreeningRole,
                                actionLabel = "Set Up",
                                onAction = onRequestScreeningRole,
                                testTag = "call_role_button"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            PermissionStatusRow(
                                title = "Auto-Answer Permission",
                                subtitle = "Allows Yuna to answer ringing calls on request",
                                granted = state.hasAnswerPermission && state.hasPhoneStatePermission,
                                actionLabel = "Allow",
                                onAction = onRequestCallPermissions,
                                testTag = "call_perms_button"
                            )
                        }
                    }

                    // Call Handling Rules card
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
                            SwitchSettingRow(
                                title = "Enable Call Assistant",
                                subtitle = "Screen incoming calls & prepare multilingual replies",
                                checked = state.enabled,
                                onCheckedChange = onToggleEnabled,
                                testTag = "call_assistant_enable_switch"
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                CallAssistantMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = state.mode == mode,
                                        onClick = { onSelectMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("call_mode_${mode.id}")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            SwitchSettingRow(
                                title = "Auto-answer incoming calls",
                                subtitle = "Wait 1.6s, answer, and greet in target language",
                                checked = state.autoAnswerEnabled,
                                onCheckedChange = onToggleAutoAnswer,
                                testTag = "call_auto_answer_switch"
                            )

                            SwitchSettingRow(
                                title = "Speak greeting on speakerphone",
                                subtitle = "Routes your greeting aloud so callers hear it clearly",
                                checked = state.autoSpeakerphoneEnabled,
                                onCheckedChange = onToggleSpeakerphone,
                                testTag = "call_speakerphone_switch"
                            )
                        }
                    }
                }
                if (section == CallSection.CALL) {
                    // Make a call on Phone or social apps + Quick Call Memo auto-extraction
                    SocialCallLauncherCard(
                        onPlaceCall = onPlaceSocialCall,
                        isDictatingMemo = state.isDictatingMemo,
                        onDictateMemo = onDictateCallMemo,
                        onCancelDictation = onCancelMemoDictation,
                        onLogMemoOnly = onLogCallMemoOnly
                    )
                }
                if (section == CallSection.GREETING) {
                    // Voice & Auto-Language Card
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Voice: ${activeVoice.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = activeVoice.localeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenVoiceStudio,
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .testTag("call_open_voice_studio_button")
                                ) {
                                    Text("My Voice")
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Text(
                                text = "Auto language switching is set once, in Settings, Voice.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = state.targetLanguageOverride == "auto",
                                    onClick = { onSelectTargetLanguage("auto") },
                                    label = { Text("Auto") },
                                    modifier = Modifier.testTag("call_lang_auto")
                                )
                                LanguageDetector.SUPPORTED_LANGUAGES.forEach { lang ->
                                    FilterChip(
                                        selected = state.targetLanguageOverride.equals(lang.bcp47Tag, ignoreCase = true),
                                        onClick = { onSelectTargetLanguage(lang.bcp47Tag) },
                                        label = { Text(lang.displayName) },
                                        modifier = Modifier.testTag("call_lang_${lang.iso639}")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = greetingDraft,
                                onValueChange = {
                                    greetingDraft = it.take(300)
                                    onUpdateGreeting(greetingDraft)
                                },
                                label = { Text("Default English greeting") },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("call_greeting_input")
                            )

                            OutlinedTextField(
                                value = smsDraft,
                                onValueChange = {
                                    smsDraft = it.take(300)
                                    onUpdateSmsTemplate(smsDraft)
                                },
                                label = { Text("Quick SMS reply template") },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("call_sms_template_input")
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            OutlinedTextField(
                                value = testPhoneInput,
                                onValueChange = { testPhoneInput = it.take(24) },
                                label = { Text("Preview caller number (e.g. +33, +81, +254)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("call_test_number_input")
                            )

                            Button(
                                onClick = { onTestGreeting(testPhoneInput) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("call_test_greeting_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Greeting (${resolvedPreviewLang.displayName})")
                            }
                        }
                    }
                }
                if (section == CallSection.HISTORY) {
                    // Recent Call Activity
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Recent Call Activity",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state.callLogs.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClearCallLogs,
                                        modifier = Modifier.testTag("call_logs_clear_button")
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear")
                                    }
                                }
                            }

                            if (state.callLogs.isEmpty()) {
                                Text(
                                    text = "Incoming calls handled by Yuna will appear here with the detected language.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val fmt = remember { SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.getDefault()) }
                                state.callLogs.take(20).forEach { log ->
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = buildString {
                                                        append(log.callerLabel)
                                                        if (log.relationship.isNotBlank()) append(" • ${log.relationship}")
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${log.direction} • ${log.platform} • ${fmt.format(Date(log.timestampMs))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${log.languageName} • ${log.actionTaken}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (log.notes.isNotBlank()) {
                                                    Text(
                                                        text = log.notes,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (log.memoAudioPath.isNotBlank()) {
                                                    Text(
                                                        text = "Voice note memo attached",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { editingCallEntry = log },
                                                modifier = Modifier.testTag("edit_call_entry_${log.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = "Add or edit call details"
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                                }
                            }
                        }
                    }

                    // Local Call Journal document card
                    CallJournalDocumentCard(
                        state = state,
                        onExportDocument = onExportCallJournal,
                        onShareDocument = onShareCallJournal
                    )
                }
                if (section == CallSection.PEOPLE) {
                    // People Yuna Knows card
                    KnownPeopleCard(
                        people = state.knownPeople,
                        onSavePerson = onSavePersonProfile,
                        onDeletePerson = onDeletePersonProfile
                    )
                }
                if (section == CallSection.AVATAR) {
                    // VTuber Character Avatar Identity Mask for live calls
                    AvatarIdentityMaskCard(
                        state = avatarMask,
                        title = "Live Call Avatar Mask (Hide Face)",
                        subtitle = "Hide your identity behind a voice-synced character avatar on live calls or screen-share stages.",
                        showCallButtons = true,
                        onToggleMask = onToggleAvatarMask,
                        onSelectPersona = onSelectAvatarPersona,
                        onSelectBackdrop = onSelectAvatarBackdrop,
                        onSelectExpression = onSelectAvatarExpression,
                        onToggleFaceTracking = onToggleAvatarFaceTracking,
                        onOpenCallAvatarStage = onOpenCallAvatarStage,
                        onPinFloatingAvatar = onPinFloatingAvatar
                    )
                }
            }
        }
    }

    editingCallEntry?.let { entry ->
        val latest = state.callLogs.firstOrNull { it.id == entry.id } ?: entry
        CallEventDetailDialog(
            entry = latest,
            isRecordingMemo = state.isRecordingCallMemo && state.activeMemoCallId == latest.id,
            isDictatingMemo = state.isDictatingMemo,
            onDismiss = { editingCallEntry = null },
            onSaveDetails = onUpdateCallEntryDetails,
            onStartMemo = onStartCallMemo,
            onStopMemo = onStopCallMemo,
            onPlayMemo = onPlayCallMemo,
            onDictateMemo = onDictateCallMemo,
            onCancelDictation = onCancelMemoDictation
        )
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        } else {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
