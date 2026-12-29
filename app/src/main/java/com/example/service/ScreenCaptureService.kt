package com.example.service

import android.Manifest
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
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service compliant with Android 14+ mediaProjection (and optional microphone) rules.
 * Supports:
 * 1. One-shot "Read my screen" capture (ACTION_CAPTURE_ONCE) — captures one frame & stops.
 * 2. Continuous screen share (ACTION_START) — keeps latest frame in memory for floating chat.
 * 3. Stage 5 "Watch with me" (ACTION_START_WATCH) — strictly <= 1 FPS, runs on-device OCR for
 *    concise transient session notes, never saves images or audio to disk, and provides
 *    Pause/Resume, Mute, Reconnect, and Stop notification controls.
 */
class ScreenCaptureService : Service() {

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "yuna_screen_share"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_CAPTURE_ONCE = "com.example.action.CAPTURE_ONCE"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"

        const val ACTION_START_WATCH = "com.example.action.START_WATCH_WITH_ME"
        const val ACTION_PAUSE_WATCH = "com.example.action.PAUSE_WATCH_WITH_ME"
        const val ACTION_RESUME_WATCH = "com.example.action.RESUME_WATCH_WITH_ME"
        const val ACTION_TOGGLE_MUTE_WATCH = "com.example.action.TOGGLE_MUTE_WATCH_WITH_ME"
        const val ACTION_RECONNECT_WATCH = "com.example.action.RECONNECT_WATCH_WITH_ME"
        const val ACTION_STOP_WATCH = "com.example.action.STOP_WATCH_WITH_ME"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_WATCH_ONLINE = "extra_watch_online"

        private const val MAX_DIMENSION_PX = 1080
        private const val MIN_FRAME_INTERVAL_MS = 650L
        const val MIN_WATCH_FRAME_INTERVAL_MS = 1000L // Strictly <= 1 FPS
        private const val HIDE_SETTLE_DELAY_MS = 280L
        private const val ONE_SHOT_TIMEOUT_MS = 3500L

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            startCompat(context, intent)
        }

        fun startWatch(context: Context, resultCode: Int, data: Intent, isOnline: Boolean) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START_WATCH
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_WATCH_ONLINE, isOnline)
            }
            startCompat(context, intent)
        }

        fun captureOnce(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_CAPTURE_ONCE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            startCompat(context, intent)
        }

        fun sendWatchAction(context: Context, action: String) {
            val intent = Intent(context, ScreenCaptureService::class.java).setAction(action)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        private fun startCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var lastFrameAtMs = 0L
    private var isOneShotMode = false
    private var isWatchMode = false
    private var lastOcrSnippet = ""
    private val oneShotDelivered = AtomicBoolean(false)
    private val ocrBusy = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP, ACTION_STOP_WATCH -> {
                val wasWatch = isWatchMode || intent.action == ACTION_STOP_WATCH
                isWatchMode = false
                cleanupCapture()
                ScreenFrameHolder.clearAllFrames()
                if (wasWatch && WatchWithMeManager.state.value.isActive) {
                    WatchWithMeManager.stopSession()
                }
                if (!wasWatch) {
                    syncFloatingAfterShareStop()
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_WATCH -> {
                if (isWatchMode) {
                    WatchWithMeManager.pauseSession()
                    updateWatchNotification()
                }
                return START_NOT_STICKY
            }
            ACTION_RESUME_WATCH -> {
                if (isWatchMode) {
                    WatchWithMeManager.resumeSession()
                    updateWatchNotification()
                }
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE_WATCH -> {
                if (isWatchMode) {
                    WatchWithMeManager.toggleMute()
                    updateWatchNotification()
                }
                return START_NOT_STICKY
            }
            ACTION_RECONNECT_WATCH -> {
                if (isWatchMode) {
                    WatchWithMeManager.reconnect()
                    updateWatchNotification()
                }
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_ONCE -> {
                val (resultCode, resultData) = extractResult(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isOneShotMode = true
                isWatchMode = false
                oneShotDelivered.set(false)
                startAsForeground(oneShot = true, watchMode = false)
                startOneShotProjection(resultCode, resultData)
            }
            ACTION_START_WATCH -> {
                val (resultCode, resultData) = extractResult(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    WatchWithMeManager.stopSession()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val isOnline = intent.getBooleanExtra(EXTRA_WATCH_ONLINE, true)
                isOneShotMode = false
                isWatchMode = true
                lastOcrSnippet = ""
                WatchWithMeManager.startSession(isOnline = isOnline)
                startAsForeground(oneShot = false, watchMode = true)
                startProjection(resultCode, resultData, watchMode = true)
            }
            ACTION_START -> {
                val (resultCode, resultData) = extractResult(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isOneShotMode = false
                isWatchMode = false
                startAsForeground(oneShot = false, watchMode = false)
                startProjection(resultCode, resultData, watchMode = false)
            }
        }
        return START_NOT_STICKY
    }

    private fun extractResult(intent: Intent): Pair<Int, Intent?> {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        return resultCode to resultData
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startAsForeground(oneShot: Boolean, watchMode: Boolean) {
        val notification = if (watchMode) {
            buildWatchNotification()
        } else {
            buildNotification(oneShot)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (watchMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMicPermission()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            try {
                startForeground(NOTIFICATION_ID, notification, type)
            } catch (e: SecurityException) {
                Log.w(TAG, "Falling back to mediaProjection FGS type", e)
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startOneShotProjection(resultCode: Int, resultData: Intent) {
        cleanupCapture()
        FloatingYunaService.setTempHiddenForCapture(this, true)
        ScreenFrameHolder.setLooking(true)

        val thread = HandlerThread("YunaOneShotCapture").apply { start() }
        workerThread = thread
        val handler = Handler(thread.looper)
        workerHandler = handler

        val timeoutRunnable = Runnable {
            if (oneShotDelivered.compareAndSet(false, true)) {
                Log.w(TAG, "One-shot screen capture timed out")
                finishOneShot(captured = null)
            }
        }
        handler.postDelayed(timeoutRunnable, ONE_SHOT_TIMEOUT_MS)

        handler.postDelayed({
            try {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = manager.getMediaProjection(resultCode, resultData)
                if (projection == null) {
                    if (oneShotDelivered.compareAndSet(false, true)) {
                        finishOneShot(captured = null)
                    }
                    return@postDelayed
                }

                projection.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() {
                        super.onStop()
                        if (oneShotDelivered.compareAndSet(false, true)) {
                            finishOneShot(captured = null)
                        }
                    }
                }, handler)

                val metrics = readScreenMetrics()
                val maxSide = max(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)
                val scale = (MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()).coerceAtMost(1f)
                val capWidth = (metrics.widthPixels * scale).roundToInt().coerceAtLeast(320)
                val capHeight = (metrics.heightPixels * scale).roundToInt().coerceAtLeast(320)

                val reader = ImageReader.newInstance(capWidth, capHeight, PixelFormat.RGBA_8888, 2)
                reader.setOnImageAvailableListener({ r ->
                    val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        if (!oneShotDelivered.compareAndSet(false, true)) return@setOnImageAvailableListener
                        handler.removeCallbacks(timeoutRunnable)
                        val cropped = copyImageToBitmap(image, capWidth, capHeight)
                        finishOneShot(captured = cropped)
                    } catch (e: Exception) {
                        Log.w(TAG, "One-shot frame capture failed", e)
                        if (oneShotDelivered.compareAndSet(false, true)) {
                            finishOneShot(captured = null)
                        }
                    } finally {
                        image.close()
                    }
                }, handler)

                val display = projection.createVirtualDisplay(
                    "YunaOneShotScreen",
                    capWidth,
                    capHeight,
                    metrics.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    reader.surface,
                    null,
                    handler
                )

                mediaProjection = projection
                imageReader = reader
                virtualDisplay = display
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start one-shot MediaProjection", e)
                if (oneShotDelivered.compareAndSet(false, true)) {
                    finishOneShot(captured = null)
                }
            }
        }, HIDE_SETTLE_DELAY_MS)
    }

    private fun finishOneShot(captured: Bitmap?) {
        cleanupCapture()
        FloatingYunaService.setTempHiddenForCapture(this, false)
        if (captured != null) {
            ScreenFrameHolder.deliverOneShotFrame(captured)
        } else {
            ScreenFrameHolder.setLooking(false)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startProjection(resultCode: Int, resultData: Intent, watchMode: Boolean) {
        cleanupCapture()
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                Log.e(TAG, "getMediaProjection returned null")
                if (watchMode) WatchWithMeManager.stopSession()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }

            val thread = HandlerThread("YunaScreenCapture").apply { start() }
            workerThread = thread
            workerHandler = Handler(thread.looper)

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    super.onStop()
                    val wasWatch = isWatchMode
                    val wasOneShot = isOneShotMode
                    isWatchMode = false
                    cleanupCapture()
                    if (wasWatch && WatchWithMeManager.state.value.isActive) {
                        WatchWithMeManager.stopSession()
                    }
                    if (!wasWatch && !wasOneShot) {
                        syncFloatingAfterShareStop()
                    }
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }, workerHandler)

            val metrics = readScreenMetrics()
            val maxSide = max(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)
            val scale = (MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()).coerceAtMost(1f)
            val capWidth = (metrics.widthPixels * scale).roundToInt().coerceAtLeast(320)
            val capHeight = (metrics.heightPixels * scale).roundToInt().coerceAtLeast(320)

            val reader = ImageReader.newInstance(capWidth, capHeight, PixelFormat.RGBA_8888, 2)
            reader.setOnImageAvailableListener({ r ->
                val now = System.currentTimeMillis()
                val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    if (watchMode) {
                        if (!WatchWithMeManager.shouldProcessNextFrame(now)) {
                            return@setOnImageAvailableListener
                        }
                        if (now - lastFrameAtMs < MIN_WATCH_FRAME_INTERVAL_MS) {
                            return@setOnImageAvailableListener
                        }
                        val cropped = copyImageToBitmap(image, capWidth, capHeight)
                            ?: return@setOnImageAvailableListener
                        lastFrameAtMs = now
                        WatchWithMeManager.markFrameProcessed(now)

                        val ocrCopy = if (!ocrBusy.get()) {
                            runCatching { cropped.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                        } else null

                        val watchState = WatchWithMeManager.state.value
                        if (watchState.isOnlineMode && !watchState.isPaused) {
                            ScreenFrameHolder.updateFrame(cropped)
                        } else {
                            // Offline OCR mode keeps no image buffer after transient OCR copy.
                            if (!cropped.isRecycled) cropped.recycle()
                        }

                        if (ocrCopy != null) {
                            runTransientOcrForNote(ocrCopy)
                        }
                    } else {
                        if (now - lastFrameAtMs < MIN_FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                        val cropped = copyImageToBitmap(image, capWidth, capHeight)
                            ?: return@setOnImageAvailableListener
                        ScreenFrameHolder.updateFrame(cropped)
                        lastFrameAtMs = now
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture skipped", e)
                } finally {
                    image.close()
                }
            }, workerHandler)

            val display = projection.createVirtualDisplay(
                if (watchMode) "YunaWatchWithMe" else "YunaScreenShare",
                capWidth,
                capHeight,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                workerHandler
            )

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = display
            ScreenFrameHolder.setSharing(true)
            FloatingYunaService.start(this, ballOnly = !watchMode)
            FloatingYunaService.setTempHiddenForCapture(this, false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            if (watchMode) WatchWithMeManager.stopSession()
            cleanupCapture()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun runTransientOcrForNote(bitmap: Bitmap) {
        if (!ocrBusy.compareAndSet(false, true)) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        serviceScope.launch {
            try {
                val rawText = OnDeviceScreenOcr.recognizeText(bitmap)
                val snippet = OnDeviceScreenOcr.summarizeOcrText(rawText, maxChars = 160)
                if (snippet.isNotBlank() && !isSameMoment(snippet, lastOcrSnippet)) {
                    lastOcrSnippet = snippet
                    val watchState = WatchWithMeManager.state.value
                    val label = if (watchState.isOnlineMode) {
                        "Screen text noted"
                    } else {
                        "Offline OCR noted"
                    }
                    WatchWithMeManager.recordNote(summary = label, ocrSnippet = snippet)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Transient OCR skipped", e)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
                ocrBusy.set(false)
            }
        }
    }

    private fun isSameMoment(a: String, b: String): Boolean {
        if (b.isBlank()) return false
        val normA = a.lowercase().take(70)
        val normB = b.lowercase().take(70)
        return normA == normB
    }

    private fun copyImageToBitmap(image: android.media.Image, capWidth: Int, capHeight: Int): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * capWidth
        val raw = Bitmap.createBitmap(
            capWidth + rowPadding / pixelStride,
            capHeight,
            Bitmap.Config.ARGB_8888
        )
        raw.copyPixelsFromBuffer(buffer)
        return if (rowPadding > 0) {
            val trimmed = Bitmap.createBitmap(raw, 0, 0, capWidth, capHeight)
            raw.recycle()
            trimmed
        } else {
            raw
        }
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

    private fun syncFloatingAfterShareStop() {
        val snap = FloatingYunaStateHolder.state.value
        if (snap.startedByShare) {
            FloatingYunaService.stop(this)
        } else if (snap.isRunning && snap.isBallOnly) {
            FloatingYunaService.setBallOnlyMode(this, false)
        }
    }

    private fun cleanupCapture() {
        ScreenFrameHolder.setSharing(false)
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { imageReader?.close() } catch (_: Exception) {}
        imageReader = null
        try { mediaProjection?.stop() } catch (_: Exception) {}
        mediaProjection = null
        try { workerThread?.quitSafely() } catch (_: Exception) {}
        workerThread = null
        workerHandler = null
    }

    override fun onDestroy() {
        val wasWatch = isWatchMode
        isWatchMode = false
        cleanupCapture()
        if (wasWatch && WatchWithMeManager.state.value.isActive) {
            WatchWithMeManager.stopSession()
        }
        if (isOneShotMode) {
            FloatingYunaService.setTempHiddenForCapture(this, false)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_screen),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun updateWatchNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildWatchNotification())
    }

    private fun buildWatchNotification(): Notification {
        val watch = WatchWithMeManager.state.value
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseResumeAction = if (watch.isPaused) ACTION_RESUME_WATCH else ACTION_PAUSE_WATCH
        val pauseResumeLabel = getString(
            if (watch.isPaused) R.string.watch_action_resume else R.string.watch_action_pause
        )
        val pauseResumePi = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenCaptureService::class.java).setAction(pauseResumeAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val muteLabel = getString(
            if (watch.isMuted) R.string.watch_action_unmute else R.string.watch_action_mute
        )
        val mutePi = PendingIntent.getService(
            this,
            12,
            Intent(this, ScreenCaptureService::class.java).setAction(ACTION_TOGGLE_MUTE_WATCH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this,
            13,
            Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP_WATCH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = when {
            watch.isPaused -> getString(R.string.watch_notif_text_paused)
            watch.isOnlineMode -> getString(R.string.watch_notif_text_online)
            else -> getString(R.string.watch_notif_text_offline)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.watch_notif_title))
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, pauseResumeLabel, pauseResumePi)
            .addAction(0, muteLabel, mutePi)
            .addAction(0, getString(R.string.watch_action_stop), stopPi)
            .build()
    }

    private fun buildNotification(oneShot: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (oneShot) {
            getString(R.string.screen_looking_status)
        } else {
            getString(R.string.notif_screen_title)
        }
        val text = if (oneShot) {
            getString(R.string.screen_read_one_shot_note)
        } else {
            getString(R.string.notif_screen_text)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }
}
