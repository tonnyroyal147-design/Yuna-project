package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LeadStage
import com.example.model.OutreachEmailDraft
import com.example.model.OutreachEmailDrafter
import com.example.model.OutreachLead
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YunaOutreachSheet(
    leads: List<OutreachLead>,
    activeDraft: OutreachEmailDraft?,
    onAddLead: (company: String, contact: String, email: String, pitch: String, notes: String, followUpDays: Int) -> Unit,
    onCycleStage: (String) -> Unit,
    onScheduleFollowUp: (String, Int) -> Unit,
    onOpenDraft: (OutreachLead) -> Unit,
    onUpdateDraft: (String, String, String) -> Unit,
    onPolishDraftWithAi: () -> Unit,
    onCopyDraft: (OutreachEmailDraft) -> Unit,
    onApproveAndSendDraft: (OutreachEmailDraft) -> Unit,
    onDismissDraft: () -> Unit,
    onDeleteLead: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddForm by remember { mutableStateOf(false) }
    var stageFilter by remember { mutableStateOf<LeadStage?>(null) }

    var company by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pitch by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var followUpDays by remember { mutableIntStateOf(2) }

    val nowMs = System.currentTimeMillis()
    val dueCount = remember(leads, nowMs) { OutreachEmailDrafter.dueOrOverdueCount(leads, nowMs) }
    val filteredLeads = remember(leads, stageFilter) {
        if (stageFilter == null) leads else leads.filter { it.stage == stageFilter }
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
                .testTag("outreach_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.BusinessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.outreach_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.outreach_summary, leads.size, dueCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (dueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showAddForm = !showAddForm },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("add_lead_toggle_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.outreach_add_lead), maxLines = 1)
                }
            }

            if (showAddForm) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        OutlinedTextField(
                            value = company,
                            onValueChange = { company = it },
                            label = { Text(stringResource(R.string.outreach_company_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lead_company_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = contact,
                                onValueChange = { contact = it },
                                label = { Text(stringResource(R.string.outreach_contact_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lead_contact_input")
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text(stringResource(R.string.outreach_email_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lead_email_input")
                            )
                        }
                        OutlinedTextField(
                            value = pitch,
                            onValueChange = { pitch = it },
                            label = { Text(stringResource(R.string.outreach_pitch_label)) },
                            placeholder = { Text(stringResource(R.string.outreach_pitch_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lead_pitch_input")
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(stringResource(R.string.outreach_notes_label)) },
                            maxLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = stringResource(R.string.outreach_follow_up_in),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            listOf(1, 2, 3, 7).forEach { days ->
                                FilterChip(
                                    selected = followUpDays == days,
                                    onClick = { followUpDays = days },
                                    label = { Text("${days}d") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (company.isNotBlank()) {
                                    onAddLead(company, contact, email, pitch, notes, followUpDays)
                                    company = ""
                                    contact = ""
                                    email = ""
                                    pitch = ""
                                    notes = ""
                                    showAddForm = false
                                }
                            },
                            enabled = company.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_lead_button")
                        ) {
                            Text(stringResource(R.string.outreach_save_lead))
                        }
                    }
                }
            }

            // Stage filter row
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = stageFilter == null,
                    onClick = { stageFilter = null },
                    label = { Text(stringResource(R.string.outreach_filter_all)) }
                )
                LeadStage.entries.forEach { st ->
                    FilterChip(
                        selected = stageFilter == st,
                        onClick = { stageFilter = if (stageFilter == st) null else st },
                        label = { Text(stringResource(st.labelRes)) }
                    )
                }
            }

            if (filteredLeads.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.outreach_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                filteredLeads.forEachIndexed { idx, lead ->
                    val isDue = OutreachEmailDrafter.isDueNow(lead, nowMs)
                    val dateLabel = if (lead.followUpAtMs > 0L) {
                        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(lead.followUpAtMs))
                    } else null

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            if (isDue) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lead_card_$idx")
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
                                        text = lead.company,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        lead.contactName.takeIf { it.isNotBlank() },
                                        lead.email.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                FilterChip(
                                    selected = lead.stage == LeadStage.WON,
                                    onClick = { onCycleStage(lead.id) },
                                    label = { Text(stringResource(lead.stage.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag("lead_stage_chip_$idx")
                                )
                            }

                            if (lead.servicePitch.isNotBlank()) {
                                Text(
                                    text = lead.servicePitch,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (lead.notes.isNotBlank()) {
                                Text(
                                    text = lead.notes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (dateLabel != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (isDue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isDue) "Follow-up due ($dateLabel)" else "Follow-up: $dateLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isDue) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isDue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = { onOpenDraft(lead) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("draft_email_button_$idx")
                                ) {
                                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.outreach_draft_email), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onScheduleFollowUp(lead.id, 3) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("remind_lead_button_$idx")
                                ) {
                                    Text("+3d", maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onDeleteLead(lead.id) },
                                    modifier = Modifier.testTag("delete_lead_button_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_lead),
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

    if (activeDraft != null) {
        AlertDialog(
            onDismissRequest = onDismissDraft,
            modifier = Modifier.testTag("email_approval_dialog"),
            title = { Text(stringResource(R.string.outreach_approval_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.outreach_approval_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = activeDraft.toEmail,
                        onValueChange = { onUpdateDraft(it, activeDraft.subject, activeDraft.body) },
                        label = { Text(stringResource(R.string.outreach_to_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = activeDraft.subject,
                        onValueChange = { onUpdateDraft(activeDraft.toEmail, it, activeDraft.body) },
                        label = { Text(stringResource(R.string.outreach_subject_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("draft_subject_input")
                    )
                    OutlinedTextField(
                        value = activeDraft.body,
                        onValueChange = { onUpdateDraft(activeDraft.toEmail, activeDraft.subject, it) },
                        label = { Text(stringResource(R.string.outreach_body_label)) },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("draft_body_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onPolishDraftWithAi,
                            enabled = !activeDraft.isPolishing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("polish_draft_ai_button")
                        ) {
                            if (activeDraft.isPolishing) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.outreach_polish_ai), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onCopyDraft(activeDraft) },
                            modifier = Modifier.testTag("copy_draft_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onApproveAndSendDraft(activeDraft) },
                    modifier = Modifier.testTag("approve_open_email_button")
                ) {
                    Text(stringResource(R.string.outreach_approve_send))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDraft) {
                    Text(stringResource(R.string.settings_cancel))
                }
            }
        )
    }
}
