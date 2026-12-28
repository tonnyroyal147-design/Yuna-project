package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Foreground service compliant with Android 14+ mediaProjection rules.
 * Supports one-shot "Read my screen" capture (ACTION_CAPTURE_ONCE):
 * 1. Temporarily hides floating Yuna so she is not in the screenshot.
 * 2. Captures exactly ONE downscaled frame.
 * 3. Immediately tears down MediaProjection / VirtualDisplay / ImageReader and stops itself
 *    so there is ZERO background capture.
 * 4. Restores floating Yuna and delivers the single frame to ScreenFrameHolder.
 */
class ScreenCaptureService : Service() {

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "yuna_screen_share"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_CAPTURE_ONCE = "com.example.action.CAPTURE_ONCE"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val MAX_DIMENSION_PX = 1080
        private const val MIN_FRAME_INTERVAL_MS = 650L
        private const val HIDE_SETTLE_DELAY_MS = 280L
        private const val ONE_SHOT_TIMEOUT_MS = 3500L

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun captureOnce(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_CAPTURE_ONCE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var lastFrameAtMs = 0L
    private var isOneShotMode = false
    private val oneShotDelivered = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cleanupCapture()
                ScreenFrameHolder.clearAllFrames()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_ONCE -> {
                val (resultCode, resultData) = extractResult(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isOneShotMode = true
                oneShotDelivered.set(false)
                startAsForeground(oneShot = true)
                startOneShotProjection(resultCode, resultData)
            }
            ACTION_START -> {
                val (resultCode, resultData) = extractResult(intent)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                isOneShotMode = false
                startAsForeground(oneShot = false)
                startProjection(resultCode, resultData)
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

    private fun startAsForeground(oneShot: Boolean) {
        val notification = buildNotification(oneShot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startOneShotProjection(resultCode: Int, resultData: Intent) {
        cleanupCapture()
        // Hide floating Yuna before the screenshot is taken so she isn't captured.
        FloatingYunaService.setTempHiddenForCapture(this, true)
        ScreenFrameHolder.setLooking(true)

        val thread = HandlerThread("YunaOneShotCapture").apply { start() }
        workerThread = thread
        val handler = Handler(thread.looper)
        workerHandler = handler

        // Safety timeout: never linger in the background if Android yields no frame.
        val timeoutRunnable = Runnable {
            if (oneShotDelivered.compareAndSet(false, true)) {
                Log.w(TAG, "One-shot screen capture timed out")
                finishOneShot(captured = null)
            }
        }
        handler.postDelayed(timeoutRunnable, ONE_SHOT_TIMEOUT_MS)

        // Wait briefly for the compositor to remove floating Yuna from the screen.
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
        // Release MediaProjection immediately so capture NEVER continues in background.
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

    private fun startProjection(resultCode: Int, resultData: Intent) {
        cleanupCapture()
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                Log.e(TAG, "getMediaProjection returned null")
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
                    cleanupCapture()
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
                    if (now - lastFrameAtMs < MIN_FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                    val cropped = copyImageToBitmap(image, capWidth, capHeight) ?: return@setOnImageAvailableListener
                    ScreenFrameHolder.updateFrame(cropped)
                    lastFrameAtMs = now
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture skipped", e)
                } finally {
                    image.close()
                }
            }, workerHandler)

            val display = projection.createVirtualDisplay(
                "YunaScreenShare",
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
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            cleanupCapture()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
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
        cleanupCapture()
        if (isOneShotMode) {
            FloatingYunaService.setTempHiddenForCapture(this, false)
        }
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
