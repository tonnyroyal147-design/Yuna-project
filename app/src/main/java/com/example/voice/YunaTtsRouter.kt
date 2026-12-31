package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.AiKeyStore
import com.example.model.PhoneTtsEngineInfo
import com.example.model.VoiceFallbackPolicy
import com.example.model.VoicePresets
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.model.VoiceSource
import com.example.model.VoiceStyleHelper
import com.example.model.YunaExpression
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.math.sin
import kotlin.random.Random

/**
 * Unified TTS router used by both VoiceAssistantManager (in-app chat, reminders, briefings,
 * hands-free mode) and WakeWordService (background "Hey Yuna" hands-free mode).
 *
 * Guarantees:
 * - Honors selected Phone / Gemini TTS / ElevenLabs / sherpa-onnx Piper voice, speed, pitch, style.
 * - Drives real PCM RMS mouth amplitude for Gemini TTS, ElevenLabs, and sherpa-onnx audio.
 * - Automatically falls back to the phone voice when offline or when a voice fails, and notifies user.
 */
class YunaTtsRouter(
    private val context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit = {},
    private val onVoiceVolumeChanged: (Float) -> Unit = {},
    private val onFallbackNotice: (String) -> Unit = {},
    private val onPhoneCatalogLoaded: (List<PhoneTtsEngineInfo>, List<VoiceProfile>) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keyStore by lazy { AiKeyStore(appContext) }
    private val sherpaEngine = SherpaOnnxTtsEngine()
    private val pcmPlayer = PcmAudioPlayer { level ->
        mainHandler.post { onVoiceVolumeChanged(level) }
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    @Volatile
    private var ttsInitDeferred: CompletableDeferred<Boolean> = CompletableDeferred()
    private var activeEnginePkg: String = ""
    private var activeSpeechJob: Job? = null
    private var activeSettings: VoiceSettingsState = VoiceSettingsState()
    private var activeExpression: YunaExpression = YunaExpression.TALKING
    private var pitchOffset: Float = 0f
    private var privateModeEnabled: Boolean = false
    private var isPhoneSpeaking = false
    private var syllablePhase = 0f
    private var pendingPhoneDone: Pair<String, CompletableDeferred<Unit>>? = null

    private val phoneEnvelopeRunnable = object : Runnable {
        override fun run() {
            if (!isPhoneSpeaking) {
                onVoiceVolumeChanged(0f)
                return
            }
            val speedFactor = activeSettings.speed.coerceIn(0.6f, 1.6f)
            val baseTempo = when (activeExpression) {
                YunaExpression.HAPPY, YunaExpression.SURPRISED -> 0.56f
                YunaExpression.SLEEPY -> 0.28f
                YunaExpression.THINKING -> 0.34f
                else -> 0.44f
            } * speedFactor
            val peakGain = when (activeExpression) {
                YunaExpression.HAPPY, YunaExpression.SURPRISED -> 0.90f
                YunaExpression.SLEEPY -> 0.54f
                YunaExpression.THINKING -> 0.68f
                else -> 0.78f
            }
            syllablePhase += baseTempo + Random.nextFloat() * 0.24f
            val wave = ((sin(syllablePhase.toDouble()) + 1.0) * 0.5).toFloat()
            val accent = 0.72f + Random.nextFloat() * 0.28f
            onVoiceVolumeChanged((0.14f + wave * peakGain * accent).coerceIn(0f, 1f))
            mainHandler.postDelayed(this, 56L)
        }
    }

    init {
        initPhoneTts(enginePackage = "")
    }

    fun initPhoneTts(enginePackage: String) {
        val cleaned = enginePackage.trim()
        if (tts != null && activeEnginePkg == cleaned) return
        activeEnginePkg = cleaned
        mainHandler.post {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            ttsReady = false
            val initDeferred = CompletableDeferred<Boolean>()
            ttsInitDeferred.complete(false)
            ttsInitDeferred = initDeferred
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        val langRes = engine.setLanguage(Locale.US)
                        ttsReady = langRes != TextToSpeech.LANG_MISSING_DATA &&
                            langRes != TextToSpeech.LANG_NOT_SUPPORTED
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    startPhoneEnvelope()
                                    onSpeakingChanged(true)
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    stopPhoneEnvelope()
                                    onSpeakingChanged(false)
                                    val pending = pendingPhoneDone
                                    if (pending != null && pending.first == utteranceId && !pending.second.isCompleted) {
                                        pending.second.complete(Unit)
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                onPhoneError(utteranceId)
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                onPhoneError(utteranceId)
                            }
                        })
                        selectDefaultCuteVoice(engine)
                        refreshPhoneCatalog()
                    }
                }
                initDeferred.complete(ttsReady)
            }
            tts = if (cleaned.isNotBlank()) {
                TextToSpeech(appContext, listener, cleaned)
            } else {
                TextToSpeech(appContext, listener)
            }
        }
    }

    private fun onPhoneError(utteranceId: String?) {
        mainHandler.post {
            stopPhoneEnvelope()
            onSpeakingChanged(false)
            val pending = pendingPhoneDone
            if (pending != null && !pending.second.isCompleted) {
                pending.second.complete(Unit)
            }
        }
    }

    fun refreshPhoneCatalog() {
        val engine = tts ?: return
        runCatching {
            val engines = engine.engines.orEmpty().map {
                PhoneTtsEngineInfo(
                    packageName = it.name.orEmpty(),
                    label = it.label.orEmpty().ifBlank { it.name.orEmpty() }
                )
            }.filter { it.packageName.isNotBlank() }

            val currentPkg = engine.defaultEngine.orEmpty().ifBlank { activeEnginePkg }
            val voices = buildList {
                add(VoicePresets.defaultPhoneVoice)
                engine.voices.orEmpty()
                    .filter { it.locale != null }
                    .sortedWith(
                        compareByDescending<Voice> { it.locale.language == Locale.getDefault().language }
                            .thenByDescending { !it.isNetworkConnectionRequired }
                            .thenByDescending { it.quality }
                            .thenBy { it.name }
                    )
                    .take(40)
                    .forEach { v ->
                        val loc = v.locale?.displayName?.ifBlank { v.locale.toLanguageTag() } ?: "Device"
                        val netTag = if (v.isNetworkConnectionRequired) " • Online" else " • Offline"
                        val cleanName = v.name
                            .substringAfterLast('#')
                            .replace('-', ' ')
                            .replace('_', ' ')
                            .replaceFirstChar { it.uppercase() }
                        add(
                            VoiceProfile(
                                id = "phone:$currentPkg:${v.name}",
                                name = cleanName.ifBlank { v.name },
                                source = VoiceSource.PHONE,
                                localeLabel = "$loc$netTag",
                                description = "Installed Android TTS voice",
                                supportsStyle = true,
                                isBuiltIn = true,
                                enginePackage = currentPkg,
                                androidVoiceName = v.name,
                                isNetworkRequired = v.isNetworkConnectionRequired
                            )
                        )
                    }
            }
            mainHandler.post { onPhoneCatalogLoaded(engines, voices) }
        }
    }

    private fun selectDefaultCuteVoice(engine: TextToSpeech) {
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
            if (best != null) engine.voice = best
        }
    }

    fun updateSettings(settings: VoiceSettingsState) {
        val engineChanged = settings.selectedPhoneEngine != activeEnginePkg &&
            settings.selectedPhoneEngine.isNotBlank()
        activeSettings = settings
        if (engineChanged) {
            initPhoneTts(settings.selectedPhoneEngine)
        }
    }

    fun setPrivateMode(enabled: Boolean) {
        privateModeEnabled = enabled
    }

    fun setVoiceCutenessOffset(offset: Float) {
        pitchOffset = offset.coerceIn(-0.14f, 0.22f)
    }

    fun speak(
        text: String,
        expression: YunaExpression = YunaExpression.TALKING,
        overrideProfile: VoiceProfile? = null,
        overrideLanguageTag: String? = null,
        awaitCompletion: Boolean = false,
        onComplete: (() -> Unit)? = null
    ) {
        val clean = sanitizeText(text)
        if (clean.isBlank()) {
            onComplete?.invoke()
            return
        }
        stop()
        activeExpression = expression
        val settings = activeSettings
        val profile = overrideProfile ?: settings.resolveSelectedProfile()
        val enforcePrivate = privateModeEnabled

        activeSpeechJob = scope.launch {
            try {
                speakInternal(
                    cleanText = clean,
                    expression = expression,
                    settings = settings,
                    profile = profile,
                    awaitCompletion = awaitCompletion,
                    privateMode = enforcePrivate,
                    overrideLanguageTag = overrideLanguageTag
                )
            } finally {
                onComplete?.let { cb -> mainHandler.post { cb() } }
            }
        }
    }

    suspend fun speakAndAwait(
        text: String,
        settings: VoiceSettingsState = activeSettings,
        expression: YunaExpression = YunaExpression.TALKING,
        privateMode: Boolean = privateModeEnabled,
        overrideLanguageTag: String? = null
    ) {
        val clean = sanitizeText(text)
        if (clean.isBlank()) return
        activeSettings = settings
        activeExpression = expression
        val profile = settings.resolveSelectedProfile()
        speakInternal(
            cleanText = clean,
            expression = expression,
            settings = settings,
            profile = profile,
            awaitCompletion = true,
            privateMode = privateMode,
            overrideLanguageTag = overrideLanguageTag
        )
    }

    private suspend fun speakInternal(
        cleanText: String,
        expression: YunaExpression,
        settings: VoiceSettingsState,
        profile: VoiceProfile,
        awaitCompletion: Boolean,
        privateMode: Boolean,
        overrideLanguageTag: String? = null
    ) {
        val targetLang = CallerLanguageResolver.resolveTargetLanguage(
            overrideTag = overrideLanguageTag ?: settings.preferredLanguageTag,
            autoSwitch = settings.autoSwitchLanguage,
            callerNumber = null,
            spokenOrTextSample = cleanText
        )
        when (profile.source) {
            VoiceSource.PHONE -> {
                speakWithPhoneTts(
                    text = cleanText,
                    expression = expression,
                    settings = settings,
                    profile = profile,
                    awaitCompletion = awaitCompletion,
                    privateMode = privateMode,
                    targetLanguageTag = targetLang.bcp47Tag
                )
            }
            VoiceSource.GEMINI_TTS -> {
                if (privateMode) {
                    notifyFallback(profile, "Private mode keeps speech strictly on-device")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = true, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                if (!OnlineTtsSynthesizer.isOnline(appContext)) {
                    notifyFallback(profile, "you're offline")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = false, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                mainHandler.post { onSpeakingChanged(true) }
                val res = OnlineTtsSynthesizer.synthesizeGemini(
                    text = cleanText,
                    voiceName = profile.geminiVoiceName,
                    stylePrompt = settings.stylePrompt,
                    speed = settings.speed,
                    languageCode = targetLang.bcp47Tag
                )
                val audio = res.getOrNull()
                if (audio == null) {
                    val reason = res.exceptionOrNull()?.message?.take(60) ?: "request failed"
                    notifyFallback(profile, reason)
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = false, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                val (pcm, sr) = if (audio.format == "wav") {
                    PcmAudioPlayer.extractWavPayloadIfPresent(audio.bytes, audio.sampleRateHz)
                } else {
                    audio.bytes to audio.sampleRateHz
                }
                val playRes = pcmPlayer.playPcm16(pcm, sr, settings.pitch.coerceIn(0.8f, 1.25f))
                mainHandler.post { onSpeakingChanged(false) }
                if (playRes.isFailure) {
                    notifyFallback(profile, "audio playback error")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = false, targetLanguageTag = targetLang.bcp47Tag)
                }
            }
            VoiceSource.ELEVEN_LABS -> {
                if (privateMode) {
                    notifyFallback(profile, "Private mode keeps speech strictly on-device")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = true, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                if (!OnlineTtsSynthesizer.isOnline(appContext)) {
                    notifyFallback(profile, "you're offline")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode = false, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                val apiKey = keyStore.getNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT).orEmpty()
                if (apiKey.isBlank()) {
                    notifyFallback(profile, "no ElevenLabs API key saved")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                mainHandler.post { onSpeakingChanged(true) }
                val res = OnlineTtsSynthesizer.synthesizeElevenLabs(
                    text = cleanText,
                    voiceId = profile.elevenVoiceId,
                    apiKey = apiKey,
                    stylePrompt = settings.stylePrompt,
                    speed = settings.speed,
                    languageCode = if (targetLang.confidence >= 0.6f) targetLang.iso639 else null
                )
                val audio = res.getOrNull()
                if (audio == null) {
                    val reason = res.exceptionOrNull()?.message?.take(60) ?: "request failed"
                    notifyFallback(profile, reason)
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                val playRes = pcmPlayer.playEncodedAudio(
                    context = appContext,
                    encodedBytes = audio.bytes,
                    extension = audio.format,
                    pitchFactor = settings.pitch.coerceIn(0.82f, 1.22f)
                )
                mainHandler.post { onSpeakingChanged(false) }
                if (playRes.isFailure) {
                    notifyFallback(profile, "MP3 decode failed")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                }
            }
            VoiceSource.SHERPA_PIPER -> {
                val piper = profile.piperVoice
                if (piper == null) {
                    notifyFallback(profile, "voice files missing")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                mainHandler.post { onSpeakingChanged(true) }
                val synth = sherpaEngine.synthesize(piper, cleanText, settings.speed)
                val pcmAudio = synth.getOrNull()
                if (pcmAudio == null) {
                    val reason = synth.exceptionOrNull()?.message?.take(65) ?: "engine error"
                    notifyFallback(profile, reason)
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                    return
                }
                val playRes = pcmPlayer.playPcm16(
                    pcmBytes = pcmAudio.pcm16Bytes,
                    sampleRateHz = pcmAudio.sampleRateHz,
                    pitchFactor = settings.pitch.coerceIn(0.8f, 1.25f)
                )
                mainHandler.post { onSpeakingChanged(false) }
                if (playRes.isFailure) {
                    notifyFallback(profile, "audio playback error")
                    speakWithPhoneTts(cleanText, expression, settings, null, awaitCompletion, privateMode, targetLanguageTag = targetLang.bcp47Tag)
                }
            }
        }
    }

    private suspend fun speakWithPhoneTts(
        text: String,
        expression: YunaExpression,
        settings: VoiceSettingsState,
        profile: VoiceProfile?,
        awaitCompletion: Boolean,
        privateMode: Boolean,
        targetLanguageTag: String = "en-US"
    ) {
        if (!ttsReady) {
            val ready = withTimeoutOrNull(3_000L) { ttsInitDeferred.await() } ?: false
            if (!ready) {
                mainHandler.post { onSpeakingChanged(false) }
                return
            }
        }
        val utteranceId = UUID.randomUUID().toString()
        val deferred = if (awaitCompletion) CompletableDeferred<Unit>() else null
        if (deferred != null) pendingPhoneDone = utteranceId to deferred

        mainHandler.post {
            val engine = tts ?: return@post
            val offlineOnly = privateMode || !OnlineTtsSynthesizer.isOnline(appContext)
            val targetLocale = Locale.forLanguageTag(targetLanguageTag)
            val targetIso = targetLocale.language.lowercase()

            val appliedVoice = if (settings.autoSwitchLanguage && targetIso.isNotBlank() && targetIso != "en") {
                runCatching {
                    val matching = engine.voices?.filter { v ->
                        v.locale?.language?.equals(targetIso, ignoreCase = true) == true &&
                            (!offlineOnly || !v.isNetworkConnectionRequired)
                    }.orEmpty()
                    val best = matching.maxByOrNull { v ->
                        var score = 0
                        if (v.locale?.country.equals(targetLocale.country, ignoreCase = true)) score += 3
                        if (!v.isNetworkConnectionRequired) score += 2
                        if (v.quality >= Voice.QUALITY_HIGH) score += 2
                        score
                    }
                    if (best != null) {
                        engine.voice = best
                        true
                    } else if (!offlineOnly) {
                        val langRes = engine.setLanguage(targetLocale)
                        langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED
                    } else {
                        false
                    }
                }.getOrDefault(false)
            } else {
                false
            }

            if (!appliedVoice) {
                if (profile != null && profile.androidVoiceName.isNotBlank()) {
                    runCatching {
                        val match = engine.voices?.firstOrNull { it.name == profile.androidVoiceName }
                        if (match != null && (!offlineOnly || !match.isNetworkConnectionRequired)) {
                            engine.voice = match
                        } else if (offlineOnly && (match == null || match.isNetworkConnectionRequired)) {
                            selectDefaultCuteVoice(engine)
                        }
                    }
                } else if (offlineOnly && engine.voice?.isNetworkConnectionRequired == true) {
                    selectDefaultCuteVoice(engine)
                } else if (targetIso == "en") {
                    runCatching {
                        if (offlineOnly) {
                            val enOffline = engine.voices?.firstOrNull {
                                it.locale?.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired
                            }
                            if (enOffline != null) engine.voice = enOffline else engine.setLanguage(Locale.US)
                        } else {
                            engine.setLanguage(Locale.US)
                        }
                    }
                }
            }

            // Apply calibrated local user voice pitch factor when a local calibrated profile is selected
            val localCalibratedPitch = if (profile?.id?.startsWith("myvoice:") == true) {
                val rawId = profile.id.removePrefix("myvoice:")
                settings.userVoiceProfiles.firstOrNull { it.id == rawId }?.suggestedPitchFactor
            } else null

            val (stylePitch, styleRate) = VoiceStyleHelper.phonePitchRateNudge(settings.stylePrompt)
            val exprPitch = when (expression) {
                YunaExpression.HAPPY -> 0.08f
                YunaExpression.SURPRISED -> 0.12f
                YunaExpression.THINKING -> -0.04f
                YunaExpression.SLEEPY -> -0.10f
                else -> 0f
            }
            val exprRate = when (expression) {
                YunaExpression.HAPPY -> 0.05f
                YunaExpression.SURPRISED -> 0.08f
                YunaExpression.THINKING -> -0.05f
                YunaExpression.SLEEPY -> -0.12f
                else -> 0f
            }
            val basePitch = localCalibratedPitch ?: settings.pitch
            val finalPitch = (basePitch + pitchOffset + exprPitch + stylePitch).coerceIn(0.65f, 1.65f)
            val finalRate = (settings.speed + exprRate + styleRate).coerceIn(0.6f, 1.6f)
            engine.setPitch(finalPitch)
            engine.setSpeechRate(finalRate)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
        if (deferred != null) {
            withTimeoutOrNull(18_000L) { deferred.await() }
        }
    }

    private fun notifyFallback(voice: VoiceProfile, reason: String) {
        val msg = VoiceFallbackPolicy.buildNotice(voice, reason)
        mainHandler.post { onFallbackNotice(msg) }
    }

    private fun startPhoneEnvelope() {
        isPhoneSpeaking = true
        syllablePhase = 0f
        mainHandler.removeCallbacks(phoneEnvelopeRunnable)
        mainHandler.post(phoneEnvelopeRunnable)
    }

    private fun stopPhoneEnvelope() {
        isPhoneSpeaking = false
        mainHandler.removeCallbacks(phoneEnvelopeRunnable)
        onVoiceVolumeChanged(0f)
    }

    private fun sanitizeText(text: String): String = text
        .replace(Regex("[*_`#~]+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun stop() {
        activeSpeechJob?.cancel()
        activeSpeechJob = null
        pcmPlayer.stop()
        mainHandler.post {
            runCatching { tts?.stop() }
            stopPhoneEnvelope()
            onSpeakingChanged(false)
        }
    }

    fun countOfflinePhoneVoices(): Int {
        val voices = runCatching { tts?.voices }.getOrNull() ?: return activeSettings.visiblePhoneVoices().count { !it.isNetworkRequired }
        return voices.count { !it.isNetworkConnectionRequired }
    }

    fun isLanguageOfflineReady(languageTag: String): Boolean {
        if (languageTag == "auto" || languageTag.isBlank()) return true
        val locale = Locale.forLanguageTag(languageTag)
        val iso = locale.language.lowercase(Locale.ROOT)
        val voices = runCatching { tts?.voices }.getOrNull()
        if (voices != null) {
            return voices.any { v ->
                !v.isNetworkConnectionRequired && v.locale?.language?.equals(iso, ignoreCase = true) == true
            }
        }
        return activeSettings.visiblePhoneVoices().any { !it.isNetworkRequired }
    }

    fun release() {
        ttsInitDeferred.complete(false)
        stop()
        sherpaEngine.release()
        scope.cancel()
        mainHandler.post {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ttsReady = false
        }
    }
}
