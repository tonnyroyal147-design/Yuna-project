package com.example.model

import kotlin.math.roundToInt

enum class StreamAlertType(val label: String) {
    HYPE("Hype Train"),
    TIP("Donation / Tip"),
    FOLLOWER("New Follower"),
    QUESTION("Viewer Question"),
    COACH_NOTE("Gaming Tip")
}

enum class StreamSocialPlatform(
    val id: String,
    val displayName: String,
    val shortName: String,
    val defaultRtmpUrl: String,
    val dashboardUrl: String,
    val appPackages: List<String>,
    val supportsPortrait: Boolean,
    val defaultVertical: Boolean,
    val setupHint: String
) {
    YOUTUBE(
        id = "youtube",
        displayName = "YouTube Live",
        shortName = "YouTube",
        defaultRtmpUrl = "rtmps://a.rtmp.youtube.com/live2/",
        dashboardUrl = "https://studio.youtube.com",
        appPackages = listOf("com.google.android.youtube"),
        supportsPortrait = true,
        defaultVertical = false,
        setupHint = "Copy your Stream Key from YouTube Studio → Go Live."
    ),
    TWITCH(
        id = "twitch",
        displayName = "Twitch",
        shortName = "Twitch",
        defaultRtmpUrl = "rtmps://ingest.global-contribute.live-video.net/app/",
        dashboardUrl = "https://dashboard.twitch.tv",
        appPackages = listOf("tv.twitch.android.app"),
        supportsPortrait = false,
        defaultVertical = false,
        setupHint = "Copy your Primary Stream Key from Twitch Creator Dashboard → Stream."
    ),
    TIKTOK(
        id = "tiktok",
        displayName = "TikTok Live",
        shortName = "TikTok",
        defaultRtmpUrl = "rtmps://push.tiktokv.com/live/",
        dashboardUrl = "https://livecenter.tiktok.com",
        appPackages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        supportsPortrait = true,
        defaultVertical = true,
        setupHint = "Paste your session Server URL & Stream Key from TikTok LIVE, or open TikTok directly."
    ),
    INSTAGRAM(
        id = "instagram",
        displayName = "Instagram Live",
        shortName = "Instagram",
        defaultRtmpUrl = "rtmps://live-upload.instagram.com:443/rtmp/",
        dashboardUrl = "https://www.instagram.com",
        appPackages = listOf("com.instagram.android"),
        supportsPortrait = true,
        defaultVertical = true,
        setupHint = "Paste your Instagram Live Producer Stream Key (9:16 recommended) or launch Instagram."
    ),
    FACEBOOK(
        id = "facebook",
        displayName = "Facebook Live",
        shortName = "Facebook",
        defaultRtmpUrl = "rtmps://live-api-s.facebook.com:443/rtmp/",
        dashboardUrl = "https://www.facebook.com/live/producer",
        appPackages = listOf("com.facebook.katana", "com.facebook.lite"),
        supportsPortrait = true,
        defaultVertical = false,
        setupHint = "Copy your Persistent Stream Key from Facebook Live Producer."
    ),
    KICK(
        id = "kick",
        displayName = "Kick",
        shortName = "Kick",
        defaultRtmpUrl = "rtmps://fa723fc1b171.global-contribute.live-video.net/app/",
        dashboardUrl = "https://kick.com/dashboard/stream",
        appPackages = listOf("com.kick.mobile"),
        supportsPortrait = false,
        defaultVertical = false,
        setupHint = "Copy Stream URL & Key from Kick Creator Dashboard → Settings → Stream Key."
    ),
    X_LIVE(
        id = "x_live",
        displayName = "X (Twitter)",
        shortName = "X Live",
        defaultRtmpUrl = "rtmps://va.pscp.tv:443/x/",
        dashboardUrl = "https://studio.twitter.com",
        appPackages = listOf("com.twitter.android"),
        supportsPortrait = true,
        defaultVertical = false,
        setupHint = "Create an RTMP source in X Media Studio Producer and paste the Server URL & Key."
    ),
    LINKEDIN(
        id = "linkedin",
        displayName = "LinkedIn Live",
        shortName = "LinkedIn",
        defaultRtmpUrl = "rtmps://1-ingest.linkedin.com:443/live/",
        dashboardUrl = "https://www.linkedin.com",
        appPackages = listOf("com.linkedin.android"),
        supportsPortrait = false,
        defaultVertical = false,
        setupHint = "Generate an RTMP ingest URL & key in LinkedIn Go Live settings."
    ),
    CUSTOM_RTMP(
        id = "custom",
        displayName = "Restream / Custom",
        shortName = "Custom",
        defaultRtmpUrl = "rtmp://live.restream.io/live/",
        dashboardUrl = "https://app.restream.io",
        appPackages = emptyList(),
        supportsPortrait = true,
        defaultVertical = false,
        setupHint = "Works with any RTMP / RTMPS ingest server (Restream, OBS Relay, Owncast, etc.)."
    );

    companion object {
        fun fromId(id: String?): StreamSocialPlatform =
            entries.firstOrNull { it.id == id?.trim() } ?: YOUTUBE

        fun detectFromUrl(url: String?): StreamSocialPlatform? {
            val lower = url?.trim()?.lowercase().orEmpty()
            if (lower.isBlank()) return null
            return when {
                "youtube.com" in lower || "youtu.be" in lower -> YOUTUBE
                "twitch.tv" in lower || "live-video.net" in lower && "fa723fc1b171" !in lower -> TWITCH
                "tiktok" in lower -> TIKTOK
                "instagram.com" in lower || "fbcdn" in lower && "ig" in lower -> INSTAGRAM
                "facebook.com" in lower -> FACEBOOK
                "fa723fc1b171" in lower || "kick.com" in lower -> KICK
                "pscp.tv" in lower || "twitter.com" in lower || "x.com" in lower -> X_LIVE
                "linkedin.com" in lower -> LINKEDIN
                else -> CUSTOM_RTMP
            }
        }
    }
}

enum class StreamCaptureSource(val id: String, val label: String, val requiresCamera: Boolean) {
    SCREEN("screen", "Screen & Game", requiresCamera = false),
    AVATAR_VTUBER("avatar_vtuber", "Avatar Cam (Hide Face)", requiresCamera = false),
    CAMERA_FRONT("camera_front", "Front Camera", requiresCamera = true),
    CAMERA_BACK("camera_back", "Back Camera", requiresCamera = true);

    companion object {
        fun fromId(id: String?): StreamCaptureSource =
            entries.firstOrNull { it.id == id?.trim() } ?: SCREEN
    }
}

enum class StreamOrientationMode(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    LANDSCAPE_16_9("landscape", "16:9 Wide"),
    PORTRAIT_9_16("portrait", "9:16 Vertical");

    companion object {
        fun fromId(id: String?): StreamOrientationMode =
            entries.firstOrNull { it.id == id?.trim() } ?: AUTO
    }
}

enum class StreamConnectionPhase(val label: String) {
    IDLE("Ready"),
    CONNECTING("Connecting"),
    LIVE("Live"),
    RECONNECTING("Reconnecting"),
    ERROR("Attention Needed")
}

enum class DestinationLiveStatus(val label: String) {
    IDLE("Idle"),
    CONNECTING("Connecting"),
    LIVE("Live"),
    ERROR("Error")
}

data class SocialDestinationConfig(
    val platform: StreamSocialPlatform,
    val enabled: Boolean = platform == StreamSocialPlatform.YOUTUBE,
    val rtmpUrl: String = platform.defaultRtmpUrl,
    val hasSavedKey: Boolean = false,
    val status: DestinationLiveStatus = DestinationLiveStatus.IDLE,
    val statusDetail: String = ""
)

data class ResolvedStreamProfile(
    val width: Int,
    val height: Int,
    val fps: Int
)

object StreamVideoDimensions {
    fun resolve(
        resolutionLabel: String,
        orientationMode: StreamOrientationMode,
        screenWidthPx: Int = 1080,
        screenHeightPx: Int = 1920
    ): ResolvedStreamProfile {
        val lower = resolutionLabel.lowercase()
        val (longSide, shortSide) = when {
            "4k" in lower || "2160" in lower -> 2560 to 1440
            "1080" in lower -> 1920 to 1080
            "480" in lower -> 854 to 480
            else -> 1280 to 720
        }
        val fps = if ("60" in lower) 60 else 30
        val portrait = when (orientationMode) {
            StreamOrientationMode.PORTRAIT_9_16 -> true
            StreamOrientationMode.LANDSCAPE_16_9 -> false
            StreamOrientationMode.AUTO -> screenHeightPx >= screenWidthPx
        }
        val rawW = if (portrait) shortSide else longSide
        val rawH = if (portrait) longSide else shortSide
        // Align to 16px macroblocks for maximum hardware MediaCodec compatibility
        return ResolvedStreamProfile(
            width = ((rawW + 8) / 16) * 16,
            height = ((rawH + 8) / 16) * 16,
            fps = fps
        )
    }

    fun defaultDestinations(selected: StreamSocialPlatform = StreamSocialPlatform.YOUTUBE): Map<StreamSocialPlatform, SocialDestinationConfig> =
        StreamSocialPlatform.entries.associateWith { platform ->
            SocialDestinationConfig(
                platform = platform,
                enabled = platform == selected,
                rtmpUrl = platform.defaultRtmpUrl
            )
        }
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
    val selectedPlatform: StreamSocialPlatform = StreamSocialPlatform.YOUTUBE,
    val destinations: Map<StreamSocialPlatform, SocialDestinationConfig> = StreamVideoDimensions.defaultDestinations(),
    val captureSource: StreamCaptureSource = StreamCaptureSource.SCREEN,
    val orientationMode: StreamOrientationMode = StreamOrientationMode.AUTO,
    val rtmpUrl: String = StreamSocialPlatform.YOUTUBE.defaultRtmpUrl,
    val hasKeySaved: Boolean = false,
    val resolution: String = "720p 30fps",
    val bitrateKbps: Int = 3500,
    val includeMic: Boolean = true,
    val includeGameAudio: Boolean = true,
    val viewersCount: Int = 0,
    val streamDurationMs: Long = 0L,
    val chatFeed: List<StreamChatMsg> = emptyList(),
    val twitchChatChannel: String = "",
    val isTwitchChatConnected: Boolean = false,
    val errorMessage: String? = null,
    val isOverlayEnabled: Boolean = true,
    val showFloatingGameHud: Boolean = false,
    val enableGameCoachTips: Boolean = true,
    val activeAlert: StreamAlert? = null,
    val recentAlerts: List<StreamAlert> = emptyList(),
    val latestCoachTip: String = "Stay focused on objective & watch flank routes!",
    val gameFps: Int = 30,
    val streamHealth: String = "Ready (RTMP/RTMPS multi-social)",
    val connectionPhase: StreamConnectionPhase = StreamConnectionPhase.IDLE,
    val bytesSent: Long = 0L,
    val actualBitrateKbps: Int = 0,
    val droppedFrames: Int = 0,
    val simulcastActiveCount: Int = 0
)
