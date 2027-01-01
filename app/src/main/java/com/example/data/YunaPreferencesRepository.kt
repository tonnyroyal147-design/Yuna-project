package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ActionLogCategory
import com.example.model.ActionLogEntry
import com.example.model.AegisConfig
import com.example.model.AiBrainMode
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderConfig
import com.example.model.CallAssistantMode
import com.example.model.CallAssistantState
import com.example.model.CallEventLog
import com.example.model.ChatMessage
import com.example.model.ConnectorKind
import com.example.model.ConnectorToolSchema
import com.example.model.DailyMood
import com.example.model.DailyTask
import com.example.model.GameStats
import com.example.model.InboxDraftChannel
import com.example.model.InboxDraftItem
import com.example.model.LeadStage
import com.example.model.LifeGoal
import com.example.model.LifeGoalArea
import com.example.model.MemoryRecord
import com.example.model.MessageSender
import com.example.model.MoodCheckInState
import com.example.model.MoodEntry
import com.example.model.OutreachLead
import com.example.model.UserVoiceProfile
import com.example.model.YunaAccessory
import com.example.model.YunaMemory
import com.example.model.YunaMode
import com.example.model.YunaOutfit
import com.example.model.YunaReminder
import com.example.model.ImportedPiperVoice
import com.example.model.VoicePresets
import com.example.model.VoiceSettingsState
import com.example.model.YunaConnector
import com.example.model.YunaRoom
import com.example.service.BallPinnedShortcut
import com.example.service.PinnedBallActionResolver
import com.example.service.RecentBallTool
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.yunaDataStore: DataStore<Preferences> by preferencesDataStore(name = "yuna_local_prefs")

data class YunaStoredData(
    val memory: YunaMemory = YunaMemory(),
    val selectedMode: YunaMode = YunaMode.CHAT,
    val selectedOutfit: YunaOutfit = YunaOutfit.SIGNATURE,
    val selectedRoom: YunaRoom = YunaRoom.AUTO,
    val isDarkMode: Boolean = false,
    val autoWalkEnabled: Boolean = true,
    val danceToMusicEnabled: Boolean = true,
    val chibiModeEnabled: Boolean = false,
    val nightGlowEnabled: Boolean = false,
    val pillowEnabled: Boolean = false,
    val selectedAccessory: YunaAccessory = YunaAccessory.NONE,
    val voiceRepliesEnabled: Boolean = true,
    val handsFreeMode: Boolean = false,
    val voiceCutenessOffset: Float = 0f,
    val syncFolderUri: String? = null,
    val syncFolderName: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val gameStats: GameStats = GameStats(),
    val moodCheckIn: MoodCheckInState = MoodCheckInState(),
    val reminders: List<YunaReminder> = emptyList(),
    val avatarScalePreset: Int = 1,
    val aiModels: AiModelsState = AiModelsState(),
    val wakeWordEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.5f,
    val wakeWordPauseLowBattery: Boolean = true,
    val outreachLeads: List<OutreachLead> = emptyList(),
    val dailyTasks: List<DailyTask> = emptyList(),
    val briefingCity: String = "Nairobi",
    val overlaySizeScale: Float = 1.0f,
    val overlayOpacity: Float = 1.0f,
    val overlayPosXFraction: Float = 0.78f,
    val overlayPosYFraction: Float = 0.72f,
    val overlayCalmMode: Boolean = false,
    val overlayClimbObjects: Boolean = false,
    val ballOnRightEdge: Boolean = true,
    val ballPosYFraction: Float = 0.62f,
    val bubbleDurationSeconds: Int = 30,
    val bubbleOpacity: Float = 0.95f,
    val pinnedBallShortcuts: List<String> = BallPinnedShortcut.DEFAULT_PINNED_IDS,
    val recentBallTool: RecentBallTool? = null,
    val voiceSettings: VoiceSettingsState = VoiceSettingsState(),
    val startedOfflineInAuto: Boolean = false,
    val memoryRecords: List<MemoryRecord> = emptyList(),
    val actionLog: List<ActionLogEntry> = emptyList(),
    val chattyModeEnabled: Boolean = false,
    val lastUpdateCheckAtMs: Long = 0L,
    val ignoredUpdateTag: String = "",
    val updateGithubRepo: String = "",
    val handsModeEnabled: Boolean = false,
    val handsAllowedPackages: Set<String> = emptySet(),
    val savedVrmFileName: String = "",
    val prefer2dYuna: Boolean = false,
    val connectors: List<YunaConnector> = emptyList(),
    val includeWebConnectorsInSearch: Boolean = true,
    val callAssistant: CallAssistantState = CallAssistantState(),
    val lifeGoals: List<LifeGoal> = emptyList(),
    val inboxDrafts: List<InboxDraftItem> = emptyList(),
    val aegis: AegisConfig = AegisConfig(),
    val seededMultiAgentSkill: Boolean = false,
    val seededCreatorSkills: Boolean = false
)

class YunaPreferencesRepository(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_PREFS = stringPreferencesKey("user_preferences")
        val SELECTED_MODE = stringPreferencesKey("selected_mode")
        val SELECTED_OUTFIT = stringPreferencesKey("selected_outfit")
        val SELECTED_ROOM = stringPreferencesKey("selected_room")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val AUTO_WALK = booleanPreferencesKey("auto_walk")
        val DANCE_TO_MUSIC = booleanPreferencesKey("dance_to_music")
        val CHIBI_MODE = booleanPreferencesKey("chibi_mode")
        val NIGHT_GLOW = booleanPreferencesKey("night_glow")
        val PILLOW_ENABLED = booleanPreferencesKey("pillow_enabled")
        val SELECTED_ACCESSORY = stringPreferencesKey("selected_accessory")
        val VOICE_REPLIES = booleanPreferencesKey("voice_replies")
        val HANDS_FREE_MODE = booleanPreferencesKey("hands_free_mode")
        val VOICE_CUTENESS = floatPreferencesKey("voice_cuteness_offset")
        val SYNC_FOLDER_URI = stringPreferencesKey("sync_folder_uri")
        val SYNC_FOLDER_NAME = stringPreferencesKey("sync_folder_name")
        val CHAT_HISTORY = stringPreferencesKey("chat_history_json")
        val GAME_STATS = stringPreferencesKey("game_stats_json")
        val MOOD_CHECKIN = stringPreferencesKey("mood_checkin_json")
        val REMINDERS = stringPreferencesKey("reminders_json")
        val AVATAR_SCALE = intPreferencesKey("avatar_scale_preset")
        val AI_MODELS_META = stringPreferencesKey("ai_models_metadata_json")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val WAKE_WORD_PAUSE_LOW_BATTERY = booleanPreferencesKey("wake_word_pause_low_battery")
        val OUTREACH_LEADS = stringPreferencesKey("outreach_leads_json")
        val DAILY_TASKS = stringPreferencesKey("daily_tasks_json")
        val BRIEFING_CITY = stringPreferencesKey("briefing_city")
        val OVERLAY_SIZE_SCALE = floatPreferencesKey("overlay_size_scale")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_POS_X = floatPreferencesKey("overlay_pos_x_fraction")
        val OVERLAY_POS_Y = floatPreferencesKey("overlay_pos_y_fraction")
        val OVERLAY_CALM_MODE = booleanPreferencesKey("overlay_calm_mode")
        val OVERLAY_CLIMB_OBJECTS = booleanPreferencesKey("overlay_climb_objects")
        val BALL_ON_RIGHT_EDGE = booleanPreferencesKey("ball_on_right_edge")
        val BALL_POS_Y = floatPreferencesKey("ball_pos_y_fraction")
        val BALL_BUBBLE_DURATION_SEC = intPreferencesKey("ball_bubble_duration_sec")
        val BALL_BUBBLE_OPACITY = floatPreferencesKey("ball_bubble_opacity")
        val BALL_PINNED_SHORTCUTS = stringPreferencesKey("ball_pinned_shortcuts_json")
        val BALL_RECENT_TOOL = stringPreferencesKey("ball_recent_tool_json")
        val VOICE_SETTINGS_META = stringPreferencesKey("voice_settings_meta_json")
        val STARTED_OFFLINE_IN_AUTO = booleanPreferencesKey("started_offline_in_auto")
        val MEMORY_RECORDS = stringPreferencesKey("memory_records_json")
        val ACTION_LOG = stringPreferencesKey("action_log_json")
        val CHATTY_MODE = booleanPreferencesKey("chatty_mode_enabled")
        val LAST_UPDATE_CHECK_MS = stringPreferencesKey("last_update_check_ms")
        val IGNORED_UPDATE_TAG = stringPreferencesKey("ignored_update_tag")
        val UPDATE_GITHUB_REPO = stringPreferencesKey("update_github_repo")
        val HANDS_MODE_ENABLED = booleanPreferencesKey("hands_mode_enabled")
        val HANDS_ALLOWED_PACKAGES = stringPreferencesKey("hands_allowed_packages_json")
        val SAVED_VRM_FILE_NAME = stringPreferencesKey("saved_vrm_file_name")
        val PREFER_2D_YUNA = booleanPreferencesKey("prefer_2d_yuna")
        val CONNECTORS_META = stringPreferencesKey("connectors_meta_json")
        val INCLUDE_WEB_CONNECTORS = booleanPreferencesKey("include_web_connectors_in_search")
        val CALL_ASSISTANT_META = stringPreferencesKey("call_assistant_meta_json")
        val LIFE_GOALS_JSON = stringPreferencesKey("life_goals_json")
        val INBOX_DRAFTS_JSON = stringPreferencesKey("inbox_drafts_json")
        val AEGIS_CONFIG_JSON = stringPreferencesKey("aegis_config_json")
        val SEEDED_MULTI_AGENT_SKILL = booleanPreferencesKey("seeded_multi_agent_skill")
        val SEEDED_CREATOR_SKILLS = booleanPreferencesKey("seeded_creator_skills")
    }

    val storedData: Flow<YunaStoredData> = context.yunaDataStore.data.map { prefs ->
        YunaStoredData(
            memory = YunaMemory(
                userName = prefs[Keys.USER_NAME].orEmpty(),
                preferences = prefs[Keys.USER_PREFS].orEmpty()
            ),
            selectedMode = YunaMode.fromId(prefs[Keys.SELECTED_MODE]),
            selectedOutfit = YunaOutfit.fromId(prefs[Keys.SELECTED_OUTFIT]),
            selectedRoom = YunaRoom.fromId(prefs[Keys.SELECTED_ROOM]),
            isDarkMode = prefs[Keys.DARK_MODE] ?: true,
            autoWalkEnabled = prefs[Keys.AUTO_WALK] ?: true,
            danceToMusicEnabled = prefs[Keys.DANCE_TO_MUSIC] ?: true,
            chibiModeEnabled = prefs[Keys.CHIBI_MODE] ?: false,
            nightGlowEnabled = prefs[Keys.NIGHT_GLOW] ?: false,
            pillowEnabled = prefs[Keys.PILLOW_ENABLED] ?: false,
            selectedAccessory = YunaAccessory.fromId(prefs[Keys.SELECTED_ACCESSORY]),
            voiceRepliesEnabled = prefs[Keys.VOICE_REPLIES] ?: true,
            handsFreeMode = prefs[Keys.HANDS_FREE_MODE] ?: false,
            voiceCutenessOffset = prefs[Keys.VOICE_CUTENESS] ?: 0f,
            syncFolderUri = prefs[Keys.SYNC_FOLDER_URI],
            syncFolderName = prefs[Keys.SYNC_FOLDER_NAME],
            messages = decodeMessages(prefs[Keys.CHAT_HISTORY].orEmpty()),
            gameStats = decodeGameStats(prefs[Keys.GAME_STATS].orEmpty()),
            moodCheckIn = decodeMoodCheckIn(prefs[Keys.MOOD_CHECKIN].orEmpty()),
            reminders = decodeReminders(prefs[Keys.REMINDERS].orEmpty()),
            avatarScalePreset = (prefs[Keys.AVATAR_SCALE] ?: 1).coerceIn(0, 2),
            aiModels = decodeAiModelsMeta(prefs[Keys.AI_MODELS_META].orEmpty()),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWordSensitivity = (prefs[Keys.WAKE_WORD_SENSITIVITY] ?: 0.5f).coerceIn(0f, 1f),
            wakeWordPauseLowBattery = prefs[Keys.WAKE_WORD_PAUSE_LOW_BATTERY] ?: true,
            outreachLeads = decodeOutreachLeads(prefs[Keys.OUTREACH_LEADS].orEmpty()),
            dailyTasks = decodeDailyTasks(prefs[Keys.DAILY_TASKS].orEmpty()),
            briefingCity = prefs[Keys.BRIEFING_CITY]?.takeIf { it.isNotBlank() } ?: "Nairobi",
            overlaySizeScale = (prefs[Keys.OVERLAY_SIZE_SCALE] ?: 1.0f).coerceIn(0.6f, 1.4f),
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 1.0f).coerceIn(0.35f, 1.0f),
            overlayPosXFraction = (prefs[Keys.OVERLAY_POS_X] ?: 0.78f).coerceIn(0f, 1f),
            overlayPosYFraction = (prefs[Keys.OVERLAY_POS_Y] ?: 0.72f).coerceIn(0f, 1f),
            overlayCalmMode = prefs[Keys.OVERLAY_CALM_MODE] ?: false,
            overlayClimbObjects = prefs[Keys.OVERLAY_CLIMB_OBJECTS] ?: false,
            ballOnRightEdge = prefs[Keys.BALL_ON_RIGHT_EDGE] ?: true,
            ballPosYFraction = (prefs[Keys.BALL_POS_Y] ?: 0.62f).coerceIn(0f, 1f),
            bubbleDurationSeconds = (prefs[Keys.BALL_BUBBLE_DURATION_SEC] ?: 30).coerceIn(5, 60),
            bubbleOpacity = (prefs[Keys.BALL_BUBBLE_OPACITY] ?: 0.95f).coerceIn(0.35f, 1.0f),
            pinnedBallShortcuts = PinnedBallActionResolver.decodePinnedIds(prefs[Keys.BALL_PINNED_SHORTCUTS])
                ?: BallPinnedShortcut.DEFAULT_PINNED_IDS,
            recentBallTool = RecentBallTool.fromJsonString(prefs[Keys.BALL_RECENT_TOOL]),
            voiceSettings = decodeVoiceSettings(prefs[Keys.VOICE_SETTINGS_META].orEmpty()),
            startedOfflineInAuto = prefs[Keys.STARTED_OFFLINE_IN_AUTO] ?: false,
            memoryRecords = decodeMemoryRecords(prefs[Keys.MEMORY_RECORDS].orEmpty()),
            actionLog = decodeActionLog(prefs[Keys.ACTION_LOG].orEmpty()),
            chattyModeEnabled = prefs[Keys.CHATTY_MODE] ?: false,
            lastUpdateCheckAtMs = prefs[Keys.LAST_UPDATE_CHECK_MS]?.toLongOrNull() ?: 0L,
            ignoredUpdateTag = prefs[Keys.IGNORED_UPDATE_TAG].orEmpty(),
            updateGithubRepo = prefs[Keys.UPDATE_GITHUB_REPO].orEmpty(),
            handsModeEnabled = prefs[Keys.HANDS_MODE_ENABLED] ?: false,
            handsAllowedPackages = decodeStringSet(prefs[Keys.HANDS_ALLOWED_PACKAGES].orEmpty()),
            savedVrmFileName = prefs[Keys.SAVED_VRM_FILE_NAME].orEmpty(),
            prefer2dYuna = prefs[Keys.PREFER_2D_YUNA] ?: false,
            connectors = decodeConnectors(prefs[Keys.CONNECTORS_META].orEmpty()),
            includeWebConnectorsInSearch = prefs[Keys.INCLUDE_WEB_CONNECTORS] ?: true,
            callAssistant = decodeCallAssistant(prefs[Keys.CALL_ASSISTANT_META].orEmpty()),
            lifeGoals = decodeLifeGoals(prefs[Keys.LIFE_GOALS_JSON].orEmpty()),
            inboxDrafts = decodeInboxDrafts(prefs[Keys.INBOX_DRAFTS_JSON].orEmpty()),
            aegis = decodeAegisConfig(prefs[Keys.AEGIS_CONFIG_JSON].orEmpty()),
            seededMultiAgentSkill = prefs[Keys.SEEDED_MULTI_AGENT_SKILL] ?: false,
            seededCreatorSkills = prefs[Keys.SEEDED_CREATOR_SKILLS] ?: false
        )
    }

    suspend fun saveMemoryRecords(records: List<MemoryRecord>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.MEMORY_RECORDS] = encodeMemoryRecords(records.take(150))
        }
    }

    suspend fun saveActionLog(entries: List<ActionLogEntry>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.ACTION_LOG] = encodeActionLog(entries.take(100))
        }
    }

    suspend fun saveConnectors(connectors: List<YunaConnector>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.CONNECTORS_META] = encodeConnectors(connectors.take(24))
        }
    }

    suspend fun saveIncludeWebConnectors(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_WEB_CONNECTORS] = enabled
        }
    }

    suspend fun saveLifeGoals(goals: List<LifeGoal>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.LIFE_GOALS_JSON] = encodeLifeGoals(goals.take(40))
        }
    }

    suspend fun saveInboxDrafts(drafts: List<InboxDraftItem>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.INBOX_DRAFTS_JSON] = encodeInboxDrafts(drafts.take(60))
        }
    }

    suspend fun saveAegisConfig(config: AegisConfig) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.AEGIS_CONFIG_JSON] = encodeAegisConfig(config)
        }
    }

    suspend fun markMultiAgentSkillSeeded() {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SEEDED_MULTI_AGENT_SKILL] = true
        }
    }

    suspend fun markCreatorSkillsSeeded() {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SEEDED_CREATOR_SKILLS] = true
        }
    }

    suspend fun saveChattyMode(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.CHATTY_MODE] = enabled
        }
    }

    suspend fun saveLastUpdateCheckAtMs(timestampMs: Long) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = timestampMs.toString()
        }
    }

    suspend fun saveIgnoredUpdateTag(tag: String) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.IGNORED_UPDATE_TAG] = tag.trim().take(64)
        }
    }

    suspend fun saveUpdateGithubRepo(repoSlug: String) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.UPDATE_GITHUB_REPO] = repoSlug.trim().take(120)
        }
    }

    suspend fun saveHandsModeEnabled(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.HANDS_MODE_ENABLED] = enabled
        }
    }

    suspend fun saveHandsAllowedPackages(packages: Set<String>) {
        val arr = JSONArray()
        packages.sorted().forEach { arr.put(it) }
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.HANDS_ALLOWED_PACKAGES] = arr.toString()
        }
    }

    suspend fun saveVrmPreferences(savedFileName: String, prefer2dYuna: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SAVED_VRM_FILE_NAME] = savedFileName.trim().take(120)
            prefs[Keys.PREFER_2D_YUNA] = prefer2dYuna
        }
    }

    private fun decodeStringSet(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    suspend fun saveMemory(memory: YunaMemory) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = memory.userName.trim().take(60)
            prefs[Keys.USER_PREFS] = memory.preferences.trim().take(400)
        }
    }

    suspend fun saveMode(mode: YunaMode) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_MODE] = mode.id
        }
    }

    suspend fun saveOutfit(outfit: YunaOutfit) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_OUTFIT] = outfit.id
        }
    }

    suspend fun saveRoom(room: YunaRoom) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_ROOM] = room.id
        }
    }

    suspend fun saveDarkMode(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun saveAutoWalk(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.AUTO_WALK] = enabled
        }
    }

    suspend fun saveDanceToMusic(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.DANCE_TO_MUSIC] = enabled
        }
    }

    suspend fun saveChibiMode(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.CHIBI_MODE] = enabled
        }
    }

    suspend fun saveNightGlow(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.NIGHT_GLOW] = enabled
        }
    }

    suspend fun savePillowEnabled(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.PILLOW_ENABLED] = enabled
        }
    }

    suspend fun saveSelectedAccessory(accessory: YunaAccessory) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_ACCESSORY] = accessory.id
        }
    }

    suspend fun saveVoiceReplies(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.VOICE_REPLIES] = enabled
        }
    }

    suspend fun saveHandsFreeMode(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.HANDS_FREE_MODE] = enabled
        }
    }

    suspend fun saveGameStats(stats: GameStats) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.GAME_STATS] = encodeGameStats(stats)
        }
    }

    suspend fun saveMoodCheckIn(moodState: MoodCheckInState) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.MOOD_CHECKIN] = encodeMoodCheckIn(moodState)
        }
    }

    suspend fun saveReminders(reminders: List<YunaReminder>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.REMINDERS] = encodeReminders(reminders.takeLast(30))
        }
    }

    suspend fun saveAvatarScalePreset(preset: Int) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.AVATAR_SCALE] = preset.coerceIn(0, 2)
        }
    }

    suspend fun saveAiModelsMeta(state: AiModelsState) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.AI_MODELS_META] = encodeAiModelsMeta(state)
        }
    }

    suspend fun saveStartedOfflineInAuto(startedOffline: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.STARTED_OFFLINE_IN_AUTO] = startedOffline
        }
    }

    suspend fun saveWakeWordEnabled(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD_ENABLED] = enabled
        }
    }

    suspend fun saveWakeWordSensitivity(sensitivity: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0f, 1f)
        }
    }

    suspend fun saveWakeWordPauseLowBattery(pause: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD_PAUSE_LOW_BATTERY] = pause
        }
    }

    suspend fun saveOutreachLeads(leads: List<OutreachLead>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OUTREACH_LEADS] = encodeOutreachLeads(leads.takeLast(80))
        }
    }

    suspend fun saveDailyTasks(tasks: List<DailyTask>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.DAILY_TASKS] = encodeDailyTasks(tasks.take(3))
        }
    }

    suspend fun saveBriefingCity(city: String) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.BRIEFING_CITY] = city.trim().take(60).ifBlank { "Nairobi" }
        }
    }

    suspend fun saveOverlaySizeScale(scale: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_SIZE_SCALE] = scale.coerceIn(0.6f, 1.4f)
        }
    }

    suspend fun saveOverlayOpacity(opacity: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 1.0f)
        }
    }

    suspend fun saveBubbleDurationSeconds(seconds: Int) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.BALL_BUBBLE_DURATION_SEC] = seconds.coerceIn(5, 60)
        }
    }

    suspend fun saveBubbleOpacity(opacity: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.BALL_BUBBLE_OPACITY] = opacity.coerceIn(0.35f, 1.0f)
        }
    }

    suspend fun savePinnedBallShortcuts(ids: List<String>) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.BALL_PINNED_SHORTCUTS] = PinnedBallActionResolver.encodePinnedIds(ids)
        }
    }

    suspend fun saveRecentBallTool(tool: RecentBallTool?) {
        context.yunaDataStore.edit { prefs ->
            if (tool == null) {
                prefs.remove(Keys.BALL_RECENT_TOOL)
            } else {
                prefs[Keys.BALL_RECENT_TOOL] = tool.toJsonString()
            }
        }
    }

    suspend fun saveOverlayPosition(xFraction: Float, yFraction: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_POS_X] = xFraction.coerceIn(0f, 1f)
            prefs[Keys.OVERLAY_POS_Y] = yFraction.coerceIn(0f, 1f)
        }
    }

    suspend fun saveOverlayCalmMode(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_CALM_MODE] = enabled
        }
    }

    suspend fun saveOverlayClimbObjects(enabled: Boolean) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_CLIMB_OBJECTS] = enabled
        }
    }

    suspend fun saveBallPosition(onRightEdge: Boolean, yFraction: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.BALL_ON_RIGHT_EDGE] = onRightEdge
            prefs[Keys.BALL_POS_Y] = yFraction.coerceIn(0f, 1f)
        }
    }

    suspend fun saveVoiceCuteness(offset: Float) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.VOICE_CUTENESS] = offset.coerceIn(-0.14f, 0.22f)
        }
    }

    suspend fun saveVoiceSettings(settings: VoiceSettingsState) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.VOICE_SETTINGS_META] = encodeVoiceSettings(settings)
        }
    }

    suspend fun saveCallAssistant(state: CallAssistantState) {
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.CALL_ASSISTANT_META] = encodeCallAssistant(state)
        }
    }

    suspend fun saveSyncFolder(uri: String?, name: String?) {
        context.yunaDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.SYNC_FOLDER_URI)
                prefs.remove(Keys.SYNC_FOLDER_NAME)
            } else {
                prefs[Keys.SYNC_FOLDER_URI] = uri
                prefs[Keys.SYNC_FOLDER_NAME] = name.orEmpty().ifBlank { "Selected folder" }
            }
        }
    }

    suspend fun saveMessages(messages: List<ChatMessage>) {
        // Keep the latest 60 messages to keep DataStore compact and fast
        val bounded = messages.filterNot { it.isError }.takeLast(60)
        context.yunaDataStore.edit { prefs ->
            prefs[Keys.CHAT_HISTORY] = encodeMessages(bounded)
        }
    }

    suspend fun clearChatHistory() {
        context.yunaDataStore.edit { prefs ->
            prefs.remove(Keys.CHAT_HISTORY)
            prefs.remove(Keys.STARTED_OFFLINE_IN_AUTO)
        }
    }

    suspend fun forgetMe() {
        context.yunaDataStore.edit { prefs ->
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.USER_PREFS)
            prefs.remove(Keys.CHAT_HISTORY)
            prefs.remove(Keys.STARTED_OFFLINE_IN_AUTO)
        }
    }

    private fun encodeMessages(messages: List<ChatMessage>): String {
        val array = JSONArray()
        for (msg in messages) {
            val obj = JSONObject()
                .put("id", msg.id)
                .put("sender", msg.sender.name)
                .put("text", msg.text)
                .put("ts", msg.timestampMs)
                .put("screen", msg.hasScreenAttachment)
            if (!msg.modelLabel.isNullOrBlank()) {
                obj.put("model", msg.modelLabel)
            }
            if (msg.sourceFiles.isNotEmpty()) {
                val srcArr = JSONArray()
                msg.sourceFiles.forEach { srcArr.put(it) }
                obj.put("sources", srcArr)
            }
            msg.connectorCard?.let { card ->
                obj.put(
                    "connectorCard",
                    JSONObject()
                        .put("connectorId", card.connectorId)
                        .put("connectorName", card.connectorName)
                        .put("toolName", card.toolName)
                        .put("argumentsJson", card.argumentsJson)
                        .put("sourceUrl", card.sourceUrl)
                        .put("outputText", card.outputText.take(4000))
                        .put("isError", card.isError)
                )
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeMessages(json: String): List<ChatMessage> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val sender = runCatching {
                        MessageSender.valueOf(obj.optString("sender", MessageSender.YUNA.name))
                    }.getOrDefault(MessageSender.YUNA)
                    val model = obj.optString("model").takeIf { it.isNotBlank() }
                    val sources = buildList {
                        obj.optJSONArray("sources")?.let { arr ->
                            for (j in 0 until arr.length()) {
                                arr.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    val cardObj = obj.optJSONObject("connectorCard")
                    val connectorCard = cardObj?.let {
                        com.example.model.ConnectorToolCardData(
                            connectorId = it.optString("connectorId"),
                            connectorName = it.optString("connectorName"),
                            toolName = it.optString("toolName"),
                            argumentsJson = it.optString("argumentsJson", "{}"),
                            sourceUrl = it.optString("sourceUrl"),
                            outputText = it.optString("outputText"),
                            isError = it.optBoolean("isError", false)
                        )
                    }
                    add(
                        ChatMessage(
                            id = obj.optString("id"),
                            sender = sender,
                            text = obj.optString("text"),
                            timestampMs = obj.optLong("ts", System.currentTimeMillis()),
                            hasScreenAttachment = obj.optBoolean("screen", false),
                            isError = connectorCard?.isError == true,
                            modelLabel = model,
                            sourceFiles = sources,
                            connectorCard = connectorCard
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeGameStats(stats: GameStats): String =
        JSONObject()
            .put("triviaBest", stats.triviaBestScore)
            .put("triviaStreak", stats.triviaWinStreak)
            .put("wordChainBest", stats.wordChainBest)
            .put("twentyQWins", stats.twentyQWins)
            .put("twentyQStreak", stats.twentyQStreak)
            .put("totalPlayed", stats.totalGamesPlayed)
            .toString()

    private fun decodeGameStats(json: String): GameStats {
        if (json.isBlank()) return GameStats()
        return runCatching {
            val obj = JSONObject(json)
            GameStats(
                triviaBestScore = obj.optInt("triviaBest", 0),
                triviaWinStreak = obj.optInt("triviaStreak", 0),
                wordChainBest = obj.optInt("wordChainBest", 0),
                twentyQWins = obj.optInt("twentyQWins", 0),
                twentyQStreak = obj.optInt("twentyQStreak", 0),
                totalGamesPlayed = obj.optInt("totalPlayed", 0)
            )
        }.getOrDefault(GameStats())
    }

    private fun encodeMoodCheckIn(state: MoodCheckInState): String {
        val entriesArr = JSONArray()
        for (e in state.recentEntries.takeLast(14)) {
            entriesArr.put(JSONObject().put("day", e.dayKey).put("mood", e.moodId))
        }
        return JSONObject()
            .put("streak", state.streakDays)
            .put("lastDay", state.lastCheckInDay)
            .put("entries", entriesArr)
            .toString()
    }

    private fun decodeMoodCheckIn(json: String): MoodCheckInState {
        if (json.isBlank()) return MoodCheckInState()
        return runCatching {
            val obj = JSONObject(json)
            val arr = obj.optJSONArray("entries")
            val entries = buildList<MoodEntry> {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val day = item.optString("day")
                        val mood = item.optString("mood")
                        if (day.isNotBlank() && mood.isNotBlank()) {
                            add(MoodEntry(day, mood))
                        }
                    }
                }
            }
            val lastDay = obj.optString("lastDay")
            MoodCheckInState(
                todayMood = null,
                streakDays = obj.optInt("streak", 0),
                lastCheckInDay = lastDay,
                recentEntries = entries
            )
        }.getOrDefault(MoodCheckInState())
    }

    private fun encodeReminders(reminders: List<YunaReminder>): String {
        val arr = JSONArray()
        for (r in reminders) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("msg", r.message)
                    .put("at", r.triggerAtMs)
                    .put("alarm", r.isAlarm)
                    .put("enabled", r.enabled)
                    .put("fired", r.fired)
            )
        }
        return arr.toString()
    }

    private fun decodeReminders(json: String): List<YunaReminder> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val msg = o.optString("msg")
                    if (msg.isNotBlank()) {
                        add(
                            YunaReminder(
                                id = o.optString("id"),
                                message = msg,
                                triggerAtMs = o.optLong("at", 0L),
                                isAlarm = o.optBoolean("alarm", false),
                                enabled = o.optBoolean("enabled", true),
                                fired = o.optBoolean("fired", false)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    // Stores only non-secret provider names, model IDs, brain mode, private mode, custom base URL, and local model file metadata — NEVER API keys.
    private fun encodeAiModelsMeta(state: AiModelsState): String {
        val configsObj = JSONObject()
        AiProvider.entries.forEach { provider ->
            val cfg = state.configFor(provider)
            configsObj.put(
                provider.id,
                JSONObject()
                    .put("model", cfg.modelName)
                    .put("baseUrl", if (provider.requiresCustomBaseUrl) cfg.customBaseUrl else "")
            )
        }
        val onDeviceObj = JSONObject()
            .put("fileName", state.onDevice.fileName)
            .put("filePath", state.onDevice.filePath)
            .put("fileSizeBytes", state.onDevice.fileSizeBytes)
            .put("wifiOnlyDownloads", state.onDevice.wifiOnlyDownloads)
        return JSONObject()
            .put("quick", state.quickProvider.id)
            .put("hard", state.hardProvider.id)
            .put("brainMode", state.brainMode.id)
            .put("privateMode", state.privateModeEnabled)
            .put("configs", configsObj)
            .put("onDevice", onDeviceObj)
            .toString()
    }

    private fun decodeAiModelsMeta(json: String): AiModelsState {
        if (json.isBlank()) return AiModelsState()
        return runCatching {
            val obj = JSONObject(json)
            val quick = AiProvider.fromId(obj.optString("quick"))
            val hard = AiProvider.fromId(obj.optString("hard"))
            val brainMode = AiBrainMode.fromId(obj.optString("brainMode"))
            val privateMode = obj.optBoolean("privateMode", false)
            val cfgObj = obj.optJSONObject("configs")
            val configs = AiProvider.entries.associateWith { provider ->
                val item = cfgObj?.optJSONObject(provider.id)
                val model = item?.optString("model").orEmpty().ifBlank { provider.defaultQuickModel }
                val baseUrl = if (provider.requiresCustomBaseUrl) {
                    item?.optString("baseUrl").orEmpty()
                } else {
                    provider.defaultBaseUrl
                }
                AiProviderConfig(
                    modelName = model,
                    customBaseUrl = baseUrl
                )
            }
            val odObj = obj.optJSONObject("onDevice")
            val onDevice = com.example.model.OnDeviceModelState(
                fileName = odObj?.optString("fileName").orEmpty(),
                filePath = odObj?.optString("filePath").orEmpty(),
                fileSizeBytes = odObj?.optLong("fileSizeBytes", 0L)?.coerceAtLeast(0L) ?: 0L,
                wifiOnlyDownloads = odObj?.optBoolean("wifiOnlyDownloads", true) ?: true
            )
            AiModelsState(
                quickProvider = quick,
                hardProvider = hard,
                brainMode = brainMode,
                privateModeEnabled = privateMode,
                configs = configs,
                onDevice = onDevice
            )
        }.getOrDefault(AiModelsState())
    }

    private fun encodeOutreachLeads(leads: List<OutreachLead>): String {
        val arr = JSONArray()
        for (lead in leads) {
            arr.put(
                JSONObject()
                    .put("id", lead.id)
                    .put("company", lead.company)
                    .put("contact", lead.contactName)
                    .put("email", lead.email)
                    .put("pitch", lead.servicePitch)
                    .put("notes", lead.notes)
                    .put("stage", lead.stage.id)
                    .put("followUp", lead.followUpAtMs)
                    .put("draftSubject", lead.draftSubject)
                    .put("draftBody", lead.draftBody)
                    .put("created", lead.createdAtMs)
            )
        }
        return arr.toString()
    }

    private fun decodeOutreachLeads(json: String): List<OutreachLead> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val company = o.optString("company")
                    if (company.isNotBlank()) {
                        add(
                            OutreachLead(
                                id = o.optString("id"),
                                company = company,
                                contactName = o.optString("contact"),
                                email = o.optString("email"),
                                servicePitch = o.optString("pitch"),
                                notes = o.optString("notes"),
                                stage = LeadStage.fromId(o.optString("stage")),
                                followUpAtMs = o.optLong("followUp", 0L),
                                draftSubject = o.optString("draftSubject"),
                                draftBody = o.optString("draftBody"),
                                createdAtMs = o.optLong("created", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeDailyTasks(tasks: List<DailyTask>): String {
        val arr = JSONArray()
        for (task in tasks) {
            arr.put(
                JSONObject()
                    .put("id", task.id)
                    .put("title", task.title)
                    .put("done", task.done)
            )
        }
        return arr.toString()
    }

    private fun decodeDailyTasks(json: String): List<DailyTask> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val title = o.optString("title")
                    if (title.isNotBlank()) {
                        add(
                            DailyTask(
                                id = o.optString("id"),
                                title = title,
                                done = o.optBoolean("done", false)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeVoiceSettings(s: VoiceSettingsState): String {
        val piperArr = JSONArray()
        for (v in s.importedPiperVoices) {
            piperArr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("name", v.name)
                    .put("modelFile", v.modelFileName)
                    .put("sampleRate", v.sampleRate)
                    .put("lang", v.language)
                    .put("speakers", v.numSpeakers)
                    .put("size", v.totalSizeBytes)
                    .put("dir", v.dirPath)
            )
        }
        val userVoiceArr = JSONArray()
        for (uv in s.userVoiceProfiles) {
            userVoiceArr.put(
                JSONObject()
                    .put("id", uv.id)
                    .put("name", uv.name)
                    .put("path", uv.sampleFilePath)
                    .put("dur", uv.durationSec.toDouble())
                    .put("pitchHz", uv.estimatedPitchHz?.toDouble() ?: -1.0)
                    .put("pitchFactor", uv.suggestedPitchFactor.toDouble())
                    .put("speedFactor", uv.suggestedSpeedFactor.toDouble())
                    .put("elevenVoiceId", uv.elevenVoiceId)
                    .put("consent", uv.consentConfirmed)
                    .put("ts", uv.createdAtMs)
            )
        }
        val hiddenArr = JSONArray()
        s.hiddenVoiceIds.forEach { hiddenArr.put(it) }
        return JSONObject()
            .put("selectedVoiceId", s.selectedVoiceId)
            .put("selectedPhoneEngine", s.selectedPhoneEngine)
            .put("speed", s.speed.toDouble())
            .put("pitch", s.pitch.toDouble())
            .put("stylePrompt", s.stylePrompt.take(160))
            .put("autoSwitchLanguage", s.autoSwitchLanguage)
            .put("preferredLanguageTag", s.preferredLanguageTag)
            .put("elevenCustomId", s.elevenLabsCustomVoiceId.take(80))
            .put("elevenCustomName", s.elevenLabsCustomVoiceName.take(60))
            .put("hiddenVoiceIds", hiddenArr)
            .put("piperVoices", piperArr)
            .put("userVoices", userVoiceArr)
            .toString()
    }

    private fun decodeVoiceSettings(json: String): VoiceSettingsState {
        if (json.isBlank()) return VoiceSettingsState()
        return runCatching {
            val o = JSONObject(json)
            val hidden = mutableSetOf<String>()
            o.optJSONArray("hiddenVoiceIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { hidden.add(it) }
                }
            }
            val piperList = buildList {
                o.optJSONArray("piperVoices")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        val dir = item.optString("dir")
                        val modelFile = item.optString("modelFile")
                        if (id.isNotBlank() && dir.isNotBlank() && modelFile.isNotBlank()) {
                            add(
                                ImportedPiperVoice(
                                    id = id,
                                    name = item.optString("name").ifBlank { "Piper Voice" },
                                    modelFileName = modelFile,
                                    sampleRate = item.optInt("sampleRate", 22050).coerceIn(8000, 48000),
                                    language = item.optString("lang").ifBlank { "en" },
                                    numSpeakers = item.optInt("speakers", 1).coerceAtLeast(1),
                                    totalSizeBytes = item.optLong("size", 0L).coerceAtLeast(0L),
                                    dirPath = dir
                                )
                            )
                        }
                    }
                }
            }
            val userVoiceList = buildList {
                o.optJSONArray("userVoices")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        val path = item.optString("path")
                        if (id.isNotBlank() && path.isNotBlank()) {
                            val hz = item.optDouble("pitchHz", -1.0).toFloat()
                            add(
                                UserVoiceProfile(
                                    id = id,
                                    name = item.optString("name").ifBlank { "My Voice" },
                                    sampleFilePath = path,
                                    durationSec = item.optDouble("dur", 0.0).toFloat().coerceAtLeast(0f),
                                    estimatedPitchHz = if (hz > 0f) hz else null,
                                    suggestedPitchFactor = item.optDouble("pitchFactor", 1.0).toFloat().coerceIn(0.75f, 1.38f),
                                    suggestedSpeedFactor = item.optDouble("speedFactor", 1.0).toFloat().coerceIn(0.75f, 1.35f),
                                    elevenVoiceId = item.optString("elevenVoiceId"),
                                    consentConfirmed = item.optBoolean("consent", false),
                                    createdAtMs = item.optLong("ts", 0L)
                                )
                            )
                        }
                    }
                }
            }
            VoiceSettingsState(
                selectedVoiceId = o.optString("selectedVoiceId").ifBlank { VoicePresets.PHONE_DEFAULT_ID },
                selectedPhoneEngine = o.optString("selectedPhoneEngine"),
                speed = o.optDouble("speed", 1.0).toFloat().coerceIn(0.6f, 1.6f),
                pitch = o.optDouble("pitch", 1.0).toFloat().coerceIn(0.7f, 1.5f),
                stylePrompt = o.optString("stylePrompt", "soft, cheerful, calm").take(160),
                autoSwitchLanguage = o.optBoolean("autoSwitchLanguage", true),
                preferredLanguageTag = o.optString("preferredLanguageTag", "auto").ifBlank { "auto" },
                elevenLabsCustomVoiceId = o.optString("elevenCustomId"),
                elevenLabsCustomVoiceName = o.optString("elevenCustomName"),
                hiddenVoiceIds = hidden,
                importedPiperVoices = piperList,
                userVoiceProfiles = userVoiceList
            )
        }.getOrDefault(VoiceSettingsState())
    }

    private fun encodeCallAssistant(s: CallAssistantState): String {
        val logArr = JSONArray()
        for (item in s.callLogs.take(30)) {
            logArr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("ts", item.timestampMs)
                    .put("label", item.callerLabel.take(80))
                    .put("phone", item.phoneNumber.take(40))
                    .put("lang", item.languageCode.take(16))
                    .put("langName", item.languageName.take(40))
                    .put("action", item.actionTaken.take(80))
                    .put("greeting", item.greetingUsed.take(300))
                    .put("platform", item.platform.take(32))
                    .put("direction", item.direction.take(24))
                    .put("relationship", item.relationship.take(60))
                    .put("notes", item.notes.take(300))
                    .put("memo", item.memoAudioPath.take(200))
            )
        }
        return JSONObject()
            .put("enabled", s.enabled)
            .put("mode", s.mode.id)
            .put("autoAnswer", s.autoAnswerEnabled)
            .put("speaker", s.autoSpeakerphoneEnabled)
            .put("autoLang", s.autoSwitchLanguage)
            .put("langOverride", s.targetLanguageOverride)
            .put("greeting", s.defaultGreeting.take(320))
            .put("smsTemplate", s.smsFallbackTemplate.take(320))
            .put("logs", logArr)
            .toString()
    }

    private fun decodeCallAssistant(json: String): CallAssistantState {
        if (json.isBlank()) return CallAssistantState()
        return runCatching {
            val o = JSONObject(json)
            val logs = buildList {
                o.optJSONArray("logs")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        if (id.isNotBlank()) {
                            add(
                                CallEventLog(
                                    id = id,
                                    timestampMs = item.optLong("ts", 0L),
                                    callerLabel = item.optString("label").ifBlank { "Caller" },
                                    phoneNumber = item.optString("phone"),
                                    languageCode = item.optString("lang").ifBlank { "en-US" },
                                    languageName = item.optString("langName").ifBlank { "English" },
                                    actionTaken = item.optString("action").ifBlank { "Notified" },
                                    greetingUsed = item.optString("greeting"),
                                    platform = item.optString("platform").ifBlank { "Phone" },
                                    direction = item.optString("direction").ifBlank { "Incoming" },
                                    relationship = item.optString("relationship"),
                                    notes = item.optString("notes"),
                                    memoAudioPath = item.optString("memo")
                                )
                            )
                        }
                    }
                }
            }
            val defaultState = CallAssistantState()
            CallAssistantState(
                enabled = o.optBoolean("enabled", false),
                mode = CallAssistantMode.fromId(o.optString("mode")),
                autoAnswerEnabled = o.optBoolean("autoAnswer", false),
                autoSpeakerphoneEnabled = o.optBoolean("speaker", true),
                autoSwitchLanguage = o.optBoolean("autoLang", true),
                targetLanguageOverride = o.optString("langOverride", "auto").ifBlank { "auto" },
                defaultGreeting = o.optString("greeting").ifBlank { defaultState.defaultGreeting },
                smsFallbackTemplate = o.optString("smsTemplate").ifBlank { defaultState.smsFallbackTemplate },
                callLogs = logs
            )
        }.getOrDefault(CallAssistantState())
    }

    private fun encodeMemoryRecords(records: List<MemoryRecord>): String {
        val arr = JSONArray()
        for (rec in records) {
            arr.put(
                JSONObject()
                    .put("id", rec.id)
                    .put("text", rec.text.take(300))
                    .put("source", rec.source.take(40))
                    .put("category", rec.category.take(32))
                    .put("ts", rec.createdAtMs)
            )
        }
        return arr.toString()
    }

    private fun decodeMemoryRecords(json: String): List<MemoryRecord> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = o.optString("text").trim()
                    if (text.isNotBlank()) {
                        add(
                            MemoryRecord(
                                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                text = text,
                                source = o.optString("source").ifBlank { "Manual" },
                                category = o.optString("category").ifBlank { "Note" },
                                createdAtMs = o.optLong("ts", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeActionLog(entries: List<ActionLogEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("cat", e.category.name)
                    .put("title", e.title.take(120))
                    .put("detail", e.detail.take(180))
                    .put("ts", e.timestampMs)
            )
        }
        return arr.toString()
    }

    private fun decodeActionLog(json: String): List<ActionLogEntry> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cat = runCatching {
                        ActionLogCategory.valueOf(o.optString("cat", ActionLogCategory.TOOL.name))
                    }.getOrDefault(ActionLogCategory.TOOL)
                    val title = o.optString("title").trim()
                    if (title.isNotBlank()) {
                        add(
                            ActionLogEntry(
                                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                category = cat,
                                title = title,
                                detail = o.optString("detail"),
                                timestampMs = o.optLong("ts", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeConnectors(connectors: List<YunaConnector>): String {
        val arr = JSONArray()
        for (c in connectors) {
            val toolsArr = JSONArray()
            for (t in c.discoveredTools.take(25)) {
                toolsArr.put(
                    JSONObject()
                        .put("name", t.name)
                        .put("desc", t.description.take(240))
                        .put("schema", t.inputSchemaJson.take(600))
                        .put("enabled", t.enabled)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name.take(80))
                    .put("kind", c.kind.id)
                    .put("url", c.endpointUrl.take(400))
                    .put("desc", c.description.take(240))
                    .put("authHdr", c.authHeaderName.take(64))
                    .put("authPre", c.authPrefix.take(24))
                    .put("hasTok", c.hasToken)
                    .put("enabled", c.isEnabled)
                    .put("autoChat", c.autoIncludeInChat)
                    .put("confirm", c.requireConfirm)
                    .put("tools", toolsArr)
                    .put("status", c.lastStatus.take(180))
                    .put("ts", c.lastConnectedAtMs)
            )
        }
        return arr.toString()
    }

    private fun decodeConnectors(json: String): List<YunaConnector> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val url = o.optString("url").trim()
                    if (name.isBlank() || url.isBlank()) continue
                    val toolsJson = o.optJSONArray("tools") ?: JSONArray()
                    val tools = buildList {
                        for (j in 0 until toolsJson.length()) {
                            val to = toolsJson.optJSONObject(j) ?: continue
                            val tName = to.optString("name").trim()
                            if (tName.isNotBlank()) {
                                add(
                                    ConnectorToolSchema(
                                        name = tName,
                                        description = to.optString("desc"),
                                        inputSchemaJson = to.optString("schema").ifBlank { "{}" },
                                        enabled = to.optBoolean("enabled", true)
                                    )
                                )
                            }
                        }
                    }
                    add(
                        YunaConnector(
                            id = o.optString("id").ifBlank { "conn_${java.util.UUID.randomUUID().toString().take(8)}" },
                            name = name,
                            kind = ConnectorKind.fromId(o.optString("kind")),
                            endpointUrl = url,
                            description = o.optString("desc"),
                            authHeaderName = o.optString("authHdr").ifBlank { "Authorization" },
                            authPrefix = o.optString("authPre").ifBlank { "Bearer" },
                            hasToken = o.optBoolean("hasTok", false),
                            isEnabled = o.optBoolean("enabled", true),
                            autoIncludeInChat = o.optBoolean("autoChat", true),
                            requireConfirm = o.optBoolean("confirm", true),
                            discoveredTools = tools,
                            lastStatus = o.optString("status"),
                            lastConnectedAtMs = o.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeLifeGoals(goals: List<LifeGoal>): String {
        val arr = JSONArray()
        goals.forEach { g ->
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("title", g.title.take(160))
                    .put("area", g.area.id)
                    .put("nextStep", g.nextStep.take(200))
                    .put("progress", g.progressPercent.coerceIn(0, 100))
                    .put("active", g.isActive)
                    .put("ts", g.updatedAtMs)
            )
        }
        return arr.toString()
    }

    private fun decodeLifeGoals(json: String): List<LifeGoal> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    if (title.isBlank()) continue
                    add(
                        LifeGoal(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = title,
                            area = LifeGoalArea.fromId(o.optString("area")),
                            nextStep = o.optString("nextStep"),
                            progressPercent = o.optInt("progress", 0).coerceIn(0, 100),
                            isActive = o.optBoolean("active", true),
                            updatedAtMs = o.optLong("ts", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeInboxDrafts(drafts: List<InboxDraftItem>): String {
        val arr = JSONArray()
        drafts.forEach { d ->
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("channel", d.channel.id)
                    .put("recipient", d.recipient.take(100))
                    .put("handle", d.recipientHandle.take(120))
                    .put("subject", d.subject.take(160))
                    .put("body", d.body.take(1500))
                    .put("ts", d.createdAtMs)
                    .put("opened", d.isSentOpened)
            )
        }
        return arr.toString()
    }

    private fun decodeInboxDrafts(json: String): List<InboxDraftItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val recipient = o.optString("recipient").trim()
                    val body = o.optString("body").trim()
                    if (recipient.isBlank() && body.isBlank()) continue
                    val channel = InboxDraftChannel.entries.firstOrNull {
                        it.id.equals(o.optString("channel"), ignoreCase = true)
                    } ?: InboxDraftChannel.SMS
                    add(
                        InboxDraftItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            channel = channel,
                            recipient = recipient.ifBlank { "Draft" },
                            recipientHandle = o.optString("handle"),
                            subject = o.optString("subject"),
                            body = body,
                            createdAtMs = o.optLong("ts", System.currentTimeMillis()),
                            isSentOpened = o.optBoolean("opened", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeAegisConfig(config: AegisConfig): String =
        JSONObject()
            .put("firewall", config.firewallEnabled)
            .put("scanUntrusted", config.scanUntrustedData)
            .put("strictSandbox", config.strictAgentSandbox)
            .put("blockedCount", config.threatsBlockedCount.coerceAtLeast(0))
            .toString()

    private fun decodeAegisConfig(json: String): AegisConfig {
        if (json.isBlank()) return AegisConfig()
        return runCatching {
            val o = JSONObject(json)
            AegisConfig(
                firewallEnabled = o.optBoolean("firewall", true),
                scanUntrustedData = o.optBoolean("scanUntrusted", true),
                strictAgentSandbox = o.optBoolean("strictSandbox", true),
                threatsBlockedCount = o.optInt("blockedCount", 0).coerceAtLeast(0)
            )
        }.getOrDefault(AegisConfig())
    }
}
