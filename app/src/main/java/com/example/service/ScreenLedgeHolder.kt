package com.example.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Screen-coordinate bounding rectangle of a visible button or icon used strictly as a ledge
 * for floating Yuna to climb or sit on. Contains NO text, IDs, or personal data.
 */
data class ScreenLedge(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
}

/**
 * Volatile in-memory holder for current visible UI ledges reported by YunaLedgeAccessibilityService.
 * Nothing is ever persisted to disk or sent over the network.
 */
object ScreenLedgeHolder {
    private const val MAX_LEDGES = 18

    private val _ledges = MutableStateFlow<List<ScreenLedge>>(emptyList())
    val ledges: StateFlow<List<ScreenLedge>> = _ledges.asStateFlow()

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _isClimbingEnabled = MutableStateFlow(false)
    val isClimbingEnabled: StateFlow<Boolean> = _isClimbingEnabled.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _isServiceConnected.value = connected
        if (!connected) {
            _ledges.value = emptyList()
        }
    }

    fun setClimbingEnabled(enabled: Boolean) {
        _isClimbingEnabled.value = enabled
        if (!enabled) {
            _ledges.value = emptyList()
        }
    }

    fun updateLedges(rawLedges: List<ScreenLedge>, screenW: Int, screenH: Int) {
        if (!_isClimbingEnabled.value) {
            _ledges.value = emptyList()
            return
        }
        _ledges.value = filterUsableLedges(rawLedges, screenW, screenH)
    }

    fun clear() {
        _ledges.value = emptyList()
    }

    /**
     * Filters raw bounds to comfortable perch surfaces inside the visible screen,
     * excluding status/navigation bar zones and full-screen background containers.
     */
    fun filterUsableLedges(
        rawLedges: List<ScreenLedge>,
        screenW: Int,
        screenH: Int,
        minWidthPx: Int = 72,
        minHeightPx: Int = 40
    ): List<ScreenLedge> {
        if (screenW <= 0 || screenH <= 0) return emptyList()
        val topMargin = (screenH * 0.10f).toInt()
        val bottomMargin = (screenH * 0.88f).toInt()
        val maxLedgeW = (screenW * 0.92f).toInt()
        val maxLedgeH = (screenH * 0.45f).toInt()

        return rawLedges
            .asSequence()
            .filter { r ->
                r.width in minWidthPx..maxLedgeW &&
                    r.height in minHeightPx..maxLedgeH &&
                    r.top in topMargin..bottomMargin &&
                    r.left >= 0 &&
                    r.right <= screenW
            }
            .distinctBy { (it.top / 24) to (it.centerX / 48) }
            .take(MAX_LEDGES)
            .toList()
    }
}
