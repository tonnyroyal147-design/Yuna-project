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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import com.example.ui.components.YunaStreamingStudioSheet
import com.example.ui.components.YunaMusicStudioSheet
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.components.HandsModeActions
import com.example.ui.components.YunaHandsModeSheet
import com.example.ui.components.YunaIdeaLabScreen
import com.example.ui.components.YunaKnowledgeScreen
import com.example.ui.components.YunaLiveCameraPreview
import com.example.ui.components.YunaMemoryScreen
import com.example.ui.components.YunaSkillsScreen
import com.example.ui.components.YunaToolsSheet
import com.example.ui.components.YunaUpdateActions
import com.example.ui.components.YunaUpdateDialog
import com.example.ui.components.YunaVoiceScreen
import com.example.ui.components.YunaAvatar
import com.example.ui.components.YunaChatPanel
import com.example.ui.components.YunaFocusStatusPill
import com.example.ui.components.YunaFocusTimerCard
import com.example.ui.components.YunaMoodCheckInSheet
import com.example.ui.components.YunaMorningBriefingSheet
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

/** Grouped so YunaScreen stays under Android's 255 parameter limit. */
data class StudioActions(
    val onGoogleSearch: (String) -> Unit = {},
    val onGoogleMapsSearch: (String) -> Unit = {},
    val onOpenGoogleMapsTool: (String) -> Unit = {},
    val onOpenStreamingStudio: () -> Unit = {},
    val onCloseStreamingStudio: () -> Unit = {},
    val onStartStream: (String, String, String, Int, Boolean, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    val onStopStream: () -> Unit = {},
    val onOpenMusicStudio: () -> Unit = {},
    val onCloseMusicStudio: () -> Unit = {},
    val onSelectMusicGenre: (MusicGenre) -> Unit = {},
    val onPlayMusic: () -> Unit = {},
    val onStopMusic: () -> Unit = {},
    val onGenerateAiMusicTheme: (String) -> Unit = {},
)

@Composable
fun YunaScreen(
    state: YunaUiState,
    onTapYuna: () -> Unit,
    onHeadPat: () -> Unit = onTapYuna,
    onBodyTap: () -> Unit = onTapYuna,
    onTouchZone: ((YunaTouchZone) -> Unit)? = null,
    onDragChanged: (Boolean) -> Unit,
    onToggleSleep: () -> Unit,
    onToggleChatExpanded: () -> Unit,
    onAdjustChatPanelFraction: (Float) -> Unit,
    onUserTyping: () -> Unit,
    onLaunchGame: (YunaGameType) -> Unit,
    onAnswerTrivia: (Int) -> Unit,
    onNextTrivia: () -> Unit,
    onRestartGame: (YunaGameType) -> Unit,
    onSubmitWordChain: (String) -> Unit,
    onHintWordChain: () -> Unit,
    onAskTwentyQuestions: (String) -> Unit,
    onCloseGame: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenOutfitPicker: () -> Unit,
    onCloseOutfitPicker: () -> Unit,
    onOpenMoodSheet: () -> Unit,
    onCloseMoodSheet: () -> Unit,
    onCheckInMood: (DailyMood) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onPopOutClick: () -> Unit,
    onSelectMode: (YunaMode) -> Unit,
    onSelectOutfit: (YunaOutfit) -> Unit,
    onCycleOutfit: () -> Unit,
    onSelectRoom: (YunaRoom) -> Unit,
    onCycleRoom: () -> Unit,
    onVoiceCutenessChange: (Float) -> Unit,
    onPreviewVoice: (YunaExpression) -> Unit,
    onPickSyncFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreFromFolder: () -> Unit,
    onDisconnectSyncFolder: () -> Unit,
    onSendMessage: (String) -> Unit,
    onMicClick: () -> Unit,
    onScreenShareClick: () -> Unit,
    onStopScreenShare: () -> Unit,
    onAskAboutScreen: () -> Unit,
    onStartWatchWithMe: () -> Unit = {},
    onPauseResumeWatch: () -> Unit = {},
    onToggleWatchMute: () -> Unit = {},
    onReconnectWatch: () -> Unit = {},
    onStopWatch: () -> Unit = {},
    onApproveWatchNotesSave: () -> Unit = {},
    onDiscardWatchNotes: () -> Unit = {},
    onSaveMemorySuggestion: (String) -> Unit,
    onDismissMemorySuggestion: (String) -> Unit,
    onToggleFocusPanel: () -> Unit,
    onCloseFocusPanel: () -> Unit,
    onSelectFocusMinutes: (Int, FocusPhase) -> Unit,
    onToggleFocusStartPause: () -> Unit,
    onResetFocusTimer: () -> Unit,
    onOpenReminders: () -> Unit = {},
    onCloseReminders: () -> Unit = {},
    onAddReminder: (String, Int, Boolean) -> Unit = { _, _, _ -> },
    onToggleReminder: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteReminder: (String) -> Unit = {},
    onDismissReminderAlert: () -> Unit = {},
    onStagePropTapped: () -> Unit,
    onSaveMemory: (String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoWalk: (Boolean) -> Unit,
    onToggleDanceToMusic: (Boolean) -> Unit = {},
    onToggleChibiMode: (Boolean) -> Unit = {},
    onToggleNightGlow: (Boolean) -> Unit = {},
    onTogglePillow: (Boolean) -> Unit = {},
    onSelectAccessory: (YunaAccessory) -> Unit = {},
    onCycleAvatarSize: () -> Unit = {},
    onSetYunaHidden: (Boolean) -> Unit = {},
    onToggleVoiceReplies: (Boolean) -> Unit,
    onAddWidgetClick: () -> Unit,
    onToggleMotionPanel: () -> Unit,
    onCloseMotionPanel: () -> Unit,
    onToggleVrmMode: (Boolean) -> Unit,
    onPlayMotion: (YunaMotion) -> Unit,
    onSelectUploadSlot: (YunaMotion) -> Unit,
    onPickVrmModel: () -> Unit,
    onPickAnimationFile: () -> Unit,
    onCommandDispatched: (Long) -> Unit,
    onVrmStatusJson: (String) -> Unit,
    onClearChat: () -> Unit,
    onForgetMe: () -> Unit,
    onSnackShown: () -> Unit,
    onOpenAiModels: () -> Unit = {},
    onCloseAiModels: () -> Unit = {},
    onOpenVoice: () -> Unit = {},
    onCloseVoice: () -> Unit = {},
    onSelectVoiceProfile: (VoiceProfile) -> Unit = {},
    onPreviewVoiceProfile: (VoiceProfile) -> Unit = {},
    onStopVoicePreview: () -> Unit = {},
    onDeleteVoiceProfile: (VoiceProfile) -> Unit = {},
    onRestoreHiddenVoices: () -> Unit = {},
    onSelectPhoneTtsEngine: (String) -> Unit = {},
    onDownloadMorePhoneVoices: () -> Unit = {},
    onRefreshPhoneVoices: () -> Unit = {},
    onVoiceSpeedChange: (Float) -> Unit = {},
    onVoicePitchChange: (Float) -> Unit = {},
    onVoiceStyleChange: (String) -> Unit = {},
    onSaveElevenLabsKey: (String) -> Unit = {},
    onDeleteElevenLabsKey: () -> Unit = {},
    onSaveCustomElevenVoice: (String, String) -> Unit = { _, _ -> },
    onImportPiperFolder: () -> Unit = {},
    onImportPiperZip: () -> Unit = {},
    onDismissVoiceFallbackNotice: () -> Unit = {},
    onSelectQuickProvider: (AiProvider) -> Unit = {},
    onSelectHardProvider: (AiProvider) -> Unit = {},
    onUpdateProviderModelName: (AiProvider, String) -> Unit = { _, _ -> },
    onUpdateProviderBaseUrl: (AiProvider, String) -> Unit = { _, _ -> },
    onSaveProviderApiKey: (AiProvider, String) -> Unit = { _, _ -> },
    onDeleteProviderApiKey: (AiProvider) -> Unit = {},
    onLoadProviderModels: (AiProvider, String?) -> Unit = { _, _ -> },
    onTestProviderConnection: (AiProvider, String?) -> Unit = { _, _ -> },
    onAcceptGeminiFallback: () -> Unit = {},
    onDismissGeminiFallback: () -> Unit = {},
    onImportOnDeviceModel: () -> Unit = {},
    onLoadAndTestOnDeviceModel: () -> Unit = {},
    onUnloadOnDeviceModel: () -> Unit = {},
    onDeleteOnDeviceModel: () -> Unit = {},
    onAcceptSendOnline: () -> Unit = {},
    onKeepOnDevice: () -> Unit = {},
    onDismissOnlineSendPrompt: () -> Unit = {},
    onSelectBrainMode: (AiBrainMode) -> Unit = {},
    onTogglePrivateMode: (Boolean) -> Unit = {},
    onToggleWakeWord: (Boolean) -> Unit = {},
    onWakeWordSensitivityChange: (Float) -> Unit = {},
    onToggleWakeWordLowBattery: (Boolean) -> Unit = {},
    onImportVoskModel: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onOpenMorningBriefing: () -> Unit = {},
    onCloseMorningBriefing: () -> Unit = {},
    onRefreshWeather: (String) -> Unit = {},
    onAddDailyTask: (String) -> Unit = {},
    onToggleDailyTask: (String) -> Unit = {},
    onDeleteDailyTask: (String) -> Unit = {},
    onSpeakMorningBriefing: () -> Unit = {},
    onOpenOutreach: () -> Unit = {},
    onCloseOutreach: () -> Unit = {},
    onAddOutreachLead: (String, String, String, String, String, Int) -> Unit = { _, _, _, _, _, _ -> },
    onCycleLeadStage: (String) -> Unit = {},
    onScheduleLeadFollowUp: (String, Int) -> Unit = { _, _ -> },
    onOpenEmailDraft: (OutreachLead) -> Unit = {},
    onUpdateEmailDraft: (String, String, String) -> Unit = { _, _, _ -> },
    onPolishEmailDraftAi: () -> Unit = {},
    onCopyEmailDraft: (OutreachEmailDraft) -> Unit = {},
    onApproveEmailDraft: (OutreachEmailDraft) -> Unit = {},
    onDismissEmailDraft: () -> Unit = {},
    onDeleteOutreachLead: (String) -> Unit = {},
    onOverlaySizeChange: (Float) -> Unit = {},
    onOverlayOpacityChange: (Float) -> Unit = {},
    onCalmModeChange: (Boolean) -> Unit = {},
    onClimbObjectsChange: (Boolean) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onPreviewAnimationSet: (YunaAnimationSet?) -> Unit = {},
    onOpenTools: () -> Unit = {},
    onCloseTools: () -> Unit = {},
    onCreateCalendarEvent: (PreparedToolDraft.CalendarEvent) -> Unit = {},
    onOpenAppTool: (String) -> Unit = {},
    onNavigateTool: (String) -> Unit = {},
    onPrepareCallTool: (String) -> Unit = {},
    onPrepareEmailTool: (PreparedToolDraft.Email) -> Unit = {},
    onPrepareSmsTool: (PreparedToolDraft.Sms) -> Unit = {},
    onWebSearch: (String) -> Unit = {},
    onOpenSourceUrl: (String) -> Unit = {},
    onClearActionLog: () -> Unit = {},
    onOpenMemory: () -> Unit = {},
    onCloseMemory: () -> Unit = {},
    onAddMemoryRecord: (String, String) -> Unit = { _, _ -> },
    onEditMemoryRecord: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteMemoryRecord: (String) -> Unit = {},
    onOpenKnowledge: () -> Unit = {},
    onCloseKnowledge: () -> Unit = {},
    onImportKnowledgeDocument: () -> Unit = {},
    onSearchKnowledgeChunks: (String) -> List<KnowledgeChunkHit> = { emptyList() },
    onDeleteKnowledgeDocument: (String) -> Unit = {},
    onOpenSkills: () -> Unit = {},
    onCloseSkills: () -> Unit = {},
    onProposeSkill: (YunaSkill, Boolean) -> Unit = { _, _ -> },
    onImportSkillFile: () -> Unit = {},
    onApprovePendingSkill: () -> Unit = {},
    onRejectPendingSkill: () -> Unit = {},
    onToggleSkillEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteSkill: (String) -> Unit = {},
    onRunSkill: (YunaSkill) -> Unit = {},
    onOpenIdeaLab: () -> Unit = {},
    onCloseIdeaLab: () -> Unit = {},
    onResearchIdeaLab: (String) -> Unit = {},
    onApproveIdeaLabSkill: (YunaSkill) -> Unit = {},
    onCopyIdeaLabPrompt: (String) -> Unit = {},
    onToggleChattyMode: (Boolean) -> Unit = {},
    onOpenHandsMode: () -> Unit = {},
    onCloseHandsMode: () -> Unit = {},
    onToggleUse2dYuna: (Boolean) -> Unit = {},
    onTogglePlusMenu: () -> Unit = {},
    onStartFrontCamera: () -> Unit = {},
    onStartBackCamera: () -> Unit = {},
    onFlipLiveCamera: () -> Unit = {},
    onAskAboutCamera: () -> Unit = {},
    onStopLiveCamera: () -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onPickAnyFile: () -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onSaveAttachmentToKnowledge: () -> Unit = {},
    onSaveConnector: (YunaConnector, String?, Boolean) -> Unit = { _, _, _ -> },
    onToggleConnector: (String, Boolean) -> Unit = { _, _ -> },
    onTestConnector: (String) -> Unit = {},
    onRunConnectorTool: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteConnector: (String) -> Unit = {},
    onToggleIncludeWebConnectors: (Boolean) -> Unit = {},
    onApproveConnectorCall: () -> Unit = {},
    onDenyConnectorCall: () -> Unit = {},
    handsModeActions: HandsModeActions = HandsModeActions(),
    updateActions: YunaUpdateActions = YunaUpdateActions(),
    studioActions: StudioActions = StudioActions()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val propPulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val isFocusBuddyActive = state.focusTimer.isRunning && state.focusTimer.phase == FocusPhase.FOCUS
    val triggerRoomProp = {
        scope.launch {
            propPulse.snapTo(1f)
            propPulse.animateTo(0f, tween(750))
        }
        onStagePropTapped()
    }

    LaunchedEffect(state.snackMessage) {
        state.snackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onSnackShown()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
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
                    .statusBarsPadding()
            ) {
                val isWide = maxWidth >= 700.dp
                val totalPhoneHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
                val panelFraction = state.chatPanelFraction.coerceIn(0.16f, 0.58f)
                val showWeightedPanel = state.chatExpanded && panelFraction > 0.17f

                if (isWide) {
                    // Canonical side-by-side layout on tablets / foldables
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight()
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
                                onCommandDispatched = onCommandDispatched,
                                onVrmStatusJson = onVrmStatusJson,
                                onTap = onTapYuna,
                                onHeadPat = onHeadPat,
                                onBodyTap = onBodyTap,
                                onTouchZone = onTouchZone,
                                onDragChanged = onDragChanged,
                                isMusicDancing = state.danceToMusicEnabled && state.isMusicPlaying && !state.isSleeping,
                                avatarScaleMultiplier = when (state.avatarScalePreset) {
                                    0 -> 0.84f
                                    2 -> 1.14f
                                    else -> 1f
                                },
                                isHidden = state.isYunaHidden,
                                onRestoreHidden = { onSetYunaHidden(false) },
                                onRadialTalk = onMicClick,
                                onRadialSleep = onToggleSleep,
                                onRadialSize = onCycleAvatarSize,
                                onRadialOutfit = onOpenOutfitPicker,
                                onRadialHide = { onSetYunaHidden(true) },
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
                            YunaTopBar(
                                state = state,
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
                                onVoiceClick = onMicClick,
                                onToggleHandsFree = onToggleHandsFree,
                                onOpenOutfitPicker = onOpenOutfitPicker,
                                onOpenMoodSheet = onOpenMoodSheet,
                                onCycleRoom = onCycleRoom,
                                onToggleFocusPanel = onToggleFocusPanel,
                                onOpenMorningBriefing = onOpenMorningBriefing,
                                onOpenOutreach = onOpenOutreach,
                                onOpenReminders = onOpenReminders,
                                onOpenTools = onOpenTools,
                                onOpenMemory = onOpenMemory,
                                onOpenKnowledge = onOpenKnowledge,
                                onOpenSkills = onOpenSkills,
                                onOpenIdeaLab = onOpenIdeaLab,
                                onToggleMotionPanel = onToggleMotionPanel,
                                onToggleSleep = onToggleSleep,
                                onPopOutClick = onPopOutClick,
                                onOpenSettings = onOpenSettings,
                                modifier = Modifier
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
                            if (state.liveCamera.isActive || (state.focusTimer.hasActiveSession && !state.showFocusPanel)) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 10.dp, top = 66.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.liveCamera.isActive) {
                                        YunaLiveCameraPreview(
                                            lensFacing = state.liveCamera.lensFacing,
                                            onFlipCamera = onFlipLiveCamera,
                                            onAskCameraView = onAskAboutCamera,
                                            onStopCamera = onStopLiveCamera
                                        )
                                    }
                                    if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                        YunaFocusStatusPill(
                                            timer = state.focusTimer,
                                            onClick = onToggleFocusPanel
                                        )
                                    }
                                }
                            }
                        }
                        YunaChatPanel(
                            state = state,
                            showCollapseHandle = false,
                            onToggleExpand = onToggleChatExpanded,
                            onDragPanelDeltaPx = {},
                            onUserTyping = onUserTyping,
                            onSelectMode = onSelectMode,
                            onSendMessage = onSendMessage,
                            onScreenShareClick = onScreenShareClick,
                            onStopScreenShare = onStopScreenShare,
                            onAskAboutScreen = onAskAboutScreen,
                            onStartWatchWithMe = onStartWatchWithMe,
                            onPauseResumeWatch = onPauseResumeWatch,
                            onToggleWatchMute = onToggleWatchMute,
                            onReconnectWatch = onReconnectWatch,
                            onStopWatch = onStopWatch,
                            onTogglePlusMenu = onTogglePlusMenu,
                            onStartFrontCamera = onStartFrontCamera,
                            onStartBackCamera = onStartBackCamera,
                            onFlipLiveCamera = onFlipLiveCamera,
                            onAskAboutCamera = onAskAboutCamera,
                            onStopLiveCamera = onStopLiveCamera,
                            onPickPhoto = onPickPhoto,
                            onPickAnyFile = onPickAnyFile,
                            onOpenKnowledge = onOpenKnowledge,
                            onOpenTools = onOpenTools,
                            onOpenStreamingStudio = studioActions.onOpenStreamingStudio,
                            onOpenMusicStudio = studioActions.onOpenMusicStudio,
                            onClearAttachment = onClearAttachment,
                            onSaveAttachmentToKnowledge = onSaveAttachmentToKnowledge,
                            onSaveMemorySuggestion = onSaveMemorySuggestion,
                            onDismissMemorySuggestion = onDismissMemorySuggestion,
                            onLaunchGame = onLaunchGame,
                            onAnswerTrivia = onAnswerTrivia,
                            onNextTrivia = onNextTrivia,
                            onRestartGame = onRestartGame,
                            onSubmitWordChain = onSubmitWordChain,
                            onHintWordChain = onHintWordChain,
                            onAskTwentyQuestions = onAskTwentyQuestions,
                            onCloseGame = onCloseGame,
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    // Phone layout: Yuna stage above + draggable rounded chat sheet below
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(if (showWeightedPanel) (1f - panelFraction) else 1f)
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
                                onCommandDispatched = onCommandDispatched,
                                onVrmStatusJson = onVrmStatusJson,
                                onTap = onTapYuna,
                                onHeadPat = onHeadPat,
                                onBodyTap = onBodyTap,
                                onTouchZone = onTouchZone,
                                onDragChanged = onDragChanged,
                                isMusicDancing = state.danceToMusicEnabled && state.isMusicPlaying && !state.isSleeping,
                                avatarScaleMultiplier = when (state.avatarScalePreset) {
                                    0 -> 0.84f
                                    2 -> 1.14f
                                    else -> 1f
                                },
                                isHidden = state.isYunaHidden,
                                onRestoreHidden = { onSetYunaHidden(false) },
                                onRadialTalk = onMicClick,
                                onRadialSleep = onToggleSleep,
                                onRadialSize = onCycleAvatarSize,
                                onRadialOutfit = onOpenOutfitPicker,
                                onRadialHide = { onSetYunaHidden(true) },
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
                            YunaTopBar(
                                state = state,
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
                                onVoiceClick = onMicClick,
                                onToggleHandsFree = onToggleHandsFree,
                                onOpenOutfitPicker = onOpenOutfitPicker,
                                onOpenMoodSheet = onOpenMoodSheet,
                                onCycleRoom = onCycleRoom,
                                onToggleFocusPanel = onToggleFocusPanel,
                                onOpenMorningBriefing = onOpenMorningBriefing,
                                onOpenOutreach = onOpenOutreach,
                                onOpenReminders = onOpenReminders,
                                onOpenTools = onOpenTools,
                                onOpenMemory = onOpenMemory,
                                onOpenKnowledge = onOpenKnowledge,
                                onOpenSkills = onOpenSkills,
                                onOpenIdeaLab = onOpenIdeaLab,
                                onToggleMotionPanel = onToggleMotionPanel,
                                onToggleSleep = onToggleSleep,
                                onPopOutClick = onPopOutClick,
                                onOpenSettings = onOpenSettings,
                                modifier = Modifier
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
                            if (state.liveCamera.isActive || (state.focusTimer.hasActiveSession && !state.showFocusPanel)) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 12.dp, top = 62.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.liveCamera.isActive) {
                                        YunaLiveCameraPreview(
                                            lensFacing = state.liveCamera.lensFacing,
                                            onFlipCamera = onFlipLiveCamera,
                                            onAskCameraView = onAskAboutCamera,
                                            onStopCamera = onStopLiveCamera
                                        )
                                    }
                                    if (state.focusTimer.hasActiveSession && !state.showFocusPanel) {
                                        YunaFocusStatusPill(
                                            timer = state.focusTimer,
                                            onClick = onToggleFocusPanel
                                        )
                                    }
                                }
                            }
                        }

                        YunaChatPanel(
                            state = state,
                            showCollapseHandle = true,
                            onToggleExpand = onToggleChatExpanded,
                            onDragPanelDeltaPx = { deltaPx ->
                                onAdjustChatPanelFraction(-deltaPx / totalPhoneHeightPx)
                            },
                            onUserTyping = onUserTyping,
                            onSelectMode = onSelectMode,
                            onSendMessage = onSendMessage,
                            onScreenShareClick = onScreenShareClick,
                            onStopScreenShare = onStopScreenShare,
                            onAskAboutScreen = onAskAboutScreen,
                            onStartWatchWithMe = onStartWatchWithMe,
                            onPauseResumeWatch = onPauseResumeWatch,
                            onToggleWatchMute = onToggleWatchMute,
                            onReconnectWatch = onReconnectWatch,
                            onStopWatch = onStopWatch,
                            onTogglePlusMenu = onTogglePlusMenu,
                            onStartFrontCamera = onStartFrontCamera,
                            onStartBackCamera = onStartBackCamera,
                            onFlipLiveCamera = onFlipLiveCamera,
                            onAskAboutCamera = onAskAboutCamera,
                            onStopLiveCamera = onStopLiveCamera,
                            onPickPhoto = onPickPhoto,
                            onPickAnyFile = onPickAnyFile,
                            onOpenKnowledge = onOpenKnowledge,
                            onOpenTools = onOpenTools,
                            onOpenStreamingStudio = studioActions.onOpenStreamingStudio,
                            onOpenMusicStudio = studioActions.onOpenMusicStudio,
                            onClearAttachment = onClearAttachment,
                            onSaveAttachmentToKnowledge = onSaveAttachmentToKnowledge,
                            onSaveMemorySuggestion = onSaveMemorySuggestion,
                            onDismissMemorySuggestion = onDismissMemorySuggestion,
                            onLaunchGame = onLaunchGame,
                            onAnswerTrivia = onAnswerTrivia,
                            onNextTrivia = onNextTrivia,
                            onRestartGame = onRestartGame,
                            onSubmitWordChain = onSubmitWordChain,
                            onHintWordChain = onHintWordChain,
                            onAskTwentyQuestions = onAskTwentyQuestions,
                            onCloseGame = onCloseGame,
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
            // Collapsible Motion Test Panel docked cleanly at bottom so Yuna remains visible above
            if (state.showMotionPanel) {
                YunaMotionTestPanel(
                    vrmState = state.vrmState,
                    onToggleVrmMode = onToggleVrmMode,
                    onPlayMotion = onPlayMotion,
                    onSelectUploadSlot = onSelectUploadSlot,
                    onPickVrmModel = onPickVrmModel,
                    onPickAnimationFile = onPickAnimationFile,
                    onClose = onCloseMotionPanel,
                    previewAnimationSet = state.previewAnimationSet,
                    onPreviewAnimationSet = onPreviewAnimationSet,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
            if (state.showFocusPanel) {
                YunaFocusTimerCard(
                    timer = state.focusTimer,
                    onSelectMinutes = onSelectFocusMinutes,
                    onToggleStartPause = onToggleFocusStartPause,
                    onReset = onResetFocusTimer,
                    onClose = onCloseFocusPanel,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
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
                            onClick = onDismissReminderAlert,
                            modifier = Modifier.testTag("reminder_alert_dismiss")
                        ) {
                            Text(stringResource(R.string.reminder_dismiss))
                        }
                    }
                }
            }
        }
    }

    if (state.showSettings) {
        YunaSettingsSheet(
            state = state,
            onDismiss = onCloseSettings,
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
            onToggleWakeWord = onToggleWakeWord,
            onWakeWordSensitivityChange = onWakeWordSensitivityChange,
            onToggleWakeWordLowBattery = onToggleWakeWordLowBattery,
            onImportVoskModel = onImportVoskModel,
            onOpenAppSettings = onOpenAppSettings,
            onToggleFloatingOverlay = onPopOutClick,
            onOverlaySizeChange = onOverlaySizeChange,
            onOverlayOpacityChange = onOverlayOpacityChange,
            onCalmModeChange = onCalmModeChange,
            onClimbObjectsChange = onClimbObjectsChange,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onClearChat = onClearChat,
            onForgetMe = onForgetMe,
            onOpenHandsMode = onOpenHandsMode,
            onToggleUse2dYuna = onToggleUse2dYuna,
            updateActions = updateActions
        )
    }

    if (state.showAiModelsScreen) {
        YunaAiModelsScreen(
            aiModels = state.aiModels,
            onClose = onCloseAiModels,
            onSelectQuickProvider = onSelectQuickProvider,
            onSelectHardProvider = onSelectHardProvider,
            onUpdateModelName = onUpdateProviderModelName,
            onUpdateBaseUrl = onUpdateProviderBaseUrl,
            onSaveApiKey = onSaveProviderApiKey,
            onDeleteApiKey = onDeleteProviderApiKey,
            onLoadModels = onLoadProviderModels,
            onTestConnection = onTestProviderConnection,
            onImportOnDeviceModel = onImportOnDeviceModel,
            onLoadAndTestOnDeviceModel = onLoadAndTestOnDeviceModel,
            onUnloadOnDeviceModel = onUnloadOnDeviceModel,
            onDeleteOnDeviceModel = onDeleteOnDeviceModel,
            onSelectBrainMode = onSelectBrainMode,
            onTogglePrivateMode = onTogglePrivateMode
        )
    }

    if (state.showVoiceScreen) {
        YunaVoiceScreen(
            voiceSettings = state.voiceSettings,
            onClose = onCloseVoice,
            onSelectVoice = onSelectVoiceProfile,
            onPreviewVoice = onPreviewVoiceProfile,
            onStopPreview = onStopVoicePreview,
            onDeleteVoice = onDeleteVoiceProfile,
            onRestoreHiddenVoices = onRestoreHiddenVoices,
            onSelectPhoneEngine = onSelectPhoneTtsEngine,
            onDownloadMorePhoneVoices = onDownloadMorePhoneVoices,
            onRefreshPhoneVoices = onRefreshPhoneVoices,
            onSpeedChange = onVoiceSpeedChange,
            onPitchChange = onVoicePitchChange,
            onStylePromptChange = onVoiceStyleChange,
            onSaveElevenLabsKey = onSaveElevenLabsKey,
            onDeleteElevenLabsKey = onDeleteElevenLabsKey,
            onSaveCustomElevenVoice = onSaveCustomElevenVoice,
            onImportPiperFolder = onImportPiperFolder,
            onImportPiperZip = onImportPiperZip,
            onDismissFallbackNotice = onDismissVoiceFallbackNotice,
            privateModeEnabled = state.aiModels.privateModeEnabled
        )
    }

    state.pendingGeminiOffer?.let { prompt ->
        GeminiFallbackDialog(
            prompt = prompt,
            onUseGemini = onAcceptGeminiFallback,
            onCancel = onDismissGeminiFallback
        )
    }

    state.pendingOnlineSendPrompt?.let { prompt ->
        OnlineSendConfirmDialog(
            prompt = prompt,
            onSendOnline = onAcceptSendOnline,
            onKeepOnDevice = onKeepOnDevice,
            onCancel = onDismissOnlineSendPrompt
        )
    }

    if (state.watchWithMe.pendingSavePrompt) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDiscardWatchNotes,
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
                    onClick = onApproveWatchNotesSave,
                    modifier = Modifier.testTag("watch_save_notes_confirm_button")
                ) {
                    Text(stringResource(R.string.watch_save_notes_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDiscardWatchNotes,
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
            onSelectOutfit = onSelectOutfit,
            onDismiss = onCloseOutfitPicker
        )
    }

    if (state.showMoodSheet) {
        YunaMoodCheckInSheet(
            moodState = state.moodCheckIn,
            onSelectMood = onCheckInMood,
            onDismiss = onCloseMoodSheet
        )
    }

    if (state.showRemindersSheet) {
        YunaReminderSheet(
            reminders = state.reminders,
            onAddReminder = onAddReminder,
            onToggleReminder = onToggleReminder,
            onDeleteReminder = onDeleteReminder,
            onDismiss = onCloseReminders
        )
    }

    if (state.showOutreachSheet) {
        YunaOutreachSheet(
            leads = state.outreachLeads,
            activeDraft = state.activeEmailDraft,
            onAddLead = onAddOutreachLead,
            onCycleStage = onCycleLeadStage,
            onScheduleFollowUp = onScheduleLeadFollowUp,
            onOpenDraft = onOpenEmailDraft,
            onUpdateDraft = onUpdateEmailDraft,
            onPolishDraftWithAi = onPolishEmailDraftAi,
            onCopyDraft = onCopyEmailDraft,
            onApproveAndSendDraft = onApproveEmailDraft,
            onDismissDraft = onDismissEmailDraft,
            onDeleteLead = onDeleteOutreachLead,
            onDismiss = onCloseOutreach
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
            onRefreshWeather = onRefreshWeather,
            onAddTask = onAddDailyTask,
            onToggleTask = onToggleDailyTask,
            onDeleteTask = onDeleteDailyTask,
            onSpeakBriefing = onSpeakMorningBriefing,
            onDismiss = onCloseMorningBriefing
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
            onSaveConnector = onSaveConnector,
            onToggleConnector = onToggleConnector,
            onTestConnector = onTestConnector,
            onRunConnectorTool = onRunConnectorTool,
            onDeleteConnector = onDeleteConnector,
            onToggleIncludeWebConnectors = onToggleIncludeWebConnectors,
            onCreateCalendarEvent = onCreateCalendarEvent,
            onOpenApp = onOpenAppTool,
            onNavigate = onNavigateTool,
            onOpenGoogleMaps = studioActions.onOpenGoogleMapsTool,
            onPrepareCall = onPrepareCallTool,
            onPrepareEmail = onPrepareEmailTool,
            onPrepareSms = onPrepareSmsTool,
            onWebSearch = onWebSearch,
            onGoogleSearch = studioActions.onGoogleSearch,
            onGoogleMapsSearch = studioActions.onGoogleMapsSearch,
            onOpenSourceUrl = onOpenSourceUrl,
            onClearActionLog = onClearActionLog,
            onDismiss = onCloseTools
        )
    }

    if (state.showStreamingStudio) {
        YunaStreamingStudioSheet(
            state = state.streaming,
            onStartStream = studioActions.onStartStream,
            onStopStream = studioActions.onStopStream,
            onDismiss = studioActions.onCloseStreamingStudio
        )
    }

    if (state.showMusicStudio) {
        YunaMusicStudioSheet(
            state = state.musicStudio,
            onSelectGenre = studioActions.onSelectMusicGenre,
            onPlayMusic = studioActions.onPlayMusic,
            onStopMusic = studioActions.onStopMusic,
            onGenerateAiTheme = studioActions.onGenerateAiMusicTheme,
            onDismiss = studioActions.onCloseMusicStudio
        )
    }

    if (state.showMemoryScreen) {
        YunaMemoryScreen(
            records = state.memoryRecords,
            onAddMemory = onAddMemoryRecord,
            onEditMemory = onEditMemoryRecord,
            onDeleteMemory = onDeleteMemoryRecord,
            onDismiss = onCloseMemory
        )
    }

    if (state.showKnowledgeScreen) {
        YunaKnowledgeScreen(
            docs = state.knowledgeDocs,
            onImportDocument = onImportKnowledgeDocument,
            onSearchChunks = onSearchKnowledgeChunks,
            onDeleteDocument = onDeleteKnowledgeDocument,
            onDismiss = onCloseKnowledge
        )
    }

    if (state.showSkillsScreen) {
        YunaSkillsScreen(
            skills = state.skills,
            onProposeSkill = onProposeSkill,
            onImportSkillFile = onImportSkillFile,
            onToggleSkillEnabled = onToggleSkillEnabled,
            onDeleteSkill = onDeleteSkill,
            onRunSkill = onRunSkill,
            onDismiss = onCloseSkills
        )
    }

    if (state.showIdeaLabScreen) {
        YunaIdeaLabScreen(
            ideaState = state.ideaLab,
            isPrivateOrOffline = state.aiModels.privateModeEnabled ||
                state.aiModels.brainMode == AiBrainMode.OFFLINE,
            onResearchQuery = onResearchIdeaLab,
            onApproveSaveSkill = onApproveIdeaLabSkill,
            onCopyAiStudioPrompt = onCopyIdeaLabPrompt,
            onOpenSourceUrl = onOpenSourceUrl,
            onDismiss = onCloseIdeaLab
        )
    }

    state.pendingSkillProposal?.let { proposal ->
        SkillApprovalDialog(
            proposal = proposal,
            onApproveSave = onApprovePendingSkill,
            onReject = onRejectPendingSkill
        )
    }

    state.pendingConnectorCall?.let { prompt ->
        ConnectorApprovalDialog(
            prompt = prompt,
            onAllow = onApproveConnectorCall,
            onDeny = onDenyConnectorCall
        )
    }

    if (state.appUpdate.showUpdateDialog && state.appUpdate.availableRelease != null) {
        YunaUpdateDialog(
            updateState = state.appUpdate,
            actions = updateActions
        )
    }

    if (state.showHandsModeSheet) {
        YunaHandsModeSheet(
            handsState = state.handsMode,
            actions = handsModeActions,
            onDismiss = onCloseHandsMode
        )
    }
}

@Composable
private fun YunaTopBar(
    state: YunaUiState,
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
        // Brand & active mode badge (right-side controls live in the 3-button dock & More menu)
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
