package com.example.voice

import com.example.model.DetectedLanguage

/**
 * Lightweight, zero-dependency, 100% offline language detector and caller country-code resolver.
 * Enables Yuna to automatically switch TTS voice/language and reply language to match the target.
 */
object LanguageDetector {

    val SUPPORTED_LANGUAGES: List<DetectedLanguage> = listOf(
        DetectedLanguage("en-US", "en", "English", 1f),
        DetectedLanguage("ja-JP", "ja", "Japanese", 1f),
        DetectedLanguage("ko-KR", "ko", "Korean", 1f),
        DetectedLanguage("fil-PH", "fil", "Filipino", 1f),
        DetectedLanguage("vi-VN", "vi", "Vietnamese", 1f),
        DetectedLanguage("id-ID", "id", "Indonesian", 1f),
        DetectedLanguage("zh-CN", "zh", "Chinese", 1f),
        DetectedLanguage("sw-KE", "sw", "Kenyan Swahili", 1f),
        DetectedLanguage("es-ES", "es", "Spanish", 1f),
        DetectedLanguage("fr-FR", "fr", "French", 1f),
        DetectedLanguage("de-DE", "de", "German", 1f),
        DetectedLanguage("pt-BR", "pt", "Portuguese", 1f),
        DetectedLanguage("it-IT", "it", "Italian", 1f),
        DetectedLanguage("ar-SA", "ar", "Arabic", 1f),
        DetectedLanguage("hi-IN", "hi", "Hindi", 1f),
        DetectedLanguage("ru-RU", "ru", "Russian", 1f),
        DetectedLanguage("fi-FI", "fi", "Finnish", 1f),
        DetectedLanguage("nl-NL", "nl", "Dutch", 1f),
        DetectedLanguage("tr-TR", "tr", "Turkish", 1f),
        DetectedLanguage("pl-PL", "pl", "Polish", 1f)
    )

    private val latinStopwords: Map<String, Pair<String, Set<String>>> = mapOf(
        "en" to ("en-US" to setOf("the", "and", "is", "are", "you", "for", "with", "that", "this", "have", "from", "hello", "hi", "hey", "please", "thank", "thanks", "can", "will", "not", "what", "how", "yes", "sorry")),
        "es" to ("es-ES" to setOf("el", "la", "los", "las", "de", "que", "en", "por", "para", "con", "una", "hola", "gracias", "buenos", "buenas", "como", "está", "estás", "qué", "puedo", "llamar", "ahora", "sí", "muy", "perdón")),
        "fr" to ("fr-FR" to setOf("le", "la", "les", "des", "est", "que", "pour", "dans", "avec", "pas", "une", "bonjour", "salut", "merci", "oui", "comment", "vous", "nous", "suis", "peux", "appeler", "bien", "très", "désolé")),
        "de" to ("de-DE" to setOf("der", "die", "das", "und", "ist", "ich", "nicht", "sie", "mit", "für", "ein", "eine", "hallo", "guten", "danke", "bitte", "wie", "geht", "kann", "jetzt", "nicht", "ja", "nein", "entschuldigung")),
        "pt" to ("pt-BR" to setOf("o", "a", "os", "as", "de", "que", "do", "da", "em", "para", "com", "não", "olá", "oi", "obrigado", "obrigada", "como", "está", "você", "posso", "ligar", "agora", "sim", "muito", "desculpe")),
        "it" to ("it-IT" to setOf("il", "lo", "la", "gli", "le", "di", "che", "non", "per", "con", "una", "ciao", "buongiorno", "grazie", "prego", "come", "stai", "sono", "posso", "chiamare", "adesso", "sì", "molto", "scusa")),
        "sw" to ("sw-KE" to setOf(
            "habari", "jambo", "mambo", "sasa", "poa", "fiti", "vipi", "niaje",
            "asante", "ahsante", "karibu", "kwaheri", "nina", "tuko", "yako", "wako",
            "kwamba", "lakini", "kwa", "hujambo", "sijambo", "mzuri", "nzuri", "pole",
            "tafadhali", "ndio", "hapana", "leo", "kesho", "baadaye", "subiri", "simu",
            "nipigie", "sawa", "basi", "samahani", "shikamoo", "wewe", "mimi", "sisi",
            "gani", "nini", "wapi", "lini"
        )),
        "fil" to ("fil-PH" to setOf(
            "kamusta", "kumusta", "salamat", "po", "opo", "hindi", "oo", "ako",
            "ikaw", "ka", "siya", "kami", "tayo", "sila", "ang", "ng", "mga", "sa",
            "ni", "niya", "ko", "mo", "pero", "kasi", "kung", "bakit", "paano", "ano",
            "sino", "saan", "kailan", "magandang", "umaga", "hapon", "gabi", "paalam",
            "pasensya", "pwede", "puwede", "tulong", "tawag", "mamaya", "ngayon",
            "lang", "din", "rin", "naman", "talaga", "mabuti"
        )),
        "fi" to ("fi-FI" to setOf("hei", "moi", "terve", "kiitos", "ole", "on", "ja", "ei", "että", "minä", "sinä", "miten", "menee", "hyvää", "anteeksi", "kyllä", "nyt", "soittaa", "myöhemmin", "voinko", "auttaa")),
        "nl" to ("nl-NL" to setOf("de", "het", "een", "van", "en", "is", "dat", "op", "voor", "met", "niet", "hallo", "dank", "alsjeblieft", "hoe", "gaat", "kan", "nu", "ja", "nee", "sorry", "even", "bellen")),
        "tr" to ("tr-TR" to setOf("merhaba", "selam", "teşekkürler", "teşekkür", "ve", "bir", "bu", "için", "ile", "değil", "nasılsın", "nasıl", "evet", "hayır", "lütfen", "şimdi", "aramak", "yardım", "özür")),
        "pl" to ("pl-PL" to setOf("cześć", "dzień", "dobry", "dziękuję", "proszę", "tak", "nie", "jest", "się", "w", "i", "na", "do", "z", "jak", "mogę", "teraz", "przepraszam", "pomóc")),
        "vi" to ("vi-VN" to setOf(
            "xin", "chào", "cảm", "ơn", "vâng", "không", "tôi", "bạn", "đang", "rất",
            "làm", "gì", "được", "này", "giúp", "gọi", "lại", "sau", "nhé", "ơi",
            "anh", "chị", "em", "mình", "khỏe", "thế", "nào", "tạm", "biệt", "lỗi"
        )),
        "id" to ("id-ID" to setOf(
            "halo", "hai", "selamat", "pagi", "siang", "sore", "malam", "terima",
            "kasih", "makasih", "dan", "yang", "di", "ke", "untuk", "dengan", "tidak",
            "nggak", "gak", "saya", "kamu", "bisa", "sekarang", "nanti", "maaf",
            "tolong", "ya", "iya", "apa", "kabar", "telepon", "bagaimana", "gimana",
            "siapa", "dimana", "kapan", "kenapa", "baik"
        ))
    )

    private val displayNames: Map<String, String> =
        SUPPORTED_LANGUAGES.associate { it.iso639 to it.displayName }

    fun findByTag(tagOrIso: String): DetectedLanguage? {
        val clean = tagOrIso.trim().lowercase().replace('_', '-')
        if (clean.isBlank() || clean == "auto") return null
        SUPPORTED_LANGUAGES.firstOrNull { it.bcp47Tag.lowercase() == clean }?.let { return it }
        val iso = clean.substringBefore('-')
        if (iso == "tl") {
            return SUPPORTED_LANGUAGES.firstOrNull { it.iso639 == "fil" }
        }
        return SUPPORTED_LANGUAGES.firstOrNull { it.iso639 == iso }
    }

    fun detect(text: String): DetectedLanguage {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return DetectedLanguage("en-US", "en", "English", 0f)
        }

        // 1. High-confidence script detection
        var hiraganaKatakana = 0
        var hangul = 0
        var cjk = 0
        var arabic = 0
        var cyrillic = 0
        var devanagari = 0
        var thai = 0
        var greek = 0
        var hebrew = 0
        var letters = 0

        for (ch in trimmed) {
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.HIRAGANA,
                Character.UnicodeBlock.KATAKANA,
                Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS -> {
                    hiraganaKatakana++
                    letters++
                }
                Character.UnicodeBlock.HANGUL_SYLLABLES,
                Character.UnicodeBlock.HANGUL_JAMO,
                Character.UnicodeBlock.HANGUL_COMPATIBILITY_JAMO -> {
                    hangul++
                    letters++
                }
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS,
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A -> {
                    cjk++
                    letters++
                }
                Character.UnicodeBlock.ARABIC -> {
                    arabic++
                    letters++
                }
                Character.UnicodeBlock.CYRILLIC -> {
                    cyrillic++
                    letters++
                }
                Character.UnicodeBlock.DEVANAGARI -> {
                    devanagari++
                    letters++
                }
                Character.UnicodeBlock.THAI -> {
                    thai++
                    letters++
                }
                Character.UnicodeBlock.GREEK -> {
                    greek++
                    letters++
                }
                Character.UnicodeBlock.HEBREW -> {
                    hebrew++
                    letters++
                }
                else -> if (ch.isLetter()) letters++
            }
        }

        if (letters > 0) {
            val minScript = 1
            if (hiraganaKatakana >= minScript) return DetectedLanguage("ja-JP", "ja", "Japanese", 0.96f)
            if (hangul >= minScript) return DetectedLanguage("ko-KR", "ko", "Korean", 0.96f)
            if (cjk >= minScript) return DetectedLanguage("zh-CN", "zh", "Chinese", 0.92f)
            if (arabic >= minScript) return DetectedLanguage("ar-SA", "ar", "Arabic", 0.96f)
            if (devanagari >= minScript) return DetectedLanguage("hi-IN", "hi", "Hindi", 0.96f)
            if (thai >= minScript) return DetectedLanguage("th-TH", "th", "Thai", 0.95f)
            if (greek >= minScript) return DetectedLanguage("el-GR", "el", "Greek", 0.95f)
            if (hebrew >= minScript) return DetectedLanguage("he-IL", "he", "Hebrew", 0.95f)
            if (cyrillic >= minScript) {
                val ukHints = trimmed.any { it in "іїєґІЇЄҐ" }
                return if (ukHints) {
                    DetectedLanguage("uk-UA", "uk", "Ukrainian", 0.94f)
                } else {
                    DetectedLanguage("ru-RU", "ru", "Russian", 0.92f)
                }
            }
        }

        // 2. Latin-script stopword + characteristic diacritic scoring
        val lower = trimmed.lowercase()
        val tokens = lower.split(Regex("[^\\p{L}']+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return DetectedLanguage("en-US", "en", "English", 0f)

        val scores = mutableMapOf<String, Float>()
        for ((iso, pair) in latinStopwords) {
            val words = pair.second
            var score = 0f
            for (token in tokens) {
                if (token in words) score += 1.0f
            }
            if (score > 0f) scores[iso] = score
        }

        // Diacritic nudges
        if (lower.any { it in "ñ¿¡" }) scores["es"] = (scores["es"] ?: 0f) + 2.5f
        if (lower.any { it in "çœ" } || Regex("\\b(qu'|j'|c'|n'|d')").containsMatchIn(lower)) {
            scores["fr"] = (scores["fr"] ?: 0f) + 1.8f
        }
        if (lower.any { it in "ß" }) scores["de"] = (scores["de"] ?: 0f) + 2.5f
        if (lower.any { it in "ãõ" }) scores["pt"] = (scores["pt"] ?: 0f) + 2.5f
        if (lower.any { it in "ğşğı" }) scores["tr"] = (scores["tr"] ?: 0f) + 2.2f
        if (lower.any { it in "łśćźżńęą" }) scores["pl"] = (scores["pl"] ?: 0f) + 2.2f
        if (lower.any { it in "đăâêôơưảãạắằẳẵặấầẩẫậếềểễệốồổỗộớờởỡợứừửữựỳýỷỹỵ" }) {
            scores["vi"] = (scores["vi"] ?: 0f) + 2.5f
        }
        if (lower.contains("ää") || lower.contains("öö") || lower.contains("kk")) {
            scores["fi"] = (scores["fi"] ?: 0f) + 1.2f
        }

        val best = scores.maxByOrNull { it.value }
        if (best == null || best.value < 1.0f) {
            return DetectedLanguage("en-US", "en", "English", 0.35f)
        }
        val bcp47 = latinStopwords[best.key]?.first ?: "en-US"
        val name = displayNames[best.key] ?: best.key.uppercase()
        val total = scores.values.sum().coerceAtLeast(1f)
        val confidence = ((best.value / total) * 0.65f + (best.value / 4f).coerceAtMost(0.35f)).coerceIn(0.4f, 0.96f)
        return DetectedLanguage(bcp47, best.key, name, confidence)
    }

    fun localizedGreeting(bcp47Tag: String): String {
        val iso = bcp47Tag.lowercase().substringBefore('-')
        return when (iso) {
            "es" -> "Hola, no puedo contestar ahora mismo. ¿En qué te puedo ayudar o qué mensaje te gustaría dejar?"
            "fr" -> "Bonjour, je ne peux pas répondre pour le moment. Comment puis-je vous aider ou quel message souhaitez-vous laisser ?"
            "de" -> "Hallo, ich kann gerade nicht ans Telefon gehen. Wobei kann ich helfen oder welche Nachricht soll ich notieren?"
            "pt" -> "Olá, não posso atender agora. Como posso ajudar ou qual recado você gostaria de deixar?"
            "it" -> "Ciao, non posso rispondere in questo momento. Come posso aiutarti o che messaggio vuoi lasciare?"
            "sw" -> "Habari, siwezi kupokea simu kwa sasa. Nikusaidie vipi au ungependa niache ujumbe gani?"
            "fil", "tl" -> "Kumusta, hindi ko masagot ang tawag ngayon. Paano kita matutulungan o anong mensahe ang gusto mong iwan?"
            "ja" -> "こんにちは。今すぐ電話に出ることができません。ご用件をお伝えいただけますか？"
            "ko" -> "안녕하세요. 지금 전화를 받기 어렵습니다. 어떤 용무인지 말씀해 주시겠어요?"
            "zh" -> "你好，我现在不方便接电话。请问有什么事，或者你想留什么口信？"
            "ar" -> "مرحباً، لا أستطيع الرد على المكالمة حالياً. كيف يمكنني مساعدتك أو ما هي رسالتك؟"
            "hi" -> "नमस्ते, मैं अभी कॉल नहीं उठा सकता। मैं आपकी क्या मदद कर सकता हूँ या क्या संदेश छोड़ना चाहेंगे?"
            "ru" -> "Здравствуйте, я сейчас не могу ответить. Чем могу помочь или какое сообщение передать?"
            "fi" -> "Hei, en pääse vastaamaan juuri nyt. Miten voin auttaa tai millaisen viestin haluaisit jättää?"
            "nl" -> "Hallo, ik kan nu even niet opnemen. Hoe kan ik helpen of welk bericht wil je achterlaten?"
            "tr" -> "Merhaba, şu an telefona bakamıyorum. Nasıl yardımcı olabilirim veya hangi mesajı bırakmak istersiniz?"
            "pl" -> "Cześć, nie mogę teraz odebrać. W czym mogę pomóc lub jaką wiadomość przekazać?"
            "vi" -> "Xin chào, hiện tôi chưa thể nghe máy. Tôi có thể giúp gì hoặc bạn muốn để lại lời nhắn nào?"
            "id" -> "Halo, saya sedang belum bisa mengangkat telepon. Ada yang bisa dibantu atau pesan yang ingin ditinggalkan?"
            else -> "Hi, I can't get to the phone right now, so I'm answering briefly. How can I help you?"
        }
    }
}

/**
 * Resolves a likely target language from an incoming phone number's E.164 dialing prefix.
 */
object CallerLanguageResolver {

    private val prefixMap: List<Pair<String, DetectedLanguage>> = listOf(
        "+358" to DetectedLanguage("fi-FI", "fi", "Finnish", 0.72f),
        "+254" to DetectedLanguage("sw-KE", "sw", "Kenyan Swahili", 0.78f),
        "+255" to DetectedLanguage("sw-KE", "sw", "Kenyan Swahili", 0.75f),
        "+966" to DetectedLanguage("ar-SA", "ar", "Arabic", 0.78f),
        "+971" to DetectedLanguage("ar-SA", "ar", "Arabic", 0.72f),
        "+20" to DetectedLanguage("ar-SA", "ar", "Arabic", 0.75f),
        "+81" to DetectedLanguage("ja-JP", "ja", "Japanese", 0.85f),
        "+82" to DetectedLanguage("ko-KR", "ko", "Korean", 0.85f),
        "+63" to DetectedLanguage("fil-PH", "fil", "Filipino", 0.80f),
        "+86" to DetectedLanguage("zh-CN", "zh", "Chinese", 0.82f),
        "+886" to DetectedLanguage("zh-CN", "zh", "Chinese", 0.80f),
        "+852" to DetectedLanguage("zh-CN", "zh", "Chinese", 0.78f),
        "+91" to DetectedLanguage("hi-IN", "hi", "Hindi", 0.65f),
        "+55" to DetectedLanguage("pt-BR", "pt", "Portuguese", 0.82f),
        "+351" to DetectedLanguage("pt-BR", "pt", "Portuguese", 0.78f),
        "+34" to DetectedLanguage("es-ES", "es", "Spanish", 0.82f),
        "+52" to DetectedLanguage("es-ES", "es", "Spanish", 0.80f),
        "+54" to DetectedLanguage("es-ES", "es", "Spanish", 0.80f),
        "+57" to DetectedLanguage("es-ES", "es", "Spanish", 0.80f),
        "+33" to DetectedLanguage("fr-FR", "fr", "French", 0.82f),
        "+49" to DetectedLanguage("de-DE", "de", "German", 0.82f),
        "+43" to DetectedLanguage("de-DE", "de", "German", 0.78f),
        "+39" to DetectedLanguage("it-IT", "it", "Italian", 0.82f),
        "+31" to DetectedLanguage("nl-NL", "nl", "Dutch", 0.78f),
        "+90" to DetectedLanguage("tr-TR", "tr", "Turkish", 0.80f),
        "+48" to DetectedLanguage("pl-PL", "pl", "Polish", 0.80f),
        "+84" to DetectedLanguage("vi-VN", "vi", "Vietnamese", 0.82f),
        "+62" to DetectedLanguage("id-ID", "id", "Indonesian", 0.78f),
        "+7" to DetectedLanguage("ru-RU", "ru", "Russian", 0.72f),
        "+44" to DetectedLanguage("en-US", "en", "English", 0.75f),
        "+1" to DetectedLanguage("en-US", "en", "English", 0.72f)
    ).sortedByDescending { it.first.length }

    fun fromPhoneNumber(rawNumber: String?): DetectedLanguage? {
        val cleaned = rawNumber.orEmpty().replace(Regex("[^+0-9]"), "")
        if (!cleaned.startsWith("+")) return null
        return prefixMap.firstOrNull { cleaned.startsWith(it.first) }?.second
    }

    fun resolveTargetLanguage(
        overrideTag: String,
        autoSwitch: Boolean,
        callerNumber: String?,
        spokenOrTextSample: String?
    ): DetectedLanguage {
        LanguageDetector.findByTag(overrideTag)?.let { return it }
        if (!autoSwitch) {
            return DetectedLanguage("en-US", "en", "English", 1f)
        }
        if (!spokenOrTextSample.isNullOrBlank()) {
            val detected = LanguageDetector.detect(spokenOrTextSample)
            if (detected.confidence >= 0.55f) return detected
        }
        fromPhoneNumber(callerNumber)?.let { return it }
        return DetectedLanguage("en-US", "en", "English", 0.5f)
    }
}
