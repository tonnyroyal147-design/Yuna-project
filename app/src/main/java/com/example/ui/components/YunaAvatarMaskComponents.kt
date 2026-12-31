package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.animation.YunaAnimFrameLoader
import com.example.avatar.AvatarMaskRenderer
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.AvatarMaskState
import kotlin.math.roundToInt

/**
 * Live 60fps Canvas preview of the selected VTuber character avatar reacting to voice amplitude,
 * head pose tracking, and expression triggers.
 */
@Composable
fun YunaAvatarMaskPreviewCanvas(
    state: AvatarMaskState,
    showOverlayBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val frameLoader = remember(context) {
        runCatching { YunaAnimFrameLoader(context.assets) }.getOrNull()
    }
    DisposableEffect(frameLoader) {
        onDispose { frameLoader?.release() }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    val isRobolectric = remember {
        runCatching { Class.forName("org.robolectric.Robolectric") }.isSuccess
    }
    if (!isRobolectric) {
        LaunchedEffect(Unit) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { nanos ->
                    if (lastNanos != 0L) {
                        val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec += dt
                    }
                    lastNanos = nanos
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        AvatarMaskRenderer.drawScene(
            canvas = drawContext.canvas.nativeCanvas,
            width = w,
            height = h,
            state = state,
            timeSec = timeSec,
            yunaFrameLoader = frameLoader,
            showOverlayBadge = showOverlayBadge
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarIdentityMaskCard(
    state: AvatarMaskState,
    title: String = "Avatar Identity Mask (Hide Face)",
    subtitle: String = "Look like a reactive VTuber character during live calls & streams without showing your real camera.",
    showCallButtons: Boolean = true,
    onToggleMask: (Boolean) -> Unit,
    onSelectPersona: (AvatarMaskPersona) -> Unit,
    onSelectBackdrop: (AvatarMaskBackdrop) -> Unit,
    onSelectExpression: (AvatarMaskExpression) -> Unit,
    onToggleFaceTracking: (Boolean) -> Unit,
    onOpenCallAvatarStage: () -> Unit = {},
    onPinFloatingAvatar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (state.isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("avatar_identity_mask_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.FaceRetouchingNatural,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.isActive,
                    onCheckedChange = onToggleMask,
                    modifier = Modifier.testTag("avatar_mask_toggle")
                )
            }

            // Live Animated Preview
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .testTag("avatar_mask_preview")
            ) {
                YunaAvatarMaskPreviewCanvas(
                    state = state,
                    showOverlayBadge = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Voice Lip-Sync Meter
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (state.isActive) "Voice lip-sync live" else "Voice lip-sync standby",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(
                    progress = { state.voiceLevel.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            // Character Personas
            Text(
                text = "Character Persona",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                AvatarMaskPersona.entries.forEach { persona ->
                    FilterChip(
                        selected = state.persona == persona,
                        onClick = { onSelectPersona(persona) },
                        label = { Text(persona.shortLabel) },
                        modifier = Modifier.testTag("avatar_persona_${persona.id}")
                    )
                }
            }

            // Backdrop Selector
            Text(
                text = "Background Scene",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                AvatarMaskBackdrop.entries.forEach { bg ->
                    FilterChip(
                        selected = state.backdrop == bg,
                        onClick = { onSelectBackdrop(bg) },
                        label = { Text(bg.label) },
                        modifier = Modifier.testTag("avatar_backdrop_${bg.id}")
                    )
                }
            }

            // Quick Expression Triggers
            Text(
                text = "Live Expressions",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AvatarMaskExpression.entries.forEach { expr ->
                    FilterChip(
                        selected = state.expression == expr,
                        onClick = { onSelectExpression(expr) },
                        label = { Text(expr.label) },
                        modifier = Modifier.testTag("avatar_expr_${expr.id}")
                    )
                }
            }

            // Private On-Device Head Tracking Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Private Camera Head Tracking",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Follows your head tilt in RAM only — real face is never broadcast or saved.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.faceTrackingEnabled,
                    onCheckedChange = onToggleFaceTracking,
                    modifier = Modifier.testTag("avatar_face_track_switch")
                )
            }

            if (showCallButtons) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onOpenCallAvatarStage,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_open_avatar_stage")
                    ) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Live Call Stage")
                    }
                    OutlinedButton(
                        onClick = onPinFloatingAvatar,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_pin_floating_avatar")
                    ) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Float Avatar Over Call")
                    }
                }
            }
        }
    }
}

/**
 * Full-screen interactive Character Avatar Call Stage for screen-sharing into Discord/Zoom/Meet/WhatsApp
 * or mirrored live cam workflows, hiding your real face behind your selected character persona.
 */
@Composable
fun YunaLiveAvatarStageSheet(
    state: AvatarMaskState,
    onSelectPersona: (AvatarMaskPersona) -> Unit,
    onSelectBackdrop: (AvatarMaskBackdrop) -> Unit,
    onSelectExpression: (AvatarMaskExpression) -> Unit,
    onToggleMaskActive: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var hideControlsForShare by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("live_avatar_stage_screen")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            YunaAvatarMaskPreviewCanvas(
                state = state,
                showOverlayBadge = !hideControlsForShare,
                modifier = Modifier.fillMaxSize()
            )

            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter)
            ) {
                if (!hideControlsForShare) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${state.persona.displayName} • Call Stage",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { hideControlsForShare = !hideControlsForShare },
                            modifier = Modifier.testTag("stage_toggle_clean_view")
                        ) {
                            Icon(
                                imageVector = if (hideControlsForShare) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (hideControlsForShare) "Show controls" else "Clean view for screen share"
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("stage_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Avatar Stage"
                            )
                        }
                    }
                }
            }

            if (!hideControlsForShare) {
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Screen-share this stage during WhatsApp, Discord, Meet or Zoom calls to hide your face.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.isActive,
                                onCheckedChange = onToggleMaskActive
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            AvatarMaskPersona.entries.forEach { persona ->
                                FilterChip(
                                    selected = state.persona == persona,
                                    onClick = { onSelectPersona(persona) },
                                    label = { Text(persona.shortLabel) }
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            AvatarMaskExpression.entries.forEach { expr ->
                                FilterChip(
                                    selected = state.expression == expr,
                                    onClick = { onSelectExpression(expr) },
                                    label = { Text(expr.label) }
                                )
                            }
                            AvatarMaskBackdrop.entries.forEach { bg ->
                                FilterChip(
                                    selected = state.backdrop == bg,
                                    onClick = { onSelectBackdrop(bg) },
                                    label = { Text(bg.label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
