package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.model.PhoneTtsEngineInfo
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.model.YunaExpression
import com.example.voice.YunaTtsRouter
import java.util.Locale

/**
 * Manages on-device SpeechRecognizer (mic input) and delegates all speech output
 * (chat replies, greetings, briefings, reminders, previews, and hands-free mode)
 * to YunaTtsRouter so Phone TTS, Gemini TTS, ElevenLabs, and sherpa-onnx Piper
 * all share the same settings, audio-matched mouth lip-sync, and phone fallback.
 */
class VoiceAssistantManager(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onVoiceVolumeChanged: (Float) -> Unit = {},
    private val onVoiceError: (String) -> Unit,
    private val onFallbackNotice: (String) -> Unit = {},
    private val onPhoneCatalogLoaded: (List<PhoneTtsEngineInfo>, List<VoiceProfile>) -> Unit = { _, _ -> }
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var privateModeEnabled: Boolean = false

    private val ttsRouter = YunaTtsRouter(
        context = context,
        onSpeakingChanged = onSpeakingChanged,
        onVoiceVolumeChanged = onVoiceVolumeChanged,
        onFallbackNotice = onFallbackNotice,
        onPhoneCatalogLoaded = onPhoneCatalogLoaded
    )

    fun setPrivateMode(enabled: Boolean) {
        privateModeEnabled = enabled
        ttsRouter.setPrivateMode(enabled)
    }

    fun setVoiceCutenessOffset(offset: Float) {
        ttsRouter.setVoiceCutenessOffset(offset)
    }

    fun updateVoiceSettings(settings: VoiceSettingsState) {
        ttsRouter.updateSettings(settings)
    }

    fun refreshPhoneVoices() {
        ttsRouter.refreshPhoneCatalog()
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        mainHandler.post {
            val useOnDeviceOnly = privateModeEnabled
            val recognizer: SpeechRecognizer = if (useOnDeviceOnly) {
                val onDeviceReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
                if (!onDeviceReady) {
                    onVoiceError("Private mode requires on-device speech recognition, which isn't available on this phone.")
                    return@post
                }
                stopSpeaking()
                destroyRecognizer()
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                if (!isSpeechRecognitionAvailable()) {
                    onVoiceError("Speech recognition isn't available on this device.")
                    return@post
                }
                stopSpeaking()
                destroyRecognizer()
                SpeechRecognizer.createSpeechRecognizer(context)
            }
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
                if (useOnDeviceOnly) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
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
        ttsRouter.speak(text = text, expression = expression)
    }

    fun previewVoice(
        profile: VoiceProfile,
        onComplete: () -> Unit = {}
    ) {
        val sample = "Hi hi! I'm Yuna. This is how my voice sounds right now."
        ttsRouter.speak(
            text = sample,
            expression = YunaExpression.HAPPY,
            overrideProfile = profile,
            onComplete = onComplete
        )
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
        ttsRouter.stop()
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            destroyRecognizer()
        }
        ttsRouter.release()
    }
}
