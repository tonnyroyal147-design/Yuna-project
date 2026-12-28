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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.configureAppCheck
import com.example.model.OutreachEmailDraft
import com.example.service.FloatingYunaService
import com.example.service.FloatingYunaStateHolder
import com.example.ui.YunaScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import com.example.widget.YunaWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: YunaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            val micPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.toggleListening()
                } else {
                    viewModel.onMicPermissionDenied()
                }
            }

            LaunchedEffect(Unit) {
                if (intent?.getBooleanExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE, false) == true) {
                    intent.removeExtra(YunaWidgetProvider.EXTRA_OPEN_VOICE)
                    val hasMic = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        viewModel.toggleListening()
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }

            val screenCaptureLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val data = result.data
                if (result.resultCode == Activity.RESULT_OK && data != null) {
                    viewModel.captureScreenOnce(result.resultCode, data)
                } else {
                    viewModel.showSnack(getString(R.string.screen_share_cancelled))
                }
            }

            val readScreenSeq by viewModel.readScreenRequestSeq.collectAsStateWithLifecycle()
            LaunchedEffect(readScreenSeq) {
                if (readScreenSeq > 0L) {
                    launchScreenCapturePrompt(screenCaptureLauncher)
                }
            }

            LaunchedEffect(Unit) {
                if (intent?.getBooleanExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN, false) == true) {
                    intent.removeExtra(FloatingYunaService.EXTRA_REQUEST_READ_SCREEN)
                    viewModel.requestReadScreen()
                }
            }

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ ->
                launchScreenCapturePrompt(screenCaptureLauncher)
            }

            val reminderNotifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) {
                    viewModel.showSnack(getString(R.string.reminder_notif_permission_needed))
                }
            }

            val overlayPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { _ ->
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    FloatingYunaService.start(this@MainActivity)
                } else {
                    viewModel.showSnack(getString(R.string.floating_permission_needed))
                }
            }

            // Zero-permission system Document Picker for .vrm models and .vrma / Mixamo .fbx motions
            val vrmPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.loadVrmFileFromUri(uri)
                }
            }

            val animPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.loadAnimationFileFromUri(uri)
                }
            }

            // Zero-permission SAF folder picker for mirroring memory & chats to a phone folder
            val syncFolderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    viewModel.connectSyncFolder(treeUri)
                }
            }

            // Zero-permission SAF pickers for sherpa-onnx Piper voice packages (folder or .zip)
            val piperFolderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    viewModel.importPiperVoiceFromTree(treeUri)
                }
            }

            val piperZipLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { zipUri ->
                if (zipUri != null) {
                    viewModel.importPiperVoiceFromZip(zipUri)
                }
            }

            // Zero-permission SAF folder picker for importing an optional Vosk offline model
            val voskModelLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    viewModel.importVoskModelFolder(treeUri)
                }
            }

            // Zero-permission SAF file picker for importing a Google LiteRT-LM (.litertlm) model
            val liteRtModelLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importOnDeviceModel(uri)
                }
            }

            val wakeWordMicLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.setWakeWordEnabled(true)
                } else {
                    viewModel.showSnack(getString(R.string.wake_mic_needed))
                }
            }

            YunaTheme(darkTheme = state.isDarkMode) {
                YunaScreen(
                    state = state,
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
                    onPopOutClick = { toggleFloatingOverlay(overlayPermissionLauncher) },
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
                    onMicClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            viewModel.toggleListening()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onScreenShareClick = {
                        if (state.aiModels.privateModeEnabled ||
                            state.aiModels.brainMode == com.example.model.AiBrainMode.OFFLINE
                        ) {
                            viewModel.requestReadScreen()
                            return@YunaScreen
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasNotif) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@YunaScreen
                            }
                        }
                        launchScreenCapturePrompt(screenCaptureLauncher)
                    },
                    onStopScreenShare = viewModel::stopScreenShare,
                    onAskAboutScreen = viewModel::askAboutScreen,
                    onSaveMemorySuggestion = viewModel::approveMemorySuggestion,
                    onDismissMemorySuggestion = viewModel::dismissMemorySuggestion,
                    onToggleFocusPanel = viewModel::toggleFocusPanel,
                    onCloseFocusPanel = viewModel::closeFocusPanel,
                    onSelectFocusMinutes = viewModel::selectFocusMinutes,
                    onToggleFocusStartPause = viewModel::toggleFocusStartPause,
                    onResetFocusTimer = viewModel::resetFocusTimer,
                    onOpenReminders = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasNotif) {
                                reminderNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.setRemindersSheetVisible(true)
                    },
                    onCloseReminders = { viewModel.setRemindersSheetVisible(false) },
                    onAddReminder = { msg, mins, isAlarm ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasNotif = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasNotif) {
                                reminderNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.addReminder(msg, mins, isAlarm)
                    },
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
                    onToggleWakeWord = { enabled ->
                        if (enabled) {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                viewModel.setWakeWordEnabled(true)
                            } else {
                                wakeWordMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            viewModel.setWakeWordEnabled(false)
                        }
                    },
                    onWakeWordSensitivityChange = viewModel::setWakeWordSensitivity,
                    onToggleWakeWordLowBattery = viewModel::setWakeWordPauseLowBattery,
                    onImportVoskModel = { voskModelLauncher.launch(null) },
                    onOpenAppSettings = { openAppInfoSettings() },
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
                    onOpenAccessibilitySettings = ::openAccessibilitySettings
                )
            }
        }
    }

    private fun launchScreenCapturePrompt(
        launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>
    ) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager != null) {
            launcher.launch(manager.createScreenCaptureIntent())
        } else {
            viewModel.showSnack("Screen sharing isn't supported on this device.")
        }
    }

    private fun toggleFloatingOverlay(
        overlayPermissionLauncher: androidx.activity.result.ActivityResultLauncher<Intent>
    ) {
        if (FloatingYunaStateHolder.state.value.isRunning) {
            FloatingYunaService.stop(this)
            viewModel.showSnack("Floating Yuna closed.")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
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
        FloatingYunaService.start(this)
        viewModel.showSnack("Yuna is now floating! Switch apps anytime.")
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
            viewModel.showSnack("Open your phone Settings → Accessibility → Yuna Ledge Detector.")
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
}
