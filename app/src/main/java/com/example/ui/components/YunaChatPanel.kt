package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ScreenShare
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import com.example.R
import com.example.game.YunaGameType
import com.example.model.AiResponseState
import com.example.model.AttachmentKind
import com.example.model.CameraLensFacing
import com.example.model.ChatMessage
import com.example.model.ConnectorToolCardData
import com.example.model.MemoryKind
import com.example.model.MemorySuggestion
import com.example.model.MessageSender
import com.example.model.PendingAttachmentUi
import com.example.model.WatchConnectionStatus
import com.example.model.WatchWithMeState
import com.example.model.YunaMode
import com.example.model.YunaUiState
import com.example.service.AssistContextSnapshot
import com.example.ui.theme.LocalYunaColors

@Composable
fun YunaChatPanel(
    state: YunaUiState,
    showCollapseHandle: Boolean,
    onToggleExpand: () -> Unit,
    onDragPanelDeltaPx: (Float) -> Unit,
    onSelectMode: (YunaMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onUserTyping: () -> Unit,
    onScreenShareClick: () -> Unit,
    onStopScreenShare: () -> Unit,
    onAskAboutScreen: () -> Unit,
    onStartWatchWithMe: () -> Unit = {},
    onPauseResumeWatch: () -> Unit = {},
    onToggleWatchMute: () -> Unit = {},
    onReconnectWatch: () -> Unit = {},
    onStopWatch: () -> Unit = {},
    onTogglePlusMenu: () -> Unit = {},
    onStartFrontCamera: () -> Unit = {},
    onStartBackCamera: () -> Unit = {},
    onFlipLiveCamera: () -> Unit = {},
    onAskAboutCamera: () -> Unit = {},
    onStopLiveCamera: () -> Unit = {},
    onToggleContinuousAwareness: (Boolean) -> Unit = {},
    onToggleProactiveVoiceCommentary: (Boolean) -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onPickAnyFile: () -> Unit = {},
    onOpenKnowledge: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenStreamingStudio: () -> Unit = {},
    onOpenMusicStudio: () -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onSaveAttachmentToKnowledge: () -> Unit = {},
    onSaveMemorySuggestion: (String) -> Unit,
    onDismissMemorySuggestion: (String) -> Unit,
    onLaunchGame: (YunaGameType) -> Unit,
    onAnswerTrivia: (Int) -> Unit,
    onNextTrivia: () -> Unit,
    onRestartGame: (YunaGameType) -> Unit,
    onSubmitWordChain: (String) -> Unit,
    onHintWordChain: () -> Unit,
    onAskTwentyQuestions: (String) -> Unit,
    onCloseGame: () -> Unit,
    onMicClick: () -> Unit = onOpenTools,
    onRetryConnectorTool: (ConnectorToolCardData) -> Unit = {},
    onAskAssistContext: (String) -> Unit = {},
    onDismissAssistContext: () -> Unit = {},
    onOpenMultiAgentSheet: () -> Unit = {},
    onCancelSwarm: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val itemCount = state.messages.size +
        (if (state.aiState is AiResponseState.Streaming || state.aiState is AiResponseState.Thinking) 1 else 0) +
        (if (state.activeGame != null) 1 else 0)
    val lastMessageId = state.messages.lastOrNull()?.id

    LaunchedEffect(
        itemCount,
        lastMessageId,
        (state.aiState as? AiResponseState.Streaming)?.partialText?.length,
        state.activeGame?.hashCode()
    ) {
        if (itemCount > 0) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }

    val shape = if (showCollapseHandle) {
        RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    } else {
        RoundedCornerShape(28.dp)
    }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .then(if (showCollapseHandle) Modifier.imePadding() else Modifier)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Draggable handle for phone layout (drag up/down or tap to collapse/expand)
            if (showCollapseHandle) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                onDragPanelDeltaPx(dragAmount)
                            }
                        }
                        .clickable(onClick = onToggleExpand)
                        .testTag("chat_collapse_toggle")
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (state.chatExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.cd_expand_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // Stage 5: Active "Watch with me" Indicator Bar
            AnimatedVisibility(visible = state.watchWithMe.isActive) {
                WatchWithMeBanner(
                    watch = state.watchWithMe,
                    onPauseResume = onPauseResumeWatch,
                    onToggleMute = onToggleWatchMute,
                    onReconnect = onReconnectWatch,
                    onStop = onStopWatch,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Active Screen Share Indicator Bar (hidden when Watch banner is showing)
            AnimatedVisibility(visible = state.isSharingScreen && !state.watchWithMe.isActive) {
                ScreenSharingBanner(
                    hasFrame = state.hasScreenFrame,
                    onAskTips = onAskAboutScreen,
                    onStop = onStopScreenShare,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Active Live Camera Indicator Bar (front or back cam)
            AnimatedVisibility(visible = state.liveCamera.isActive) {
                LiveCameraBanner(
                    lensFacing = state.liveCamera.lensFacing,
                    hasFrame = state.liveCamera.hasFrame,
                    continuousAwareness = state.liveCamera.continuousAwarenessEnabled,
                    proactiveVoice = state.liveCamera.proactiveVoiceCommentaryEnabled,
                    latestCommentary = state.liveCamera.latestCommentaryText,
                    onFlipCamera = onFlipLiveCamera,
                    onAskView = onAskAboutCamera,
                    onToggleContinuousAwareness = onToggleContinuousAwareness,
                    onToggleProactiveVoice = onToggleProactiveVoiceCommentary,
                    onStop = onStopLiveCamera,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Auto-learned memory review chip bar
            AnimatedVisibility(visible = state.pendingMemories.isNotEmpty()) {
                val first = state.pendingMemories.firstOrNull()
                if (first != null) {
                    MemoryReviewBanner(
                        suggestion = first,
                        remainingCount = state.pendingMemories.size - 1,
                        onSave = { onSaveMemorySuggestion(first.id) },
                        onDismiss = { onDismissMemorySuggestion(first.id) },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            // Digital Assistant captured screen context bar
            AnimatedVisibility(visible = state.assistContext?.hasUsableContext == true) {
                state.assistContext?.let { snap ->
                    AssistContextBanner(
                        snapshot = snap,
                        onAskAboutScreen = {
                            onAskAssistContext("Look at this screen context and help me understand or act on it.")
                        },
                        onSummarize = {
                            onAskAssistContext("Summarize the key points from this screen briefly.")
                        },
                        onDismiss = onDismissAssistContext,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            // Multi-Agent Swarm background progress banner (Yuna stays free for normal chat)
            AnimatedVisibility(visible = state.activeSwarm != null) {
                state.activeSwarm?.let { swarm ->
                    SwarmBackgroundProgressBanner(
                        swarm = swarm,
                        onInspect = onOpenMultiAgentSheet,
                        onCancel = onCancelSwarm,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            // Mode selector pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp)
            ) {
                YunaMode.entries.forEach { mode ->
                    val selected = mode == state.selectedMode
                    val pillBg = when {
                        !selected -> MaterialTheme.colorScheme.surfaceVariant
                        mode == YunaMode.GAMING -> extras.mintPill
                        mode == YunaMode.STUDY -> extras.lavenderPill
                        mode == YunaMode.WORK -> MaterialTheme.colorScheme.primaryContainer
                        else -> extras.pinkPill
                    }
                    val pillIcon = when (mode) {
                        YunaMode.GAMING -> Icons.Rounded.SportsEsports
                        YunaMode.STUDY -> Icons.AutoMirrored.Rounded.MenuBook
                        YunaMode.WORK -> Icons.Rounded.Code
                        YunaMode.CHAT -> Icons.Rounded.Forum
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = pillBg,
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        } else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSelectMode(mode) }
                            .testTag("mode_chip_${mode.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = pillIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(mode.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (!state.watchWithMe.isActive) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = extras.mintPill.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onStartWatchWithMe)
                            .testTag("watch_with_me_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.watch_title),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.watch_banner_button),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (!showCollapseHandle || state.chatExpanded) {
                // Message Thread
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true)
                        .testTag("chat_message_list")
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChatBubble(
                                message = msg,
                                onRetryConnectorTool = onRetryConnectorTool,
                                onOpenSwarmStudio = onOpenMultiAgentSheet
                            )
                            if (msg.showsGameCards) {
                                YunaGameLauncherCards(
                                    gameStats = state.gameStats,
                                    onLaunchGame = onLaunchGame
                                )
                            }
                        }
                    }

                    state.activeGame?.let { game ->
                        item(key = "active_game_panel") {
                            YunaActiveGamePanel(
                                game = game,
                                gameStats = state.gameStats,
                                onAnswerTrivia = onAnswerTrivia,
                                onNextTrivia = onNextTrivia,
                                onRestartGame = onRestartGame,
                                onSubmitWordChain = onSubmitWordChain,
                                onHintWordChain = onHintWordChain,
                                onAskTwentyQuestions = onAskTwentyQuestions,
                                onCloseGame = onCloseGame
                            )
                        }
                    }

                    when (val ai = state.aiState) {
                        is AiResponseState.Thinking -> {
                            item(key = "ai_thinking") {
                                ThinkingBubble()
                            }
                        }
                        is AiResponseState.Streaming -> {
                            item(key = "ai_streaming") {
                                ChatBubble(
                                    message = ChatMessage(
                                        id = "streaming",
                                        sender = MessageSender.YUNA,
                                        text = ai.partialText
                                    )
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }

            // Expandable "+" Tray on the text bar (Live front/back cam, photo, all files, screen, tools)
            AnimatedVisibility(visible = state.showPlusMenu) {
                ChatPlusMenuTray(
                    liveCameraActive = state.liveCamera.isActive,
                    liveCameraLens = state.liveCamera.lensFacing,
                    isSharingScreen = state.isSharingScreen,
                    activeConnectorsCount = state.connectors.count { it.isEnabled },
                    onStartFrontCamera = onStartFrontCamera,
                    onStartBackCamera = onStartBackCamera,
                    onPickPhoto = onPickPhoto,
                    onPickAnyFile = onPickAnyFile,
                    onScreenShare = if (state.isSharingScreen) onStopScreenShare else onScreenShareClick,
                    onWatchWithMe = onStartWatchWithMe,
                    onOpenKnowledge = onOpenKnowledge,
                    onOpenTools = onOpenTools,
                    onOpenStreamingStudio = onOpenStreamingStudio,
                    onOpenMusicStudio = onOpenMusicStudio,
                    onDismiss = onTogglePlusMenu,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            // Pending file or photo attachment chip above the text bar
            AnimatedVisibility(visible = state.pendingAttachment != null) {
                state.pendingAttachment?.let { att ->
                    PendingAttachmentChip(
                        attachment = att,
                        onSaveToKnowledge = onSaveAttachmentToKnowledge,
                        onClear = onClearAttachment,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // Compact Input Pill matching sketch: [ + | input | mic | ↑ ]
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlusMenu,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (state.showPlusMenu || state.liveCamera.isActive || state.pendingAttachment != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                }
                            )
                            .testTag("chat_plus_button")
                    ) {
                        Icon(
                            imageVector = if (state.showPlusMenu) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = stringResource(
                                if (state.showPlusMenu) R.string.plus_menu_close_cd else R.string.plus_menu_open_cd
                            ),
                            tint = if (state.showPlusMenu) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    val displayPlaceholder = if (state.isListening) {
                        state.partialTranscript.ifBlank { stringResource(R.string.input_placeholder_listening) }
                    } else {
                        stringResource(R.string.input_placeholder)
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onUserTyping()
                        },
                        placeholder = {
                            Text(
                                text = displayPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (draft.isNotBlank() || state.pendingAttachment != null) {
                                onSendMessage(draft)
                                draft = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input")
                    )

                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (state.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.action_voice_chat),
                            tint = if (state.isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Up-arrow Send button
                    val canSend = (draft.isNotBlank() || state.pendingAttachment != null) &&
                        state.aiState !is AiResponseState.Thinking
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank() || state.pendingAttachment != null) {
                                onSendMessage(draft)
                                draft = ""
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            .testTag("send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.action_send),
                            tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePulseIndicator(
    color: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "live_pulse")
    val haloAlpha by pulse.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "live_halo"
    )
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "live_dot"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(16.dp)
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .alpha(haloAlpha)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(if (isActive) dotAlpha else 0.7f)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun LiveStatusPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun LiveStopPillButton(
    text: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val errorColor = MaterialTheme.colorScheme.error
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 2.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = errorColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, errorColor.copy(alpha = 0.22f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.StopCircle,
                    contentDescription = null,
                    tint = errorColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = errorColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LiveActionCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                }
            ),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tintOverride ?: if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun WatchWithMeBanner(
    watch: WatchWithMeState,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onReconnect: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        watch.isPaused -> MaterialTheme.colorScheme.outline
        watch.isOnlineMode -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val label = when {
        watch.status == WatchConnectionStatus.RECONNECTING -> stringResource(R.string.watch_status_reconnecting)
        watch.isPaused -> stringResource(R.string.watch_status_paused)
        watch.isMuted -> stringResource(R.string.watch_status_muted)
        watch.isOnlineMode -> stringResource(R.string.watch_status_online)
        else -> stringResource(R.string.watch_status_offline)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("watch_active_banner")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            ) {
                LivePulseIndicator(
                    color = accentColor,
                    isActive = !watch.isPaused
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        LiveStatusPill(
                            text = if (watch.isPaused) "PAUSED" else "LIVE",
                            accentColor = accentColor
                        )
                    }
                    Text(
                        text = stringResource(R.string.watch_notes_count, watch.sessionNotes.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                LiveStopPillButton(
                    text = stringResource(R.string.notif_action_stop),
                    onClick = onStop,
                    testTag = "watch_stop_button"
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                LiveActionCircleIcon(
                    icon = if (watch.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = stringResource(
                        if (watch.isPaused) R.string.watch_action_resume else R.string.watch_action_pause
                    ),
                    isActive = watch.isPaused,
                    onClick = onPauseResume,
                    testTag = "watch_pause_resume_button"
                )
                LiveActionCircleIcon(
                    icon = if (watch.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (watch.isMuted) R.string.watch_action_unmute else R.string.watch_action_mute
                    ),
                    isActive = watch.isMuted,
                    onClick = onToggleMute,
                    testTag = "watch_mute_button",
                    tintOverride = if (watch.isMuted) MaterialTheme.colorScheme.error else null
                )
                LiveActionCircleIcon(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.watch_action_reconnect),
                    isActive = false,
                    onClick = onReconnect,
                    testTag = "watch_reconnect_button"
                )
            }
        }
    }
}

@Composable
private fun ScreenSharingBanner(
    hasFrame: Boolean,
    onAskTips: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = MaterialTheme.colorScheme.error

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
        ) {
            LivePulseIndicator(color = accentColor, isActive = true)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.screen_sharing_active),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                LiveStatusPill(text = "LIVE", accentColor = accentColor)
            }
            if (hasFrame) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onAskTips)
                        .testTag("ask_screen_tips_button")
                        .padding(horizontal = 2.dp, vertical = 6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Tips",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            LiveStopPillButton(
                text = stringResource(R.string.notif_action_stop),
                onClick = onStop,
                testTag = "stop_screen_share_button"
            )
        }
    }
}

@Composable
private fun AssistContextBanner(
    snapshot: AssistContextSnapshot,
    onAskAboutScreen: () -> Unit,
    onSummarize: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("assist_context_banner")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.assist_context_ready_title)} • ${snapshot.displaySourceLabel()}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val previewText = snapshot.extractedText.ifBlank { snapshot.webUri }
                    if (previewText.isNotBlank()) {
                        Text(
                            text = previewText.replace('\n', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("assist_context_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.attachment_clear_cd),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onAskAboutScreen)
                        .testTag("assist_context_ask_button")
                ) {
                    Text(
                        text = stringResource(R.string.assist_context_ask),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onSummarize)
                        .testTag("assist_context_summarize_button")
                ) {
                    Text(
                        text = stringResource(R.string.assist_context_summarize),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onRetryConnectorTool: (ConnectorToolCardData) -> Unit = {},
    onOpenSwarmStudio: () -> Unit = {}
) {
    val isUser = message.sender == MessageSender.USER
    val extras = LocalYunaColors.current

    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!isUser) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(end = 8.dp, top = 2.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2A2545))
            ) {
                Image(
                    painter = painterResource(R.drawable.yuna_expr_idle),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 290.dp)
        ) {
            if (message.hasScreenAttachment || !message.attachmentLabel.isNullOrBlank()) {
                val badgeText = message.attachmentLabel ?: "Screen shared"
                val badgeIcon = when {
                    badgeText.contains("cam", ignoreCase = true) -> Icons.Rounded.PhotoCamera
                    badgeText.startsWith("Photo", ignoreCase = true) -> Icons.Rounded.Image
                    badgeText.startsWith("File", ignoreCase = true) -> Icons.Rounded.AttachFile
                    else -> Icons.AutoMirrored.Rounded.ScreenShare
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 3.dp, end = 6.dp)
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (isUser) 20.dp else 6.dp,
                    bottomEnd = if (isUser) 6.dp else 20.dp
                ),
                color = when {
                    message.isError -> MaterialTheme.colorScheme.errorContainer
                    isUser -> extras.bubbleUser
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                }
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        message.isError -> MaterialTheme.colorScheme.onErrorContainer
                        isUser -> Color.White
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            if (!isUser && message.connectorCard != null) {
                ConnectorToolResultCard(
                    messageId = message.id,
                    card = message.connectorCard,
                    onRetry = onRetryConnectorTool,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (!isUser && message.swarmCard != null) {
                SwarmResultChatCard(
                    messageId = message.id,
                    card = message.swarmCard,
                    onOpenSwarmStudio = onOpenSwarmStudio,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (!isUser && !message.isError && message.sourceFiles.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.knowledge_used_sources, message.sourceFiles.joinToString(", ")),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 6.dp, top = 2.dp)
                        .testTag("chat_message_sources_label")
                )
            }

            if (!isUser && !message.isError && !message.modelLabel.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.ai_chat_model_label, message.modelLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 6.dp, top = 2.dp)
                        .testTag("chat_message_model_label")
                )
            }
        }
    }
}

@Composable
private fun ThinkingBubble() {
    val extras = LocalYunaColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(extras.lavenderPill)
        ) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ) {
            Text(
                text = "Yuna is thinking…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun MemoryReviewBanner(
    suggestion: MemorySuggestion,
    remainingCount: Int,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    val summary = when (suggestion.kind) {
        MemoryKind.NAME -> stringResource(R.string.memory_review_name, suggestion.value)
        MemoryKind.PREFERENCE -> stringResource(R.string.memory_review_pref, suggestion.value)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = extras.lavenderPill.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("memory_review_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (remainingCount > 0) {
                        "${stringResource(R.string.memory_review_label)} (+$remainingCount)"
                    } else {
                        stringResource(R.string.memory_review_label)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("memory_review_skip_button")
            ) {
                Text(stringResource(R.string.memory_review_dismiss))
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onSave)
                    .testTag("memory_review_save_button")
            ) {
                Text(
                    text = stringResource(R.string.memory_review_save),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun LiveCameraBanner(
    lensFacing: CameraLensFacing,
    hasFrame: Boolean,
    continuousAwareness: Boolean,
    proactiveVoice: Boolean,
    latestCommentary: String,
    onFlipCamera: () -> Unit,
    onAskView: () -> Unit,
    onToggleContinuousAwareness: (Boolean) -> Unit,
    onToggleProactiveVoice: (Boolean) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = MaterialTheme.colorScheme.error
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_camera_banner")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
            ) {
                LivePulseIndicator(color = accentColor, isActive = true)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(
                            if (lensFacing == CameraLensFacing.FRONT) R.string.live_cam_front_label else R.string.live_cam_back_label
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    LiveStatusPill(text = "LIVE", accentColor = accentColor)
                }
                LiveStopPillButton(
                    text = stringResource(R.string.notif_action_stop),
                    onClick = onStop,
                    testTag = "live_camera_stop_button"
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
            ) {
                LiveActionCircleIcon(
                    icon = Icons.Rounded.Visibility,
                    contentDescription = "Toggle Continuous Awareness",
                    isActive = continuousAwareness,
                    onClick = { onToggleContinuousAwareness(!continuousAwareness) },
                    testTag = "live_camera_awareness_toggle"
                )

                if (continuousAwareness) {
                    LiveActionCircleIcon(
                        icon = if (proactiveVoice) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Toggle Voice Commentary",
                        isActive = proactiveVoice,
                        onClick = { onToggleProactiveVoice(!proactiveVoice) },
                        testTag = "live_camera_voice_toggle"
                    )
                }

                LiveActionCircleIcon(
                    icon = Icons.Rounded.Cameraswitch,
                    contentDescription = stringResource(R.string.live_cam_flip),
                    isActive = false,
                    onClick = onFlipCamera,
                    testTag = "live_camera_flip_button"
                )

                Spacer(Modifier.weight(1f))

                if (hasFrame) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onAskView)
                            .testTag("live_camera_ask_button")
                            .padding(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Look",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (continuousAwareness && latestCommentary.isNotBlank()) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = latestCommentary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatPlusMenuTray(
    liveCameraActive: Boolean,
    liveCameraLens: CameraLensFacing,
    isSharingScreen: Boolean,
    activeConnectorsCount: Int,
    onStartFrontCamera: () -> Unit,
    onStartBackCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickAnyFile: () -> Unit,
    onScreenShare: () -> Unit,
    onWatchWithMe: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenStreamingStudio: () -> Unit,
    onOpenMusicStudio: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_plus_menu")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.plus_menu_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("plus_menu_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.plus_menu_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Prominent Connectors entry directly visible without scrolling
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (activeConnectorsCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (activeConnectorsCount > 0) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenTools)
                    .testTag("plus_connectors")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.plus_action_connectors),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeConnectorsCount > 0) {
                                "$activeConnectorsCount active · Tap to manage"
                            } else {
                                stringResource(R.string.plus_action_connectors_sub)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeConnectorsCount > 0) {
                        LiveStatusPill(
                            text = "$activeConnectorsCount",
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                PlusActionTile(
                    icon = Icons.Rounded.Image,
                    title = stringResource(R.string.plus_action_photo),
                    subtitle = "Library & images",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = onPickPhoto,
                    tag = "plus_pick_photo"
                )
                PlusActionTile(
                    icon = Icons.Rounded.PhotoCamera,
                    title = stringResource(R.string.plus_action_front_cam),
                    subtitle = "Camera & sketch",
                    containerColor = if (liveCameraActive) {
                        extras.pinkPill
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    onClick = onStartFrontCamera,
                    tag = "plus_front_camera"
                )
                PlusActionTile(
                    icon = Icons.Rounded.AttachFile,
                    title = stringResource(R.string.plus_action_all_files),
                    subtitle = "Files & documents",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = onPickAnyFile,
                    tag = "plus_pick_file"
                )
                PlusActionTile(
                    icon = Icons.Rounded.Videocam,
                    title = "Audio & video",
                    subtitle = "Media files",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = onPickAnyFile,
                    tag = "plus_pick_media"
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                PlusActionTile(
                    icon = Icons.Rounded.LiveTv,
                    title = stringResource(R.string.plus_action_streaming),
                    subtitle = "Video studio",
                    containerColor = extras.pinkPill.copy(alpha = 0.75f),
                    onClick = onOpenStreamingStudio,
                    tag = "plus_streaming"
                )
                PlusActionTile(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.plus_action_music),
                    subtitle = "Music studio",
                    containerColor = extras.mintPill.copy(alpha = 0.75f),
                    onClick = onOpenMusicStudio,
                    tag = "plus_music"
                )
                PlusActionTile(
                    icon = Icons.Rounded.Visibility,
                    title = stringResource(R.string.plus_action_watch_with_me),
                    subtitle = stringResource(R.string.plus_action_watch_with_me_sub),
                    containerColor = extras.mintPill.copy(alpha = 0.72f),
                    onClick = onWatchWithMe,
                    tag = "plus_watch_with_me"
                )
                PlusActionTile(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = stringResource(R.string.plus_action_knowledge),
                    subtitle = stringResource(R.string.plus_action_knowledge_sub),
                    containerColor = extras.lavenderPill.copy(alpha = 0.72f),
                    onClick = onOpenKnowledge,
                    tag = "plus_knowledge"
                )
                PlusActionTile(
                    icon = Icons.Rounded.Build,
                    title = stringResource(R.string.plus_action_tools),
                    subtitle = stringResource(R.string.plus_action_tools_sub),
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = onOpenTools,
                    tag = "plus_tools"
                )
            }
        }
    }
}

@Composable
private fun PlusActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(108.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: PendingAttachmentUi,
    onSaveToKnowledge: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    val icon = when (attachment.kind) {
        AttachmentKind.IMAGE -> Icons.Rounded.Image
        AttachmentKind.MEDIA -> Icons.Rounded.Videocam
        else -> Icons.Rounded.AttachFile
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extras.lavenderPill.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_attachment_chip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = attachment.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (attachment.canSaveToKnowledge) {
                TextButton(
                    onClick = onSaveToKnowledge,
                    modifier = Modifier.testTag("save_attachment_knowledge_button")
                ) {
                    Text(
                        text = stringResource(R.string.attachment_save_knowledge),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            IconButton(
                onClick = onClear,
                modifier = Modifier.testTag("clear_attachment_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.attachment_clear_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

