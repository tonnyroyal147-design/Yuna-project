package com.example.model

enum class YunaAnimationCategory(val label: String) {
    REACTION("Reactions"),
    ACTION("Actions"),
    DANCE("Dances")
}

/**
 * Full 26-set 2D animation catalog backed by compact 320x480 transparent WebP sequences in
 * `assets/yuna_anims/<id>/frame_<i>.webp`. Every grounded frame pins Yuna's sneaker soles
 * to [GROUNDED_FOOT_Y_FRACTION] so switching poses or playing loops produces zero vertical jitter.
 */
enum class YunaAnimationSet(
    val id: String,
    val label: String,
    val category: YunaAnimationCategory,
    val frameCount: Int,
    val fps: Float,
    val looping: Boolean,
    val supportsBlink: Boolean,
    val fallbackExpression: YunaExpression,
    val fallbackPose: YunaCompanionPose
) {
    // 14 Reactions
    HAPPY("happy", "Happy", YunaAnimationCategory.REACTION, 8, 9f, true, false, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    LAUGH("laugh", "Laugh", YunaAnimationCategory.REACTION, 8, 10f, true, false, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    SURPRISED("surprised", "Surprised", YunaAnimationCategory.REACTION, 6, 10f, false, true, YunaExpression.SURPRISED, YunaCompanionPose.IDLE),
    SHY("shy", "Shy", YunaAnimationCategory.REACTION, 6, 7f, true, true, YunaExpression.HAPPY, YunaCompanionPose.IDLE),
    SAD("sad", "Sad", YunaAnimationCategory.REACTION, 6, 6f, true, true, YunaExpression.IDLE, YunaCompanionPose.IDLE),
    ANNOYED("annoyed", "Annoyed", YunaAnimationCategory.REACTION, 6, 8f, true, true, YunaExpression.TALKING, YunaCompanionPose.IDLE),
    CONFUSED("confused", "Confused", YunaAnimationCategory.REACTION, 6, 7f, true, true, YunaExpression.THINKING, YunaCompanionPose.IDLE),
    THINKING("thinking", "Thinking", YunaAnimationCategory.REACTION, 6, 6f, true, true, YunaExpression.THINKING, YunaCompanionPose.IDLE),
    CRYING("crying", "Crying", YunaAnimationCategory.REACTION, 8, 9f, true, false, YunaExpression.IDLE, YunaCompanionPose.IDLE),
    SLEEPY("sleepy", "Sleepy", YunaAnimationCategory.REACTION, 6, 5f, true, false, YunaExpression.SLEEPY, YunaCompanionPose.SLEEPING),
    YAWN("yawn", "Yawn", YunaAnimationCategory.REACTION, 8, 7f, false, false, YunaExpression.SLEEPY, YunaCompanionPose.IDLE),
    CLAP("clap", "Clap", YunaAnimationCategory.REACTION, 8, 11f, true, true, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    NOD("nod", "Nod", YunaAnimationCategory.REACTION, 6, 9f, false, true, YunaExpression.TALKING, YunaCompanionPose.IDLE),
    SHAKE_HEAD("shake_head", "Shake head", YunaAnimationCategory.REACTION, 8, 10f, false, true, YunaExpression.IDLE, YunaCompanionPose.IDLE),

    // 7 Actions
    WALK("walk", "Walk", YunaAnimationCategory.ACTION, 8, 10f, true, true, YunaExpression.IDLE, YunaCompanionPose.WALKING),
    RUN("run", "Run", YunaAnimationCategory.ACTION, 8, 13f, true, true, YunaExpression.HAPPY, YunaCompanionPose.WALKING),
    JUMP("jump", "Jump", YunaAnimationCategory.ACTION, 8, 11f, false, false, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    SIT("sit", "Sit", YunaAnimationCategory.ACTION, 6, 5f, true, true, YunaExpression.IDLE, YunaCompanionPose.SITTING),
    STAND("stand", "Stand", YunaAnimationCategory.ACTION, 6, 5f, true, true, YunaExpression.IDLE, YunaCompanionPose.IDLE),
    CLIMB("climb", "Climb", YunaAnimationCategory.ACTION, 8, 9f, true, false, YunaExpression.IDLE, YunaCompanionPose.WALKING),
    WAVE("wave", "Wave", YunaAnimationCategory.ACTION, 8, 9f, true, true, YunaExpression.HAPPY, YunaCompanionPose.WAVING),

    // 5 Dances
    SIDE_STEP("side_step", "Side step", YunaAnimationCategory.DANCE, 8, 9.5f, true, true, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    SPIN("spin", "Spin", YunaAnimationCategory.DANCE, 8, 10f, true, false, YunaExpression.HAPPY, YunaCompanionPose.CHEERING),
    HIP_SWAY("hip_sway", "Hip sway", YunaAnimationCategory.DANCE, 8, 8.5f, true, true, YunaExpression.HAPPY, YunaCompanionPose.WAVING),
    ARM_WAVE("arm_wave", "Arm wave", YunaAnimationCategory.DANCE, 8, 10f, true, true, YunaExpression.HAPPY, YunaCompanionPose.WAVING),
    HOP("hop", "Hop", YunaAnimationCategory.DANCE, 8, 10.5f, true, false, YunaExpression.HAPPY, YunaCompanionPose.CHEERING);

    fun assetPathForFrame(index: Int): String {
        val safeIdx = index.coerceIn(0, frameCount - 1)
        return "yuna_anims/$id/frame_$safeIdx.webp"
    }

    val frameDurationMs: Long
        get() = (1000f / fps).toLong().coerceAtLeast(65L)

    companion object {
        const val FRAME_WIDTH = 320
        const val FRAME_HEIGHT = 480
        const val GROUNDED_FOOT_Y_FRACTION = 0.954f

        val REACTIONS: List<YunaAnimationSet> = entries.filter { it.category == YunaAnimationCategory.REACTION }
        val ACTIONS: List<YunaAnimationSet> = entries.filter { it.category == YunaAnimationCategory.ACTION }
        val DANCES: List<YunaAnimationSet> = entries.filter { it.category == YunaAnimationCategory.DANCE }

        fun fromId(id: String?): YunaAnimationSet? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun fromMotion(motion: YunaMotion): YunaAnimationSet = when (motion) {
            YunaMotion.IDLE -> STAND
            YunaMotion.WALK -> WALK
            YunaMotion.WAVE -> WAVE
            YunaMotion.HAPPY -> HAPPY
            YunaMotion.THINKING -> THINKING
        }

        fun danceForClockSeconds(timeSec: Float): YunaAnimationSet {
            val dances = DANCES
            val idx = ((timeSec / 4.4f).toInt().coerceAtLeast(0)) % dances.size
            return dances[idx]
        }
    }
}
