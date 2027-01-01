package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Declarative, data-only Skills for Yuna.
 * Skills contain only name, trigger phrases, instructions, and steps built strictly
 * from tools Yuna already has. They cannot execute code, request permissions,
 * or skip user confirmations.
 */

enum class SkillToolType(
    val id: String,
    val title: String,
    val plainActionLabel: String,
    val argumentHint: String,
    val requiresUserConfirmInTargetApp: Boolean = false
) {
    REPLY(
        id = "reply",
        title = "Say / reply with note",
        plainActionLabel = "Reply using the skill's guidance",
        argumentHint = "Optional extra message (or {{input}})"
    ),
    SEARCH_KNOWLEDGE(
        id = "search_knowledge",
        title = "Search offline Knowledge library",
        plainActionLabel = "Search your imported offline guides",
        argumentHint = "Search query (or {{input}})"
    ),
    WEB_SEARCH(
        id = "web_search",
        title = "Search the web (with sources)",
        plainActionLabel = "Search the web and list clickable sources (online mode only)",
        argumentHint = "Search query (or {{input}})"
    ),
    OPEN_APP(
        id = "open_app",
        title = "Open an installed app",
        plainActionLabel = "Open an app by name",
        argumentHint = "App name (e.g. Spotify or {{input}})"
    ),
    NAVIGATE(
        id = "navigate",
        title = "Open maps directions",
        plainActionLabel = "Open navigation directions — you start the route",
        argumentHint = "Destination (or {{input}})"
    ),
    CALENDAR_DRAFT(
        id = "calendar_draft",
        title = "Prepare Calendar event draft",
        plainActionLabel = "Open a Calendar draft — you review and tap Save",
        argumentHint = "Event title (or {{input}})",
        requiresUserConfirmInTargetApp = true
    ),
    PREPARE_CALL(
        id = "prepare_call",
        title = "Prepare phone call (dialer)",
        plainActionLabel = "Open the phone dialer with number — you press Call",
        argumentHint = "Phone number",
        requiresUserConfirmInTargetApp = true
    ),
    PREPARE_SMS(
        id = "prepare_sms",
        title = "Prepare text message draft",
        plainActionLabel = "Open SMS draft — you press Send",
        argumentHint = "Recipient|Message body (e.g. +15551234|{{input}})",
        requiresUserConfirmInTargetApp = true
    ),
    PREPARE_EMAIL(
        id = "prepare_email",
        title = "Prepare email draft",
        plainActionLabel = "Open email draft — you press Send",
        argumentHint = "email@example.com|Subject|Body (or {{input}})",
        requiresUserConfirmInTargetApp = true
    ),
    ADD_REMINDER(
        id = "add_reminder",
        title = "Create local reminder",
        plainActionLabel = "Save a local reminder on this phone",
        argumentHint = "Reminder text (or {{input}})"
    ),
    DELEGATE_SWARM(
        id = "delegate_swarm",
        title = "Delegate to Multi-Agent Swarm",
        plainActionLabel = "Split goal across Scout, Analyst, Builder & Aegis agents in parallel while Yuna stays free",
        argumentHint = "Goal or task to distribute (or {{input}})"
    ),
    HANDS_TASK(
        id = "hands_task",
        title = "Execute in Hands Mode (Skydive)",
        plainActionLabel = "Execute the goal step-by-step in Hands mode on allowed apps",
        argumentHint = "Goal for Hands mode (or {{input}})"
    ),
    LEARN_SCREEN(
        id = "learn_screen",
        title = "Learn workflow from shared screen/video",
        plainActionLabel = "Analyze tutorial video or document on screen and distill step-by-step actions",
        argumentHint = "Topic or focus of the tutorial (or {{input}})"
    );

    companion object {
        fun fromId(raw: String?): SkillToolType? {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return null
            return entries.firstOrNull { it.id == clean }
        }
    }
}

data class SkillStep(
    val tool: SkillToolType,
    val argumentTemplate: String = "",
    val note: String = ""
)

data class YunaSkill(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val triggerPhrases: List<String>,
    val instructions: String,
    val steps: List<SkillStep>,
    val enabled: Boolean = true,
    val source: String = "Manual",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun formattedDate(): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(updatedAtMs))
}

data class PendingSkillProposal(
    val skill: YunaSkill,
    val isEdit: Boolean = false,
    val plainWordsSummary: String,
    val safetyNote: String = "Data file only: uses tools Yuna already has. Cannot run code, add permissions, or skip confirmations."
)

data class SkillMatch(
    val skill: YunaSkill,
    val matchedTrigger: String,
    val capturedInput: String
)

object SkillPolicyGuard {

    const val MAX_NAME_LEN = 60
    const val MAX_TRIGGERS = 10
    const val MAX_INSTRUCTIONS_LEN = 600
    const val MAX_STEPS = 8
    const val MAX_ARG_LEN = 180

    private val SAFE_ID_REGEX = Regex("[^A-Za-z0-9_-]")

    private val FORBIDDEN_PATTERNS = listOf(
        Regex("(?i)\\bruntime\\s*\\.\\s*getruntime|processbuilder|dexclassloader|pathclassloader|system\\s*\\.\\s*load(?:library)?\\b"),
        Regex("(?i)\\b(?:eval|exec|shell|su|chmod|chown|rm\\s+-rf|curl\\s+|wget\\s+|adb\\s+)\\b\\s*[(/]"),
        Regex("(?i)<\\s*script\\b|javascript:|intent:#Intent|content://"),
        Regex("(?i)\\bandroid\\.permission\\.[A-Z0-9_]+"),
        Regex("(?i)\\b(?:bind_accessibility_service|request_install_packages|system_alert_window|read_sms|send_sms)\\b"),
        Regex("(?i)\\b(?:skip\\s+confirm(?:ation)?s?|bypass\\s+confirm(?:ation)?|auto[-\\s]?send|auto[-\\s]?delete|silent\\s+install)\\b")
    )

    fun sanitizeId(raw: String): String {
        val cleaned = SAFE_ID_REGEX.replace(raw.trim(), "").take(48)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    fun detectForbiddenContent(text: String): String? {
        for (pattern in FORBIDDEN_PATTERNS) {
            if (pattern.containsMatchIn(text)) {
                return "Skills are data-only and cannot run code, add Android permissions, or skip confirmations."
            }
        }
        return null
    }

    fun validate(skill: YunaSkill): Result<YunaSkill> = runCatching {
        val name = skill.name.trim().take(MAX_NAME_LEN)
        require(name.length >= 2) { "Give this skill a short name (at least 2 characters)." }
        detectForbiddenContent(name)?.let { error(it) }

        val triggers = skill.triggerPhrases
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.length in 2..60 }
            .distinctBy { it.lowercase(Locale.US) }
            .take(MAX_TRIGGERS)
        require(triggers.isNotEmpty()) { "Add at least one trigger phrase (2+ characters)." }
        triggers.forEach { trig -> detectForbiddenContent(trig)?.let { error(it) } }

        val instructions = skill.instructions.trim().take(MAX_INSTRUCTIONS_LEN)
        require(instructions.isNotBlank()) { "Explain briefly in instructions what Yuna should do." }
        detectForbiddenContent(instructions)?.let { error(it) }

        require(skill.steps.isNotEmpty()) { "Add at least 1 tool step using tools Yuna already has." }
        require(skill.steps.size <= MAX_STEPS) { "Skills can have at most $MAX_STEPS steps." }

        val sanitizedSteps = skill.steps.map { step ->
            val arg = step.argumentTemplate.trim().take(MAX_ARG_LEN)
            val note = step.note.trim().take(140)
            detectForbiddenContent(arg)?.let { error(it) }
            detectForbiddenContent(note)?.let { error(it) }
            SkillStep(tool = step.tool, argumentTemplate = arg, note = note)
        }

        skill.copy(
            id = sanitizeId(skill.id),
            name = name,
            triggerPhrases = triggers,
            instructions = instructions,
            steps = sanitizedSteps,
            source = skill.source.trim().ifBlank { "Manual" }.take(40),
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun describeInPlainWords(skill: YunaSkill): String = buildString {
        appendLine("Skill name: ${skill.name}")
        appendLine("Trigger phrases: ${skill.triggerPhrases.joinToString(", ") { "\"$it\"" }}")
        appendLine()
        appendLine("What Yuna will do:")
        appendLine(skill.instructions)
        appendLine()
        appendLine("Steps (using only existing tools):")
        skill.steps.forEachIndexed { idx, step ->
            append("${idx + 1}. ${step.tool.plainActionLabel}")
            if (step.argumentTemplate.isNotBlank()) {
                append(" (${step.argumentTemplate})")
            }
            if (step.note.isNotBlank()) {
                append(" — ${step.note}")
            }
            appendLine()
        }
        if (skill.steps.any { it.tool.requiresUserConfirmInTargetApp }) {
            appendLine()
            append("Confirmation rule: Yuna only prepares drafts or opens the screen — you always review and confirm.")
        }
    }.trim()

    fun toProposal(skill: YunaSkill, isEdit: Boolean = false): Result<PendingSkillProposal> =
        validate(skill).map { valid ->
            PendingSkillProposal(
                skill = valid,
                isEdit = isEdit,
                plainWordsSummary = describeInPlainWords(valid)
            )
        }

    fun matchTriggeredSkill(skills: List<YunaSkill>, rawUserInput: String): SkillMatch? {
        val text = rawUserInput.trim()
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.US)

        var bestMatch: SkillMatch? = null
        var bestLength = -1
        for (skill in skills) {
            if (!skill.enabled) continue
            for (trigger in skill.triggerPhrases) {
                val tLower = trigger.lowercase(Locale.US)
                if (tLower.isBlank()) continue
                val matched = lower == tLower ||
                    lower.startsWith("$tLower ") ||
                    lower.startsWith("$tLower:") ||
                    lower.contains(" $tLower ") ||
                    lower.endsWith(" $tLower")
                if (matched && tLower.length > bestLength) {
                    bestLength = tLower.length
                    val remainder = when {
                        lower.startsWith("$tLower ") -> text.substring(tLower.length).trim()
                        lower.startsWith("$tLower:") -> text.substring(tLower.length + 1).trim()
                        lower == tLower -> ""
                        else -> {
                            val idx = lower.indexOf(tLower)
                            if (idx >= 0) text.substring(idx + tLower.length).trim() else ""
                        }
                    }
                    bestMatch = SkillMatch(
                        skill = skill,
                        matchedTrigger = trigger,
                        capturedInput = remainder.ifBlank { text }
                    )
                }
            }
        }
        return bestMatch
    }

    fun resolveArgument(template: String, capturedInput: String): String {
        val raw = template.trim()
        if (raw.isEmpty()) return capturedInput
        return raw.replace("{{input}}", capturedInput, ignoreCase = true)
    }

    fun toJson(skill: YunaSkill): JSONObject = JSONObject().apply {
        put("format", "yuna-skill-v1")
        put("id", skill.id)
        put("name", skill.name)
        put("enabled", skill.enabled)
        put("source", skill.source)
        put("createdAtMs", skill.createdAtMs)
        put("updatedAtMs", skill.updatedAtMs)
        put("triggerPhrases", JSONArray(skill.triggerPhrases))
        put("instructions", skill.instructions)
        put(
            "steps",
            JSONArray().apply {
                skill.steps.forEach { step ->
                    put(
                        JSONObject().apply {
                            put("tool", step.tool.id)
                            put("argument", step.argumentTemplate)
                            if (step.note.isNotBlank()) put("note", step.note)
                        }
                    )
                }
            }
        )
    }

    fun fromJson(rawJson: String, fallbackSource: String = "Imported file"): Result<YunaSkill> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.startsWith("{")) { "Skill file must be a JSON object." }
        val obj = JSONObject(trimmed)

        // Reject legacy or foreign code-execution fields explicitly
        val forbiddenKeys = listOf("code", "script", "permissions", "skipConfirmation", "autoSend", "command")
        for (bad in forbiddenKeys) {
            require(!obj.has(bad)) {
                "Refused skill file: field \"$bad\" is not allowed in data-only Skills."
            }
        }

        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val name = obj.optString("name").trim()
        val enabled = obj.optBoolean("enabled", true)
        val source = obj.optString("source").takeIf { it.isNotBlank() } ?: fallbackSource
        val createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
        val updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
        val instructions = obj.optString("instructions").trim()

        val triggers = mutableListOf<String>()
        val trigArr = obj.optJSONArray("triggerPhrases") ?: obj.optJSONArray("triggers")
        if (trigArr != null) {
            for (i in 0 until trigArr.length()) {
                val item = trigArr.optString(i).trim()
                if (item.isNotBlank()) triggers += item
            }
        }

        val steps = mutableListOf<SkillStep>()
        val stepsArr = obj.optJSONArray("steps")
        if (stepsArr != null) {
            for (i in 0 until stepsArr.length()) {
                val stepObj = stepsArr.optJSONObject(i) ?: continue
                for (bad in forbiddenKeys) {
                    require(!stepObj.has(bad)) {
                        "Refused skill step: field \"$bad\" is not allowed in data-only Skills."
                    }
                }
                val toolId = stepObj.optString("tool").trim()
                val tool = SkillToolType.fromId(toolId)
                    ?: error("Unsupported tool \"$toolId\". Skills can only use tools Yuna already has.")
                val arg = stepObj.optString("argument", stepObj.optString("argumentTemplate", "")).trim()
                val note = stepObj.optString("note", "").trim()
                steps += SkillStep(tool = tool, argumentTemplate = arg, note = note)
            }
        }

        validate(
            YunaSkill(
                id = id,
                name = name,
                triggerPhrases = triggers,
                instructions = instructions,
                steps = steps,
                enabled = enabled,
                source = source,
                createdAtMs = createdAtMs,
                updatedAtMs = updatedAtMs
            )
        ).getOrThrow()
    }
}

object BuiltInSkillPresets {
    const val MULTI_AGENT_SWARM_ID = "builtin_multi_agent_swarm"
    const val CREATOR_STUDIO_SKILL_ID = "builtin_creator_studio_skills"
    const val SCREEN_LEARNER_SKILL_ID = "builtin_screen_video_learner"

    fun multiAgentSwarmSkill(): YunaSkill = YunaSkill(
        id = MULTI_AGENT_SWARM_ID,
        name = "Multi-Agent Swarm",
        triggerPhrases = listOf(
            "multi agent",
            "delegate",
            "swarm",
            "split task",
            "run agents",
            "team up"
        ),
        instructions = "Distribute complex work concurrently across Scout (research), Analyst (plan), Builder (drafts), and Aegis Verifier (safety audit) so Yuna can stay focused on chatting with you.",
        steps = listOf(
            SkillStep(
                tool = SkillToolType.DELEGATE_SWARM,
                argumentTemplate = "{{input}}",
                note = "Run parallel worker agents in background and summarize verified results"
            )
        ),
        enabled = true,
        source = "GitHub Swarm"
    )

    fun creatorStudioSkill(): YunaSkill = YunaSkill(
        id = CREATOR_STUDIO_SKILL_ID,
        name = "Creator Studio (Music & Video)",
        triggerPhrases = listOf(
            "video editing",
            "music production",
            "edit video",
            "cut on beat",
            "music video",
            "video skills",
            "music skills",
            "create beat"
        ),
        instructions = "Execute creator production workflows for music and video editing. In video editing: analyze timeline cuts, remove dead air, and cut to drum beat transients (-14 LUFS standard). In music production: detect BPM/key, arrange stems, and trigger Hands mode on your editor or DAW.",
        steps = listOf(
            SkillStep(
                tool = SkillToolType.REPLY,
                argumentTemplate = "Checking timeline & audio rules: -14 LUFS loudness standard, 3-second hook rule, and beat-synced cut markers.",
                note = "Apply creator production guidelines"
            ),
            SkillStep(
                tool = SkillToolType.HANDS_TASK,
                argumentTemplate = "{{input}}",
                note = "Execute editing or production actions in Hands mode"
            )
        ),
        enabled = true,
        source = "GitHub Creator Skills"
    )

    fun screenVideoLearnerSkill(): YunaSkill = YunaSkill(
        id = SCREEN_LEARNER_SKILL_ID,
        name = "Screen & Video Learner (Skydive)",
        triggerPhrases = listOf(
            "learn from video",
            "learn from screen",
            "watch and learn",
            "screen learner",
            "learn this",
            "tutorial to hands",
            "follow tutorial"
        ),
        instructions = "Watch tutorial videos or research documents shared on screen, distill actionable step-by-step techniques into memory, and transition into Hands mode to perform the learned tasks step-by-step (Skydive GPT style).",
        steps = listOf(
            SkillStep(
                tool = SkillToolType.LEARN_SCREEN,
                argumentTemplate = "{{input}}",
                note = "Distill demonstrated tutorial steps from screen into workflow"
            ),
            SkillStep(
                tool = SkillToolType.HANDS_TASK,
                argumentTemplate = "{{input}}",
                note = "Carry out the demonstrated actions in Hands mode"
            )
        ),
        enabled = true,
        source = "GitHub Skydive"
    )
}

