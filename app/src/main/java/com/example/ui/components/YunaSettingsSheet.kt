package com.example.ui.components

import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.ScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CallEventLog
import com.example.model.CallerPersonProfile
import com.example.model.YunaAccessory
import com.example.model.YunaExpression
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import com.example.model.YunaUiState
import com.example.service.BallPinnedShortcut
import com.example.service.PinnedBallActionResolver
import com.example.service.RecentBallTool
import com.example.ui.theme.LocalYunaColors

/** The pages of the settings menu. */
enum class SettingsPage(val title: String) {
    HOME("Settings"),
    ACCOUNT("Account"),
    APPEARANCE("Appearance"),
    YUNA("Your Yuna"),
    CAPABILITIES("Capabilities"),
    FLOATING("Floating ball"),
    SYNC("Sync and data"),
    APP("App and updates")
}

@Composable
private fun SettingsMenuCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsMenuRow(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YunaSettingsSheet(
    state: YunaUiState,
    onDismiss: () -> Unit,
    onSelectOutfit: (YunaOutfit) -> Unit,
    onSelectRoom: (YunaRoom) -> Unit,
    onVoiceCutenessChange: (Float) -> Unit,
    onPreviewVoice: (YunaExpression) -> Unit,
    onPickSyncFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromFolder: () -> Unit,
    onDisconnectSyncFolder: () -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoWalk: (Boolean) -> Unit,
    onToggleDanceToMusic: (Boolean) -> Unit = {},
    onToggleChibiMode: (Boolean) -> Unit = {},
    onToggleNightGlow: (Boolean) -> Unit = {},
    onTogglePillow: (Boolean) -> Unit = {},
    onToggleChattyMode: (Boolean) -> Unit = {},
    onSelectAccessory: (YunaAccessory) -> Unit = {},
    onToggleVoiceReplies: (Boolean) -> Unit,
    onAddWidgetClick: () -> Unit,
    onOpenAiModels: () -> Unit = {},
    onOpenVoice: () -> Unit = {},
    onOpenCallAssistant: () -> Unit = {},
    onToggleWakeWord: (Boolean) -> Unit = {},
    onWakeWordSensitivityChange: (Float) -> Unit = {},
    onToggleWakeWordLowBattery: (Boolean) -> Unit = {},
    onImportVoskModel: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onToggleFloatingOverlay: () -> Unit = {},
    onOverlaySizeChange: (Float) -> Unit = {},
    onOverlayOpacityChange: (Float) -> Unit = {},
    onBubbleDurationChange: (Int) -> Unit = {},
    onBubbleOpacityChange: (Float) -> Unit = {},
    onToggleBallPinnedShortcut: (String) -> Unit = {},
    onCalmModeChange: (Boolean) -> Unit = {},
    onClimbObjectsChange: (Boolean) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onClearChat: () -> Unit,
    onForgetMe: () -> Unit,
    onOpenMemory: () -> Unit = {},
    onOpenHandsMode: () -> Unit = {},
    onOpenConnectorDiagnostics: () -> Unit = {},
    onOpenDigitalAssistantSettings: () -> Unit = {},
    onOpenMultiAgentSheet: () -> Unit = {},
    onToggleUse2dYuna: (Boolean) -> Unit = {},
    updateActions: YunaUpdateActions = YunaUpdateActions(),
    initialPage: SettingsPage = SettingsPage.HOME
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var page by remember { mutableStateOf(initialPage) }
    val pageScroll = remember(page) { ScrollState(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        BackHandler(enabled = page != SettingsPage.HOME) { page = SettingsPage.HOME }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(pageScroll)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            YunaSettingsHubContent(
                state = state,
                page = page,
                onPageChange = { page = it },
                embeddedInTab = false,
                onDismiss = onDismiss,
                onSelectOutfit = onSelectOutfit,
                onSelectRoom = onSelectRoom,
                onVoiceCutenessChange = onVoiceCutenessChange,
                onPreviewVoice = onPreviewVoice,
                onPickSyncFolder = onPickSyncFolder,
                onSyncNow = onSyncNow,
                onRestoreFromFolder = onRestoreFromFolder,
                onDisconnectSyncFolder = onDisconnectSyncFolder,
                onSaveMemory = onSaveMemory,
                onToggleDarkMode = onToggleDarkMode,
                onToggleAutoWalk = onToggleAutoWalk,
                onToggleDanceToMusic = onToggleDanceToMusic,
                onToggleChibiMode = onToggleChibiMode,
                onToggleNightGlow = onToggleNightGlow,
                onTogglePillow = onTogglePillow,
                onToggleChattyMode = onToggleChattyMode,
                onSelectAccessory = onSelectAccessory,
                onToggleVoiceReplies = onToggleVoiceReplies,
                onAddWidgetClick = onAddWidgetClick,
                onOpenAiModels = onOpenAiModels,
                onOpenVoice = onOpenVoice,
                onOpenCallAssistant = onOpenCallAssistant,
                onOpenAppSettings = onOpenAppSettings,
                onToggleFloatingOverlay = onToggleFloatingOverlay,
                onOverlaySizeChange = onOverlaySizeChange,
                onOverlayOpacityChange = onOverlayOpacityChange,
                onBubbleDurationChange = onBubbleDurationChange,
                onBubbleOpacityChange = onBubbleOpacityChange,
                onToggleBallPinnedShortcut = onToggleBallPinnedShortcut,
                onCalmModeChange = onCalmModeChange,
                onClimbObjectsChange = onClimbObjectsChange,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onClearChat = onClearChat,
                onForgetMe = onForgetMe,
                onOpenMemory = onOpenMemory,
                onOpenHandsMode = onOpenHandsMode,
                onOpenConnectorDiagnostics = onOpenConnectorDiagnostics,
                onOpenDigitalAssistantSettings = onOpenDigitalAssistantSettings,
                onOpenMultiAgentSheet = onOpenMultiAgentSheet,
                onToggleUse2dYuna = onToggleUse2dYuna,
                updateActions = updateActions
            )
        }
    }
}

@Composable
fun YunaSettingsHubContent(
    state: YunaUiState,
    page: SettingsPage,
    onPageChange: (SettingsPage) -> Unit,
    embeddedInTab: Boolean = false,
    onDismiss: () -> Unit = {},
    onSelectOutfit: (YunaOutfit) -> Unit,
    onSelectRoom: (YunaRoom) -> Unit,
    onVoiceCutenessChange: (Float) -> Unit,
    onPreviewVoice: (YunaExpression) -> Unit,
    onPickSyncFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromFolder: () -> Unit,
    onDisconnectSyncFolder: () -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoWalk: (Boolean) -> Unit,
    onToggleDanceToMusic: (Boolean) -> Unit = {},
    onToggleChibiMode: (Boolean) -> Unit = {},
    onToggleNightGlow: (Boolean) -> Unit = {},
    onTogglePillow: (Boolean) -> Unit = {},
    onToggleChattyMode: (Boolean) -> Unit = {},
    onSelectAccessory: (YunaAccessory) -> Unit = {},
    onToggleVoiceReplies: (Boolean) -> Unit,
    onAddWidgetClick: () -> Unit,
    onOpenAiModels: () -> Unit = {},
    onOpenVoice: () -> Unit = {},
    onOpenCallAssistant: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onToggleFloatingOverlay: () -> Unit = {},
    onOverlaySizeChange: (Float) -> Unit = {},
    onOverlayOpacityChange: (Float) -> Unit = {},
    onBubbleDurationChange: (Int) -> Unit = {},
    onBubbleOpacityChange: (Float) -> Unit = {},
    onToggleBallPinnedShortcut: (String) -> Unit = {},
    onCalmModeChange: (Boolean) -> Unit = {},
    onClimbObjectsChange: (Boolean) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onClearChat: () -> Unit,
    onForgetMe: () -> Unit,
    onOpenMemory: () -> Unit = {},
    onOpenHandsMode: () -> Unit = {},
    onOpenConnectorDiagnostics: () -> Unit = {},
    onOpenDigitalAssistantSettings: () -> Unit = {},
    onOpenMultiAgentSheet: () -> Unit = {},
    onToggleUse2dYuna: (Boolean) -> Unit = {},
    updateActions: YunaUpdateActions = YunaUpdateActions(),
    modifier: Modifier = Modifier
) {
    var nameInput by remember(state.memory.userName) { mutableStateOf(state.memory.userName) }
    var confirmForget by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        if (!embeddedInTab || page != SettingsPage.HOME) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != SettingsPage.HOME) {
                    IconButton(
                        onClick = { onPageChange(SettingsPage.HOME) },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
                Text(
                    text = if (page == SettingsPage.HOME) stringResource(R.string.settings_title) else page.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if ((!embeddedInTab && page == SettingsPage.HOME) || page == SettingsPage.ACCOUNT) {
            // Companion Header Card (Claude-style Profile header)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPageChange(SettingsPage.ACCOUNT) }
            ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.memory.userName.ifBlank { stringResource(R.string.app_name) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val modeLabel = if (state.aiModels.privateModeEnabled) {
                                stringResource(R.string.ai_private_mode_active_badge)
                            } else {
                                stringResource(state.aiModels.brainMode.labelRes)
                            }
                            Text(
                                text = "$modeLabel • ${stringResource(state.selectedMode.labelRes)} mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (page == SettingsPage.HOME) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search settings (voice, memory, calls, theme…)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("settings_search_clear")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )

                val searchResults = remember(searchQuery) { YunaSettingsCatalog.filter(searchQuery) }
                if (searchQuery.isNotBlank()) {
                    if (searchResults.isEmpty()) {
                        Text(
                            text = "No matching settings for \"$searchQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        )
                    } else {
                        SettingsMenuCard {
                            searchResults.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchQuery = ""
                                            when (entry.target) {
                                                SettingsShortcutTarget.PAGE_ACCOUNT -> onPageChange(SettingsPage.ACCOUNT)
                                                SettingsShortcutTarget.PAGE_APPEARANCE -> onPageChange(SettingsPage.APPEARANCE)
                                                SettingsShortcutTarget.PAGE_YUNA -> onPageChange(SettingsPage.YUNA)
                                                SettingsShortcutTarget.PAGE_CAPABILITIES -> onPageChange(SettingsPage.CAPABILITIES)
                                                SettingsShortcutTarget.PAGE_FLOATING -> onPageChange(SettingsPage.FLOATING)
                                                SettingsShortcutTarget.PAGE_SYNC -> onPageChange(SettingsPage.SYNC)
                                                SettingsShortcutTarget.PAGE_APP -> onPageChange(SettingsPage.APP)
                                                SettingsShortcutTarget.OPEN_VOICE -> onOpenVoice()
                                                SettingsShortcutTarget.OPEN_MEMORY -> onOpenMemory()
                                                SettingsShortcutTarget.OPEN_CONNECTOR_DIAGNOSTICS -> onOpenConnectorDiagnostics()
                                                SettingsShortcutTarget.OPEN_MULTI_AGENT_AEGIS -> onOpenMultiAgentSheet()
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag(entry.testTag)
                                ) {
                                    Icon(entry.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            entry.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    SettingsGroupHeader("Personalize")
                    SettingsMenuCard {
                        SettingsMenuRow(Icons.Rounded.Person, "Account", "settings_page_account") { onPageChange(SettingsPage.ACCOUNT) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.Palette, "Appearance", "settings_page_appearance") { onPageChange(SettingsPage.APPEARANCE) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.Favorite, "Your Yuna", "settings_page_yuna") { onPageChange(SettingsPage.YUNA) }
                    }
                    SettingsGroupHeader("Voice & Memory")
                    SettingsMenuCard {
                        SettingsMenuRow(Icons.Rounded.GraphicEq, "Voice", "open_voice_settings_button", onOpenVoice)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.Psychology, "Memory", "settings_open_memory_row", onOpenMemory)
                    }
                    SettingsGroupHeader("Tools & System")
                    SettingsMenuCard {
                        SettingsMenuRow(Icons.Rounded.Tune, "Capabilities", "settings_page_capabilities") { onPageChange(SettingsPage.CAPABILITIES) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(
                            Icons.Rounded.NetworkCheck,
                            "MCP & Connector Diagnostics",
                            "settings_open_connector_diagnostics",
                            onOpenConnectorDiagnostics
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.Widgets, "Floating ball", "settings_page_floating") { onPageChange(SettingsPage.FLOATING) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.Refresh, "Sync and data", "settings_page_sync") { onPageChange(SettingsPage.SYNC) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        SettingsMenuRow(Icons.Rounded.AutoAwesome, "App and updates", "settings_page_app") { onPageChange(SettingsPage.APP) }
                    }
                }
            }
            if (page == SettingsPage.ACCOUNT) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.settings_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_name_input")
                )
                Text(
                    text = "Yuna calls you by this name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { onSaveMemory(nameInput, state.memory.preferences) },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_memory_button")
                ) {
                    Text("Save name")
                }

                // GROUP 6: Privacy & Safety
                SettingsGroupHeader("Your data")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onClearChat,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_chat_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_clear_chat), maxLines = 1)
                    }

                    Button(
                        onClick = { confirmForget = true },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("forget_me_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_forget_me), maxLines = 1)
                    }
                }
            }
            if (page == SettingsPage.APPEARANCE) {
                OutfitPickerSection(
                    selectedOutfit = state.selectedOutfit,
                    isVrmMode = state.vrmState.useVrmMode,
                    onSelectOutfit = onSelectOutfit
                )
                AccessoryPickerSection(
                    selectedAccessory = state.selectedAccessory,
                    onSelectAccessory = onSelectAccessory
                )
                RoomPickerSection(
                    selectedRoom = state.selectedRoom,
                    onSelectRoom = onSelectRoom
                )

                // Appearance & behavior toggles
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.ViewInAr,
                            label = stringResource(R.string.settings_use_2d_yuna),
                            checked = state.vrmState.prefer2dYuna || !state.vrmState.useVrmMode,
                            onCheckedChange = onToggleUse2dYuna,
                            tag = "toggle_use_2d_yuna"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.Rounded.DarkMode,
                            label = stringResource(R.string.settings_dark_mode),
                            checked = state.isDarkMode,
                            onCheckedChange = onToggleDarkMode,
                            tag = "toggle_dark_mode"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                            label = stringResource(R.string.settings_auto_walk),
                            checked = state.autoWalkEnabled,
                            onCheckedChange = onToggleAutoWalk,
                            tag = "toggle_auto_walk"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.Rounded.MusicNote,
                            label = stringResource(R.string.settings_dance_to_music),
                            checked = state.danceToMusicEnabled,
                            onCheckedChange = onToggleDanceToMusic,
                            tag = "toggle_dance_to_music"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.Rounded.Face,
                            label = stringResource(R.string.settings_chibi_mode),
                            checked = state.chibiModeEnabled,
                            onCheckedChange = onToggleChibiMode,
                            tag = "toggle_chibi_mode"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.Rounded.Lightbulb,
                            label = stringResource(R.string.settings_night_glow),
                            checked = state.nightGlowEnabled,
                            onCheckedChange = onToggleNightGlow,
                            tag = "toggle_night_glow"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsToggleRow(
                            icon = Icons.Rounded.Weekend,
                            label = stringResource(R.string.settings_floating_pillow),
                            checked = state.pillowEnabled,
                            onCheckedChange = onTogglePillow,
                            tag = "toggle_floating_pillow"
                        )
                    }
                }

                // Pin home screen widget button
                FilledTonalButton(
                    onClick = onAddWidgetClick,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_widget_button")
                ) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_add_widget))
                }
            }
            if (page == SettingsPage.YUNA) {
                // GROUP 4: Your Yuna (Memory & Instructions)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_memory_section),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenMemory()
                            },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_memory_from_settings_button")
                        ) {
                            Text("See what Yuna remembers (${state.memoryRecords.size})")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_chatty_mode_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.settings_chatty_mode_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.chattyModeEnabled,
                                onCheckedChange = onToggleChattyMode,
                                modifier = Modifier.testTag("settings_chatty_mode_switch")
                            )
                        }
                    }
                }
            }
            if (page == SettingsPage.CAPABILITIES) {
                // GROUP 1: Your Yuna & Capabilities (AI Models, Voice, Hands)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // AI Models entry point
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenAiModels)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("open_ai_models_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_ai_models),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val quickLabel = stringResource(state.aiModels.quickProvider.labelRes)
                                val hardLabel = stringResource(state.aiModels.hardProvider.labelRes)
                                val modeLabel = if (state.aiModels.privateModeEnabled) {
                                    stringResource(R.string.ai_private_mode_active_badge)
                                } else {
                                    stringResource(state.aiModels.brainMode.labelRes)
                                }
                                Text(
                                    text = "$modeLabel • Quick: $quickLabel • Hard: $hardLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Call Assistant entry point (answer calls with your voice & auto-language)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenCallAssistant)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("open_call_assistant_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Call Assistant",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val callStatus = if (state.callAssistant.enabled) {
                                    "Active • Auto-language ${if (state.callAssistant.autoSwitchLanguage) "ON" else "OFF"}"
                                } else {
                                    "Answer calls with your voice & auto language"
                                }
                                Text(
                                    text = callStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Hands mode entry point (off by default; only mode that taps/types)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenHandsMode)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("open_hands_mode_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.handsMode.enabled) {
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        }
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PanTool,
                                    contentDescription = null,
                                    tint = if (state.handsMode.enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_hands_mode_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val statusText = if (state.handsMode.enabled) {
                                    "On • ${state.handsMode.allowedPackages.size} allowed apps"
                                } else {
                                    "Off by default • Only mode that taps or types"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // MCP & Connector Diagnostics entry point
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenConnectorDiagnostics)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("cap_open_connector_diagnostics")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.connector_diag_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val activeCount = state.connectors.count { it.isEnabled }
                                val lastTested = state.connectorDiagnostics.values.maxByOrNull { it.testedAtMs }
                                val diagSubtitle = if (lastTested != null) {
                                    "${lastTested.connectorName}: ${lastTested.totalLatencyMs} ms • $activeCount active"
                                } else {
                                    "$activeCount active • Verify endpoints, payloads & latency"
                                }
                                Text(
                                    text = diagSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Default Digital Assistant entry point
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenDigitalAssistantSettings)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("cap_open_digital_assistant")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isDefaultAssistant) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        }
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (state.isDefaultAssistant) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.digital_assistant_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        if (state.isDefaultAssistant) {
                                            R.string.digital_assistant_active
                                        } else {
                                            R.string.digital_assistant_inactive
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.isDefaultAssistant) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Aegis AI Firewall & Multi-Agent Swarm Hub
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenMultiAgentSheet)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("cap_open_multi_agent_aegis")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.swarm_aegis_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (state.aegis.firewallEnabled) {
                                        "Firewall active · ${state.aegis.threatsBlockedCount} blocked"
                                    } else {
                                        stringResource(R.string.swarm_aegis_subtitle)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (page == SettingsPage.FLOATING) {
                // GROUP 3: Floating Ball & Appearance
                FloatingCompanionSection(
                    isRunning = state.isFloatingOverlayActive,
                    isSharingScreen = state.isSharingScreen,
                    sizeScale = state.overlaySizeScale,
                    opacity = state.overlayOpacity,
                    bubbleDurationSeconds = state.bubbleDurationSeconds,
                    bubbleOpacity = state.bubbleOpacity,
                    pinnedBallShortcuts = state.pinnedBallShortcuts,
                    recentBallTool = state.recentBallTool,
                    knownPeople = state.callAssistant.knownPeople,
                    callLogs = state.callAssistant.callLogs,
                    calmModeEnabled = state.calmModeEnabled,
                    chibiModeEnabled = state.chibiModeEnabled,
                    climbObjectsEnabled = state.climbObjectsEnabled,
                    ledgeServiceConnected = state.ledgeServiceConnected,
                    onToggleFloating = onToggleFloatingOverlay,
                    onSizeChange = onOverlaySizeChange,
                    onOpacityChange = onOverlayOpacityChange,
                    onBubbleDurationChange = onBubbleDurationChange,
                    onBubbleOpacityChange = onBubbleOpacityChange,
                    onTogglePinnedShortcut = onToggleBallPinnedShortcut,
                    onCalmModeChange = onCalmModeChange,
                    onChibiModeChange = onToggleChibiMode,
                    onClimbObjectsChange = onClimbObjectsChange,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings
                )
            }
            if (page == SettingsPage.SYNC) {
                // GROUP 5: Sync & Data
                PhoneFolderSyncSection(
                    folderName = state.syncFolderName,
                    lastSyncLabel = state.lastSyncLabel,
                    onPickFolder = onPickSyncFolder,
                    onSyncNow = onSyncNow,
                    onRestore = onRestoreFromFolder,
                    onDisconnect = onDisconnectSyncFolder
                )
            }
            if (page == SettingsPage.APP) {
                // GROUP 7: App & Updates
                YunaAboutUpdateSection(
                    updateState = state.appUpdate,
                    actions = updateActions
                )

                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_voice_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.settings_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(stringResource(R.string.settings_forget_confirm_title)) },
            text = { Text(stringResource(R.string.settings_forget_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmForget = false
                        onForgetMe()
                    },
                    modifier = Modifier.testTag("confirm_forget_button")
                ) {
                    Text(
                        stringResource(R.string.settings_confirm_forget),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun OutfitPickerSection(
    selectedOutfit: YunaOutfit,
    isVrmMode: Boolean,
    onSelectOutfit: (YunaOutfit) -> Unit
) {
    val extras = LocalYunaColors.current
    val isInspection = LocalInspectionMode.current

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outfit_picker_section")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Checkroom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.settings_outfits_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(
                    if (isVrmMode) R.string.settings_outfits_vrm_note
                    else R.string.settings_outfits_hint
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp)
        ) {
            YunaOutfit.entries.forEach { outfit ->
                val isSelected = outfit == selectedOutfit
                val label = stringResource(outfit.labelRes)
                val subtitle = stringResource(outfit.subtitleRes)
                val accessibilityText = stringResource(
                    if (isSelected) R.string.cd_outfit_selected else R.string.cd_outfit_option,
                    label
                )
                val previewPainter = if (isInspection) {
                    painterResource(outfit.previewRes)
                } else {
                    null
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    tonalElevation = if (isSelected) 4.dp else 0.dp,
                    modifier = Modifier
                        .width(114.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelectOutfit(outfit) }
                        .semantics {
                            selected = isSelected
                            contentDescription = accessibilityText
                        }
                        .testTag("outfit_card_${outfit.id}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            extras.lavenderPill.copy(alpha = if (isSelected) 0.55f else 0.25f),
                                            extras.pinkPill.copy(alpha = if (isSelected) 0.35f else 0.14f)
                                        )
                                    )
                                )
                        ) {
                            AsyncImage(
                                model = outfit.previewRes,
                                contentDescription = null,
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 4.dp)
                            )

                            if (isSelected) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessoryPickerSection(
    selectedAccessory: YunaAccessory,
    onSelectAccessory: (YunaAccessory) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.accessories_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            YunaAccessory.entries.forEach { acc ->
                FilterChip(
                    selected = acc == selectedAccessory,
                    onClick = { onSelectAccessory(acc) },
                    label = { Text(stringResource(acc.labelRes), maxLines = 1) },
                    modifier = Modifier.testTag("accessory_chip_${acc.id}")
                )
            }
        }
    }
}

@Composable
private fun RoomPickerSection(
    selectedRoom: YunaRoom,
    onSelectRoom: (YunaRoom) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MeetingRoom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.room_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            YunaRoom.entries.forEach { room ->
                FilterChip(
                    selected = room == selectedRoom,
                    onClick = { onSelectRoom(room) },
                    label = { Text(stringResource(room.labelRes), maxLines = 1) },
                    modifier = Modifier.testTag("room_chip_${room.id}")
                )
            }
        }
    }
}

@Composable
internal fun CuteVoiceSection(
    voiceCutenessOffset: Float,
    onCutenessChange: (Float) -> Unit,
    onPreviewVoice: (YunaExpression) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cute_voice_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.voice_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.voice_cuteness_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = voiceCutenessOffset,
                    onValueChange = onCutenessChange,
                    valueRange = -0.14f..0.22f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_cuteness_slider")
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                val samples = listOf(
                    YunaExpression.HAPPY to R.string.voice_test_happy,
                    YunaExpression.THINKING to R.string.voice_test_thinking,
                    YunaExpression.SLEEPY to R.string.voice_test_sleepy,
                    YunaExpression.SURPRISED to R.string.voice_test_surprised
                )
                samples.forEach { (expr, labelRes) ->
                    OutlinedButton(
                        onClick = { onPreviewVoice(expr) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("voice_test_${expr.name.lowercase()}")
                    ) {
                        Text(stringResource(labelRes), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneFolderSyncSection(
    folderName: String?,
    lastSyncLabel: String?,
    onPickFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onRestore: () -> Unit,
    onDisconnect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phone_folder_sync_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.sync_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (!folderName.isNullOrBlank()) {
                    buildString {
                        append(stringResource(R.string.sync_folder_connected, folderName))
                        if (!lastSyncLabel.isNullOrBlank()) {
                            append(" • $lastSyncLabel")
                        }
                    }
                } else {
                    stringResource(R.string.sync_folder_none)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.sync_section_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (folderName.isNullOrBlank()) {
                FilledTonalButton(
                    onClick = onPickFolder,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_pick_folder_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.sync_pick_folder))
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = onSyncNow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sync_now_button")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sync_now), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRestore,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sync_restore_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sync_restore), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("sync_disconnect_button")
                ) {
                    Text(stringResource(R.string.sync_disconnect))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FloatingCompanionSection(
    isRunning: Boolean,
    isSharingScreen: Boolean,
    sizeScale: Float,
    opacity: Float,
    bubbleDurationSeconds: Int,
    bubbleOpacity: Float,
    pinnedBallShortcuts: List<String>,
    recentBallTool: RecentBallTool?,
    knownPeople: List<CallerPersonProfile>,
    callLogs: List<CallEventLog>,
    calmModeEnabled: Boolean,
    chibiModeEnabled: Boolean,
    climbObjectsEnabled: Boolean,
    ledgeServiceConnected: Boolean,
    onToggleFloating: () -> Unit,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onBubbleDurationChange: (Int) -> Unit,
    onBubbleOpacityChange: (Float) -> Unit,
    onTogglePinnedShortcut: (String) -> Unit,
    onCalmModeChange: (Boolean) -> Unit,
    onChibiModeChange: (Boolean) -> Unit,
    onClimbObjectsChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    val resolvedPinnedPreview = remember(
        pinnedBallShortcuts,
        recentBallTool,
        knownPeople,
        callLogs,
        isSharingScreen
    ) {
        PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = pinnedBallShortcuts,
            recentTool = recentBallTool,
            knownPeople = knownPeople,
            callLogs = callLogs,
            isSharingScreen = isSharingScreen
        )
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("floating_companion_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.floating_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSharingScreen) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("floating_screen_status_badge")
                ) {
                    Text(
                        text = stringResource(
                            if (isSharingScreen) R.string.floating_screen_status_live
                            else R.string.floating_screen_status_idle
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSharingScreen) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.floating_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = onToggleFloating,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("floating_toggle_button")
            ) {
                Text(
                    stringResource(
                        if (isRunning) R.string.floating_stop_button else R.string.floating_start_button
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.floating_size_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = sizeScale,
                    onValueChange = onSizeChange,
                    valueRange = 0.6f..1.4f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_size_slider")
                )
                Text(
                    text = "${(sizeScale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.floating_opacity_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.35f..1.0f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("floating_opacity_slider")
                )
                Text(
                    text = "${(opacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.floating_ball_bubbles_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.floating_bubble_duration_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = bubbleDurationSeconds.toFloat(),
                    onValueChange = { onBubbleDurationChange(it.roundToInt()) },
                    valueRange = 5f..60f,
                    steps = 10,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_ball_duration_slider")
                )
                Text(
                    text = "${bubbleDurationSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("quick_ball_duration_value")
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                listOf(10, 20, 30, 60).forEach { seconds ->
                    FilterChip(
                        selected = bubbleDurationSeconds == seconds,
                        onClick = { onBubbleDurationChange(seconds) },
                        label = { Text("${seconds}s") },
                        modifier = Modifier.testTag("quick_ball_duration_chip_$seconds")
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.floating_bubble_opacity_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = bubbleOpacity,
                    onValueChange = onBubbleOpacityChange,
                    valueRange = 0.35f..1.0f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_ball_bubble_opacity_slider")
                )
                Text(
                    text = "${(bubbleOpacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("quick_ball_bubble_opacity_value")
                )
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(bubbleOpacity.coerceIn(0.35f, 1.0f))
                    .testTag("quick_ball_bubble_preview")
            ) {
                Text(
                    text = stringResource(
                        R.string.floating_bubble_preview_text,
                        bubbleDurationSeconds,
                        (bubbleOpacity * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = stringResource(R.string.floating_pinned_shortcuts_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.floating_pinned_shortcuts_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BallPinnedShortcut.entries.forEach { shortcut ->
                    val isPinned = shortcut.id in pinnedBallShortcuts
                    FilterChip(
                        selected = isPinned,
                        onClick = { onTogglePinnedShortcut(shortcut.id) },
                        label = { Text(shortcut.label, maxLines = 1) },
                        modifier = Modifier.testTag("ball_pin_chip_${shortcut.id}")
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("ball_pinned_preview")
            ) {
                val previewText = if (resolvedPinnedPreview.isEmpty()) {
                    "None selected — tap a chip to pin"
                } else {
                    "Active on ball: ${resolvedPinnedPreview.joinToString(" • ") { it.chipLabel }}"
                }
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.floating_calm_mode_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.floating_calm_mode_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = calmModeEnabled,
                    onCheckedChange = onCalmModeChange,
                    modifier = Modifier.testTag("floating_calm_mode_switch")
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.floating_edge_climb_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.floating_edge_climb_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = climbObjectsEnabled,
                    onCheckedChange = onClimbObjectsChange,
                    modifier = Modifier.testTag("floating_climb_objects_switch")
                )
            }
            if (climbObjectsEnabled) {
                Text(
                    text = stringResource(
                        if (ledgeServiceConnected) R.string.floating_ledge_status_on
                        else R.string.floating_ledge_status_needed
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ledgeServiceConnected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    modifier = Modifier.testTag("floating_ledge_status_text")
                )
                if (!ledgeServiceConnected) {
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("floating_open_accessibility_button")
                    ) {
                        Text(stringResource(R.string.floating_open_accessibility))
                    }
                }
            }
            Text(
                text = stringResource(R.string.screen_read_one_shot_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 0.dp)
    )
}

