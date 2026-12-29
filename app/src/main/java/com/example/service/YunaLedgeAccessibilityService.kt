package com.example.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional, off-by-default AccessibilityService that reads ONLY screen bounding rectangles
 * of visible buttons and icons so floating Yuna can treat them as ledges to climb and sit on.
 *
 * Strictly read-only:
 * - Never taps, swipes, or types (canPerformGestures="false", never calls performAction).
 * - Never reads text, content descriptions, passwords, or view contents.
 * - Never stores, logs, or transmits any data.
 */
class YunaLedgeAccessibilityService : AccessibilityService() {

    companion object {
        /** Set while connected, so Yuna can draw an accessibility overlay on low-memory phones. */
        @Volatile
        var instance: YunaLedgeAccessibilityService? = null
            private set

        private const val MAX_VISITED_NODES = 120
        private const val MAX_TREE_DEPTH = 10
        private const val MIN_SCAN_INTERVAL_MS = 220L
    }

    private var lastScanAtMs = 0L
    private val tempRect = Rect()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        if (ScreenFrameHolder.isSharing.value) {
            runCatching {
                FloatingYunaService.start(this, ballOnly = !WatchWithMeManager.state.value.isActive)
            }
        }
        ScreenLedgeHolder.setServiceConnected(true)
        refreshLedgesIfActive()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!ScreenLedgeHolder.isClimbingEnabled.value) {
            if (ScreenLedgeHolder.ledges.value.isNotEmpty()) {
                ScreenLedgeHolder.clear()
            }
            return
        }
        val overlay = FloatingYunaStateHolder.state.value
        if (!overlay.isRunning || overlay.isBallOnly || overlay.isHidden || overlay.calmModeEnabled) {
            if (ScreenLedgeHolder.ledges.value.isNotEmpty()) {
                ScreenLedgeHolder.clear()
            }
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastScanAtMs < MIN_SCAN_INTERVAL_MS) return
        lastScanAtMs = now
        refreshLedgesIfActive()
    }

    override fun onInterrupt() {
        ScreenLedgeHolder.clear()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        if (!android.provider.Settings.canDrawOverlays(this)) FloatingYunaService.stop(this)
        ScreenLedgeHolder.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        ScreenLedgeHolder.setServiceConnected(false)
        super.onDestroy()
    }

    private fun refreshLedgesIfActive() {
        if (!ScreenLedgeHolder.isClimbingEnabled.value) {
            ScreenLedgeHolder.clear()
            return
        }
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: run {
            ScreenLedgeHolder.clear()
            return
        }
        // Never scan our own app window while the user is configuring Yuna.
        if (root.packageName?.toString() == packageName) {
            recycleNodeCompat(root)
            ScreenLedgeHolder.clear()
            return
        }

        val collected = mutableListOf<ScreenLedge>()
        var visited = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > MAX_TREE_DEPTH || visited >= MAX_VISITED_NODES) return
            visited++
            if (node.isVisibleToUser && isLedgeCandidate(node)) {
                node.getBoundsInScreen(tempRect)
                if (tempRect.width() > 0 && tempRect.height() > 0) {
                    collected.add(
                        ScreenLedge(
                            left = tempRect.left,
                            top = tempRect.top,
                            right = tempRect.right,
                            bottom = tempRect.bottom
                        )
                    )
                }
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (visited >= MAX_VISITED_NODES) break
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                try {
                    walk(child, depth + 1)
                } finally {
                    recycleNodeCompat(child)
                }
            }
        }

        try {
            walk(root, 0)
        } finally {
            recycleNodeCompat(root)
        }

        val (w, h) = readScreenSize()
        ScreenLedgeHolder.updateLedges(collected, w, h)
    }

    private fun isLedgeCandidate(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return false
        if (node.isClickable) return true
        val cls = node.className?.toString() ?: return false
        return cls.endsWith("Button") ||
            cls.endsWith("ImageButton") ||
            cls.endsWith("ImageView") ||
            cls.endsWith("FloatingActionButton") ||
            cls.contains("Tab")
    }

    private fun readScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(320) to bounds.height().coerceAtLeast(480)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(dm)
            dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(480)
        }
    }

    @Suppress("DEPRECATION")
    private fun recycleNodeCompat(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { node.recycle() }
        }
    }
}
