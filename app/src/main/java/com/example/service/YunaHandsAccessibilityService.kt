package com.example.service

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.os.Handler
import android.os.Looper
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.model.HandsActionType
import com.example.model.HandsModeConstants
import com.example.model.HandsModeSafetyPolicy
import com.example.model.HandsPlannedAction
import com.example.model.HandsScreenElement
import com.example.model.HandsScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Dedicated, off-by-default AccessibilityService for Hands mode.
 * This is the ONLY component in Yuna permitted to tap, scroll, or type, and every action is
 * gated by:
 * 1. HandsModeStateHolder.isActivelyRunning() == true
 * 2. Active foreground package is on the user's explicit allowed list
 * 3. Active foreground package is NOT in any hard-blocked category (banking/money/password/security/games)
 * 4. Password fields (isPassword) are never read or typed into.
 */
class YunaHandsAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: YunaHandsAccessibilityService? = null
            private set
    }

    private var lastSnapshotElements = mutableMapOf<Int, HandsScreenElement>()

    private var pointer: View? = null
    private var pointerParams: WindowManager.LayoutParams? = null

    /** Glides a small arrow to where Yuna is about to touch. */
    private suspend fun pointAt(x: Int, y: Int) = withContext(Dispatchers.Main) {
        val wm = getSystemService(WindowManager::class.java) ?: return@withContext
        val d = resources.displayMetrics.density
        if (pointer == null) {
            val arrow = object : View(this@YunaHandsAccessibilityService) {
                private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(150, 100, 255) }
                private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = 2f * d
                }

                override fun onDraw(canvas: Canvas) {
                    val path = Path().apply {
                        moveTo(2f * d, 2f * d)
                        lineTo(28f * d, 13f * d)
                        lineTo(16f * d, 16f * d)
                        lineTo(13f * d, 28f * d)
                        close()
                    }
                    canvas.drawPath(path, fill)
                    canvas.drawPath(path, edge)
                }
            }
            val size = (32 * d).toInt()
            val params = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            params.x = resources.displayMetrics.widthPixels / 2
            params.y = resources.displayMetrics.heightPixels / 2
            if (runCatching { wm.addView(arrow, params) }.isFailure) return@withContext
            pointer = arrow
            pointerParams = params
        }
        val view = pointer ?: return@withContext
        val params = pointerParams ?: return@withContext
        val fromX = params.x
        val fromY = params.y
        for (step in 1..12) {
            if (!HandsModeStateHolder.isActivelyRunning()) return@withContext
            params.x = fromX + (x - fromX) * step / 12
            params.y = fromY + (y - fromY) * step / 12
            runCatching { wm.updateViewLayout(view, params) }
            delay(28L)
        }
        if (HandsModeStateHolder.isActivelyRunning()) delay(250L)
    }

    fun hidePointer() {
        Handler(Looper.getMainLooper()).post {
            pointer?.let { runCatching { getSystemService(WindowManager::class.java)?.removeView(it) } }
            pointer = null
            pointerParams = null
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        HandsModeStateHolder.setServiceConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!HandsModeStateHolder.isActivelyRunning()) return
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank()) {
            HandsModeStateHolder.update { it.copy(activePackageName = pkg) }
        }
    }

    override fun onInterrupt() {
        HandsModeStateHolder.requestStop()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        hidePointer()
        if (instance === this) instance = null
        HandsModeStateHolder.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hidePointer()
        if (instance === this) instance = null
        HandsModeStateHolder.setServiceConnected(false)
        super.onDestroy()
    }

    /**
     * Captures a sanitized list of visible on-screen elements (never reading password fields).
     */
    fun captureSnapshot(): HandsScreenSnapshot? {
        if (!HandsModeStateHolder.isActivelyRunning()) return null
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        val (screenW, screenH) = readScreenSize()
        val elements = mutableListOf<HandsScreenElement>()
        val tempRect = Rect()
        var nextId = 0
        var visited = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || visited >= 180 || elements.size >= HandsModeConstants.MAX_VISIBLE_ELEMENTS) {
                return
            }
            visited++
            // Never read password inputs or expose their values.
            if (node.isPassword) return
            if (node.isVisibleToUser) {
                node.getBoundsInScreen(tempRect)
                val text = node.text?.toString().orEmpty().trim()
                val desc = node.contentDescription?.toString().orEmpty().trim()
                val interactive = node.isClickable || node.isEditable || node.isScrollable
                val hasBounds = tempRect.width() > 4 && tempRect.height() > 4 &&
                    tempRect.left < screenW && tempRect.right > 0 &&
                    tempRect.top < screenH && tempRect.bottom > 0
                if (hasBounds && (interactive || text.isNotBlank() || desc.isNotBlank())) {
                    val el = HandsScreenElement(
                        id = nextId++,
                        text = HandsModeSafetyPolicy.sanitizeScreenText(text),
                        contentDesc = HandsModeSafetyPolicy.sanitizeScreenText(desc),
                        className = node.className?.toString().orEmpty(),
                        boundsLeft = tempRect.left.coerceAtLeast(0),
                        boundsTop = tempRect.top.coerceAtLeast(0),
                        boundsRight = tempRect.right.coerceAtMost(screenW),
                        boundsBottom = tempRect.bottom.coerceAtMost(screenH),
                        isClickable = node.isClickable,
                        isEditable = node.isEditable,
                        isScrollable = node.isScrollable
                    )
                    elements.add(el)
                }
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (visited >= 180 || elements.size >= HandsModeConstants.MAX_VISIBLE_ELEMENTS) break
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

        lastSnapshotElements = elements.associateBy { it.id }.toMutableMap()
        return HandsScreenSnapshot(
            packageName = pkg,
            elements = elements,
            screenWidth = screenW,
            screenHeight = screenH
        )
    }

    /**
     * Executes a single validated action after re-verifying Hands mode is active and the active
     * app is explicitly allowed and not hard-blocked.
     */
    suspend fun executeAction(
        action: HandsPlannedAction,
        allowedPackages: Set<String>
    ): Result<String> {
        if (!HandsModeStateHolder.isActivelyRunning()) {
            return Result.failure(IllegalStateException("Hands mode is stopped."))
        }
        val root = runCatching { rootInActiveWindow }.getOrNull()
            ?: return Result.failure(IllegalStateException("Cannot read active window."))
        val activePkg = root.packageName?.toString().orEmpty()
        try {
            if (!HandsModeSafetyPolicy.isPackageAllowedForHands(activePkg, allowedPackages, ownPackageName = packageName)) {
                val blockedReason = HandsModeSafetyPolicy.getHardBlockReason(activePkg)
                    ?: "App '$activePkg' is not in your Hands mode allowed list."
                return Result.failure(SecurityException(blockedReason))
            }

            return when (action.type) {
                HandsActionType.TAP -> {
                    val target = action.elementId?.let { lastSnapshotElements[it] }
                    val tapX = action.x ?: target?.centerX
                    val tapY = action.y ?: target?.centerY
                    if (tapX == null || tapY == null) {
                        Result.failure(IllegalArgumentException("No valid tap target found."))
                    } else {
                        pointAt(tapX, tapY)
                        if (!HandsModeStateHolder.isActivelyRunning()) {
                            return Result.failure(IllegalStateException("Hands mode is stopped."))
                        }
                        val clickedNode = findNodeByBounds(root, target)
                        val didClick = if (clickedNode != null) {
                            try {
                                clickedNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            } finally {
                                if (clickedNode !== root) recycleNodeCompat(clickedNode)
                            }
                        } else false
                        if (didClick) {
                            Result.success("Tapped ${target?.label ?: "target"}")
                        } else {
                            val ok = dispatchTapGesture(tapX.toFloat(), tapY.toFloat())
                            if (ok) Result.success("Tapped at ($tapX, $tapY)")
                            else Result.failure(IllegalStateException("Tap gesture was cancelled."))
                        }
                    }
                }
                HandsActionType.TYPE -> {
                    val target = action.elementId?.let { lastSnapshotElements[it] }
                    target?.let {
                        pointAt(it.centerX, it.centerY)
                        if (!HandsModeStateHolder.isActivelyRunning()) {
                            return Result.failure(IllegalStateException("Hands mode is stopped."))
                        }
                    }
                    val editable = findEditableNode(root, target)
                        ?: return Result.failure(IllegalStateException("No non-password text field found to type into."))
                    try {
                        if (editable.isPassword) {
                            return Result.failure(SecurityException("Refusing to type into a password field."))
                        }
                        val args = Bundle().apply {
                            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
                        }
                        val ok = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                        if (ok) Result.success("Typed text into ${target?.label ?: "field"}")
                        else Result.failure(IllegalStateException("Field did not accept typed text."))
                    } finally {
                        if (editable !== root) recycleNodeCompat(editable)
                    }
                }
                HandsActionType.SCROLL -> {
                    val (screenW, screenH) = readScreenSize()
                    val startX = screenW / 2f
                    val startY = if (action.direction == "up") screenH * 0.30f else screenH * 0.72f
                    val endY = if (action.direction == "up") screenH * 0.72f else screenH * 0.30f
                    val ok = dispatchSwipeGesture(startX, startY, startX, endY, 320L)
                    if (ok) Result.success("Scrolled ${action.direction}")
                    else Result.failure(IllegalStateException("Scroll gesture was cancelled."))
                }
                HandsActionType.BACK -> {
                    val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                    if (ok) Result.success("Pressed Back")
                    else Result.failure(IllegalStateException("Back action failed."))
                }
                HandsActionType.WAIT -> Result.success("Waited briefly")
                HandsActionType.DONE -> Result.success("Task marked done")
                HandsActionType.ASK_USER -> Result.success("Waiting for your answer")
            }
        } finally {
            recycleNodeCompat(root)
        }
    }

    private fun findNodeByBounds(root: AccessibilityNodeInfo, target: HandsScreenElement?): AccessibilityNodeInfo? {
        if (target == null) return null
        val rect = Rect()
        val targetRect = Rect(target.boundsLeft, target.boundsTop, target.boundsRight, target.boundsBottom)
        var visited = 0
        fun search(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (visited++ > 180 || node.isPassword) return null
            node.getBoundsInScreen(rect)
            if (node.isClickable && rect == targetRect) return node
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                val found = search(child)
                if (found != null) {
                    if (found !== child) recycleNodeCompat(child)
                    return found
                }
                recycleNodeCompat(child)
            }
            return null
        }
        return search(root)
    }

    private fun findEditableNode(root: AccessibilityNodeInfo, target: HandsScreenElement?): AccessibilityNodeInfo? {
        val rect = Rect()
        val targetRect = target?.let { Rect(it.boundsLeft, it.boundsTop, it.boundsRight, it.boundsBottom) }
        var visited = 0
        var fallback: AccessibilityNodeInfo? = null
        fun search(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (visited++ > 180 || node.isPassword) return null
            if (node.isEditable && node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                if (targetRect != null && rect == targetRect) return node
                if (node.isFocused && fallback == null) return node
            }
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                val found = search(child)
                if (found != null) {
                    if (found !== child) recycleNodeCompat(child)
                    return found
                }
                recycleNodeCompat(child)
            }
            return null
        }
        return search(root) ?: fallback
    }

    private suspend fun dispatchTapGesture(x: Float, y: Float): Boolean =
        suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 70L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!dispatched && cont.isActive) cont.resume(false)
        }

    private suspend fun dispatchSwipeGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(false)
            }
        }, null)
        if (!dispatched && cont.isActive) cont.resume(false)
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
