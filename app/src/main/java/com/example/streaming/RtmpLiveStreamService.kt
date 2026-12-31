package com.example.streaming

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.animation.YunaAnimFrameLoader
import com.example.avatar.AvatarMaskRenderer
import com.example.avatar.AvatarVoiceAndPoseController
import com.example.model.AvatarMaskStateHolder
import com.example.model.DestinationLiveStatus
import com.example.model.StreamCaptureSource
import com.example.model.StreamConnectionPhase
import com.example.model.StreamOrientationMode
import com.example.model.StreamSocialPlatform
import com.example.model.StreamVideoDimensions
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Real foreground live-broadcast service encoding H.264 video + AAC audio via hardware MediaCodec
 * from either Screen (MediaProjection + internal game audio + Mic) or Front/Back Camera + Mic,
 * pushing simultaneous RTMP/RTMPS streams to any enabled social platforms.
 */
class RtmpLiveStreamService : Service() {

    companion object {
        private const val TAG = "RtmpLiveStreamService"
        private const val CHANNEL_ID = "yuna_live_broadcast"
        private const val NOTIFICATION_ID = 4208

        const val ACTION_START_STREAM = "com.example.stream.START"
        const val ACTION_STOP_STREAM = "com.example.stream.STOP"
        const val ACTION_TOGGLE_MIC = "com.example.stream.TOGGLE_MIC"
        const val ACTION_SET_MIC = "com.example.stream.SET_MIC"

        const val EXTRA_RESULT_CODE = "extra_stream_result_code"
        const val EXTRA_RESULT_DATA = "extra_stream_result_data"
        const val EXTRA_CAPTURE_SOURCE = "extra_stream_capture_source"
        const val EXTRA_ORIENTATION_MODE = "extra_stream_orientation"
        const val EXTRA_RESOLUTION = "extra_stream_resolution"
        const val EXTRA_BITRATE_KBPS = "extra_stream_bitrate"
        const val EXTRA_INCLUDE_MIC = "extra_stream_mic"
        const val EXTRA_INCLUDE_GAME_AUDIO = "extra_stream_game_audio"
        const val EXTRA_TARGET_PLATFORMS = "extra_target_platforms"
        const val EXTRA_TARGET_URLS = "extra_target_urls"
        const val EXTRA_TARGET_KEYS = "extra_target_keys"
        const val EXTRA_MIC_ENABLED = "extra_mic_enabled"

        private const val AUDIO_SAMPLE_RATE = 44100
        private const val AUDIO_CHANNELS = 2
        private const val AUDIO_BITRATE = 128_000

        fun startStream(
            context: Context,
            captureSource: StreamCaptureSource,
            orientationMode: StreamOrientationMode,
            resolution: String,
            bitrateKbps: Int,
            includeMic: Boolean,
            includeGameAudio: Boolean,
            targets: List<SimulcastTarget>,
            projectionResultCode: Int = Activity.RESULT_CANCELED,
            projectionResultData: Intent? = null
        ) {
            val intent = Intent(context, RtmpLiveStreamService::class.java).apply {
                action = ACTION_START_STREAM
                putExtra(EXTRA_CAPTURE_SOURCE, captureSource.id)
                putExtra(EXTRA_ORIENTATION_MODE, orientationMode.id)
                putExtra(EXTRA_RESOLUTION, resolution)
                putExtra(EXTRA_BITRATE_KBPS, bitrateKbps)
                putExtra(EXTRA_INCLUDE_MIC, includeMic)
                putExtra(EXTRA_INCLUDE_GAME_AUDIO, includeGameAudio)
                putStringArrayListExtra(EXTRA_TARGET_PLATFORMS, ArrayList(targets.map { it.platform.id }))
                putStringArrayListExtra(EXTRA_TARGET_URLS, ArrayList(targets.map { it.rtmpUrl }))
                putStringArrayListExtra(EXTRA_TARGET_KEYS, ArrayList(targets.map { it.streamKey }))
                putExtra(EXTRA_RESULT_CODE, projectionResultCode)
                if (projectionResultData != null) {
                    putExtra(EXTRA_RESULT_DATA, projectionResultData)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun setMicMuted(context: Context, muted: Boolean) {
            if (!StreamTelemetryHolder.state.value.isRunning) return
            val intent = Intent(context, RtmpLiveStreamService::class.java).apply {
                action = ACTION_SET_MIC
                putExtra(EXTRA_MIC_ENABLED, !muted)
            }
            runCatching { context.startService(intent) }
        }

        fun stopStream(context: Context) {
            val intent = Intent(context, RtmpLiveStreamService::class.java).apply {
                action = ACTION_STOP_STREAM
            }
            runCatching { context.startService(intent) }
        }
    }

    private val streaming = AtomicBoolean(false)
    private val micMuted = AtomicBoolean(false)
    private val includeGameAudioFlag = AtomicBoolean(false)

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var cameraDevice: CameraDevice? = null
    private var cameraSession: CameraCaptureSession? = null
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null

    private var videoEncoder: MediaCodec? = null
    private var videoInputSurface: Surface? = null
    private var audioEncoder: MediaCodec? = null
    private var micRecord: AudioRecord? = null
    private var gameAudioRecord: AudioRecord? = null

    private var videoDrainThread: Thread? = null
    private var avatarRenderThread: Thread? = null
    private var avatarFrameLoader: YunaAnimFrameLoader? = null
    private var audioCaptureThread: Thread? = null
    private var audioDrainThread: Thread? = null
    private var telemetryThread: Thread? = null
    private var rtmpRelay: SimulcastRtmpRelay? = null

    private val streamStartNs = AtomicLong(0L)
    private val encodedFrameCounter = AtomicInteger(0)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_STREAM -> {
                stopAllBroadcast()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MIC -> {
                val nowMuted = !micMuted.get()
                micMuted.set(nowMuted)
                StreamTelemetryHolder.update { it.copy(micMuted = nowMuted) }
                return START_NOT_STICKY
            }
            ACTION_SET_MIC -> {
                val micEnabled = intent.getBooleanExtra(EXTRA_MIC_ENABLED, true)
                micMuted.set(!micEnabled)
                StreamTelemetryHolder.update { it.copy(micMuted = !micEnabled) }
                return START_NOT_STICKY
            }
            ACTION_START_STREAM -> {
                val captureSource = StreamCaptureSource.fromId(intent.getStringExtra(EXTRA_CAPTURE_SOURCE))
                val orientation = StreamOrientationMode.fromId(intent.getStringExtra(EXTRA_ORIENTATION_MODE))
                val resolution = intent.getStringExtra(EXTRA_RESOLUTION) ?: "720p 30fps"
                val bitrateKbps = intent.getIntExtra(EXTRA_BITRATE_KBPS, 3500).coerceIn(500, 18000)
                val includeMic = intent.getBooleanExtra(EXTRA_INCLUDE_MIC, true)
                val includeGameAudio = intent.getBooleanExtra(EXTRA_INCLUDE_GAME_AUDIO, true)

                val platformIds = intent.getStringArrayListExtra(EXTRA_TARGET_PLATFORMS).orEmpty()
                val urls = intent.getStringArrayListExtra(EXTRA_TARGET_URLS).orEmpty()
                val keys = intent.getStringArrayListExtra(EXTRA_TARGET_KEYS).orEmpty()
                val targets = platformIds.indices.mapNotNull { idx ->
                    val url = urls.getOrNull(idx).orEmpty()
                    val key = keys.getOrNull(idx).orEmpty()
                    if (url.isBlank()) null
                    else SimulcastTarget(
                        platform = StreamSocialPlatform.fromId(platformIds[idx]),
                        rtmpUrl = url,
                        streamKey = key
                    )
                }

                val (resultCode, resultData) = extractProjectionResult(intent)
                startAsForeground(captureSource, targets.size)
                startBroadcastPipeline(
                    captureSource = captureSource,
                    orientation = orientation,
                    resolutionLabel = resolution,
                    bitrateKbps = bitrateKbps,
                    includeMic = includeMic,
                    includeGameAudio = includeGameAudio,
                    targets = targets,
                    resultCode = resultCode,
                    resultData = resultData
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun extractProjectionResult(intent: Intent): Pair<Int, Intent?> {
        val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        return code to data
    }

    private fun hasPerm(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun startAsForeground(captureSource: StreamCaptureSource, destCount: Int) {
        val notif = buildNotification("Connecting to $destCount social stream(s)…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = when {
                captureSource == StreamCaptureSource.AVATAR_VTUBER -> {
                    val faceCameraAllowed = AvatarMaskStateHolder.state.value.faceTrackingEnabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        hasPerm(Manifest.permission.CAMERA)
                    if (faceCameraAllowed) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    } else {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    }
                }
                captureSource.requiresCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPerm(Manifest.permission.CAMERA) -> {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                }
                else -> {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPerm(Manifest.permission.RECORD_AUDIO)) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            try {
                startForeground(NOTIFICATION_ID, notif, type)
            } catch (e: SecurityException) {
                Log.w(TAG, "Falling back foreground service type", e)
                startForeground(NOTIFICATION_ID, notif)
            }
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun startBroadcastPipeline(
        captureSource: StreamCaptureSource,
        orientation: StreamOrientationMode,
        resolutionLabel: String,
        bitrateKbps: Int,
        includeMic: Boolean,
        includeGameAudio: Boolean,
        targets: List<SimulcastTarget>,
        resultCode: Int,
        resultData: Intent?
    ) {
        stopAllBroadcast()
        if (targets.isEmpty()) {
            StreamTelemetryHolder.update {
                it.copy(
                    isRunning = false,
                    connectionPhase = StreamConnectionPhase.ERROR,
                    errorMessage = "No social RTMP destinations configured."
                )
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val metrics = readScreenMetrics()
        val dim = StreamVideoDimensions.resolve(
            resolutionLabel = resolutionLabel,
            orientationMode = orientation,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels
        )
        micMuted.set(!includeMic)
        includeGameAudioFlag.set(includeGameAudio && !captureSource.requiresCamera)
        streamStartNs.set(System.nanoTime())
        encodedFrameCounter.set(0)
        streaming.set(true)

        val relay = SimulcastRtmpRelay(
            metadata = RtmpPublishMetadata(
                width = dim.width,
                height = dim.height,
                fps = dim.fps,
                videoBitrateKbps = bitrateKbps,
                audioBitrateKbps = 128,
                stereo = true
            )
        ) { statusMap ->
            val anyLive = statusMap.values.any { it.status == DestinationLiveStatus.LIVE }
            val anyConnecting = statusMap.values.any { it.status == DestinationLiveStatus.CONNECTING }
            val firstErr = statusMap.values.firstOrNull { it.status == DestinationLiveStatus.ERROR }?.detail
            val phase = when {
                anyLive -> StreamConnectionPhase.LIVE
                anyConnecting -> StreamConnectionPhase.CONNECTING
                firstErr != null -> StreamConnectionPhase.ERROR
                else -> StreamConnectionPhase.IDLE
            }
            StreamTelemetryHolder.update {
                it.copy(
                    connectionPhase = phase,
                    destinationStatuses = statusMap,
                    errorMessage = if (!anyLive && !anyConnecting) firstErr else null
                )
            }
        }
        rtmpRelay = relay

        if (!relay.start(targets)) {
            StreamTelemetryHolder.update {
                it.copy(
                    isRunning = false,
                    connectionPhase = StreamConnectionPhase.ERROR,
                    errorMessage = "Check your RTMP URL and Stream Key."
                )
            }
            stopAllBroadcast()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        StreamTelemetryHolder.update {
            it.copy(
                isRunning = true,
                connectionPhase = StreamConnectionPhase.CONNECTING,
                micMuted = !includeMic,
                fps = dim.fps,
                errorMessage = null
            )
        }

        try {
            // 1. Video Encoder
            val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, dim.width, dim.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
                setInteger(MediaFormat.KEY_FRAME_RATE, dim.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            vCodec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = vCodec.createInputSurface()
            vCodec.start()
            videoEncoder = vCodec
            videoInputSurface = surface

            // 2. Audio Encoder
            val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AUDIO_SAMPLE_RATE, AUDIO_CHANNELS).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()
            audioEncoder = aCodec

            // 3. Attach Capture Source
            when {
                captureSource == StreamCaptureSource.AVATAR_VTUBER -> {
                    AvatarMaskStateHolder.setActive(
                        active = true,
                        forStream = true,
                        note = "${AvatarMaskStateHolder.state.value.persona.displayName} live on stream (face hidden)"
                    )
                    AvatarVoiceAndPoseController.syncWithState(this)
                    startAvatarSurfaceRenderer(surface, dim.width, dim.height, dim.fps)
                }
                captureSource.requiresCamera -> {
                    startCameraCapture(surface, useFront = captureSource == StreamCaptureSource.CAMERA_FRONT)
                }
                else -> {
                    if (resultCode != Activity.RESULT_OK || resultData == null) {
                        throw IllegalStateException("Screen capture permission is required for screen streaming.")
                    }
                    val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    val projection = mgr.getMediaProjection(resultCode, resultData)
                        ?: throw IllegalStateException("Screen capture session unavailable.")
                    mediaProjection = projection
                    projection.registerCallback(object : MediaProjection.Callback() {
                        override fun onStop() {
                            super.onStop()
                            if (streaming.get()) {
                                stopAllBroadcast()
                                stopForeground(STOP_FOREGROUND_REMOVE)
                                stopSelf()
                            }
                        }
                    }, Handler(mainLooper))

                    virtualDisplay = projection.createVirtualDisplay(
                        "YunaRtmpStream",
                        dim.width,
                        dim.height,
                        metrics.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        surface,
                        null,
                        null
                    )
                }
            }

            startAudioCaptureAndEncoding(aCodec)
            startVideoDrainLoop(vCodec, relay)
            startAudioDrainLoop(aCodec, relay)
            startTelemetryLoop(relay)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start real live broadcast pipeline", e)
            StreamTelemetryHolder.update {
                it.copy(
                    isRunning = false,
                    connectionPhase = StreamConnectionPhase.ERROR,
                    errorMessage = e.message ?: "Could not start live encoder."
                )
            }
            stopAllBroadcast()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCameraCapture(encoderSurface: Surface, useFront: Boolean) {
        if (!hasPerm(Manifest.permission.CAMERA)) {
            throw SecurityException("Camera permission is needed for IRL camera streaming.")
        }
        val camMgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val targetLens = if (useFront) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val camId = camMgr.cameraIdList.firstOrNull { id ->
            camMgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetLens
        } ?: camMgr.cameraIdList.firstOrNull()
            ?: throw IllegalStateException("No camera found on this device.")

        val thread = HandlerThread("YunaStreamCamera").apply { start() }
        cameraThread = thread
        val handler = Handler(thread.looper)
        cameraHandler = handler

        camMgr.openCamera(camId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                cameraDevice = camera
                runCatching {
                    @Suppress("DEPRECATION")
                    camera.createCaptureSession(
                        listOf(encoderSurface),
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                cameraSession = session
                                runCatching {
                                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                        addTarget(encoderSurface)
                                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                    }.build()
                                    session.setRepeatingRequest(req, null, handler)
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                StreamTelemetryHolder.update {
                                    it.copy(errorMessage = "Camera encoder session failed to configure.")
                                }
                            }
                        },
                        handler
                    )
                }
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                StreamTelemetryHolder.update {
                    it.copy(errorMessage = "Camera error ($error) during stream.")
                }
            }
        }, handler)
    }

    @SuppressLint("MissingPermission")
    private fun startAudioCaptureAndEncoding(aCodec: MediaCodec) {
        val minBuf = AudioRecord.getMinBufferSize(
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        if (hasPerm(Manifest.permission.RECORD_AUDIO)) {
            micRecord = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    AUDIO_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            }.getOrNull()
            micRecord?.startRecording()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && includeGameAudioFlag.get()) {
                val proj = mediaProjection
                if (proj != null) {
                    gameAudioRecord = runCatching {
                        val captureCfg = AudioPlaybackCaptureConfiguration.Builder(proj)
                            .addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                        AudioRecord.Builder()
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(AUDIO_SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                                    .build()
                            )
                            .setBufferSizeInBytes(minBuf * 2)
                            .setAudioPlaybackCaptureConfig(captureCfg)
                            .build()
                            .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                    }.getOrNull()
                    gameAudioRecord?.startRecording()
                }
            }
        }

        audioCaptureThread = Thread({
            val frameBytes = 4096
            val micBuf = ByteArray(frameBytes)
            val gameBuf = ByteArray(frameBytes)
            val mixBuf = ByteArray(frameBytes)
            while (streaming.get()) {
                val micRead = if (!micMuted.get() && micRecord != null) {
                    micRecord!!.read(micBuf, 0, frameBytes).coerceAtLeast(0)
                } else 0
                if (micRead > 0) {
                    val rms = AvatarMaskRenderer.computePcmRmsNormalized(micBuf, micRead)
                    AvatarMaskStateHolder.update { cur ->
                        cur.copy(voiceLevel = (cur.voiceLevel * 0.45f + rms * 0.55f).coerceIn(0f, 1f))
                    }
                } else {
                    AvatarMaskStateHolder.update { cur ->
                        if (cur.voiceLevel > 0.01f) cur.copy(voiceLevel = cur.voiceLevel * 0.6f) else cur.copy(voiceLevel = 0f)
                    }
                }
                val gameRead = if (includeGameAudioFlag.get() && gameAudioRecord != null) {
                    gameAudioRecord!!.read(gameBuf, 0, frameBytes).coerceAtLeast(0)
                } else 0

                val count = maxOf(micRead, gameRead).let { if (it > 0) it else frameBytes }
                if (micRead > 0 && gameRead > 0) {
                    val samplePairs = minOf(micRead, gameRead) / 2
                    for (i in 0 until samplePairs) {
                        val m = ((micBuf[i * 2 + 1].toInt() shl 8) or (micBuf[i * 2].toInt() and 0xFF)).toShort().toInt()
                        val g = ((gameBuf[i * 2 + 1].toInt() shl 8) or (gameBuf[i * 2].toInt() and 0xFF)).toShort().toInt()
                        val sum = (m + g).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        mixBuf[i * 2] = (sum and 0xFF).toByte()
                        mixBuf[i * 2 + 1] = ((sum shr 8) and 0xFF).toByte()
                    }
                } else if (micRead > 0) {
                    System.arraycopy(micBuf, 0, mixBuf, 0, micRead)
                } else if (gameRead > 0) {
                    System.arraycopy(gameBuf, 0, mixBuf, 0, gameRead)
                } else {
                    mixBuf.fill(0, 0, count)
                    runCatching { Thread.sleep(20) }
                }

                val inIdx = runCatching { aCodec.dequeueInputBuffer(10_000) }.getOrDefault(-1)
                if (inIdx >= 0) {
                    val buf = aCodec.getInputBuffer(inIdx)
                    if (buf != null) {
                        buf.clear()
                        val writeLen = count.coerceAtMost(buf.remaining())
                        buf.put(mixBuf, 0, writeLen)
                        val ptsUs = (System.nanoTime() - streamStartNs.get()) / 1000L
                        runCatching { aCodec.queueInputBuffer(inIdx, 0, writeLen, ptsUs, 0) }
                    }
                }
            }
        }, "YunaAudioCapture").apply {
            isDaemon = true
            start()
        }
    }

    private fun startVideoDrainLoop(vCodec: MediaCodec, relay: SimulcastRtmpRelay) {
        videoDrainThread = Thread({
            val info = MediaCodec.BufferInfo()
            var sentConfig = false
            while (streaming.get()) {
                val outIdx = runCatching { vCodec.dequeueOutputBuffer(info, 15_000) }.getOrDefault(-1)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = vCodec.outputFormat
                        val csd0 = fmt.getByteBuffer("csd-0")?.let { bb ->
                            ByteArray(bb.remaining()).also { bb.get(it) }
                        }
                        val csd1 = fmt.getByteBuffer("csd-1")?.let { bb ->
                            ByteArray(bb.remaining()).also { bb.get(it) }
                        }
                        if (csd0 != null) {
                            FlvMuxer.buildAvcSequenceHeader(csd0, csd1)?.let { seq ->
                                relay.sendVideoConfig(seq)
                                sentConfig = true
                            }
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = vCodec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val data = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.get(data)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                if (!sentConfig) {
                                    FlvMuxer.buildAvcSequenceHeader(data, null)?.let { seq ->
                                        relay.sendVideoConfig(seq)
                                        sentConfig = true
                                    }
                                }
                            } else {
                                val isKey = (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                val tsMs = (info.presentationTimeUs / 1000L).coerceAtLeast(0L)
                                FlvMuxer.buildAvcFrameTag(data, isKey)?.let { tag ->
                                    relay.sendVideoFrame(tag, tsMs, isKey)
                                    encodedFrameCounter.incrementAndGet()
                                }
                            }
                        }
                        runCatching { vCodec.releaseOutputBuffer(outIdx, false) }
                    }
                }
            }
        }, "YunaVideoDrain").apply {
            isDaemon = true
            start()
        }
    }

    private fun startAudioDrainLoop(aCodec: MediaCodec, relay: SimulcastRtmpRelay) {
        audioDrainThread = Thread({
            val info = MediaCodec.BufferInfo()
            var sentConfig = false
            while (streaming.get()) {
                val outIdx = runCatching { aCodec.dequeueOutputBuffer(info, 15_000) }.getOrDefault(-1)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val bb = aCodec.outputFormat.getByteBuffer("csd-0")
                        if (bb != null) {
                            val asc = ByteArray(bb.remaining()).also { bb.get(it) }
                            relay.sendAudioConfig(FlvMuxer.buildAacSequenceHeader(asc))
                            sentConfig = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = aCodec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val data = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.get(data)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                if (!sentConfig) {
                                    relay.sendAudioConfig(FlvMuxer.buildAacSequenceHeader(data))
                                    sentConfig = true
                                }
                            } else {
                                val tsMs = (info.presentationTimeUs / 1000L).coerceAtLeast(0L)
                                relay.sendAudioFrame(FlvMuxer.buildAacFrameTag(data), tsMs)
                            }
                        }
                        runCatching { aCodec.releaseOutputBuffer(outIdx, false) }
                    }
                }
            }
        }, "YunaAudioDrain").apply {
            isDaemon = true
            start()
        }
    }

    private fun startTelemetryLoop(relay: SimulcastRtmpRelay) {
        telemetryThread = Thread({
            var lastBytes = 0L
            while (streaming.get()) {
                runCatching { Thread.sleep(1000) }
                if (!streaming.get()) break
                val nowBytes = relay.bytesSent
                val deltaBytes = (nowBytes - lastBytes).coerceAtLeast(0L)
                lastBytes = nowBytes
                val kbps = ((deltaBytes * 8) / 1000L).toInt()
                val fps = encodedFrameCounter.getAndSet(0)
                val durationMs = ((System.nanoTime() - streamStartNs.get()) / 1_000_000L).coerceAtLeast(0L)

                StreamTelemetryHolder.update {
                    it.copy(
                        durationMs = durationMs,
                        bytesSent = nowBytes,
                        actualBitrateKbps = kbps,
                        fps = fps,
                        droppedFrames = relay.droppedFrames
                    )
                }
                val statusLabel = "${kbps} kbps • ${relay.liveDestinationCount} live"
                getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(statusLabel))
            }
        }, "YunaStreamTelemetry").apply {
            isDaemon = true
            start()
        }
    }

    private fun stopAllBroadcast() {
        streaming.set(false)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { cameraSession?.close() }
        cameraSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { cameraThread?.quitSafely() }
        cameraThread = null
        cameraHandler = null

        runCatching { mediaProjection?.stop() }
        mediaProjection = null

        runCatching { micRecord?.stop() }
        runCatching { micRecord?.release() }
        micRecord = null
        runCatching { gameAudioRecord?.stop() }
        runCatching { gameAudioRecord?.release() }
        gameAudioRecord = null

        runCatching { videoEncoder?.signalEndOfInputStream() }
        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null
        runCatching { videoInputSurface?.release() }
        videoInputSurface = null

        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null

        runCatching { rtmpRelay?.stop() }
        rtmpRelay = null
        runCatching { avatarRenderThread?.interrupt() }
        avatarRenderThread = null
        runCatching { avatarFrameLoader?.release() }
        avatarFrameLoader = null
        if (AvatarMaskStateHolder.state.value.activeForStream) {
            AvatarMaskStateHolder.setActive(
                active = AvatarMaskStateHolder.state.value.activeForCalls,
                forStream = false
            )
            AvatarVoiceAndPoseController.syncWithState(this)
        }
        StreamTelemetryHolder.reset()
    }

    private fun startAvatarSurfaceRenderer(
        encoderSurface: Surface,
        width: Int,
        height: Int,
        fps: Int
    ) {
        val loader = YunaAnimFrameLoader(assets)
        avatarFrameLoader = loader
        val frameIntervalMs = (1000L / fps.coerceIn(15, 60)).coerceAtLeast(16L)
        avatarRenderThread = Thread({
            val startNs = System.nanoTime()
            while (streaming.get() && encoderSurface.isValid) {
                val frameStartMs = System.currentTimeMillis()
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000f).coerceAtLeast(0f)
                val canvas = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        encoderSurface.lockHardwareCanvas()
                    } else {
                        encoderSurface.lockCanvas(null)
                    }
                }.getOrNull() ?: runCatching { encoderSurface.lockCanvas(null) }.getOrNull()

                if (canvas != null) {
                    try {
                        AvatarMaskRenderer.drawScene(
                            canvas = canvas,
                            width = width,
                            height = height,
                            state = AvatarMaskStateHolder.state.value,
                            timeSec = elapsedSec,
                            yunaFrameLoader = loader,
                            showOverlayBadge = false
                        )
                    } finally {
                        runCatching { encoderSurface.unlockCanvasAndPost(canvas) }
                    }
                }

                val tookMs = System.currentTimeMillis() - frameStartMs
                val sleepMs = (frameIntervalMs - tookMs).coerceAtLeast(4L)
                runCatching { Thread.sleep(sleepMs) }
            }
        }, "YunaAvatarEncoderRender").apply {
            isDaemon = true
            start()
        }
    }

    override fun onDestroy() {
        stopAllBroadcast()
        super.onDestroy()
    }

    private fun readScreenMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val displayManager = getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            metrics.widthPixels = bounds.width()
            metrics.heightPixels = bounds.height()
            metrics.densityDpi = resources.configuration.densityDpi
        } else {
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
        }
        if (metrics.widthPixels <= 0) metrics.widthPixels = 1080
        if (metrics.heightPixels <= 0) metrics.heightPixels = 1920
        if (metrics.densityDpi <= 0) metrics.densityDpi = DisplayMetrics.DENSITY_DEFAULT
        return metrics
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Yuna Live Stream Broadcast",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            30,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this,
            31,
            Intent(this, RtmpLiveStreamService::class.java).apply { action = ACTION_STOP_STREAM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Yuna Live Studio")
            .setContentText(statusText)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Stop Stream", stopPi)
            .build()
    }
}
