package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CallAssistantState
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.service.CallJournalDocumentStore
import com.example.service.SocialCallLauncher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialCallLauncherCard(
    onPlaceCall: (CallPlatform, String, String, String) -> Unit,
    isDictatingMemo: Boolean = false,
    onDictateMemo: ((String) -> Unit) -> Unit = {},
    onCancelDictation: () -> Unit = {},
    onLogMemoOnly: (CallPlatform, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPlatform by remember { mutableStateOf(CallPlatform.PHONE) }
    var memoInput by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("") }
    var relationshipInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var extractBanner by remember { mutableStateOf<String?>(null) }

    val applyMemoExtraction: (String) -> Unit = { rawText ->
        val extracted = com.example.service.CallMemoExtractor.extract(rawText)
        if (extracted.callerName.isNotBlank()) targetInput = extracted.callerName
        if (extracted.relationship.isNotBlank()) relationshipInput = extracted.relationship
        if (extracted.platform != null) selectedPlatform = extracted.platform
        if (extracted.notes.isNotBlank()) noteInput = extracted.notes
        extractBanner = if (extracted.hasAnyField()) {
            "Extracted: ${extracted.summaryLabel()}"
        } else {
            "Couldn't detect structured details — type a name, relationship, or topic."
        }
    }

    val installedMap = remember(context) {
        CallPlatform.entries.associateWith { SocialCallLauncher.isInstalled(context, it) }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("social_call_launcher_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Call on Phone or Social Apps",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Opens the app or logs caller, date, time, platform & details from a quick memo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Call Memo -> Auto-Extract section
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    OutlinedTextField(
                        value = memoInput,
                        onValueChange = { memoInput = it.take(280) },
                        label = { Text("Quick voice or typed call memo") },
                        placeholder = { Text("e.g. Sarah, my sister, called on WhatsApp about dinner at 7") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("call_memo_extract_input")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isDictatingMemo) {
                            Button(
                                onClick = onCancelDictation,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("call_memo_dictate_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Listening…", maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onDictateMemo { spoken ->
                                        memoInput = spoken.take(280)
                                        applyMemoExtraction(spoken)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("call_memo_dictate_button")
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Dictate Memo", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { applyMemoExtraction(memoInput) },
                            enabled = memoInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("call_memo_extract_button")
                        ) {
                            Text("Extract Details", maxLines = 1)
                        }
                    }
                    extractBanner?.let { banner ->
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("call_memo_extract_status")
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                CallPlatform.entries.forEach { platform ->
                    val installed = installedMap[platform] == true
                    val label = if (installed) platform.displayName else "${platform.displayName} (Not installed)"
                    FilterChip(
                        selected = selectedPlatform == platform,
                        onClick = { selectedPlatform = platform },
                        label = { Text(label) },
                        modifier = Modifier.testTag("call_platform_${platform.id}")
                    )
                }
            }

            OutlinedTextField(
                value = targetInput,
                onValueChange = { targetInput = it.take(60) },
                label = { Text("Name, phone number, or @handle") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("social_call_target_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = relationshipInput,
                    onValueChange = { relationshipInput = it.take(40) },
                    label = { Text("Who are they?") },
                    placeholder = { Text("e.g. Mom, Client") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("social_call_rel_input")
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(160) },
                    label = { Text("Call detail") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("social_call_note_input")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        val cleanTarget = targetInput.trim()
                        if (cleanTarget.isNotBlank()) {
                            onPlaceCall(
                                selectedPlatform,
                                cleanTarget,
                                relationshipInput.trim(),
                                noteInput.trim()
                            )
                            memoInput = ""
                            targetInput = ""
                            relationshipInput = ""
                            noteInput = ""
                            extractBanner = null
                        }
                    },
                    enabled = targetInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("social_call_submit_button")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Call via ${selectedPlatform.displayName} & Log", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val cleanTarget = targetInput.trim()
                        if (cleanTarget.isNotBlank()) {
                            onLogMemoOnly(
                                selectedPlatform,
                                cleanTarget,
                                relationshipInput.trim(),
                                noteInput.trim(),
                                "Incoming"
                            )
                            memoInput = ""
                            targetInput = ""
                            relationshipInput = ""
                            noteInput = ""
                            extractBanner = "Saved to Call Journal."
                        }
                    },
                    enabled = targetInput.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("social_call_log_only_button")
                ) {
                    Text("Log Only", maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallJournalDocumentCard(
    state: CallAssistantState,
    onExportDocument: () -> Unit,
    onShareDocument: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPreview by remember { mutableStateOf(false) }
    val sizeKb = (state.journalFileSizeBytes / 1024.0).coerceAtLeast(if (state.journalFileSizeBytes > 0) 0.1 else 0.0)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("call_journal_doc_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = CallJournalDocumentStore.DOCUMENT_FILE_NAME,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.callLogs.size} call(s) • ${state.knownPeople.size} person profile(s) • ${String.format(Locale.US, "%.1f KB", sizeKb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Stored privately on this phone with date, time, caller name, platform, relationship, and notes. Export or share it anytime as a document file.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { showPreview = !showPreview },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_journal_preview_button")
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showPreview) "Hide Doc" else "View Doc")
                }
                OutlinedButton(
                    onClick = onExportDocument,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_journal_export_button")
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Copy")
                }
                OutlinedButton(
                    onClick = onShareDocument,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_journal_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            AnimatedVisibility(visible = showPreview) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_journal_preview_text")
                ) {
                    Text(
                        text = state.journalPreviewText.ifBlank { "# Yuna Call Journal\n\nNo calls recorded yet." },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun KnownPeopleCard(
    people: List<CallerPersonProfile>,
    onSavePerson: (CallerPersonProfile) -> Unit,
    onDeletePerson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPerson by remember { mutableStateOf<CallerPersonProfile?>(null) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("known_people_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "People Yuna Knows",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Yuna learns who calls you and who you call so she remembers them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (people.isEmpty()) {
                Text(
                    text = "No caller profiles yet. Place or answer a call and Yuna will start learning them automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                people.take(20).forEach { person ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("person_row_${person.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append(person.displayName)
                                        if (person.relationship.isNotBlank()) append(" • ${person.relationship}")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${person.preferredPlatform} • ${person.callCount} call(s) • Last ${fmt.format(Date(person.lastCalledAtMs))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (person.phoneOrHandle.isNotBlank()) {
                                    Text(
                                        text = person.phoneOrHandle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (person.notes.isNotBlank()) {
                                    Text(
                                        text = person.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { editingPerson = person },
                                modifier = Modifier.testTag("edit_person_${person.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit person details")
                            }
                            IconButton(
                                onClick = { onDeletePerson(person.id) },
                                modifier = Modifier.testTag("delete_person_${person.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove person",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                    }
                }
            }
        }
    }

    editingPerson?.let { person ->
        EditPersonDialog(
            person = person,
            onDismiss = { editingPerson = null },
            onSave = { updated ->
                onSavePerson(updated)
                editingPerson = null
            }
        )
    }
}

@Composable
private fun EditPersonDialog(
    person: CallerPersonProfile,
    onDismiss: () -> Unit,
    onSave: (CallerPersonProfile) -> Unit
) {
    var name by remember(person.id) { mutableStateOf(person.displayName) }
    var relationship by remember(person.id) { mutableStateOf(person.relationship) }
    var phoneOrHandle by remember(person.id) { mutableStateOf(person.phoneOrHandle) }
    var notes by remember(person.id) { mutableStateOf(person.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Caller Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it.take(60) },
                    label = { Text("Who are they to you?") },
                    placeholder = { Text("Mom, Friend, Work, Client") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = phoneOrHandle,
                    onValueChange = { phoneOrHandle = it.take(60) },
                    label = { Text("Phone or @handle") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("Notes / Details") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        person.copy(
                            displayName = name.trim().ifBlank { person.displayName },
                            relationship = relationship.trim(),
                            phoneOrHandle = phoneOrHandle.trim(),
                            notes = notes.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_person_dialog_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CallEventDetailDialog(
    entry: CallEventLog,
    isRecordingMemo: Boolean,
    isDictatingMemo: Boolean = false,
    onDismiss: () -> Unit,
    onSaveDetails: (String, String, String, String) -> Unit,
    onStartMemo: (String) -> Unit,
    onStopMemo: () -> Unit,
    onPlayMemo: (String) -> Unit,
    onDictateMemo: ((String) -> Unit) -> Unit = {},
    onCancelDictation: () -> Unit = {}
) {
    var quickMemoDraft by remember(entry.id) { mutableStateOf("") }
    var name by remember(entry.id) { mutableStateOf(entry.callerLabel) }
    var relationship by remember(entry.id) { mutableStateOf(entry.relationship) }
    var notes by remember(entry.id) { mutableStateOf(entry.notes) }
    var extractStatus by remember(entry.id) { mutableStateOf<String?>(null) }

    val applyExtraction: (String) -> Unit = { spoken ->
        val extracted = com.example.service.CallMemoExtractor.extract(spoken)
        if (extracted.callerName.isNotBlank()) name = extracted.callerName
        if (extracted.relationship.isNotBlank()) relationship = extracted.relationship
        if (extracted.notes.isNotBlank()) notes = extracted.notes
        extractStatus = extracted.summaryLabel()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Call Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${entry.direction} • ${entry.platform} • ${entry.languageName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = quickMemoDraft,
                    onValueChange = { quickMemoDraft = it.take(240) },
                    label = { Text("Dictate or paste memo to auto-fill") },
                    placeholder = { Text("e.g. Alex is my client, wants deck tomorrow") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_memo_extract_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isDictatingMemo) {
                        Button(
                            onClick = onCancelDictation,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dialog_memo_dictate_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Listening…")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onDictateMemo { spoken ->
                                    quickMemoDraft = spoken.take(240)
                                    applyExtraction(spoken)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dialog_memo_dictate_button")
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Dictate")
                        }
                    }
                    OutlinedButton(
                        onClick = { applyExtraction(quickMemoDraft) },
                        enabled = quickMemoDraft.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dialog_memo_extract_button")
                    ) {
                        Text("Auto-Fill")
                    }
                }
                extractStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Caller name") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_caller_name_input")
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it.take(60) },
                    label = { Text("Who are they to you?") },
                    placeholder = { Text("e.g. Sister, Manager, Delivery") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_caller_rel_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("Call notes & details learned") },
                    minLines = 2,
                    modifier = Modifier.testTag("dialog_caller_notes_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isRecordingMemo) {
                        Button(
                            onClick = onStopMemo,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop Audio")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onStartMemo(entry.id) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Audio Memo")
                        }
                    }
                    if (entry.memoAudioPath.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onPlayMemo(entry.memoAudioPath) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play")
                        }
                    }
                }
                Text(
                    text = "Voice memos record from your mic when you tap Audio Memo (Android blocks silent in-call uplink recording).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveDetails(entry.id, name.trim(), relationship.trim(), notes.trim())
                    onDismiss()
                },
                modifier = Modifier.testTag("save_call_detail_button")
            ) {
                Text("Save to Doc")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
