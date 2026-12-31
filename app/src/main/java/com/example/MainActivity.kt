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
import com.example.ui.YunaAiActions
import com.example.ui.YunaAvatarActions
import com.example.ui.YunaChatActions
import com.example.ui.YunaLibraryActions
import com.example.ui.YunaScreen
import com.example.ui.YunaScreenActions
import com.example.ui.YunaSettingsActions
import com.example.ui.YunaStudioActions
import com.example.ui.YunaToolsActions
import com.example.ui.components.HandsModeActions
import com.example.ui.components.YunaUpdateActions
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import com.example.widget.YunaWidgetProvider
import java.io.File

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
        ActivityResultContracts.OpenDocument()
    ) { zipUri ->
        if (zipUri != null) viewModel.importVoskModelFolder(zipUri)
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
    private fun RenderYunaScreen(state: YunaUiState, a: YunaScreenActions) {
        YunaScreen(state = state, actions = a)
    }

    private fun buildUiActions(): YunaScreenActions = YunaScreenActions(
        avatar = YunaAvatarActions(
            onTapYuna = viewModel::onYunaTapped,
            onHeadPat = viewModel::onHeadPat,
            onBodyTap = viewModel::onBodyTap,
            onTouchZone = viewModel::onTouchZone,
            onDragChanged = viewModel::onDragChanged,
            onToggleSleep = viewModel::toggleSleep,
            onOpenOutfitPicker = { viewModel.setOutfitPickerVisible(true) },
            onCloseOutfitPicker = { viewModel.setOutfitPickerVisible(false) },
            onSelectOutfit = viewModel::selectOutfit,
            onCycleOutfit = viewModel::cycleOutfit,
            onSelectRoom = viewModel::selectRoom,
            onCycleRoom = viewModel::cycleRoom,
            onStagePropTapped = viewModel::onStagePropTapped,
            onToggleAutoWalk = viewModel::toggleAutoWalk,
            onToggleDanceToMusic = viewModel::toggleDanceToMusic,
            onToggleChibiMode = viewModel::toggleChibiMode,
            onToggleNightGlow = viewModel::toggleNightGlow,
            onTogglePillow = viewModel::togglePillow,
            onSelectAccessory = viewModel::selectAccessory,
            onCycleAvatarSize = viewModel::cycleAvatarSize,
            onSetYunaHidden = viewModel::setYunaHidden,
            onToggleMotionPanel = viewModel::toggleMotionPanel,
            onCloseMotionPanel = { viewModel.setMotionPanelVisible(false) },
            onToggleVrmMode = viewModel::setVrmMode,
            onPlayMotion = viewModel::requestMotion,
            onSelectUploadSlot = viewModel::selectUploadSlot,
            onPickVrmModel = { vrmPickerLauncher.launch(arrayOf("*/*")) },
            onPickAnimationFile = { animPickerLauncher.launch(arrayOf("*/*")) },
            onCommandDispatched = viewModel::consumePendingVrmCommand,
            onVrmStatusJson = viewModel::onVrmStatusJson,
            onPreviewAnimationSet = viewModel::previewAnimationSet
        ),
        chat = YunaChatActions(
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
            onSelectMode = viewModel::selectMode,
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
            onClearChat = viewModel::clearChatHistory,
            onToggleChattyMode = viewModel::toggleChattyMode,
            onTogglePlusMenu = viewModel::togglePlusMenu,
            onStartFrontCamera = { requestLiveCameraWithExplanation(CameraLensFacing.FRONT) },
            onStartBackCamera = { requestLiveCameraWithExplanation(CameraLensFacing.BACK) },
            onFlipLiveCamera = viewModel::flipLiveCamera,
            onAskAboutCamera = viewModel::askAboutLiveCamera,
            onStopLiveCamera = viewModel::stopLiveCamera,
            onToggleContinuousAwareness = viewModel::toggleContinuousCameraAwareness,
            onToggleProactiveVoiceCommentary = viewModel::toggleProactiveVoiceCommentary,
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
            onSaveAttachmentToKnowledge = viewModel::savePendingAttachmentToKnowledge
        ),
        settings = YunaSettingsActions(
            onOpenMoodSheet = { viewModel.setMoodSheetVisible(true) },
            onCloseMoodSheet = { viewModel.setMoodSheetVisible(false) },
            onCheckInMood = viewModel::checkInMood,
            onOpenSettings = { viewModel.setSettingsVisible(true) },
            onCloseSettings = { viewModel.setSettingsVisible(false) },
            onPopOutClick = ::toggleFloatingOverlay,
            onVoiceCutenessChange = viewModel::setVoiceCutenessOffset,
            onPreviewVoice = viewModel::previewVoiceExpression,
            onPickSyncFolder = { syncFolderLauncher.launch(null) },
            onSyncNow = viewModel::syncFolderNow,
            onRestoreFromFolder = viewModel::restoreFromFolder,
            onDisconnectSyncFolder = viewModel::disconnectSyncFolder,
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
            onSaveMemory = viewModel::saveMemory,
            onToggleDarkMode = viewModel::toggleDarkMode,
            onToggleVoiceReplies = viewModel::toggleVoiceReplies,
            onAddWidgetClick = ::requestPinYunaWidget,
            onForgetMe = viewModel::forgetMe,
            onSnackShown = viewModel::consumeSnack,
            onOpenAppSettings = ::openAppInfoSettings,
            onOverlaySizeChange = viewModel::setOverlaySizeScale,
            onOverlayOpacityChange = viewModel::setOverlayOpacity,
            onCalmModeChange = viewModel::toggleCalmMode,
            onClimbObjectsChange = viewModel::toggleClimbObjects,
            onOpenAccessibilitySettings = ::openAccessibilitySettings,
            onOpenHandsMode = { viewModel.setHandsModeSheetVisible(true) },
            onCloseHandsMode = { viewModel.setHandsModeSheetVisible(false) },
            onToggleUse2dYuna = viewModel::setUse2dYuna,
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
        ),
        ai = YunaAiActions(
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
            onImportVoskModel = {
                voskModelLauncher.launch(
                    arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                )
            }
        ),
        library = YunaLibraryActions(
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
            onCopyIdeaLabPrompt = ::copyAiStudioPromptToClipboard
        ),
        studio = YunaStudioActions(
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
            onOpenStreamingStudio = { viewModel.setStreamingStudioVisible(true) },
            onCloseStreamingStudio = { viewModel.setStreamingStudioVisible(false) },
            onStartStream = viewModel::startStreaming,
            onStopStream = viewModel::stopStreaming,
            onToggleStreamingOverlay = viewModel::toggleStreamingOverlay,
            onToggleGameCoachTips = viewModel::toggleGameCoachTips,
            onRequestNextCoachTip = viewModel::requestNextCoachTip,
            onDismissStreamAlert = viewModel::dismissStreamAlert,
            onTriggerTestStreamAlert = viewModel::triggerTestStreamAlert,
            onToggleStreamingMic = viewModel::toggleStreamingMic,
            onOpenMusicStudio = { viewModel.setMusicStudioVisible(true) },
            onCloseMusicStudio = { viewModel.setMusicStudioVisible(false) },
            onSelectMusicGenre = viewModel::selectMusicGenre,
            onPlayMusic = viewModel::playMusic,
            onStopMusic = viewModel::stopMusic,
            onGenerateAiMusicTheme = viewModel::generateAiMusicTheme,
            onToggleAdaptiveMusic = viewModel::toggleAdaptiveMusic,
            onMusicVolumeChange = viewModel::setMusicVolume
        ),
        tools = YunaToolsActions(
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
            onSaveConnector = viewModel::saveConnector,
            onToggleConnector = viewModel::toggleConnector,
            onTestConnector = viewModel::testConnector,
            onRunConnectorTool = viewModel::runConnectorToolManual,
            onDeleteConnector = viewModel::deleteConnector,
            onToggleIncludeWebConnectors = viewModel::setIncludeWebConnectorsInSearch,
            onApproveConnectorCall = viewModel::approvePendingConnectorCall,
            onDenyConnectorCall = viewModel::denyPendingConnectorCall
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
