package com.example.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AvatarMaskPersona(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val accentColorHex: Long,
    val hairOrShellHex: Long
) {
    YUNA_CLASSIC(
        id = "yuna_classic",
        displayName = "Yuna Classic",
        shortLabel = "Yuna",
        subtitle = "Expressive anime companion with live blink & lip-sync",
        primaryColorHex = 0xFFFF8EC6,
        secondaryColorHex = 0xFF7AE5D2,
        accentColorHex = 0xFFFFD86F,
        hairOrShellHex = 0xFF8D72E1
    ),
    KITSUNE_FOX(
        id = "kitsune_fox",
        displayName = "Kitsune Spirit",
        shortLabel = "Kitsune",
        subtitle = "Mystic fox mask hero with glowing ears & golden visor",
        primaryColorHex = 0xFFFF6B4A,
        secondaryColorHex = 0xFFFFD166,
        accentColorHex = 0xFF4ECDC4,
        hairOrShellHex = 0xFFF7F4F9
    ),
    CYBER_BOT(
        id = "cyber_bot",
        displayName = "Neon Cyber",
        shortLabel = "Cyber",
        subtitle = "Futuristic visor helmet with real-time voice EQ matrix",
        primaryColorHex = 0xFF00E5FF,
        secondaryColorHex = 0xFF7C4DFF,
        accentColorHex = 0xFF18FFFF,
        hairOrShellHex = 0xFF1C2336
    ),
    SHADOW_NINJA(
        id = "shadow_ninja",
        displayName = "Shadow Ninja",
        shortLabel = "Ninja",
        subtitle = "Stealth hooded masker with glowing sapphire eyes",
        primaryColorHex = 0xFF536DFE,
        secondaryColorHex = 0xFF00BFA5,
        accentColorHex = 0xFF82B1FF,
        hairOrShellHex = 0xFF181A24
    ),
    COZY_CAT(
        id = "cozy_cat",
        displayName = "Cozy Neko",
        shortLabel = "Neko",
        subtitle = "Soft pastel cat persona with bouncy ears & blush",
        primaryColorHex = 0xFFFFA6C9,
        secondaryColorHex = 0xFFB8E1FF,
        accentColorHex = 0xFFFFE599,
        hairOrShellHex = 0xFFFFF5FA
    );

    companion object {
        fun fromId(id: String?): AvatarMaskPersona =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: YUNA_CLASSIC
    }
}

enum class AvatarMaskBackdrop(
    val id: String,
    val label: String,
    val topHex: Long,
    val bottomHex: Long,
    val accentHex: Long,
    val isChromaGreen: Boolean = false
) {
    NEON_STUDIO(
        id = "neon_studio",
        label = "Neon Studio",
        topHex = 0xFF160D2E,
        bottomHex = 0xFF28164F,
        accentHex = 0xFFAA66FF
    ),
    GAMING_DESK(
        id = "gaming_desk",
        label = "Gaming Stage",
        topHex = 0xFF0E1B2A,
        bottomHex = 0xFF1B3A4B,
        accentHex = 0xFF00E5FF
    ),
    SAKURA_NIGHT(
        id = "sakura_night",
        label = "Sakura Night",
        topHex = 0xFF2A1228,
        bottomHex = 0xFF471C3B,
        accentHex = 0xFFFF8EC6
    ),
    CHROMA_GREEN(
        id = "chroma_green",
        label = "Chroma Green",
        topHex = 0xFF00FF00,
        bottomHex = 0xFF00FF00,
        accentHex = 0xFF00FF00,
        isChromaGreen = true
    );

    companion object {
        fun fromId(id: String?): AvatarMaskBackdrop =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NEON_STUDIO
    }
}

enum class AvatarMaskExpression(val id: String, val label: String) {
    NEUTRAL("neutral", "Chill"),
    HAPPY("happy", "Smile"),
    HYPE("hype", "Hype"),
    SURPRISED("surprised", "Shock"),
    THINKING("thinking", "Think"),
    WAVE("wave", "Wave");

    companion object {
        fun fromId(id: String?): AvatarMaskExpression =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: HAPPY
    }
}

data class AvatarMaskState(
    val isActive: Boolean = false,
    val activeForCalls: Boolean = false,
    val activeForStream: Boolean = false,
    val persona: AvatarMaskPersona = AvatarMaskPersona.YUNA_CLASSIC,
    val backdrop: AvatarMaskBackdrop = AvatarMaskBackdrop.NEON_STUDIO,
    val expression: AvatarMaskExpression = AvatarMaskExpression.HAPPY,
    val voiceLipSyncEnabled: Boolean = true,
    val faceTrackingEnabled: Boolean = false,
    val voiceLevel: Float = 0f,
    val headOffsetX: Float = 0f,
    val headOffsetY: Float = 0f,
    val headTiltDeg: Float = 0f,
    val isFaceDetected: Boolean = false,
    val statusNote: String = "Hide your real face behind a voice-reactive character avatar"
)

object AvatarMaskStateHolder {
    private val _state = MutableStateFlow(AvatarMaskState())
    val state: StateFlow<AvatarMaskState> = _state.asStateFlow()

    fun update(transform: (AvatarMaskState) -> AvatarMaskState) {
        _state.update(transform)
    }

    fun setActive(
        active: Boolean,
        forCalls: Boolean? = null,
        forStream: Boolean? = null,
        note: String? = null
    ) {
        _state.update { s ->
            val nextCalls = forCalls ?: if (!active) false else s.activeForCalls
            val nextStream = forStream ?: if (!active) false else s.activeForStream
            val resolvedNote = note ?: if (active) {
                "${s.persona.displayName} active — real face hidden"
            } else {
                "Avatar mask turned off"
            }
            s.copy(
                isActive = active,
                activeForCalls = nextCalls,
                activeForStream = nextStream,
                voiceLevel = if (active) s.voiceLevel else 0f,
                headOffsetX = if (active) s.headOffsetX else 0f,
                headOffsetY = if (active) s.headOffsetY else 0f,
                headTiltDeg = if (active) s.headTiltDeg else 0f,
                isFaceDetected = if (active) s.isFaceDetected else false,
                statusNote = resolvedNote
            )
        }
    }
}
