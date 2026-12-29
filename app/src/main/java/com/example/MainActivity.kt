package com.example

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppUpdateClient
import com.example.data.configureAppCheck
import com.example.game.YunaGameType
import com.example.knowledge.KnowledgeChunkHit
import com.example.model.AiBrainMode
import com.example.model.AiProvider
import com.example.model.CameraLensFacing
import com.example.model.DailyMood
import com.example.model.FocusPhase
import com.example.model.OutreachEmailDraft
import com.example.model.OutreachLead
import com.example.model.PreparedToolDraft
import com.example.model.VoiceProfile
import com.example.model.YunaAccessory
import com.example.model.YunaAnimationSet
import com.example.model.YunaConnector
import com.example.model.MusicGenre
import com.example.model.YunaExpression
import com.example.model.YunaMode
import com.example.model.YunaMotion
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import com.example.model.YunaSkill
import com.example.model.YunaTouchZone
import com.example.model.YunaUiState
import com.example.service.FloatingYunaService
import com.example.service.FloatingYunaStateHolder
import com.example.service.ScreenFrameHolder
import com.example.ui.YunaScreen
import com.example.ui.components.HandsModeActions
import com.example.ui.components.YunaUpdateActions
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import com.example.widget.YunaWidgetProvider
import java.io.File

private class YunaUiActions(
    val onTapYuna: () -> Unit,
    val onHeadPat: () -> Unit,
    val onBodyTap: () -> Unit,
    val onTouchZone: (YunaTouchZone) -> Unit,
    val onDragChanged: (Boolean) -> Unit,
    val onToggleSleep: () -> Unit,
    val onToggleChatExpanded: () -> Unit,
    val onAdjustChatPanelFraction: (Float) -> Unit,
    val onUserTyping: () -> Unit,
    val onLaunchGame: (YunaGameType) -> Unit,
    val onAnswerTrivia: (Int) -> Unit,
    val onNextTrivia: () -> Unit,
    val onRestartGame: (YunaGameType) -> Unit,
    val onSubmitWordChain: (String) -> Unit,
    val onHintWordChain: () -> Unit,
    val onAskTwentyQuestions: (String) -> Unit,
    val onCloseGame: () -> Unit,
    val onToggleHandsFree: () -> Unit,
    val onOpenOutfitPicker: () -> Unit,
    val onCloseOutfitPicker: () -> Unit,
    val onOpenMoodSheet: () -> Unit,
    val onCloseMoodSheet: () -> Unit,
    val onCheckInMood: (DailyMood) -> Unit,
    val onOpenSettings: () -> Unit,
    val onCloseSettings: () -> Unit,
    val onPopOutClick: () -> Unit,
    val onSelectMode: (YunaMode) -> Unit,
    val onSelectOutfit: (YunaOutfit) -> Unit,
    val onCycleOutfit: () -> Unit,
    val onSelectRoom: (YunaRoom) -> Unit,
    val onCycleRoom: () -> Unit,
    val onVoiceCutenessChange: (Float) -> Unit,
    val onPreviewVoice: (YunaExpression) -> Unit,
    val onPickSyncFolder: () -> Unit,
    val onSyncNow: () -> Unit,
    val onRestoreFromFolder: () -> Unit,
    val onDisconnectSyncFolder: () -> Unit,
    val onSendMessage: (String) -> Unit,
    val onMicClick: () -> Unit,
    val onScreenShareClick: () -> Unit,
    val onStopScreenShare: () -> Unit,
    val onAskAboutScreen: () -> Unit,
    val onStartWatchWithMe: () -> Unit,
    val onPauseResumeWatch: () -> Unit,
    val onToggleWatchMute: () -> Unit,
    val onReconnectWatch: () -> Unit,
    val onStopWatch: () -> Unit,
    val onApproveWatchNotesSave: () -> Unit,
    val onDiscardWatchNotes: () -> Unit,
    val onSaveMemorySuggestion: (String) -> Unit,
    val onDismissMemorySuggestion: (String) -> Unit,
    val onToggleFocusPanel: () -> Unit,
    val onCloseFocusPanel: () -> Unit,
    val onSelectFocusMinutes: (Int, FocusPhase) -> Unit,
    val onToggleFocusStartPause: () -> Unit,
    val onResetFocusTimer: () -> Unit,
    val onOpenReminders: () -> Unit,
    val onCloseReminders: () -> Unit,
    val onAddReminder: (String, Int, Boolean) -> Unit,
    val onToggleReminder: (String, Boolean) -> Unit,
    val onDeleteReminder: (String) -> Unit,
    val onDismissReminderAlert: () -> Unit,
    val onStagePropTapped: () -> Unit,
    val onSaveMemory: (String, String) -> Unit,
    val onToggleDarkMode: (Boolean) -> Unit,
    val onToggleAutoWalk: (Boolean) -> Unit,
    val onToggleDanceToMusic: (Boolean) -> Unit,
    val onToggleChibiMode: (Boolean) -> Unit,
    val onToggleNightGlow: (Boolean) -> Unit,
    val onTogglePillow: (Boolean) -> Unit,
    val onSelectAccessory: (YunaAccessory) -> Unit,
    val onCycleAvatarSize: () -> Unit,
    val onSetYunaHidden: (Boolean) -> Unit,
    val onToggleVoiceReplies: (Boolean) -> Unit,
    val onAddWidgetClick: () -> Unit,
    val onToggleMotionPanel: () -> Unit,
    val onCloseMotionPanel: () -> Unit,
    val onToggleVrmMode: (Boolean) -> Unit,
    val onPlayMotion: (YunaMotion) -> Unit,
    val onSelectUploadSlot: (YunaMotion) -> Unit,
    val onPickVrmModel: () -> Unit,
    val onPickAnimationFile: () -> Unit,
    val onCommandDispatched: (Long) -> Unit,
    val onVrmStatusJson: (String) -> Unit,
    val onClearChat: () -> Unit,
    val onForgetMe: () -> Unit,
    val onSnackShown: () -> Unit,
    val onOpenAiModels: () -> Unit,
    val onCloseAiModels: () -> Unit,
    val onOpenVoice: () -> Unit,
    val onCloseVoice: () -> Unit,
    val onSelectVoiceProfile: (VoiceProfile) -> Unit,
    val onPreviewVoiceProfile: (VoiceProfile) -> Unit,
    val onStopVoicePreview: () -> Unit,
    val onDeleteVoiceProfile: (VoiceProfile) -> Unit,
    val onRestoreHiddenVoices: () -> Unit,
    val onSelectPhoneTtsEngine: (String) -> Unit,
    val onDownloadMorePhoneVoices: () -> Unit,
    val onRefreshPhoneVoices: () -> Unit,
    val onVoiceSpeedChange: (Float) -> Unit,
    val onVoicePitchChange: (Float) -> Unit,
    val onVoiceStyleChange: (String) -> Unit,
    val onSaveElevenLabsKey: (String) -> Unit,
    val onDeleteElevenLabsKey: () -> Unit,
    val onSaveCustomElevenVoice: (String, String) -> Unit,
    val onImportPiperFolder: () -> Unit,
    val onImportPiperZip: () -> Unit,
    val onDismissVoiceFallbackNotice: () -> Unit,
    val onSelectQuickProvider: (AiProvider) -> Unit,
    val onSelectHardProvider: (AiProvider) -> Unit,
    val onUpdateProviderModelName: (AiProvider, String) -> Unit,
    val onUpdateProviderBaseUrl: (AiProvider, String) -> Unit,
    val onSaveProviderApiKey: (AiProvider, String) -> Unit,
    val onDeleteProviderApiKey: (AiProvider) -> Unit,
    val onLoadProviderModels: (AiProvider, String?) -> Unit,
    val onTestProviderConnection: (AiProvider, String?) -> Unit,
    val onAcceptGeminiFallback: () -> Unit,
    val onDismissGeminiFallback: () -> Unit,
    val onImportOnDeviceModel: () -> Unit,
    val onLoadAndTestOnDeviceModel: () -> Unit,
    val onUnloadOnDeviceModel: () -> Unit,
    val onDeleteOnDeviceModel: () -> Unit,
    val onAcceptSendOnline: () -> Unit,
    val onKeepOnDevice: () -> Unit,
    val onDismissOnlineSendPrompt: () -> Unit,
    val onSelectBrainMode: (AiBrainMode) -> Unit,
    val onTogglePrivateMode: (Boolean) -> Unit,
    val onToggleWakeWord: (Boolean) -> Unit,
    val onWakeWordSensitivityChange: (Float) -> Unit,
    val onToggleWakeWordLowBattery: (Boolean) -> Unit,
    val onImportVoskModel: () -> Unit,
    val onOpenAppSettings: () -> Unit,
    val onOpenMorningBriefing: () -> Unit,
    val onCloseMorningBriefing: () -> Unit,
    val onRefreshWeather: (String) -> Unit,
    val onAddDailyTask: (String) -> Unit,
    val onToggleDailyTask: (String) -> Unit,
    val onDeleteDailyTask: (String) -> Unit,
    val onSpeakMorningBriefing: () -> Unit,
    val onOpenOutreach: () -> Unit,
    val onCloseOutreach: () -> Unit,
    val onAddOutreachLead: (String, String, String, String, String, Int) -> Unit,
    val onCycleLeadStage: (String) -> Unit,
    val onScheduleLeadFollowUp: (String, Int) -> Unit,
    val onOpenEmailDraft: (OutreachLead) -> Unit,
    val onUpdateEmailDraft: (String, String, String) -> Unit,
    val onPolishEmailDraftAi: () -> Unit,
    val onCopyEmailDraft: (OutreachEmailDraft) -> Unit,
    val onApproveEmailDraft: (OutreachEmailDraft) -> Unit,
    val onDismissEmailDraft: () -> Unit,
    val onDeleteOutreachLead: (String) -> Unit,
    val onOverlaySizeChange: (Float) -> Unit,
    val onOverlayOpacityChange: (Float) -> Unit,
    val onCalmModeChange: (Boolean) -> Unit,
    val onClimbObjectsChange: (Boolean) -> Unit,
    val onOpenAccessibilitySettings: () -> Unit,
    val onPreviewAnimationSet: (YunaAnimationSet?) -> Unit,
    val onOpenTools: () -> Unit,
    val onCloseTools: () -> Unit,
    val onCreateCalendarEvent: (PreparedToolDraft.CalendarEvent) -> Unit,
    val onOpenAppTool: (String) -> Unit,
    val onNavigateTool: (String) -> Unit,
    val onPrepareCallTool: (String) -> Unit,
    val onPrepareEmailTool: (PreparedToolDraft.Email) -> Unit,
    val onPrepareSmsTool: (PreparedToolDraft.Sms) -> Unit,
    val onWebSearch: (String) -> Unit,
    val onGoogleSearch: (String) -> Unit = {},
    val onGoogleMapsSearch: (String) -> Unit = {},
    val onOpenGoogleMapsTool: (String) -> Unit = {},
    val onOpenSourceUrl: (String) -> Unit,
    val onClearActionLog: () -> Unit,
    val onOpenMemory: () -> Unit,
    val onCloseMemory: () -> Unit,
    val onAddMemoryRecord: (String, String) -> Unit,
    val onEditMemoryRecord: (String, String, String) -> Unit,
    val onDeleteMemoryRecord: (String) -> Unit,
    val onOpenKnowledge: () -> Unit,
    val onCloseKnowledge: () -> Unit,
    val onImportKnowledgeDocument: () -> Unit,
    val onSearchKnowledgeChunks: (String) -> List<KnowledgeChunkHit>,
    val onDeleteKnowledgeDocument: (String) -> Unit,
    val onOpenSkills: () -> Unit,
    val onCloseSkills: () -> Unit,
    val onProposeSkill: (YunaSkill, Boolean) -> Unit,
    val onImportSkillFile: () -> Unit,
    val onApprovePendingSkill: () -> Unit,
    val onRejectPendingSkill: () -> Unit,
    val onToggleSkillEnabled: (String, Boolean) -> Unit,
    val onDeleteSkill: (String) -> Unit,
    val onRunSkill: (YunaSkill) -> Unit,
    val onOpenIdeaLab: () -> Unit,
    val onCloseIdeaLab: () -> Unit,
    val onResearchIdeaLab: (String) -> Unit,
    val onApproveIdeaLabSkill: (YunaSkill) -> Unit,
    val onCopyIdeaLabPrompt: (String) -> Unit,
    val onToggleChattyMode: (Boolean) -> Unit,
    val onOpenHandsMode: () -> Unit,
    val onCloseHandsMode: () -> Unit,
    val onToggleUse2dYuna: (Boolean) -> Unit,
    val onTogglePlusMenu: () -> Unit,
    val onStartFrontCamera: () -> Unit,
    val onStartBackCamera: () -> Unit,
    val onFlipLiveCamera: () -> Unit,
    val onAskAboutCamera: () -> Unit,
    val onStopLiveCamera: () -> Unit,
    val onPickPhoto: () -> Unit,
    val onPickAnyFile: () -> Unit,
    val onClearAttachment: () -> Unit,
    val onSaveAttachmentToKnowledge: () -> Unit,
    val onSaveConnector: (YunaConnector, String?, Boolean) -> Unit,
    val onToggleConnector: (String, Boolean) -> Unit,
    val onTestConnector: (String) -> Unit,
    val onRunConnectorTool: (String, String, String) -> Unit,
    val onDeleteConnector: (String) -> Unit,
    val onToggleIncludeWebConnectors: (Boolean) -> Unit,
    val onApproveConnectorCall: () -> Unit,
    val onDenyConnectorCall: () -> Unit,
    val onOpenStreamingStudio: () -> Unit,
    val onCloseStreamingStudio: () -> Unit,
    val onStartStream: (String, String, String, Int, Boolean, Boolean) -> Unit,
    val onStopStream: () -> Unit,
    val onOpenMusicStudio: () -> Unit,
    val onCloseMusicStudio: () -> Unit,
    val onSelectMusicGenre: (MusicGenre) -> Unit,
    val onPlayMusic: () -> Unit,
    val onStopMusic: () -> Unit,
    val onGenerateAiMusicTheme: (String) -> Unit,
    val handsModeActions: HandsModeActions,
    val updateActions: YunaUpdateActions
)

class MainActivity : ComponentActivity() {

    private val viewModel: YunaViewModel by viewModels()
    private var pendingScreenShareRequest = false
    private var pendingCameraLensFacing: CameraLensFacing = CameraLensFacing.FRONT

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleListening()
        } else {
            viewModel.onMicPermissionDenied()
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.captureScreenOnce(result.resultCode, data)
        } else {
            viewModel.showSnack(getString(R.string.screen_share_cancelled))
        }
    }

    // Continuous screen share (the share button). The launcher above stays one-shot.
    private val screenShareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenShare(result.resultCode, data)
            if (!FloatingYunaService.hasOverlayAccess(this@MainActivity)) {
                showFloatingAccessDialog()
            }
        } else {
            viewModel.showSnack(getString(R.string.screen_share_cancelled))
        }
    }

    private val watchWithMeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startWatchWithMe(result.resultCode, data)
        } else {
            viewModel.showSnack(getString(R.string.screen_share_cancelled))
        }
    }

    private val watchMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        launchScreenCapturePrompt(watchWithMeLauncher)
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (pendingScreenShareRequest) {
            pendingScreenShareRequest = false
            launchScreenCapturePrompt(screenShareLauncher)
        } else {
            launchScreenCapturePrompt(screenCaptureLauncher)
        }
    }

    private val reminderNotifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showSnack(getString(R.string.reminder_notif_permission_needed))
        }
    }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        if (FloatingYunaService.hasOverlayAccess(this@MainActivity)) {
            FloatingYunaService.start(this@MainActivity)
        } else {
            viewModel.showSnack(getString(R.string.floating_permission_needed))
        }
    }

    private val vrmPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadVrmFileFromUri(uri)
    }

    private val animPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadAnimationFileFromUri(uri)
    }

    private val syncFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.connectSyncFolder(treeUri)
    }

    private val piperFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.importPiperVoiceFromTree(treeUri)
    }

    private val piperZipLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { zipUri ->
        if (zipUri != null) viewModel.importPiperVoiceFromZip(zipUri)
    }

    private val voskModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.importVoskModelFolder(treeUri)
    }

    private val liteRtModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importOnDeviceModel(uri)
    }

    private val knowledgeImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importKnowledgeDocument(uri)
    }

    private val localUpdateApkLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.installUpdateFromFile(uri)
    }

    private val skillImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importSkillFileForApproval(uri)
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startLiveCamera(pendingCameraLensFacing)
        } else {
            viewModel.showSnack(getString(R.string.camera_permission_denied))
        }
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachFileFromUri(uri)
    }

    private val anyFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.attachFileFromUri(uri)
    }

    private val wakeWordNotifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.setWakeWordEnabled(true)
    }

    private val wakeWordMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            enableWakeWordWithNotifPermission()
        } else {
            viewModel.showSnack(getString(R.string.wake_mic_needed))
        }
    }

    private val unknownAppsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel.onUnknownAppsPermissionResult(AppUpdateClient.canInstallUnknownApps(this@MainActivity))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            YunaRoot()
        }
    }

    @Composable
    private fun YunaRoot() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val readScreenSeq by viewModel.readScreenRequestSeq.collectAsStateWithLifecycle()
        val pendingInstallApkPath by viewModel.pendingInstallApkPath.collectAsStateWithLifecycle()
        val actions = remember { buildUiActions() }

        LaunchedEffect(Unit) {
            if (intent?.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, false) == true) {
                intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE)
                requestVoiceMicWithExplanation()
            }
            if (intent?.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE, false) == true) {
                intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE)
                viewModel.onUserTyping()
            }
            if (intent?.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS, false) == true) {
                intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS)
                viewModel.setRemindersSheetVisible(true)
            }
            if (intent?.getBooleanExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN, false) == true) {
                intent.removeExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN)
                viewModel.requestReadScreen()
            }
        }

        LaunchedEffect(readScreenSeq) {
            if (readScreenSeq > 0L) {
                launchScreenCapturePrompt(screenCaptureLauncher)
            }
        }

        LaunchedEffect(pendingInstallApkPath) {
            val path = pendingInstallApkPath
            if (!path.isNullOrBlank()) {
                viewModel.consumePendingInstallApk()
                launchVerifiedApkInstaller(path)
            }
        }

        YunaTheme(darkTheme = state.isDarkMode) {
            RenderYunaScreen(state, actions)
        }
    }

    @Composable
    private fun RenderYunaScreen(state: YunaUiState, a: YunaUiActions) {
        YunaScreen(
            state = state,
            onTapYuna = a.onTapYuna,
            onHeadPat = a.onHeadPat,
            onBodyTap = a.onBodyTap,
            onTouchZone = a.onTouchZone,
            onDragChanged = a.onDragChanged,
            onToggleSleep = a.onToggleSleep,
            onToggleChatExpanded = a.onToggleChatExpanded,
            onAdjustChatPanelFraction = a.onAdjustChatPanelFraction,
            onUserTyping = a.onUserTyping,
            onLaunchGame = a.onLaunchGame,
            onAnswerTrivia = a.onAnswerTrivia,
            onNextTrivia = a.onNextTrivia,
            onRestartGame = a.onRestartGame,
            onSubmitWordChain = a.onSubmitWordChain,
            onHintWordChain = a.onHintWordChain,
            onAskTwentyQuestions = a.onAskTwentyQuestions,
            onCloseGame = a.onCloseGame,
            onToggleHandsFree = a.onToggleHandsFree,
            onOpenOutfitPicker = a.onOpenOutfitPicker,
            onCloseOutfitPicker = a.onCloseOutfitPicker,
            onOpenMoodSheet = a.onOpenMoodSheet,
            onCloseMoodSheet = a.onCloseMoodSheet,
            onCheckInMood = a.onCheckInMood,
            onOpenSettings = a.onOpenSettings,
            onCloseSettings = a.onCloseSettings,
            onPopOutClick = a.onPopOutClick,
            onSelectMode = a.onSelectMode,
            onSelectOutfit = a.onSelectOutfit,
            onCycleOutfit = a.onCycleOutfit,
            onSelectRoom = a.onSelectRoom,
            onCycleRoom = a.onCycleRoom,
            onVoiceCutenessChange = a.onVoiceCutenessChange,
            onPreviewVoice = a.onPreviewVoice,
            onPickSyncFolder = a.onPickSyncFolder,
            onSyncNow = a.onSyncNow,
            onRestoreFromFolder = a.onRestoreFromFolder,
            onDisconnectSyncFolder = a.onDisconnectSyncFolder,
            onSendMessage = a.onSendMessage,
            onMicClick = a.onMicClick,
            onScreenShareClick = a.onScreenShareClick,
            onStopScreenShare = a.onStopScreenShare,
            onAskAboutScreen = a.onAskAboutScreen,
            onStartWatchWithMe = a.onStartWatchWithMe,
            onPauseResumeWatch = a.onPauseResumeWatch,
            onToggleWatchMute = a.onToggleWatchMute,
            onReconnectWatch = a.onReconnectWatch,
            onStopWatch = a.onStopWatch,
            onApproveWatchNotesSave = a.onApproveWatchNotesSave,
            onDiscardWatchNotes = a.onDiscardWatchNotes,
            onSaveMemorySuggestion = a.onSaveMemorySuggestion,
            onDismissMemorySuggestion = a.onDismissMemorySuggestion,
            onToggleFocusPanel = a.onToggleFocusPanel,
            onCloseFocusPanel = a.onCloseFocusPanel,
            onSelectFocusMinutes = a.onSelectFocusMinutes,
            onToggleFocusStartPause = a.onToggleFocusStartPause,
            onResetFocusTimer = a.onResetFocusTimer,
            onOpenReminders = a.onOpenReminders,
            onCloseReminders = a.onCloseReminders,
            onAddReminder = a.onAddReminder,
            onToggleReminder = a.onToggleReminder,
            onDeleteReminder = a.onDeleteReminder,
            onDismissReminderAlert = a.onDismissReminderAlert,
            onStagePropTapped = a.onStagePropTapped,
            onSaveMemory = a.onSaveMemory,
            onToggleDarkMode = a.onToggleDarkMode,
            onToggleAutoWalk = a.onToggleAutoWalk,
            onToggleDanceToMusic = a.onToggleDanceToMusic,
            onToggleChibiMode = a.onToggleChibiMode,
            onToggleNightGlow = a.onToggleNightGlow,
            onTogglePillow = a.onTogglePillow,
            onSelectAccessory = a.onSelectAccessory,
            onCycleAvatarSize = a.onCycleAvatarSize,
            onSetYunaHidden = a.onSetYunaHidden,
            onToggleVoiceReplies = a.onToggleVoiceReplies,
            onAddWidgetClick = a.onAddWidgetClick,
            onToggleMotionPanel = a.onToggleMotionPanel,
            onCloseMotionPanel = a.onCloseMotionPanel,
            onToggleVrmMode = a.onToggleVrmMode,
            onPlayMotion = a.onPlayMotion,
            onSelectUploadSlot = a.onSelectUploadSlot,
            onPickVrmModel = a.onPickVrmModel,
            onPickAnimationFile = a.onPickAnimationFile,
            onCommandDispatched = a.onCommandDispatched,
            onVrmStatusJson = a.onVrmStatusJson,
            onClearChat = a.onClearChat,
            onForgetMe = a.onForgetMe,
            onSnackShown = a.onSnackShown,
            onOpenAiModels = a.onOpenAiModels,
            onCloseAiModels = a.onCloseAiModels,
            onOpenVoice = a.onOpenVoice,
            onCloseVoice = a.onCloseVoice,
            onSelectVoiceProfile = a.onSelectVoiceProfile,
            onPreviewVoiceProfile = a.onPreviewVoiceProfile,
            onStopVoicePreview = a.onStopVoicePreview,
            onDeleteVoiceProfile = a.onDeleteVoiceProfile,
            onRestoreHiddenVoices = a.onRestoreHiddenVoices,
            onSelectPhoneTtsEngine = a.onSelectPhoneTtsEngine,
            onDownloadMorePhoneVoices = a.onDownloadMorePhoneVoices,
            onRefreshPhoneVoices = a.onRefreshPhoneVoices,
            onVoiceSpeedChange = a.onVoiceSpeedChange,
            onVoicePitchChange = a.onVoicePitchChange,
            onVoiceStyleChange = a.onVoiceStyleChange,
            onSaveElevenLabsKey = a.onSaveElevenLabsKey,
            onDeleteElevenLabsKey = a.onDeleteElevenLabsKey,
            onSaveCustomElevenVoice = a.onSaveCustomElevenVoice,
            onImportPiperFolder = a.onImportPiperFolder,
            onImportPiperZip = a.onImportPiperZip,
            onDismissVoiceFallbackNotice = a.onDismissVoiceFallbackNotice,
            onSelectQuickProvider = a.onSelectQuickProvider,
            onSelectHardProvider = a.onSelectHardProvider,
            onUpdateProviderModelName = a.onUpdateProviderModelName,
            onUpdateProviderBaseUrl = a.onUpdateProviderBaseUrl,
            onSaveProviderApiKey = a.onSaveProviderApiKey,
            onDeleteProviderApiKey = a.onDeleteProviderApiKey,
            onLoadProviderModels = a.onLoadProviderModels,
            onTestProviderConnection = a.onTestProviderConnection,
            onAcceptGeminiFallback = a.onAcceptGeminiFallback,
            onDismissGeminiFallback = a.onDismissGeminiFallback,
            onImportOnDeviceModel = a.onImportOnDeviceModel,
            onLoadAndTestOnDeviceModel = a.onLoadAndTestOnDeviceModel,
            onUnloadOnDeviceModel = a.onUnloadOnDeviceModel,
            onDeleteOnDeviceModel = a.onDeleteOnDeviceModel,
            onAcceptSendOnline = a.onAcceptSendOnline,
            onKeepOnDevice = a.onKeepOnDevice,
            onDismissOnlineSendPrompt = a.onDismissOnlineSendPrompt,
            onSelectBrainMode = a.onSelectBrainMode,
            onTogglePrivateMode = a.onTogglePrivateMode,
            onToggleWakeWord = a.onToggleWakeWord,
            onWakeWordSensitivityChange = a.onWakeWordSensitivityChange,
            onToggleWakeWordLowBattery = a.onToggleWakeWordLowBattery,
            onImportVoskModel = a.onImportVoskModel,
            onOpenAppSettings = a.onOpenAppSettings,
            onOpenMorningBriefing = a.onOpenMorningBriefing,
            onCloseMorningBriefing = a.onCloseMorningBriefing,
            onRefreshWeather = a.onRefreshWeather,
            onAddDailyTask = a.onAddDailyTask,
            onToggleDailyTask = a.onToggleDailyTask,
            onDeleteDailyTask = a.onDeleteDailyTask,
            onSpeakMorningBriefing = a.onSpeakMorningBriefing,
            onOpenOutreach = a.onOpenOutreach,
            onCloseOutreach = a.onCloseOutreach,
            onAddOutreachLead = a.onAddOutreachLead,
            onCycleLeadStage = a.onCycleLeadStage,
            onScheduleLeadFollowUp = a.onScheduleLeadFollowUp,
            onOpenEmailDraft = a.onOpenEmailDraft,
            onUpdateEmailDraft = a.onUpdateEmailDraft,
            onPolishEmailDraftAi = a.onPolishEmailDraftAi,
            onCopyEmailDraft = a.onCopyEmailDraft,
            onApproveEmailDraft = a.onApproveEmailDraft,
            onDismissEmailDraft = a.onDismissEmailDraft,
            onDeleteOutreachLead = a.onDeleteOutreachLead,
            onOverlaySizeChange = a.onOverlaySizeChange,
            onOverlayOpacityChange = a.onOverlayOpacityChange,
            onCalmModeChange = a.onCalmModeChange,
            onClimbObjectsChange = a.onClimbObjectsChange,
            onOpenAccessibilitySettings = a.onOpenAccessibilitySettings,
            onPreviewAnimationSet = a.onPreviewAnimationSet,
            onOpenTools = a.onOpenTools,
            onCloseTools = a.onCloseTools,
            onCreateCalendarEvent = a.onCreateCalendarEvent,
            onOpenAppTool = a.onOpenAppTool,
            onNavigateTool = a.onNavigateTool,
            onPrepareCallTool = a.onPrepareCallTool,
            onPrepareEmailTool = a.onPrepareEmailTool,
            onPrepareSmsTool = a.onPrepareSmsTool,
            onWebSearch = a.onWebSearch,
            onGoogleSearch = a.onGoogleSearch,
            onGoogleMapsSearch = a.onGoogleMapsSearch,
            onOpenGoogleMapsTool = a.onOpenGoogleMapsTool,
            onOpenSourceUrl = a.onOpenSourceUrl,
            onClearActionLog = a.onClearActionLog,
            onOpenMemory = a.onOpenMemory,
            onCloseMemory = a.onCloseMemory,
            onAddMemoryRecord = a.onAddMemoryRecord,
            onEditMemoryRecord = a.onEditMemoryRecord,
            onDeleteMemoryRecord = a.onDeleteMemoryRecord,
            onOpenKnowledge = a.onOpenKnowledge,
            onCloseKnowledge = a.onCloseKnowledge,
            onImportKnowledgeDocument = a.onImportKnowledgeDocument,
            onSearchKnowledgeChunks = a.onSearchKnowledgeChunks,
            onDeleteKnowledgeDocument = a.onDeleteKnowledgeDocument,
            onOpenSkills = a.onOpenSkills,
            onCloseSkills = a.onCloseSkills,
            onProposeSkill = a.onProposeSkill,
            onImportSkillFile = a.onImportSkillFile,
            onApprovePendingSkill = a.onApprovePendingSkill,
            onRejectPendingSkill = a.onRejectPendingSkill,
            onToggleSkillEnabled = a.onToggleSkillEnabled,
            onDeleteSkill = a.onDeleteSkill,
            onRunSkill = a.onRunSkill,
            onOpenIdeaLab = a.onOpenIdeaLab,
            onCloseIdeaLab = a.onCloseIdeaLab,
            onResearchIdeaLab = a.onResearchIdeaLab,
            onApproveIdeaLabSkill = a.onApproveIdeaLabSkill,
            onCopyIdeaLabPrompt = a.onCopyIdeaLabPrompt,
            onToggleChattyMode = a.onToggleChattyMode,
            onOpenHandsMode = a.onOpenHandsMode,
            onCloseHandsMode = a.onCloseHandsMode,
            onToggleUse2dYuna = a.onToggleUse2dYuna,
            onTogglePlusMenu = a.onTogglePlusMenu,
            onStartFrontCamera = a.onStartFrontCamera,
            onStartBackCamera = a.onStartBackCamera,
            onFlipLiveCamera = a.onFlipLiveCamera,
            onAskAboutCamera = a.onAskAboutCamera,
            onStopLiveCamera = a.onStopLiveCamera,
            onPickPhoto = a.onPickPhoto,
            onPickAnyFile = a.onPickAnyFile,
            onClearAttachment = a.onClearAttachment,
            onSaveAttachmentToKnowledge = a.onSaveAttachmentToKnowledge,
            onSaveConnector = a.onSaveConnector,
            onToggleConnector = a.onToggleConnector,
            onTestConnector = a.onTestConnector,
            onRunConnectorTool = a.onRunConnectorTool,
            onDeleteConnector = a.onDeleteConnector,
            onToggleIncludeWebConnectors = a.onToggleIncludeWebConnectors,
            onApproveConnectorCall = a.onApproveConnectorCall,
            onDenyConnectorCall = a.onDenyConnectorCall,
            onOpenStreamingStudio = a.onOpenStreamingStudio,
            onCloseStreamingStudio = a.onCloseStreamingStudio,
            onStartStream = a.onStartStream,
            onStopStream = a.onStopStream,
            onOpenMusicStudio = a.onOpenMusicStudio,
            onCloseMusicStudio = a.onCloseMusicStudio,
            onSelectMusicGenre = a.onSelectMusicGenre,
            onPlayMusic = a.onPlayMusic,
            onStopMusic = a.onStopMusic,
            onGenerateAiMusicTheme = a.onGenerateAiMusicTheme,
            handsModeActions = a.handsModeActions,
            updateActions = a.updateActions
        )
    }

    private fun buildUiActions(): YunaUiActions = YunaUiActions(
        onTapYuna = viewModel::onYunaTapped,
        onHeadPat = viewModel::onHeadPat,
        onBodyTap = viewModel::onBodyTap,
        onTouchZone = viewModel::onTouchZone,
        onDragChanged = viewModel::onDragChanged,
        onToggleSleep = viewModel::toggleSleep,
        onToggleChatExpanded = viewModel::toggleChatExpanded,
        onAdjustChatPanelFraction = viewModel::adjustChatPanelFraction,
        onUserTyping = viewModel::onUserTyping,
        onLaunchGame = viewModel::launchGame,
        onAnswerTrivia = viewModel::answerTrivia,
        onNextTrivia = viewModel::nextTrivia,
        onRestartGame = viewModel::launchGame,
        onSubmitWordChain = viewModel::submitWordChain,
        onHintWordChain = viewModel::hintWordChain,
        onAskTwentyQuestions = viewModel::askTwentyQuestions,
        onCloseGame = viewModel::closeActiveGame,
        onToggleHandsFree = viewModel::toggleHandsFreeMode,
        onOpenOutfitPicker = { viewModel.setOutfitPickerVisible(true) },
        onCloseOutfitPicker = { viewModel.setOutfitPickerVisible(false) },
        onOpenMoodSheet = { viewModel.setMoodSheetVisible(true) },
        onCloseMoodSheet = { viewModel.setMoodSheetVisible(false) },
        onCheckInMood = viewModel::checkInMood,
        onOpenSettings = { viewModel.setSettingsVisible(true) },
        onCloseSettings = { viewModel.setSettingsVisible(false) },
        onPopOutClick = ::toggleFloatingOverlay,
        onSelectMode = viewModel::selectMode,
        onSelectOutfit = viewModel::selectOutfit,
        onCycleOutfit = viewModel::cycleOutfit,
        onSelectRoom = viewModel::selectRoom,
        onCycleRoom = viewModel::cycleRoom,
        onVoiceCutenessChange = viewModel::setVoiceCutenessOffset,
        onPreviewVoice = viewModel::previewVoiceExpression,
        onPickSyncFolder = { syncFolderLauncher.launch(null) },
        onSyncNow = viewModel::syncFolderNow,
        onRestoreFromFolder = viewModel::restoreFromFolder,
        onDisconnectSyncFolder = viewModel::disconnectSyncFolder,
        onSendMessage = viewModel::sendMessage,
        onMicClick = ::requestVoiceMicWithExplanation,
        onScreenShareClick = ::handleScreenShareClick,
        onStopScreenShare = viewModel::stopScreenShare,
        onAskAboutScreen = viewModel::askAboutScreen,
        onStartWatchWithMe = ::requestWatchWithMeWithExplanation,
        onPauseResumeWatch = viewModel::pauseResumeWatchWithMe,
        onToggleWatchMute = viewModel::toggleWatchMute,
        onReconnectWatch = viewModel::reconnectWatchWithMe,
        onStopWatch = viewModel::stopWatchWithMe,
        onApproveWatchNotesSave = viewModel::approveWatchNotesSave,
        onDiscardWatchNotes = viewModel::discardWatchNotes,
        onSaveMemorySuggestion = viewModel::approveMemorySuggestion,
        onDismissMemorySuggestion = viewModel::dismissMemorySuggestion,
        onToggleFocusPanel = viewModel::toggleFocusPanel,
        onCloseFocusPanel = viewModel::closeFocusPanel,
        onSelectFocusMinutes = viewModel::selectFocusMinutes,
        onToggleFocusStartPause = viewModel::toggleFocusStartPause,
        onResetFocusTimer = viewModel::resetFocusTimer,
        onOpenReminders = ::handleOpenReminders,
        onCloseReminders = { viewModel.setRemindersSheetVisible(false) },
        onAddReminder = ::handleAddReminder,
        onToggleReminder = viewModel::toggleReminder,
        onDeleteReminder = viewModel::deleteReminder,
        onDismissReminderAlert = viewModel::dismissReminderAlert,
        onStagePropTapped = viewModel::onStagePropTapped,
        onSaveMemory = viewModel::saveMemory,
        onToggleDarkMode = viewModel::toggleDarkMode,
        onToggleAutoWalk = viewModel::toggleAutoWalk,
        onToggleDanceToMusic = viewModel::toggleDanceToMusic,
        onToggleChibiMode = viewModel::toggleChibiMode,
        onToggleNightGlow = viewModel::toggleNightGlow,
        onTogglePillow = viewModel::togglePillow,
        onSelectAccessory = viewModel::selectAccessory,
        onCycleAvatarSize = viewModel::cycleAvatarSize,
        onSetYunaHidden = viewModel::setYunaHidden,
        onToggleVoiceReplies = viewModel::toggleVoiceReplies,
        onAddWidgetClick = ::requestPinYunaWidget,
        onToggleMotionPanel = viewModel::toggleMotionPanel,
        onCloseMotionPanel = { viewModel.setMotionPanelVisible(false) },
        onToggleVrmMode = viewModel::setVrmMode,
        onPlayMotion = viewModel::requestMotion,
        onSelectUploadSlot = viewModel::selectUploadSlot,
        onPickVrmModel = { vrmPickerLauncher.launch(arrayOf("*/*")) },
        onPickAnimationFile = { animPickerLauncher.launch(arrayOf("*/*")) },
        onCommandDispatched = viewModel::consumePendingVrmCommand,
        onVrmStatusJson = viewModel::onVrmStatusJson,
        onClearChat = viewModel::clearChatHistory,
        onForgetMe = viewModel::forgetMe,
        onSnackShown = viewModel::consumeSnack,
        onOpenAiModels = { viewModel.setAiModelsScreenVisible(true) },
        onCloseAiModels = { viewModel.setAiModelsScreenVisible(false) },
        onOpenVoice = { viewModel.setVoiceScreenVisible(true) },
        onCloseVoice = { viewModel.setVoiceScreenVisible(false) },
        onSelectVoiceProfile = viewModel::selectVoiceProfile,
        onPreviewVoiceProfile = viewModel::previewVoiceProfile,
        onStopVoicePreview = viewModel::stopVoicePreview,
        onDeleteVoiceProfile = viewModel::deleteVoiceProfile,
        onRestoreHiddenVoices = viewModel::restoreHiddenVoices,
        onSelectPhoneTtsEngine = viewModel::selectPhoneTtsEngine,
        onDownloadMorePhoneVoices = ::openTtsDownloadSettings,
        onRefreshPhoneVoices = viewModel::refreshPhoneVoices,
        onVoiceSpeedChange = viewModel::setVoiceSpeed,
        onVoicePitchChange = viewModel::setVoicePitch,
        onVoiceStyleChange = viewModel::setVoiceStylePrompt,
        onSaveElevenLabsKey = viewModel::saveElevenLabsApiKey,
        onDeleteElevenLabsKey = viewModel::deleteElevenLabsApiKey,
        onSaveCustomElevenVoice = viewModel::saveCustomElevenLabsVoice,
        onImportPiperFolder = { piperFolderLauncher.launch(null) },
        onImportPiperZip = { piperZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
        onDismissVoiceFallbackNotice = viewModel::dismissVoiceFallbackNotice,
        onSelectQuickProvider = viewModel::selectQuickProvider,
        onSelectHardProvider = viewModel::selectHardProvider,
        onUpdateProviderModelName = viewModel::updateProviderModelName,
        onUpdateProviderBaseUrl = viewModel::updateProviderBaseUrl,
        onSaveProviderApiKey = viewModel::saveProviderApiKey,
        onDeleteProviderApiKey = viewModel::deleteProviderApiKey,
        onLoadProviderModels = viewModel::loadProviderModels,
        onTestProviderConnection = viewModel::testProviderConnection,
        onAcceptGeminiFallback = viewModel::acceptGeminiFallback,
        onDismissGeminiFallback = viewModel::dismissGeminiFallback,
        onImportOnDeviceModel = { liteRtModelLauncher.launch(arrayOf("*/*")) },
        onLoadAndTestOnDeviceModel = viewModel::loadAndTestOnDeviceModel,
        onUnloadOnDeviceModel = viewModel::unloadOnDeviceModel,
        onDeleteOnDeviceModel = viewModel::deleteOnDeviceModel,
        onAcceptSendOnline = viewModel::acceptSendOnline,
        onKeepOnDevice = viewModel::keepRequestOnDevice,
        onDismissOnlineSendPrompt = viewModel::dismissOnlineSendPrompt,
        onSelectBrainMode = viewModel::setBrainMode,
        onTogglePrivateMode = viewModel::setPrivateMode,
        onToggleWakeWord = ::handleToggleWakeWord,
        onWakeWordSensitivityChange = viewModel::setWakeWordSensitivity,
        onToggleWakeWordLowBattery = viewModel::setWakeWordPauseLowBattery,
        onImportVoskModel = { voskModelLauncher.launch(null) },
        onOpenAppSettings = ::openAppInfoSettings,
        onOpenMorningBriefing = { viewModel.setMorningBriefingVisible(true) },
        onCloseMorningBriefing = { viewModel.setMorningBriefingVisible(false) },
        onRefreshWeather = viewModel::refreshBriefingWeather,
        onAddDailyTask = viewModel::addDailyTask,
        onToggleDailyTask = viewModel::toggleDailyTask,
        onDeleteDailyTask = viewModel::deleteDailyTask,
        onSpeakMorningBriefing = viewModel::speakMorningBriefing,
        onOpenOutreach = { viewModel.setOutreachSheetVisible(true) },
        onCloseOutreach = { viewModel.setOutreachSheetVisible(false) },
        onAddOutreachLead = viewModel::addOutreachLead,
        onCycleLeadStage = viewModel::cycleOutreachLeadStage,
        onScheduleLeadFollowUp = viewModel::scheduleLeadFollowUp,
        onOpenEmailDraft = viewModel::openEmailDraft,
        onUpdateEmailDraft = viewModel::updateEmailDraft,
        onPolishEmailDraftAi = viewModel::polishEmailDraftWithAi,
        onCopyEmailDraft = ::copyDraftToClipboard,
        onApproveEmailDraft = ::openApprovedEmailDraft,
        onDismissEmailDraft = viewModel::dismissEmailDraft,
        onDeleteOutreachLead = viewModel::deleteOutreachLead,
        onOverlaySizeChange = viewModel::setOverlaySizeScale,
        onOverlayOpacityChange = viewModel::setOverlayOpacity,
        onCalmModeChange = viewModel::toggleCalmMode,
        onClimbObjectsChange = viewModel::toggleClimbObjects,
        onOpenAccessibilitySettings = ::openAccessibilitySettings,
        onPreviewAnimationSet = viewModel::previewAnimationSet,
        onOpenTools = { viewModel.setToolsSheetVisible(true) },
        onCloseTools = { viewModel.setToolsSheetVisible(false) },
        onCreateCalendarEvent = viewModel::createCalendarDraft,
        onOpenAppTool = viewModel::openAppTool,
        onNavigateTool = viewModel::navigateTool,
        onPrepareCallTool = viewModel::prepareCallTool,
        onPrepareEmailTool = viewModel::prepareEmailTool,
        onPrepareSmsTool = viewModel::prepareSmsTool,
        onWebSearch = viewModel::performWebSearch,
        onGoogleSearch = viewModel::performGoogleSearch,
        onGoogleMapsSearch = viewModel::performGoogleMapsSearch,
        onOpenGoogleMapsTool = viewModel::openGoogleMapsTool,
        onOpenSourceUrl = viewModel::openSourceUrl,
        onClearActionLog = viewModel::clearActionLog,
        onOpenMemory = { viewModel.setMemoryScreenVisible(true) },
        onCloseMemory = { viewModel.setMemoryScreenVisible(false) },
        onAddMemoryRecord = viewModel::addMemoryRecord,
        onEditMemoryRecord = viewModel::editMemoryRecord,
        onDeleteMemoryRecord = viewModel::deleteMemoryRecord,
        onOpenKnowledge = { viewModel.setKnowledgeScreenVisible(true) },
        onCloseKnowledge = { viewModel.setKnowledgeScreenVisible(false) },
        onImportKnowledgeDocument = {
            knowledgeImportLauncher.launch(arrayOf("*/*"))
        },
        onSearchKnowledgeChunks = viewModel::searchKnowledgeChunks,
        onDeleteKnowledgeDocument = viewModel::deleteKnowledgeDocument,
        onOpenSkills = { viewModel.setSkillsScreenVisible(true) },
        onCloseSkills = { viewModel.setSkillsScreenVisible(false) },
        onProposeSkill = viewModel::proposeSkillForApproval,
        onImportSkillFile = { skillImportLauncher.launch(arrayOf("application/json", "text/plain")) },
        onApprovePendingSkill = viewModel::approvePendingSkill,
        onRejectPendingSkill = viewModel::rejectPendingSkill,
        onToggleSkillEnabled = viewModel::toggleSkillEnabled,
        onDeleteSkill = viewModel::deleteSkill,
        onRunSkill = viewModel::runSkillFromSheet,
        onOpenIdeaLab = { viewModel.setIdeaLabScreenVisible(true) },
        onCloseIdeaLab = { viewModel.setIdeaLabScreenVisible(false) },
        onResearchIdeaLab = viewModel::researchIdeaLabFeature,
        onApproveIdeaLabSkill = viewModel::approveIdeaLabSkillProposal,
        onCopyIdeaLabPrompt = ::copyAiStudioPromptToClipboard,
        onToggleChattyMode = viewModel::toggleChattyMode,
        onOpenHandsMode = { viewModel.setHandsModeSheetVisible(true) },
        onCloseHandsMode = { viewModel.setHandsModeSheetVisible(false) },
        onToggleUse2dYuna = viewModel::setUse2dYuna,
        onTogglePlusMenu = viewModel::togglePlusMenu,
        onStartFrontCamera = { requestLiveCameraWithExplanation(CameraLensFacing.FRONT) },
        onStartBackCamera = { requestLiveCameraWithExplanation(CameraLensFacing.BACK) },
        onFlipLiveCamera = viewModel::flipLiveCamera,
        onAskAboutCamera = viewModel::askAboutLiveCamera,
        onStopLiveCamera = viewModel::stopLiveCamera,
        onPickPhoto = {
            viewModel.setPlusMenuVisible(false)
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onPickAnyFile = {
            viewModel.setPlusMenuVisible(false)
            anyFilePickerLauncher.launch(arrayOf("*/*"))
        },
        onClearAttachment = viewModel::clearPendingAttachment,
        onSaveAttachmentToKnowledge = viewModel::savePendingAttachmentToKnowledge,
        onSaveConnector = viewModel::saveConnector,
        onToggleConnector = viewModel::toggleConnector,
        onTestConnector = viewModel::testConnector,
        onRunConnectorTool = viewModel::runConnectorToolManual,
        onDeleteConnector = viewModel::deleteConnector,
        onToggleIncludeWebConnectors = viewModel::setIncludeWebConnectorsInSearch,
        onApproveConnectorCall = viewModel::approvePendingConnectorCall,
        onDenyConnectorCall = viewModel::denyPendingConnectorCall,
        onOpenStreamingStudio = { viewModel.setStreamingStudioVisible(true) },
        onCloseStreamingStudio = { viewModel.setStreamingStudioVisible(false) },
        onStartStream = viewModel::startStreaming,
        onStopStream = viewModel::stopStreaming,
        onOpenMusicStudio = { viewModel.setMusicStudioVisible(true) },
        onCloseMusicStudio = { viewModel.setMusicStudioVisible(false) },
        onSelectMusicGenre = viewModel::selectMusicGenre,
        onPlayMusic = viewModel::playMusic,
        onStopMusic = viewModel::stopMusic,
        onGenerateAiMusicTheme = viewModel::generateAiMusicTheme,
        handsModeActions = HandsModeActions(
            onToggleEnabled = viewModel::setHandsModeEnabled,
            onAddAllowedPackage = viewModel::addHandsAllowedPackage,
            onRemoveAllowedPackage = viewModel::removeHandsAllowedPackage,
            onStartTask = viewModel::startHandsTask,
            onStopTask = viewModel::stopHandsTask,
            onConfirmAction = viewModel::confirmHandsAction,
            onCancelConfirm = viewModel::cancelHandsConfirmation,
            onOpenAccessibilitySettings = ::openAccessibilitySettings
        ),
        updateActions = YunaUpdateActions(
            onSaveRepo = viewModel::saveUpdateRepo,
            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
            onPickLocalUpdateApk = {
                localUpdateApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
            },
            onOpenUpdateDialog = viewModel::openAvailableUpdateDialog,
            onStartDownload = viewModel::startUpdateDownload,
            onCancelDownload = viewModel::cancelUpdateDownload,
            onInstallReadyApk = viewModel::requestInstallReadyApk,
            onOpenInstallPermissionSettings = ::openUnknownAppsSettings,
            onDismissLater = viewModel::dismissUpdateDialogLater,
            onIgnoreUpdate = viewModel::ignoreAvailableUpdate
        )
    )

    private fun handleScreenShareClick() {
        val state = viewModel.uiState.value
        if (state.aiModels.privateModeEnabled || state.aiModels.brainMode == AiBrainMode.OFFLINE) {
            viewModel.requestReadScreen()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                pendingScreenShareRequest = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        launchScreenCapturePrompt(screenShareLauncher)
    }

    private fun handleOpenReminders() {
        ensureReminderNotifPermission()
        viewModel.setRemindersSheetVisible(true)
    }

    private fun handleAddReminder(msg: String, mins: Int, isAlarm: Boolean) {
        ensureReminderNotifPermission()
        viewModel.addReminder(msg, mins, isAlarm)
    }

    private fun ensureReminderNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                reminderNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleToggleWakeWord(enabled: Boolean) {
        if (enabled) {
            requestWakeWordWithExplanation()
        } else {
            viewModel.setWakeWordEnabled(false)
        }
    }

    private fun requestLiveCameraWithExplanation(lens: CameraLensFacing) {
        viewModel.setPlusMenuVisible(false)
        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            viewModel.startLiveCamera(lens)
            return
        }
        pendingCameraLensFacing = lens
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.camera_permission_explain_title)
            .setMessage(R.string.camera_permission_explain_body)
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
            .setNegativeButton(R.string.permission_not_now, null)
            .show()
    }

    private fun requestVoiceMicWithExplanation() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            viewModel.toggleListening()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.mic_permission_explain_title)
            .setMessage(R.string.mic_permission_explain_body)
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            .setNegativeButton(R.string.permission_not_now, null)
            .show()
    }

    private fun requestWakeWordWithExplanation() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            enableWakeWordWithNotifPermission()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.wake_permission_explain_title)
            .setMessage(R.string.wake_permission_explain_body)
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                wakeWordMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            .setNegativeButton(R.string.permission_not_now, null)
            .show()
    }

    private fun enableWakeWordWithNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                wakeWordNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.setWakeWordEnabled(true)
    }

    private fun requestWatchWithMeWithExplanation() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.watch_explain_title)
            .setMessage(R.string.watch_explain_body)
            .setPositiveButton(R.string.permission_allow) { _, _ ->
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    watchMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    launchScreenCapturePrompt(watchWithMeLauncher)
                }
            }
            .setNegativeButton(R.string.permission_not_now, null)
            .show()
    }

    private fun launchScreenCapturePrompt(launcher: ActivityResultLauncher<Intent>) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager != null) {
            launcher.launch(manager.createScreenCaptureIntent())
        } else {
            viewModel.showSnack("Screen sharing isn't supported on this device.")
        }
    }

    private fun toggleFloatingOverlay() {
        if (FloatingYunaStateHolder.state.value.isRunning) {
            FloatingYunaService.stop(this)
            viewModel.showSnack("Floating Yuna closed.")
            return
        }
        if (!FloatingYunaService.hasOverlayAccess(this)) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            if (activityManager?.isLowRamDevice == true) {
                showFloatingAccessDialog()
                return
            }
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.floating_permission_explain_title)
                .setMessage(R.string.floating_permission_explain_body)
                .setPositiveButton(R.string.floating_permission_continue) { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    runCatching { overlayPermissionLauncher.launch(intent) }
                }
                .setNeutralButton(R.string.floating_use_accessibility) { _, _ ->
                    showFloatingAccessDialog()
                }
                .setNegativeButton(R.string.floating_permission_cancel, null)
                .show()
            return
        }
        FloatingYunaService.start(this)
        viewModel.showSnack("Yuna is now floating! Switch apps anytime.")
    }

    private fun showFloatingAccessDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.floating_a11y_title)
            .setMessage(R.string.floating_a11y_body)
            .setPositiveButton(R.string.floating_permission_continue) { _, _ ->
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
            .setNegativeButton(R.string.floating_permission_cancel, null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Coming back from Settings while sharing: show the floating ball now.
        if (ScreenFrameHolder.isSharing.value &&
            !FloatingYunaStateHolder.state.value.isRunning &&
            FloatingYunaService.hasOverlayAccess(this)
        ) {
            FloatingYunaService.start(
                this,
                ballOnly = !com.example.service.WatchWithMeManager.state.value.isActive
            )
        }
    }

    private fun requestPinYunaWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, YunaWidgetProvider::class.java)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                val pinned = appWidgetManager.requestPinAppWidget(provider, null, null)
                if (pinned) {
                    viewModel.showSnack(getString(R.string.settings_widget_pin_requested))
                    return
                }
            }
        }
        viewModel.showSnack(getString(R.string.settings_widget_pin_unsupported))
    }

    private fun openAppInfoSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        }.onFailure {
            viewModel.showSnack("Open your phone Settings → Apps → Yuna → Battery.")
        }
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            viewModel.showSnack("Open your phone Settings → Accessibility → Yuna Floating Helper.")
        }
    }

    private fun copyDraftToClipboard(draft: OutreachEmailDraft) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = buildString {
            if (draft.toEmail.isNotBlank()) appendLine("To: ${draft.toEmail}")
            appendLine("Subject: ${draft.subject}")
            appendLine()
            append(draft.body)
        }
        clipboard?.setPrimaryClip(ClipData.newPlainText("Outreach Email Draft", text))
        viewModel.showSnack("Draft copied to clipboard.")
    }

    private fun copyAiStudioPromptToClipboard(prompt: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("AI Studio Prompt", prompt))
        viewModel.logCopiedAiStudioPrompt(prompt)
    }

    private fun openApprovedEmailDraft(draft: OutreachEmailDraft) {
        val recipient = draft.toEmail.trim()
        val mailtoUri = Uri.parse("mailto:${Uri.encode(recipient)}")
        val sendIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            putExtra(Intent.EXTRA_TEXT, draft.body)
        }
        val opened = runCatching {
            startActivity(sendIntent)
            true
        }.getOrDefault(false)
        if (opened) {
            viewModel.markDraftApproved(draft)
        } else {
            copyDraftToClipboard(draft)
            viewModel.showSnack("No email app found — draft copied to clipboard instead.")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN, false)) {
            intent.removeExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN)
            viewModel.requestReadScreen()
        }
        if (intent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE, false)) {
            intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE)
            viewModel.onUserTyping()
        }
        if (intent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS, false)) {
            intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS)
            viewModel.setRemindersSheetVisible(true)
        }
        if (intent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, false)) {
            intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE)
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                viewModel.toggleListening()
            } else {
                viewModel.showSnack(getString(R.string.permission_mic_denied))
            }
        }
    }

    private fun openTtsDownloadSettings() {
        val installIntent = Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
        val launched = runCatching {
            startActivity(installIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            val fallbackOpened = runCatching {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                true
            }.getOrDefault(false)
            if (!fallbackOpened) {
                viewModel.showSnack("Open your phone Settings → Accessibility → Text-to-speech to download voices.")
            }
        }
    }

    private fun openUnknownAppsSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            viewModel.onUnknownAppsPermissionResult(true)
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        runCatching {
            unknownAppsPermissionLauncher.launch(intent)
        }.onFailure {
            viewModel.showSnack("Open your phone Settings → Apps → Yuna → Install unknown apps.")
        }
    }

    private fun launchVerifiedApkInstaller(apkPath: String) {
        if (!AppUpdateClient.canInstallUnknownApps(this)) {
            viewModel.onUnknownAppsPermissionResult(false)
            return
        }
        runCatching {
            val intent = AppUpdateClient.buildInstallIntent(this, File(apkPath))
            startActivity(intent)
        }.onFailure { err ->
            viewModel.showSnack(err.message ?: "Could not open Android's package installer.")
        }
    }
}
