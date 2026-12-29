package com.example.model

enum class StreamAlertType(val label: String) {
    HYPE("Hype Train"),
    TIP("Donation / Tip"),
    FOLLOWER("New Follower"),
    QUESTION("Viewer Question"),
    COACH_NOTE("Gaming Tip")
}

data class StreamAlert(
    val id: String = java.util.UUID.randomUUID().toString().take(8),
    val type: StreamAlertType,
    val title: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class StreamChatMsg(
    val id: String = java.util.UUID.randomUUID().toString().take(8),
    val sender: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isHighlight: Boolean = false,
    val isQuestion: Boolean = false
)

data class StreamingState(
    val isActive: Boolean = false,
    val rtmpUrl: String = "rtmps://live.twitch.tv/app/",
    val hasKeySaved: Boolean = false,
    val resolution: String = "1080p 60fps",
    val bitrateKbps: Int = 4500,
    val includeMic: Boolean = true,
    val includeGameAudio: Boolean = true,
    val viewersCount: Int = 0,
    val streamDurationMs: Long = 0L,
    val chatFeed: List<StreamChatMsg> = emptyList(),
    val errorMessage: String? = null,
    val isOverlayEnabled: Boolean = true,
    val showFloatingGameHud: Boolean = false,
    val enableGameCoachTips: Boolean = true,
    val activeAlert: StreamAlert? = null,
    val recentAlerts: List<StreamAlert> = emptyList(),
    val latestCoachTip: String = "Stay focused on objective & watch flank routes!",
    val gameFps: Int = 60,
    val streamHealth: String = "Optimal (1080p60 • Stable)"
)
