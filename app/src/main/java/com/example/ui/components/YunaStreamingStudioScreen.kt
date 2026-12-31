package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BroadcastOnPersonal
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.CameraRear
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Games
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.AvatarMaskState
import com.example.model.DestinationLiveStatus
import com.example.model.StreamCaptureSource
import com.example.model.StreamConnectionPhase
import com.example.model.StreamOrientationMode
import com.example.model.StreamSocialPlatform
import com.example.model.StreamingState
import java.util.Locale

private fun formatDurationMmSs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YunaStreamingStudioSheet(
    state: StreamingState,
    onSelectPlatform: (StreamSocialPlatform) -> Unit = {},
    onToggleDestination: (StreamSocialPlatform, Boolean) -> Unit = { _, _ -> },
    onSaveDestinationConfig: (StreamSocialPlatform, String, String) -> Unit = { _, _, _ -> },
    onTestDestination: (StreamSocialPlatform, String, String) -> Unit = { _, _, _ -> },
    onSelectCaptureSource: (StreamCaptureSource) -> Unit = {},
    onSelectOrientation: (StreamOrientationMode) -> Unit = {},
    onOpenSocialLiveApp: (StreamSocialPlatform) -> Unit = {},
    onOpenSocialDashboard: (StreamSocialPlatform) -> Unit = {},
    onConnectTwitchChat: (String) -> Unit = {},
    onDisconnectTwitchChat: () -> Unit = {},
    onStartStream: (rtmpUrl: String, streamKey: String, resolution: String, bitrate: Int, mic: Boolean, gameAudio: Boolean) -> Unit,
    onStopStream: () -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit = {},
    onToggleCoachTips: (Boolean) -> Unit = {},
    onRequestNextCoachTip: () -> Unit = {},
    onDismissAlert: () -> Unit = {},
    onTriggerTestAlert: () -> Unit = {},
    onDismiss: () -> Unit,
    avatarMask: AvatarMaskState = AvatarMaskState(),
    onToggleAvatarMask: (Boolean) -> Unit = {},
    onSelectAvatarPersona: (AvatarMaskPersona) -> Unit = {},
    onSelectAvatarBackdrop: (AvatarMaskBackdrop) -> Unit = {},
    onSelectAvatarExpression: (AvatarMaskExpression) -> Unit = {},
    onToggleAvatarFaceTracking: (Boolean) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedPlatform = state.selectedPlatform
    val activeDest = state.destinations[selectedPlatform]

    var rtmpUrl by remember(selectedPlatform) {
        mutableStateOf(activeDest?.rtmpUrl?.ifBlank { selectedPlatform.defaultRtmpUrl } ?: state.rtmpUrl)
    }
    var streamKey by remember(selectedPlatform) { mutableStateOf("") }
    var resolution by remember { mutableStateOf(state.resolution) }
    var bitrate by remember { mutableStateOf(state.bitrateKbps.toString()) }
    var includeMic by remember { mutableStateOf(state.includeMic) }
    var includeGameAudio by remember { mutableStateOf(state.includeGameAudio) }
    var twitchChannelInput by remember(state.twitchChatChannel) {
        mutableStateOf(state.twitchChatChannel)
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
                .testTag("streaming_studio_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.LiveTv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Multi-Social Live Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hardware H.264/AAC RTMP & RTMPS encoder for all social apps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Broadcast Telemetry Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    state.errorMessage != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    state.isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        state.errorMessage != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        state.isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val statusBadge = when {
                            state.isActive && state.connectionPhase == StreamConnectionPhase.LIVE ->
                                "LIVE · ${formatDurationMmSs(state.streamDurationMs)}"
                            state.isActive ->
                                "${state.connectionPhase.label.uppercase(Locale.US)}…"
                            else -> state.connectionPhase.label
                        }
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        val activeDestCount = state.simulcastActiveCount.coerceAtLeast(
                            state.destinations.values.count { it.enabled }
                        )
                        Text(
                            text = "$activeDestCount platform${if (activeDestCount == 1) "" else "s"} • ${state.resolution}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = if (state.isActive) {
                            "${state.actualBitrateKbps} kbps • ${state.gameFps} FPS • Sent ${formatBytesCompact(state.bytesSent)}" +
                                if (state.droppedFrames > 0) " • ${state.droppedFrames} dropped" else ""
                        } else {
                            state.streamHealth
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // All-Socials Platform Strip
            Text(
                text = "Social Platforms (tap to configure or multi-stream)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                StreamSocialPlatform.entries.forEach { platform ->
                    val dest = state.destinations[platform]
                    val isSelected = platform == selectedPlatform
                    val isEnabled = dest?.enabled == true
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectPlatform(platform) },
                        label = {
                            Text(
                                text = if (isEnabled) "${platform.shortName} • ON" else platform.shortName,
                                maxLines = 1
                            )
                        },
                        leadingIcon = if (dest?.status == DestinationLiveStatus.LIVE) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier.testTag("stream_platform_${platform.id}")
                    )
                }
            }

            // Selected Platform Card (Simulcast toggle, RTMP/Key, Test, Native App Launch)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedPlatform.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = selectedPlatform.setupHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = activeDest?.enabled ?: true,
                            onCheckedChange = { enabled ->
                                onToggleDestination(selectedPlatform, enabled)
                            },
                            modifier = Modifier.testTag("toggle_simulcast_dest")
                        )
                    }

                    OutlinedTextField(
                        value = rtmpUrl,
                        onValueChange = { rtmpUrl = it },
                        label = { Text("${selectedPlatform.shortName} RTMP / RTMPS URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rtmp_url_input")
                    )

                    val keySavedForPlatform = activeDest?.hasSavedKey == true || state.hasKeySaved
                    OutlinedTextField(
                        value = streamKey,
                        onValueChange = { streamKey = it },
                        label = {
                            Text(
                                if (keySavedForPlatform) {
                                    "${selectedPlatform.shortName} Stream Key (Saved in Keystore)"
                                } else {
                                    "${selectedPlatform.shortName} Stream Key (Encrypted in Keystore)"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                if (keySavedForPlatform) {
                                    "Saved securely — paste a new key only to replace"
                                } else {
                                    "Paste stream key from ${selectedPlatform.shortName}"
                                }
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stream_key_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                onSaveDestinationConfig(selectedPlatform, rtmpUrl.trim(), streamKey.trim())
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_save_stream_config")
                        ) {
                            Text("Save")
                        }
                        OutlinedButton(
                            onClick = {
                                onTestDestination(selectedPlatform, rtmpUrl.trim(), streamKey.trim())
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_test_rtmp")
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test RTMP")
                        }
                        OutlinedButton(
                            onClick = { onOpenSocialDashboard(selectedPlatform) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_social_dashboard")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Get Key")
                        }
                        if (selectedPlatform.appPackages.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onOpenSocialLiveApp(selectedPlatform) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_open_social_app")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open ${selectedPlatform.shortName} App")
                            }
                        }
                    }

                    // Active simulcast summary badges
                    val enabledDestinations = state.destinations.values.filter { it.enabled }
                    if (enabledDestinations.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            enabledDestinations.forEach { dest ->
                                val detailText = when (dest.status) {
                                    DestinationLiveStatus.LIVE -> "${dest.platform.shortName}: LIVE"
                                    DestinationLiveStatus.CONNECTING -> "${dest.platform.shortName}: Connecting"
                                    DestinationLiveStatus.ERROR -> "${dest.platform.shortName}: ${dest.statusDetail.ifBlank { "Error" }}"
                                    DestinationLiveStatus.IDLE ->
                                        if (dest.hasSavedKey) "${dest.platform.shortName}: Key ready"
                                        else "${dest.platform.shortName}: Needs key"
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when (dest.status) {
                                        DestinationLiveStatus.LIVE -> MaterialTheme.colorScheme.primaryContainer
                                        DestinationLiveStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                ) {
                                    Text(
                                        text = detailText,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Capture Source & Aspect Ratio
            Text("Video Source & Orientation", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StreamCaptureSource.entries.forEach { source ->
                    val icon = when (source) {
                        StreamCaptureSource.SCREEN -> Icons.Rounded.ScreenShare
                        StreamCaptureSource.CAMERA_FRONT -> Icons.Rounded.CameraFront
                        StreamCaptureSource.CAMERA_BACK -> Icons.Rounded.CameraRear
                        StreamCaptureSource.AVATAR_VTUBER -> Icons.Rounded.FaceRetouchingNatural
                    }
                    FilterChip(
                        selected = state.captureSource == source,
                        onClick = { onSelectCaptureSource(source) },
                        label = { Text(source.label) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("stream_source_${source.id}")
                    )
                }
            }

            if (state.captureSource == StreamCaptureSource.AVATAR_VTUBER) {
                AvatarIdentityMaskCard(
                    state = avatarMask,
                    title = "VTuber Stream Avatar",
                    subtitle = "Broadcast this voice-synced character instead of your face across Twitch, YouTube, Kick & socials.",
                    showCallButtons = false,
                    onToggleMask = onToggleAvatarMask,
                    onSelectPersona = onSelectAvatarPersona,
                    onSelectBackdrop = onSelectAvatarBackdrop,
                    onSelectExpression = onSelectAvatarExpression,
                    onToggleFaceTracking = onToggleAvatarFaceTracking
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StreamOrientationMode.entries.forEach { ori ->
                    val icon = when (ori) {
                        StreamOrientationMode.AUTO -> Icons.Rounded.PhoneAndroid
                        StreamOrientationMode.LANDSCAPE_16_9 -> Icons.Rounded.StayCurrentLandscape
                        StreamOrientationMode.PORTRAIT_9_16 -> Icons.Rounded.StayCurrentPortrait
                    }
                    FilterChip(
                        selected = state.orientationMode == ori,
                        onClick = { onSelectOrientation(ori) },
                        label = { Text(ori.label) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("stream_orientation_${ori.id}")
                    )
                }
            }

            // Resolution & Bitrate
            Text("Resolution & Quality", style = MaterialTheme.typography.labelSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("480p 30fps", "720p 30fps", "720p 60fps", "1080p 60fps").forEach { res ->
                    FilterChip(
                        selected = resolution == res,
                        onClick = { resolution = res },
                        label = { Text(res) },
                        modifier = Modifier.testTag("stream_res_${res.replace(" ", "_")}")
                    )
                }
            }

            OutlinedTextField(
                value = bitrate,
                onValueChange = { bitrate = it.filter { ch -> ch.isDigit() } },
                label = { Text("Video Bitrate (kbps)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Include Microphone Audio", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Switch(checked = includeMic, onCheckedChange = { includeMic = it })
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.captureSource.requiresCamera) {
                        "Screen Audio (inactive in Camera mode)"
                    } else {
                        "Include Internal Game & App Audio"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeGameAudio,
                    enabled = !state.captureSource.requiresCamera,
                    onCheckedChange = { includeGameAudio = it }
                )
            }

            // Floating Overlay & Gaming Coach Companion Row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Games, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Floating Stream Companion HUD",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.isOverlayEnabled,
                            onCheckedChange = onToggleFloatingOverlay,
                            modifier = Modifier.testTag("toggle_floating_overlay")
                        )
                    }
                    Text(
                        text = "Shows real bitrate, live uptime, mic toggle, and incoming chat over your game or social app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.enableGameCoachTips,
                            onClick = { onToggleCoachTips(!state.enableGameCoachTips) },
                            label = { Text("AI Game Coach") },
                            leadingIcon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("chip_game_coach")
                        )
                        OutlinedButton(
                            onClick = onTriggerTestAlert,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_test_alert")
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Alert", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (state.enableGameCoachTips) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Text(
                                    text = state.latestCoachTip,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onRequestNextCoachTip,
                                    modifier = Modifier.testTag("btn_next_coach_tip")
                                ) {
                                    Icon(Icons.Rounded.Lightbulb, contentDescription = "Next tip", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Real Twitch IRC Live Chat Feed
            Text("Live Twitch Chat Bridge", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = twitchChannelInput,
                    onValueChange = { twitchChannelInput = it },
                    label = { Text("Twitch Channel Name") },
                    placeholder = { Text("e.g. your_channel") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("twitch_chat_channel_input")
                )
                OutlinedButton(
                    onClick = {
                        if (state.isTwitchChatConnected) {
                            onDisconnectTwitchChat()
                        } else {
                            onConnectTwitchChat(twitchChannelInput)
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_connect_twitch_chat")
                ) {
                    Text(if (state.isTwitchChatConnected) "Disconnect" else "Connect")
                }
            }

            if (state.chatFeed.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        state.chatFeed.takeLast(12).forEach { msg ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${msg.sender}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (msg.isHighlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (state.isActive) {
                    Button(
                        onClick = onStopStream,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stop_stream_button")
                    ) {
                        Text("Stop Live Broadcast")
                    }
                } else {
                    val activeCount = state.destinations.values.count { it.enabled }.coerceAtLeast(1)
                    Button(
                        onClick = {
                            val br = bitrate.toIntOrNull() ?: 3500
                            onStartStream(rtmpUrl.trim(), streamKey.trim(), resolution, br, includeMic, includeGameAudio)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("start_stream_button")
                    ) {
                        Icon(Icons.Rounded.BroadcastOnPersonal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (activeCount > 1) "Go Live ($activeCount Socials)"
                            else "Go Live (${selectedPlatform.shortName})"
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(0.45f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        }
    }
}

/**
 * Compact floating overlay companion HUD displayed over games or social apps during live broadcast.
 */
@Composable
fun YunaGamingFloatingOverlay(
    state: StreamingState,
    onToggleMic: () -> Unit = {},
    onDismissAlert: () -> Unit = {},
    onOpenStudio: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(
            1.5.dp,
            if (state.isActive) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.primary
        ),
        tonalElevation = 8.dp,
        modifier = modifier
            .padding(12.dp)
            .testTag("gaming_floating_overlay")
    ) {
        Column(
            modifier = Modifier
                .width(280.dp)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (state.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(10.dp)
                ) {}
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.isActive) "LIVE" else "HUD",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(6.dp))
                val metricText = if (state.isActive) {
                    "${formatDurationMmSs(state.streamDurationMs)} • ${state.actualBitrateKbps} kbps"
                } else {
                    "${state.selectedPlatform.shortName} • Ready"
                }
                Text(
                    text = metricText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onToggleMic,
                    modifier = Modifier.testTag("hud_toggle_mic")
                ) {
                    Icon(
                        imageVector = if (state.includeMic) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = "Toggle Mic",
                        tint = if (state.includeMic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onOpenStudio,
                    modifier = Modifier.testTag("hud_open_studio")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Open Studio",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            state.activeAlert?.let { alert ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismissAlert() }
                        .testTag("stream_alert_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (state.enableGameCoachTips) {
                Text(
                    text = state.latestCoachTip,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            state.chatFeed.lastOrNull()?.let { lastMsg ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${lastMsg.sender}: ${lastMsg.text}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
