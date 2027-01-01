package com.example.ui.components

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
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OnDeviceModelUtils
import com.example.model.AiBrainMode
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderCapabilities
import com.example.model.AiTaskSlot
import com.example.model.AiUrlValidator
import com.example.model.OnDeviceModelState
import com.example.model.PendingGeminiFallbackPrompt
import com.example.model.PendingOnlineSendPrompt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YunaAiModelsScreen(
    aiModels: AiModelsState,
    onClose: () -> Unit,
    onSelectQuickProvider: (AiProvider) -> Unit,
    onSelectHardProvider: (AiProvider) -> Unit,
    onUpdateModelName: (AiProvider, String) -> Unit,
    onUpdateBaseUrl: (AiProvider, String) -> Unit,
    onSaveApiKey: (AiProvider, String) -> Unit,
    onDeleteApiKey: (AiProvider) -> Unit,
    onLoadModels: (AiProvider, String?) -> Unit,
    onTestConnection: (AiProvider, String?) -> Unit,
    onImportOnDeviceModel: () -> Unit = {},
    onDownloadCatalogModel: (String, String?) -> Unit = { _, _ -> },
    onCancelOnDeviceDownload: () -> Unit = {},
    onPauseOnDeviceDownload: () -> Unit = onCancelOnDeviceDownload,
    onDiscardOnDevicePartial: (String) -> Unit = {},
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    onLoadAndTestOnDeviceModel: () -> Unit = {},
    onUnloadOnDeviceModel: () -> Unit = {},
    onDeleteOnDeviceModel: () -> Unit = {},
    onSelectBrainMode: (AiBrainMode) -> Unit = {},
    onTogglePrivateMode: (Boolean) -> Unit = {},
    initialSelectedProvider: AiProvider = aiModels.quickProvider
) {
    BackHandler(onBack = onClose)

    var selectedProvider by remember { mutableStateOf(initialSelectedProvider) }
    // Keep raw API key strictly in transient local Compose state, never in ViewModel UiState.
    var apiKeyDraft by remember(selectedProvider) { mutableStateOf("") }
    var keyVisible by remember(selectedProvider) { mutableStateOf(false) }

    val cfg = aiModels.configFor(selectedProvider)
    val baseUrlError = if (selectedProvider.requiresCustomBaseUrl && cfg.customBaseUrl.isNotBlank()) {
        AiUrlValidator.validateHttpsBaseUrl(cfg.customBaseUrl).exceptionOrNull()?.message
    } else null
    val supportedCaps = remember(selectedProvider, cfg.modelName) {
        AiProviderCapabilities.supportedCapabilities(selectedProvider, cfg.modelName)
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_models_screen")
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
                    .padding(bottom = 24.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("ai_models_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = stringResource(R.string.ai_models_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (aiModels.privateModeEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.testTag("ai_header_mode_badge")
                    ) {
                        Text(
                            text = if (aiModels.privateModeEnabled) {
                                stringResource(R.string.ai_private_mode_active_badge)
                            } else {
                                stringResource(aiModels.brainMode.labelRes)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (aiModels.privateModeEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Security guarantee banner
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
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_models_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // Say clearly when another setting overrides the choices below
                if (aiModels.privateModeEnabled || aiModels.brainMode == AiBrainMode.OFFLINE) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().testTag("ai_offline_override_warning")
                    ) {
                        Text(
                            text = "Offline or Private mode is on, so only the on-device model is used. " +
                                "Your Quick chat and Hard tasks choices are ignored. " +
                                "For online models, set Brain Mode to Auto below and turn Private Mode off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Model routing: Quick chat vs Hard tasks
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_slot_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        RoutingSlotRow(
                            icon = Icons.Rounded.Speed,
                            title = stringResource(R.string.ai_slot_quick_chat),
                            activeProvider = aiModels.quickProvider,
                            activeModel = aiModels.effectiveModel(AiTaskSlot.QUICK_CHAT),
                            tagPrefix = "ai_quick_provider",
                            onSelect = onSelectQuickProvider
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        RoutingSlotRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = stringResource(R.string.ai_slot_hard_tasks),
                            activeProvider = aiModels.hardProvider,
                            activeModel = aiModels.effectiveModel(AiTaskSlot.HARD_TASKS),
                            tagPrefix = "ai_hard_provider",
                            onSelect = onSelectHardProvider
                        )
                    }
                }

                // Provider tabs
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    AiProvider.entries.forEach { provider ->
                        val isSelected = provider == selectedProvider
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedProvider = provider },
                            label = {
                                Text(
                                    text = stringResource(provider.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("ai_provider_tab_${provider.id}")
                        )
                    }
                }

                // Active provider configuration card
                if (selectedProvider.isOnDevice) {
                    OnDeviceProviderCard(
                        onDevice = aiModels.onDevice,
                        supportedCaps = supportedCaps,
                        onImportModel = onImportOnDeviceModel,
                        onLoadAndTest = onLoadAndTestOnDeviceModel,
                        onUnload = onUnloadOnDeviceModel,
                        onDelete = onDeleteOnDeviceModel
                    )
                    YunaOnDeviceCatalogCard(
                        onDevice = aiModels.onDevice,
                        onInstallModel = onDownloadCatalogModel,
                        onPauseDownload = onPauseOnDeviceDownload,
                        onDiscardPartialDownload = onDiscardOnDevicePartial,
                        onToggleWifiOnlyDownloads = onToggleWifiOnlyDownloads,
                        onCancelDownload = onCancelOnDeviceDownload
                    )
                } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        // Provider header + key status badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(selectedProvider.labelRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (cfg.hasSavedKey) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("ai_key_status_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (cfg.hasSavedKey) Icons.Rounded.Lock else Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = if (cfg.hasSavedKey) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (cfg.hasSavedKey) R.string.ai_api_key_saved_badge
                                            else R.string.ai_api_key_none_badge
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cfg.hasSavedKey) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Custom HTTPS Base URL field + NVIDIA NIM preset
                        if (selectedProvider.requiresCustomBaseUrl) {
                            OutlinedTextField(
                                value = cfg.customBaseUrl,
                                onValueChange = { onUpdateBaseUrl(selectedProvider, it) },
                                label = { Text(stringResource(R.string.ai_base_url_label)) },
                                placeholder = { Text(stringResource(R.string.ai_base_url_hint)) },
                                isError = baseUrlError != null,
                                supportingText = baseUrlError?.let { err -> { Text(err) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    autoCorrectEnabled = false,
                                    capitalization = KeyboardCapitalization.None
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_base_url_input")
                            )
                            if (selectedProvider == AiProvider.CUSTOM) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = cfg.customBaseUrl.trim().removeSuffix("/") == AiProvider.NVIDIA_NIM_BASE_URL,
                                        onClick = {
                                            onUpdateBaseUrl(AiProvider.CUSTOM, AiProvider.NVIDIA_NIM_BASE_URL)
                                            if (cfg.modelName.isBlank()) {
                                                onUpdateModelName(AiProvider.CUSTOM, AiProvider.NVIDIA_DEFAULT_MODEL)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.ai_nvidia_preset_chip),
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.testTag("ai_nvidia_preset_chip")
                                    )
                                    Text(
                                        text = stringResource(R.string.ai_nvidia_preset_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // API Key field (masked by default with 48dp show/hide toggle)
                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = { Text(stringResource(R.string.ai_api_key_label)) },
                            placeholder = {
                                Text(
                                    if (selectedProvider == AiProvider.GEMINI) {
                                        stringResource(R.string.ai_api_key_gemini_hint)
                                    } else if (cfg.hasSavedKey) {
                                        "•••••••• (saved)"
                                    } else {
                                        "sk-…"
                                    }
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (keyVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                                capitalization = KeyboardCapitalization.None
                            ),
                            trailingIcon = {
                                IconButton(
                                    onClick = { keyVisible = !keyVisible },
                                    modifier = Modifier.testTag("ai_toggle_key_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (keyVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = stringResource(
                                            if (keyVisible) R.string.cd_hide_api_key
                                            else R.string.cd_show_api_key
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_api_key_input")
                        )

                        // Save & Delete key buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val keyToSave = apiKeyDraft.trim()
                                    if (keyToSave.isNotEmpty()) {
                                        onSaveApiKey(selectedProvider, keyToSave)
                                        apiKeyDraft = ""
                                        keyVisible = false
                                    }
                                },
                                enabled = apiKeyDraft.isNotBlank(),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_save_key_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.ai_save_key), maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    apiKeyDraft = ""
                                    keyVisible = false
                                    onDeleteApiKey(selectedProvider)
                                },
                                enabled = cfg.hasSavedKey || apiKeyDraft.isNotBlank(),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_delete_key_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.ai_delete_key), maxLines = 1)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Model name input + Load models button
                        OutlinedTextField(
                            value = cfg.modelName,
                            onValueChange = { onUpdateModelName(selectedProvider, it) },
                            label = { Text(stringResource(R.string.ai_model_name_label)) },
                            placeholder = {
                                Text(selectedProvider.defaultQuickModel.ifBlank { "model-id" })
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                capitalization = KeyboardCapitalization.None
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_model_name_input")
                        )

                        val cloudBlocked = aiModels.privateModeEnabled || aiModels.brainMode == AiBrainMode.OFFLINE
                        if (selectedProvider.supportsListModels) {
                            OutlinedButton(
                                onClick = {
                                    onLoadModels(selectedProvider, apiKeyDraft.trim().ifBlank { null })
                                },
                                enabled = !cfg.isLoadingModels && !cloudBlocked,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_load_models_button")
                            ) {
                                if (cfg.isLoadingModels) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.ai_load_models), maxLines = 1)
                            }
                        }

                        if (cfg.availableModels.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                cfg.availableModels.forEachIndexed { idx, modelId ->
                                    FilterChip(
                                        selected = cfg.modelName == modelId,
                                        onClick = { onUpdateModelName(selectedProvider, modelId) },
                                        label = {
                                            Text(
                                                text = modelId,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("ai_loaded_model_chip_$idx")
                                    )
                                }
                            }
                        }

                        // Capability badges
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.ai_cap_supported_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AiFeatureCapability.entries.forEach { cap ->
                                    val supported = cap in supportedCaps
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (supported) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        },
                                        modifier = Modifier.testTag("ai_cap_badge_${cap.name.lowercase()}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (supported) {
                                                    Icons.Rounded.CheckCircle
                                                } else {
                                                    Icons.Rounded.RemoveCircleOutline
                                                },
                                                contentDescription = null,
                                                tint = if (supported) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outline
                                                },
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = stringResource(cap.labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (supported) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Test connection button
                        Button(
                            onClick = {
                                onTestConnection(selectedProvider, apiKeyDraft.trim().ifBlank { null })
                            },
                            enabled = !cfg.isTesting && !cloudBlocked,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_test_connection_button")
                        ) {
                            if (cfg.isTesting) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.WifiTethering,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ai_test_connection), maxLines = 1)
                        }

                        // Test / Load status message
                        cfg.testStatusMessage?.let { status ->
                            val isOk = cfg.testSucceeded == true
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isOk) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_test_status_message")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOk) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.ErrorOutline
                                        },
                                        contentDescription = null,
                                        tint = if (isOk) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isOk) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // Brain Mode + Private Mode controls
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_brain_mode_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            AiBrainMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = mode == aiModels.brainMode,
                                    enabled = !aiModels.privateModeEnabled,
                                    onClick = { onSelectBrainMode(mode) },
                                    label = {
                                        Text(
                                            text = stringResource(mode.labelRes),
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("ai_brain_mode_${mode.id}")
                                )
                            }
                        }
                        val brainDescRes = when {
                            aiModels.privateModeEnabled -> R.string.ai_private_mode_desc
                            aiModels.brainMode == AiBrainMode.ONLINE -> R.string.ai_brain_mode_online_desc
                            aiModels.brainMode == AiBrainMode.OFFLINE -> R.string.ai_brain_mode_offline_desc
                            else -> R.string.ai_brain_mode_auto_desc
                        }
                        Text(
                            text = stringResource(brainDescRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (aiModels.privateModeEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.ai_private_mode_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (aiModels.privateModeEnabled) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.testTag("ai_private_mode_badge")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.ai_private_mode_active_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.ai_private_mode_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = aiModels.privateModeEnabled,
                                onCheckedChange = onTogglePrivateMode,
                                modifier = Modifier.testTag("ai_private_mode_switch")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutingSlotRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    activeProvider: AiProvider,
    activeModel: String,
    tagPrefix: String,
    onSelect: (AiProvider) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = activeModel.ifBlank { stringResource(activeProvider.labelRes) },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            AiProvider.entries.forEach { provider ->
                FilterChip(
                    selected = provider == activeProvider,
                    onClick = { onSelect(provider) },
                    label = { Text(stringResource(provider.labelRes), maxLines = 1) },
                    modifier = Modifier.testTag("${tagPrefix}_${provider.id}")
                )
            }
        }
    }
}

@Composable
fun GeminiFallbackDialog(
    prompt: PendingGeminiFallbackPrompt,
    onUseGemini: () -> Unit,
    onCancel: () -> Unit
) {
    val providerLabel = stringResource(prompt.provider.labelRes)
    val featureLabels = prompt.unsupportedFeatures.map { stringResource(it.labelRes) }.joinToString(", ")
    val modelDisplay = prompt.modelName.ifBlank { "default model" }

    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.testTag("gemini_fallback_dialog"),
        title = {
            Text(text = stringResource(R.string.ai_gemini_offer_title))
        },
        text = {
            Text(
                text = stringResource(
                    R.string.ai_gemini_offer_body,
                    providerLabel,
                    modelDisplay,
                    featureLabels
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = onUseGemini,
                modifier = Modifier.testTag("gemini_fallback_confirm")
            ) {
                Text(stringResource(R.string.ai_gemini_offer_use))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("gemini_fallback_cancel")
            ) {
                Text(stringResource(R.string.ai_gemini_offer_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnDeviceProviderCard(
    onDevice: OnDeviceModelState,
    supportedCaps: Set<AiFeatureCapability>,
    onImportModel: () -> Unit,
    onLoadAndTest: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit
) {
    val isBusy = onDevice.isCopying || onDevice.isDownloading || onDevice.isLoading

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_ondevice_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.ai_provider_on_device),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("ai_ondevice_no_key_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.ai_ondevice_no_key_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.ai_ondevice_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // File + Storage summary
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_ondevice_storage_info")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (onDevice.hasModel) {
                                onDevice.fileName
                            } else {
                                stringResource(R.string.ai_ondevice_no_model)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onDevice.isLoaded) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_ondevice_loaded_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.ai_ondevice_file_size_label,
                                    if (onDevice.hasModel) OnDeviceModelUtils.formatBytes(onDevice.fileSizeBytes) else "—"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.ai_ondevice_free_storage_label,
                                OnDeviceModelUtils.formatBytes(onDevice.freeStorageBytes)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Copy / Download / Load progress
            if (isBusy) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val label = when {
                        onDevice.isCopying -> onDevice.statusMessage ?: stringResource(
                            R.string.ai_ondevice_copying,
                            (onDevice.copyProgress * 100).toInt().coerceIn(0, 100)
                        )
                        onDevice.isDownloading -> onDevice.statusMessage ?: "Downloading model… ${(onDevice.copyProgress * 100).toInt().coerceIn(0, 100)}%"
                        else -> onDevice.statusMessage ?: stringResource(R.string.ai_ondevice_loading)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if ((onDevice.isCopying || onDevice.isDownloading) && onDevice.copyProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { onDevice.copyProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_ondevice_progress_bar")
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_ondevice_progress_bar")
                        )
                    }
                }
            }

            // Import / Replace model button
            Button(
                onClick = onImportModel,
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_ondevice_import_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (onDevice.hasModel) R.string.ai_ondevice_replace_button
                        else R.string.ai_ondevice_import_button
                    ),
                    maxLines = 1
                )
            }

            // Load / Test, Unload memory, Delete model
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onLoadAndTest,
                    enabled = onDevice.hasModel && !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_ondevice_load_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.ai_ondevice_load_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onUnload,
                    enabled = onDevice.isLoaded && !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_ondevice_unload_button")
                ) {
                    Text(
                        text = stringResource(R.string.ai_ondevice_unload_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onDevice.hasModel) {
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ondevice_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ai_ondevice_delete_button), maxLines = 1)
                }
            }

            // Clear error message banner
            onDevice.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ondevice_error_text")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Status message banner when not busy and no error
            if (!isBusy && onDevice.errorMessage == null && !onDevice.statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ondevice_status_text")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = onDevice.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Capability badges
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.ai_cap_supported_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiFeatureCapability.entries.forEach { cap ->
                        val supported = cap in supportedCaps
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (supported) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.testTag("ai_cap_badge_${cap.name.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (supported) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = null,
                                    tint = if (supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(cap.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (supported) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_ondevice_offline_tasks_badge")
            ) {
                Text(
                    text = "Offline device tasks enabled: timers, alarms, flashlight, reminders, app launch, battery & call journal.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            Text(
                text = stringResource(R.string.ai_ondevice_idle_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun OnlineSendConfirmDialog(
    prompt: PendingOnlineSendPrompt,
    onSendOnline: () -> Unit,
    onKeepOnDevice: () -> Unit,
    onCancel: () -> Unit
) {
    val targetLabel = stringResource(prompt.targetProvider.labelRes)
    val modelDisplay = prompt.targetModel.ifBlank { "default model" }

    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.testTag("online_send_dialog"),
        title = {
            Text(text = stringResource(R.string.ai_online_confirm_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(
                        if (prompt.startedOfflineWarning) {
                            R.string.ai_online_confirm_offline_origin_body
                        } else {
                            R.string.ai_online_confirm_body
                        },
                        prompt.reasonLabel,
                        targetLabel,
                        modelDisplay
                    )
                )
                if (prompt.canAnswerOnDevice) {
                    OutlinedButton(
                        onClick = onKeepOnDevice,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("online_send_keep_local")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_online_confirm_keep_local))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSendOnline,
                modifier = Modifier.testTag("online_send_confirm")
            ) {
                Text(stringResource(R.string.ai_online_confirm_send))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("online_send_cancel")
            ) {
                Text(stringResource(R.string.ai_online_confirm_cancel))
            }
        }
    )
}
