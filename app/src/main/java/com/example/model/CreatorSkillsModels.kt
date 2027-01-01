package com.example.model

import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Models and playbooks for Creator Skills (Music Production, Video Editing,
 * and Screen/Video Tutorial Learning in Hands mode).
 * Inspired by open-source GitHub agent skills:
 * - `iamaanahmad/agents-video-editing-skills` (timeline cuts, beat-sync, LUFS normalization)
 * - `guigulaoshi/music-video-director-skill` & `tjsdyy/MusVideoSkills` (BPM/tempo matching, stem alignment)
 * - `mllmteam/AppAgent` & `nawalmnit/SkyPilot` (demonstration-based screen learning & Skydive execution)
 */

enum class CreatorSkillDomain(val id: String, val displayName: String) {
    VIDEO_EDITING("video_editing", "Video Editing (Timeline, Cuts, Beat Sync)"),
    MUSIC_PRODUCTION("music_production", "Music Production (BPM, Stems, Mix)"),
    SCREEN_TUTORIAL_LEARNING("screen_learning", "Screen & Video Tutorial Learning (Skydive)")
}

data class LearnedStep(
    val stepIndex: Int,
    val title: String,
    val instruction: String,
    val targetApp: String = "",
    val suggestedToolAction: String = "tap"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("stepIndex", stepIndex)
        put("title", title)
        put("instruction", instruction)
        put("targetApp", targetApp)
        put("suggestedToolAction", suggestedToolAction)
    }

    companion object {
        fun fromJson(obj: JSONObject): LearnedStep = LearnedStep(
            stepIndex = obj.optInt("stepIndex", 1),
            title = obj.optString("title", "Step"),
            instruction = obj.optString("instruction", ""),
            targetApp = obj.optString("targetApp", ""),
            suggestedToolAction = obj.optString("suggestedToolAction", "tap")
        )
    }
}

data class LearnedScreenWorkflow(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val domain: CreatorSkillDomain,
    val sourceContext: String,
    val targetApp: String,
    val steps: List<LearnedStep>,
    val tips: List<String> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("domain", domain.id)
        put("sourceContext", sourceContext)
        put("targetApp", targetApp)
        put("createdAtMs", createdAtMs)
        put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })
        put("tips", JSONArray(tips))
    }

    companion object {
        fun fromJson(jsonStr: String): LearnedScreenWorkflow? = runCatching {
            val obj = JSONObject(jsonStr)
            val domStr = obj.optString("domain")
            val domain = CreatorSkillDomain.entries.firstOrNull { it.id == domStr } ?: CreatorSkillDomain.SCREEN_TUTORIAL_LEARNING
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val stepsList = mutableListOf<LearnedStep>()
            for (i in 0 until stepsArr.length()) {
                stepsArr.optJSONObject(i)?.let { stepsList += LearnedStep.fromJson(it) }
            }
            val tipsArr = obj.optJSONArray("tips") ?: JSONArray()
            val tipsList = mutableListOf<String>()
            for (i in 0 until tipsArr.length()) {
                val tip = tipsArr.optString(i)
                if (tip.isNotBlank()) tipsList += tip
            }
            LearnedScreenWorkflow(
                id = obj.optString("id", UUID.randomUUID().toString()),
                title = obj.optString("title", "Learned Workflow"),
                domain = domain,
                sourceContext = obj.optString("sourceContext", ""),
                targetApp = obj.optString("targetApp", ""),
                steps = stepsList,
                tips = tipsList,
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        }.getOrNull()
    }
}

/**
 * Production rules and screen-learning heuristics for music, video, and Skydive tutorials.
 */
object CreatorPlaybook {

    val VIDEO_EDITING_GUIDELINES = listOf(
        "Hook within first 3s: Trim dead air before the first word or action starts.",
        "Cut on the beat: Sync clip transitions to audio drum kicks or snare transients.",
        "Audio loudness standard: Target -14 LUFS with dialogue peaking around -6 dB to -3 dB.",
        "Auto-captions: High contrast font, 3-5 words per card, positioned above bottom UI elements.",
        "Pacing & B-roll: Insert cutaways or zoom punch-ins every 4-6 seconds to maintain viewer engagement."
    )

    val MUSIC_PRODUCTION_GUIDELINES = listOf(
        "BPM & Key Locking: Establish root key and tempo grid before laying down stems.",
        "Stem Architecture: Group into Drums/Percussion, Bass (sub/mid), Lead/Melody, and Vocals/FX.",
        "Dynamic Headroom: Keep individual stem faders below -4 dB to prevent master bus clipping.",
        "Drop & Chorus Arrangement: Build tension with risers/snare rolls and hit full energy on the downbeat.",
        "Stereo Imaging: Keep bass and kick centered in mono; pan percussion and harmonies wide."
    )

    /**
     * Synthesizes step-by-step action instructions from tutorial text or OCR captured from screen.
     */
    fun distillScreenTutorialToWorkflow(
        rawScreenText: String,
        userGoal: String
    ): LearnedScreenWorkflow {
        val clean = rawScreenText.replace(Regex("\\s+"), " ").trim()
        val lower = clean.lowercase(Locale.US)
        val goalLower = userGoal.lowercase(Locale.US)

        val domain = when {
            goalLower.contains("video") || lower.contains("timeline") || lower.contains("capcut") ||
                lower.contains("premiere") || lower.contains("trim") || lower.contains("clip") ->
                CreatorSkillDomain.VIDEO_EDITING

            goalLower.contains("music") || lower.contains("bpm") || lower.contains("beat") ||
                lower.contains("bandlab") || lower.contains("daw") || lower.contains("audio") ->
                CreatorSkillDomain.MUSIC_PRODUCTION

            else -> CreatorSkillDomain.SCREEN_TUTORIAL_LEARNING
        }

        val targetApp = when {
            lower.contains("capcut") || goalLower.contains("capcut") -> "CapCut"
            lower.contains("bandlab") || goalLower.contains("bandlab") -> "BandLab"
            lower.contains("fl studio") || goalLower.contains("fl studio") -> "FL Studio Mobile"
            lower.contains("premiere") || goalLower.contains("premiere") -> "Premiere Rush"
            lower.contains("kinemaster") || goalLower.contains("kinemaster") -> "KineMaster"
            lower.contains("youtube") -> "YouTube Tutorial"
            else -> "Creator App"
        }

        // Split sentences or bullet points to generate actionable steps
        val candidateLines = clean.split(Regex("[.!?\n•]+"))
            .map { it.trim() }
            .filter { it.length in 8..140 }

        val steps = mutableListOf<LearnedStep>()
        if (candidateLines.isNotEmpty()) {
            candidateLines.take(6).forEachIndexed { idx, line ->
                val actionType = when {
                    line.contains("tap", true) || line.contains("click", true) || line.contains("press", true) -> "tap"
                    line.contains("type", true) || line.contains("enter", true) || line.contains("write", true) -> "type"
                    line.contains("scroll", true) || line.contains("swipe", true) -> "scroll"
                    else -> "tap"
                }
                steps += LearnedStep(
                    stepIndex = idx + 1,
                    title = "Step ${idx + 1}: ${line.take(30)}",
                    instruction = line,
                    targetApp = targetApp,
                    suggestedToolAction = actionType
                )
            }
        } else {
            // Default playbooks based on domain
            when (domain) {
                CreatorSkillDomain.VIDEO_EDITING -> {
                    steps += LearnedStep(1, "Open timeline", "Open the target video project in $targetApp", targetApp, "tap")
                    steps += LearnedStep(2, "Find cut points", "Identify dead-air or phrase ends and split clips", targetApp, "tap")
                    steps += LearnedStep(3, "Sync transitions", "Align cuts with the underlying audio rhythm", targetApp, "tap")
                    steps += LearnedStep(4, "Add captions & export", "Generate auto-captions and export at 1080p", targetApp, "tap")
                }
                CreatorSkillDomain.MUSIC_PRODUCTION -> {
                    steps += LearnedStep(1, "Set tempo & project", "Establish BPM and meter inside $targetApp", targetApp, "type")
                    steps += LearnedStep(2, "Load drum stems", "Arrange kick, snare, and hi-hats on 4/4 grid", targetApp, "tap")
                    steps += LearnedStep(3, "Layer bass & melody", "Add bassline and synths, leaving headroom", targetApp, "tap")
                    steps += LearnedStep(4, "Mix & master check", "Check LUFS balance and export preview", targetApp, "tap")
                }
                CreatorSkillDomain.SCREEN_TUTORIAL_LEARNING -> {
                    steps += LearnedStep(1, "Inspect tutorial", "Analyze demonstrated sequence from the screen", targetApp, "tap")
                    steps += LearnedStep(2, "Extract parameters", "Note down key settings, shortcuts, and sliders", targetApp, "tap")
                    steps += LearnedStep(3, "Execute in Hands mode", "Switch to the target app and repeat the steps", targetApp, "tap")
                }
            }
        }

        val tips = when (domain) {
            CreatorSkillDomain.VIDEO_EDITING -> VIDEO_EDITING_GUIDELINES.take(3)
            CreatorSkillDomain.MUSIC_PRODUCTION -> MUSIC_PRODUCTION_GUIDELINES.take(3)
            CreatorSkillDomain.SCREEN_TUTORIAL_LEARNING -> listOf(
                "Use Quick Ball to trigger Hands mode without leaving your app.",
                "Say 'Hands: stop' or tap STOP anytime to pause.",
                "Yuna never touches passwords or payment screens."
            )
        }

        return LearnedScreenWorkflow(
            title = if (userGoal.isNotBlank()) "Workflow: ${userGoal.take(40)}" else "${domain.displayName} Playbook",
            domain = domain,
            sourceContext = rawScreenText.take(240),
            targetApp = targetApp,
            steps = steps,
            tips = tips
        )
    }
}
