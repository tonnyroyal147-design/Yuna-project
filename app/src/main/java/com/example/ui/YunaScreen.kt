package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.YunaGameType
import com.example.model.AiBrainMode
import com.example.model.AiProvider
import com.example.model.AiResponseState
import com.example.model.YunaAccessory
import com.example.model.YunaAnimationSet
import com.example.model.YunaExpression
import com.example.model.YunaMode
import com.example.model.YunaMotion
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import com.example.model.YunaTouchZone
import com.example.model.YunaUiState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import com.example.model.MainTab
import com.example.model.DailyMood
import com.example.model.FocusPhase
import com.example.model.OutreachEmailDraft
import com.example.model.OutreachEmailDrafter
import com.example.model.OutreachLead
import com.example.knowledge.KnowledgeChunkHit
import com.example.model.PreparedToolDraft
import com.example.ui.components.GeminiFallbackDialog
import com.example.ui.components.OnlineSendConfirmDialog
import com.example.model.VoiceProfile
import com.example.model.YunaConnector
import com.example.model.YunaSkill
import com.example.model.MusicGenre
import com.example.ui.components.ConnectorApprovalDialog
import com.example.ui.components.SkillApprovalDialog
import com.example.ui.components.YunaGamingFloatingOverlay
import com.example.ui.components.YunaStreamingStudioSheet
import com.example.ui.components.YunaMusicStudioSheet
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.components.HandsModeActions
import com.example.ui.components.YunaHandsModeSheet
import com.example.ui.components.YunaIdeaLabScreen
import com.example.ui.components.YunaKnowledgeScreen
import com.example.ui.components.YunaCallFrames
import androidx.compose.ui.zIndex
import com.example.ui.components.YunaMemoryScreen
import com.example.ui.components.YunaSkillsScreen
import com.example.ui.components.YunaToolsSheet
import com.example.ui.components.YunaUpdateActions
import com.example.ui.components.YunaUpdateDialog
import com.example.ui.components.YunaCallAssistantScreen
import com.example.ui.components.YunaConnectorDiagnosticsScreen
import com.example.ui.components.YunaLiveAvatarStageSheet
import com.example.ui.components.VoiceHomeControls
import com.example.ui.components.YunaVoiceScreen
import com.example.ui.components.YunaAvatar
import com.example.ui.components.YunaChatPanel
import com.example.ui.components.YunaFocusStatusPill
import com.example.ui.components.YunaFocusTimerCard
import com.example.ui.components.YunaMeTab
import com.example.ui.components.YunaMessagesTab
import com.example.ui.components.YunaMoodCheckInSheet
import com.example.ui.components.YunaMorningBriefingSheet
import com.example.ui.components.YunaMultiAgentAndAegisSheet
import com.example.ui.components.YunaMotionTestPanel
import com.example.ui.components.YunaOutfitPickerSheet
import com.example.ui.components.YunaOutreachSheet
import com.example.ui.components.YunaPastelBackdrop
import com.example.ui.components.YunaQuickDock
import com.example.ui.components.YunaReminderSheet
import com.example.ui.components.YunaRoomBackdrop
import com.example.ui.components.YunaSettingsSheet
import com.example.ui.components.YunaStage
import com.example.ui.theme.LocalYunaColors

@Composable
fun YunaScreen(
    state: YunaUiState,
    actions: YunaScreenActions = YunaScreenActions()
) {
    val avatar = actions.avatar
    val chat = actions.chat
    val settings = actions.settings
    val ai = actions.ai
    val library = actions.library
    val studio = actions.studio
    val tools = actions.tools

    val snackbarHostState = remember { SnackbarHostState() }
    val propPulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val isFocusBuddyActive = state.focusTimer.isRunning && state.focusTimer.phase == FocusPhase.FOCUS
    val triggerRoomProp = {
        scope.launch {
            propPulse.snapTo(1f)
            propPulse.animateTo(0f, tween(750))
        }
        avatar.onStagePropTapped()
    }

    LaunchedEffect(state.snackMessage, state.snackActionLabel) {
        state.snackMessage?.let { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = state.snackActionLabel,
                duration = if (state.snackActionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                settings.onSnackAction()
            } else {
                settings.onSnackShown()
            }
        }
    }

    BackHandler(enabled = state.selectedMainTab != MainTab.YUNA) {
        settings.onSelectMainTab(MainTab.YUNA)
    }

    val messagesBadgeCount = remember(state.inboxDrafts, state.reminders, state.outreachLeads) {
        state.inboxDrafts.count { !it.isSentOpened } +
            state.reminders.count { it.enabled && !it.fired } +
            OutreachEmailDrafter.dueOrOverdueCount(state.outreachLeads, System.currentTimeMillis())
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWide) {
                    YunaBottomNavBar(
                        selectedTab = state.selectedMainTab,
                        messagesBadgeCount = messagesBadgeCount,
                        onSelectTab = settings.onSelectMainTab
                    )
                }
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Cozy animated room backdrop matched to active mode and time of day
                YunaRoomBackdrop(
                    selectedRoom = state.selectedRoom,
                    selectedMode = state.selectedMode,
                    focusActive = state.focusTimer.isRunning,
                    propPulse = propPulse.value
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .statusBarsPadding()
                ) {
                    val totalPhoneHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
                    val panelFraction = state.chatPanelFraction.coerceIn(0.16f, 0.58f)
                    val showWeightedPanel = state.chatExpanded && panelFraction > 0.17f

                    if (isWide) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            YunaNavRail(
                                selectedTab = state.selectedMainTab,
                                messagesBadgeCount = messagesBadgeCount,
                                onSelectTab = settings.onSelectMainTab
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                when (state.selectedMainTab) {
                                    MainTab.MESSAGES -> {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            YunaMessagesTab(
                                                state = state,
                                                onOpenCallAssistant = ai.callAndCloneActions.onOpenCallAssistant,
                                                onOpenReminders = settings.onOpenReminders,
                                                onOpenMorningBriefing = studio.onOpenMorningBriefing,
                                                onOpenOutreach = studio.onOpenOutreach,
                                                onOpenOutreachDraft = studio.onOpenEmailDraft,
                                                onPlayCallMemo = ai.callAndCloneActions.onPlayCallMemo,
                                                onDialNumber = tools.onPrepareCallTool,
                                                onSaveInboxDraft = library.onSaveInboxDraft,
                                                onSendInboxDraft = library.onSendInboxDraft,
                                                onDeleteInboxDraft = library.onDeleteInboxDraft,
                                                onToggleReminder = settings.onToggleReminder
                                            )
                                        }
                                    }
                                    MainTab.ME -> {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            YunaMeTab(
                                                state = state,
                                                onOpenDigitalAssistantSettings = settings.onOpenDigitalAssistantSettings,
                                                onAddLifeGoal = library.onAddLifeGoal,
                                                onUpdateLifeGoalProgress = library.onUpdateLifeGoalProgress,
                                                onToggleLifeGoalActive = library.onToggleLifeGoalActive,
                                                onDeleteLifeGoal = library.onDeleteLifeGoal,
                                                onOpenAiModels = ai.onOpenAiModels,
                                                onOpenVoice = ai.onOpenVoice,
                                                onOpenMemory = library.onOpenMemory,
                                                onOpenConnectorDiagnostics = tools.onOpenConnectorDiagnostics,
                                                onOpenCallAssistant = ai.callAndCloneActions.onOpenCallAssistant,
                                                onOpenKnowledge = library.onOpenKnowledge,
                                                onOpenSkills = library.onOpenSkills,
                                                onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
                                                onSelectOutfit = avatar.onSelectOutfit,
                                                onSelectRoom = avatar.onSelectRoom,
                                                onVoiceCutenessChange = settings.onVoiceCutenessChange,
                                                onPreviewVoice = settings.onPreviewVoice,
                                                onPickSyncFolder = settings.onPickSyncFolder,
                                                onSyncNow = settings.onSyncNow,
                                                onRestoreFromFolder = settings.onRestoreFromFolder,
                                                onDisconnectSyncFolder = settings.onDisconnectSyncFolder,
                                                onSaveMemory = settings.onSaveMemory,
                                                onToggleDarkMode = settings.onToggleDarkMode,
                                                onToggleAutoWalk = avatar.onToggleAutoWalk,
                                                onToggleDanceToMusic = avatar.onToggleDanceToMusic,
                                                onToggleChibiMode = avatar.onToggleChibiMode,
                                                onToggleNightGlow = avatar.onToggleNightGlow,
                                                onTogglePillow = avatar.onTogglePillow,
                                                onToggleChattyMode = chat.onToggleChattyMode,
                                                onSelectAccessory = avatar.onSelectAccessory,
                                                onToggleVoiceReplies = settings.onToggleVoiceReplies,
                                                onAddWidgetClick = settings.onAddWidgetClick,
                                                onOpenAppSettings = settings.onOpenAppSettings,
                                                onToggleFloatingOverlay = settings.onPopOutClick,
                                                onOverlaySizeChange = settings.onOverlaySizeChange,
                                                onOverlayOpacityChange = settings.onOverlayOpacityChange,
                                                onBubbleDurationChange = settings.onBubbleDurationChange,
                                                onBubbleOpacityChange = settings.onBubbleOpacityChange,
                                                onToggleBallPinnedShortcut = settings.onToggleBallPinnedShortcut,
                                                onCalmModeChange = settings.onCalmModeChange,
                                                onClimbObjectsChange = settings.onClimbObjectsChange,
                                                onOpenAccessibilitySettings = settings.onOpenAccessibilitySettings,
                                                onClearChat = chat.onClearChat,
                                                onForgetMe = settings.onForgetMe,
                                                onOpenHandsMode = settings.onOpenHandsMode,
                                                onToggleUse2dYuna = settings.onToggleUse2dYuna,
                                                updateActions = settings.updateActions
                                            )
                                        }
                                    }
                                    MainTab.YUNA -> {
                                        // Canonical side-by-side layout on tablets / foldables
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(0.48f)
                                                    .fillMaxHeight()
                                            ) {
                            YunaCallFrames(
                                cameraActive = state.liveCamera.isActive,
                                lensFacing = state.liveCamera.lensFacing,
                                onFlipCamera = chat.onFlipLiveCamera,
                                onAskCameraView = chat.onAskAboutCamera,
                                onStopCamera = chat.onStopLiveCamera
                            ) {
                                YunaStage(
                                    expression = state.expression,
                                    outfit = state.selectedOutfit,
                                    speechBubble = state.speechBubble,
                                    autoWalkEnabled = state.autoWalkEnabled && !isFocusBuddyActive,
                                    isSleeping = state.isSleeping,
                                    isTalking = state.isSpeaking,
                                    isListening = state.isListening,
                                    isSharingScreen = state.isSharingScreen,
                                    reactionBurstId = state.reactionBurstId,
                                    vrmState = state.vrmState,
                                    onCommandDispatched = avatar.onCommandDispatched,
                                    onVrmStatusJson = avatar.onVrmStatusJson,
                                    onTap = avatar.onTapYuna,
                                    onHeadPat = avatar.onHeadPat,
                                    onBodyTap = avatar.onBodyTap,
                                    onTouchZone = avatar.onTouchZone,
                                    onDragChanged = avatar.onDragChanged,
                                    isMusicDancing = state.danceToMusicEnabled && state.isMusicPlaying && !state.isSleeping,
                                    avatarScaleMultiplier = when (state.avatarScalePreset) {
                                        0 -> 0.84f
                                        2 -> 1.14f
                                        else -> 1f
                                    },
                                    isHidden = state.isYunaHidden,
                                    onRestoreHidden = { avatar.onSetYunaHidden(false) },
                                    onRadialTalk = chat.onMicClick,
                                    onRadialSleep = avatar.onToggleSleep,
                                    onRadialSize = avatar.onCycleAvatarSize,
                                    onRadialOutfit = avatar.onOpenOutfitPicker,
                                    onRadialHide = { avatar.onSetYunaHidden(true) },
                                    chibiModeEnabled = state.chibiModeEnabled,
                                    nightGlowEnabled = state.nightGlowEnabled,
                                    pillowEnabled = state.pillowEnabled,
                                    selectedAccessory = state.selectedAccessory,
                                    isIdleLeaning = state.isIdleLeaning,
                                    isFocusBuddyActive = isFocusBuddyActive,
                                    activeReaction = state.activeReaction,
                                    previewAnimationSet = state.previewAnimationSet,
                                    compactAvatar = false
                                )
                            }
                            YunaTopBar(
                                state = state,
                                onOpenSettings = settings.onOpenSettings,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                            YunaQuickDock(
                                isListening = state.isListening,
                                handsFreeMode = state.handsFreeMode,
                                isSleeping = state.isSleeping,
                                floatingOverlayActive = state.isFloatingOverlayActive,
                                showMotionPanel = state.showMotionPanel,
                                showFocusPanel = state.showFocusPanel,
                                timerActive = state.focusTimer.isRunning,
                                moodStreakDays = state.moodCheckIn.streakDays,
                                onVoiceClick = chat.onMicClick,
                                onToggleHandsFree = chat.onToggleHandsFree,
                                onOpenOutfitPicker = avatar.onOpenOutfitPicker,
                                onOpenMoodSheet = settings.onOpenMoodSheet,
                                onCycleRoom = avatar.onCycleRoom,
                                onToggleFocusPanel = settings.onToggleFocusPanel,
                                onOpenMorningBriefing = studio.onOpenMorningBriefing,
                                onOpenOutreach = studio.onOpenOutreach,
                                onOpenReminders = settings.onOpenReminders,
                                onOpenTools = tools.onOpenTools,
                                onOpenMemory = library.onOpenMemory,
                                onOpenKnowledge = library.onOpenKnowledge,
                                onOpenSkills = library.onOpenSkills,
                                onOpenIdeaLab = library.onOpenIdeaLab,
                                onToggleMotionPanel = avatar.onToggleMotionPanel,
                                onToggleSleep = avatar.onToggleSleep,
                                onPopOutClick = settings.onPopOutClick,
                                onOpenSettings = settings.onOpenSettings,
                                quickShortcutIds = state.quickDockTopIds,
                                onRecordToolUse = settings.onRecordDockToolUse,
                                modifier = Modifier
                                    .zIndex(2f)
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 6.dp)
                            )
                            YunaRoomPropButton(
                                selectedRoom = state.selectedRoom,
                                selectedMode = state.selectedMode,
                                onClick = triggerRoomProp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 10.dp, bottom = 14.dp)
                            )
                            if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 10.dp, top = 66.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                        YunaFocusStatusPill(
                                            timer = state.focusTimer,
                                            onClick = settings.onToggleFocusPanel
                                        )
                                    }
                                }
                            }
                        }
                        YunaChatPanel(
                            state = state,
                            showCollapseHandle = false,
                            onToggleExpand = chat.onToggleChatExpanded,
                            onDragPanelDeltaPx = {},
                            onUserTyping = chat.onUserTyping,
                            onSelectMode = chat.onSelectMode,
                            onSendMessage = chat.onSendMessage,
                            onScreenShareClick = chat.onScreenShareClick,
                            onStopScreenShare = chat.onStopScreenShare,
                            onAskAboutScreen = chat.onAskAboutScreen,
                            onStartWatchWithMe = chat.onStartWatchWithMe,
                            onPauseResumeWatch = chat.onPauseResumeWatch,
                            onToggleWatchMute = chat.onToggleWatchMute,
                            onReconnectWatch = chat.onReconnectWatch,
                            onStopWatch = chat.onStopWatch,
                            onTogglePlusMenu = chat.onTogglePlusMenu,
                            onStartFrontCamera = chat.onStartFrontCamera,
                            onStartBackCamera = chat.onStartBackCamera,
                            onFlipLiveCamera = chat.onFlipLiveCamera,
                            onAskAboutCamera = chat.onAskAboutCamera,
                            onStopLiveCamera = chat.onStopLiveCamera,
                            onToggleContinuousAwareness = chat.onToggleContinuousAwareness,
                            onToggleProactiveVoiceCommentary = chat.onToggleProactiveVoiceCommentary,
                            onPickPhoto = chat.onPickPhoto,
                            onPickAnyFile = chat.onPickAnyFile,
                            onOpenKnowledge = library.onOpenKnowledge,
                            onOpenTools = tools.onOpenTools,
                            onOpenStreamingStudio = studio.onOpenStreamingStudio,
                            onOpenMusicStudio = studio.onOpenMusicStudio,
                            onClearAttachment = chat.onClearAttachment,
                            onSaveAttachmentToKnowledge = chat.onSaveAttachmentToKnowledge,
                            onSaveMemorySuggestion = chat.onSaveMemorySuggestion,
                            onDismissMemorySuggestion = chat.onDismissMemorySuggestion,
                            onLaunchGame = chat.onLaunchGame,
                            onAnswerTrivia = chat.onAnswerTrivia,
                            onNextTrivia = chat.onNextTrivia,
                            onRestartGame = chat.onRestartGame,
                            onSubmitWordChain = chat.onSubmitWordChain,
                            onHintWordChain = chat.onHintWordChain,
                            onAskTwentyQuestions = chat.onAskTwentyQuestions,
                            onCloseGame = chat.onCloseGame,
                            onMicClick = chat.onMicClick,
                            onRetryConnectorTool = chat.onRetryConnectorTool,
                            onAskAssistContext = chat.onAskAssistContext,
                            onDismissAssistContext = chat.onDismissAssistContext,
                            onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
                            onCancelSwarm = tools.onCancelMultiAgentSwarm,
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                        )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                    when (state.selectedMainTab) {
                        MainTab.MESSAGES -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                YunaMessagesTab(
                                    state = state,
                                    onOpenCallAssistant = ai.callAndCloneActions.onOpenCallAssistant,
                                    onOpenReminders = settings.onOpenReminders,
                                    onOpenMorningBriefing = studio.onOpenMorningBriefing,
                                    onOpenOutreach = studio.onOpenOutreach,
                                    onOpenOutreachDraft = studio.onOpenEmailDraft,
                                    onPlayCallMemo = ai.callAndCloneActions.onPlayCallMemo,
                                    onDialNumber = tools.onPrepareCallTool,
                                    onSaveInboxDraft = library.onSaveInboxDraft,
                                    onSendInboxDraft = library.onSendInboxDraft,
                                    onDeleteInboxDraft = library.onDeleteInboxDraft,
                                    onToggleReminder = settings.onToggleReminder
                                )
                            }
                        }
                        MainTab.ME -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                YunaMeTab(
                                    state = state,
                                    onOpenDigitalAssistantSettings = settings.onOpenDigitalAssistantSettings,
                                    onAddLifeGoal = library.onAddLifeGoal,
                                    onUpdateLifeGoalProgress = library.onUpdateLifeGoalProgress,
                                    onToggleLifeGoalActive = library.onToggleLifeGoalActive,
                                    onDeleteLifeGoal = library.onDeleteLifeGoal,
                                    onOpenAiModels = ai.onOpenAiModels,
                                    onOpenVoice = ai.onOpenVoice,
                                    onOpenMemory = library.onOpenMemory,
                                    onOpenConnectorDiagnostics = tools.onOpenConnectorDiagnostics,
                                    onOpenCallAssistant = ai.callAndCloneActions.onOpenCallAssistant,
                                    onOpenKnowledge = library.onOpenKnowledge,
                                    onOpenSkills = library.onOpenSkills,
                                    onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
                                    onSelectOutfit = avatar.onSelectOutfit,
                                    onSelectRoom = avatar.onSelectRoom,
                                    onVoiceCutenessChange = settings.onVoiceCutenessChange,
                                    onPreviewVoice = settings.onPreviewVoice,
                                    onPickSyncFolder = settings.onPickSyncFolder,
                                    onSyncNow = settings.onSyncNow,
                                    onRestoreFromFolder = settings.onRestoreFromFolder,
                                    onDisconnectSyncFolder = settings.onDisconnectSyncFolder,
                                    onSaveMemory = settings.onSaveMemory,
                                    onToggleDarkMode = settings.onToggleDarkMode,
                                    onToggleAutoWalk = avatar.onToggleAutoWalk,
                                    onToggleDanceToMusic = avatar.onToggleDanceToMusic,
                                    onToggleChibiMode = avatar.onToggleChibiMode,
                                    onToggleNightGlow = avatar.onToggleNightGlow,
                                    onTogglePillow = avatar.onTogglePillow,
                                    onToggleChattyMode = chat.onToggleChattyMode,
                                    onSelectAccessory = avatar.onSelectAccessory,
                                    onToggleVoiceReplies = settings.onToggleVoiceReplies,
                                    onAddWidgetClick = settings.onAddWidgetClick,
                                    onOpenAppSettings = settings.onOpenAppSettings,
                                    onToggleFloatingOverlay = settings.onPopOutClick,
                                    onOverlaySizeChange = settings.onOverlaySizeChange,
                                    onOverlayOpacityChange = settings.onOverlayOpacityChange,
                                    onBubbleDurationChange = settings.onBubbleDurationChange,
                                    onBubbleOpacityChange = settings.onBubbleOpacityChange,
                                    onToggleBallPinnedShortcut = settings.onToggleBallPinnedShortcut,
                                    onCalmModeChange = settings.onCalmModeChange,
                                    onClimbObjectsChange = settings.onClimbObjectsChange,
                                    onOpenAccessibilitySettings = settings.onOpenAccessibilitySettings,
                                    onClearChat = chat.onClearChat,
                                    onForgetMe = settings.onForgetMe,
                                    onOpenHandsMode = settings.onOpenHandsMode,
                                    onToggleUse2dYuna = settings.onToggleUse2dYuna,
                                    updateActions = settings.updateActions
                                )
                            }
                        }
                        MainTab.YUNA -> {
                            // Phone layout: Yuna stage above + draggable rounded chat sheet below
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(if (showWeightedPanel) (1f - panelFraction) else 1f)
                                ) {
                            YunaCallFrames(
                                cameraActive = state.liveCamera.isActive,
                                lensFacing = state.liveCamera.lensFacing,
                                onFlipCamera = chat.onFlipLiveCamera,
                                onAskCameraView = chat.onAskAboutCamera,
                                onStopCamera = chat.onStopLiveCamera
                            ) {
                                YunaStage(
                                    expression = state.expression,
                                    outfit = state.selectedOutfit,
                                    speechBubble = state.speechBubble,
                                    autoWalkEnabled = state.autoWalkEnabled && !isFocusBuddyActive,
                                    isSleeping = state.isSleeping,
                                    isTalking = state.isSpeaking,
                                    isListening = state.isListening,
                                    isSharingScreen = state.isSharingScreen,
                                    reactionBurstId = state.reactionBurstId,
                                    vrmState = state.vrmState,
                                    onCommandDispatched = avatar.onCommandDispatched,
                                    onVrmStatusJson = avatar.onVrmStatusJson,
                                    onTap = avatar.onTapYuna,
                                    onHeadPat = avatar.onHeadPat,
                                    onBodyTap = avatar.onBodyTap,
                                    onTouchZone = avatar.onTouchZone,
                                    onDragChanged = avatar.onDragChanged,
                                    isMusicDancing = state.danceToMusicEnabled && state.isMusicPlaying && !state.isSleeping,
                                    avatarScaleMultiplier = when (state.avatarScalePreset) {
                                        0 -> 0.84f
                                        2 -> 1.14f
                                        else -> 1f
                                    },
                                    isHidden = state.isYunaHidden,
                                    onRestoreHidden = { avatar.onSetYunaHidden(false) },
                                    onRadialTalk = chat.onMicClick,
                                    onRadialSleep = avatar.onToggleSleep,
                                    onRadialSize = avatar.onCycleAvatarSize,
                                    onRadialOutfit = avatar.onOpenOutfitPicker,
                                    onRadialHide = { avatar.onSetYunaHidden(true) },
                                    chibiModeEnabled = state.chibiModeEnabled,
                                    nightGlowEnabled = state.nightGlowEnabled,
                                    pillowEnabled = state.pillowEnabled,
                                    selectedAccessory = state.selectedAccessory,
                                    isIdleLeaning = state.isIdleLeaning,
                                    isFocusBuddyActive = isFocusBuddyActive,
                                    activeReaction = state.activeReaction,
                                    previewAnimationSet = state.previewAnimationSet,
                                    compactAvatar = showWeightedPanel
                                )
                            }
                            YunaTopBar(
                                state = state,
                                onOpenSettings = settings.onOpenSettings,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                            YunaQuickDock(
                                isListening = state.isListening,
                                handsFreeMode = state.handsFreeMode,
                                isSleeping = state.isSleeping,
                                floatingOverlayActive = state.isFloatingOverlayActive,
                                showMotionPanel = state.showMotionPanel,
                                showFocusPanel = state.showFocusPanel,
                                timerActive = state.focusTimer.isRunning,
                                moodStreakDays = state.moodCheckIn.streakDays,
                                onVoiceClick = chat.onMicClick,
                                onToggleHandsFree = chat.onToggleHandsFree,
                                onOpenOutfitPicker = avatar.onOpenOutfitPicker,
                                onOpenMoodSheet = settings.onOpenMoodSheet,
                                onCycleRoom = avatar.onCycleRoom,
                                onToggleFocusPanel = settings.onToggleFocusPanel,
                                onOpenMorningBriefing = studio.onOpenMorningBriefing,
                                onOpenOutreach = studio.onOpenOutreach,
                                onOpenReminders = settings.onOpenReminders,
                                onOpenTools = tools.onOpenTools,
                                onOpenMemory = library.onOpenMemory,
                                onOpenKnowledge = library.onOpenKnowledge,
                                onOpenSkills = library.onOpenSkills,
                                onOpenIdeaLab = library.onOpenIdeaLab,
                                onToggleMotionPanel = avatar.onToggleMotionPanel,
                                onToggleSleep = avatar.onToggleSleep,
                                onPopOutClick = settings.onPopOutClick,
                                onOpenSettings = settings.onOpenSettings,
                                quickShortcutIds = state.quickDockTopIds,
                                onRecordToolUse = settings.onRecordDockToolUse,
                                modifier = Modifier
                                    .zIndex(2f)
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 10.dp, bottom = 10.dp)
                            )
                            YunaRoomPropButton(
                                selectedRoom = state.selectedRoom,
                                selectedMode = state.selectedMode,
                                onClick = triggerRoomProp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 10.dp, bottom = 10.dp)
                            )
                            if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 12.dp, top = 62.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                        YunaFocusStatusPill(
                                            timer = state.focusTimer,
                                            onClick = settings.onToggleFocusPanel
                                        )
                                    }
                                }
                            }
                        }

                        YunaChatPanel(
                            state = state,
                            showCollapseHandle = true,
                            onToggleExpand = chat.onToggleChatExpanded,
                            onDragPanelDeltaPx = { deltaPx ->
                                chat.onAdjustChatPanelFraction(-deltaPx / totalPhoneHeightPx)
                            },
                            onUserTyping = chat.onUserTyping,
                            onSelectMode = chat.onSelectMode,
                            onSendMessage = chat.onSendMessage,
                            onScreenShareClick = chat.onScreenShareClick,
                            onStopScreenShare = chat.onStopScreenShare,
                            onAskAboutScreen = chat.onAskAboutScreen,
                            onStartWatchWithMe = chat.onStartWatchWithMe,
                            onPauseResumeWatch = chat.onPauseResumeWatch,
                            onToggleWatchMute = chat.onToggleWatchMute,
                            onReconnectWatch = chat.onReconnectWatch,
                            onStopWatch = chat.onStopWatch,
                            onTogglePlusMenu = chat.onTogglePlusMenu,
                            onStartFrontCamera = chat.onStartFrontCamera,
                            onStartBackCamera = chat.onStartBackCamera,
                            onFlipLiveCamera = chat.onFlipLiveCamera,
                            onAskAboutCamera = chat.onAskAboutCamera,
                            onStopLiveCamera = chat.onStopLiveCamera,
                            onToggleContinuousAwareness = chat.onToggleContinuousAwareness,
                            onToggleProactiveVoiceCommentary = chat.onToggleProactiveVoiceCommentary,
                            onPickPhoto = chat.onPickPhoto,
                            onPickAnyFile = chat.onPickAnyFile,
                            onOpenKnowledge = library.onOpenKnowledge,
                            onOpenTools = tools.onOpenTools,
                            onOpenStreamingStudio = studio.onOpenStreamingStudio,
                            onOpenMusicStudio = studio.onOpenMusicStudio,
                            onClearAttachment = chat.onClearAttachment,
                            onSaveAttachmentToKnowledge = chat.onSaveAttachmentToKnowledge,
                            onSaveMemorySuggestion = chat.onSaveMemorySuggestion,
                            onDismissMemorySuggestion = chat.onDismissMemorySuggestion,
                            onLaunchGame = chat.onLaunchGame,
                            onAnswerTrivia = chat.onAnswerTrivia,
                            onNextTrivia = chat.onNextTrivia,
                            onRestartGame = chat.onRestartGame,
                            onSubmitWordChain = chat.onSubmitWordChain,
                            onHintWordChain = chat.onHintWordChain,
                            onAskTwentyQuestions = chat.onAskTwentyQuestions,
                            onCloseGame = chat.onCloseGame,
                            onMicClick = chat.onMicClick,
                            onRetryConnectorTool = chat.onRetryConnectorTool,
                            onAskAssistContext = chat.onAskAssistContext,
                            onDismissAssistContext = chat.onDismissAssistContext,
                            onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
                            onCancelSwarm = tools.onCancelMultiAgentSwarm,
                            modifier = if (showWeightedPanel) {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(panelFraction)
                                    .testTag("chat_panel_container")
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_panel_container")
                            }
                        )
                            }
                        }
                    }
                }
            }
            // Collapsible Motion Test Panel docked cleanly at bottom so Yuna remains visible above
            if (state.showMotionPanel) {
                YunaMotionTestPanel(
                    vrmState = state.vrmState,
                    onToggleVrmMode = avatar.onToggleVrmMode,
                    onPlayMotion = avatar.onPlayMotion,
                    onSelectUploadSlot = avatar.onSelectUploadSlot,
                    onPickVrmModel = avatar.onPickVrmModel,
                    onPickAnimationFile = avatar.onPickAnimationFile,
                    onClose = avatar.onCloseMotionPanel,
                    previewAnimationSet = state.previewAnimationSet,
                    onPreviewAnimationSet = avatar.onPreviewAnimationSet,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
            if (state.showFocusPanel) {
                YunaFocusTimerCard(
                    timer = state.focusTimer,
                    onSelectMinutes = settings.onSelectFocusMinutes,
                    onSelectPreset = settings.onSelectPomodoroPreset,
                    onUpdateStudyGoal = settings.onUpdateStudyGoal,
                    onSkipPhase = settings.onSkipFocusPhase,
                    onSelectBreakActivity = settings.onSelectBreakActivity,
                    onToggleVoiceCoach = settings.onTogglePomodoroVoiceCoach,
                    onToggleAutoAdvance = settings.onTogglePomodoroAutoAdvance,
                    onCheer = settings.onTriggerPomodoroCheer,
                    onDismissCelebration = settings.onDismissPomodoroCelebration,
                    onSelectDailyGoal = settings.onSelectPomodoroDailyGoal,
                    onToggleHistory = settings.onTogglePomodoroHistory,
                    onClearHistory = settings.onClearPomodoroHistory,
                    onToggleStartPause = settings.onToggleFocusStartPause,
                    onReset = settings.onResetFocusTimer,
                    onClose = settings.onCloseFocusPanel,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = innerPadding.calculateBottomPadding())
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
            state.activeReminderAlert?.let { alert ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 62.dp)
                        .fillMaxWidth()
                        .testTag("reminder_alert_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (alert.isAlarm) R.string.reminder_alarm_title else R.string.reminder_title
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = settings.onDismissReminderAlert,
                            modifier = Modifier.testTag("reminder_alert_dismiss")
                        ) {
                            Text(stringResource(R.string.reminder_dismiss))
                        }
                    }
                }
            }
            if (state.streaming.isActive && state.streaming.isOverlayEnabled && !state.showStreamingStudio) {
                YunaGamingFloatingOverlay(
                    state = state.streaming,
                    onToggleMic = studio.onToggleStreamingMic,
                    onDismissAlert = studio.onDismissStreamAlert,
                    onOpenStudio = studio.onOpenStreamingStudio,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 56.dp, end = 6.dp)
                )
            }
        }
    }
}

    if (state.showSettings) {
        YunaSettingsSheet(
            state = state,
            onDismiss = settings.onCloseSettings,
            onSelectOutfit = avatar.onSelectOutfit,
            onSelectRoom = avatar.onSelectRoom,
            onVoiceCutenessChange = settings.onVoiceCutenessChange,
            onPreviewVoice = settings.onPreviewVoice,
            onPickSyncFolder = settings.onPickSyncFolder,
            onSyncNow = settings.onSyncNow,
            onRestoreFromFolder = settings.onRestoreFromFolder,
            onDisconnectSyncFolder = settings.onDisconnectSyncFolder,
            onSaveMemory = settings.onSaveMemory,
            onToggleDarkMode = settings.onToggleDarkMode,
            onToggleAutoWalk = avatar.onToggleAutoWalk,
            onToggleDanceToMusic = avatar.onToggleDanceToMusic,
            onToggleChibiMode = avatar.onToggleChibiMode,
            onToggleNightGlow = avatar.onToggleNightGlow,
            onTogglePillow = avatar.onTogglePillow,
            onToggleChattyMode = chat.onToggleChattyMode,
            onSelectAccessory = avatar.onSelectAccessory,
            onToggleVoiceReplies = settings.onToggleVoiceReplies,
            onAddWidgetClick = settings.onAddWidgetClick,
            onOpenAiModels = ai.onOpenAiModels,
            onOpenVoice = ai.onOpenVoice,
            onOpenCallAssistant = ai.callAndCloneActions.onOpenCallAssistant,
            onToggleWakeWord = ai.onToggleWakeWord,
            onWakeWordSensitivityChange = ai.onWakeWordSensitivityChange,
            onToggleWakeWordLowBattery = ai.onToggleWakeWordLowBattery,
            onImportVoskModel = ai.onImportVoskModel,
            onOpenAppSettings = settings.onOpenAppSettings,
            onToggleFloatingOverlay = settings.onPopOutClick,
            onOverlaySizeChange = settings.onOverlaySizeChange,
            onOverlayOpacityChange = settings.onOverlayOpacityChange,
            onBubbleDurationChange = settings.onBubbleDurationChange,
            onBubbleOpacityChange = settings.onBubbleOpacityChange,
            onToggleBallPinnedShortcut = settings.onToggleBallPinnedShortcut,
            onCalmModeChange = settings.onCalmModeChange,
            onClimbObjectsChange = settings.onClimbObjectsChange,
            onOpenAccessibilitySettings = settings.onOpenAccessibilitySettings,
            onClearChat = chat.onClearChat,
            onForgetMe = settings.onForgetMe,
            onOpenHandsMode = settings.onOpenHandsMode,
            onOpenConnectorDiagnostics = tools.onOpenConnectorDiagnostics,
            onOpenDigitalAssistantSettings = settings.onOpenDigitalAssistantSettings,
            onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
            onOpenMemory = library.onOpenMemory,
            onToggleUse2dYuna = settings.onToggleUse2dYuna,
            updateActions = settings.updateActions
        )
    }

    if (state.showConnectorDiagnosticsScreen) {
        YunaConnectorDiagnosticsScreen(
            connectors = state.connectors,
            reports = state.connectorDiagnostics,
            runningConnectorId = state.diagnosticRunningConnectorId,
            runningAll = state.diagnosticsRunningAll,
            isPrivateOrOffline = state.aiModels.privateModeEnabled ||
                state.aiModels.brainMode == AiBrainMode.OFFLINE,
            onRunDiagnostic = tools.onRunConnectorDiagnostic,
            onRunAllDiagnostics = tools.onRunAllConnectorDiagnostics,
            onSaveConnector = tools.onSaveConnector,
            onToggleConnector = tools.onToggleConnector,
            onClose = tools.onCloseConnectorDiagnostics
        )
    }

    if (state.showAiModelsScreen) {
        YunaAiModelsScreen(
            aiModels = state.aiModels,
            onClose = ai.onCloseAiModels,
            onSelectQuickProvider = ai.onSelectQuickProvider,
            onSelectHardProvider = ai.onSelectHardProvider,
            onUpdateModelName = ai.onUpdateProviderModelName,
            onUpdateBaseUrl = ai.onUpdateProviderBaseUrl,
            onSaveApiKey = ai.onSaveProviderApiKey,
            onDeleteApiKey = ai.onDeleteProviderApiKey,
            onLoadModels = ai.onLoadProviderModels,
            onTestConnection = ai.onTestProviderConnection,
            onImportOnDeviceModel = ai.onImportOnDeviceModel,
            onDownloadCatalogModel = ai.onDownloadCatalogModel,
            onCancelOnDeviceDownload = ai.onCancelOnDeviceDownload,
            onPauseOnDeviceDownload = ai.onPauseOnDeviceDownload,
            onDiscardOnDevicePartial = ai.onDiscardOnDevicePartial,
            onToggleWifiOnlyDownloads = ai.onToggleWifiOnlyDownloads,
            onLoadAndTestOnDeviceModel = ai.onLoadAndTestOnDeviceModel,
            onUnloadOnDeviceModel = ai.onUnloadOnDeviceModel,
            onDeleteOnDeviceModel = ai.onDeleteOnDeviceModel,
            onSelectBrainMode = ai.onSelectBrainMode,
            onTogglePrivateMode = ai.onTogglePrivateMode
        )
    }

    if (state.showVoiceScreen) {
        YunaVoiceScreen(
            voiceSettings = state.voiceSettings,
            onClose = ai.onCloseVoice,
            onSelectVoice = ai.onSelectVoiceProfile,
            onPreviewVoice = ai.onPreviewVoiceProfile,
            onStopPreview = ai.onStopVoicePreview,
            onDeleteVoice = ai.onDeleteVoiceProfile,
            onRestoreHiddenVoices = ai.onRestoreHiddenVoices,
            onSelectPhoneEngine = ai.onSelectPhoneTtsEngine,
            onDownloadMorePhoneVoices = ai.onDownloadMorePhoneVoices,
            onRefreshPhoneVoices = ai.onRefreshPhoneVoices,
            onSpeedChange = ai.onVoiceSpeedChange,
            onPitchChange = ai.onVoicePitchChange,
            onStylePromptChange = ai.onVoiceStyleChange,
            onSaveElevenLabsKey = ai.onSaveElevenLabsKey,
            onDeleteElevenLabsKey = ai.onDeleteElevenLabsKey,
            onSaveCustomElevenVoice = ai.onSaveCustomElevenVoice,
            onImportPiperFolder = ai.onImportPiperFolder,
            onImportPiperZip = ai.onImportPiperZip,
            onDismissFallbackNotice = ai.onDismissVoiceFallbackNotice,
            onRunOfflineVoiceTest = ai.onRunOfflineVoiceTest,
            privateModeEnabled = state.aiModels.privateModeEnabled,
            callAndCloneActions = ai.callAndCloneActions,
            home = VoiceHomeControls(
                voiceRepliesEnabled = state.voiceRepliesEnabled,
                onToggleVoiceReplies = settings.onToggleVoiceReplies,
                wakeWordEnabled = state.wakeWordEnabled,
                wakeWordSensitivity = state.wakeWordSensitivity,
                wakeWordPauseLowBattery = state.wakeWordPauseLowBattery,
                wakeWordStatus = state.wakeWordStatus,
                voskModelInstalled = state.voskModelInstalled,
                onToggleWakeWord = ai.onToggleWakeWord,
                onWakeWordSensitivityChange = ai.onWakeWordSensitivityChange,
                onToggleWakeWordLowBattery = ai.onToggleWakeWordLowBattery,
                onImportVoskModel = ai.onImportVoskModel,
                onOpenAppSettings = settings.onOpenAppSettings,
                voiceCutenessOffset = state.voiceCutenessOffset,
                onCutenessChange = settings.onVoiceCutenessChange,
                onPreviewMood = settings.onPreviewVoice
            )
        )
    }

    if (state.showCallAssistantScreen) {
        val ca = ai.callAndCloneActions
        YunaCallAssistantScreen(
            state = state.callAssistant,
            activeVoice = state.voiceSettings.resolveSelectedProfile(),
            onClose = ca.onCloseCallAssistant,
            onOpenVoiceStudio = {
                ca.onCloseCallAssistant()
                ai.onOpenVoice()
            },
            onRequestScreeningRole = ca.onRequestScreeningRole,
            onRequestCallPermissions = ca.onRequestCallPermissions,
            onToggleEnabled = ca.onToggleCallEnabled,
            onSelectMode = ca.onSelectCallMode,
            onToggleAutoAnswer = ca.onToggleCallAutoAnswer,
            onToggleSpeakerphone = ca.onToggleCallSpeakerphone,
            onToggleAutoLanguage = ca.onToggleCallAutoLanguage,
            onSelectTargetLanguage = ca.onSelectCallLanguage,
            onUpdateGreeting = ca.onUpdateCallGreeting,
            onUpdateSmsTemplate = ca.onUpdateCallSmsTemplate,
            onTestGreeting = ca.onTestCallGreeting,
            onClearCallLogs = ca.onClearCallLogs,
            onPlaceSocialCall = ca.onPlaceSocialCall,
            onExportCallJournal = ca.onExportCallJournal,
            onShareCallJournal = ca.onShareCallJournal,
            onSavePersonProfile = ca.onSavePersonProfile,
            onDeletePersonProfile = ca.onDeletePersonProfile,
            onUpdateCallEntryDetails = ca.onUpdateCallEntryDetails,
            onStartCallMemo = ca.onStartCallMemo,
            onStopCallMemo = ca.onStopCallMemo,
            onPlayCallMemo = ca.onPlayCallMemo,
            onDictateCallMemo = ca.onDictateCallMemo,
            onCancelMemoDictation = ca.onCancelMemoDictation,
            onLogCallMemoOnly = ca.onLogCallMemoOnly,
            avatarMask = state.avatarMask,
            onToggleAvatarMask = studio.onToggleAvatarMask,
            onSelectAvatarPersona = studio.onSelectAvatarPersona,
            onSelectAvatarBackdrop = studio.onSelectAvatarBackdrop,
            onSelectAvatarExpression = studio.onSelectAvatarExpression,
            onToggleAvatarFaceTracking = studio.onToggleAvatarFaceTracking,
            onOpenCallAvatarStage = studio.onOpenAvatarStage,
            onPinFloatingAvatar = studio.onPinFloatingAvatarForCall
        )
    }

    if (state.showAvatarStageScreen) {
        YunaLiveAvatarStageSheet(
            state = state.avatarMask,
            onSelectPersona = studio.onSelectAvatarPersona,
            onSelectBackdrop = studio.onSelectAvatarBackdrop,
            onSelectExpression = studio.onSelectAvatarExpression,
            onToggleMaskActive = studio.onToggleAvatarMask,
            onClose = studio.onCloseAvatarStage
        )
    }

    state.pendingGeminiOffer?.let { prompt ->
        GeminiFallbackDialog(
            prompt = prompt,
            onUseGemini = ai.onAcceptGeminiFallback,
            onCancel = ai.onDismissGeminiFallback
        )
    }

    state.pendingOnlineSendPrompt?.let { prompt ->
        OnlineSendConfirmDialog(
            prompt = prompt,
            onSendOnline = ai.onAcceptSendOnline,
            onKeepOnDevice = ai.onKeepOnDevice,
            onCancel = ai.onDismissOnlineSendPrompt
        )
    }

    if (state.watchWithMe.pendingSavePrompt) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = chat.onDiscardWatchNotes,
            title = { Text(stringResource(R.string.watch_save_notes_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.watch_save_notes_body,
                        state.watchWithMe.sessionNotes.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = chat.onApproveWatchNotesSave,
                    modifier = Modifier.testTag("watch_save_notes_confirm_button")
                ) {
                    Text(stringResource(R.string.watch_save_notes_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = chat.onDiscardWatchNotes,
                    modifier = Modifier.testTag("watch_save_notes_discard_button")
                ) {
                    Text(stringResource(R.string.watch_save_notes_discard))
                }
            }
        )
    }

    if (state.showOutfitPicker) {
        YunaOutfitPickerSheet(
            selectedOutfit = state.selectedOutfit,
            vrmModeActive = state.vrmState.useVrmMode,
            onSelectOutfit = avatar.onSelectOutfit,
            onDismiss = avatar.onCloseOutfitPicker
        )
    }

    if (state.showMoodSheet) {
        YunaMoodCheckInSheet(
            moodState = state.moodCheckIn,
            onSelectMood = settings.onCheckInMood,
            onDismiss = settings.onCloseMoodSheet
        )
    }

    if (state.showRemindersSheet) {
        YunaReminderSheet(
            reminders = state.reminders,
            onAddReminder = settings.onAddReminder,
            onToggleReminder = settings.onToggleReminder,
            onDeleteReminder = settings.onDeleteReminder,
            onDismiss = settings.onCloseReminders
        )
    }

    if (state.showOutreachSheet) {
        YunaOutreachSheet(
            leads = state.outreachLeads,
            activeDraft = state.activeEmailDraft,
            onAddLead = studio.onAddOutreachLead,
            onCycleStage = studio.onCycleLeadStage,
            onScheduleFollowUp = studio.onScheduleLeadFollowUp,
            onOpenDraft = studio.onOpenEmailDraft,
            onUpdateDraft = studio.onUpdateEmailDraft,
            onPolishDraftWithAi = studio.onPolishEmailDraftAi,
            onCopyDraft = studio.onCopyEmailDraft,
            onApproveAndSendDraft = studio.onApproveEmailDraft,
            onDismissDraft = studio.onDismissEmailDraft,
            onDeleteLead = studio.onDeleteOutreachLead,
            onDismiss = studio.onCloseOutreach
        )
    }

    if (state.showMorningBriefing) {
        val dueLeads = remember(state.outreachLeads) {
            OutreachEmailDrafter.dueOrOverdueCount(state.outreachLeads, System.currentTimeMillis())
        }
        YunaMorningBriefingSheet(
            userName = state.memory.userName,
            cityInput = state.briefingCity,
            weather = state.weatherSnapshot,
            isLoadingWeather = state.isLoadingWeather,
            tasks = state.dailyTasks,
            reminders = state.reminders,
            dueLeadsCount = dueLeads,
            pomodoroStreakDays = state.focusTimer.currentStreakDays,
            pomodoroMinutesToday = state.focusTimer.totalFocusMinutesToday,
            pomodoroDailyGoalMinutes = state.focusTimer.dailyGoalMinutes,
            onRefreshWeather = studio.onRefreshWeather,
            onAddTask = studio.onAddDailyTask,
            onToggleTask = studio.onToggleDailyTask,
            onDeleteTask = studio.onDeleteDailyTask,
            onSpeakBriefing = studio.onSpeakMorningBriefing,
            onDismiss = studio.onCloseMorningBriefing
        )
    }

    if (state.showToolsSheet) {
        YunaToolsSheet(
            actionLog = state.actionLog,
            webSearch = state.webSearch,
            googleWorkspace = state.googleWorkspace,
            isPrivateOrOffline = state.aiModels.privateModeEnabled ||
                state.aiModels.brainMode == AiBrainMode.OFFLINE,
            connectors = state.connectors,
            busyConnectorId = state.connectorsBusyId,
            includeWebConnectorsInSearch = state.includeWebConnectorsInSearch,
            onSaveConnector = tools.onSaveConnector,
            onToggleConnector = tools.onToggleConnector,
            onTestConnector = tools.onTestConnector,
            onRunConnectorTool = tools.onRunConnectorTool,
            onDeleteConnector = tools.onDeleteConnector,
            onToggleIncludeWebConnectors = tools.onToggleIncludeWebConnectors,
            onCreateCalendarEvent = tools.onCreateCalendarEvent,
            onOpenApp = tools.onOpenAppTool,
            onNavigate = tools.onNavigateTool,
            onOpenGoogleMaps = tools.onOpenGoogleMapsTool,
            onPrepareCall = tools.onPrepareCallTool,
            onPrepareEmail = tools.onPrepareEmailTool,
            onPrepareSms = tools.onPrepareSmsTool,
            onWebSearch = tools.onWebSearch,
            onGoogleSearch = tools.onGoogleSearch,
            onGoogleMapsSearch = tools.onGoogleMapsSearch,
            onOpenSourceUrl = tools.onOpenSourceUrl,
            onClearActionLog = tools.onClearActionLog,
            onDismiss = tools.onCloseTools
        )
    }

    if (state.showStreamingStudio) {
        YunaStreamingStudioSheet(
            state = state.streaming,
            onSelectPlatform = studio.onSelectStreamPlatform,
            onToggleDestination = studio.onToggleStreamDestination,
            onSaveDestinationConfig = studio.onSaveStreamDestinationConfig,
            onTestDestination = studio.onTestStreamDestination,
            onSelectCaptureSource = studio.onSelectStreamCaptureSource,
            onSelectOrientation = studio.onSelectStreamOrientation,
            onOpenSocialLiveApp = studio.onOpenSocialLiveApp,
            onOpenSocialDashboard = studio.onOpenSocialDashboard,
            onConnectTwitchChat = studio.onConnectTwitchChat,
            onDisconnectTwitchChat = studio.onDisconnectTwitchChat,
            onStartStream = studio.onStartStream,
            onStopStream = studio.onStopStream,
            onToggleFloatingOverlay = studio.onToggleStreamingOverlay,
            onToggleCoachTips = studio.onToggleGameCoachTips,
            onRequestNextCoachTip = studio.onRequestNextCoachTip,
            onDismissAlert = studio.onDismissStreamAlert,
            onTriggerTestAlert = studio.onTriggerTestStreamAlert,
            onDismiss = studio.onCloseStreamingStudio,
            avatarMask = state.avatarMask,
            onToggleAvatarMask = studio.onToggleAvatarMask,
            onSelectAvatarPersona = studio.onSelectAvatarPersona,
            onSelectAvatarBackdrop = studio.onSelectAvatarBackdrop,
            onSelectAvatarExpression = studio.onSelectAvatarExpression,
            onToggleAvatarFaceTracking = studio.onToggleAvatarFaceTracking
        )
    }

    if (state.showMusicStudio) {
        YunaMusicStudioSheet(
            state = state.musicStudio,
            onSelectGenre = studio.onSelectMusicGenre,
            onPlayMusic = studio.onPlayMusic,
            onStopMusic = studio.onStopMusic,
            onGenerateAiTheme = studio.onGenerateAiMusicTheme,
            onToggleAdaptive = studio.onToggleAdaptiveMusic,
            onVolumeChange = studio.onMusicVolumeChange,
            onDismiss = studio.onCloseMusicStudio
        )
    }

    if (state.showMemoryScreen) {
        YunaMemoryScreen(
            records = state.memoryRecords,
            onAddMemory = library.onAddMemoryRecord,
            onEditMemory = library.onEditMemoryRecord,
            onDeleteMemory = library.onDeleteMemoryRecord,
            onExportBackupJson = library.onExportMemoryBackup,
            onImportBackupJson = library.onImportMemoryBackup,
            onDismiss = library.onCloseMemory
        )
    }

    if (state.showKnowledgeScreen) {
        YunaKnowledgeScreen(
            docs = state.knowledgeDocs,
            onImportDocument = library.onImportKnowledgeDocument,
            onSearchChunks = library.onSearchKnowledgeChunks,
            onDeleteDocument = library.onDeleteKnowledgeDocument,
            onDismiss = library.onCloseKnowledge
        )
    }

    if (state.showSkillsScreen) {
        YunaSkillsScreen(
            skills = state.skills,
            onProposeSkill = library.onProposeSkill,
            onImportSkillFile = library.onImportSkillFile,
            onToggleSkillEnabled = library.onToggleSkillEnabled,
            onDeleteSkill = library.onDeleteSkill,
            onRunSkill = library.onRunSkill,
            onOpenMultiAgentSheet = tools.onOpenMultiAgentSheet,
            onInstallMultiAgentSkill = library.onInstallMultiAgentSkill,
            onInstallCreatorSkills = library.onInstallCreatorSkills,
            onOpenHandsMode = settings.onOpenHandsMode,
            onDismiss = library.onCloseSkills
        )
    }

    if (state.showMultiAgentSheet) {
        YunaMultiAgentAndAegisSheet(
            aegis = state.aegis,
            activeSwarm = state.activeSwarm,
            swarmHistory = state.swarmHistory,
            onLaunchSwarm = tools.onLaunchMultiAgentSwarm,
            onCancelSwarm = tools.onCancelMultiAgentSwarm,
            onUpdateAegisConfig = tools.onUpdateAegisConfig,
            onRunAegisSelfCheck = tools.onRunAegisSelfCheck,
            onDismiss = tools.onCloseMultiAgentSheet
        )
    }

    if (state.showIdeaLabScreen) {
        YunaIdeaLabScreen(
            ideaState = state.ideaLab,
            isPrivateOrOffline = state.aiModels.privateModeEnabled ||
                state.aiModels.brainMode == AiBrainMode.OFFLINE,
            onResearchQuery = library.onResearchIdeaLab,
            onApproveSaveSkill = library.onApproveIdeaLabSkill,
            onCopyAiStudioPrompt = library.onCopyIdeaLabPrompt,
            onOpenSourceUrl = tools.onOpenSourceUrl,
            onDismiss = library.onCloseIdeaLab
        )
    }

    state.pendingSkillProposal?.let { proposal ->
        SkillApprovalDialog(
            proposal = proposal,
            onApproveSave = library.onApprovePendingSkill,
            onReject = library.onRejectPendingSkill
        )
    }

    state.pendingConnectorCall?.let { prompt ->
        ConnectorApprovalDialog(
            prompt = prompt,
            onAllow = tools.onApproveConnectorCall,
            onDeny = tools.onDenyConnectorCall
        )
    }

    if (state.appUpdate.showUpdateDialog && state.appUpdate.availableRelease != null) {
        YunaUpdateDialog(
            updateState = state.appUpdate,
            actions = settings.updateActions
        )
    }

    if (state.showHandsModeSheet) {
        YunaHandsModeSheet(
            handsState = state.handsMode,
            actions = settings.handsModeActions,
            onDismiss = settings.onCloseHandsMode
        )
    }
}

@Composable
private fun YunaTopBar(
    state: YunaUiState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusDotColor = when {
        state.isLookingAtScreen || state.isSharingScreen -> MaterialTheme.colorScheme.tertiary
        state.isListening -> MaterialTheme.colorScheme.secondary
        state.isSleeping -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Brand & active mode badge
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 2.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (state.aiModels.privateModeEnabled) {
                            "${stringResource(state.selectedMode.labelRes)} • ${stringResource(R.string.ai_private_mode_active_badge)}"
                        } else {
                            stringResource(state.selectedMode.labelRes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.aiModels.privateModeEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (state.isLookingAtScreen) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                tonalElevation = 3.dp,
                modifier = Modifier.testTag("looking_at_screen_badge")
            ) {
                Text(
                    text = stringResource(R.string.screen_looking_status),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 3.dp,
            shadowElevation = 4.dp
        ) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("top_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.menu_settings),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun YunaRoomPropButton(
    selectedRoom: YunaRoom,
    selectedMode: YunaMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveRoom = if (selectedRoom == YunaRoom.AUTO) {
        when (selectedMode) {
            YunaMode.GAMING -> YunaRoom.GAMING_DESK
            YunaMode.STUDY -> YunaRoom.STUDY_CAFE
            YunaMode.WORK -> YunaRoom.WORK_STUDIO
            YunaMode.CHAT -> YunaRoom.STARLIGHT_LOUNGE
        }
    } else {
        selectedRoom
    }
    val (icon, cdRes) = when (effectiveRoom) {
        YunaRoom.GAMING_DESK -> Icons.Rounded.Monitor to R.string.cd_room_prop_gaming
        YunaRoom.STUDY_CAFE -> Icons.Rounded.Coffee to R.string.cd_room_prop_study
        YunaRoom.WORK_STUDIO -> Icons.Rounded.ViewInAr to R.string.cd_room_prop_work
        else -> Icons.Rounded.AutoAwesome to R.string.cd_room_prop_lounge
    }
    val extras = LocalYunaColors.current

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .clip(CircleShape)
                .background(extras.lavenderPill.copy(alpha = 0.25f))
                .testTag("room_prop_button")
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(cdRes),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun YunaBottomNavBar(
    selectedTab: MainTab,
    messagesBadgeCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    val tabs = listOf(
        Triple(MainTab.YUNA, Icons.Rounded.AutoAwesome, stringResource(R.string.nav_tab_yuna)),
        Triple(MainTab.MESSAGES, Icons.Rounded.Forum, stringResource(R.string.nav_tab_messages)),
        Triple(MainTab.ME, Icons.Rounded.Person, stringResource(R.string.nav_tab_me))
    )

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("main_bottom_nav")
    ) {
        Column {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                tabs.forEach { (tab, icon, label) ->
                    val isSelected = selectedTab == tab
                    val tag = "nav_tab_${tab.id}"
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(tab) }
                            .semantics { selected = isSelected }
                            .testTag(tag)
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .padding(horizontal = 14.dp, vertical = 3.dp)
                        ) {
                            if (tab == MainTab.MESSAGES && messagesBadgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge {
                                            Text(
                                                text = if (messagesBadgeCount > 99) "99+" else messagesBadgeCount.toString()
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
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
private fun YunaNavRail(
    selectedTab: MainTab,
    messagesBadgeCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    val tabs = listOf(
        Triple(MainTab.YUNA, Icons.Rounded.AutoAwesome, stringResource(R.string.nav_tab_yuna)),
        Triple(MainTab.MESSAGES, Icons.Rounded.Forum, stringResource(R.string.nav_tab_messages)),
        Triple(MainTab.ME, Icons.Rounded.Person, stringResource(R.string.nav_tab_me))
    )

    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        modifier = Modifier
            .fillMaxHeight()
            .testTag("main_nav_rail")
    ) {
        Spacer(Modifier.height(12.dp))
        tabs.forEach { (tab, icon, label) ->
            val isSelected = selectedTab == tab
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelectTab(tab) },
                icon = {
                    if (tab == MainTab.MESSAGES && messagesBadgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(if (messagesBadgeCount > 99) "99+" else messagesBadgeCount.toString())
                                }
                            }
                        ) {
                            Icon(icon, contentDescription = label)
                        }
                    } else {
                        Icon(icon, contentDescription = label)
                    }
                },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.testTag("nav_tab_${tab.id}")
            )
        }
    }
}

