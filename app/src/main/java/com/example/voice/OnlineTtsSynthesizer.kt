package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.VoiceStyleHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class OnlineAudioResult(
    val bytes: ByteArray,
    val sampleRateHz: Int,
    val format: String // "pcm16", "wav", or "mp3"
)

/**
 * Online TTS client supporting:
 * 1. Gemini TTS (gemini-3.1-flash-tts-preview) via Firebase AI Logic (no API key needed).
 * 2. ElevenLabs TTS over HTTPS using the user's own API key encrypted in Android Keystore.
 */
object OnlineTtsSynthesizer {

    const val ELEVEN_KEY_SLOT = "elevenlabs"
    private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
    private const val ELEVEN_BASE_URL = "https://api.elevenlabs.io/v1/text-to-speech/"
    private const val DEFAULT_GEMINI_RATE = 24_000
    private const val REQUEST_TIMEOUT_MS = 22_000L

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeGemini(
        text: String,
        voiceName: String,
        stylePrompt: String,
        speed: Float = 1.0f,
        languageCode: String = "en-US"
    ): Result<OnlineAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeVoice = voiceName.trim().ifBlank { "Kore" }
            val safeLang = languageCode.trim().ifBlank { "en-US" }
            val model = Firebase.ai.generativeModel(
                modelName = GEMINI_TTS_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = Voice(voiceName = safeVoice),
                        languageCode = safeLang
                    )
                }
            )
            val prompt = VoiceStyleHelper.buildGeminiStyleInstruction(stylePrompt, text, speed)
            val response = withTimeout(REQUEST_TIMEOUT_MS) {
                model.generateContent(prompt)
            }
            val audioPart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.inlineData.isNotEmpty() }
                ?: throw IllegalStateException("Gemini TTS returned no audio data.")

            val mime = audioPart.mimeType.lowercase()
            val parsedRate = Regex("rate=(\\d{4,5})").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: DEFAULT_GEMINI_RATE
            val format = if ("wav" in mime) "wav" else "pcm16"
            OnlineAudioResult(
                bytes = audioPart.inlineData,
                sampleRateHz = parsedRate.coerceIn(8000, 48000),
                format = format
            )
        }
    }

    suspend fun synthesizeElevenLabs(
        text: String,
        voiceId: String,
        apiKey: String,
        stylePrompt: String,
        speed: Float,
        languageCode: String? = null
    ): Result<OnlineAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) {
                throw IllegalStateException("ElevenLabs API key not set")
            }
            val cleanVoiceId = voiceId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
            if (cleanVoiceId.isBlank()) {
                throw IllegalStateException("ElevenLabs Voice ID is missing")
            }
            val urlStr = "$ELEVEN_BASE_URL$cleanVoiceId?output_format=mp3_44100_128"
            val url = URL(urlStr)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "HTTPS is required for ElevenLabs requests."
            }

            val styleParams = VoiceStyleHelper.toElevenLabsParams(stylePrompt, speed)
            val json = JSONObject()
                .put("text", text)
                .put("model_id", "eleven_multilingual_v2")
                .put(
                    "voice_settings",
                    JSONObject()
                        .put("stability", styleParams.stability)
                        .put("similarity_boost", styleParams.similarityBoost)
                        .put("style", styleParams.style)
                        .put("use_speaker_boost", true)
                        .put("speed", styleParams.speed)
                )
            val isoLang = languageCode?.trim()?.lowercase()?.substringBefore('-').orEmpty()
            if (isoLang.length == 2) {
                json.put("language_code", isoLang)
            }
            val payload = json.toString()

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
                setRequestProperty("xi-api-key", cleanKey)
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errText = runCatching {
                        conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    }.getOrDefault("")
                    val detail = when (code) {
                        401 -> "invalid ElevenLabs API key"
                        404 -> "ElevenLabs voice ID not found"
                        429 -> "ElevenLabs rate limit or quota reached"
                        else -> "HTTP $code${if (errText.isNotBlank()) " error" else ""}"
                    }
                    throw IOException(detail)
                }
                val audioBytes = conn.inputStream.use { it.readBytes() }
                if (audioBytes.isEmpty()) {
                    throw IllegalStateException("ElevenLabs returned empty audio.")
                }
                OnlineAudioResult(
                    bytes = audioBytes,
                    sampleRateHz = 44_100,
                    format = "mp3"
                )
            } finally {
                conn.disconnect()
            }
        }
    }
}
