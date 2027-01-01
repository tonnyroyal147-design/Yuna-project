package com.example.service

import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import org.json.JSONArray
import org.json.JSONObject

enum class BallPinnedShortcut(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    RECENT_TOOL(
        id = "recent_tool",
        label = "Recent tool",
        shortLabel = "Recent",
        description = "Re-run your most recent quick tool in 1 tap."
    ),
    QUICK_CALL(
        id = "quick_call",
        label = "Quick call",
        shortLabel = "Call",
        description = "Call your top person from Call Journal in 1 tap."
    ),
    READ_SCREEN(
        id = "read_screen",
        label = "Read screen",
        shortLabel = "Look",
        description = "Ask Yuna to summarize or explain your screen."
    ),
    TORCH(
        id = "torch",
        label = "Flashlight",
        shortLabel = "Light",
        description = "Toggle the device flashlight offline."
    ),
    TIMER_5M(
        id = "timer_5m",
        label = "5m Timer",
        shortLabel = "5m Timer",
        description = "Start a quick 5-minute countdown timer."
    ),
    CALL_JOURNAL(
        id = "call_journal",
        label = "Call log",
        shortLabel = "Calls",
        description = "Open Call Journal and caller profiles."
    ),
    AVATAR_MASK(
        id = "avatar_mask",
        label = "Avatar Mask",
        shortLabel = "Avatar",
        description = "Hide your face with a voice-synced character avatar on calls & streams."
    ),
    HANDS_MODE(
        id = "hands_mode",
        label = "Hands / Skydive",
        shortLabel = "Hands",
        description = "Control screen & execute tasks in Hands mode (Skydive GPT style)."
    );

    companion object {
        const val MAX_PINNED_COUNT = 3
        val DEFAULT_PINNED_IDS: List<String> = listOf(RECENT_TOOL.id, QUICK_CALL.id)

        fun fromId(id: String?): BallPinnedShortcut? =
            entries.firstOrNull { it.id == id?.trim() }

        fun normalizePinnedIds(ids: List<String>): List<String> =
            ids.mapNotNull { fromId(it)?.id }
                .distinct()
                .take(MAX_PINNED_COUNT)

        fun togglePinnedId(current: List<String>, targetId: String): List<String> {
            val validTarget = fromId(targetId)?.id ?: return normalizePinnedIds(current)
            val normalized = normalizePinnedIds(current)
            return if (validTarget in normalized) {
                normalized.filterNot { it == validTarget }
            } else {
                (normalized + validTarget).takeLast(MAX_PINNED_COUNT)
            }
        }
    }
}

data class RecentBallTool(
    val id: String,
    val label: String,
    val commandText: String,
    val category: String = "Tool",
    val recordedAtMs: Long = System.currentTimeMillis()
) {
    fun toJsonString(): String =
        JSONObject()
            .put("id", id)
            .put("label", label.take(24))
            .put("cmd", commandText.take(180))
            .put("cat", category.take(24))
            .put("ts", recordedAtMs)
            .toString()

    companion object {
        fun fromJsonString(raw: String?): RecentBallTool? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val id = obj.optString("id").trim()
                val label = obj.optString("label").trim()
                val cmd = obj.optString("cmd").trim()
                if (id.isBlank() || label.isBlank() || cmd.isBlank()) {
                    null
                } else {
                    RecentBallTool(
                        id = id,
                        label = label.take(24),
                        commandText = cmd.take(180),
                        category = obj.optString("cat").ifBlank { "Tool" }.take(24),
                        recordedAtMs = obj.optLong("ts", 0L)
                    )
                }
            }.getOrNull()
        }
    }
}

enum class ResolvedBallActionKind {
    CALL_PERSON,
    RUN_COMMAND,
    LOOK_SCREEN,
    OPEN_CALL_JOURNAL,
    OPEN_TOOLS,
    TOGGLE_AVATAR_MASK,
    TRIGGER_HANDS_MODE
}

data class ResolvedBallAction(
    val id: String,
    val shortcutId: String,
    val label: String,
    val subtitle: String,
    val kind: ResolvedBallActionKind,
    val commandText: String = "",
    val target: String = "",
    val platform: CallPlatform = CallPlatform.PHONE
) {
    val chipLabel: String
        get() = if (subtitle.isNotBlank()) "$label · $subtitle" else label

    val radialLabel: String
        get() {
            val clean = label.trim()
            if (clean.length <= 10) return clean
            val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            return if (parts.size >= 2) {
                "${parts[0].take(9)}\n${parts[1].take(9)}"
            } else {
                clean.take(10) + "…"
            }
        }
}

object PinnedBallActionResolver {

    fun encodePinnedIds(ids: List<String>): String {
        val arr = JSONArray()
        BallPinnedShortcut.normalizePinnedIds(ids).forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodePinnedIds(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    add(arr.optString(i))
                }
            }
            BallPinnedShortcut.normalizePinnedIds(parsed)
        }.getOrNull()
    }

    fun pickQuickCallTarget(
        knownPeople: List<CallerPersonProfile>,
        callLogs: List<CallEventLog>
    ): CallerPersonProfile? {
        val validPeople = knownPeople.filter { p ->
            p.displayName.isNotBlank() &&
                !p.displayName.equals("Private Caller", ignoreCase = true) &&
                !p.displayName.startsWith("Preview (", ignoreCase = true)
        }
        val named = validPeople.filter { p ->
            p.displayName.any { it.isLetter() } &&
                !p.displayName.equals("Caller", ignoreCase = true) &&
                !p.displayName.equals("Unknown Caller", ignoreCase = true)
        }
        val chosen = (if (named.isNotEmpty()) named else validPeople)
            .maxWithOrNull(compareBy<CallerPersonProfile> { it.callCount }.thenBy { it.lastCalledAtMs })
        if (chosen != null) return chosen

        val logFallback = callLogs.firstOrNull { entry ->
            entry.callerLabel.isNotBlank() &&
                !entry.callerLabel.equals("Private Caller", ignoreCase = true) &&
                !entry.callerLabel.startsWith("Preview (", ignoreCase = true)
        } ?: return null

        return CallerPersonProfile(
            id = "log_${logFallback.id}",
            displayName = logFallback.callerLabel,
            phoneOrHandle = logFallback.phoneNumber,
            relationship = logFallback.relationship,
            preferredPlatform = logFallback.platform.ifBlank { CallPlatform.PHONE.displayName },
            notes = logFallback.notes,
            callCount = 1,
            lastCalledAtMs = logFallback.timestampMs
        )
    }

    fun resolvePinnedActions(
        pinnedIds: List<String>,
        recentTool: RecentBallTool?,
        knownPeople: List<CallerPersonProfile>,
        callLogs: List<CallEventLog>,
        isSharingScreen: Boolean,
        isTorchOn: Boolean = false,
        isAvatarMaskActive: Boolean = false
    ): List<ResolvedBallAction> {
        val normalizedIds = BallPinnedShortcut.normalizePinnedIds(pinnedIds)
        val result = mutableListOf<ResolvedBallAction>()
        val seenIds = mutableSetOf<String>()

        for (shortcutId in normalizedIds) {
            val shortcut = BallPinnedShortcut.fromId(shortcutId) ?: continue
            val resolved = when (shortcut) {
                BallPinnedShortcut.RECENT_TOOL -> {
                    if (recentTool != null) {
                        ResolvedBallAction(
                            id = "pinned_recent_${recentTool.id}",
                            shortcutId = shortcut.id,
                            label = recentTool.label.take(16),
                            subtitle = "Recent",
                            kind = ResolvedBallActionKind.RUN_COMMAND,
                            commandText = recentTool.commandText
                        )
                    } else {
                        ResolvedBallAction(
                            id = "pinned_recent_battery",
                            shortcutId = shortcut.id,
                            label = "Battery",
                            subtitle = "Recent",
                            kind = ResolvedBallActionKind.RUN_COMMAND,
                            commandText = "check battery"
                        )
                    }
                }
                BallPinnedShortcut.QUICK_CALL -> {
                    val person = pickQuickCallTarget(knownPeople, callLogs)
                    if (person != null) {
                        val firstToken = person.displayName.trim()
                            .split(Regex("\\s+"))
                            .firstOrNull()
                            .orEmpty()
                            .ifBlank { person.displayName.trim() }
                            .take(10)
                        val platform = CallPlatform.fromId(person.preferredPlatform)
                        val target = person.phoneOrHandle.ifBlank { person.displayName }
                        ResolvedBallAction(
                            id = "pinned_call_${person.id}",
                            shortcutId = shortcut.id,
                            label = "Call $firstToken",
                            subtitle = platform.displayName,
                            kind = ResolvedBallActionKind.CALL_PERSON,
                            target = target,
                            platform = platform
                        )
                    } else {
                        ResolvedBallAction(
                            id = "pinned_call_journal",
                            shortcutId = shortcut.id,
                            label = "Call Log",
                            subtitle = "Setup",
                            kind = ResolvedBallActionKind.OPEN_CALL_JOURNAL
                        )
                    }
                }
                BallPinnedShortcut.READ_SCREEN -> {
                    ResolvedBallAction(
                        id = "pinned_look_screen",
                        shortcutId = shortcut.id,
                        label = if (isSharingScreen) "Ask Screen" else "Read Screen",
                        subtitle = if (isSharingScreen) "Live" else "Capture",
                        kind = ResolvedBallActionKind.LOOK_SCREEN
                    )
                }
                BallPinnedShortcut.TORCH -> {
                    ResolvedBallAction(
                        id = "pinned_torch",
                        shortcutId = shortcut.id,
                        label = if (isTorchOn) "Light Off" else "Flashlight",
                        subtitle = "Offline",
                        kind = ResolvedBallActionKind.RUN_COMMAND,
                        commandText = if (isTorchOn) "turn off flashlight" else "turn on flashlight"
                    )
                }
                BallPinnedShortcut.TIMER_5M -> {
                    ResolvedBallAction(
                        id = "pinned_timer_5m",
                        shortcutId = shortcut.id,
                        label = "5m Timer",
                        subtitle = "Offline",
                        kind = ResolvedBallActionKind.RUN_COMMAND,
                        commandText = "start a 5 minute timer"
                    )
                }
                BallPinnedShortcut.CALL_JOURNAL -> {
                    ResolvedBallAction(
                        id = "pinned_call_journal",
                        shortcutId = shortcut.id,
                        label = "Call Log",
                        subtitle = "Journal",
                        kind = ResolvedBallActionKind.OPEN_CALL_JOURNAL
                    )
                }
                BallPinnedShortcut.AVATAR_MASK -> {
                    ResolvedBallAction(
                        id = "pinned_avatar_mask",
                        shortcutId = shortcut.id,
                        label = if (isAvatarMaskActive) "Mask Off" else "Avatar Mask",
                        subtitle = if (isAvatarMaskActive) "Active" else "Hide Face",
                        kind = ResolvedBallActionKind.TOGGLE_AVATAR_MASK
                    )
                }
                BallPinnedShortcut.HANDS_MODE -> {
                    ResolvedBallAction(
                        id = "pinned_hands_mode",
                        shortcutId = shortcut.id,
                        label = "Hands Mode",
                        subtitle = "Skydive",
                        kind = ResolvedBallActionKind.TRIGGER_HANDS_MODE,
                        commandText = "Hands: "
                    )
                }
            }
            if (seenIds.add(resolved.id)) {
                result.add(resolved)
            }
        }
        return result
    }
}
