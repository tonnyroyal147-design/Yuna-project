package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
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
import com.example.voice.LanguageDetector
import com.example.voice.OfflineVoiceCheckReport
import com.example.voice.OfflineVoiceDiagnostics
import com.example.voice.YunaTtsRouter
import com.example.wake.DeviceActionExecutor
import com.example.wake.VoskWakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/**
 * Manages offline-first SpeechRecognizer (Android On-Device + local Vosk RAM fallback)
 * and delegates all speech output to YunaTtsRouter so offline STT and TTS work seamlessly
 * with zero internet while keeping Private Mode strictly on-device.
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var speechRecognizer: SpeechRecognizer? = null
    private var privateModeEnabled: Boolean = false
    private var activeVoiceSettings: VoiceSettingsState = VoiceSettingsState()
    private var voskCaptureJob: Job? = null
    private var voskEngine: VoskWakeWordEngine? = null
    private var oneShotTranscriptCallback: ((String) -> Unit)? = null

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
        activeVoiceSettings = settings
        ttsRouter.updateSettings(settings)
    }

    fun refreshPhoneVoices() {
        ttsRouter.refreshPhoneCatalog()
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) ||
            VoskWakeWordEngine.isModelInstalled(context)

    fun inspectOfflineVoiceReadiness(): OfflineVoiceCheckReport =
        OfflineVoiceDiagnostics.evaluate(
            context = context,
            settings = activeVoiceSettings,
            offlinePhoneVoiceCount = ttsRouter.countOfflinePhoneVoices(),
            preferredLanguageOfflineTtsReady = ttsRouter.isLanguageOfflineReady(activeVoiceSettings.preferredLanguageTag)
        )

    /**
     * Starts a one-shot spoken dictation (e.g. Quick Call Memo auto-fill) routed back to [onResult]
     * using the same offline-first STT + Vosk fallback pipeline.
     */
    fun startDictation(onResult: (String) -> Unit) {
        oneShotTranscriptCallback = onResult
        startListeningInternal(allowVoskFallback = true)
    }

    fun cancelDictation() {
        oneShotTranscriptCallback = null
        stopListening()
    }

    fun startListening() {
        oneShotTranscriptCallback = null
        startListeningInternal(allowVoskFallback = true)
    }

    private fun startListeningInternal(allowVoskFallback: Boolean) {
        mainHandler.post {
            stopSpeaking()
            stopVoskCapture()
            destroyRecognizer()

            val onlineNow = DeviceActionExecutor.isOnline(context)
            val offlineNeeded = privateModeEnabled || !onlineNow
            val onDeviceReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            val standardReady = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
            val voskReady = VoskWakeWordEngine.isModelInstalled(context)

            if (privateModeEnabled && !onDeviceReady) {
                if (voskReady) {
                    onFallbackNotice("Using local Vosk model for strictly private offline speech.")
                    startVoskOfflineCapture()
                } else {
                    oneShotTranscriptCallback = null
                    onVoiceError(
                        "Private mode needs on-device speech recognition or an imported Vosk model .zip in Settings."
                    )
                }
                return@post
            }

            if (offlineNeeded && !onDeviceReady && voskReady) {
                onFallbackNotice("No internet — switched to local Vosk speech recognition.")
                startVoskOfflineCapture()
                return@post
            }

            val useOnDeviceRecognizer = onDeviceReady && (offlineNeeded || !standardReady)
            val recognizer: SpeechRecognizer? = when {
                useOnDeviceRecognizer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
                }
                standardReady -> {
                    runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
                }
                else -> null
            }

            if (recognizer == null) {
                if (allowVoskFallback && voskReady) {
                    onFallbackNotice("Switched to local Vosk offline speech recognition.")
                    startVoskOfflineCapture()
                } else {
                    oneShotTranscriptCallback = null
                    onVoiceError(
                        if (offlineNeeded) {
                            "Offline voice input isn't ready yet — download an offline speech pack in Android Settings or import a Vosk .zip."
                        } else {
                            "Speech recognition isn't available on this device."
                        }
                    )
                }
                return@post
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
                    val isNetworkOrEngineErr = error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                    if (isNetworkOrEngineErr && allowVoskFallback && VoskWakeWordEngine.isModelInstalled(context)) {
                        destroyRecognizer()
                        onVoiceVolumeChanged(0f)
                        onFallbackNotice("Offline speech fallback: listening with local Vosk model.")
                        startVoskOfflineCapture()
                        return
                    }

                    onListeningChanged(false)
                    onVoiceVolumeChanged(0f)
                    onPartialTranscript("")
                    oneShotTranscriptCallback = null

                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't quite catch that — try again?"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard — tap mic when ready."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            if (offlineNeeded) {
                                "Offline speech failed — install an Android offline speech pack or import a Vosk .zip in Settings."
                            } else {
                                "Network issue during voice recognition."
                            }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic is busy, please wait a moment."
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "Offline pack for ${activeVoiceSettings.preferredLanguageTag} isn't installed yet."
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
                    val oneShot = oneShotTranscriptCallback
                    oneShotTranscriptCallback = null
                    if (text.isNotBlank()) {
                        if (oneShot != null) {
                            oneShot(text)
                        } else {
                            onFinalTranscript(text)
                        }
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

            val preferredTag = activeVoiceSettings.preferredLanguageTag.trim()
            val targetLocale = if (preferredTag.isNotBlank() && !preferredTag.equals("auto", ignoreCase = true)) {
                Locale.forLanguageTag(preferredTag)
            } else {
                Locale.getDefault()
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLocale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (offlineNeeded) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            try {
                recognizer.startListening(intent)
                onListeningChanged(true)
            } catch (e: Exception) {
                Log.e("VoiceAssistant", "Failed to start listening", e)
                if (allowVoskFallback && VoskWakeWordEngine.isModelInstalled(context)) {
                    onFallbackNotice("Listening with local Vosk offline model.")
                    startVoskOfflineCapture()
                } else {
                    oneShotTranscriptCallback = null
                    onListeningChanged(false)
                    onVoiceError(e.localizedMessage ?: "Couldn't start voice recognition.")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startVoskOfflineCapture() {
        stopVoskCapture()
        mainHandler.post {
            onListeningChanged(true)
            onPartialTranscript("Listening offline (Vosk)…")
        }
        voskCaptureJob = scope.launch(Dispatchers.IO) {
            val engine = (voskEngine ?: VoskWakeWordEngine(context).also { voskEngine = it })
            if (!engine.isReady && !engine.initialize()) {
                mainHandler.post {
                    onListeningChanged(false)
                    onPartialTranscript("")
                    oneShotTranscriptCallback = null
                    onVoiceError("Couldn't initialize the local Vosk model.")
                }
                return@launch
            }
            val recognizer = engine.createCommandRecognizer()
            if (recognizer == null) {
                mainHandler.post {
                    onListeningChanged(false)
                    onPartialTranscript("")
                    oneShotTranscriptCallback = null
                    onVoiceError("Vosk recognizer couldn't start.")
                }
                return@launch
            }

            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                runCatching { recognizer.close() }
                mainHandler.post {
                    onListeningChanged(false)
                    onPartialTranscript("")
                    oneShotTranscriptCallback = null
                    onVoiceError("Microphone unavailable for offline speech capture.")
                }
                return@launch
            }

            val chunk = ShortArray(1600)
            val startMs = System.currentTimeMillis()
            var lastText = ""
            var finalCaptured = ""
            try {
                recorder.startRecording()
                while (isActive && System.currentTimeMillis() - startMs < 10_000L) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        var peak = 0
                        for (i in 0 until read step 4) {
                            val v = abs(chunk[i].toInt())
                            if (v > peak) peak = v
                        }
                        val rmsNorm = (peak / 14_000f).coerceIn(0f, 1f)
                        mainHandler.post { onVoiceVolumeChanged(rmsNorm) }

                        val done = recognizer.acceptWaveForm(chunk, read)
                        if (done) {
                            val t = runCatching { JSONObject(recognizer.result).optString("text") }
                                .getOrDefault("").trim()
                            if (t.isNotBlank()) {
                                finalCaptured = t
                                break
                            }
                        } else {
                            val p = runCatching { JSONObject(recognizer.partialResult).optString("partial") }
                                .getOrDefault("").trim()
                            if (p.isNotBlank()) {
                                lastText = p
                                mainHandler.post { onPartialTranscript(p) }
                            }
                        }
                    }
                }
                if (finalCaptured.isBlank()) {
                    finalCaptured = runCatching { JSONObject(recognizer.finalResult).optString("text") }
                        .getOrDefault("").trim().ifBlank { lastText }
                }
            } catch (e: SecurityException) {
                mainHandler.post {
                    onListeningChanged(false)
                    onVoiceVolumeChanged(0f)
                    onPartialTranscript("")
                    oneShotTranscriptCallback = null
                    onVoiceError("Microphone permission is required.")
                }
                return@launch
            } catch (e: Exception) {
                Log.w("VoiceAssistant", "Vosk offline capture error", e)
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { recognizer.close() }
            }

            mainHandler.post {
                onListeningChanged(false)
                onVoiceVolumeChanged(0f)
                onPartialTranscript("")
                val oneShot = oneShotTranscriptCallback
                oneShotTranscriptCallback = null
                val clean = finalCaptured.trim()
                if (clean.isNotBlank()) {
                    if (oneShot != null) {
                        oneShot(clean)
                    } else {
                        onFinalTranscript(clean)
                    }
                } else {
                    onVoiceError("No speech heard offline — tap mic when ready.")
                }
            }
        }
    }

    private fun stopVoskCapture() {
        voskCaptureJob?.cancel()
        voskCaptureJob = null
    }

    fun stopListening() {
        stopVoskCapture()
        oneShotTranscriptCallback = null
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

    fun speak(
        text: String,
        expression: YunaExpression = YunaExpression.TALKING,
        overrideLanguageTag: String? = null
    ) {
        ttsRouter.speak(
            text = text,
            expression = expression,
            overrideLanguageTag = overrideLanguageTag
        )
    }

    fun previewVoice(
        profile: VoiceProfile,
        overrideLanguageTag: String? = null,
        onComplete: () -> Unit = {}
    ) {
        val sample = if (!overrideLanguageTag.isNullOrBlank() && overrideLanguageTag != "auto") {
            LanguageDetector.localizedGreeting(overrideLanguageTag)
        } else {
            "Hi hi! I'm Yuna. This is how my voice sounds right now."
        }
        ttsRouter.speak(
            text = sample,
            expression = YunaExpression.HAPPY,
            overrideProfile = profile,
            overrideLanguageTag = overrideLanguageTag,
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
        stopVoskCapture()
        runCatching { voskEngine?.release() }
        voskEngine = null
        scope.cancel()
        mainHandler.post {
            destroyRecognizer()
        }
        ttsRouter.release()
    }
}
