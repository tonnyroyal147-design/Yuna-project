package com.example

import com.example.voice.CallerLanguageResolver
import com.example.voice.LanguageDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageDetectorTest {

    @Test
    fun supportedLanguages_includeAllSevenRequestedLanguages() {
        val names = LanguageDetector.SUPPORTED_LANGUAGES.map { it.displayName }
        listOf(
            "Japanese",
            "Korean",
            "Filipino",
            "Vietnamese",
            "Indonesian",
            "Chinese",
            "Kenyan Swahili"
        ).forEach { expected ->
            assertTrue("Missing $expected in SUPPORTED_LANGUAGES", expected in names)
        }
    }

    @Test
    fun detect_recognizesAllSevenLanguagesFromText() {
        assertEquals("ja-JP", LanguageDetector.detect("こんにちは、お元気ですか？").bcp47Tag)
        assertEquals("ko-KR", LanguageDetector.detect("안녕하세요, 지금 통화 가능해요?").bcp47Tag)
        assertEquals("fil-PH", LanguageDetector.detect("Kumusta po, salamat sa tawag mo!").bcp47Tag)
        assertEquals("vi-VN", LanguageDetector.detect("Xin chào bạn, cảm ơn đã gọi lại nhé").bcp47Tag)
        assertEquals("id-ID", LanguageDetector.detect("Halo selamat pagi, terima kasih sudah menelepon").bcp47Tag)
        assertEquals("zh-CN", LanguageDetector.detect("你好，请问现在方便接电话吗？").bcp47Tag)
        assertEquals("sw-KE", LanguageDetector.detect("Habari yako, mambo vipi leo asante").bcp47Tag)
        assertEquals("Kenyan Swahili", LanguageDetector.detect("Habari yako, sasa poa").displayName)
    }

    @Test
    fun fromPhoneNumber_resolvesCountryCodesForAllSevenLanguages() {
        assertEquals("ja-JP", CallerLanguageResolver.fromPhoneNumber("+819012345678")?.bcp47Tag)
        assertEquals("ko-KR", CallerLanguageResolver.fromPhoneNumber("+821012345678")?.bcp47Tag)
        assertEquals("fil-PH", CallerLanguageResolver.fromPhoneNumber("+639171234567")?.bcp47Tag)
        assertEquals("vi-VN", CallerLanguageResolver.fromPhoneNumber("+84901234567")?.bcp47Tag)
        assertEquals("id-ID", CallerLanguageResolver.fromPhoneNumber("+628123456789")?.bcp47Tag)
        assertEquals("zh-CN", CallerLanguageResolver.fromPhoneNumber("+8613800138000")?.bcp47Tag)
        assertEquals("sw-KE", CallerLanguageResolver.fromPhoneNumber("+254712345678")?.bcp47Tag)
        assertEquals("Kenyan Swahili", CallerLanguageResolver.fromPhoneNumber("+254712345678")?.displayName)
    }

    @Test
    fun findByTag_mapsTagalogAliasToFilipinoAndReturnsLocalizedGreetings() {
        val fil = LanguageDetector.findByTag("tl-PH")
        assertNotNull(fil)
        assertEquals("fil-PH", fil!!.bcp47Tag)
        assertEquals("Filipino", fil.displayName)

        listOf("ja-JP", "ko-KR", "fil-PH", "vi-VN", "id-ID", "zh-CN", "sw-KE").forEach { tag ->
            val greeting = LanguageDetector.localizedGreeting(tag)
            assertTrue("Expected localized greeting for $tag", greeting.isNotBlank())
            assertTrue(
                "Expected non-English greeting for $tag",
                !greeting.startsWith("Hi, I can't get to the phone")
            )
        }
    }
}
