package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActionLogEntry
import com.example.model.GoogleWorkspaceStatus
import com.example.model.PreparedToolDraft
import com.example.model.WebSearchState
import com.example.model.YunaConnector

/**
 * Stage 6+: Tools sheet with 3 tabs:
 * - Tools (Connectors hub, Calendar draft, Open app, Navigation, Prepare Call/Email/SMS, read-only Google Workspace status)
 * - Web (Keyless web search + enabled Web & MCP Connectors with real source URLs; disabled in Private/Offline mode)
 * - What I did (action log with clear confirmation)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YunaToolsSheet(
    actionLog: List<ActionLogEntry>,
    webSearch: WebSearchState,
    googleWorkspace: GoogleWorkspaceStatus,
    isPrivateOrOffline: Boolean,
    connectors: List<YunaConnector> = emptyList(),
    busyConnectorId: String? = null,
    includeWebConnectorsInSearch: Boolean = true,
    onSaveConnector: (YunaConnector, String?, Boolean) -> Unit = { _, _, _ -> },
    onToggleConnector: (String, Boolean) -> Unit = { _, _ -> },
    onTestConnector: (String) -> Unit = {},
    onRunConnectorTool: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteConnector: (String) -> Unit = {},
    onToggleIncludeWebConnectors: (Boolean) -> Unit = {},
    onCreateCalendarEvent: (PreparedToolDraft.CalendarEvent) -> Unit,
    onOpenApp: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onOpenGoogleMaps: (String) -> Unit = onNavigate,
    onPrepareCall: (String) -> Unit,
    onPrepareEmail: (PreparedToolDraft.Email) -> Unit,
    onPrepareSms: (PreparedToolDraft.Sms) -> Unit,
    onWebSearch: (String) -> Unit,
    onGoogleSearch: (String) -> Unit = onWebSearch,
    onGoogleMapsSearch: (String) -> Unit = onNavigate,
    onOpenSourceUrl: (String) -> Unit,
    onClearActionLog: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var confirmClearLog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.tools_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(8.dp))

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.tools_tab_actions)) },
                    modifier = Modifier.testTag("tools_tab_actions")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.tools_tab_search)) },
                    modifier = Modifier.testTag("tools_tab_search")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.tools_tab_log)) },
                    modifier = Modifier.testTag("tools_tab_log")
                )
            }

            Spacer(Modifier.height(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                YunaSelfCheck()
                when (selectedTab) {
                    0 -> ToolsActionsTab(
                        connectors = connectors,
                        busyConnectorId = busyConnectorId,
                        isPrivateOrOffline = isPrivateOrOffline,
                        onSaveConnector = onSaveConnector,
                        onToggleConnector = onToggleConnector,
                        onTestConnector = onTestConnector,
                        onRunConnectorTool = onRunConnectorTool,
                        onDeleteConnector = onDeleteConnector,
                        googleWorkspace = googleWorkspace,
                        onCreateCalendarEvent = onCreateCalendarEvent,
                        onOpenApp = onOpenApp,
                        onNavigate = onNavigate,
                        onOpenGoogleMaps = onOpenGoogleMaps,
                        onPrepareCall = onPrepareCall,
                        onPrepareEmail = onPrepareEmail,
                        onPrepareSms = onPrepareSms
                    )
                    1 -> ToolsWebSearchTab(
                        webSearch = webSearch,
                        connectors = connectors,
                        includeWebConnectors = includeWebConnectorsInSearch,
                        isPrivateOrOffline = isPrivateOrOffline,
                        onToggleIncludeWebConnectors = onToggleIncludeWebConnectors,
                        onSaveConnector = onSaveConnector,
                        onToggleConnector = onToggleConnector,
                        onWebSearch = onWebSearch,
                        onGoogleSearch = onGoogleSearch,
                        onGoogleMapsSearch = onGoogleMapsSearch,
                        onOpenSourceUrl = onOpenSourceUrl
                    )
                    2 -> ToolsActionLogTab(
                        entries = actionLog,
                        onRequestClear = { confirmClearLog = true }
                    )
                }
            }
        }
    }

    if (confirmClearLog) {
        AlertDialog(
            onDismissRequest = { confirmClearLog = false },
            title = { Text(stringResource(R.string.tools_log_clear_title)) },
            text = { Text(stringResource(R.string.tools_log_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearLog = false
                        onClearActionLog()
                    },
                    modifier = Modifier.testTag("tools_log_clear_confirm")
                ) {
                    Text(stringResource(R.string.tools_log_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearLog = false }) {
                    Text(stringResource(R.string.permission_not_now))
                }
            }
        )
    }
}

@Composable
private fun ToolsActionsTab(
    connectors: List<YunaConnector>,
    busyConnectorId: String?,
    isPrivateOrOffline: Boolean,
    onSaveConnector: (YunaConnector, String?, Boolean) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit,
    onTestConnector: (String) -> Unit,
    onRunConnectorTool: (String, String, String) -> Unit,
    onDeleteConnector: (String) -> Unit,
    googleWorkspace: GoogleWorkspaceStatus,
    onCreateCalendarEvent: (PreparedToolDraft.CalendarEvent) -> Unit,
    onOpenApp: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onOpenGoogleMaps: (String) -> Unit = onNavigate,
    onPrepareCall: (String) -> Unit,
    onPrepareEmail: (PreparedToolDraft.Email) -> Unit,
    onPrepareSms: (PreparedToolDraft.Sms) -> Unit
) {
    var calTitle by remember { mutableStateOf("") }
    var appQuery by remember { mutableStateOf("") }
    var navDest by remember { mutableStateOf("") }
    var callTarget by remember { mutableStateOf("") }
    var smsNumber by remember { mutableStateOf("") }
    var smsBody by remember { mutableStateOf("") }
    var emailTo by remember { mutableStateOf("") }
    var emailSubject by remember { mutableStateOf("") }

    // Claude-style External Connectors (Remote MCP, Web Endpoints, HTTPS APIs)
    ConnectorsManagerSection(
        connectors = connectors,
        busyConnectorId = busyConnectorId,
        isPrivateOrOffline = isPrivateOrOffline,
        onSaveConnector = onSaveConnector,
        onToggleConnector = onToggleConnector,
        onTestConnector = onTestConnector,
        onRunConnectorTool = onRunConnectorTool,
        onDeleteConnector = onDeleteConnector
    )

    // Google Calendar & Drive read-only status card (honest, zero fake sign-in)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.tools_google_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = googleWorkspace.statusNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Read-only scopes: calendar.readonly, drive.readonly",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    // Calendar event draft
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.tools_calendar_label), style = MaterialTheme.typography.labelLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = calTitle,
                    onValueChange = { calTitle = it },
                    placeholder = { Text("Event title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("tools_calendar_input")
                )
                FilledTonalButton(
                    onClick = {
                        if (calTitle.isNotBlank()) {
                            onCreateCalendarEvent(PreparedToolDraft.CalendarEvent(title = calTitle.trim()))
                            calTitle = ""
                        }
                    },
                    enabled = calTitle.isNotBlank(),
                    modifier = Modifier.testTag("tools_calendar_button")
                ) { Text("Draft") }
            }
        }
    }

    // Open app & navigation
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Launch, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Open app name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("tools_open_app_input")
                )
                FilledTonalButton(
                    onClick = {
                        if (appQuery.isNotBlank()) {
                            onOpenApp(appQuery.trim())
                            appQuery = ""
                        }
                    },
                    enabled = appQuery.isNotBlank()
                ) { Text("Open") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = navDest,
                    onValueChange = { navDest = it },
                    leadingIcon = { Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Google Maps destination / place") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("tools_nav_input")
                )
                FilledTonalButton(
                    onClick = {
                        if (navDest.isNotBlank()) {
                            onNavigate(navDest.trim())
                            navDest = ""
                        }
                    },
                    enabled = navDest.isNotBlank(),
                    modifier = Modifier.testTag("tools_nav_button")
                ) { Text("Go") }
                OutlinedButton(
                    onClick = {
                        if (navDest.isNotBlank()) {
                            onOpenGoogleMaps(navDest.trim())
                            navDest = ""
                        }
                    },
                    enabled = navDest.isNotBlank(),
                    modifier = Modifier.testTag("tools_maps_button")
                ) { Text("Maps") }
            }
        }
    }

    // Prepare call, SMS, and email (user always presses Send/Call)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.tools_prepare_only_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = callTarget,
                    onValueChange = { callTarget = it },
                    leadingIcon = { Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Phone number") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        if (callTarget.isNotBlank()) {
                            onPrepareCall(callTarget.trim())
                            callTarget = ""
                        }
                    },
                    enabled = callTarget.isNotBlank()
                ) { Text("Dial") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = smsNumber,
                    onValueChange = { smsNumber = it },
                    leadingIcon = { Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("SMS #") },
                    singleLine = true,
                    modifier = Modifier.weight(0.45f)
                )
                OutlinedTextField(
                    value = smsBody,
                    onValueChange = { smsBody = it },
                    placeholder = { Text("Message") },
                    singleLine = true,
                    modifier = Modifier.weight(0.55f)
                )
                FilledTonalButton(
                    onClick = {
                        if (smsNumber.isNotBlank() && smsBody.isNotBlank()) {
                            onPrepareSms(PreparedToolDraft.Sms(smsNumber.trim(), smsBody.trim()))
                            smsBody = ""
                        }
                    },
                    enabled = smsNumber.isNotBlank() && smsBody.isNotBlank()
                ) { Text("Draft") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = emailTo,
                    onValueChange = { emailTo = it },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Email to") },
                    singleLine = true,
                    modifier = Modifier.weight(0.5f)
                )
                OutlinedTextField(
                    value = emailSubject,
                    onValueChange = { emailSubject = it },
                    placeholder = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.weight(0.5f)
                )
                FilledTonalButton(
                    onClick = {
                        if (emailTo.isNotBlank()) {
                            onPrepareEmail(PreparedToolDraft.Email(emailTo.trim(), emailSubject.trim(), ""))
                            emailSubject = ""
                        }
                    },
                    enabled = emailTo.isNotBlank()
                ) { Text("Draft") }
            }
        }
    }
}

@Composable
private fun ToolsWebSearchTab(
    webSearch: WebSearchState,
    connectors: List<YunaConnector>,
    includeWebConnectors: Boolean,
    isPrivateOrOffline: Boolean,
    onToggleIncludeWebConnectors: (Boolean) -> Unit,
    onSaveConnector: (YunaConnector, String?, Boolean) -> Unit,
    onToggleConnector: (String, Boolean) -> Unit,
    onWebSearch: (String) -> Unit,
    onGoogleSearch: (String) -> Unit = onWebSearch,
    onGoogleMapsSearch: (String) -> Unit = {},
    onOpenSourceUrl: (String) -> Unit
) {
    var query by remember(webSearch.query) { mutableStateOf(webSearch.query) }

    WebConnectorsStrip(
        connectors = connectors,
        includeWebConnectors = includeWebConnectors,
        isPrivateOrOffline = isPrivateOrOffline,
        onToggleIncludeWebConnectors = onToggleIncludeWebConnectors,
        onSaveConnector = onSaveConnector,
        onToggleConnector = onToggleConnector
    )

    if (isPrivateOrOffline) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.tools_search_blocked_offline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search web, Google, or Maps…") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tools_search_input")
        )
        Button(
            onClick = { onWebSearch(query.trim()) },
            enabled = !isPrivateOrOffline && query.trim().length >= 2 && !webSearch.isSearching,
            modifier = Modifier.testTag("tools_search_button")
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Go")
        }
    }

    // Quick source selection buttons: All, Google Search Data, Google Maps Data
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        FilterChip(
            selected = false,
            onClick = { if (query.trim().length >= 2) onWebSearch(query.trim()) },
            enabled = !isPrivateOrOffline && query.trim().length >= 2 && !webSearch.isSearching,
            label = { Text("All Web Sources") },
            leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("chip_search_all")
        )
        FilterChip(
            selected = false,
            onClick = { if (query.trim().length >= 2) onGoogleSearch(query.trim()) },
            enabled = !isPrivateOrOffline && query.trim().length >= 2 && !webSearch.isSearching,
            label = { Text("Google Search") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("chip_search_google")
        )
        FilterChip(
            selected = false,
            onClick = { if (query.trim().length >= 2) onGoogleMapsSearch(query.trim()) },
            enabled = !isPrivateOrOffline && query.trim().length >= 2 && !webSearch.isSearching,
            label = { Text("Google Maps Data") },
            leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("chip_search_maps")
        )
    }

    if (webSearch.isSearching) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Text("Searching sources…", style = MaterialTheme.typography.bodySmall)
        }
    }

    webSearch.errorMessage?.let { err ->
        Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    webSearch.results.forEach { res ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onOpenSourceUrl(res.url) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = res.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (res.sourceLabel != "Web") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = res.sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open source", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = res.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = res.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToolsActionLogTab(
    entries: List<ActionLogEntry>,
    onRequestClear: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.tools_log_header, entries.size),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        if (entries.isNotEmpty()) {
            TextButton(
                onClick = onRequestClear,
                modifier = Modifier.testTag("tools_log_clear_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.tools_log_clear))
            }
        }
    }

    if (entries.isEmpty()) {
        Text(
            text = stringResource(R.string.tools_log_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        entries.sortedByDescending { it.timestampMs }
            .groupBy { logDayLabel(it.timestampMs) }
            .forEach { (day, dayEntries) ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 8.dp)
                )
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        dayEntries.forEachIndexed { index, entry ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (entry.detail.isNotBlank()) {
                                    Text(
                                        text = entry.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${entry.category.label} • ${entry.formattedTime()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
    }
}

private fun logDayLabel(timestampMs: Long): String {
    val format = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
    val day = format.format(java.util.Date(timestampMs))
    val calendar = java.util.Calendar.getInstance()
    if (day == format.format(calendar.time)) return "Today"
    calendar.add(java.util.Calendar.DAY_OF_YEAR, -1)
    if (day == format.format(calendar.time)) return "Yesterday"
    return "Earlier"
}
