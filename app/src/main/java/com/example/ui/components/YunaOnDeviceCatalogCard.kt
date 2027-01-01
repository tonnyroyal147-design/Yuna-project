package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.OnDeviceModelUtils
import com.example.model.OnDeviceCatalogModel
import com.example.model.OnDeviceModelCatalog
import com.example.model.OnDeviceModelState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YunaOnDeviceCatalogCard(
    onDevice: OnDeviceModelState,
    onInstallModel: (modelId: String, hfToken: String?) -> Unit,
    onPauseDownload: () -> Unit = {},
    onDiscardPartialDownload: (modelId: String) -> Unit = {},
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    onCancelDownload: () -> Unit = onPauseDownload,
    modifier: Modifier = Modifier
) {
    var pendingTokenModel by remember { mutableStateOf<OnDeviceCatalogModel?>(null) }
    val isBusy = onDevice.isCopying || onDevice.isDownloading || onDevice.isLoading

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_ondevice_catalog_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Android System Models (Direct Install)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Verified .litertlm downloads saved directly to phone storage — pause & resume supported.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Detected device RAM & Wi-Fi-only guard row
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (onDevice.deviceRamGb > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("ai_ondevice_ram_info")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Detected phone RAM: ${onDevice.deviceRamGb} GB",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (onDevice.wifiOnlyDownloads) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Wi-Fi only downloads (save mobile data)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = onDevice.wifiOnlyDownloads,
                            onCheckedChange = onToggleWifiOnlyDownloads,
                            modifier = Modifier.testTag("ai_ondevice_wifi_only_switch")
                        )
                    }
                }
            }

            if (onDevice.storageLocationPath.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ondevice_storage_path")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Saved to: ${onDevice.storageLocationPath}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            OnDeviceModelCatalog.models.forEach { model ->
                val isInstalled = onDevice.hasModel && onDevice.fileName.equals(model.fileName, ignoreCase = true)
                val isThisDownloading = onDevice.isDownloading && onDevice.activeDownloadModelId == model.id
                val partialBytes = onDevice.partialBytesByFileName[model.fileName] ?: 0L
                val remainingBytes = (model.sizeBytes - partialBytes).coerceAtLeast(0L)
                val fitsStorage = onDevice.freeStorageBytes <= 0L ||
                    OnDeviceModelUtils.hasEnoughStorage(remainingBytes, onDevice.freeStorageBytes)
                val ramFit = OnDeviceModelUtils.evaluateRamFit(model.recommendedRamGb, onDevice.deviceRamGb)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            isInstalled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            isThisDownloading -> MaterialTheme.colorScheme.primary
                            partialBytes > 0L -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ondevice_catalog_item_${model.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = model.publisher,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (model.requiresToken) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                }
                            ) {
                                Text(
                                    text = model.tierLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (model.requiresToken) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = model.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MetricChip(
                                icon = Icons.Rounded.Storage,
                                label = "Storage: ${OnDeviceModelUtils.formatBytes(model.sizeBytes)}"
                            )
                            MetricChip(
                                icon = Icons.Rounded.Memory,
                                label = "${model.recommendedRamGb} GB+ RAM"
                            )
                            if (ramFit != OnDeviceModelUtils.RamFit.UNKNOWN) {
                                val (bg, fg, ic) = when (ramFit) {
                                    OnDeviceModelUtils.RamFit.GREAT -> Triple(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                        MaterialTheme.colorScheme.onPrimaryContainer,
                                        Icons.Rounded.CheckCircle
                                    )
                                    OnDeviceModelUtils.RamFit.TIGHT -> Triple(
                                        MaterialTheme.colorScheme.secondaryContainer,
                                        MaterialTheme.colorScheme.onSecondaryContainer,
                                        Icons.Rounded.WarningAmber
                                    )
                                    OnDeviceModelUtils.RamFit.LOW -> Triple(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        Icons.Rounded.WarningAmber
                                    )
                                    OnDeviceModelUtils.RamFit.UNKNOWN -> Triple(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                        Icons.Rounded.Memory
                                    )
                                }
                                MetricChip(
                                    icon = ic,
                                    label = ramFit.label,
                                    containerColor = bg,
                                    contentColor = fg,
                                    testTag = "ondevice_ram_fit_${model.id}"
                                )
                            }
                            if (model.requiresToken) {
                                MetricChip(
                                    icon = Icons.Rounded.Key,
                                    label = "HF token required"
                                )
                            }
                        }

                        if (!fitsStorage && !isInstalled && !isThisDownloading) {
                            Text(
                                text = "Needs ${OnDeviceModelUtils.formatBytes(remainingBytes + OnDeviceModelUtils.STORAGE_BUFFER_BYTES)} free (incl. 150 MB buffer).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (isThisDownloading) {
                            val pct = (onDevice.copyProgress * 100).toInt().coerceIn(0, 100)
                            Text(
                                text = onDevice.statusMessage ?: "Downloading… $pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (onDevice.copyProgress > 0f) {
                                LinearProgressIndicator(
                                    progress = { onDevice.copyProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ondevice_catalog_progress_${model.id}")
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ondevice_catalog_progress_${model.id}")
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ondevice_catalog_cancel_${model.id}")
                                ) {
                                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause", maxLines = 1)
                                }
                                TextButton(
                                    onClick = { onDiscardPartialDownload(model.id) },
                                    modifier = Modifier.testTag("ondevice_catalog_discard_${model.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Discard", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        } else if (isInstalled) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("ondevice_catalog_installed_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Installed on phone storage (${OnDeviceModelUtils.formatBytes(onDevice.fileSizeBytes)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else if (partialBytes > 0L) {
                            val pct = ((partialBytes.toFloat() / model.sizeBytes.toFloat()) * 100f).toInt().coerceIn(0, 99)
                            LinearProgressIndicator(
                                progress = { (partialBytes.toFloat() / model.sizeBytes.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Paused at ${OnDeviceModelUtils.formatBytes(partialBytes)} of ${OnDeviceModelUtils.formatBytes(model.sizeBytes)} ($pct%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        if (model.requiresToken) pendingTokenModel = model
                                        else onInstallModel(model.id, null)
                                    },
                                    enabled = !isBusy && fitsStorage,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ondevice_catalog_resume_${model.id}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resume", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onDiscardPartialDownload(model.id) },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("ondevice_catalog_discard_${model.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Discard partial download",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (model.requiresToken) {
                                        pendingTokenModel = model
                                    } else {
                                        onInstallModel(model.id, null)
                                    }
                                },
                                enabled = !isBusy && fitsStorage,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ondevice_catalog_install_${model.id}")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Install · ${OnDeviceModelUtils.formatBytes(model.sizeBytes)}",
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingTokenModel?.let { model ->
        var tokenDraft by remember(model.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingTokenModel = null },
            title = { Text("Hugging Face token for ${model.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This model requires accepting its license on Hugging Face first. Paste a read-only access token to download it directly to phone storage (used only for this request, never saved).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("hf_… read token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.None
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ondevice_hf_token_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tok = tokenDraft.trim().takeIf { it.isNotBlank() }
                        pendingTokenModel = null
                        onInstallModel(model.id, tok)
                    },
                    enabled = tokenDraft.isNotBlank(),
                    modifier = Modifier.testTag("ondevice_hf_token_confirm")
                ) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTokenModel = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}
