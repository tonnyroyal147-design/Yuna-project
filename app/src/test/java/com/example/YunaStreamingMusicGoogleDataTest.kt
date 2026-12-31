package com.example

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.WebSearchClient
import com.example.model.MusicGenre
import com.example.model.ParsedToolIntent
import com.example.model.YunaToolCommandParser
import com.example.viewmodel.YunaViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YunaStreamingMusicGoogleDataTest {

    @Test
    fun toolParser_parsesGoogleSearchAndMapsIntents() {
        val googleSearch = YunaToolCommandParser.parse("Google search latest Android news")
        assertTrue(googleSearch is ParsedToolIntent.GoogleSearch)
        assertEquals("latest Android news", (googleSearch as ParsedToolIntent.GoogleSearch).query)

        val googleMaps = YunaToolCommandParser.parse("Google maps Tokyo Station")
        assertTrue(googleMaps is ParsedToolIntent.GoogleMapsSearch)
        assertEquals("Tokyo Station", (googleMaps as ParsedToolIntent.GoogleMapsSearch).query)

        val mapsPlace = YunaToolCommandParser.parse("Find place Central Park")
        assertTrue(mapsPlace is ParsedToolIntent.GoogleMapsSearch)
        assertEquals("Central Park", (mapsPlace as ParsedToolIntent.GoogleMapsSearch).query)
    }

    @Test
    fun webSearchClient_parsesGoogleSuggestJson() {
        val client = WebSearchClient()
        val parsed = client.parseDuckDuckGoJson("{}", 5)
        assertNotNull(parsed)

        val ddgJson = """
            {
                "Heading": "Kotlin",
                "AbstractText": "Kotlin is a cross-platform, statically typed programming language.",
                "AbstractURL": "https://en.wikipedia.org/wiki/Kotlin_(programming_language)"
            }
        """.trimIndent()
        val ddgResults = client.parseDuckDuckGoJson(ddgJson, 5)
        assertEquals(1, ddgResults.size)
        assertEquals("Kotlin", ddgResults[0].title)
        assertTrue(ddgResults[0].url.contains("wikipedia"))
    }

    @Test
    fun streamingMode_togglesAndManagesState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        assertFalse(vm.uiState.value.showStreamingStudio)
        vm.setStreamingStudioVisible(true)
        assertTrue(vm.uiState.value.showStreamingStudio)

        // Start stream
        vm.startStreaming(
            rtmpUrl = "rtmp://live.twitch.tv/app",
            streamKey = "live_secret_key_123",
            resolution = "1080p 60fps",
            bitrate = 6000,
            mic = true,
            gameAudio = true
        )

        val streaming = vm.uiState.value.streaming
        assertTrue(streaming.isActive)
        assertEquals("1080p 60fps", streaming.resolution)
        assertEquals(6000, streaming.bitrateKbps)
        assertTrue(streaming.includeMic)
        assertTrue(streaming.includeGameAudio)

        // Stop stream
        vm.stopStreaming()
        assertFalse(vm.uiState.value.streaming.isActive)

        store.clear()
    }

    @Test
    fun musicStudio_genreSelectionAndPlayback() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        assertFalse(vm.uiState.value.showMusicStudio)
        vm.setMusicStudioVisible(true)
        assertTrue(vm.uiState.value.showMusicStudio)

        vm.selectMusicGenre(MusicGenre.SYNTHWAVE)
        assertEquals(MusicGenre.SYNTHWAVE, vm.uiState.value.musicStudio.genre)
        assertEquals(118, vm.uiState.value.musicStudio.tempoBpm)

        vm.generateAiMusicTheme("epic battle against a pixel dragon")
        assertEquals("epic battle against a pixel dragon", vm.uiState.value.musicStudio.generatedPrompt)

        // Play and stop synthesizer
        vm.playMusic()
        assertTrue(vm.uiState.value.musicStudio.isPlaying)

        vm.stopMusic()
        assertFalse(vm.uiState.value.musicStudio.isPlaying)

        store.clear()
    }

    @Test
    fun streamingOverlay_alertsCoachTipsAndMicToggle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        vm.toggleStreamingOverlay(false)
        assertFalse(vm.uiState.value.streaming.isOverlayEnabled)
        vm.toggleStreamingOverlay(true)
        assertTrue(vm.uiState.value.streaming.isOverlayEnabled)

        vm.toggleGameCoachTips(false)
        assertFalse(vm.uiState.value.streaming.enableGameCoachTips)
        vm.toggleGameCoachTips(true)
        assertTrue(vm.uiState.value.streaming.enableGameCoachTips)

        val initialTip = vm.uiState.value.streaming.latestCoachTip
        vm.requestNextCoachTip()
        assertTrue(vm.uiState.value.streaming.latestCoachTip != initialTip)

        vm.triggerTestStreamAlert()
        assertNotNull(vm.uiState.value.streaming.activeAlert)
        assertTrue(vm.uiState.value.streaming.recentAlerts.isNotEmpty())
        vm.dismissStreamAlert()
        assertEquals(null, vm.uiState.value.streaming.activeAlert)

        val initialMic = vm.uiState.value.streaming.includeMic
        vm.toggleStreamingMic()
        assertEquals(!initialMic, vm.uiState.value.streaming.includeMic)

        store.clear()
    }

    @Test
    fun adaptiveMusic_switchesMoodAndVolumeOnStreamState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        vm.setMusicVolume(0.45f)
        assertEquals(0.45f, vm.uiState.value.musicStudio.masterVolume, 0.01f)

        vm.toggleAdaptiveMusic(true)
        assertTrue(vm.uiState.value.musicStudio.isAdaptiveEnabled)
        assertEquals(MusicGenre.LOFI, vm.uiState.value.musicStudio.genre)

        vm.startStreaming("rtmp://live.twitch.tv/app", "key", "1080p 60fps", 4500, true, true)
        assertEquals(MusicGenre.SYNTHWAVE, vm.uiState.value.musicStudio.genre)
        assertEquals(122, vm.uiState.value.musicStudio.tempoBpm)

        vm.stopStreaming()
        assertEquals(MusicGenre.LOFI, vm.uiState.value.musicStudio.genre)

        vm.stopMusic()
        store.clear()
    }

    @Test
    fun liveCamera_preservesContinuousAwarenessStateAcrossCameraFrameUpdates() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        vm.toggleContinuousCameraAwareness(true)
        vm.toggleProactiveVoiceCommentary(false)
        assertTrue(vm.uiState.value.liveCamera.continuousAwarenessEnabled)
        assertFalse(vm.uiState.value.liveCamera.proactiveVoiceCommentaryEnabled)

        vm.startLiveCamera(com.example.model.CameraLensFacing.BACK)
        assertTrue(vm.uiState.value.liveCamera.isActive)
        assertTrue(vm.uiState.value.liveCamera.continuousAwarenessEnabled)
        assertFalse(vm.uiState.value.liveCamera.proactiveVoiceCommentaryEnabled)

        vm.stopLiveCamera()
        assertFalse(vm.uiState.value.liveCamera.isActive)
        assertTrue(vm.uiState.value.liveCamera.continuousAwarenessEnabled)

        store.clear()
    }
}
