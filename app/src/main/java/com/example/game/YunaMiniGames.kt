package com.example.game

import kotlin.random.Random

enum class YunaGameType(val id: String) {
    TRIVIA("trivia"),
    WORD_CHAIN("word_chain"),
    TWENTY_QUESTIONS("twenty_questions")
}

// -----------------------------------------------------------------------------
// Trivia
// -----------------------------------------------------------------------------

data class TriviaQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val funFact: String
)

data class TriviaState(
    val questions: List<TriviaQuestion>,
    val currentIndex: Int = 0,
    val score: Int = 0,
    val selectedOption: Int? = null,
    val finished: Boolean = false
) {
    val current: TriviaQuestion? get() = questions.getOrNull(currentIndex)
}

// -----------------------------------------------------------------------------
// Word Chain
// -----------------------------------------------------------------------------

data class WordChainState(
    val currentWord: String,
    val usedWords: List<String> = listOf(currentWord),
    val chainCount: Int = 0,
    val feedback: String = "Say a word starting with '${currentWord.last().uppercaseChar()}'!",
    val isError: Boolean = false,
    val gameOver: Boolean = false,
    val playerWon: Boolean = false
) {
    val requiredLetter: Char get() = currentWord.last().lowercaseChar()
}

// -----------------------------------------------------------------------------
// 20 Questions
// -----------------------------------------------------------------------------

data class SecretItem(
    val name: String,
    val category: String,
    val hint: String,
    val traits: Set<String>
)

data class QALine(
    val question: String,
    val answer: String
)

data class TwentyQuestionsState(
    val secret: SecretItem,
    val questionsLeft: Int = 20,
    val history: List<QALine> = emptyList(),
    val statusText: String = "I'm thinking of something! Ask a yes/no question or make a guess.",
    val finished: Boolean = false,
    val playerWon: Boolean = false
)

// -----------------------------------------------------------------------------
// Combined Active Game State
// -----------------------------------------------------------------------------

sealed interface ActiveGameState {
    data class Trivia(val state: TriviaState) : ActiveGameState
    data class WordChain(val state: WordChainState) : ActiveGameState
    data class TwentyQuestions(val state: TwentyQuestionsState) : ActiveGameState
}

object YunaMiniGames {

    private val triviaBank = listOf(
        TriviaQuestion(
            prompt = "Which planet is known as the Red Planet?",
            options = listOf("Venus", "Mars", "Jupiter", "Mercury"),
            correctIndex = 1,
            funFact = "Iron dust on Mars's surface gives it its rusty red glow!"
        ),
        TriviaQuestion(
            prompt = "How many hearts does an octopus have?",
            options = listOf("1", "2", "3", "4"),
            correctIndex = 2,
            funFact = "Two pump blood to the gills, and one pumps it to the body."
        ),
        TriviaQuestion(
            prompt = "In video games, what does 'NPC' stand for?",
            options = listOf("New Player Class", "Non-Player Character", "Next Playable Chapter", "Network Ping Count"),
            correctIndex = 1,
            funFact = "NPCs bring game worlds to life with quests and banter!"
        ),
        TriviaQuestion(
            prompt = "Which gas makes up most of Earth's atmosphere?",
            options = listOf("Oxygen", "Carbon Dioxide", "Nitrogen", "Helium"),
            correctIndex = 2,
            funFact = "Nitrogen is about 78% of the air we breathe."
        ),
        TriviaQuestion(
            prompt = "What is the largest ocean on Earth?",
            options = listOf("Atlantic", "Indian", "Arctic", "Pacific"),
            correctIndex = 3,
            funFact = "The Pacific Ocean covers more area than all land combined!"
        ),
        TriviaQuestion(
            prompt = "Which musical instrument has 88 keys on a standard size?",
            options = listOf("Harp", "Piano", "Accordion", "Organ"),
            correctIndex = 1,
            funFact = "52 white keys and 36 black keys make up a modern piano."
        ),
        TriviaQuestion(
            prompt = "What is the fastest land animal?",
            options = listOf("Lion", "Cheetah", "Gazelle", "Ostrich"),
            correctIndex = 1,
            funFact = "A cheetah can sprint up to around 70 mph in short bursts."
        ),
        TriviaQuestion(
            prompt = "Which studio created 'Spirited Away'?",
            options = listOf("Pixar", "Kyoto Animation", "Studio Ghibli", "DreamWorks"),
            correctIndex = 2,
            funFact = "Spirited Away won the Academy Award for Best Animated Feature!"
        ),
        TriviaQuestion(
            prompt = "How many sides does a hexagon have?",
            options = listOf("5", "6", "7", "8"),
            correctIndex = 1,
            funFact = "Honeycombs are hexagons because they pack space super efficiently."
        ),
        TriviaQuestion(
            prompt = "What is the chemical symbol for gold?",
            options = listOf("Gd", "Go", "Au", "Ag"),
            correctIndex = 2,
            funFact = "'Au' comes from the Latin word 'aurum', meaning shining dawn."
        ),
        TriviaQuestion(
            prompt = "Which bird is famous for mimicking human speech and sounds?",
            options = listOf("Penguin", "Parrot", "Flamingo", "Eagle"),
            correctIndex = 1,
            funFact = "Some parrots can remember dozens of words and even melodies!"
        ),
        TriviaQuestion(
            prompt = "What color do you get when you mix blue and yellow paint?",
            options = listOf("Purple", "Orange", "Green", "Brown"),
            correctIndex = 2,
            funFact = "Blue and yellow make lively green!"
        )
    )

    private val wordBankByLetter: Map<Char, List<String>> = mapOf(
        'a' to listOf("apple", "acorn", "anchor", "arrow", "autumn", "atlas"),
        'b' to listOf("breeze", "berry", "bubble", "beacon", "bridge", "button"),
        'c' to listOf("cloud", "candle", "clover", "comet", "cookie", "coral"),
        'd' to listOf("dream", "daisy", "dolphin", "dragon", "desert", "drum"),
        'e' to listOf("echo", "ember", "emerald", "eagle", "engine", "evening"),
        'f' to listOf("forest", "feather", "flower", "friend", "frost", "flame"),
        'g' to listOf("garden", "galaxy", "guitar", "glow", "ginger", "grape"),
        'h' to listOf("harbor", "honey", "horizon", "heart", "happy", "hazel"),
        'i' to listOf("island", "icicle", "indigo", "ivy", "idea", "iris"),
        'j' to listOf("journey", "jasper", "jelly", "jungle", "jewel", "joyful"),
        'k' to listOf("kite", "kitten", "koala", "key", "kernel", "kingdom"),
        'l' to listOf("lantern", "lemon", "lilac", "lotus", "lake", "lullaby"),
        'm' to listOf("moon", "meadow", "melon", "melody", "maple", "mirror"),
        'n' to listOf("nebula", "nectar", "night", "noodle", "north", "note"),
        'o' to listOf("ocean", "olive", "orchid", "orbit", "otter", "orange"),
        'p' to listOf("petal", "pillow", "planet", "peach", "pebble", "puzzle"),
        'q' to listOf("quartz", "quest", "quiet", "quilt", "quasar", "quiver"),
        'r' to listOf("rain", "ribbon", "river", "robin", "rocket", "rose"),
        's' to listOf("star", "shell", "silver", "smile", "spark", "sunset"),
        't' to listOf("teacup", "tulip", "tiger", "toast", "timber", "tempo"),
        'u' to listOf("umbrella", "unicorn", "utopia", "update", "upward", "urchin"),
        'v' to listOf("velvet", "valley", "violet", "voyage", "violin", "verse"),
        'w' to listOf("willow", "whisper", "window", "winter", "waffle", "wonder"),
        'x' to listOf("xylophone", "xenon", "xylem"),
        'y' to listOf("yarn", "yellow", "yogurt", "yonder", "yawn"),
        'z' to listOf("zephyr", "zebra", "zenith", "zest", "zigzag")
    )

    private val secretItems: List<SecretItem> = listOf(
        SecretItem("cat", "Animal", "It purrs and loves cozy naps.", setOf("alive", "animal", "pet", "indoor", "soft", "sound", "small", "legs", "fur", "home")),
        SecretItem("penguin", "Animal", "A tuxedo bird that swims instead of flying.", setOf("alive", "animal", "bird", "water", "cold", "sound", "outdoor", "legs", "black", "white")),
        SecretItem("dolphin", "Animal", "A friendly ocean swimmer that loves jumping.", setOf("alive", "animal", "water", "big", "sound", "outdoor", "smart")),
        SecretItem("pizza", "Food", "A warm cheesy slice often topped with pepperoni.", setOf("food", "edible", "indoor", "warm", "round", "daily", "small", "kitchen")),
        SecretItem("banana", "Food", "A curved yellow fruit you peel before eating.", setOf("food", "edible", "plant", "yellow", "small", "sweet", "soft", "healthy")),
        SecretItem("umbrella", "Everyday", "You pop it open when clouds drop rain.", setOf("indoor", "outdoor", "water", "daily", "small", "handheld", "object")),
        SecretItem("guitar", "Music", "A wooden instrument with strings you strum.", setOf("music", "sound", "indoor", "big", "object", "wood", "art")),
        SecretItem("bicycle", "Travel", "Two wheels, pedals, and no gas needed.", setOf("wheels", "outdoor", "big", "metal", "daily", "ride", "object", "fast")),
        SecretItem("camera", "Tech", "It freezes happy memories into photos.", setOf("electronic", "tech", "indoor", "outdoor", "small", "daily", "object", "lens")),
        SecretItem("headphones", "Tech", "You wear them to keep music cozy and private.", setOf("electronic", "tech", "music", "sound", "indoor", "small", "daily", "object")),
        SecretItem("moon", "Space", "It glows softly in the night sky.", setOf("space", "sky", "round", "big", "outdoor", "night", "light", "far")),
        SecretItem("book", "Everyday", "Pages full of stories or facts.", setOf("indoor", "small", "daily", "paper", "read", "object", "quiet", "school")),
        SecretItem("sunflower", "Nature", "A tall bright yellow flower that faces the sun.", setOf("alive", "plant", "outdoor", "yellow", "big", "nature", "garden")),
        SecretItem("teacup", "Everyday", "Holds warm tea on a study desk.", setOf("indoor", "small", "daily", "kitchen", "water", "warm", "object", "round"))
    )

    val quickTwentyQuestions: List<String> = listOf(
        "Is it alive?",
        "Can you eat it?",
        "Is it electronic?",
        "Found indoors?",
        "Does it make sound?",
        "Bigger than a backpack?"
    )

    fun startTrivia(count: Int = 5, random: Random = Random.Default): TriviaState {
        val picked = triviaBank.shuffled(random).take(count.coerceAtMost(triviaBank.size))
        return TriviaState(questions = picked)
    }

    fun answerTrivia(state: TriviaState, optionIndex: Int): Pair<TriviaState, Boolean> {
        val q = state.current ?: return state to false
        if (state.selectedOption != null || state.finished) return state to false
        val isCorrect = optionIndex == q.correctIndex
        return state.copy(
            selectedOption = optionIndex,
            score = if (isCorrect) state.score + 1 else state.score
        ) to isCorrect
    }

    fun nextTrivia(state: TriviaState): TriviaState {
        val nextIdx = state.currentIndex + 1
        return if (nextIdx >= state.questions.size) {
            state.copy(finished = true, selectedOption = null)
        } else {
            state.copy(currentIndex = nextIdx, selectedOption = null)
        }
    }

    fun startWordChain(random: Random = Random.Default): WordChainState {
        val starter = listOf("star", "moon", "cloud", "rain", "berry", "dream").random(random)
        return WordChainState(currentWord = starter)
    }

    fun hintForWordChain(state: WordChainState): String? {
        val letter = state.requiredLetter
        val usedSet = state.usedWords.map { it.lowercase() }.toSet()
        return wordBankByLetter[letter]?.firstOrNull { it !in usedSet }
    }

    fun submitWordChain(state: WordChainState, rawInput: String, random: Random = Random.Default): WordChainState {
        if (state.gameOver) return state
        val word = rawInput.trim().lowercase().replace(Regex("[^a-z]"), "")
        if (word.length < 2) {
            return state.copy(
                feedback = "Type a word with at least 2 letters starting with '${state.requiredLetter.uppercaseChar()}'!",
                isError = true
            )
        }
        if (word.first() != state.requiredLetter) {
            return state.copy(
                feedback = "Oops! Your word needs to start with '${state.requiredLetter.uppercaseChar()}' (after '${state.currentWord}').",
                isError = true
            )
        }
        if (state.usedWords.any { it.equals(word, ignoreCase = true) }) {
            return state.copy(
                feedback = "'$word' was already used! Try a fresh '${state.requiredLetter.uppercaseChar()}' word.",
                isError = true
            )
        }

        val afterUser = state.usedWords + word
        val nextLetter = word.last()
        val yunaOptions = wordBankByLetter[nextLetter].orEmpty().filter { it !in afterUser }

        if (yunaOptions.isEmpty()) {
            return state.copy(
                currentWord = word,
                usedWords = afterUser,
                chainCount = state.chainCount + 1,
                feedback = "Whoa, you stumped me! I'm out of '${nextLetter.uppercaseChar()}' words — you win!",
                isError = false,
                gameOver = true,
                playerWon = true
            )
        }

        val yunaWord = yunaOptions.random(random)
        return state.copy(
            currentWord = yunaWord,
            usedWords = afterUser + yunaWord,
            chainCount = state.chainCount + 1,
            feedback = "Nice! I pick '$yunaWord' — your turn with '${yunaWord.last().uppercaseChar()}'!",
            isError = false
        )
    }

    fun startTwentyQuestions(random: Random = Random.Default): TwentyQuestionsState {
        val secret = secretItems.random(random)
        return TwentyQuestionsState(secret = secret)
    }

    fun askOrGuessTwentyQuestions(state: TwentyQuestionsState, rawInput: String): TwentyQuestionsState {
        if (state.finished) return state
        val input = rawInput.trim()
        if (input.isBlank()) return state
        val lower = input.lowercase()
        val secretName = state.secret.name.lowercase()

        // Direct guess detection (exact word or "is it a <item>" / "guess <item>")
        val isDirectGuess = lower == secretName ||
            Regex("\\b(guess|it's|its|is it)\\s+(a |an |the )?${Regex.escape(secretName)}\\b").containsMatchIn(lower) ||
            (lower.split(Regex("\\s+")).size <= 2 && lower.contains(secretName))

        if (isDirectGuess) {
            return state.copy(
                questionsLeft = (state.questionsLeft - 1).coerceAtLeast(0),
                history = state.history + QALine(input, "Yes!! It's a ${state.secret.name}!"),
                statusText = "Yay, you got it! It was ${state.secret.name}!",
                finished = true,
                playerWon = true
            )
        }

        val matchedTrait = matchQuestionTrait(lower)
        val answer = if (matchedTrait != null) {
            if (matchedTrait in state.secret.traits) "Yes!" else "Nope!"
        } else {
            // Check if user guessed the wrong single noun
            val words = lower.replace(Regex("[^a-z\\s]"), "").trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size == 1 && !lower.endsWith("?")) {
                "Nope, it's not ${words.first()}!"
            } else {
                "Hmm, try asking about alive, food, indoor, tech, sound, water, or size!"
            }
        }

        val left = (state.questionsLeft - 1).coerceAtLeast(0)
        val newHistory = state.history + QALine(input, answer)
        return if (left == 0) {
            state.copy(
                questionsLeft = 0,
                history = newHistory,
                statusText = "Out of questions! I was thinking of a ${state.secret.name}.",
                finished = true,
                playerWon = false
            )
        } else {
            val hintSuffix = if (left == 10 || left == 5) " Hint: ${state.secret.hint}" else ""
            state.copy(
                questionsLeft = left,
                history = newHistory,
                statusText = "$answer ($left left)$hintSuffix"
            )
        }
    }

    private fun matchQuestionTrait(lower: String): String? = when {
        listOf("alive", "living", "life", "creature", "animal").any { it in lower } ->
            if ("animal" in lower) "animal" else "alive"
        listOf("eat", "food", "edible", "taste", "hungry", "drink", "fruit", "sweet").any { it in lower } -> "edible"
        listOf("electronic", "electric", "battery", "plug", "tech", "gadget", "digital").any { it in lower } -> "electronic"
        listOf("indoor", "inside", "house", "room", "home").any { it in lower } -> "indoor"
        listOf("outdoor", "outside", "nature", "park", "street").any { it in lower } -> "outdoor"
        listOf("sound", "noise", "loud", "music", "play", "listen", "sing").any { it in lower } -> "sound"
        listOf("big", "large", "backpack", "huge", "heavy").any { it in lower } -> "big"
        listOf("small", "tiny", "pocket", "little", "hold", "hand").any { it in lower } -> "small"
        listOf("water", "ocean", "sea", "swim", "rain", "wet").any { it in lower } -> "water"
        listOf("wheel", "drive", "ride", "car", "bike").any { it in lower } -> "wheels"
        listOf("plant", "flower", "tree", "grow", "leaf").any { it in lower } -> "plant"
        listOf("soft", "fluffy", "fur", "cute", "pet").any { it in lower } -> "soft"
        listOf("warm", "hot", "cook").any { it in lower } -> "warm"
        listOf("round", "circle", "ball").any { it in lower } -> "round"
        listOf("yellow").any { it in lower } -> "yellow"
        listOf("space", "sky", "night", "fly").any { it in lower } -> "space"
        listOf("daily", "every day", "often", "use").any { it in lower } -> "daily"
        else -> null
    }
}
