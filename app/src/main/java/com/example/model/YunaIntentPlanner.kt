package com.example.model

enum class YunaIntentKind {
    CHAT,
    TOOL,
    MEMORY,
    CONNECTOR
}

data class YunaPlannedIntent(
    val kind: YunaIntentKind,
    val confidence: Float,
    val reason: String,
    val toolIntent: ParsedToolIntent? = null
)

object YunaIntentPlanner {
    fun plan(rawMessage: String, memory: YunaMemory = YunaMemory(), enabledConnectorCount: Int = 0): YunaPlannedIntent {
        val text = rawMessage.trim()
        if (text.isBlank()) {
            return YunaPlannedIntent(YunaIntentKind.CHAT, 1f, "Empty or missing request")
        }

        YunaToolCommandParser.parse(text)?.let { toolIntent ->
            return YunaPlannedIntent(
                YunaIntentKind.TOOL,
                0.95f,
                "Natural-language command matched a local or system tool",
                toolIntent
            )
        }

        val lower = text.lowercase()
        val memoryCue = listOf(
            "remember", "my name is", "i prefer", "i like", "i dislike",
            "my goal", "my project", "call me"
        ).any { lower.contains(it) }
        if (memoryCue) {
            return YunaPlannedIntent(YunaIntentKind.MEMORY, 0.9f, "User provided lasting personal context")
        }

        val connectorCue = enabledConnectorCount > 0 && listOf(
            "search docs", "look in", "check github", "company", "connector",
            "latest issue", "internal", "from my"
        ).any { lower.contains(it) }
        if (connectorCue) {
            return YunaPlannedIntent(YunaIntentKind.CONNECTOR, 0.75f, "Request may require an enabled external connector")
        }

        val memoryAware = memory.userName.isNotBlank() || memory.preferences.isNotBlank()
        val confidence = if (memoryAware) 0.62f else 0.58f
        return YunaPlannedIntent(
            YunaIntentKind.CHAT,
            confidence,
            if (memoryAware) "General chat, with saved memory context available" else "General conversational response"
        )
    }
}

object YunaToolSelection {
    fun select(rawMessage: String, availableTools: Collection<ParsedToolIntent>): ParsedToolIntent? {
        val planned = YunaIntentPlanner.plan(rawMessage)
        if (planned.kind != YunaIntentKind.TOOL) return null
        val selected = planned.toolIntent ?: return null
        return selected.takeIf { candidate ->
            availableTools.any { it::class == candidate::class }
        }

        data class YunaTaskPlanStep(
            val title: String,
            val requiresConfirmation: Boolean = false
        )

        object YunaTaskPlanner {
            fun plan(rawMessage: String): List<YunaTaskPlanStep> {
                val intent = YunaIntentPlanner.plan(rawMessage)
                return when (intent.kind) {
                    YunaIntentKind.TOOL -> listOf(
                        YunaTaskPlanStep("Resolve the requested local action"),
                        YunaTaskPlanStep("Confirm and execute the action", requiresConfirmation = true),
                        YunaTaskPlanStep("Report success or a useful recovery step")
                    )
                    YunaIntentKind.CONNECTOR -> listOf(
                        YunaTaskPlanStep("Identify the matching connected tool"),
                        YunaTaskPlanStep("Confirm the external action", requiresConfirmation = true),
                        YunaTaskPlanStep("Execute once and summarize the result")
                    )
                    YunaIntentKind.MEMORY -> listOf(
                        YunaTaskPlanStep("Validate the memory is safe to store"),
                        YunaTaskPlanStep("Save or update the memory", requiresConfirmation = false),
                        YunaTaskPlanStep("Confirm what Yuna remembered")
                    )
                    YunaIntentKind.CHAT -> listOf(
                        YunaTaskPlanStep("Use saved context when relevant"),
                        YunaTaskPlanStep("Answer directly or ask one follow-up")
                    )
                }
            }
        }
    }
}

object YunaMemoryAwareResponse {
    fun buildContext(memory: YunaMemory): String {
        val name = memory.userName.trim().take(32)
        val preferences = memory.preferences
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString(" | ")
            .take(240)
        if (name.isBlank() && preferences.isBlank()) return ""
        return buildString {
            append("[Memory-aware context: ")
            if (name.isNotBlank()) append("preferred name=$name; ")
            if (preferences.isNotBlank()) append("preferences=$preferences")
            append("]")
        }
    }
}
