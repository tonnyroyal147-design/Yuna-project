package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.model.YunaExpression
import java.util.Locale
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

/**
 * Manages on-device SpeechRecognizer (mic input) and expression-aware TextToSpeech
 * so Yuna's cute voice shifts pitch, cadence, and speaking volume with her mood.
 */
class VoiceAssistantManager(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onVoiceVolumeChanged: (Float) -> Unit = {},
    private val onVoiceError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isTtsSpeaking = false
    private var syllablePhase = 0f
    private var activeExpression: YunaExpression = YunaExpression.TALKING
    private var pitchOffset: Float = 0f

    // Smooth syllable-paced envelope matched to active mood tempo (TTS doesn't expose raw PCM)
    private val speakingVolumeRunnable = object : Runnable {
        override fun run() {
            if (!isTtsSpeaking) {
                onVoiceVolumeChanged(0f)
                return
            }
            val tempo = when (activeExpression) {
                YunaExpression.HAPPY, YunaExpression.SURPRISED -> 0.56f
                YunaExpression.SLEEPY -> 0.28f
                YunaExpression.THINKING -> 0.34f
                else -> 0.44f
            }
            val peakGain = when (activeExpression) {
                YunaExpression.HAPPY, YunaExpression.SURPRISED -> 0.90f
                YunaExpression.SLEEPY -> 0.54f
                YunaExpression.THINKING -> 0.68f
                else -> 0.78f
            }
            syllablePhase += tempo + Random.nextFloat() * 0.26f
            val wave = ((sin(syllablePhase.toDouble()) + 1.0) * 0.5).toFloat()
            val accent = 0.72f + Random.nextFloat() * 0.28f
            val level = (0.14f + wave * peakGain * accent).coerceIn(0f, 1f)
            onVoiceVolumeChanged(level)
            mainHandler.postDelayed(this, 60L)
        }
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val langResult = tts?.setLanguage(Locale.US)
                ttsReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                    langResult != TextToSpeech.LANG_NOT_SUPPORTED
                selectCutestVoice()
                applyExpressionVoice(YunaExpression.IDLE)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            startSpeakingVolumePulse()
                            onSpeakingChanged(true)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            stopSpeakingVolumePulse()
                            onSpeakingChanged(false)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            stopSpeakingVolumePulse()
                            onSpeakingChanged(false)
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            stopSpeakingVolumePulse()
                            onSpeakingChanged(false)
                        }
                    }
                })
            } else {
                Log.w("VoiceAssistant", "TextToSpeech init failed: $status")
            }
        }
    }

    private fun selectCutestVoice() {
        val engine = tts ?: return
        runCatching {
            val candidates = engine.voices
                ?.filter { it.locale?.language == "en" && !it.isNetworkConnectionRequired }
                .orEmpty()
            val best = candidates.maxByOrNull { voice ->
                val name = voice.name.lowercase()
                var score = 0
                if (voice.locale?.country.equals("US", ignoreCase = true)) score += 3
                if (name.contains("female") || name.contains("-f") || name.contains("sfg") || name.contains("tpd")) score += 6
                if (name.contains("iob") || name.contains("tpc") || name.contains("iol")) score += 3
                if (voice.quality >= Voice.QUALITY_HIGH) score += 2
                if (name.contains("male") && !name.contains("female")) score -= 8
                score
            }
            if (best != null) {
                engine.voice = best
            }
        }
    }

    fun setVoiceCutenessOffset(offset: Float) {
        pitchOffset = offset.coerceIn(-0.14f, 0.22f)
    }

    private fun applyExpressionVoice(expression: YunaExpression) {
        val engine = tts ?: return
        activeExpression = expression
        val (basePitch, baseRate) = when (expression) {
            YunaExpression.HAPPY -> 1.32f to 1.09f
            YunaExpression.SURPRISED -> 1.37f to 1.13f
            YunaExpression.THINKING -> 1.16f to 0.94f
            YunaExpression.SLEEPY -> 1.05f to 0.84f
            YunaExpression.TALKING -> 1.25f to 1.04f
            YunaExpression.IDLE -> 1.22f to 1.02f
        }
        engine.setPitch((basePitch + pitchOffset).coerceIn(0.85f, 1.58f))
        engine.setSpeechRate(baseRate.coerceIn(0.75f, 1.30f))
    }

    private fun startSpeakingVolumePulse() {
        isTtsSpeaking = true
        syllablePhase = 0f
        mainHandler.removeCallbacks(speakingVolumeRunnable)
        mainHandler.post(speakingVolumeRunnable)
    }

    private fun stopSpeakingVolumePulse() {
        isTtsSpeaking = false
        mainHandler.removeCallbacks(speakingVolumeRunnable)
        onVoiceVolumeChanged(0f)
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        mainHandler.post {
            if (!isSpeechRecognitionAvailable()) {
                onVoiceError("Speech recognition isn't available on this device.")
                return@post
            }
            stopSpeaking()
            destroyRecognizer()

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onListeningChanged(true)
                    onPartialTranscript("")
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onVoiceVolumeChanged(normalized)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    onListeningChanged(false)
                    onVoiceVolumeChanged(0f)
                }

                override fun onError(error: Int) {
                    onListeningChanged(false)
                    onVoiceVolumeChanged(0f)
                    onPartialTranscript("")
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't quite catch that — try again?"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard — tap mic when ready."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during voice recognition."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic is busy, please wait a moment."
                        else -> "Voice input stopped (code $error)."
                    }
                    onVoiceError(message)
                }

                override fun onResults(results: Bundle?) {
                    onListeningChanged(false)
                    onVoiceVolumeChanged(0f)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    onPartialTranscript("")
                    if (text.isNotBlank()) {
                        onFinalTranscript(text)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull().orEmpty().trim()
                    if (partial.isNotBlank()) {
                        onPartialTranscript(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            try {
                recognizer.startListening(intent)
                onListeningChanged(true)
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Failed to start listening", e)
                onListeningChanged(false)
                onVoiceError(e.localizedMessage ?: "Couldn't start voice recognition.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w("VoiceAssistant", "stopListening failed", e)
            }
            onListeningChanged(false)
            onVoiceVolumeChanged(0f)
            onPartialTranscript("")
        }
    }

    fun speak(text: String, expression: YunaExpression = YunaExpression.TALKING) {
        val clean = text
            .replace(Regex("[*_`#~]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank() || !ttsReady) return
        mainHandler.post {
            applyExpressionVoice(expression)
            val id = UUID.randomUUID().toString()
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun previewExpressionVoice(expression: YunaExpression) {
        val line = when (expression) {
            YunaExpression.HAPPY -> "Yay! I'm so excited to hang out with you!"
            YunaExpression.THINKING -> "Hmm, let me think about that for a second."
            YunaExpression.SLEEPY -> "Yawn… getting cozy and sleepy now. Goodnight~"
            YunaExpression.SURPRISED -> "Whoa! Did you see that? That was awesome!"
            else -> "Hi hi! I'm Yuna, ready to chat anytime~"
        }
        speak(line, expression)
    }

    fun stopSpeaking() {
        mainHandler.post {
            try {
                tts?.stop()
            } catch (_: Exception) {}
            stopSpeakingVolumePulse()
            onSpeakingChanged(false)
        }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            stopSpeakingVolumePulse()
            destroyRecognizer()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {}
            tts = null
            ttsReady = false
        }
    }
}
