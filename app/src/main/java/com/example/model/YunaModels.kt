package com.example.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R
import com.example.game.ActiveGameState
import com.example.knowledge.KnowledgeDocument
import com.example.service.AssistContextSnapshot
import com.example.service.BallPinnedShortcut
import com.example.service.RecentBallTool
import com.example.wake.WakeWordRuntimeStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class MainTab(val id: String, val label: String) {
    YUNA("yuna", "Yuna"),
    MESSAGES("messages", "Messages"),
    ME("me", "Me")
}

enum class YunaExpression {
    IDLE,
    HAPPY,
    THINKING,
    TALKING,
    SURPRISED,
    SLEEPY
}

enum class YunaCompanionPose {
    IDLE,
    WALKING,
    SITTING,
    SLEEPING,
    WAVING,
    CHEERING,
    DANGLING
}

enum class YunaTouchZone {
    HEAD,
    FACE,
    ARMS,
    TORSO,
    LEGS
}

fun detectYunaTouchZone(xFraction: Float, yFraction: Float): YunaTouchZone {
    val x = xFraction.coerceIn(0f, 1f)
    val y = yFraction.coerceIn(0f, 1f)
    return when {
        y < 0.24f -> YunaTouchZone.HEAD
        y < 0.37f && x in 0.24f..0.76f -> YunaTouchZone.FACE
        y < 0.37f -> YunaTouchZone.HEAD
        y < 0.64f && (x < 0.29f || x > 0.71f) -> YunaTouchZone.ARMS
        y < 0.64f -> YunaTouchZone.TORSO
        else -> YunaTouchZone.LEGS
    }
}

enum class YunaAccessory(
    val id: String,
    @StringRes val labelRes: Int
) {
    NONE("none", R.string.accessory_none),
    STAR_BERET("star_beret", R.string.accessory_star_beret),
    CAT_EARS_CAP("cat_ears_cap", R.string.accessory_cat_ears_cap),
    SUN_HAT("sun_hat", R.string.accessory_sun_hat),
    ANGEL_HALO("angel_halo", R.string.accessory_angel_halo);

    companion object {
        fun fromId(id: String?): YunaAccessory =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class YunaMode(
    val id: String,
    @StringRes val labelRes: Int,
    val emojiHint: String,
    val promptGuidance: String,
    val greetingLine: String
) {
    GAMING(
        id = "gaming",
        labelRes = R.string.mode_gaming,
        emojiHint = "Game",
        promptGuidance = "You are in Gaming Buddy mode. Give snappy, practical game tips, build ideas, boss strategies, or co-op banter.",
        greetingLine = "Ready to queue up? Tell me what game we're tackling!"
    ),
    STUDY(
        id = "study",
        labelRes = R.string.mode_study,
        emojiHint = "Study",
        promptGuidance = "You are in Study Helper mode. Break hard concepts into tiny clear steps, quiz gently, and encourage progress.",
        greetingLine = "Books open! What topic should we crack together?"
    ),
    WORK(
        id = "work",
        labelRes = R.string.mode_work,
        emojiHint = "Work",
        promptGuidance = "You are in Work Assistant mode. Help with coding, writing, emails, planning, and crisp next steps.",
        greetingLine = "Focus mode on! Want to debug, draft, or plan something?"
    ),
    CHAT(
        id = "chat",
        labelRes = R.string.mode_chat,
        emojiHint = "Chat",
        promptGuidance = "You are in Just Chat mode. Be a cozy, playful, honest friend for everyday conversation and ideas.",
        greetingLine = "Hey hey~ How's your day feeling so far?"
    );

    companion object {
        fun fromId(id: String?): YunaMode =
            entries.firstOrNull { it.id == id } ?: CHAT
    }
}

enum class MessageSender {
    USER,
    YUNA
}

data class ConnectorToolCardData(
    val connectorId: String,
    val connectorName: String,
    val toolName: String,
    val argumentsJson: String = "{}",
    val sourceUrl: String = "",
    val outputText: String = "",
    val isError: Boolean = false
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val hasScreenAttachment: Boolean = false,
    val attachmentLabel: String? = null,
    val isError: Boolean = false,
    val showsGameCards: Boolean = false,
    val modelLabel: String? = null,
    val sourceFiles: List<String> = emptyList(),
    val connectorCard: ConnectorToolCardData? = null,
    val swarmCard: SwarmChatCardData? = null
)

enum class CameraLensFacing {
    FRONT,
    BACK
}

data class LiveCameraState(
    val isActive: Boolean = false,
    val lensFacing: CameraLensFacing = CameraLensFacing.FRONT,
    val hasFrame: Boolean = false,
    val continuousAwarenessEnabled: Boolean = false,
    val proactiveVoiceCommentaryEnabled: Boolean = true,
    val currentSceneSummary: String = "",
    val detectedSceneTags: List<String> = emptyList(),
    val latestCommentaryText: String = "",
    val lastObservationTimestampMs: Long = 0L
)

enum class AttachmentKind {
    IMAGE,
    DOCUMENT,
    CODE_TEXT,
    ARCHIVE,
    MEDIA,
    BINARY
}

data class PendingAttachmentUi(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind,
    val summary: String,
    val canSaveToKnowledge: Boolean
)

data class YunaMemory(
    val userName: String = "",
    val preferences: String = ""
)

sealed interface AiResponseState {
    data object Idle : AiResponseState
    data object Thinking : AiResponseState
    data class Streaming(val partialText: String) : AiResponseState
    data class Error(val message: String) : AiResponseState
}

enum class YunaMotion(
    val id: String,
    val label: String,
    val fileName: String
) {
    IDLE("idle", "Idle", "idle.vrma"),
    WALK("walk", "Walk", "walk.vrma"),
    WAVE("wave", "Wave", "wave.vrma"),
    HAPPY("happy", "Happy", "happy.vrma"),
    THINKING("thinking", "Thinking", "thinking.vrma");

    companion object {
        fun fromId(id: String): YunaMotion =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: IDLE
    }
}

sealed interface VrmBridgeCommand {
    data class PlayMotion(val motionId: String, val seq: Long) : VrmBridgeCommand
    data class ReloadSavedVrm(val seq: Long) : VrmBridgeCommand
    data class LoadVrm(val fileName: String, val base64: String, val seq: Long) : VrmBridgeCommand
    data class LoadAnimation(
        val motionId: String,
        val fileName: String,
        val base64: String,
        val seq: Long
    ) : VrmBridgeCommand
}

data class VrmStageState(
    val useVrmMode: Boolean = false,
    val prefer2dYuna: Boolean = false,
    val savedVrmFileName: String = "",
    val modelLoaded: Boolean = false,
    val activeMotion: String = YunaMotion.IDLE.id,
    val selectedUploadSlot: YunaMotion = YunaMotion.WALK,
    val loadedMotions: Set<String> = emptySet(),
    val loadedFiles: Map<String, String> = emptyMap(),
    val missingFiles: List<String> = YunaMotion.entries.map { it.fileName },
    val statusMessage: String = "No .vrm saved yet — upload a .vrm model to make it your main Yuna.",
    val voiceVolume: Float = 0f,
    val pendingCommand: VrmBridgeCommand? = null
)

enum class YunaOutfit(
    val id: String,
    @StringRes val labelRes: Int,
    @StringRes val subtitleRes: Int,
    @DrawableRes val previewRes: Int,
    @DrawableRes val happyRes: Int,
    @DrawableRes val talkingRes: Int,
    @DrawableRes val sleepyRes: Int,
    @DrawableRes val thinkingRes: Int,
    @DrawableRes val surprisedRes: Int,
    val reactionLine: String
) {
    SIGNATURE(
        id = "signature",
        labelRes = R.string.outfit_signature,
        subtitleRes = R.string.outfit_signature_sub,
        previewRes = R.drawable.yuna_body_idle,
        happyRes = R.drawable.yuna_body_happy,
        talkingRes = R.drawable.yuna_body_talking,
        sleepyRes = R.drawable.yuna_body_sleepy,
        thinkingRes = R.drawable.yuna_body_thinking,
        surprisedRes = R.drawable.yuna_body_surprised,
        reactionLine = "Back in my signature hoodie — super comfy!"
    ),
    IDOL(
        id = "idol",
        labelRes = R.string.outfit_idol,
        subtitleRes = R.string.outfit_idol_sub,
        previewRes = R.drawable.img_yuna_outfit_idol,
        happyRes = R.drawable.img_yuna_idol_happy,
        talkingRes = R.drawable.img_yuna_idol_talking,
        sleepyRes = R.drawable.img_yuna_idol_sleepy,
        thinkingRes = R.drawable.img_yuna_idol_thinking,
        surprisedRes = R.drawable.img_yuna_idol_surprised,
        reactionLine = "Ta-da! Ready for the spotlight~"
    ),
    COZY(
        id = "cozy",
        labelRes = R.string.outfit_cozy,
        subtitleRes = R.string.outfit_cozy_sub,
        previewRes = R.drawable.img_yuna_outfit_cozy,
        happyRes = R.drawable.img_yuna_cozy_happy,
        talkingRes = R.drawable.img_yuna_cozy_talking,
        sleepyRes = R.drawable.img_yuna_cozy_sleepy,
        thinkingRes = R.drawable.img_yuna_cozy_thinking,
        surprisedRes = R.drawable.img_yuna_cozy_surprised,
        reactionLine = "Cozy cardigan mode! Tea and study time?"
    ),
    NIGHTFALL(
        id = "nightfall",
        labelRes = R.string.outfit_nightfall,
        subtitleRes = R.string.outfit_nightfall_sub,
        previewRes = R.drawable.img_yuna_outfit_cyber,
        happyRes = R.drawable.img_yuna_cyber_happy,
        talkingRes = R.drawable.img_yuna_cyber_talking,
        sleepyRes = R.drawable.img_yuna_cyber_sleepy,
        thinkingRes = R.drawable.img_yuna_cyber_thinking,
        surprisedRes = R.drawable.img_yuna_cyber_surprised,
        reactionLine = "Nightfall Cyber equipped — let's queue up!"
    );

    companion object {
        fun fromId(id: String?): YunaOutfit =
            entries.firstOrNull { it.id == id } ?: SIGNATURE
    }
}

enum class MemoryKind { NAME, PREFERENCE }

data class MemorySuggestion(
    val id: String = UUID.randomUUID().toString(),
    val kind: MemoryKind,
    val value: String,
    val source: String = "Chat",
    val timestampMs: Long = System.currentTimeMillis()
)

data class MemoryRecord(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val source: String = "Manual",
    val category: String = "Note",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun formattedDate(): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(createdAtMs))
}

enum class FocusPhase { FOCUS, BREAK, LONG_BREAK }

enum class BreakActivity(
    val id: String,
    val title: String,
    val subtitle: String,
    val guideLine: String
) {
    BREATHE(
        id = "breathe",
        title = "Breathe",
        subtitle = "4-4-4 box calm",
        guideLine = "Follow the glowing ring — inhale, hold, exhale~"
    ),
    STRETCH(
        id = "stretch",
        title = "Stretch",
        subtitle = "Shoulder & neck roll",
        guideLine = "Roll your shoulders back and shake out your wrists!"
    ),
    EYES(
        id = "eyes",
        title = "Eye Rest",
        subtitle = "20-20-20 rule",
        guideLine = "Soften your gaze and look 20 feet away for 20 seconds~"
    ),
    HYDRATE(
        id = "hydrate",
        title = "Hydrate",
        subtitle = "Sip fresh water",
        guideLine = "Take a slow sip of water and refresh your focus!"
    )
}

data class PomodoroPreset(
    val id: String,
    val label: String,
    val focusMinutes: Int,
    val shortBreakMinutes: Int,
    val longBreakMinutes: Int
) {
    companion object {
        val presets: List<PomodoroPreset> = listOf(
            PomodoroPreset("micro", "10/2", 10, 2, 5),
            PomodoroPreset("sprint", "15/3", 15, 3, 10),
            PomodoroPreset("classic", "25/5", 25, 5, 15),
            PomodoroPreset("deep", "45/10", 45, 10, 20)
        )
    }
}

data class FocusTimerState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val phase: FocusPhase = FocusPhase.FOCUS,
    val selectedMinutes: Int = 25,
    val selectedBreakMinutes: Int = 5,
    val selectedLongBreakMinutes: Int = 15,
    val cyclesBeforeLongBreak: Int = 4,
    val currentCycleIndex: Int = 1,
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val completedSessions: Int = 0,
    val totalFocusMinutesToday: Int = 0,
    val studyGoalLabel: String = "",
    val autoAdvanceBreaks: Boolean = false,
    val voiceCoachEnabled: Boolean = true,
    val activeBreakActivity: BreakActivity = BreakActivity.BREATHE,
    val encouragementLine: String = "Pick a study preset and let's focus together!",
    val encouragementTick: Long = 0L,
    val celebrationBanner: String? = null,
    val dailyGoalMinutes: Int = 60,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val recentSessions: List<com.example.service.PomodoroSessionEntry> = emptyList(),
    val showHistory: Boolean = false
) {
    val isBreakPhase: Boolean get() = phase == FocusPhase.BREAK || phase == FocusPhase.LONG_BREAK
    val hasActiveSession: Boolean get() = isRunning || isPaused || remainingSeconds < totalSeconds
    val progress: Float get() = if (totalSeconds > 0) (1f - remainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f) else 0f
}

enum class YunaRoom(
    val id: String,
    @StringRes val labelRes: Int
) {
    AUTO("auto", R.string.room_auto),
    GAMING_DESK("gaming_desk", R.string.room_gaming),
    STUDY_CAFE("study_cafe", R.string.room_study),
    WORK_STUDIO("work_studio", R.string.room_work),
    STARLIGHT_LOUNGE("starlight_lounge", R.string.room_chat);

    companion object {
        fun fromId(id: String?): YunaRoom =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class GameStats(
    val triviaBestScore: Int = 0,
    val triviaWinStreak: Int = 0,
    val wordChainBest: Int = 0,
    val twentyQWins: Int = 0,
    val twentyQStreak: Int = 0,
    val totalGamesPlayed: Int = 0
)

enum class DailyMood(
    val id: String,
    @StringRes val labelRes: Int,
    val expression: YunaExpression,
    val supportLine: String
) {
    HAPPY("happy", R.string.mood_happy, YunaExpression.HAPPY, "Yay! Love that bright energy today~"),
    CALM("calm", R.string.mood_calm, YunaExpression.IDLE, "Peaceful vibes~ Let's keep things cozy."),
    FOCUSED("focused", R.string.mood_focused, YunaExpression.THINKING, "Nice focus! I'm cheering you on~"),
    TIRED("tired", R.string.mood_tired, YunaExpression.SLEEPY, "Take it gentle today — water and tiny breaks help."),
    STRESSED("stressed", R.string.mood_stressed, YunaExpression.SURPRISED, "Deep breath! We can tackle one small thing at a time.");

    companion object {
        fun fromId(id: String?): DailyMood? =
            entries.firstOrNull { it.id == id }
    }
}

data class MoodEntry(
    val dayKey: String,
    val moodId: String
)

data class MoodCheckInState(
    val todayDayKey: String = "",
    val todayMood: DailyMood? = null,
    val streakDays: Int = 0,
    val lastCheckInDay: String = "",
    val recentEntries: List<MoodEntry> = emptyList()
)

data class YunaReminder(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val triggerAtMs: Long,
    val isAlarm: Boolean = false,
    val enabled: Boolean = true,
    val fired: Boolean = false
)

data class YunaUiState(
    val messages: List<ChatMessage> = emptyList(),
    val aiState: AiResponseState = AiResponseState.Idle,
    val expression: YunaExpression = YunaExpression.IDLE,
    val speechBubble: String = "Hi hi! I'm Yuna~ Tap me or say hello!",
    val selectedMode: YunaMode = YunaMode.CHAT,
    val selectedOutfit: YunaOutfit = YunaOutfit.SIGNATURE,
    val selectedRoom: YunaRoom = YunaRoom.AUTO,
    val memory: YunaMemory = YunaMemory(),
    val isDarkMode: Boolean = true,
    val autoWalkEnabled: Boolean = true,
    val danceToMusicEnabled: Boolean = true,
    val isMusicPlaying: Boolean = false,
    val chibiModeEnabled: Boolean = false,
    val nightGlowEnabled: Boolean = false,
    val pillowEnabled: Boolean = false,
    val selectedAccessory: YunaAccessory = YunaAccessory.NONE,
    val voiceRepliesEnabled: Boolean = true,
    val handsFreeMode: Boolean = false,
    val voiceCutenessOffset: Float = 0f,
    val syncFolderUri: String? = null,
    val syncFolderName: String? = null,
    val lastSyncLabel: String? = null,
    val isSleeping: Boolean = false,
    val isIdleLeaning: Boolean = false,
    val isYunaHidden: Boolean = false,
    val avatarScalePreset: Int = 1,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val partialTranscript: String = "",
    val isSharingScreen: Boolean = false,
    val hasScreenFrame: Boolean = false,
    val isLookingAtScreen: Boolean = false,
    val watchWithMe: WatchWithMeState = WatchWithMeState(),
    val liveCamera: LiveCameraState = LiveCameraState(),
    val pendingAttachment: PendingAttachmentUi? = null,
    val showPlusMenu: Boolean = false,
    val isFloatingOverlayActive: Boolean = false,
    val isFloatingOverlayHidden: Boolean = false,
    val calmModeEnabled: Boolean = false,
    val climbObjectsEnabled: Boolean = false,
    val ledgeServiceConnected: Boolean = false,
    val overlaySizeScale: Float = 1.0f,
    val overlayOpacity: Float = 1.0f,
    val bubbleDurationSeconds: Int = 30,
    val bubbleOpacity: Float = 0.95f,
    val pinnedBallShortcuts: List<String> = BallPinnedShortcut.DEFAULT_PINNED_IDS,
    val recentBallTool: RecentBallTool? = null,
    val chatExpanded: Boolean = true,
    val chatPanelFraction: Float = 0.40f,
    val showSettings: Boolean = false,
    val showAiModelsScreen: Boolean = false,
    val showVoiceScreen: Boolean = false,
    val showCallAssistantScreen: Boolean = false,
    val voiceSettings: VoiceSettingsState = VoiceSettingsState(),
    val callAssistant: CallAssistantState = CallAssistantState(),
    val showOutfitPicker: Boolean = false,
    val showMoodSheet: Boolean = false,
    val showRemindersSheet: Boolean = false,
    val showOutreachSheet: Boolean = false,
    val showMorningBriefing: Boolean = false,
    val showMotionPanel: Boolean = false,
    val showFocusPanel: Boolean = false,
    val aiModels: AiModelsState = AiModelsState(),
    val startedOfflineInAuto: Boolean = false,
    val pendingGeminiOffer: PendingGeminiFallbackPrompt? = null,
    val pendingOnlineSendPrompt: PendingOnlineSendPrompt? = null,
    val wakeWordEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.5f,
    val wakeWordPauseLowBattery: Boolean = true,
    val wakeWordStatus: WakeWordRuntimeStatus = WakeWordRuntimeStatus.OFF,
    val voskModelInstalled: Boolean = false,
    val reminders: List<YunaReminder> = emptyList(),
    val activeReminderAlert: YunaReminder? = null,
    val outreachLeads: List<OutreachLead> = emptyList(),
    val activeEmailDraft: OutreachEmailDraft? = null,
    val dailyTasks: List<DailyTask> = emptyList(),
    val briefingCity: String = "Nairobi",
    val weatherSnapshot: WeatherSnapshot = WeatherSnapshot(),
    val isLoadingWeather: Boolean = false,
    val focusTimer: FocusTimerState = FocusTimerState(),
    val activeGame: ActiveGameState? = null,
    val gameStats: GameStats = GameStats(),
    val moodCheckIn: MoodCheckInState = MoodCheckInState(),
    val pendingMemories: List<MemorySuggestion> = emptyList(),
    val memoryRecords: List<MemoryRecord> = emptyList(),
    val knowledgeDocs: List<KnowledgeDocument> = emptyList(),
    val actionLog: List<ActionLogEntry> = emptyList(),
    val webSearch: WebSearchState = WebSearchState(),
    val googleWorkspace: GoogleWorkspaceStatus = GoogleWorkspaceStatus(),
    val connectors: List<YunaConnector> = emptyList(),
    val includeWebConnectorsInSearch: Boolean = true,
    val pendingConnectorCall: PendingConnectorCallPrompt? = null,
    val connectorsBusyId: String? = null,
    val showConnectorDiagnosticsScreen: Boolean = false,
    val connectorDiagnostics: Map<String, ConnectorDiagnosticReport> = emptyMap(),
    val diagnosticRunningConnectorId: String? = null,
    val diagnosticsRunningAll: Boolean = false,
    val streaming: StreamingState = StreamingState(),
    val musicStudio: MusicStudioState = MusicStudioState(),
    val showToolsSheet: Boolean = false,
    val showStreamingStudio: Boolean = false,
    val showMusicStudio: Boolean = false,
    val showMemoryScreen: Boolean = false,
    val showKnowledgeScreen: Boolean = false,
    val showSkillsScreen: Boolean = false,
    val skills: List<YunaSkill> = emptyList(),
    val pendingSkillProposal: PendingSkillProposal? = null,
    val showIdeaLabScreen: Boolean = false,
    val ideaLab: IdeaLabUiState = IdeaLabUiState(),
    val showHandsModeSheet: Boolean = false,
    val handsMode: HandsModeUiState = HandsModeUiState(),
    val chattyModeEnabled: Boolean = false,
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val vrmState: VrmStageState = VrmStageState(),
    val avatarMask: AvatarMaskState = AvatarMaskState(),
    val showAvatarStageScreen: Boolean = false,
    val activeReaction: YunaAnimationSet? = null,
    val previewAnimationSet: YunaAnimationSet? = null,
    val snackMessage: String? = null,
    val snackActionLabel: String? = null,
    val quickDockTopIds: List<String> = listOf("timer", "memory", "reminders"),
    val reactionBurstId: Long = 0L,
    val selectedMainTab: MainTab = MainTab.YUNA,
    val isDefaultAssistant: Boolean = false,
    val assistContext: AssistContextSnapshot? = null,
    val lifeGoals: List<LifeGoal> = emptyList(),
    val inboxDrafts: List<InboxDraftItem> = emptyList(),
    val aegis: AegisConfig = AegisConfig(),
    val activeSwarm: SwarmRunState? = null,
    val swarmHistory: List<SwarmRunState> = emptyList(),
    val showMultiAgentSheet: Boolean = false
)
