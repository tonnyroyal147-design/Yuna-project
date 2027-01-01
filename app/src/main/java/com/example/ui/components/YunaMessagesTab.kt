package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.CallEventLog
import com.example.model.CallerPersonProfile
import com.example.model.InboxDraftChannel
import com.example.model.InboxDraftItem
import com.example.model.OutreachEmailDrafter
import com.example.model.OutreachLead
import com.example.model.YunaReminder
import com.example.model.YunaUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MessagesFilter(val id: String, val label: String) {
    ALL("all", "All"),
    CALLS("calls", "Calls & Memos"),
    DRAFTS("drafts", "Drafts"),
    REMINDERS("reminders", "Reminders")
}

@Composable
fun YunaMessagesTab(
    state: YunaUiState,
    onOpenCallAssistant: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenMorningBriefing: () -> Unit,
    onOpenOutreach: () -> Unit,
    onOpenOutreachDraft: (OutreachLead) -> Unit,
    onPlayCallMemo: (String) -> Unit,
    onDialNumber: (String) -> Unit,
    onSaveInboxDraft: (InboxDraftChannel, String, String, String, String) -> Unit,
    onSendInboxDraft: (InboxDraftItem) -> Unit,
    onDeleteInboxDraft: (String) -> Unit,
    onToggleReminder: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(MessagesFilter.ALL) }
    var showComposeDialog by remember { mutableStateOf(false) }
    var composeInitialChannel by remember { mutableStateOf(InboxDraftChannel.SMS) }
    var composeInitialName by remember { mutableStateOf("") }
    var composeInitialHandle by remember { mutableStateOf("") }
    var selectedPerson by remember { mutableStateOf<CallerPersonProfile?>(null) }

    val q = searchQuery.trim().lowercase()

    val filteredCalls = remember(state.callAssistant.callLogs, q, selectedFilter) {
        if (selectedFilter != MessagesFilter.ALL && selectedFilter != MessagesFilter.CALLS) {
            emptyList()
        } else {
            state.callAssistant.callLogs.filter { log ->
                q.isBlank() ||
                    log.callerLabel.lowercase().contains(q) ||
                    log.phoneNumber.lowercase().contains(q) ||
                    log.notes.lowercase().contains(q) ||
                    log.actionTaken.lowercase().contains(q)
            }
        }
    }

    val filteredDrafts = remember(state.inboxDrafts, q, selectedFilter) {
        if (selectedFilter != MessagesFilter.ALL && selectedFilter != MessagesFilter.DRAFTS) {
            emptyList()
        } else {
            state.inboxDrafts.filter { d ->
                q.isBlank() ||
                    d.recipient.lowercase().contains(q) ||
                    d.recipientHandle.lowercase().contains(q) ||
                    d.subject.lowercase().contains(q) ||
                    d.body.lowercase().contains(q)
            }
        }
    }

    val dueOutreachLeads = remember(state.outreachLeads, q, selectedFilter) {
        if (selectedFilter != MessagesFilter.ALL && selectedFilter != MessagesFilter.DRAFTS) {
            emptyList()
        } else {
            val now = System.currentTimeMillis()
            state.outreachLeads.filter { lead ->
                val matchesQuery = q.isBlank() ||
                    lead.company.lowercase().contains(q) ||
                    lead.contactName.lowercase().contains(q) ||
                    lead.email.lowercase().contains(q)
                OutreachEmailDrafter.isDueNow(lead, now) && matchesQuery
            }
        }
    }

    val filteredReminders = remember(state.reminders, q, selectedFilter) {
        if (selectedFilter != MessagesFilter.ALL && selectedFilter != MessagesFilter.REMINDERS) {
            emptyList()
        } else {
            state.reminders.filter { rem ->
                q.isBlank() || rem.message.lowercase().contains(q)
            }
        }
    }

    val knownPeople = state.callAssistant.knownPeople
    val hasAnyContent = filteredCalls.isNotEmpty() ||
        filteredDrafts.isNotEmpty() ||
        dueOutreachLeads.isNotEmpty() ||
        filteredReminders.isNotEmpty()

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .testTag("messages_tab_screen")
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.messages_tab_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.messages_tab_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { searchExpanded = !searchExpanded },
                        modifier = Modifier.testTag("messages_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search messages & calls"
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            composeInitialChannel = InboxDraftChannel.SMS
                            composeInitialName = ""
                            composeInitialHandle = ""
                            showComposeDialog = true
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("messages_compose_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.messages_compose_button))
                    }
                }
            }

            // Expandable Search Field
            item(key = "search_bar") {
                AnimatedVisibility(visible = searchExpanded) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search people, drafts, calls, reminders…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("messages_search_clear")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("messages_search_input")
                    )
                }
            }

            // People & Quick Actions Strip
            item(key = "people_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.messages_people_header),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenCallAssistant,
                            modifier = Modifier.testTag("messages_open_call_assistant")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call Assistant")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        QuickInboxTile(
                            label = "Briefing",
                            sublabel = "Today",
                            icon = Icons.Rounded.WbSunny,
                            onClick = onOpenMorningBriefing,
                            tag = "messages_quick_briefing"
                        )
                        QuickInboxTile(
                            label = "SMS Draft",
                            sublabel = "Messages",
                            icon = Icons.Rounded.Sms,
                            onClick = {
                                composeInitialChannel = InboxDraftChannel.SMS
                                composeInitialName = ""
                                composeInitialHandle = ""
                                showComposeDialog = true
                            },
                            tag = "messages_quick_sms"
                        )
                        QuickInboxTile(
                            label = "Email Draft",
                            sublabel = "Mail",
                            icon = Icons.Rounded.Email,
                            onClick = {
                                composeInitialChannel = InboxDraftChannel.EMAIL
                                composeInitialName = ""
                                composeInitialHandle = ""
                                showComposeDialog = true
                            },
                            tag = "messages_quick_email"
                        )
                        knownPeople.forEach { person ->
                            PersonQuickBubble(
                                person = person,
                                onClick = { selectedPerson = person }
                            )
                        }
                    }
                }
            }

            // Filter Chips
            item(key = "filter_chips") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    MessagesFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("messages_filter_${filter.id}")
                        )
                    }
                }
            }

            // Prepared Safe Drafts
            if (filteredDrafts.isNotEmpty()) {
                item(key = "drafts_header") {
                    SectionLabelRow(title = "Prepared drafts", count = filteredDrafts.size)
                }
                items(filteredDrafts, key = { "draft_${it.id}" }) { draft ->
                    InboxDraftRowCard(
                        draft = draft,
                        onSend = { onSendInboxDraft(draft) },
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText(draft.recipient, draft.body))
                        },
                        onDelete = { onDeleteInboxDraft(draft.id) }
                    )
                }
            }

            // Due Outreach Follow-ups
            if (dueOutreachLeads.isNotEmpty()) {
                item(key = "outreach_header") {
                    SectionLabelRow(title = "Follow-ups ready to review", count = dueOutreachLeads.size)
                }
                items(dueOutreachLeads, key = { "lead_${it.id}" }) { lead ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenOutreachDraft(lead) }
                            .testTag("messages_outreach_${lead.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lead.contactName.ifBlank { lead.company },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${lead.company} • Follow-up due",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onOpenOutreach) {
                                Text("Review")
                            }
                        }
                    }
                }
            }

            // Call Logs & Voice Memos
            if (filteredCalls.isNotEmpty()) {
                item(key = "calls_header") {
                    SectionLabelRow(title = "Calls & Voice Memos", count = filteredCalls.size)
                }
                items(filteredCalls, key = { "call_${it.id}" }) { log ->
                    CallEventMessageCard(
                        log = log,
                        onPlayMemo = { onPlayCallMemo(log.memoAudioPath) },
                        onReplySms = {
                            composeInitialChannel = InboxDraftChannel.SMS
                            composeInitialName = log.callerLabel
                            composeInitialHandle = log.phoneNumber
                            showComposeDialog = true
                        },
                        onDialBack = {
                            if (log.phoneNumber.isNotBlank()) {
                                onDialNumber(log.phoneNumber)
                            } else {
                                onOpenCallAssistant()
                            }
                        }
                    )
                }
            }

            // Reminders & Alerts
            if (filteredReminders.isNotEmpty()) {
                item(key = "reminders_header") {
                    SectionLabelRow(title = "Reminders & Alarms", count = filteredReminders.size)
                }
                items(filteredReminders, key = { "rem_${it.id}" }) { reminder ->
                    ReminderInboxCard(
                        reminder = reminder,
                        onToggle = { enabled -> onToggleReminder(reminder.id, enabled) },
                        onOpenAll = onOpenReminders
                    )
                }
            }

            // Empty State
            if (!hasAnyContent) {
                item(key = "empty_state") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("messages_empty_state")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.messages_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onOpenCallAssistant) {
                                    Text("Call Assistant")
                                }
                                Button(onClick = {
                                    composeInitialChannel = InboxDraftChannel.SMS
                                    composeInitialName = ""
                                    composeInitialHandle = ""
                                    showComposeDialog = true
                                }) {
                                    Text("Compose draft")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showComposeDialog) {
        ComposeInboxDraftDialog(
            initialChannel = composeInitialChannel,
            initialRecipient = composeInitialName,
            initialHandle = composeInitialHandle,
            onSaveDraft = { ch, recipient, handle, subject, body ->
                onSaveInboxDraft(ch, recipient, handle, subject, body)
                showComposeDialog = false
            },
            onSendNow = { ch, recipient, handle, subject, body ->
                val item = InboxDraftItem(
                    channel = ch,
                    recipient = recipient.ifBlank { handle.ifBlank { "Recipient" } },
                    recipientHandle = handle,
                    subject = subject,
                    body = body
                )
                onSaveInboxDraft(ch, item.recipient, handle, subject, body)
                onSendInboxDraft(item)
                showComposeDialog = false
            },
            onDismiss = { showComposeDialog = false }
        )
    }

    selectedPerson?.let { person ->
        AlertDialog(
            onDismissRequest = { selectedPerson = null },
            title = { Text(person.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (person.relationship.isNotBlank()) {
                        Text(person.relationship, style = MaterialTheme.typography.bodySmall)
                    }
                    if (person.phoneOrHandle.isNotBlank()) {
                        Text("Handle: ${person.phoneOrHandle}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (person.notes.isNotBlank()) {
                        Text(
                            person.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        composeInitialChannel = if (person.phoneOrHandle.contains("@")) {
                            InboxDraftChannel.EMAIL
                        } else {
                            InboxDraftChannel.SMS
                        }
                        composeInitialName = person.displayName
                        composeInitialHandle = person.phoneOrHandle
                        selectedPerson = null
                        showComposeDialog = true
                    }
                ) {
                    Text("Draft message")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (person.phoneOrHandle.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val num = person.phoneOrHandle
                                selectedPerson = null
                                onDialNumber(num)
                            }
                        ) {
                            Text("Dial")
                        }
                    }
                    TextButton(onClick = { selectedPerson = null }) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun SectionLabelRow(title: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickInboxTile(
    label: String,
    sublabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PersonQuickBubble(
    person: CallerPersonProfile,
    onClick: () -> Unit
) {
    val initials = person.displayName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifBlank { "?" }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = person.displayName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = person.preferredPlatform,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InboxDraftRowCard(
    draft: InboxDraftItem,
    onSend: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(draft.createdAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(draft.createdAtMs))
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inbox_draft_${draft.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = draft.channel.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = draft.recipient,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (draft.isSentOpened) "Opened • $dateStr" else dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (draft.subject.isNotBlank()) {
                Text(
                    text = draft.subject,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (draft.body.isNotBlank()) {
                Text(
                    text = draft.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onSend,
                    modifier = Modifier.testTag("inbox_draft_send_${draft.id}")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Open ${draft.channel.label} app")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onCopy) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy draft text",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("inbox_draft_delete_${draft.id}")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete draft",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CallEventMessageCard(
    log: CallEventLog,
    onPlayMemo: () -> Unit,
    onReplySms: () -> Unit,
    onDialBack: () -> Unit
) {
    val timeLabel = remember(log.timestampMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(log.timestampMs))
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("messages_call_${log.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Icon(
                        imageVector = if (log.memoAudioPath.isNotBlank()) Icons.Rounded.GraphicEq else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = log.callerLabel.ifBlank { log.phoneNumber.ifBlank { "Caller" } },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${log.platform} • ${log.direction} • ${log.actionTaken}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (log.notes.isNotBlank()) {
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (log.memoAudioPath.isNotBlank()) {
                    FilledTonalButton(onClick = onPlayMemo) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play memo")
                    }
                }
                OutlinedButton(onClick = onReplySms) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Text reply")
                }
                IconButton(onClick = onDialBack) {
                    Icon(Icons.Rounded.Call, contentDescription = "Dial back", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ReminderInboxCard(
    reminder: YunaReminder,
    onToggle: (Boolean) -> Unit,
    onOpenAll: () -> Unit
) {
    val whenLabel = remember(reminder.triggerAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(reminder.triggerAtMs))
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAll)
            .testTag("messages_reminder_${reminder.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = if (reminder.isAlarm) Icons.Rounded.Alarm else Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reminder.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${if (reminder.isAlarm) "Alarm" else "Reminder"} • $whenLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { onToggle(!reminder.enabled) }) {
                Text(if (reminder.enabled) "Active" else "Paused")
            }
        }
    }
}

@Composable
private fun ComposeInboxDraftDialog(
    initialChannel: InboxDraftChannel,
    initialRecipient: String,
    initialHandle: String,
    onSaveDraft: (InboxDraftChannel, String, String, String, String) -> Unit,
    onSendNow: (InboxDraftChannel, String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var channel by remember(initialChannel) { mutableStateOf(initialChannel) }
    var recipient by remember(initialRecipient) { mutableStateOf(initialRecipient) }
    var handle by remember(initialHandle) { mutableStateOf(initialHandle) }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .widthIn(max = 520.dp),
        title = { Text("Compose safe message") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(InboxDraftChannel.SMS, InboxDraftChannel.EMAIL).forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.label) },
                            modifier = Modifier.testTag("compose_channel_${ch.id}")
                        )
                    }
                }
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Recipient name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compose_recipient_input")
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = {
                        Text(if (channel == InboxDraftChannel.EMAIL) "Email address" else "Phone number")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compose_handle_input")
                )
                if (channel == InboxDraftChannel.EMAIL) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_subject_input")
                    )
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compose_body_input")
                )
                Text(
                    text = "Yuna saves drafts locally and opens your default app so you always press Send.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onSaveDraft(channel, recipient, handle, subject, body) },
                    enabled = recipient.isNotBlank() || handle.isNotBlank() || body.isNotBlank(),
                    modifier = Modifier.testTag("compose_save_draft_button")
                ) {
                    Text("Save draft")
                }
                Button(
                    onClick = { onSendNow(channel, recipient, handle, subject, body) },
                    enabled = handle.isNotBlank() || body.isNotBlank(),
                    modifier = Modifier.testTag("compose_send_via_app_button")
                ) {
                    Text("Open app")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
