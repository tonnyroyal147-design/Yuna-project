package com.example.model

enum class CallAssistantMode(val id: String, val label: String) {
    OFF("off", "Off"),
    ALL("all", "All incoming"),
    UNKNOWN_ONLY("unknown_only", "Unknown callers");

    companion object {
        fun fromId(id: String?): CallAssistantMode =
            entries.firstOrNull { it.id == id } ?: UNKNOWN_ONLY
    }
}

enum class CallPlatform(
    val id: String,
    val displayName: String,
    val packageName: String,
    val aliases: List<String>
) {
    PHONE("phone", "Phone", "", listOf("phone", "cellular", "mobile", "dialer", "sim")),
    WHATSAPP("whatsapp", "WhatsApp", "com.whatsapp", listOf("whatsapp", "whats app", "wa")),
    TELEGRAM("telegram", "Telegram", "org.telegram.messenger", listOf("telegram", "tg")),
    INSTAGRAM("instagram", "Instagram", "com.instagram.android", listOf("instagram", "insta", "ig")),
    MESSENGER("messenger", "Messenger", "com.facebook.orca", listOf("messenger", "facebook messenger", "fb messenger", "facebook")),
    SIGNAL("signal", "Signal", "org.thoughtcrime.securesms", listOf("signal")),
    DISCORD("discord", "Discord", "com.discord", listOf("discord")),
    VIBER("viber", "Viber", "com.viber.voip", listOf("viber")),
    LINE("line", "LINE", "jp.naver.line.android", listOf("line")),
    ZOOM("zoom", "Zoom", "us.zoom.videomeetings", listOf("zoom")),
    MEET("meet", "Google Meet", "com.google.android.apps.tachyon", listOf("google meet", "meet", "duo"));

    companion object {
        fun fromId(id: String?): CallPlatform =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.displayName.equals(id, ignoreCase = true) } ?: PHONE

        fun parseFromText(raw: String?): CallPlatform? {
            val lower = raw?.trim()?.lowercase().orEmpty()
            if (lower.isBlank()) return null
            return entries.firstOrNull { platform ->
                platform.aliases.any { alias -> lower == alias || lower.contains(alias) }
            }
        }
    }
}

enum class CallDirection(val id: String, val label: String) {
    INCOMING("incoming", "Incoming"),
    OUTGOING("outgoing", "Outgoing"),
    ANSWERED("answered", "Answered"),
    TESTED("tested", "Tested")
}

data class DetectedLanguage(
    val bcp47Tag: String,
    val iso639: String,
    val displayName: String,
    val confidence: Float
)

data class UserVoiceProfile(
    val id: String,
    val name: String,
    val sampleFilePath: String,
    val durationSec: Float,
    val estimatedPitchHz: Float? = null,
    val suggestedPitchFactor: Float = 1.0f,
    val suggestedSpeedFactor: Float = 1.0f,
    val elevenVoiceId: String = "",
    val consentConfirmed: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val isClonedOnline: Boolean
        get() = elevenVoiceId.isNotBlank()
}

data class CallerPersonProfile(
    val id: String,
    val displayName: String,
    val phoneOrHandle: String = "",
    val relationship: String = "",
    val preferredPlatform: String = CallPlatform.PHONE.displayName,
    val notes: String = "",
    val callCount: Int = 1,
    val lastCalledAtMs: Long = System.currentTimeMillis()
)

data class CallEventLog(
    val id: String,
    val timestampMs: Long,
    val callerLabel: String,
    val phoneNumber: String,
    val languageCode: String,
    val languageName: String,
    val actionTaken: String,
    val greetingUsed: String,
    val platform: String = CallPlatform.PHONE.displayName,
    val direction: String = CallDirection.INCOMING.label,
    val relationship: String = "",
    val notes: String = "",
    val memoAudioPath: String = ""
)

data class CallAssistantState(
    val enabled: Boolean = false,
    val mode: CallAssistantMode = CallAssistantMode.UNKNOWN_ONLY,
    val autoAnswerEnabled: Boolean = false,
    val autoSpeakerphoneEnabled: Boolean = true,
    val autoSwitchLanguage: Boolean = true,
    val targetLanguageOverride: String = "auto", // "auto" or BCP-47 tag (e.g. "es-ES", "fr-FR")
    val defaultGreeting: String = "Hi, I can't get to the phone right now, so I'm answering briefly. How can I help you?",
    val smsFallbackTemplate: String = "Hey! I'm busy right now — feel free to text me what you need and I'll get back to you soon.",
    val hasScreeningRole: Boolean = false,
    val hasAnswerPermission: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val activeCallerNumber: String = "",
    val activeCallerLanguage: String = "",
    val callLogs: List<CallEventLog> = emptyList(),
    val knownPeople: List<CallerPersonProfile> = emptyList(),
    val journalFilePath: String = "",
    val journalFileSizeBytes: Long = 0L,
    val journalPreviewText: String = "",
    val isRecordingCallMemo: Boolean = false,
    val isDictatingMemo: Boolean = false,
    val activeMemoCallId: String = "",
    val statusNotice: String? = null
) {
    val isReadyForScreening: Boolean
        get() = enabled && hasScreeningRole

    val isReadyForAutoAnswer: Boolean
        get() = enabled && autoAnswerEnabled && hasAnswerPermission && hasPhoneStatePermission
}
