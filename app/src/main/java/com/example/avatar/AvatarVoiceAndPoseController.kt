package com.example.avatar

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import androidx.core.content.ContextCompat
import com.example.model.AvatarMaskStateHolder
import com.example.streaming.StreamTelemetryHolder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight background sensor tracker for Avatar Mask mode:
 * - Reads live mic PCM RMS amplitude for lip-sync (when not already driven by RtmpLiveStreamService)
 * - Optionally reads front camera small YUV frames in RAM ONLY -> FaceDetector head offset/tilt
 *   (camera pixels never leave RAM or get encoded/displayed).
 */
object AvatarVoiceAndPoseController {

    private val running = AtomicBoolean(false)
    private var micThread: Thread? = null
    private var micRecord: AudioRecord? = null

    private var cameraDevice: CameraDevice? = null
    private var cameraSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var cameraThread: HandlerThread? = null
    private var lastPoseAnalysisMs = 0L

    fun syncWithState(context: Context) {
        val state = AvatarMaskStateHolder.state.value
        val streamRunning = StreamTelemetryHolder.state.value.isRunning
        val needStandaloneMic = state.isActive && state.voiceLipSyncEnabled && !streamRunning
        val needCameraPose = state.isActive && state.faceTrackingEnabled

        if (!state.isActive) {
            stopAll()
            return
        }

        running.set(true)
        if (needStandaloneMic) {
            startMicMonitor(context.applicationContext)
        } else {
            stopMicMonitor()
        }

        if (needCameraPose) {
            startPrivateFaceTracker(context.applicationContext)
        } else {
            stopFaceTracker()
        }
    }

    fun stopAll() {
        running.set(false)
        stopMicMonitor()
        stopFaceTracker()
    }

    @SuppressLint("MissingPermission")
    private fun startMicMonitor(context: Context) {
        if (micThread != null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        }.getOrNull() ?: return

        micRecord = recorder
        runCatching { recorder.startRecording() }
        micThread = Thread({
            val buf = ByteArray(1024)
            var smoothed = 0f
            while (running.get() && AvatarMaskStateHolder.state.value.isActive && !StreamTelemetryHolder.state.value.isRunning) {
                val read = runCatching { recorder.read(buf, 0, buf.size) }.getOrDefault(0)
                if (read > 0) {
                    val rms = AvatarMaskRenderer.computePcmRmsNormalized(buf, read)
                    smoothed = (smoothed * 0.45f + rms * 0.55f).coerceIn(0f, 1f)
                    AvatarMaskStateHolder.update { it.copy(voiceLevel = smoothed) }
                } else {
                    runCatching { Thread.sleep(25) }
                }
            }
            AvatarMaskStateHolder.update { it.copy(voiceLevel = 0f) }
        }, "YunaAvatarMicSync").apply {
            isDaemon = true
            start()
        }
    }

    private fun stopMicMonitor() {
        runCatching { micThread?.interrupt() }
        micThread = null
        runCatching { micRecord?.stop() }
        runCatching { micRecord?.release() }
        micRecord = null
    }

    @SuppressLint("MissingPermission")
    private fun startPrivateFaceTracker(context: Context) {
        if (cameraDevice != null || cameraThread != null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val mgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        val frontId = mgr.cameraIdList.firstOrNull { id ->
            mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        } ?: mgr.cameraIdList.firstOrNull() ?: return

        val thread = HandlerThread("YunaAvatarPoseTracker").apply { start() }
        cameraThread = thread
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(160, 120, ImageFormat.YUV_420_888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ ir ->
            val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastPoseAnalysisMs < 90L) return@setOnImageAvailableListener
                lastPoseAnalysisMs = now

                val rgb565 = yuvLuminanceToRgb565Bitmap(img, targetW = 120, targetH = 90)
                if (rgb565 != null) {
                    try {
                        val pose = AvatarMaskRenderer.estimateHeadPoseFromRgb565Bitmap(rgb565, mirrorX = true)
                        AvatarMaskStateHolder.update { cur ->
                            if (pose.detected) {
                                cur.copy(
                                    headOffsetX = cur.headOffsetX * 0.6f + pose.offsetX * 0.4f,
                                    headOffsetY = cur.headOffsetY * 0.6f + pose.offsetY * 0.4f,
                                    headTiltDeg = cur.headTiltDeg * 0.6f + pose.tiltDeg * 0.4f,
                                    isFaceDetected = true
                                )
                            } else {
                                cur.copy(
                                    headOffsetX = cur.headOffsetX * 0.85f,
                                    headOffsetY = cur.headOffsetY * 0.85f,
                                    headTiltDeg = cur.headTiltDeg * 0.85f,
                                    isFaceDetected = false
                                )
                            }
                        }
                    } finally {
                        if (!rgb565.isRecycled) rgb565.recycle()
                    }
                }
            } finally {
                img.close()
            }
        }, handler)

        runCatching {
            mgr.openCamera(frontId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    runCatching {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(
                            listOf(reader.surface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    cameraSession = session
                                    runCatching {
                                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(reader.surface)
                                        }.build()
                                        session.setRepeatingRequest(req, null, handler)
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    stopFaceTracker()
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
                    stopFaceTracker()
                }
            }, handler)
        }
    }

    private fun stopFaceTracker() {
        runCatching { cameraSession?.close() }
        cameraSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { cameraThread?.quitSafely() }
        cameraThread = null
    }

    private fun yuvLuminanceToRgb565Bitmap(image: Image, targetW: Int, targetH: Int): Bitmap? {
        val planeY = image.planes.firstOrNull() ?: return null
        val yBuf = planeY.buffer
        val rowStride = planeY.rowStride
        val pixelStride = planeY.pixelStride
        val srcW = image.width.coerceAtLeast(1)
        val srcH = image.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
        val pixels = IntArray(targetW * targetH)
        for (ty in 0 until targetH) {
            val sy = (ty * srcH / targetH).coerceIn(0, srcH - 1)
            for (tx in 0 until targetW) {
                val sx = (tx * srcW / targetW).coerceIn(0, srcW - 1)
                val offset = sy * rowStride + sx * pixelStride
                if (offset in 0 until yBuf.limit()) {
                    val luma = yBuf.get(offset).toInt() and 0xFF
                    pixels[ty * targetW + tx] = (0xFF shl 24) or (luma shl 16) or (luma shl 8) or luma
                }
            }
        }
        bmp.setPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        return bmp
    }
}
