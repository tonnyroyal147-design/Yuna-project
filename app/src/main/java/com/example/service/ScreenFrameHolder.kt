package com.example.service

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory holder connecting the ScreenCaptureService foreground service
 * with Yuna's UI and Gemini multimodal requests.
 */
object ScreenFrameHolder {
    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    private val _hasFrame = MutableStateFlow(false)
    val hasFrame: StateFlow<Boolean> = _hasFrame.asStateFlow()

    @Volatile
    private var latestFrame: Bitmap? = null

    fun setSharing(active: Boolean) {
        _isSharing.value = active
        if (!active) {
            latestFrame = null
            _hasFrame.value = false
        }
    }

    fun updateFrame(bitmap: Bitmap) {
        latestFrame = bitmap
        _hasFrame.value = true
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
