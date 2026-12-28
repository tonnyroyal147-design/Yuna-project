package com.example.service

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory holder connecting ScreenCaptureService with Yuna's UI and vision requests.
 * One-shot screenshots are delivered once, consumed immediately, and discarded after answering.
 */
object ScreenFrameHolder {
    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    private val _hasFrame = MutableStateFlow(false)
    val hasFrame: StateFlow<Boolean> = _hasFrame.asStateFlow()

    private val _isLooking = MutableStateFlow(false)
    val isLooking: StateFlow<Boolean> = _isLooking.asStateFlow()

    private val oneShotSeqCounter = AtomicLong(0L)
    private val _oneShotFrameSeq = MutableStateFlow(0L)
    val oneShotFrameSeq: StateFlow<Long> = _oneShotFrameSeq.asStateFlow()

    @Volatile
    private var latestFrame: Bitmap? = null

    @Volatile
    private var pendingOneShotFrame: Bitmap? = null

    fun setSharing(active: Boolean) {
        _isSharing.value = active
        if (!active) {
            latestFrame?.let { if (!it.isRecycled) it.recycle() }
            latestFrame = null
            _hasFrame.value = false
        }
    }

    fun setLooking(looking: Boolean) {
        _isLooking.value = looking
    }

    fun updateFrame(bitmap: Bitmap) {
        val prev = latestFrame
        latestFrame = bitmap
        if (prev != null && prev !== bitmap && !prev.isRecycled) {
            prev.recycle()
        }
        _hasFrame.value = true
    }

    fun deliverOneShotFrame(bitmap: Bitmap) {
        val prev = pendingOneShotFrame
        pendingOneShotFrame = bitmap
        if (prev != null && prev !== bitmap && !prev.isRecycled) {
            prev.recycle()
        }
        _oneShotFrameSeq.value = oneShotSeqCounter.incrementAndGet()
    }

    /**
     * Returns the pending one-shot frame exactly once and immediately clears the stored reference
     * so screenshots are never retained in memory after being handed off to the vision call.
     */
    fun consumeOneShotFrameAndClear(): Bitmap? {
        val bmp = pendingOneShotFrame
        pendingOneShotFrame = null
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun clearAllFrames() {
        latestFrame?.let { if (!it.isRecycled) it.recycle() }
        latestFrame = null
        pendingOneShotFrame?.let { if (!it.isRecycled) it.recycle() }
        pendingOneShotFrame = null
        _hasFrame.value = false
        _isLooking.value = false
    }

    fun getLatestFrameCopy(): Bitmap? {
        val current = latestFrame ?: return null
        return if (!current.isRecycled) {
            current.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            null
        }
    }
}
