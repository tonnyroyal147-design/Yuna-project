package com.example.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.model.HandsModeSafetyPolicy
import com.example.wake.AppOpener

/**
 * Turns "open X and ..." or "skydive ..." typed or spoken anywhere into a Hands mode task,
 * so there is no need to visit a menu. All Hands mode safety rules still apply.
 */
object Skydive {

    /** Set by the app's view model, which owns the Hands mode controller. */
    @Volatile
    var starter: ((String, Set<String>) -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())

    private val openThen = Regex(
        "^(?:(?:hey )?yuna[, ]+)?(?:please )?(?:(?:can|could) you )?(?:open|launch) (.{2,30}?) (?:and then|and|then) (.{3,})$",
        RegexOption.IGNORE_CASE
    )
    private val direct = Regex(
        "^(?:(?:hey )?yuna[, ]+)?(?:sky ?dive[:,]?|do:)\\s*(.{3,})$",
        RegexOption.IGNORE_CASE
    )

    /** Returns Yuna's reply when the text was a task request, or null to handle it normally. */
    fun handle(context: Context, rawText: String, isLocked: Boolean): String? {
        val text = rawText.trim().trimEnd('.', '!', '?')

        if (HandsModeStateHolder.state.value.isActiveTask && HandsModeSafetyPolicy.isStopCommand(text)) {
            HandsModeStateHolder.requestStop()
            return "Stopped."
        }

        val opening = openThen.find(text)
        val goal = if (opening != null) text else direct.find(text)?.groupValues?.get(1) ?: return null

        if (isLocked) return "Unlock your phone first, then ask me again."
        if (!HandsModeStateHolder.state.value.enabled) {
            return "Turn on Hands mode once in my menu, then just ask me again."
        }
        val service = YunaHandsAccessibilityService.instance
            ?: return "Turn on Yuna Hands in your phone's Accessibility settings, then ask me again."
        val start = starter ?: return "Open my app once, then ask me again."

        if (opening != null) {
            val name = opening.groupValues[1].lowercase()
            val app = AppOpener.find(context, name) ?: return "I couldn't find an app called $name."
            val (label, packageName) = app
            HandsModeSafetyPolicy.getHardBlockReason(packageName, label)?.let { return it }
            AppOpener.open(context, name)
            handler.postDelayed({ start(goal, setOf(packageName)) }, 3000L)
        } else {
            // Work on whatever app is in front once the keyboard has closed
            handler.postDelayed({
                val front = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
                val allowed = if (front != null && front != context.packageName &&
                    HandsModeSafetyPolicy.getHardBlockReason(front) == null
                ) setOf(front) else emptySet()
                start(goal, allowed)
            }, 1500L)
        }
        return "On it. Watch the pointer, and tap STOP to cancel."
    }
}
