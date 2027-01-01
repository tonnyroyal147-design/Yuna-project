package com.example.service

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.model.HandsModeSafetyPolicy
import com.example.wake.AppOpener

/**
 * Turns "open X and ..." or "skydive ..." typed or spoken anywhere into a Hands mode task,
 * so there is no need to visit a menu. All Hands mode safety rules still apply.
 */
object Skydive {

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var pendingStart: Runnable? = null

    /** Set by the app's view model, which owns the Hands mode controller. */
    @Volatile
    var starter: ((String, Set<String>) -> Unit)? = null
        set(value) {
            field = value
            if (value == null) cancelPending()
        }

    fun cancelPending() {
        pendingStart?.let { handler.removeCallbacks(it) }
        pendingStart = null
    }

    private fun scheduleStart(delayMs: Long, action: () -> Unit) {
        cancelPending()
        val runnable = Runnable {
            pendingStart = null
            action()
        }
        pendingStart = runnable
        handler.postDelayed(runnable, delayMs)
    }

    private val openThen = Regex(
        "^(?:(?:hey )?yuna[, ]+)?(?:please )?(?:(?:can|could) you )?(?:open|launch)\\s+([A-Za-z0-9._ &'\\-]{2,30}?)(?:,|\\s)+(?:and then|and|then|go to|to)\\s+(.{3,})$",
        RegexOption.IGNORE_CASE
    )
    private val direct = Regex(
        "^(?:(?:hey )?yuna[, ]+)?(?:please )?(?:(?:can|could) you )?(?:(?:use |trigger |start )?(?:hands?|hand)\\s*mode(?:\\s+to|\\s*:)?|(?:hands?|hand):|sky ?dive(?:\\s*gpt)?(?:\\s*:)?|do(?:\\s+in\\s+hands?\\s+mode)?:|learn\\s+(?:from\\s+video|from\\s+screen|from\\s+tutorial)\\s+(?:and\\s+)?(?:do|edit|produce|create|start)?\\s*[:,-]?)\\s*(.{2,})$",
        RegexOption.IGNORE_CASE
    )

    /** Returns Yuna's reply when the text was a task request, or null to handle it normally. */
    fun handle(context: Context, rawText: String, isLocked: Boolean): String? {
        val text = rawText.trim().trimEnd('.', '!', '?')

        val isStop = HandsModeSafetyPolicy.isStopCommand(text)
        if (isStop && (HandsModeStateHolder.state.value.isActiveTask || pendingStart != null)) {
            cancelPending()
            if (HandsModeStateHolder.state.value.isActiveTask) {
                HandsModeStateHolder.requestStop()
            }
            return "Stopped."
        }

        val opening = openThen.find(text)
        val goal = if (opening != null) text else direct.find(text)?.groupValues?.get(1)?.trim() ?: return null

        if (isLocked) return "Unlock your phone first, then ask me again."
        if (!HandsModeStateHolder.state.value.enabled) {
            if (YunaHandsAccessibilityService.instance != null) {
                HandsModeStateHolder.update { it.copy(enabled = true) }
            } else {
                return "Turn on Yuna Hands in your phone's Accessibility settings first, then ask me again."
            }
        }
        if (YunaHandsAccessibilityService.instance == null) {
            return "Turn on Yuna Hands in your phone's Accessibility settings, then ask me again."
        }
        if (starter == null) return "Open my app once, then ask me again."

        val appContext = context.applicationContext
        if (opening != null) {
            val name = opening.groupValues[1].trim().trim(',', '.', '!', '?', ' ').lowercase()
            val app = AppOpener.find(appContext, name) ?: return "I couldn't find an app called $name."
            val (label, packageName) = app
            HandsModeSafetyPolicy.getHardBlockReason(packageName, label)?.let { return it }
            if (!AppOpener.openPackage(appContext, packageName)) {
                return "I couldn't open $label on this phone."
            }
            scheduleStart(3000L) {
                if (!HandsModeStateHolder.state.value.enabled) return@scheduleStart
                if (YunaHandsAccessibilityService.instance == null) return@scheduleStart
                starter?.invoke(goal, setOf(packageName))
            }
        } else {
            // Work on whatever app is in front once the keyboard has closed
            scheduleStart(1500L) {
                if (!HandsModeStateHolder.state.value.enabled) return@scheduleStart
                val liveService = YunaHandsAccessibilityService.instance ?: return@scheduleStart
                val start = starter ?: return@scheduleStart
                val root = runCatching { liveService.rootInActiveWindow }.getOrNull()
                val front = try {
                    root?.packageName?.toString()
                } finally {
                    if (root != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        @Suppress("DEPRECATION")
                        root.recycle()
                    }
                }
                val allowed = if (front != null && front != appContext.packageName &&
                    HandsModeSafetyPolicy.getHardBlockReason(front) == null
                ) setOf(front) else emptySet()
                start(goal, allowed)
            }
        }
        return "On it. Watch the pointer, and tap STOP to cancel."
    }
}
