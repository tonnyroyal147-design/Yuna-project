package com.example

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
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
import com.example.service.CallJournalDocumentStore
import com.example.service.DigitalAssistantHelper
import com.example.service.FloatingYunaService
import com.example.service.FloatingYunaStateHolder
import com.example.service.ScreenFrameHolder
import com.example.ui.CallAndVoiceCloneActions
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
    private var pendingVoiceRecordName: String = "My Voice"
    private var pendingVoiceRecordConsent: Boolean = false
    private var pendingVoiceImportName: String = "My Voice"
    private var pendingVoiceImportConsent: Boolean = false
    private var pendingMemoCallId: String = ""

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

    private val voiceSampleRecordPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startRecordingVoiceSample(pendingVoiceRecordName, pendingVoiceRecordConsent)
        } else {
            viewModel.showSnack("Microphone permission is needed to record your voice sample.")
        }
    }

    private val voiceSampleImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importUserVoiceSample(uri, pendingVoiceImportName, pendingVoiceImportConsent)
        }
    }

    private val callScreeningRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel.refreshCallAssistantPermissions()
    }

    private val callPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.refreshCallAssistantPermissions()
    }

    private val callJournalExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCallJournalToUri(uri)
        }
    }

    private var pendingMemoDictationCallback: ((String) -> Unit)? = null

    private data class PendingStreamStartRequest(
        val rtmpUrl: String,
        val streamKey: String,
        val resolution: String,
        val bitrate: Int,
        val mic: Boolean,
        val gameAudio: Boolean
    )

    private var pendingStreamStartRequest: PendingStreamStartRequest? = null

    private val streamScreenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val req = pendingStreamStartRequest
        pendingStreamStartRequest = null
        val data = result.data
        if (req != null && result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startRealBroadcast(
                projectionResultCode = result.resultCode,
                projectionResultData = data,
                rtmpUrl = req.rtmpUrl,
                streamKey = req.streamKey,
                resolution = req.resolution,
                bitrate = req.bitrate,
                mic = req.mic,
                gameAudio = req.gameAudio
            )
        } else {
            viewModel.showSnack("Screen capture permission cancelled.")
        }
    }

    private val streamCameraPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingStreamStartRequest
        pendingStreamStartRequest = null
        if (req != null && granted) {
            viewModel.startRealBroadcast(
                projectionResultCode = Activity.RESULT_CANCELED,
                projectionResultData = null,
                rtmpUrl = req.rtmpUrl,
                streamKey = req.streamKey,
                resolution = req.resolution,
                bitrate = req.bitrate,
                mic = req.mic,
                gameAudio = req.gameAudio
            )
        } else {
            viewModel.showSnack(getString(R.string.camera_permission_denied))
        }
    }

    private val avatarFaceCamPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleAvatarMaskFaceTracking(true)
            viewModel.showSnack("Private RAM-only head tracking enabled — real face is never broadcast or saved.")
        } else {
            viewModel.toggleAvatarMaskFaceTracking(false)
            viewModel.showSnack("Camera permission denied — avatar continues with voice lip-sync.")
        }
    }

    private val streamMicPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingStreamStartRequest ?: return@registerForActivityResult
        if (!granted) {
            viewModel.showSnack("Microphone denied — broadcasting video without mic audio.")
        }
        proceedWithStreamCaptureLaunch(req.copy(mic = req.mic && granted))
    }

    private val callMemoMicLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingDictate = pendingMemoDictationCallback
        pendingMemoDictationCallback = null
        if (granted) {
            if (pendingDictate != null) {
                viewModel.startCallMemoDictation(pendingDictate)
            } else if (pendingMemoCallId.isNotBlank()) {
                viewModel.startCallMemoRecording(pendingMemoCallId)
            }
        } else {
            viewModel.showSnack("Microphone permission is needed to record or dictate a call note memo.")
        }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchExtras(intent)
    }

    private fun handleLaunchExtras(launchIntent: Intent?) {
        if (launchIntent == null) return
        if (launchIntent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, false)) {
            launchIntent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE)
            requestVoiceMicWithExplanation()
        }
        if (launchIntent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE, false)) {
            launchIntent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_TYPE)
            viewModel.onUserTyping()
        }
        if (launchIntent.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS, false)) {
            launchIntent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_REMINDERS)
            viewModel.setRemindersSheetVisible(true)
        }
        if (launchIntent.getBooleanExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN, false)) {
            launchIntent.removeExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN)
            viewModel.requestReadScreen()
        }
        if (launchIntent.getBooleanExtra(FloatingYunaService.EXTRA_OPEN_CALL_ASSISTANT, false)) {
            launchIntent.removeExtra(FloatingYunaService.EXTRA_OPEN_CALL_ASSISTANT)
            viewModel.setCallAssistantScreenVisible(true)
        }
        if (launchIntent.getBooleanExtra(FloatingYunaService.EXTRA_OPEN_TOOLS, false)) {
            launchIntent.removeExtra(FloatingYunaService.EXTRA_OPEN_TOOLS)
            viewModel.setToolsSheetVisible(true)
        }
        if (launchIntent.action == Intent.ACTION_ASSIST ||
            launchIntent.getBooleanExtra(DigitalAssistantHelper.EXTRA_FROM_DIGITAL_ASSISTANT, false)
        ) {
            launchIntent.removeExtra(DigitalAssistantHelper.EXTRA_FROM_DIGITAL_ASSISTANT)
            if (launchIntent.action == Intent.ACTION_ASSIST) {
                launchIntent.action = Intent.ACTION_MAIN
            }
            viewModel.onLaunchedAsDigitalAssistant()
        }
    }

    @Composable
    private fun YunaRoot() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val readScreenSeq by viewModel.readScreenRequestSeq.collectAsStateWithLifecycle()
        val pendingInstallApkPath by viewModel.pendingInstallApkPath.collectAsStateWithLifecycle()
        val actions = remember { buildUiActions() }

        LaunchedEffect(Unit) {
            handleLaunchExtras(intent)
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
            onSaveAttachmentToKnowledge = viewModel::savePendingAttachmentToKnowledge,
            onRetryConnectorTool = viewModel::retryConnectorToolCard,
            onAskAssistContext = viewModel::askAssistContext,
            onDismissAssistContext = viewModel::dismissAssistContext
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
            onSelectPomodoroPreset = viewModel::selectPomodoroPreset,
            onUpdateStudyGoal = viewModel::updateStudyGoal,
            onSkipFocusPhase = viewModel::skipFocusPhase,
            onSelectBreakActivity = viewModel::selectBreakActivity,
            onTogglePomodoroVoiceCoach = viewModel::togglePomodoroVoiceCoach,
            onTogglePomodoroAutoAdvance = viewModel::togglePomodoroAutoAdvance,
            onTriggerPomodoroCheer = viewModel::triggerPomodoroCheer,
            onDismissPomodoroCelebration = viewModel::dismissPomodoroCelebration,
            onSelectPomodoroDailyGoal = viewModel::setPomodoroDailyGoal,
            onTogglePomodoroHistory = viewModel::togglePomodoroHistory,
            onClearPomodoroHistory = viewModel::clearPomodoroHistory,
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
            onSnackAction = viewModel::performSnackAction,
            onRecordDockToolUse = viewModel::recordDockToolUse,
            onOpenAppSettings = ::openAppInfoSettings,
            onOverlaySizeChange = viewModel::setOverlaySizeScale,
            onOverlayOpacityChange = viewModel::setOverlayOpacity,
            onBubbleDurationChange = viewModel::setBubbleDurationSeconds,
            onBubbleOpacityChange = viewModel::setBubbleOpacity,
            onToggleBallPinnedShortcut = viewModel::toggleBallPinnedShortcut,
            onCalmModeChange = viewModel::toggleCalmMode,
            onClimbObjectsChange = viewModel::toggleClimbObjects,
            onOpenAccessibilitySettings = ::openAccessibilitySettings,
            onOpenHandsMode = { viewModel.setHandsModeSheetVisible(true) },
            onCloseHandsMode = { viewModel.setHandsModeSheetVisible(false) },
            onToggleUse2dYuna = viewModel::setUse2dYuna,
            onSelectMainTab = viewModel::selectMainTab,
            onOpenDigitalAssistantSettings = ::openDigitalAssistantSettings,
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
            onRunOfflineVoiceTest = viewModel::runOfflineVoiceSelfTest,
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
            onDownloadCatalogModel = viewModel::downloadCatalogOnDeviceModel,
            onCancelOnDeviceDownload = viewModel::cancelOnDeviceModelDownload,
            onPauseOnDeviceDownload = viewModel::pauseOnDeviceModelDownload,
            onDiscardOnDevicePartial = viewModel::discardOnDevicePartialDownload,
            onToggleWifiOnlyDownloads = viewModel::setWifiOnlyModelDownloads,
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
            },
            callAndCloneActions = CallAndVoiceCloneActions(
                onOpenCallAssistant = { viewModel.setCallAssistantScreenVisible(true) },
                onCloseCallAssistant = { viewModel.setCallAssistantScreenVisible(false) },
                onRequestScreeningRole = ::requestCallScreeningRole,
                onRequestCallPermissions = ::requestCallAssistantPermissions,
                onToggleCallEnabled = { enabled -> viewModel.updateCallAssistant { it.copy(enabled = enabled) } },
                onSelectCallMode = { mode -> viewModel.updateCallAssistant { it.copy(mode = mode) } },
                onToggleCallAutoAnswer = { enabled -> viewModel.updateCallAssistant { it.copy(autoAnswerEnabled = enabled) } },
                onToggleCallSpeakerphone = { enabled -> viewModel.updateCallAssistant { it.copy(autoSpeakerphoneEnabled = enabled) } },
                onToggleCallAutoLanguage = { enabled -> viewModel.updateCallAssistant { it.copy(autoSwitchLanguage = enabled) } },
                onSelectCallLanguage = { tag -> viewModel.updateCallAssistant { it.copy(targetLanguageOverride = tag) } },
                onUpdateCallGreeting = { text -> viewModel.updateCallAssistant { it.copy(defaultGreeting = text) } },
                onUpdateCallSmsTemplate = { text -> viewModel.updateCallAssistant { it.copy(smsFallbackTemplate = text) } },
                onTestCallGreeting = viewModel::testCallGreeting,
                onClearCallLogs = viewModel::clearCallLogs,
                onPlaceSocialCall = viewModel::placeSocialCall,
                onExportCallJournal = {
                    callJournalExportLauncher.launch(CallJournalDocumentStore.DOCUMENT_FILE_NAME)
                },
                onShareCallJournal = {
                    CallJournalDocumentStore.createShareIntent(this@MainActivity)
                        .onSuccess { shareIntent ->
                            startActivity(Intent.createChooser(shareIntent, "Share Call Journal"))
                        }
                        .onFailure { err ->
                            viewModel.showSnack(err.message ?: "Couldn't share Call Journal.")
                        }
                },
                onSavePersonProfile = viewModel::saveCallerPersonProfile,
                onDeletePersonProfile = viewModel::deleteCallerPersonProfile,
                onUpdateCallEntryDetails = viewModel::updateCallEntryDetails,
                onStartCallMemo = { callId ->
                    pendingMemoCallId = callId
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startCallMemoRecording(callId)
                    } else {
                        callMemoMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStopCallMemo = viewModel::stopCallMemoRecording,
                onPlayCallMemo = viewModel::playCallMemo,
                onDictateCallMemo = { onExtracted ->
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startCallMemoDictation(onExtracted)
                    } else {
                        pendingMemoCallId = ""
                        pendingMemoDictationCallback = onExtracted
                        callMemoMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onCancelMemoDictation = viewModel::cancelCallMemoDictation,
                onLogCallMemoOnly = viewModel::logManualCallMemo,
                onToggleVoiceAutoLanguage = viewModel::setVoiceAutoSwitchLanguage,
                onSelectVoicePreferredLanguage = viewModel::setVoicePreferredLanguageTag,
                onStartRecordVoiceSample = { name, consent ->
                    pendingVoiceRecordName = name
                    pendingVoiceRecordConsent = consent
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.startRecordingVoiceSample(name, consent)
                    } else {
                        voiceSampleRecordPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStopRecordVoiceSample = viewModel::stopRecordingVoiceSample,
                onImportVoiceSample = { name, consent ->
                    pendingVoiceImportName = name
                    pendingVoiceImportConsent = consent
                    voiceSampleImportLauncher.launch(arrayOf("audio/*"))
                },
                onCloneVoiceOnline = viewModel::cloneUserVoiceOnline,
                onPlayVoiceSample = viewModel::playUserVoiceSample,
                onDeleteUserVoice = viewModel::deleteUserVoiceProfile
            )
        ),
        library = YunaLibraryActions(
            onOpenMemory = { viewModel.setMemoryScreenVisible(true) },
            onCloseMemory = { viewModel.setMemoryScreenVisible(false) },
            onAddMemoryRecord = viewModel::addMemoryRecord,
            onEditMemoryRecord = viewModel::editMemoryRecord,
            onDeleteMemoryRecord = viewModel::deleteMemoryRecord,
            onExportMemoryBackup = viewModel::exportMemoryBackupJson,
            onImportMemoryBackup = viewModel::importMemoryBackupJson,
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
            onAddLifeGoal = viewModel::addLifeGoal,
            onUpdateLifeGoalProgress = viewModel::updateLifeGoalProgress,
            onToggleLifeGoalActive = viewModel::toggleLifeGoalActive,
            onDeleteLifeGoal = viewModel::deleteLifeGoal,
            onSaveInboxDraft = viewModel::saveInboxDraft,
            onSendInboxDraft = viewModel::sendInboxDraft,
            onDeleteInboxDraft = viewModel::deleteInboxDraft,
            onInstallMultiAgentSkill = viewModel::installBuiltInMultiAgentSkill,
            onInstallCreatorSkills = viewModel::installBuiltInCreatorSkills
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
            onSelectStreamPlatform = viewModel::selectStreamPlatform,
            onToggleStreamDestination = viewModel::toggleStreamDestination,
            onSaveStreamDestinationConfig = viewModel::saveStreamDestinationConfig,
            onTestStreamDestination = viewModel::testStreamDestination,
            onSelectStreamCaptureSource = viewModel::selectStreamCaptureSource,
            onSelectStreamOrientation = viewModel::selectStreamOrientation,
            onOpenSocialLiveApp = viewModel::openSocialLiveApp,
            onOpenSocialDashboard = viewModel::openSocialDashboard,
            onConnectTwitchChat = viewModel::connectTwitchLiveChat,
            onDisconnectTwitchChat = viewModel::disconnectTwitchLiveChat,
            onStartStream = ::handleStartRealStreamRequest,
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
            onMusicVolumeChange = viewModel::setMusicVolume,
            onToggleAvatarMask = { active -> viewModel.setAvatarMaskActive(active) },
            onSelectAvatarPersona = viewModel::selectAvatarMaskPersona,
            onSelectAvatarBackdrop = viewModel::selectAvatarMaskBackdrop,
            onSelectAvatarExpression = viewModel::selectAvatarMaskExpression,
            onToggleAvatarFaceTracking = ::handleToggleAvatarFaceTracking,
            onOpenAvatarStage = { viewModel.setAvatarStageScreenVisible(true) },
            onCloseAvatarStage = { viewModel.setAvatarStageScreenVisible(false) },
            onPinFloatingAvatarForCall = ::handlePinFloatingAvatarForCall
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
            onDenyConnectorCall = viewModel::denyPendingConnectorCall,
            onOpenConnectorDiagnostics = { viewModel.setConnectorDiagnosticsScreenVisible(true) },
            onCloseConnectorDiagnostics = { viewModel.setConnectorDiagnosticsScreenVisible(false) },
            onRunConnectorDiagnostic = viewModel::runConnectorDiagnostic,
            onRunAllConnectorDiagnostics = viewModel::runAllConnectorDiagnostics,
            onOpenMultiAgentSheet = { viewModel.setMultiAgentSheetVisible(true) },
            onCloseMultiAgentSheet = { viewModel.setMultiAgentSheetVisible(false) },
            onLaunchMultiAgentSwarm = viewModel::launchMultiAgentSwarm,
            onCancelMultiAgentSwarm = viewModel::cancelMultiAgentSwarm,
            onUpdateAegisConfig = viewModel::updateAegisConfig,
            onRunAegisSelfCheck = viewModel::runAegisSelfCheck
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

    private fun handleStartRealStreamRequest(
        rtmpUrl: String,
        streamKey: String,
        resolution: String,
        bitrate: Int,
        mic: Boolean,
        gameAudio: Boolean
    ) {
        val current = viewModel.uiState.value.streaming
        val targets = viewModel.buildSimulcastTargets(current.selectedPlatform, rtmpUrl, streamKey)
        if (targets.isEmpty()) {
            viewModel.showSnack("Enter a valid RTMP/RTMPS URL and Stream Key for ${current.selectedPlatform.displayName}.")
            return
        }
        val req = PendingStreamStartRequest(
            rtmpUrl = rtmpUrl,
            streamKey = streamKey,
            resolution = resolution,
            bitrate = bitrate,
            mic = mic,
            gameAudio = gameAudio
        )
        pendingStreamStartRequest = req
        if (mic && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            streamMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        proceedWithStreamCaptureLaunch(req)
    }

    private fun proceedWithStreamCaptureLaunch(req: PendingStreamStartRequest) {
        val captureSource = viewModel.uiState.value.streaming.captureSource
        if (captureSource == com.example.model.StreamCaptureSource.AVATAR_VTUBER) {
            pendingStreamStartRequest = null
            if (com.example.model.AvatarMaskStateHolder.state.value.faceTrackingEnabled &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.toggleAvatarMaskFaceTracking(false)
                viewModel.showSnack("Starting VTuber Avatar Cam with voice lip-sync (camera permission not granted).")
            }
            viewModel.setAvatarMaskActive(active = true, forStream = true)
            viewModel.startRealBroadcast(
                projectionResultCode = Activity.RESULT_CANCELED,
                projectionResultData = null,
                rtmpUrl = req.rtmpUrl,
                streamKey = req.streamKey,
                resolution = req.resolution,
                bitrate = req.bitrate,
                mic = req.mic,
                gameAudio = false
            )
            return
        }
        if (captureSource.requiresCamera) {
            val hasCamera = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCamera) {
                pendingStreamStartRequest = null
                viewModel.startRealBroadcast(
                    projectionResultCode = Activity.RESULT_CANCELED,
                    projectionResultData = null,
                    rtmpUrl = req.rtmpUrl,
                    streamKey = req.streamKey,
                    resolution = req.resolution,
                    bitrate = req.bitrate,
                    mic = req.mic,
                    gameAudio = req.gameAudio
                )
            } else {
                pendingStreamStartRequest = req
                streamCameraPermLauncher.launch(Manifest.permission.CAMERA)
            }
        } else {
            pendingStreamStartRequest = req
            launchScreenCapturePrompt(streamScreenCaptureLauncher)
        }
    }

    private fun handleToggleAvatarFaceTracking(enabled: Boolean) {
        if (!enabled) {
            viewModel.toggleAvatarMaskFaceTracking(false)
            return
        }
        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            viewModel.toggleAvatarMaskFaceTracking(true)
        } else {
            avatarFaceCamPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun handlePinFloatingAvatarForCall() {
        if (!FloatingYunaService.hasOverlayAccess(this)) {
            viewModel.setAvatarMaskActive(active = true, forCalls = true)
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
                .setNegativeButton(R.string.floating_permission_cancel, null)
                .show()
            return
        }
        viewModel.pinFloatingAvatarForCall()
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
        viewModel.refreshCallAssistantPermissions()
        viewModel.refreshDefaultAssistantStatus()
    }

    private fun openDigitalAssistantSettings() {
        val opened = DigitalAssistantHelper.launchAssistantSettings(this)
        if (!opened) {
            viewModel.showSnack("Open Settings → Apps → Default apps → Digital assistant app and choose Yuna.")
        }
    }

    private fun requestCallScreeningRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                val intent = rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                runCatching { callScreeningRoleLauncher.launch(intent) }
                    .onFailure { viewModel.showSnack("Couldn't open Call Screening settings.") }
            } else {
                viewModel.showSnack("Call Screening role isn't available on this device.")
            }
        } else {
            viewModel.showSnack("Call Screening requires Android 10 or newer.")
        }
    }

    private fun requestCallAssistantPermissions() {
        callPermissionsLauncher.launch(
            arrayOf(
                Manifest.permission.ANSWER_PHONE_CALLS,
                Manifest.permission.READ_PHONE_STATE
            )
        )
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
