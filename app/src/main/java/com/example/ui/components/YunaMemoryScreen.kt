package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.MemoryRecord

private fun classifyMemoryBucket(category: String): String {
    val c = category.trim().lowercase()
    return when {
        c.contains("name") || c.contains("profile") || c.contains("bio") ||
            c.contains("identity") || c.contains("pref") || c.contains("like") ||
            c.contains("about") -> "Profile"
        c.contains("topic") || c.contains("interest") || c.contains("hobby") ||
            c.contains("game") || c.contains("study") || c.contains("learn") ||
            c.contains("music") || c.contains("tech") -> "Topics"
        else -> "Areas"
    }
}

/**
 * Memory screen organized like Claude's Memory view:
 * Profile, Topics, and Areas grouped rounded cards with source + timestamps,
 * search/edit/delete, and a bottom "Tell Yuna what to change" quick bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YunaMemoryScreen(
    records: List<MemoryRecord>,
    onAddMemory: (text: String, category: String) -> Unit,
    onEditMemory: (id: String, newText: String, newCategory: String) -> Unit,
    onDeleteMemory: (id: String) -> Unit,
    onExportBackupJson: () -> String = { "[]" },
    onImportBackupJson: (String) -> Int = { 0 },
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedBucket by remember { mutableStateOf("All") }
    var quickNote by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<MemoryRecord?>(null) }
    var pendingDelete by remember { mutableStateOf<MemoryRecord?>(null) }

    val bucketCounts = remember(records) {
        val counts = mutableMapOf("All" to records.size, "Profile" to 0, "Topics" to 0, "Areas" to 0)
        records.forEach { rec ->
            val b = classifyMemoryBucket(rec.category)
            counts[b] = (counts[b] ?: 0) + 1
        }
        counts
    }

    val filtered = remember(records, searchQuery, selectedBucket) {
        val q = searchQuery.trim().lowercase()
        records.filter { rec ->
            val bucketMatches = selectedBucket == "All" ||
                classifyMemoryBucket(rec.category).equals(selectedBucket, ignoreCase = true)
            val queryMatches = q.isBlank() ||
                rec.text.lowercase().contains(q) ||
                rec.source.lowercase().contains(q) ||
                rec.category.lowercase().contains(q)
            bucketMatches && queryMatches
        }
    }

    val grouped = remember(filtered) {
        val map = linkedMapOf(
            "Profile" to mutableListOf<MemoryRecord>(),
            "Topics" to mutableListOf<MemoryRecord>(),
            "Areas" to mutableListOf<MemoryRecord>()
        )
        filtered.forEach { rec ->
            map.getOrPut(classifyMemoryBucket(rec.category)) { mutableListOf() }.add(rec)
        }
        map
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.memory_screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "What Yuna has learned about you",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showBackupDialog = true },
                    modifier = Modifier.testTag("memory_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = "Backup or restore memory",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(2.dp))
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("memory_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.memory_search_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_search_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                listOf("All", "Profile", "Topics", "Areas").forEach { bucket ->
                    val count = bucketCounts[bucket] ?: 0
                    FilterChip(
                        selected = selectedBucket == bucket,
                        onClick = { selectedBucket = bucket },
                        label = { Text("$bucket ($count)") },
                        modifier = Modifier.testTag("memory_filter_${bucket.lowercase()}")
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.memory_screen_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else {
                    grouped.forEach { (sectionTitle, items) ->
                        if (items.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = sectionTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${items.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        items.forEachIndexed { idx, rec ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                                    modifier = Modifier.padding(horizontal = 14.dp)
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { editingRecord = rec }
                                                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                                            ) {
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(
                                                        text = rec.text,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "${rec.source} • ${rec.formattedDate()}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { editingRecord = rec },
                                                    modifier = Modifier.testTag("memory_edit_button")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Edit,
                                                        contentDescription = "Edit memory",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { pendingDelete = rec },
                                                    modifier = Modifier.testTag("memory_delete_button")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete memory",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(18.dp)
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
            }

            // Bottom "Tell Yuna what to change" quick pill bar
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    OutlinedTextField(
                        value = quickNote,
                        onValueChange = { quickNote = it },
                        placeholder = {
                            Text(
                                "Tell Yuna what to change…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            val trimmed = quickNote.trim()
                            if (trimmed.isNotEmpty()) {
                                val inferred = when {
                                    trimmed.contains("name", ignoreCase = true) ||
                                        trimmed.contains("call me", ignoreCase = true) -> "Profile"
                                    trimmed.contains("like", ignoreCase = true) ||
                                        trimmed.contains("love", ignoreCase = true) ||
                                        trimmed.contains("study", ignoreCase = true) -> "Topics"
                                    else -> "Areas"
                                }
                                onAddMemory(trimmed, inferred)
                                quickNote = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_quick_change_input")
                    )
                    val canSubmit = quickNote.isNotBlank()
                    IconButton(
                        onClick = {
                            val trimmed = quickNote.trim()
                            if (trimmed.isNotEmpty()) {
                                val inferred = when {
                                    trimmed.contains("name", ignoreCase = true) ||
                                        trimmed.contains("call me", ignoreCase = true) -> "Profile"
                                    trimmed.contains("like", ignoreCase = true) ||
                                        trimmed.contains("love", ignoreCase = true) ||
                                        trimmed.contains("study", ignoreCase = true) -> "Topics"
                                    else -> "Areas"
                                }
                                onAddMemory(trimmed, inferred)
                                quickNote = ""
                            }
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .clip(CircleShape)
                            .testTag("memory_quick_change_submit")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Save memory change",
                            tint = if (canSubmit) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        MemoryEditorDialog(
            title = "Add memory",
            initialText = "",
            initialCategory = "Profile",
            onConfirm = { text, cat ->
                onAddMemory(text, cat)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    editingRecord?.let { rec ->
        MemoryEditorDialog(
            title = "Edit memory",
            initialText = rec.text,
            initialCategory = rec.category,
            onConfirm = { text, cat ->
                onEditMemory(rec.id, text, cat)
                editingRecord = null
            },
            onDismiss = { editingRecord = null }
        )
    }

    pendingDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete memory?") },
            text = { Text("Remove \"${rec.text}\" from saved memory?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMemory(rec.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("memory_delete_confirm")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showBackupDialog) {
        MemoryBackupDialog(
            recordCount = records.size,
            onCopyJson = {
                val json = onExportBackupJson()
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cb?.setPrimaryClip(ClipData.newPlainText("Yuna Memory Backup", json))
                json
            },
            onShareJson = {
                val json = onExportBackupJson()
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Yuna Memory Backup")
                    putExtra(Intent.EXTRA_TEXT, json)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(sendIntent, "Share memory backup"))
                }
            },
            onImportJson = onImportBackupJson,
            onDismiss = { showBackupDialog = false }
        )
    }
}

@Composable
internal fun MemoryBackupDialog(
    recordCount: Int,
    onCopyJson: () -> String,
    onShareJson: () -> Unit,
    onImportJson: (String) -> Int,
    onDismiss: () -> Unit
) {
    var restoreInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(max = 480.dp),
        title = { Text("Memory backup & restore") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Export $recordCount saved item(s) as JSON or paste a previous backup below to merge new items (duplicates are skipped).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = {
                            onCopyJson()
                            statusText = "Copied backup JSON to clipboard."
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_backup_copy")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy JSON", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            onShareJson()
                            statusText = "Opened share sheet."
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_backup_share")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", maxLines = 1)
                    }
                }
                OutlinedTextField(
                    value = restoreInput,
                    onValueChange = { restoreInput = it },
                    label = { Text("Paste backup JSON to restore") },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 88.dp, max = 160.dp)
                        .testTag("memory_restore_input")
                )
                statusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("memory_backup_status")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = onImportJson(restoreInput)
                    statusText = if (count > 0) {
                        restoreInput = ""
                        "Restored $count new item(s)."
                    } else {
                        "No new items added."
                    }
                },
                enabled = restoreInput.isNotBlank(),
                modifier = Modifier.testTag("memory_restore_confirm")
            ) {
                Text("Restore")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun MemoryEditorDialog(
    title: String,
    initialText: String,
    initialCategory: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    var category by remember(initialCategory) { mutableStateOf(initialCategory) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("What to remember") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_editor_text")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Profile", "Topics", "Areas").forEach { section ->
                        FilterChip(
                            selected = category.equals(section, ignoreCase = true),
                            onClick = { category = section },
                            label = { Text(section) }
                        )
                    }
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim(), category.trim().ifBlank { "Areas" }) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("memory_editor_save")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
