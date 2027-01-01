package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectorKind
import com.example.model.ConnectorSecurity
import com.example.model.PendingConnectorCallPrompt
import com.example.model.YunaConnector
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectorsManagerSection(
    connectors: List<YunaConnector>,
    busyConnectorId: String?,
    isPrivateOrOffline: Boolean,
    onSaveConnector: (connector: YunaConnector, rawToken: String?, clearToken: Boolean) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit,
    onTestConnector: (String) -> Unit,
    onRunConnectorTool: (connectorId: String, toolName: String, argsJson: String) -> Unit,
    onDeleteConnector: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingConnector by remember { mutableStateOf<YunaConnector?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var runTarget by remember { mutableStateOf<Pair<YunaConnector, String>?>(null) }
    val activeCount = connectors.count { it.isEnabled }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("connectors_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.connectors_title, activeCount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.connectors_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("connector_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (isPrivateOrOffline) {
                Text(
                    text = "Private or Offline mode is active — external connectors are paused.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (connectors.isEmpty()) {
                Text(
                    text = stringResource(R.string.connectors_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("connectors_empty_text")
                )
            } else {
                connectors.forEach { conn ->
                    val isBusy = busyConnectorId == conn.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (conn.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connector_card_${conn.id}")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = conn.kind.shortBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conn.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = conn.hostLabel() + if (conn.hasToken) " · Key saved" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = conn.isEnabled,
                                    onCheckedChange = { onToggleConnector(conn.id, it) },
                                    modifier = Modifier.testTag("connector_toggle_${conn.id}")
                                )
                            }

                            if (conn.lastStatus.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val statusIcon = when (conn.lastTestOk) {
                                        true -> Icons.Rounded.CheckCircle
                                        false -> Icons.Rounded.ErrorOutline
                                        null -> Icons.Rounded.CloudDone
                                    }
                                    val statusTint = when (conn.lastTestOk) {
                                        true -> MaterialTheme.colorScheme.primary
                                        false -> MaterialTheme.colorScheme.error
                                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Icon(statusIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = conn.lastStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusTint,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Discovered / available tools
                            val tools = conn.activeToolsForChat()
                            if (tools.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    tools.take(8).forEach { tool ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable(enabled = conn.isEnabled && !isPrivateOrOffline) {
                                                    runTarget = conn to tool.name
                                                }
                                                .testTag("connector_tool_${conn.id}_${tool.name}")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    text = tool.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(
                                    onClick = { onTestConnector(conn.id) },
                                    enabled = !isBusy && !isPrivateOrOffline,
                                    modifier = Modifier.testTag("connector_test_${conn.id}")
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.connectors_test_sync))
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = { editingConnector = conn },
                                    modifier = Modifier.testTag("connector_edit_${conn.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit ${conn.name}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteConnector(conn.id) },
                                    modifier = Modifier.testTag("connector_delete_${conn.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${conn.name}",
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

    if (showCreateDialog || editingConnector != null) {
        ConnectorEditorDialog(
            initial = editingConnector,
            defaultKind = ConnectorKind.MCP_REMOTE,
            onDismiss = {
                showCreateDialog = false
                editingConnector = null
            },
            onSave = { conn, rawTok, clearTok ->
                onSaveConnector(conn, rawTok, clearTok)
                showCreateDialog = false
                editingConnector = null
            }
        )
    }

    runTarget?.let { (conn, toolName) ->
        ConnectorToolTestDialog(
            connector = conn,
            toolName = toolName,
            onRun = { argsJson ->
                onRunConnectorTool(conn.id, toolName, argsJson)
                runTarget = null
            },
            onDismiss = { runTarget = null }
        )
    }
}

@Composable
fun WebConnectorsStrip(
    connectors: List<YunaConnector>,
    includeWebConnectors: Boolean,
    isPrivateOrOffline: Boolean,
    onToggleIncludeWebConnectors: (Boolean) -> Unit,
    onSaveConnector: (connector: YunaConnector, rawToken: String?, clearToken: Boolean) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit
) {
    var showAddWebDialog by remember { mutableStateOf(false) }
    val webCapable = connectors.filter {
        it.kind == ConnectorKind.WEB_ENDPOINT || it.kind == ConnectorKind.MCP_REMOTE
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("web_connectors_strip")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.connectors_web_toggle),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeWebConnectors,
                    onCheckedChange = onToggleIncludeWebConnectors,
                    enabled = !isPrivateOrOffline,
                    modifier = Modifier.testTag("web_connectors_toggle")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                webCapable.forEach { conn ->
                    FilterChip(
                        selected = conn.isEnabled && includeWebConnectors,
                        onClick = { onToggleConnector(conn.id, !conn.isEnabled) },
                        label = {
                            Text(
                                text = "${conn.kind.shortBadge}: ${conn.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("web_connector_chip_${conn.id}")
                    )
                }
                FilledTonalButton(
                    onClick = { showAddWebDialog = true },
                    modifier = Modifier.testTag("web_add_connector_button")
                ) {
                    Text(stringResource(R.string.connectors_web_add_short))
                }
            }
        }
    }

    if (showAddWebDialog) {
        ConnectorEditorDialog(
            initial = null,
            defaultKind = ConnectorKind.WEB_ENDPOINT,
            onDismiss = { showAddWebDialog = false },
            onSave = { conn, rawTok, clearTok ->
                onSaveConnector(conn, rawTok, clearTok)
                showAddWebDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectorEditorDialog(
    initial: YunaConnector?,
    defaultKind: ConnectorKind,
    onDismiss: () -> Unit,
    onSave: (YunaConnector, String?, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: defaultKind) }
    var endpointUrl by remember { mutableStateOf(initial?.endpointUrl.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var authHeaderName by remember { mutableStateOf(initial?.authHeaderName ?: "Authorization") }
    var authPrefix by remember { mutableStateOf(initial?.authPrefix ?: "Bearer") }
    var rawToken by remember { mutableStateOf("") }
    var clearExistingToken by remember { mutableStateOf(false) }
    var autoIncludeInChat by remember { mutableStateOf(initial?.autoIncludeInChat ?: true) }
    var requireConfirm by remember { mutableStateOf(initial?.requireConfirm ?: true) }

    val urlError = remember(endpointUrl) {
        if (endpointUrl.isBlank()) null
        else ConnectorSecurity.validateHttpsEndpoint(endpointUrl).exceptionOrNull()?.message
    }
    val canSave = name.isNotBlank() &&
        endpointUrl.isNotBlank() &&
        urlError == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Add Connector" else "Edit ${initial.name}")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (initial == null) {
                    Text("Tap one to fill everything in", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Triple("DeepWiki", "https://mcp.deepwiki.com/mcp", "Answers about open-source repos. No key needed."),
                            Triple("Context7", "https://mcp.context7.com/mcp", "Up-to-date coding documentation. No key needed."),
                            Triple("Hugging Face", "https://huggingface.co/mcp", "Search AI models and datasets. No key needed."),
                            Triple("GitHub", "https://api.githubcopilot.com/mcp/", "Your repositories. Needs a GitHub token below.")
                        ).forEach { (title, url, about) ->
                            FilterChip(
                                selected = endpointUrl == url,
                                onClick = {
                                    name = title
                                    endpointUrl = url
                                    description = about
                                    kind = ConnectorKind.MCP_REMOTE
                                },
                                label = { Text(title) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Connector name") },
                    placeholder = { Text("e.g., My Docs MCP or GitHub Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("connector_name_input")
                )

                Text("Connector type", style = MaterialTheme.typography.labelSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConnectorKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(k.label) },
                            modifier = Modifier.testTag("connector_kind_${k.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("HTTPS Endpoint URL") },
                    placeholder = {
                        Text(
                            when (kind) {
                                ConnectorKind.MCP_REMOTE -> "https://mcp.example.com/mcp"
                                ConnectorKind.WEB_ENDPOINT -> "https://api.example.com/search?q={query}"
                                ConnectorKind.REST_WEBHOOK -> "https://api.example.com/webhook"
                            }
                        )
                    },
                    isError = urlError != null,
                    supportingText = urlError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("connector_url_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("What this connector does (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = rawToken,
                    onValueChange = {
                        rawToken = it
                        if (it.isNotBlank()) clearExistingToken = false
                    },
                    label = {
                        Text(
                            if (initial?.hasToken == true && !clearExistingToken) {
                                "Access token (saved in Keystore — blank keeps)"
                            } else {
                                "Access token / API key (optional)"
                            }
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("connector_token_input")
                )

                if (initial?.hasToken == true && !clearExistingToken) {
                    TextButton(onClick = { clearExistingToken = true }) {
                        Text("Remove saved token")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = authHeaderName,
                        onValueChange = { authHeaderName = it },
                        label = { Text("Header") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                    OutlinedTextField(
                        value = authPrefix,
                        onValueChange = { authPrefix = it },
                        label = { Text("Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.connectors_use_in_chat),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = autoIncludeInChat, onCheckedChange = { autoIncludeInChat = it })
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.connectors_require_confirm),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = requireConfirm, onCheckedChange = { requireConfirm = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeUrl = ConnectorSecurity.validateHttpsEndpoint(endpointUrl).getOrNull()
                        ?: return@Button
                    val conn = (initial ?: YunaConnector(
                        id = "conn_${UUID.randomUUID().toString().take(8)}",
                        name = name.trim(),
                        kind = kind,
                        endpointUrl = safeUrl
                    )).copy(
                        name = name.trim().take(80),
                        kind = kind,
                        endpointUrl = safeUrl,
                        description = description.trim().take(240),
                        authHeaderName = ConnectorSecurity.sanitizeHeaderName(authHeaderName),
                        authPrefix = authPrefix.trim().take(24),
                        autoIncludeInChat = autoIncludeInChat,
                        requireConfirm = requireConfirm
                    )
                    onSave(conn, rawToken.trim().takeIf { it.isNotBlank() }, clearExistingToken)
                },
                enabled = canSave,
                modifier = Modifier.testTag("connector_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

internal fun buildSchemaTemplateJson(inputSchemaJson: String): String {
    if (inputSchemaJson.isBlank()) return ""
    return runCatching {
        val root = org.json.JSONObject(inputSchemaJson)
        val props = root.optJSONObject("properties") ?: return@runCatching ""
        val reqArr = root.optJSONArray("required")
        val requiredKeys = buildSet {
            if (reqArr != null) {
                for (i in 0 until reqArr.length()) {
                    val k = reqArr.optString(i).trim()
                    if (k.isNotBlank()) add(k)
                }
            }
        }
        val keys = props.keys().asSequence().toList()
        val chosen = if (requiredKeys.isNotEmpty()) requiredKeys.toList() else keys.take(3)
        if (chosen.isEmpty()) return@runCatching ""
        val template = org.json.JSONObject()
        for (key in chosen) {
            val type = props.optJSONObject(key)?.optString("type").orEmpty().lowercase()
            when (type) {
                "number", "integer" -> template.put(key, 0)
                "boolean" -> template.put(key, false)
                else -> template.put(key, "")
            }
        }
        template.toString()
    }.getOrDefault("")
}

@Composable
private fun ConnectorToolTestDialog(
    connector: YunaConnector,
    toolName: String,
    onRun: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val toolSchema = remember(connector.discoveredTools, toolName) {
        connector.discoveredTools.firstOrNull { it.name == toolName }
    }
    val initialTemplate = remember(toolSchema?.inputSchemaJson) {
        buildSchemaTemplateJson(toolSchema?.inputSchemaJson.orEmpty())
    }
    var inputText by remember(toolName) { mutableStateOf(initialTemplate) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run ${connector.name} · $toolName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!toolSchema?.description.isNullOrBlank()) {
                    Text(
                        text = toolSchema!!.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Enter a query or JSON arguments to run against ${connector.hostLabel()}.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(initialTemplate.ifBlank { "e.g., latest sprint notes or {\"q\":\"docs\"}" }) },
                    modifier = Modifier.fillMaxWidth().testTag("connector_tool_args_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRun(inputText.trim()) },
                modifier = Modifier.testTag("connector_tool_run_confirm")
            ) {
                Text("Run tool")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ConnectorApprovalDialog(
    prompt: PendingConnectorCallPrompt,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        icon = { Icon(Icons.Rounded.Security, contentDescription = null) },
        title = { Text(stringResource(R.string.connectors_approval_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("connector_approval_dialog")
            ) {
                Text(
                    text = "Yuna wants to run \"${prompt.toolName}\" on \"${prompt.connectorName}\" (${prompt.endpointHost}).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = prompt.argumentsJson.take(360),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                modifier = Modifier.testTag("connector_approval_allow")
            ) {
                Text(stringResource(R.string.connectors_approval_allow))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeny,
                modifier = Modifier.testTag("connector_approval_deny")
            ) {
                Text(stringResource(R.string.connectors_approval_deny))
            }
        }
    )
}
