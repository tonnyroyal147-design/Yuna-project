package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class VoiceSource(val id: String) {
    PHONE("phone"),
    GEMINI_TTS("gemini_tts"),
    ELEVEN_LABS("eleven_labs"),
    SHERPA_PIPER("sherpa_piper");

    companion object {
        fun fromId(id: String?): VoiceSource =
            entries.firstOrNull { it.id == id } ?: PHONE
    }
}

data class PhoneTtsEngineInfo(
    val packageName: String,
    val label: String
)

data class ImportedPiperVoice(
    val id: String,
    val name: String,
    val modelFileName: String,
    val sampleRate: Int,
    val language: String,
    val numSpeakers: Int,
    val totalSizeBytes: Long,
    val dirPath: String
)

data class VoiceProfile(
    val id: String,
    val name: String,
    val source: VoiceSource,
    val localeLabel: String,
    val description: String,
    val supportsStyle: Boolean,
    val isBuiltIn: Boolean = false,
    val enginePackage: String = "",
    val androidVoiceName: String = "",
    val geminiVoiceName: String = "",
    val elevenVoiceId: String = "",
    val piperVoice: ImportedPiperVoice? = null,
    val isNetworkRequired: Boolean = false
)

data class ElevenLabsStyleParams(
    val stability: Double,
    val similarityBoost: Double,
    val style: Double,
    val speed: Double
)

object VoiceStyleHelper {
    val STYLE_SUGGESTIONS = listOf("soft", "cheerful", "calm", "gentle", "excited", "warm")

    fun buildGeminiStyleInstruction(
        stylePrompt: String,
        text: String,
        speed: Float = 1.0f
    ): String {
        val cleanStyle = stylePrompt.trim().take(120)
        val speedHint = when {
            speed < 0.88f -> "slowly and clearly"
            speed < 0.95f -> "at a relaxed pace"
            speed > 1.25f -> "briskly"
            speed > 1.12f -> "at a slightly quicker pace"
            else -> ""
        }
        val combined = listOf(cleanStyle, speedHint).filter { it.isNotBlank() }.joinToString(", ")
        return if (combined.isBlank()) {
            text
        } else {
            "Read the following line aloud in a $combined tone. Say only the words after the colon: $text"
        }
    }

    fun toElevenLabsParams(stylePrompt: String, speed: Float): ElevenLabsStyleParams {
        val lower = stylePrompt.lowercase()
        var stability = 0.55
        var style = 0.25
        var similarity = 0.78

        if ("calm" in lower || "soft" in lower || "gentle" in lower || "sleepy" in lower) {
            stability = 0.72
            style = 0.18
        }
        if ("cheerful" in lower || "excited" in lower || "happy" in lower || "bright" in lower || "playful" in lower) {
            stability = (stability - 0.14).coerceAtLeast(0.30)
            style = (style + 0.35).coerceAtMost(0.85)
        }
        if ("warm" in lower || "friendly" in lower || "cozy" in lower) {
            similarity = 0.84
        }
        return ElevenLabsStyleParams(
            stability = stability,
            similarityBoost = similarity,
            style = style,
            speed = speed.toDouble().coerceIn(0.7, 1.2)
        )
    }

    fun phonePitchRateNudge(stylePrompt: String): Pair<Float, Float> {
        val lower = stylePrompt.lowercase()
        var pitchDelta = 0f
        var rateDelta = 0f
        if ("cheerful" in lower || "bright" in lower || "excited" in lower || "happy" in lower) {
            pitchDelta += 0.06f
            rateDelta += 0.04f
        }
        if ("calm" in lower || "soft" in lower || "gentle" in lower || "sleepy" in lower) {
            pitchDelta -= 0.04f
            rateDelta -= 0.05f
        }
        return pitchDelta to rateDelta
    }
}

object VoicePresets {
    const val PHONE_DEFAULT_ID = "phone:default"

    val defaultPhoneVoice = VoiceProfile(
        id = PHONE_DEFAULT_ID,
        name = "System Default Voice",
        source = VoiceSource.PHONE,
        localeLabel = "Device",
        description = "Uses your phone's default Text-to-Speech voice offline.",
        supportsStyle = true,
        isBuiltIn = true
    )

    val geminiVoices: List<VoiceProfile> = listOf(
        VoiceProfile(
            id = "gemini:Kore",
            name = "Kore",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Warm, clear, friendly companion tone.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Kore",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "gemini:Aoede",
            name = "Aoede",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Breezy, light, and natural.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Aoede",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "gemini:Leda",
            name = "Leda",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Youthful, soft, and gentle.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Leda",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "gemini:Zephyr",
            name = "Zephyr",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Bright, upbeat, and cheerful.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Zephyr",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "gemini:Puck",
            name = "Puck",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Playful, lively, and expressive.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Puck",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "gemini:Charon",
            name = "Charon",
            source = VoiceSource.GEMINI_TTS,
            localeLabel = "Gemini TTS",
            description = "Calm, steady, and easy to follow.",
            supportsStyle = true,
            isBuiltIn = true,
            geminiVoiceName = "Charon",
            isNetworkRequired = true
        )
    )

    val elevenLabsVoices: List<VoiceProfile> = listOf(
        VoiceProfile(
            id = "eleven:21m00Tcm4TlvDq8ikWAM",
            name = "Rachel",
            source = VoiceSource.ELEVEN_LABS,
            localeLabel = "ElevenLabs",
            description = "Calm, clear, conversational.",
            supportsStyle = true,
            isBuiltIn = true,
            elevenVoiceId = "21m00Tcm4TlvDq8ikWAM",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "eleven:EXAVITQu4vr4xnSDxMaL",
            name = "Bella",
            source = VoiceSource.ELEVEN_LABS,
            localeLabel = "ElevenLabs",
            description = "Soft, warm, and friendly.",
            supportsStyle = true,
            isBuiltIn = true,
            elevenVoiceId = "EXAVITQu4vr4xnSDxMaL",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "eleven:MF3mGyEYCl7XYWbV9V6O",
            name = "Elli",
            source = VoiceSource.ELEVEN_LABS,
            localeLabel = "ElevenLabs",
            description = "Bright, cheerful, and expressive.",
            supportsStyle = true,
            isBuiltIn = true,
            elevenVoiceId = "MF3mGyEYCl7XYWbV9V6O",
            isNetworkRequired = true
        ),
        VoiceProfile(
            id = "eleven:XB0fDUnXU5powFXDhCwa",
            name = "Charlotte",
            source = VoiceSource.ELEVEN_LABS,
            localeLabel = "ElevenLabs",
            description = "Smooth, poised, and gentle.",
            supportsStyle = true,
            isBuiltIn = true,
            elevenVoiceId = "XB0fDUnXU5powFXDhCwa",
            isNetworkRequired = true
        )
    )

    fun toPiperProfile(voice: ImportedPiperVoice): VoiceProfile = VoiceProfile(
        id = "piper:${voice.id}",
        name = voice.name,
        source = VoiceSource.SHERPA_PIPER,
        localeLabel = "${voice.language} • ${voice.sampleRate / 1000} kHz",
        description = "Offline Piper voice (${formatMegabytes(voice.totalSizeBytes)})",
        supportsStyle = false,
        isBuiltIn = false,
        piperVoice = voice
    )

    fun formatMegabytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.1f MB", mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}

data class VoiceSettingsState(
    val selectedVoiceId: String = VoicePresets.PHONE_DEFAULT_ID,
    val selectedPhoneEngine: String = "",
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val stylePrompt: String = "soft, cheerful, calm",
    val installedEngines: List<PhoneTtsEngineInfo> = emptyList(),
    val phoneVoices: List<VoiceProfile> = emptyList(),
    val importedPiperVoices: List<ImportedPiperVoice> = emptyList(),
    val hiddenVoiceIds: Set<String> = emptySet(),
    val elevenLabsKeySaved: Boolean = false,
    val elevenLabsCustomVoiceId: String = "",
    val elevenLabsCustomVoiceName: String = "",
    val previewingVoiceId: String? = null,
    val isImportingPiper: Boolean = false,
    val importStatusMessage: String? = null,
    val importErrorMessage: String? = null,
    val lastFallbackNotice: String? = null
) {
    fun visibleGeminiVoices(): List<VoiceProfile> =
        VoicePresets.geminiVoices.filterNot { it.id in hiddenVoiceIds }

    fun visibleElevenVoices(): List<VoiceProfile> {
        val builtIn = VoicePresets.elevenLabsVoices.filterNot { it.id in hiddenVoiceIds }
        val customId = elevenLabsCustomVoiceId.trim()
        return if (customId.isNotBlank()) {
            val customProfile = VoiceProfile(
                id = "eleven:$customId",
                name = elevenLabsCustomVoiceName.trim().ifBlank { "Custom ElevenLabs" },
                source = VoiceSource.ELEVEN_LABS,
                localeLabel = "Custom ID",
                description = "ID: ${customId.take(16)}${if (customId.length > 16) "…" else ""}",
                supportsStyle = true,
                isBuiltIn = false,
                elevenVoiceId = customId,
                isNetworkRequired = true
            )
            if (builtIn.any { it.id == customProfile.id }) builtIn else listOf(customProfile) + builtIn
        } else {
            builtIn
        }
    }

    fun visiblePhoneVoices(): List<VoiceProfile> {
        val all = if (phoneVoices.isEmpty()) listOf(VoicePresets.defaultPhoneVoice) else phoneVoices
        val filtered = all.filterNot { it.id in hiddenVoiceIds }
        return if (filtered.isEmpty()) listOf(VoicePresets.defaultPhoneVoice) else filtered
    }

    fun allPiperProfiles(): List<VoiceProfile> =
        importedPiperVoices.map { VoicePresets.toPiperProfile(it) }

    fun resolveSelectedProfile(): VoiceProfile {
        val all = visiblePhoneVoices() + visibleGeminiVoices() + visibleElevenVoices() + allPiperProfiles()
        return all.firstOrNull { it.id == selectedVoiceId }
            ?: VoicePresets.geminiVoices.firstOrNull { it.id == selectedVoiceId }
            ?: VoicePresets.elevenLabsVoices.firstOrNull { it.id == selectedVoiceId }
            ?: visiblePhoneVoices().firstOrNull()
            ?: VoicePresets.defaultPhoneVoice
    }
}

object VoiceFallbackPolicy {
    fun buildNotice(
        requestedVoice: VoiceProfile,
        reason: String
    ): String {
        val sourceLabel = when (requestedVoice.source) {
            VoiceSource.GEMINI_TTS -> "Gemini TTS"
            VoiceSource.ELEVEN_LABS -> "ElevenLabs"
            VoiceSource.SHERPA_PIPER -> "Offline Piper"
            VoiceSource.PHONE -> "Phone voice"
        }
        return "$sourceLabel voice \"${requestedVoice.name}\" unavailable ($reason). Using your phone voice instead."
    }
}
