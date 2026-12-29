package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppUpdateParser
import com.example.model.AppUpdateUiState
import com.example.model.UpdateDownloadPhase

/**
 * Grouped callback holder for in-app updates so callers keep parameter lists compact.
 */
data class YunaUpdateActions(
    val onSaveRepo: (String) -> Unit = {},
    val onCheckForUpdates: () -> Unit = {},
    val onPickLocalUpdateApk: () -> Unit = {},
    val onOpenUpdateDialog: () -> Unit = {},
    val onStartDownload: () -> Unit = {},
    val onCancelDownload: () -> Unit = {},
    val onInstallReadyApk: () -> Unit = {},
    val onOpenInstallPermissionSettings: () -> Unit = {},
    val onDismissLater: () -> Unit = {},
    val onIgnoreUpdate: () -> Unit = {}
)

/**
 * Settings > About section displaying installed version, GitHub repo setting,
 * daily check timestamp, manual "Check for updates", and private "Install update from file".
 */
@Composable
fun YunaAboutUpdateSection(
    updateState: AppUpdateUiState,
    actions: YunaUpdateActions
) {
    var repoInput by remember(updateState.configuredRepo) {
        mutableStateOf(updateState.configuredRepo)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_about_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.about_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(
                        R.string.about_installed_version,
                        updateState.installedVersionName.ifBlank { "1.0" },
                        updateState.installedVersionCode
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("about_installed_version_text")
                )
                Text(
                    text = stringResource(R.string.about_last_checked, updateState.formattedLastCheck()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    label = { Text(stringResource(R.string.about_repo_label)) },
                    placeholder = { Text(stringResource(R.string.about_repo_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("about_repo_input")
                )
                OutlinedButton(
                    onClick = { actions.onSaveRepo(repoInput) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("about_save_repo_button")
                ) {
                    Text(stringResource(R.string.about_save_repo))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = actions.onCheckForUpdates,
                    enabled = !updateState.isChecking,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("check_updates_button")
                ) {
                    if (updateState.isChecking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.about_checking_updates), maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.about_check_updates), maxLines = 1)
                    }
                }
            }

            OutlinedButton(
                onClick = actions.onPickLocalUpdateApk,
                enabled = updateState.downloadPhase != UpdateDownloadPhase.DOWNLOADING &&
                    updateState.downloadPhase != UpdateDownloadPhase.VERIFYING,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("about_install_from_file_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.about_install_from_file), maxLines = 1)
            }

            updateState.availableRelease?.let { release ->
                Button(
                    onClick = actions.onOpenUpdateDialog,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("about_view_update_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.about_view_update, release.tagName),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            updateState.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("about_update_status_text")
                )
            }

            Text(
                text = stringResource(R.string.about_update_safety_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Dialog displaying available GitHub Release metadata, download progress,
 * SHA-256 verification status, and Update / Later / Ignore actions.
 */
@Composable
fun YunaUpdateDialog(
    updateState: AppUpdateUiState,
    actions: YunaUpdateActions
) {
    val release = updateState.availableRelease ?: return
    val phase = updateState.downloadPhase
    val percent = (updateState.downloadProgress * 100f).toInt().coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = {
            if (phase != UpdateDownloadPhase.DOWNLOADING && phase != UpdateDownloadPhase.VERIFYING) {
                actions.onDismissLater()
            }
        },
        icon = {
            Icon(
                imageVector = when (phase) {
                    UpdateDownloadPhase.READY_TO_INSTALL -> Icons.Rounded.VerifiedUser
                    UpdateDownloadPhase.ERROR -> Icons.Rounded.ErrorOutline
                    UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION -> Icons.Rounded.Security
                    else -> Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = if (phase == UpdateDownloadPhase.ERROR) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        },
        title = {
            Text(
                text = when (phase) {
                    UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION ->
                        stringResource(R.string.update_unknown_apps_title)
                    else ->
                        stringResource(R.string.update_dialog_title)
                }
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.update_version_row,
                                updateState.installedVersionName.ifBlank { "1.0" },
                                updateState.installedVersionCode,
                                release.tagName
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("update_dialog_versions")
                        )
                        Text(
                            text = stringResource(
                                R.string.update_size_row,
                                AppUpdateParser.formatBytes(release.apkSizeBytes)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // SHA-256 verification pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (updateState.verifiedSha256 != null) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.VerifiedUser
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (updateState.verifiedSha256 != null) {
                            stringResource(
                                R.string.update_sha_verified,
                                updateState.verifiedSha256.take(16)
                            )
                        } else {
                            stringResource(R.string.update_sha_pending)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = phase == UpdateDownloadPhase.DOWNLOADING) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.update_downloading, percent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            progress = { updateState.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_progress_bar")
                        )
                        val totalLabel = if (updateState.totalBytes > 0L) {
                            AppUpdateParser.formatBytes(updateState.totalBytes)
                        } else {
                            AppUpdateParser.formatBytes(release.apkSizeBytes)
                        }
                        Text(
                            text = "${AppUpdateParser.formatBytes(updateState.downloadedBytes)} / $totalLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = phase == UpdateDownloadPhase.VERIFYING) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.update_verifying),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                AnimatedVisibility(visible = phase == UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.update_unknown_apps_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                updateState.errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("update_error_text")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.update_whats_new),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("update_release_notes_text")
                )
            }
        },
        confirmButton = {
            when (phase) {
                UpdateDownloadPhase.DOWNLOADING, UpdateDownloadPhase.VERIFYING -> {
                    TextButton(
                        onClick = actions.onCancelDownload,
                        modifier = Modifier.testTag("update_cancel_button")
                    ) {
                        Text(stringResource(R.string.update_action_cancel))
                    }
                }
                UpdateDownloadPhase.NEEDS_INSTALL_PERMISSION -> {
                    Button(
                        onClick = actions.onOpenInstallPermissionSettings,
                        modifier = Modifier.testTag("update_allow_installs_button")
                    ) {
                        Text(stringResource(R.string.update_action_open_settings))
                    }
                }
                UpdateDownloadPhase.READY_TO_INSTALL -> {
                    Button(
                        onClick = actions.onInstallReadyApk,
                        modifier = Modifier.testTag("update_install_now_button")
                    ) {
                        Text(stringResource(R.string.update_action_install))
                    }
                }
                UpdateDownloadPhase.ERROR -> {
                    if (release.apkDownloadUrl.isBlank()) {
                        Button(
                            onClick = actions.onPickLocalUpdateApk,
                            modifier = Modifier.testTag("update_pick_another_apk_button")
                        ) {
                            Text(stringResource(R.string.about_install_from_file))
                        }
                    } else {
                        Button(
                            onClick = actions.onStartDownload,
                            modifier = Modifier.testTag("update_retry_button")
                        ) {
                            Text(stringResource(R.string.update_action_retry))
                        }
                    }
                }
                UpdateDownloadPhase.IDLE -> {
                    if (release.apkDownloadUrl.isBlank() && updateState.readyApkPath != null) {
                        Button(
                            onClick = actions.onInstallReadyApk,
                            modifier = Modifier.testTag("update_install_now_button")
                        ) {
                            Text(stringResource(R.string.update_action_install))
                        }
                    } else {
                        Button(
                            onClick = actions.onStartDownload,
                            modifier = Modifier.testTag("update_confirm_button")
                        ) {
                            Text(stringResource(R.string.update_action_update))
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (phase != UpdateDownloadPhase.DOWNLOADING && phase != UpdateDownloadPhase.VERIFYING) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (release.apkDownloadUrl.isNotBlank()) {
                        TextButton(
                            onClick = actions.onIgnoreUpdate,
                            modifier = Modifier.testTag("update_ignore_button")
                        ) {
                            Text(stringResource(R.string.update_action_ignore))
                        }
                    }
                    TextButton(
                        onClick = actions.onDismissLater,
                        modifier = Modifier.testTag("update_later_button")
                    ) {
                        Text(stringResource(R.string.update_action_later))
                    }
                }
            }
        }
    )
}
