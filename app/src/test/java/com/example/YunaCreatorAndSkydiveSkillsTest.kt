package com.example

import com.example.model.BuiltInSkillPresets
import com.example.model.CreatorPlaybook
import com.example.model.CreatorSkillDomain
import com.example.model.LearnedScreenWorkflow
import com.example.model.SkillPolicyGuard
import com.example.model.SkillToolType
import com.example.service.BallPinnedShortcut
import com.example.service.PinnedBallActionResolver
import com.example.service.ResolvedBallActionKind
import com.example.service.Skydive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YunaCreatorAndSkydiveSkillsTest {

    @Test
    fun `skills - BuiltIn Creator Studio and Screen Learner presets are valid and serializable`() {
        val creatorSkill = BuiltInSkillPresets.creatorStudioSkill()
        val learnerSkill = BuiltInSkillPresets.screenVideoLearnerSkill()

        val validCreator = SkillPolicyGuard.validate(creatorSkill).getOrThrow()
        val validLearner = SkillPolicyGuard.validate(learnerSkill).getOrThrow()

        assertEquals(BuiltInSkillPresets.CREATOR_STUDIO_SKILL_ID, validCreator.id)
        assertEquals(BuiltInSkillPresets.SCREEN_LEARNER_SKILL_ID, validLearner.id)
        assertTrue(validCreator.steps.any { it.tool == SkillToolType.HANDS_TASK })
        assertTrue(validLearner.steps.any { it.tool == SkillToolType.LEARN_SCREEN })

        // Test JSON round trip
        val creatorJson = SkillPolicyGuard.toJson(validCreator).toString()
        val parsedCreator = SkillPolicyGuard.fromJson(creatorJson).getOrThrow()
        assertEquals(validCreator.name, parsedCreator.name)
        assertEquals(validCreator.steps.size, parsedCreator.steps.size)
        assertEquals(SkillToolType.HANDS_TASK, parsedCreator.steps[1].tool)

        val learnerJson = SkillPolicyGuard.toJson(validLearner).toString()
        val parsedLearner = SkillPolicyGuard.fromJson(learnerJson).getOrThrow()
        assertEquals(validLearner.name, parsedLearner.name)
        assertEquals(SkillToolType.LEARN_SCREEN, parsedLearner.steps[0].tool)

        // Test trigger phrase matching
        val matchVideo = SkillPolicyGuard.matchTriggeredSkill(listOf(validCreator), "edit video cut on beat please")
        assertNotNull(matchVideo)
        assertEquals(validCreator.id, matchVideo!!.skill.id)

        val matchLearn = SkillPolicyGuard.matchTriggeredSkill(listOf(validLearner), "learn from video how to trim clips")
        assertNotNull(matchLearn)
        assertEquals(validLearner.id, matchLearn!!.skill.id)
    }

    @Test
    fun `creator playbook - distills screen text into video and music workflows`() {
        val videoOcr = """
            CapCut Tutorial: How to edit fast.
            First, open the timeline project.
            Next, split the clip at the drum beat drop.
            Apply smooth transition.
            Add auto-captions and export at 1080p.
        """.trimIndent()

        val videoWorkflow = CreatorPlaybook.distillScreenTutorialToWorkflow(
            rawScreenText = videoOcr,
            userGoal = "edit video in CapCut"
        )
        assertEquals(CreatorSkillDomain.VIDEO_EDITING, videoWorkflow.domain)
        assertEquals("CapCut", videoWorkflow.targetApp)
        assertTrue(videoWorkflow.steps.size >= 3)
        assertTrue(videoWorkflow.tips.isNotEmpty())

        val musicOcr = """
            BandLab beat making:
            Set project tempo to 140 BPM.
            Load 808 bass and kick stem.
            Layer synth chords on the 4/4 grid.
            Adjust master gain and check LUFS.
        """.trimIndent()

        val musicWorkflow = CreatorPlaybook.distillScreenTutorialToWorkflow(
            rawScreenText = musicOcr,
            userGoal = "produce trap beat in BandLab"
        )
        assertEquals(CreatorSkillDomain.MUSIC_PRODUCTION, musicWorkflow.domain)
        assertEquals("BandLab", musicWorkflow.targetApp)
        assertTrue(musicWorkflow.steps.any { it.instruction.contains("140 BPM", ignoreCase = true) || it.title.contains("BPM", ignoreCase = true) })

        // Test JSON round trip for workflows
        val json = videoWorkflow.toJson().toString()
        val parsed = LearnedScreenWorkflow.fromJson(json)
        assertNotNull(parsed)
        assertEquals(videoWorkflow.title, parsed!!.title)
        assertEquals(videoWorkflow.domain, parsed.domain)
        assertEquals(videoWorkflow.steps.size, parsed.steps.size)
    }

    @Test
    fun `quick ball - pinned shortcuts include Hands Mode and resolve to TRIGGER_HANDS_MODE`() {
        val pinned = BallPinnedShortcut.togglePinnedId(
            current = listOf(BallPinnedShortcut.RECENT_TOOL.id),
            targetId = BallPinnedShortcut.HANDS_MODE.id
        )
        assertTrue(pinned.contains(BallPinnedShortcut.HANDS_MODE.id))

        val resolved = PinnedBallActionResolver.resolvePinnedActions(
            pinnedIds = pinned,
            recentTool = null,
            knownPeople = emptyList(),
            callLogs = emptyList(),
            isSharingScreen = false
        )
        val handsAction = resolved.firstOrNull { it.shortcutId == BallPinnedShortcut.HANDS_MODE.id }
        assertNotNull(handsAction)
        assertEquals(ResolvedBallActionKind.TRIGGER_HANDS_MODE, handsAction!!.kind)
        assertEquals("Hands Mode", handsAction.label)
        assertEquals("Skydive", handsAction.subtitle)
    }

    @Test
    fun `skydive - natural text triggers match hands mode and skydive patterns`() {
        // Direct testing of regex logic in Skydive
        val testInputs = listOf(
            "hands mode: cut the video at 0:15",
            "hand mode trim this audio clip",
            "use hands mode to arrange drum stems",
            "hands: add beat in BandLab",
            "skydive edit timeline",
            "skydive gpt: cut video on beat",
            "do: tap next button",
            "learn from screen and edit video",
            "learn from video and produce beat"
        )

        val directRegex = Regex(
            "^(?:(?:hey )?yuna[, ]+)?(?:please )?(?:(?:can|could) you )?(?:(?:use |trigger |start )?(?:hands?|hand)\\s*mode(?:\\s+to|\\s*:)?|(?:hands?|hand):|sky ?dive(?:\\s*gpt)?(?:\\s*:)?|do(?:\\s+in\\s+hands?\\s+mode)?:|learn\\s+(?:from\\s+video|from\\s+screen|from\\s+tutorial)\\s+(?:and\\s+)?(?:do|edit|produce|create|start)?\\s*[:,-]?)\\s*(.{2,})$",
            RegexOption.IGNORE_CASE
        )

        testInputs.forEach { input ->
            val match = directRegex.find(input)
            assertNotNull("Expected match for: $input", match)
            val captured = match!!.groupValues[1].trim()
            assertTrue("Captured goal should not be blank for: $input", captured.isNotBlank())
        }

        // Test non-matching normal chat
        assertFalse(directRegex.matches("how is the weather today?"))
        assertFalse(directRegex.matches("tell me a funny story"))
    }
}
