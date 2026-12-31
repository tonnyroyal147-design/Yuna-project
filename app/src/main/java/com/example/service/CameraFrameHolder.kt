package com.example.service

import android.graphics.Bitmap
import com.example.model.CameraLensFacing
import com.example.model.LiveCameraState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory holder for live front/back camera frames while talking with Yuna.
 * - Off by default; starts only when user turns on Live Camera.
 * - Rate-limited to at most ~1 frame/sec in RAM and immediately recycled/cleared on stop.
 * - Never persists camera images or video to disk.
 */
object CameraFrameHolder {
    const val MIN_FRAME_INTERVAL_MS = 950L

    private val _state = MutableStateFlow(LiveCameraState())
    val state: StateFlow<LiveCameraState> = _state.asStateFlow()

    private val lastFrameAtMs = AtomicLong(0L)

    private val frameLock = Any()

    @Volatile
    private var latestFrame: Bitmap? = null

    fun start(lensFacing: CameraLensFacing) {
        lastFrameAtMs.set(0L)
        _state.update {
            it.copy(
                isActive = true,
                lensFacing = lensFacing
            )
        }
    }

    fun setLensFacing(lensFacing: CameraLensFacing) {
        clearBitmapOnly()
        lastFrameAtMs.set(0L)
        _state.update {
            it.copy(
                lensFacing = lensFacing,
                hasFrame = false
            )
        }
    }

    fun flipLens(): CameraLensFacing {
        val next = if (_state.value.lensFacing == CameraLensFacing.FRONT) {
            CameraLensFacing.BACK
        } else {
            CameraLensFacing.FRONT
        }
        setLensFacing(next)
        return next
    }

    fun shouldCaptureNextFrame(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!_state.value.isActive) return false
        return (nowMs - lastFrameAtMs.get()) >= MIN_FRAME_INTERVAL_MS
    }

    fun updateFrame(bitmap: Bitmap, nowMs: Long = System.currentTimeMillis()) {
        if (!_state.value.isActive) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        lastFrameAtMs.set(nowMs)
        synchronized(frameLock) {
            val prev = latestFrame
            latestFrame = bitmap
            if (prev != null && prev !== bitmap && !prev.isRecycled) {
                prev.recycle()
            }
        }
        _state.update { it.copy(hasFrame = true) }
    }

    fun getLatestFrameCopy(): Bitmap? {
        if (!_state.value.isActive) return null
        return synchronized(frameLock) {
            val current = latestFrame ?: return@synchronized null
            if (!current.isRecycled) {
                runCatching { current.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            } else {
                null
            }
        }
    }

    fun stop() {
        clearBitmapOnly()
        lastFrameAtMs.set(0L)
        _state.update {
            it.copy(
                isActive = false,
                hasFrame = false
            )
        }
    }

    private fun clearBitmapOnly() {
        synchronized(frameLock) {
            val prev = latestFrame
            latestFrame = null
            if (prev != null && !prev.isRecycled) {
                prev.recycle()
            }
        }
    }
}
