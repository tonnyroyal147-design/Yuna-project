package com.example

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiKeyStore
import com.example.data.KeyCipher
import com.example.model.VoicePresets
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.model.VoiceSource
import com.example.model.VoiceStyleHelper
import com.example.model.VoiceFallbackPolicy
import com.example.ui.components.YunaVoiceScreen
import com.example.ui.theme.YunaTheme
import com.example.voice.OnlineTtsSynthesizer
import com.example.voice.PcmAudioPlayer
import com.example.voice.PiperVoiceValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaVoiceSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeCipher : KeyCipher {
        override fun encrypt(plainText: String): String = "ENC:${plainText.reversed()}"
        override fun decrypt(cipherBlob: String): String? =
            if (cipherBlob.startsWith("ENC:")) cipherBlob.removePrefix("ENC:").reversed() else null
    }

    @Test
    fun piperValidator_acceptsValidPackageAndReportsClearErrors() {
        val tempRoot = File.createTempFile("piper_test_", "").apply {
            delete()
            mkdirs()
        }
        try {
            // 1. Empty folder
            val emptyRes = PiperVoiceValidator.validateDirectory(tempRoot)
            assertFalse(emptyRes.isValid)
            assertTrue(emptyRes.errorMessage!!.contains("empty", ignoreCase = true))

            // 2. Missing tokens.txt
            val model = File(tempRoot, "en_US-amy-medium.onnx").apply { writeBytes(ByteArray(256) { 1 }) }
            val missingTokens = PiperVoiceValidator.validateDirectory(tempRoot)
            assertFalse(missingTokens.isValid)
            assertTrue(missingTokens.errorMessage!!.contains("tokens.txt"))

            // 3. Invalid tokens.txt
            val tokens = File(tempRoot, "tokens.txt").apply { writeText("only_one_line") }
            val badTokens = PiperVoiceValidator.validateDirectory(tempRoot)
            assertFalse(badTokens.isValid)
            assertTrue(badTokens.errorMessage!!.contains("tokens.txt"))

            // 4. Missing data files
            tokens.writeText("_ 0\n^ 1\n$ 2\na 3\n")
            val missingData = PiperVoiceValidator.validateDirectory(tempRoot)
            assertFalse(missingData.isValid)
            assertTrue(missingData.errorMessage!!.contains("data files", ignoreCase = true))

            // 5. Valid with espeak-ng-data/ and .onnx.json
            val espeak = File(tempRoot, "espeak-ng-data").apply { mkdirs() }
            File(espeak, "phontab").writeBytes(ByteArray(32) { 2 })
            File(tempRoot, "${model.name}.json").writeText(
                """{"audio":{"sample_rate":22050},"espeak":{"voice":"en-us"},"num_speakers":1}"""
            )
            val valid = PiperVoiceValidator.validateDirectory(tempRoot)
            assertTrue(valid.isValid)
            assertEquals(22050, valid.sampleRate)
            assertEquals("en-us", valid.language)
            assertEquals(model.name, valid.modelFile?.name)

            // 6. Executable file rejected
            File(tempRoot, "evil.so").writeBytes(ByteArray(16))
            val blocked = PiperVoiceValidator.validateDirectory(tempRoot)
            assertFalse(blocked.isValid)
            assertTrue(blocked.errorMessage!!.contains("Unsafe file"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun voiceStyleHelper_mapsStyleBoxAndFallbackPolicy() {
        val geminiPrompt = VoiceStyleHelper.buildGeminiStyleInstruction("soft, cheerful, calm", "Hello!")
        assertTrue(geminiPrompt.contains("soft, cheerful, calm"))
        assertTrue(geminiPrompt.contains("Hello!"))

        val calmParams = VoiceStyleHelper.toElevenLabsParams("calm, soft", 1.0f)
        val excitedParams = VoiceStyleHelper.toElevenLabsParams("cheerful, excited", 1.1f)
        assertTrue(excitedParams.style > calmParams.style)
        assertTrue(calmParams.stability > excitedParams.stability)

        val notice = VoiceFallbackPolicy.buildNotice(VoicePresets.geminiVoices.first(), "you're offline")
        assertTrue(notice.contains("Gemini TTS"))
        assertTrue(notice.contains("phone voice"))
        assertTrue(notice.contains("offline"))
    }

    @Test
    fun pcmAudioPlayer_computesRmsAndStripsWavHeaderForLipSync() {
        // Silence -> 0
        val silent = ByteArray(400)
        assertEquals(0f, PcmAudioPlayer.computeRms16(silent, 0, silent.size), 0.001f)

        // Sine wave -> positive lip-sync volume
        val floats = FloatArray(400) { i -> (0.5 * sin(i * 0.2)).toFloat() }
        val pcm = PcmAudioPlayer.floatSamplesToPcm16(floats)
        val rms = PcmAudioPlayer.computeRms16(pcm, 0, pcm.size)
        assertTrue("Expected audible RMS > 0.3, got $rms", rms > 0.3f)

        // WAV header extraction
        val wav = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(24000)
            putInt(48000)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
            put(pcm)
        }.array()
        val (payload, sr) = PcmAudioPlayer.extractWavPayloadIfPresent(wav, 16000)
        assertEquals(24000, sr)
        assertEquals(pcm.size, payload.size)
    }

    @Test
    fun aiKeyStore_encryptsAndDeletesElevenLabsKey() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = AiKeyStore(app, FakeCipher())
        store.deleteNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT)
        assertFalse(store.hasNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT))

        assertTrue(store.saveNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT, "el_secret_test_key"))
        assertTrue(store.hasNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT))
        assertEquals("el_secret_test_key", store.getNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT))

        val prefs = app.getSharedPreferences(AiKeyStore.PREFS_NAME, 0)
        val rawStored = prefs.all.values.joinToString()
        assertFalse(rawStored.contains("el_secret_test_key"))
        assertNotEquals("el_secret_test_key", rawStored)

        store.deleteNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT)
        assertFalse(store.hasNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT))
        assertNull(store.getNamedKey(OnlineTtsSynthesizer.ELEVEN_KEY_SLOT))
    }

    @Test
    fun voiceScreen_displaysAllTabsControlsKeysImportAndFallbackBanner() {
        var savedKey = ""
        var selectedVoice: VoiceProfile? = null
        var downloadMoreClicked = false
        var importFolderClicked = false

        composeRule.setContent {
            YunaTheme {
                YunaVoiceScreen(
                    voiceSettings = VoiceSettingsState(
                        lastFallbackNotice = "Gemini TTS voice unavailable (offline). Using phone voice.",
                        importErrorMessage = "Missing tokens.txt."
                    ),
                    onClose = {},
                    onSelectVoice = { selectedVoice = it },
                    onPreviewVoice = {},
                    onStopPreview = {},
                    onDeleteVoice = {},
                    onRestoreHiddenVoices = {},
                    onSelectPhoneEngine = {},
                    onDownloadMorePhoneVoices = { downloadMoreClicked = true },
                    onRefreshPhoneVoices = {},
                    onSpeedChange = {},
                    onPitchChange = {},
                    onStylePromptChange = {},
                    onSaveElevenLabsKey = { savedKey = it },
                    onDeleteElevenLabsKey = {},
                    onSaveCustomElevenVoice = { _, _ -> },
                    onImportPiperFolder = { importFolderClicked = true },
                    onImportPiperZip = {},
                    onDismissFallbackNotice = {},
                    sherpaBundled = false
                )
            }
        }
        composeRule.waitForIdle()

        // Fallback banner + sliders + style box
        composeRule.onNodeWithTag("voice_fallback_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_speed_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_pitch_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_style_input").performScrollTo().assertIsDisplayed()

        // Phone tab: download more button
        composeRule.onNodeWithTag("voice_download_more_button").performScrollTo().performClick()
        assertTrue(downloadMoreClicked)

        // Online tab: Gemini TTS + ElevenLabs encrypted key
        composeRule.onNodeWithTag("voice_tab_online").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kore").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_use_gemini:Kore").performScrollTo().performClick()
        assertEquals(VoiceSource.GEMINI_TTS, selectedVoice?.source)

        composeRule.onNodeWithTag("voice_eleven_key_input").performScrollTo().performTextInput("el_abc123")
        composeRule.onNodeWithTag("voice_eleven_save_key_button").performScrollTo().performClick()
        assertEquals("el_abc123", savedKey)

        // Offline tab: Piper import buttons + error banner
        composeRule.onNodeWithTag("voice_tab_downloaded").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_import_folder_button").performScrollTo().performClick()
        assertTrue(importFolderClicked)
        composeRule.onNodeWithTag("voice_import_zip_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_import_error").performScrollTo().assertIsDisplayed()
    }
}
