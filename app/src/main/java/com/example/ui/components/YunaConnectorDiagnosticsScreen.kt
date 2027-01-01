package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectorDiagnosticReport
import com.example.model.ConnectorDiagnosticStep
import com.example.model.ConnectorKind
import com.example.model.DiagnosticStepStatus
import com.example.model.YunaConnector

@Composable
fun YunaConnectorDiagnosticsScreen(
    connectors: List<YunaConnector>,
    reports: Map<String, ConnectorDiagnosticReport>,
    runningConnectorId: String?,
    runningAll: Boolean,
    isPrivateOrOffline: Boolean,
    onRunDiagnostic: (connectorId: String, toolName: String?, rawArgs: String) -> Unit,
    onRunAllDiagnostics: () -> Unit,
    onSaveConnector: (YunaConnector, String?, Boolean) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    var showAddDialog by remember { mutableStateOf(false) }

    val enabledCount = connectors.count { it.isEnabled }
    val testedReports = connectors.mapNotNull { reports[it.id] }
    val passedCount = testedReports.count { it.success }
    val avgLatencyMs = testedReports
        .filter { it.totalLatencyMs > 0L }
        .takeIf { it.isNotEmpty() }
        ?.let { list -> list.sumOf { it.totalLatencyMs } / list.size }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("connector_diagnostics_screen")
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
                        modifier = Modifier.testTag("connector_diagnostics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.connector_diag_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.connector_diag_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("connector_diag_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.connectors_add_button),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = onRunAllDiagnostics,
                        enabled = connectors.isNotEmpty() && !runningAll && runningConnectorId == null && !isPrivateOrOffline,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("connector_diag_test_all")
                    ) {
                        if (runningAll) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.connector_diag_test_all))
                    }
                }

                // Summary Health Banner
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connector_diag_summary")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (testedReports.isEmpty()) {
                                        "${connectors.size} connector(s) • $enabledCount active"
                                    } else {
                                        "$passedCount/${testedReports.size} verified • $enabledCount/${connectors.size} active"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Live JSON-RPC handshake, tool discovery & payload timing",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (avgLatencyMs != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = avgLatencyMs?.let { "$it ms avg" } ?: "Untested",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (avgLatencyMs != null) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (isPrivateOrOffline) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Private or Offline mode is active — live connector tests are paused.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                if (connectors.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connector_diag_empty")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = stringResource(R.string.connector_diag_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { showAddDialog = true },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.connectors_add_button))
                            }
                        }
                    }
                } else {
                    connectors.forEach { conn ->
                        ConnectorDiagnosticCard(
                            connector = conn,
                            report = reports[conn.id],
                            isRunning = runningConnectorId == conn.id,
                            isPrivateOrOffline = isPrivateOrOffline,
                            onRunDiagnostic = onRunDiagnostic,
                            onToggleConnector = onToggleConnector
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ConnectorEditorDialog(
            initial = null,
            defaultKind = ConnectorKind.MCP_REMOTE,
            onDismiss = { showAddDialog = false },
            onSave = { conn, rawTok, clearTok ->
                onSaveConnector(conn, rawTok, clearTok)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectorDiagnosticCard(
    connector: YunaConnector,
    report: ConnectorDiagnosticReport?,
    isRunning: Boolean,
    isPrivateOrOffline: Boolean,
    onRunDiagnostic: (connectorId: String, toolName: String?, rawArgs: String) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var showPayloadVerifier by remember(connector.id) { mutableStateOf(false) }
    val availableTools = remember(connector.id, connector.discoveredTools, report?.discoveredTools) {
        if (report != null && report.discoveredTools.isNotEmpty()) {
            report.discoveredTools
        } else {
            connector.activeToolsForChat()
        }
    }
    var selectedToolName by remember(connector.id, availableTools) {
        mutableStateOf(availableTools.firstOrNull()?.name ?: "query")
    }
    var argsInput by remember(connector.id, selectedToolName) {
        val schema = availableTools.firstOrNull { it.name == selectedToolName }?.inputSchemaJson.orEmpty()
        val template = buildSchemaTemplateJson(schema).ifBlank { """{"query":"ping"}""" }
        mutableStateOf(template)
    }
    var inspectRequestTab by remember(connector.id) { mutableStateOf(false) }

    val borderColor = when {
        report == null -> MaterialTheme.colorScheme.outlineVariant
        report.success -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("connector_diag_card_${connector.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            // Card Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = connector.kind.shortBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = connector.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = connector.hostLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LatencyPill(
                    report = report,
                    isRunning = isRunning,
                    modifier = Modifier.testTag("connector_diag_latency_${connector.id}")
                )
                Switch(
                    checked = connector.isEnabled,
                    onCheckedChange = { onToggleConnector(connector.id, it) },
                    modifier = Modifier.testTag("connector_diag_toggle_${connector.id}")
                )
            }

            // Summary line
            val statusSummary = report?.summary ?: connector.lastStatus.ifBlank { "Tap Ping & Discover to measure handshake & latency." }
            Text(
                text = statusSummary,
                style = MaterialTheme.typography.bodySmall,
                color = if (report?.success == false) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("connector_diag_status_${connector.id}")
            )

            // Action Buttons
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = { onRunDiagnostic(connector.id, null, "{}") },
                    enabled = !isRunning && !isPrivateOrOffline,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("connector_diag_ping_${connector.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.connector_diag_ping))
                }
                OutlinedButton(
                    onClick = { showPayloadVerifier = !showPayloadVerifier },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("connector_diag_verify_${connector.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.connector_diag_verify))
                }
            }

            // Live Payload Verifier Panel
            AnimatedVisibility(visible = showPayloadVerifier) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connector_diag_tester_${connector.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "Live Payload Exchange",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (availableTools.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                availableTools.forEach { tool ->
                                    FilterChip(
                                        selected = selectedToolName == tool.name,
                                        onClick = { selectedToolName = tool.name },
                                        label = { Text(tool.name) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("connector_diag_tool_${connector.id}_${tool.name}")
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = argsInput,
                            onValueChange = { argsInput = it },
                            label = { Text("JSON payload / arguments") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("connector_diag_args_${connector.id}")
                        )
                        Button(
                            onClick = { onRunDiagnostic(connector.id, selectedToolName, argsInput) },
                            enabled = !isRunning && !isPrivateOrOffline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("connector_diag_send_${connector.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.connector_diag_send_live))
                        }
                    }
                }
            }

            // Diagnostic Step Breakdown & Live Payload Trace
            if (report != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Latency & Protocol Breakdown Metrics
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    report.initLatencyMs?.let { ms ->
                        DiagnosticMetricTag("Init ${ms} ms")
                    }
                    report.listLatencyMs?.let { ms ->
                        DiagnosticMetricTag("List ${ms} ms")
                    }
                    report.callLatencyMs?.let { ms ->
                        DiagnosticMetricTag("Call ${ms} ms")
                    }
                    report.httpStatus?.let { code ->
                        DiagnosticMetricTag("HTTP $code")
                    }
                    if (report.negotiatedProtocol.isNotBlank()) {
                        DiagnosticMetricTag("MCP ${report.negotiatedProtocol}")
                    }
                    if (report.discoveredToolCount > 0) {
                        DiagnosticMetricTag("${report.discoveredToolCount} tool(s)")
                    }
                }

                // Step-by-step Checks
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connector_diag_steps_${connector.id}")
                ) {
                    report.steps.forEach { step ->
                        DiagnosticStepRow(step)
                    }
                }

                // Live Request / Response Payload Inspector
                if (report.requestPayloadPreview.isNotBlank() || report.responsePayloadPreview.isNotBlank()) {
                    val activeText = if (inspectRequestTab) {
                        report.requestPayloadPreview.ifBlank { "(empty request)" }
                    } else {
                        report.responsePayloadPreview.ifBlank { "(empty response)" }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connector_diag_payload_${connector.id}")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = !inspectRequestTab,
                                    onClick = { inspectRequestTab = false },
                                    label = { Text("Response") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("connector_diag_tab_resp_${connector.id}")
                                )
                                FilterChip(
                                    selected = inspectRequestTab,
                                    onClick = { inspectRequestTab = true },
                                    label = { Text("Request") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("connector_diag_tab_req_${connector.id}")
                                )
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("MCP Diagnostic Payload", activeText))
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy payload",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = activeText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyPill(
    report: ConnectorDiagnosticReport?,
    isRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        isRunning -> MaterialTheme.colorScheme.secondaryContainer
        report == null -> MaterialTheme.colorScheme.surfaceVariant
        !report.success -> MaterialTheme.colorScheme.errorContainer
        report.totalLatencyMs <= 450L -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when {
        isRunning -> MaterialTheme.colorScheme.onSecondaryContainer
        report == null -> MaterialTheme.colorScheme.onSurfaceVariant
        !report.success -> MaterialTheme.colorScheme.onErrorContainer
        report.totalLatencyMs <= 450L -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val label = when {
        isRunning -> "Testing…"
        report == null -> "Untested"
        else -> "${report.totalLatencyMs} ms"
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (isRunning) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun DiagnosticMetricTag(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DiagnosticStepRow(step: ConnectorDiagnosticStep) {
    val (icon, tint) = when (step.status) {
        DiagnosticStepStatus.PASS -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
        DiagnosticStepStatus.WARN -> Icons.Rounded.WarningAmber to MaterialTheme.colorScheme.tertiary
        DiagnosticStepStatus.FAIL -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
        DiagnosticStepStatus.SKIPPED -> Icons.Rounded.Info to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = step.status.name,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = step.detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = if (step.latencyMs > 0L) "${step.latencyMs} ms" else "—",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
