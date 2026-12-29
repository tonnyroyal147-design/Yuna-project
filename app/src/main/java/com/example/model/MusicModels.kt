package com.example.model

enum class MusicGenre(
    val id: String,
    val label: String,
    val subtitle: String,
    val defaultTempo: Int
) {
    CHIPTUNE(
        id = "chiptune",
        label = "8-Bit Chiptune",
        subtitle = "Retro game arcade pulse & square wave arpeggios",
        defaultTempo = 140
    ),
    LOFI(
        id = "lofi",
        label = "Lo-Fi Chill",
        subtitle = "Mellow chord pads & dusty vinyl study beats",
        defaultTempo = 85
    ),
    SYNTHWAVE(
        id = "synthwave",
        label = "Synthwave 1984",
        subtitle = "Neon basslines & energetic cyber drive",
        defaultTempo = 118
    ),
    EPIC(
        id = "epic",
        label = "Epic Orchestral",
        subtitle = "Cinematic brass & boss battle choir stabs",
        defaultTempo = 130
    ),
    AMBIENT(
        id = "ambient",
        label = "Ambient Focus",
        subtitle = "Calming wash of harmonic sine waves for deep work",
        defaultTempo = 70
    );

    companion object {
        fun fromId(id: String?): MusicGenre =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: CHIPTUNE
    }
}

data class MusicStudioState(
    val isPlaying: Boolean = false,
    val isGeneratingAi: Boolean = false,
    val genre: MusicGenre = MusicGenre.CHIPTUNE,
    val tempoBpm: Int = 140,
    val currentTrackTitle: String = "Yuna Arcade Quest Theme",
    val generatedPrompt: String = "",
    val errorMessage: String? = null,
    val isAdaptiveEnabled: Boolean = false,
    val currentActivityMood: String = "Idle",
    val isDuckingForSpeech: Boolean = false,
    val masterVolume: Float = 0.8f
)
