package com.example.ui

import androidx.compose.runtime.Immutable
import com.example.game.YunaGameType
import com.example.knowledge.KnowledgeChunkHit
import com.example.model.AiBrainMode
import com.example.model.AiProvider
import com.example.model.AvatarMaskBackdrop
import com.example.model.AvatarMaskExpression
import com.example.model.AvatarMaskPersona
import com.example.model.CallAssistantMode
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.model.ConnectorToolCardData
import com.example.model.BreakActivity
import com.example.model.DailyMood
import com.example.model.FocusPhase
import com.example.model.InboxDraftChannel
import com.example.model.InboxDraftItem
import com.example.model.LifeGoalArea
import com.example.model.MainTab
import com.example.model.MusicGenre
import com.example.model.OutreachEmailDraft
import com.example.model.OutreachLead
import com.example.model.PreparedToolDraft
import com.example.model.StreamCaptureSource
import com.example.model.StreamOrientationMode
import com.example.model.StreamSocialPlatform
import com.example.model.UserVoiceProfile
import com.example.model.VoiceProfile
import com.example.model.YunaAccessory
import com.example.model.YunaAnimationSet
import com.example.model.YunaConnector
import com.example.model.YunaExpression
import com.example.model.YunaMode
import com.example.model.YunaMotion
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import com.example.model.AegisConfig
import com.example.model.AgentRole
import com.example.model.YunaSkill
import com.example.model.YunaTouchZone
import com.example.ui.components.HandsModeActions
import com.example.ui.components.YunaUpdateActions

@Immutable
data class YunaAvatarActions(
    val onTapYuna: () -> Unit = {},
    val onHeadPat: () -> Unit = {},
    val onBodyTap: () -> Unit = {},
    val onTouchZone: ((YunaTouchZone) -> Unit)? = null,
    val onDragChanged: (Boolean) -> Unit = {},
    val onToggleSleep: () -> Unit = {},
    val onOpenOutfitPicker: () -> Unit = {},
    val onCloseOutfitPicker: () -> Unit = {},
    val onSelectOutfit: (YunaOutfit) -> Unit = {},
    val onCycleOutfit: () -> Unit = {},
    val onSelectRoom: (YunaRoom) -> Unit = {},
    val onCycleRoom: () -> Unit = {},
    val onStagePropTapped: () -> Unit = {},
    val onToggleAutoWalk: (Boolean) -> Unit = {},
    val onToggleDanceToMusic: (Boolean) -> Unit = {},
    val onToggleChibiMode: (Boolean) -> Unit = {},
    val onToggleNightGlow: (Boolean) -> Unit = {},
    val onTogglePillow: (Boolean) -> Unit = {},
    val onSelectAccessory: (YunaAccessory) -> Unit = {},
    val onCycleAvatarSize: () -> Unit = {},
    val onSetYunaHidden: (Boolean) -> Unit = {},
    val onToggleMotionPanel: () -> Unit = {},
    val onCloseMotionPanel: () -> Unit = {},
    val onToggleVrmMode: (Boolean) -> Unit = {},
    val onPlayMotion: (YunaMotion) -> Unit = {},
    val onSelectUploadSlot: (YunaMotion) -> Unit = {},
    val onPickVrmModel: () -> Unit = {},
    val onPickAnimationFile: () -> Unit = {},
    val onCommandDispatched: (Long) -> Unit = {},
    val onVrmStatusJson: (String) -> Unit = {},
    val onPreviewAnimationSet: (YunaAnimationSet?) -> Unit = {}
)

@Immutable
data class YunaChatActions(
    val onToggleChatExpanded: () -> Unit = {},
    val onAdjustChatPanelFraction: (Float) -> Unit = {},
    val onUserTyping: () -> Unit = {},
    val onLaunchGame: (YunaGameType) -> Unit = {},
    val onAnswerTrivia: (Int) -> Unit = {},
    val onNextTrivia: () -> Unit = {},
    val onRestartGame: (YunaGameType) -> Unit = {},
    val onSubmitWordChain: (String) -> Unit = {},
    val onHintWordChain: () -> Unit = {},
    val onAskTwentyQuestions: (String) -> Unit = {},
    val onCloseGame: () -> Unit = {},
    val onToggleHandsFree: () -> Unit = {},
    val onSelectMode: (YunaMode) -> Unit = {},
    val onSendMessage: (String) -> Unit = {},
    val onMicClick: () -> Unit = {},
    val onScreenShareClick: () -> Unit = {},
    val onStopScreenShare: () -> Unit = {},
    val onAskAboutScreen: () -> Unit = {},
    val onStartWatchWithMe: () -> Unit = {},
    val onPauseResumeWatch: () -> Unit = {},
    val onToggleWatchMute: () -> Unit = {},
    val onReconnectWatch: () -> Unit = {},
    val onStopWatch: () -> Unit = {},
    val onApproveWatchNotesSave: () -> Unit = {},
    val onDiscardWatchNotes: () -> Unit = {},
    val onSaveMemorySuggestion: (String) -> Unit = {},
    val onDismissMemorySuggestion: (String) -> Unit = {},
    val onClearChat: () -> Unit = {},
    val onToggleChattyMode: (Boolean) -> Unit = {},
    val onTogglePlusMenu: () -> Unit = {},
    val onStartFrontCamera: () -> Unit = {},
    val onStartBackCamera: () -> Unit = {},
    val onFlipLiveCamera: () -> Unit = {},
    val onAskAboutCamera: () -> Unit = {},
    val onStopLiveCamera: () -> Unit = {},
    val onToggleContinuousAwareness: (Boolean) -> Unit = {},
    val onToggleProactiveVoiceCommentary: (Boolean) -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onPickAnyFile: () -> Unit = {},
    val onClearAttachment: () -> Unit = {},
    val onSaveAttachmentToKnowledge: () -> Unit = {},
    val onRetryConnectorTool: (ConnectorToolCardData) -> Unit = {},
    val onAskAssistContext: (String) -> Unit = {},
    val onDismissAssistContext: () -> Unit = {}
)

@Immutable
data class YunaSettingsActions(
    val onOpenMoodSheet: () -> Unit = {},
    val onCloseMoodSheet: () -> Unit = {},
    val onCheckInMood: (DailyMood) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCloseSettings: () -> Unit = {},
    val onPopOutClick: () -> Unit = {},
    val onVoiceCutenessChange: (Float) -> Unit = {},
    val onPreviewVoice: (YunaExpression) -> Unit = {},
    val onPickSyncFolder: () -> Unit = {},
    val onSyncNow: () -> Unit = {},
    val onRestoreFromFolder: () -> Unit = {},
    val onDisconnectSyncFolder: () -> Unit = {},
    val onToggleFocusPanel: () -> Unit = {},
    val onCloseFocusPanel: () -> Unit = {},
    val onSelectFocusMinutes: (Int, FocusPhase) -> Unit = { _, _ -> },
    val onSelectPomodoroPreset: (Int, Int, Int) -> Unit = { _, _, _ -> },
    val onUpdateStudyGoal: (String) -> Unit = {},
    val onSkipFocusPhase: () -> Unit = {},
    val onSelectBreakActivity: (BreakActivity) -> Unit = {},
    val onTogglePomodoroVoiceCoach: (Boolean) -> Unit = {},
    val onTogglePomodoroAutoAdvance: (Boolean) -> Unit = {},
    val onTriggerPomodoroCheer: () -> Unit = {},
    val onDismissPomodoroCelebration: () -> Unit = {},
    val onSelectPomodoroDailyGoal: (Int) -> Unit = {},
    val onTogglePomodoroHistory: () -> Unit = {},
    val onClearPomodoroHistory: () -> Unit = {},
    val onToggleFocusStartPause: () -> Unit = {},
    val onResetFocusTimer: () -> Unit = {},
    val onOpenReminders: () -> Unit = {},
    val onCloseReminders: () -> Unit = {},
    val onAddReminder: (String, Int, Boolean) -> Unit = { _, _, _ -> },
    val onToggleReminder: (String, Boolean) -> Unit = { _, _ -> },
    val onDeleteReminder: (String) -> Unit = {},
    val onDismissReminderAlert: () -> Unit = {},
    val onSaveMemory: (String, String) -> Unit = { _, _ -> },
    val onToggleDarkMode: (Boolean) -> Unit = {},
    val onToggleVoiceReplies: (Boolean) -> Unit = {},
    val onAddWidgetClick: () -> Unit = {},
    val onForgetMe: () -> Unit = {},
    val onSnackShown: () -> Unit = {},
    val onSnackAction: () -> Unit = {},
    val onRecordDockToolUse: (String) -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onOverlaySizeChange: (Float) -> Unit = {},
    val onOverlayOpacityChange: (Float) -> Unit = {},
    val onBubbleDurationChange: (Int) -> Unit = {},
    val onBubbleOpacityChange: (Float) -> Unit = {},
    val onToggleBallPinnedShortcut: (String) -> Unit = {},
    val onCalmModeChange: (Boolean) -> Unit = {},
    val onClimbObjectsChange: (Boolean) -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onOpenHandsMode: () -> Unit = {},
    val onCloseHandsMode: () -> Unit = {},
    val onToggleUse2dYuna: (Boolean) -> Unit = {},
    val onSelectMainTab: (MainTab) -> Unit = {},
    val onOpenDigitalAssistantSettings: () -> Unit = {},
    val handsModeActions: HandsModeActions = HandsModeActions(),
    val updateActions: YunaUpdateActions = YunaUpdateActions()
)

@Immutable
data class YunaAiActions(
    val onOpenAiModels: () -> Unit = {},
    val onCloseAiModels: () -> Unit = {},
    val onOpenVoice: () -> Unit = {},
    val onCloseVoice: () -> Unit = {},
    val onSelectVoiceProfile: (VoiceProfile) -> Unit = {},
    val onPreviewVoiceProfile: (VoiceProfile) -> Unit = {},
    val onStopVoicePreview: () -> Unit = {},
    val onDeleteVoiceProfile: (VoiceProfile) -> Unit = {},
    val onRestoreHiddenVoices: () -> Unit = {},
    val onSelectPhoneTtsEngine: (String) -> Unit = {},
    val onDownloadMorePhoneVoices: () -> Unit = {},
    val onRefreshPhoneVoices: () -> Unit = {},
    val onVoiceSpeedChange: (Float) -> Unit = {},
    val onVoicePitchChange: (Float) -> Unit = {},
    val onVoiceStyleChange: (String) -> Unit = {},
    val onSaveElevenLabsKey: (String) -> Unit = {},
    val onDeleteElevenLabsKey: () -> Unit = {},
    val onSaveCustomElevenVoice: (String, String) -> Unit = { _, _ -> },
    val onImportPiperFolder: () -> Unit = {},
    val onImportPiperZip: () -> Unit = {},
    val onDismissVoiceFallbackNotice: () -> Unit = {},
    val onRunOfflineVoiceTest: () -> Unit = {},
    val onSelectQuickProvider: (AiProvider) -> Unit = {},
    val onSelectHardProvider: (AiProvider) -> Unit = {},
    val onUpdateProviderModelName: (AiProvider, String) -> Unit = { _, _ -> },
    val onUpdateProviderBaseUrl: (AiProvider, String) -> Unit = { _, _ -> },
    val onSaveProviderApiKey: (AiProvider, String) -> Unit = { _, _ -> },
    val onDeleteProviderApiKey: (AiProvider) -> Unit = {},
    val onLoadProviderModels: (AiProvider, String?) -> Unit = { _, _ -> },
    val onTestProviderConnection: (AiProvider, String?) -> Unit = { _, _ -> },
    val onAcceptGeminiFallback: () -> Unit = {},
    val onDismissGeminiFallback: () -> Unit = {},
    val onImportOnDeviceModel: () -> Unit = {},
    val onDownloadCatalogModel: (String, String?) -> Unit = { _, _ -> },
    val onCancelOnDeviceDownload: () -> Unit = {},
    val onPauseOnDeviceDownload: () -> Unit = onCancelOnDeviceDownload,
    val onDiscardOnDevicePartial: (String) -> Unit = {},
    val onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    val onLoadAndTestOnDeviceModel: () -> Unit = {},
    val onUnloadOnDeviceModel: () -> Unit = {},
    val onDeleteOnDeviceModel: () -> Unit = {},
    val onAcceptSendOnline: () -> Unit = {},
    val onKeepOnDevice: () -> Unit = {},
    val onDismissOnlineSendPrompt: () -> Unit = {},
    val onSelectBrainMode: (AiBrainMode) -> Unit = {},
    val onTogglePrivateMode: (Boolean) -> Unit = {},
    val onToggleWakeWord: (Boolean) -> Unit = {},
    val onWakeWordSensitivityChange: (Float) -> Unit = {},
    val onToggleWakeWordLowBattery: (Boolean) -> Unit = {},
    val onImportVoskModel: () -> Unit = {},
    val callAndCloneActions: CallAndVoiceCloneActions = CallAndVoiceCloneActions()
)

@Immutable
data class CallAndVoiceCloneActions(
    val onOpenCallAssistant: () -> Unit = {},
    val onCloseCallAssistant: () -> Unit = {},
    val onRequestScreeningRole: () -> Unit = {},
    val onRequestCallPermissions: () -> Unit = {},
    val onToggleCallEnabled: (Boolean) -> Unit = {},
    val onSelectCallMode: (CallAssistantMode) -> Unit = {},
    val onToggleCallAutoAnswer: (Boolean) -> Unit = {},
    val onToggleCallSpeakerphone: (Boolean) -> Unit = {},
    val onToggleCallAutoLanguage: (Boolean) -> Unit = {},
    val onSelectCallLanguage: (String) -> Unit = {},
    val onUpdateCallGreeting: (String) -> Unit = {},
    val onUpdateCallSmsTemplate: (String) -> Unit = {},
    val onTestCallGreeting: (String) -> Unit = {},
    val onClearCallLogs: () -> Unit = {},
    val onPlaceSocialCall: (CallPlatform, String, String, String) -> Unit = { _, _, _, _ -> },
    val onExportCallJournal: () -> Unit = {},
    val onShareCallJournal: () -> Unit = {},
    val onSavePersonProfile: (CallerPersonProfile) -> Unit = {},
    val onDeletePersonProfile: (String) -> Unit = {},
    val onUpdateCallEntryDetails: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    val onStartCallMemo: (String) -> Unit = {},
    val onStopCallMemo: () -> Unit = {},
    val onPlayCallMemo: (String) -> Unit = {},
    val onDictateCallMemo: ((String) -> Unit) -> Unit = {},
    val onCancelMemoDictation: () -> Unit = {},
    val onLogCallMemoOnly: (CallPlatform, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    val onToggleVoiceAutoLanguage: (Boolean) -> Unit = {},
    val onSelectVoicePreferredLanguage: (String) -> Unit = {},
    val onStartRecordVoiceSample: (String, Boolean) -> Unit = { _, _ -> },
    val onStopRecordVoiceSample: (String, Boolean) -> Unit = { _, _ -> },
    val onImportVoiceSample: (String, Boolean) -> Unit = { _, _ -> },
    val onCloneVoiceOnline: (UserVoiceProfile) -> Unit = {},
    val onPlayVoiceSample: (UserVoiceProfile) -> Unit = {},
    val onDeleteUserVoice: (UserVoiceProfile) -> Unit = {}
)

@Immutable
data class YunaLibraryActions(
    val onOpenMemory: () -> Unit = {},
    val onCloseMemory: () -> Unit = {},
    val onAddMemoryRecord: (String, String) -> Unit = { _, _ -> },
    val onEditMemoryRecord: (String, String, String) -> Unit = { _, _, _ -> },
    val onDeleteMemoryRecord: (String) -> Unit = {},
    val onExportMemoryBackup: () -> String = { "[]" },
    val onImportMemoryBackup: (String) -> Int = { 0 },
    val onOpenKnowledge: () -> Unit = {},
    val onCloseKnowledge: () -> Unit = {},
    val onImportKnowledgeDocument: () -> Unit = {},
    val onSearchKnowledgeChunks: (String) -> List<KnowledgeChunkHit> = { emptyList() },
    val onDeleteKnowledgeDocument: (String) -> Unit = {},
    val onOpenSkills: () -> Unit = {},
    val onCloseSkills: () -> Unit = {},
    val onProposeSkill: (YunaSkill, Boolean) -> Unit = { _, _ -> },
    val onImportSkillFile: () -> Unit = {},
    val onApprovePendingSkill: () -> Unit = {},
    val onRejectPendingSkill: () -> Unit = {},
    val onToggleSkillEnabled: (String, Boolean) -> Unit = { _, _ -> },
    val onDeleteSkill: (String) -> Unit = {},
    val onRunSkill: (YunaSkill) -> Unit = {},
    val onOpenIdeaLab: () -> Unit = {},
    val onCloseIdeaLab: () -> Unit = {},
    val onResearchIdeaLab: (String) -> Unit = {},
    val onApproveIdeaLabSkill: (YunaSkill) -> Unit = {},
    val onCopyIdeaLabPrompt: (String) -> Unit = {},
    val onAddLifeGoal: (String, LifeGoalArea, String) -> Unit = { _, _, _ -> },
    val onUpdateLifeGoalProgress: (String, Int) -> Unit = { _, _ -> },
    val onToggleLifeGoalActive: (String, Boolean) -> Unit = { _, _ -> },
    val onDeleteLifeGoal: (String) -> Unit = {},
    val onSaveInboxDraft: (InboxDraftChannel, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    val onSendInboxDraft: (InboxDraftItem) -> Unit = {},
    val onDeleteInboxDraft: (String) -> Unit = {},
    val onInstallMultiAgentSkill: () -> Unit = {},
    val onInstallCreatorSkills: () -> Unit = {}
)

@Immutable
data class YunaStudioActions(
    val onOpenMorningBriefing: () -> Unit = {},
    val onCloseMorningBriefing: () -> Unit = {},
    val onRefreshWeather: (String) -> Unit = {},
    val onAddDailyTask: (String) -> Unit = {},
    val onToggleDailyTask: (String) -> Unit = {},
    val onDeleteDailyTask: (String) -> Unit = {},
    val onSpeakMorningBriefing: () -> Unit = {},
    val onOpenOutreach: () -> Unit = {},
    val onCloseOutreach: () -> Unit = {},
    val onAddOutreachLead: (String, String, String, String, String, Int) -> Unit = { _, _, _, _, _, _ -> },
    val onCycleLeadStage: (String) -> Unit = {},
    val onScheduleLeadFollowUp: (String, Int) -> Unit = { _, _ -> },
    val onOpenEmailDraft: (OutreachLead) -> Unit = {},
    val onUpdateEmailDraft: (String, String, String) -> Unit = { _, _, _ -> },
    val onPolishEmailDraftAi: () -> Unit = {},
    val onCopyEmailDraft: (OutreachEmailDraft) -> Unit = {},
    val onApproveEmailDraft: (OutreachEmailDraft) -> Unit = {},
    val onDismissEmailDraft: () -> Unit = {},
    val onDeleteOutreachLead: (String) -> Unit = {},
    val onOpenStreamingStudio: () -> Unit = {},
    val onCloseStreamingStudio: () -> Unit = {},
    val onSelectStreamPlatform: (StreamSocialPlatform) -> Unit = {},
    val onToggleStreamDestination: (StreamSocialPlatform, Boolean) -> Unit = { _, _ -> },
    val onSaveStreamDestinationConfig: (StreamSocialPlatform, String, String) -> Unit = { _, _, _ -> },
    val onTestStreamDestination: (StreamSocialPlatform, String, String) -> Unit = { _, _, _ -> },
    val onSelectStreamCaptureSource: (StreamCaptureSource) -> Unit = {},
    val onSelectStreamOrientation: (StreamOrientationMode) -> Unit = {},
    val onOpenSocialLiveApp: (StreamSocialPlatform) -> Unit = {},
    val onOpenSocialDashboard: (StreamSocialPlatform) -> Unit = {},
    val onConnectTwitchChat: (String) -> Unit = {},
    val onDisconnectTwitchChat: () -> Unit = {},
    val onStartStream: (String, String, String, Int, Boolean, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    val onStopStream: () -> Unit = {},
    val onToggleStreamingOverlay: (Boolean) -> Unit = {},
    val onToggleGameCoachTips: (Boolean) -> Unit = {},
    val onRequestNextCoachTip: () -> Unit = {},
    val onDismissStreamAlert: () -> Unit = {},
    val onTriggerTestStreamAlert: () -> Unit = {},
    val onToggleStreamingMic: () -> Unit = {},
    val onToggleAvatarMask: (Boolean) -> Unit = {},
    val onSelectAvatarPersona: (AvatarMaskPersona) -> Unit = {},
    val onSelectAvatarBackdrop: (AvatarMaskBackdrop) -> Unit = {},
    val onSelectAvatarExpression: (AvatarMaskExpression) -> Unit = {},
    val onToggleAvatarFaceTracking: (Boolean) -> Unit = {},
    val onOpenAvatarStage: () -> Unit = {},
    val onCloseAvatarStage: () -> Unit = {},
    val onPinFloatingAvatarForCall: () -> Unit = {},
    val onOpenMusicStudio: () -> Unit = {},
    val onCloseMusicStudio: () -> Unit = {},
    val onSelectMusicGenre: (MusicGenre) -> Unit = {},
    val onPlayMusic: () -> Unit = {},
    val onStopMusic: () -> Unit = {},
    val onGenerateAiMusicTheme: (String) -> Unit = {},
    val onToggleAdaptiveMusic: (Boolean) -> Unit = {},
    val onMusicVolumeChange: (Float) -> Unit = {}
)

@Immutable
data class YunaToolsActions(
    val onOpenTools: () -> Unit = {},
    val onCloseTools: () -> Unit = {},
    val onCreateCalendarEvent: (PreparedToolDraft.CalendarEvent) -> Unit = {},
    val onOpenAppTool: (String) -> Unit = {},
    val onNavigateTool: (String) -> Unit = {},
    val onPrepareCallTool: (String) -> Unit = {},
    val onPrepareEmailTool: (PreparedToolDraft.Email) -> Unit = {},
    val onPrepareSmsTool: (PreparedToolDraft.Sms) -> Unit = {},
    val onWebSearch: (String) -> Unit = {},
    val onGoogleSearch: (String) -> Unit = {},
    val onGoogleMapsSearch: (String) -> Unit = {},
    val onOpenGoogleMapsTool: (String) -> Unit = {},
    val onOpenSourceUrl: (String) -> Unit = {},
    val onClearActionLog: () -> Unit = {},
    val onSaveConnector: (YunaConnector, String?, Boolean) -> Unit = { _, _, _ -> },
    val onToggleConnector: (String, Boolean) -> Unit = { _, _ -> },
    val onTestConnector: (String) -> Unit = {},
    val onRunConnectorTool: (String, String, String) -> Unit = { _, _, _ -> },
    val onDeleteConnector: (String) -> Unit = {},
    val onToggleIncludeWebConnectors: (Boolean) -> Unit = {},
    val onApproveConnectorCall: () -> Unit = {},
    val onDenyConnectorCall: () -> Unit = {},
    val onOpenConnectorDiagnostics: () -> Unit = {},
    val onCloseConnectorDiagnostics: () -> Unit = {},
    val onRunConnectorDiagnostic: (String, String?, String) -> Unit = { _, _, _ -> },
    val onRunAllConnectorDiagnostics: () -> Unit = {},
    val onOpenMultiAgentSheet: () -> Unit = {},
    val onCloseMultiAgentSheet: () -> Unit = {},
    val onLaunchMultiAgentSwarm: (String, Set<AgentRole>) -> Unit = { _, _ -> },
    val onCancelMultiAgentSwarm: () -> Unit = {},
    val onUpdateAegisConfig: ((AegisConfig) -> AegisConfig) -> Unit = {},
    val onRunAegisSelfCheck: () -> Unit = {}
)

@Immutable
data class YunaScreenActions(
    val avatar: YunaAvatarActions = YunaAvatarActions(),
    val chat: YunaChatActions = YunaChatActions(),
    val settings: YunaSettingsActions = YunaSettingsActions(),
    val ai: YunaAiActions = YunaAiActions(),
    val library: YunaLibraryActions = YunaLibraryActions(),
    val studio: YunaStudioActions = YunaStudioActions(),
    val tools: YunaToolsActions = YunaToolsActions()
)
