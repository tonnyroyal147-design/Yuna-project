package com.example.model

/**
 * Classifies chat text (user messages and Yuna's replies) into one of the 14 reaction
 * [YunaAnimationSet] presets based on conversational tone, punctuation, and active mode.
 */
object ChatToneAnalyzer {

    fun detectReplyReaction(
        reply: String,
        mode: YunaMode = YunaMode.CHAT,
        isError: Boolean = false
    ): YunaAnimationSet {
        if (isError) return YunaAnimationSet.SAD
        val lower = reply.lowercase().trim()
        if (lower.isEmpty()) return YunaAnimationSet.NOD

        return when {
            containsWordOrPhrase(lower, "haha", "hehe", "lmao", "lol", "hilarious", "funny", "giggle") ->
                YunaAnimationSet.LAUGH
            containsWordOrPhrase(lower, "*cry", "crying", "sobbing", "tears", "heartbroken", "bawling", "waah") ->
                YunaAnimationSet.CRYING
            containsWordOrPhrase(lower, "yawn", "*yawns*", "stretchhh", "so sleepy") ->
                YunaAnimationSet.YAWN
            containsWordOrPhrase(lower, "goodnight", "sweet dreams", "zzz", "nap time", "sleepy", "bedtime") ->
                YunaAnimationSet.SLEEPY
            containsWordOrPhrase(lower, "blush", "aww stop", "flustered", "embarrassed", "shy", "you're too kind", "thanks so much") ->
                YunaAnimationSet.SHY
            containsWordOrPhrase(lower, "congrats", "congratulations", "bravo", "nailed it", "well done", "proud of you", "cheers", "applause") ->
                YunaAnimationSet.CLAP
            containsWordOrPhrase(lower, "ugh", "annoying", "frustrating", "grr", "not cool", "rude", "irritating", "seriously?!") ->
                YunaAnimationSet.ANNOYED
            containsWordOrPhrase(lower, "sorry to hear", "sadly", "unfortunately", "oh no", "miss you", "feeling down", "tough day", "hurt") ->
                YunaAnimationSet.SAD
            containsWordOrPhrase(lower, "nope", "cannot", "can't", "don't do", "shouldn't", "incorrect", "wrong") ->
                YunaAnimationSet.SHAKE_HEAD
            containsWordOrPhrase(lower, "whoa", "omg", "wait what", "no way", "amazing!", "shocked", "unexpected", "surprised") ->
                YunaAnimationSet.SURPRISED
            containsWordOrPhrase(lower, "confused", "not sure what you mean", "unclear", "wait—what", "huh?", "puzzle") ->
                YunaAnimationSet.CONFUSED
            containsWordOrPhrase(lower, "hmm", "let me think", "let's check", "step 1", "considering", "analyzing") ->
                YunaAnimationSet.THINKING
            containsWordOrPhrase(lower, "got it", "understood", "makes sense", "for sure", "yes!", "yep", "of course", "definitely") ->
                YunaAnimationSet.NOD
            containsWordOrPhrase(lower, "yay", "awesome", "great!", "love that", "excited", "fun", "nice!", "welcome") ->
                YunaAnimationSet.HAPPY
            lower.endsWith("?") -> YunaAnimationSet.CONFUSED
            lower.endsWith("!") -> YunaAnimationSet.HAPPY
            mode == YunaMode.STUDY -> YunaAnimationSet.THINKING
            else -> YunaAnimationSet.NOD
        }
    }

    /**
     * Picks an immediate expressive micro-reaction when the user sends a message (before or while thinking).
     */
    fun detectUserPromptReaction(userText: String): YunaAnimationSet? {
        val lower = userText.lowercase().trim()
        if (lower.isEmpty()) return null
        return when {
            containsWordOrPhrase(lower, "love your outfit", "you're cute", "adorable", "pretty", "thank you so much", "you're the best") ->
                YunaAnimationSet.SHY
            containsWordOrPhrase(lower, "haha", "lol", "tell me a joke", "funny") ->
                YunaAnimationSet.LAUGH
            containsWordOrPhrase(lower, "goodnight", "i'm tired", "so sleepy", "going to bed") ->
                YunaAnimationSet.YAWN
            containsWordOrPhrase(lower, "i passed", "i won", "good news", "did it!") ->
                YunaAnimationSet.CLAP
            containsWordOrPhrase(lower, "sad", "depressed", "rough day", "crying", "upset") ->
                YunaAnimationSet.SAD
            containsWordOrPhrase(lower, "annoyed", "angry", "mad at", "hate this") ->
                YunaAnimationSet.ANNOYED
            containsWordOrPhrase(lower, "guess what", "omg", "whoa", "breaking") ->
                YunaAnimationSet.SURPRISED
            else -> null
        }
    }

    fun fromExpression(expr: YunaExpression): YunaAnimationSet = when (expr) {
        YunaExpression.IDLE -> YunaAnimationSet.STAND
        YunaExpression.HAPPY -> YunaAnimationSet.HAPPY
        YunaExpression.THINKING -> YunaAnimationSet.THINKING
        YunaExpression.TALKING -> YunaAnimationSet.NOD
        YunaExpression.SURPRISED -> YunaAnimationSet.SURPRISED
        YunaExpression.SLEEPY -> YunaAnimationSet.SLEEPY
    }

    private fun containsWordOrPhrase(text: String, vararg terms: String): Boolean =
        terms.any { term ->
            if (term.startsWith("*")) {
                text.contains(term)
            } else {
                val regex = Regex("(^|[^a-z0-9])${Regex.escape(term)}($|[^a-z0-9])")
                regex.containsMatchIn(text)
            }
        }
}
