package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.voice.YunaTtsRouter
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.OnDeviceLiteRtRepository
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainRouter
import com.example.model.AiFeatureCapability
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
import com.example.model.YunaMemory
import com.example.wake.DeviceActionExecutor
import com.example.wake.LockScreenGuard
import com.example.wake.OfflineAiToolBridge
import com.example.wake.OfflineCommandRouter
import com.example.wake.VoskWakeWordEngine
import com.example.wake.WakeWordDetectorCore
import com.example.wake.WakeWordPolicy
import com.example.wake.WakeWordRuntimeStatus
import com.example.wake.WakeWordStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Foreground microphone service for hands-free "Hey Yuna" detection with the screen off.
 * - Off by default; must be started from foreground UI after RECORD_AUDIO is granted.
 * - Ongoing notification with a Stop button immediately terminates listening and releases mic.
 * - All wake-word detection runs strictly on-device in RAM (Vosk offline model if imported,
 *   or adaptive noise-floor acoustic detector). No audio is ever saved or sent before wake word.
 */
class WakeWordService : Service() {

    companion object {
        private const val CHANNEL_ID = "yuna_wake_word"
        private const val NOTIFICATION_ID = 4208
        const val ACTION_START = "com.example.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.example.action.STOP_WAKE_WORD"
        const val ACTION_UPDATE_CONFIG = "com.example.action.UPDATE_WAKE_CONFIG"
        const val EXTRA_SENSITIVITY = "extra_wake_sensitivity"
        const val EXTRA_PAUSE_LOW_BATTERY = "extra_wake_pause_low_battery"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val COMMAND_TIMEOUT_MS = 6_500L

        fun start(context: Context, sensitivity: Float, pauseLowBattery: Boolean) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SENSITIVITY, sensitivity)
                putExtra(EXTRA_PAUSE_LOW_BATTERY, pauseLowBattery)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun updateConfig(context: Context, sensitivity: Float, pauseLowBattery: Boolean) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_UPDATE_CONFIG
                putExtra(EXTRA_SENSITIVITY, sensitivity)
                putExtra(EXTRA_PAUSE_LOW_BATTERY, pauseLowBattery)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detector = WakeWordDetectorCore()
    private val prefsRepo by lazy { YunaPreferencesRepository(applicationContext) }
    private val aiKeyStore by lazy { AiKeyStore(applicationContext) }
    private val aiClient = AiProviderClient()
    private val aiRepo = YunaAiRepository()
    private val voskEngine by lazy { VoskWakeWordEngine(applicationContext) }

    private var wakeLock: PowerManager.WakeLock? = null
    private var listenJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsRouter: YunaTtsRouter? = null
    private var pauseOnLowBattery = true
    private var pausedByBattery = false
    private var batteryReceiverRegistered = false
    @Volatile
    private var isStopping = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            applyBatteryState(pct, charging)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initTts()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAllAndFinish(fromNotification = true)
                return START_NOT_STICKY
            }
            ACTION_UPDATE_CONFIG -> {
                detector.sensitivity = intent.getFloatExtra(EXTRA_SENSITIVITY, detector.sensitivity)
                pauseOnLowBattery = intent.getBooleanExtra(EXTRA_PAUSE_LOW_BATTERY, pauseOnLowBattery)
                val bat = DeviceActionExecutor.readBattery(this)
                applyBatteryState(bat.percent, bat.isCharging)
                return START_STICKY
            }
            ACTION_START -> {
                detector.sensitivity = intent.getFloatExtra(EXTRA_SENSITIVITY, 0.5f)
                pauseOnLowBattery = intent.getBooleanExtra(EXTRA_PAUSE_LOW_BATTERY, true)

                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.ERROR)
                    stopSelf()
                    return START_NOT_STICKY
                }

                startAsMicrophoneForeground(getString(R.string.notif_wake_text))
                acquireWakeLock()
                registerBatteryReceiver()

                val bat = DeviceActionExecutor.readBattery(this)
                if (WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery, bat.percent, bat.isCharging)) {
                    pausedByBattery = true
                    WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.PAUSED_LOW_BATTERY)
                    updateNotification(getString(R.string.notif_wake_paused_battery))
                } else {
                    pausedByBattery = false
                    startWakeLoop()
                }
            }
        }
        return START_STICKY
    }

    private fun startAsMicrophoneForeground(contentText: String) {
        val notif = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun applyBatteryState(percent: Int, isCharging: Boolean) {
        val shouldPause = WakeWordPolicy.shouldPauseForBattery(pauseOnLowBattery, percent, isCharging)
        if (shouldPause && !pausedByBattery) {
            pausedByBattery = true
            listenJob?.cancel()
            releaseAudioRecord()
            WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.PAUSED_LOW_BATTERY)
            updateNotification(getString(R.string.notif_wake_paused_battery))
        } else if (!shouldPause && pausedByBattery) {
            pausedByBattery = false
            startWakeLoop()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startWakeLoop() {
        listenJob?.cancel()
        listenJob = scope.launch {
            val useVosk = voskEngine.isReady || voskEngine.initialize()
            val status = if (useVosk) WakeWordRuntimeStatus.LISTENING_VOSK else WakeWordRuntimeStatus.LISTENING_LOCAL
            WakeWordStateHolder.setStatus(status)
            updateNotification(getString(R.string.notif_wake_text))

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            val chunk = ShortArray(1600) // ~100ms per frame in RAM

            while (isActive && !pausedByBattery) {
                val recorder = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        SAMPLE_RATE_HZ,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf
                    )
                }.getOrNull()

                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    runCatching { recorder?.release() }
                    WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.ERROR)
                    delay(1_500L)
                    continue
                }

                audioRecord = recorder
                detector.reset()
                var wakeTriggered = false

                try {
                    recorder.startRecording()
                    while (isActive && !pausedByBattery) {
                        val read = recorder.read(chunk, 0, chunk.size)
                        if (read > 0) {
                            val hit = if (useVosk) {
                                voskEngine.feedPcmForWakeWord(chunk, read)
                            } else {
                                val frame = if (read == chunk.size) chunk else chunk.copyOf(read)
                                detector.processPcmFrame(frame, SAMPLE_RATE_HZ, System.currentTimeMillis())
                            }
                            if (hit) {
                                wakeTriggered = true
                                break
                            }
                        } else if (read < 0) {
                            delay(80L)
                        }
                    }
                } catch (_: Exception) {
                    delay(300L)
                } finally {
                    releaseAudioRecord()
                }

                if (wakeTriggered && isActive && !pausedByBattery) {
                    handleWakeTriggered(useVosk)
                }
            }
        }
    }

    private suspend fun handleWakeTriggered(useVosk: Boolean) {
        WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.HEARING_COMMAND)
        updateNotification(getString(R.string.notif_wake_command))
        DeviceActionExecutor.playWakeChime()

        val spoken = if (useVosk) {
            captureSingleCommandWithVosk()
        } else {
            captureSingleCommandWithSpeechRecognizer()
        }

        val reply = if (spoken.isNullOrBlank()) {
            "I didn't catch that. Say Hey Yuna when you're ready."
        } else {
            WakeWordStateHolder.emitTranscript(spoken)
            processSingleCommand(spoken)
        }

        speakAndAwait(reply)

        if (!pausedByBattery) {
            val nextStatus = if (useVosk) WakeWordRuntimeStatus.LISTENING_VOSK else WakeWordRuntimeStatus.LISTENING_LOCAL
            WakeWordStateHolder.setStatus(nextStatus)
            updateNotification(getString(R.string.notif_wake_text))
        }
    }

    @SuppressLint("MissingPermission")
    private fun captureSingleCommandWithVosk(): String? {
        val recognizer = voskEngine.createCommandRecognizer() ?: return null
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
        }.getOrNull() ?: return null

        val chunk = ShortArray(1600)
        val startMs = System.currentTimeMillis()
        var lastText = ""
        try {
            recorder.startRecording()
            while (System.currentTimeMillis() - startMs < COMMAND_TIMEOUT_MS) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    val done = recognizer.acceptWaveForm(chunk, read)
                    if (done) {
                        val json = recognizer.result
                        val t = runCatching { JSONObject(json).optString("text") }.getOrDefault("").trim()
                        if (t.isNotBlank()) return t
                    } else {
                        val p = runCatching { JSONObject(recognizer.partialResult).optString("partial") }
                            .getOrDefault("").trim()
                        if (p.isNotBlank()) lastText = p
                    }
                }
            }
            val finalJson = recognizer.finalResult
            return runCatching { JSONObject(finalJson).optString("text") }.getOrDefault("").trim().ifBlank { lastText }
        } catch (_: Exception) {
            return lastText.ifBlank { null }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { recognizer.close() }
        }
    }

    private suspend fun captureSingleCommandWithSpeechRecognizer(): String? {
        val resultDeferred = CompletableDeferred<String?>()
        val stored = runCatching { prefsRepo.storedData.first() }.getOrNull()
        val privateMode = stored?.aiModels?.privateModeEnabled == true
        val offline = privateMode || !DeviceActionExecutor.isOnline(this)
        mainHandler.post {
            val rec: SpeechRecognizer? = if (privateMode) {
                val onDeviceOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(this) }.getOrDefault(false)
                if (!onDeviceOk) {
                    resultDeferred.complete(null)
                    return@post
                }
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    resultDeferred.complete(null)
                    return@post
                }
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = rec ?: return@post
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (!resultDeferred.isCompleted) resultDeferred.complete(null)
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim()
                    if (!resultDeferred.isCompleted) resultDeferred.complete(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
            }
            runCatching { rec.startListening(intent) }.onFailure {
                if (!resultDeferred.isCompleted) resultDeferred.complete(null)
            }
        }
        val text = withTimeoutOrNull(COMMAND_TIMEOUT_MS) { resultDeferred.await() }
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
        return text
    }

    private suspend fun processSingleCommand(spoken: String): String {
        val isLocked = DeviceActionExecutor.isDeviceLocked(this)

        // Strict lock-screen privacy guard: never read private info, send messages, buy, or delete while locked.
        if (isLocked) {
            LockScreenGuard.classify(spoken)?.let { blocked ->
                return blocked.userMessage
            }
        }

        // Offline device commands work with zero internet (even in airplane mode).
        Skydive.handle(this, spoken, isLocked)?.let { return it }

        com.example.wake.DirectChatCommandRouter.handle(this, spoken, isLocked)?.let { return it }

        val offlineCmd = OfflineCommandRouter.parse(spoken)
        if (offlineCmd != null) {
            return DeviceActionExecutor.executeOffline(
                context = this,
                command = offlineCmd,
                prefsRepo = prefsRepo,
                isLocked = isLocked
            )
        }

        val stored = prefsRepo.storedData.first()
        val aiModels = stored.aiModels
        val isHard = spoken.length > 140 || spoken.contains("explain", ignoreCase = true)
        val slot = if (isHard) AiTaskSlot.HARD_TASKS else AiTaskSlot.QUICK_CHAT
        val isOnline = DeviceActionExecutor.isOnline(this)
        val decision = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = slot,
            isOnline = isOnline,
            startedOfflineInAuto = stored.startedOfflineInAuto,
            hasImageAttachment = false,
            requestedCapabilities = listOf(AiFeatureCapability.VOICE),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false,
            hasKey = { p -> runCatching { aiKeyStore.hasKey(p) }.getOrDefault(true) }
        )

        return when (decision) {
            is BrainRouteDecision.Blocked -> decision.message
            is BrainRouteDecision.AskOnlineConfirmation -> {
                if (decision.startedOfflineWarning) {
                    "This conversation started offline. Open Yuna to confirm before sending online."
                } else {
                    "You're in On-device mode. Open Yuna to confirm before sending this request online."
                }
            }
            is BrainRouteDecision.AskGeminiFallback -> {
                "${getString(decision.provider.labelRes)} doesn't support voice requests. Open Yuna to switch to Gemini if you'd like."
            }
            is BrainRouteDecision.ExecuteOnDevice -> {
                val modelPath = aiModels.onDevice.filePath
                val localRepo = OnDeviceLiteRtRepository(applicationContext)
                if (!localRepo.hasExistingModel(modelPath)) {
                    return "No on-device model is imported yet. Open AI Models in Yuna to import a .litertlm file."
                }
                if (decision.markStartedOffline) {
                    prefsRepo.saveStartedOfflineInAuto(true)
                }
                try {
                    val raw = localRepo.streamReply(
                        modelPath = modelPath,
                        mode = stored.selectedMode,
                        memory = stored.memory,
                        history = stored.messages.takeLast(4),
                        userMessage = spoken,
                        onPartial = {}
                    )
                    val toolOutcome = OfflineAiToolBridge.executeIfPresent(
                        context = this@WakeWordService,
                        rawReply = raw,
                        prefsRepo = prefsRepo,
                        isLocked = isLocked
                    )
                    aiRepo.parseReplyTags(toolOutcome.cleanReply).cleanText
                        .ifBlank { "I didn't get a reply. Try again in a moment." }
                } catch (e: Exception) {
                    android.util.Log.e("WakeWordService", "On-device model failed", e)
                    val reason = e.message?.takeIf { it.isNotBlank() }?.take(100)
                    if (reason != null) "On-device model error: $reason"
                    else "I couldn't run your on-device model right now. Open Yuna to check it."
                } finally {
                    localRepo.unloadBlocking()
                }
            }
            is BrainRouteDecision.ExecuteCloud -> {
                val provider = decision.provider
                val model = decision.modelName
                runCatching {
                    val raw = if (provider == AiProvider.GEMINI && !aiKeyStore.hasKey(AiProvider.GEMINI)) {
                        aiRepo.streamReply(
                            history = stored.messages.takeLast(6),
                            userMessage = spoken,
                            mode = stored.selectedMode,
                            memory = stored.memory,
                            screenFrame = null,
                            onPartial = {}
                        )
                    } else {
                        val key = aiKeyStore.getKey(provider).orEmpty()
                        if (key.isBlank()) {
                            return "No API key is saved for ${getString(provider.labelRes)}. Open Settings to add one."
                        }
                        aiClient.generateReply(
                            provider = provider,
                            rawBaseUrl = aiModels.effectiveBaseUrl(provider),
                            modelName = model,
                            apiKey = key,
                            mode = stored.selectedMode,
                            memory = stored.memory,
                            history = stored.messages.takeLast(6),
                            userMessage = spoken,
                            screenFrame = null
                        )
                    }
                    aiRepo.parseReplyTags(raw).cleanText.ifBlank { "I didn't get a reply. Try again in a moment." }
                }.getOrElse {
                    "I couldn't reach your AI model right now. Please check your connection."
                }
            }
        }
    }

    private fun initTts() {
        ttsRouter = YunaTtsRouter(applicationContext)
    }

    private suspend fun speakAndAwait(text: String) {
        val router = ttsRouter ?: return
        val stored = runCatching { prefsRepo.storedData.first() }.getOrNull()
        val settings = stored?.voiceSettings ?: com.example.model.VoiceSettingsState()
        val privateMode = stored?.aiModels?.privateModeEnabled == true
        router.setPrivateMode(privateMode)
        router.speakAndAwait(text = text, settings = settings, privateMode = privateMode)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Yuna:WakeWord").apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L) // Safe upper bound (12h) instead of indefinite leak
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun releaseAudioRecord() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        batteryReceiverRegistered = true
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        runCatching { unregisterReceiver(batteryReceiver) }
        batteryReceiverRegistered = false
    }

    private fun stopAllAndFinish(fromNotification: Boolean) {
        if (isStopping) return
        isStopping = true
        listenJob?.cancel()
        releaseAudioRecord()
        releaseWakeLock()
        unregisterBatteryReceiver()
        voskEngine.release()
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
        runCatching { ttsRouter?.stop() }
        if (fromNotification) {
            WakeWordStateHolder.notifyStoppedFromNotification()
        } else {
            WakeWordStateHolder.setStatus(WakeWordRuntimeStatus.OFF)
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        stopAllAndFinish(fromNotification = false)
        ttsRouter?.release()
        ttsRouter = null
        scope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_wake),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(contentText: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)?.notify(
                NOTIFICATION_ID,
                buildNotification(contentText)
            )
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notif_wake_title))
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }
}
