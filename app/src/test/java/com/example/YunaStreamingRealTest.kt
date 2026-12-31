package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.model.StreamCaptureSource
import com.example.model.StreamOrientationMode
import com.example.model.StreamSocialPlatform
import com.example.model.StreamVideoDimensions
import com.example.model.StreamingState
import com.example.streaming.Amf0Codec
import com.example.streaming.FlvMuxer
import com.example.streaming.RtmpUrlParser
import com.example.streaming.TwitchIrcChatClient
import com.example.ui.components.YunaStreamingStudioSheet
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-mdpi")
class YunaStreamingRealTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rtmpUrlParser_parsesAllSocialUrlsAndRejectsInvalidInputs() {
        val yt = RtmpUrlParser.parse(StreamSocialPlatform.YOUTUBE.defaultRtmpUrl, "abcd-1234-efgh").getOrThrow()
        assertTrue(yt.useTls)
        assertEquals("a.rtmp.youtube.com", yt.host)
        assertEquals(443, yt.port)
        assertEquals("live2", yt.app)
        assertEquals("abcd-1234-efgh", yt.streamName)

        val fb = RtmpUrlParser.parse(StreamSocialPlatform.FACEBOOK.defaultRtmpUrl, "FB-KEY-999").getOrThrow()
        assertTrue(fb.useTls)
        assertEquals("live-api-s.facebook.com", fb.host)
        assertEquals(443, fb.port)
        assertEquals("rtmp", fb.app)
        assertEquals("FB-KEY-999", fb.streamName)

        val ig = RtmpUrlParser.parse(StreamSocialPlatform.INSTAGRAM.defaultRtmpUrl, "18001234?s_sw=0").getOrThrow()
        assertTrue(ig.useTls)
        assertEquals("live-upload.instagram.com", ig.host)
        assertEquals("rtmp", ig.app)
        assertEquals("18001234?s_sw=0", ig.streamName)

        val customFull = RtmpUrlParser.parse("rtmp://192.168.1.50:1936/live/my-stream", "").getOrThrow()
        assertFalse(customFull.useTls)
        assertEquals("192.168.1.50", customFull.host)
        assertEquals(1936, customFull.port)
        assertEquals("live", customFull.app)
        assertEquals("my-stream", customFull.streamName)

        assertTrue(RtmpUrlParser.parse("https://youtube.com/live", "key").isFailure)
        assertTrue(RtmpUrlParser.parse("rtmps://a.rtmp.youtube.com/live2/", "").isFailure)
    }

    @Test
    fun amf0Codec_encodesAndDecodesCommandsAndEcmaMetadata() {
        val connectCmd = Amf0Codec.encodeCommand(
            "connect",
            1.0,
            linkedMapOf(
                "app" to "live2",
                "tcUrl" to "rtmps://a.rtmp.youtube.com/live2"
            )
        )
        val decodedCmd = Amf0Codec.decodeAll(connectCmd)
        assertEquals("connect", decodedCmd[0])
        assertEquals(1.0, decodedCmd[1] as Double, 0.001)
        @Suppress("UNCHECKED_CAST")
        val obj = decodedCmd[2] as Map<String, Any?>
        assertEquals("live2", obj["app"])

        val meta = Amf0Codec.encodeMetadata(
            linkedMapOf(
                "width" to 1280.0,
                "height" to 720.0,
                "videodatarate" to 3500.0
            )
        )
        val decodedMeta = Amf0Codec.decodeAll(meta)
        assertEquals("@setDataFrame", decodedMeta[0])
        assertEquals("onMetaData", decodedMeta[1])
        @Suppress("UNCHECKED_CAST")
        val metaMap = decodedMeta[2] as Map<String, Any?>
        assertEquals(1280.0, metaMap["width"] as Double, 0.01)
        assertEquals(720.0, metaMap["height"] as Double, 0.01)
    }

    @Test
    fun flvMuxer_buildsValidAvcSequenceHeaderAndLengthPrefixedFrame() {
        val fakeSps = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x67, 0x42, 0x00.toByte(), 0x1F, 0x99.toByte())
        val fakePps = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())

        val seqSplit = FlvMuxer.buildAvcSequenceHeader(fakeSps, fakePps)
        assertNotNull(seqSplit)
        assertEquals(0x17, seqSplit!![0].toInt() and 0xFF)
        assertEquals(0x00, seqSplit[1].toInt() and 0xFF)
        assertEquals(0x01, seqSplit[5].toInt() and 0xFF)
        assertEquals(0x42, seqSplit[6].toInt() and 0xFF)

        val seqCombined = FlvMuxer.buildAvcSequenceHeader(fakeSps + fakePps, null)
        assertNotNull(seqCombined)
        assertEquals(seqSplit.size, seqCombined!!.size)

        val idrAnnexB = byteArrayOf(0x00, 0x00, 0x01, 0x65, 0x11, 0x22, 0x33)
        val avcTag = FlvMuxer.buildAvcFrameTag(fakeSps + fakePps + idrAnnexB, isKeyFrame = true)
        assertNotNull(avcTag)
        // Video header (5 bytes) + 4 byte NALU length (4) + 4 byte IDR payload = 13 bytes
        assertEquals(13, avcTag!!.size)
        assertEquals(0x17, avcTag[0].toInt() and 0xFF)
        assertEquals(0x01, avcTag[1].toInt() and 0xFF)
        assertEquals(4, avcTag[8].toInt() and 0xFF)
        assertEquals(0x65, avcTag[9].toInt() and 0xFF)

        val aacSeq = FlvMuxer.buildAacSequenceHeader(byteArrayOf(0x12, 0x10))
        assertEquals(4, aacSeq.size)
        assertEquals(0xAF, aacSeq[0].toInt() and 0xFF)
        assertEquals(0x00, aacSeq[1].toInt() and 0xFF)
    }

    @Test
    fun streamVideoDimensions_resolvesLandscapeAndPortraitWithMacroblockAlignment() {
        val yt720 = StreamVideoDimensions.resolve("720p 60fps", StreamOrientationMode.LANDSCAPE_16_9)
        assertEquals(1280, yt720.width)
        assertEquals(720, yt720.height)
        assertEquals(60, yt720.fps)

        val tiktokPortrait = StreamVideoDimensions.resolve("1080p 60fps", StreamOrientationMode.PORTRAIT_9_16)
        assertEquals(1088, tiktokPortrait.width) // aligned to 16px macroblocks
        assertEquals(1920, tiktokPortrait.height)
        assertEquals(0, tiktokPortrait.width % 16)
        assertEquals(0, tiktokPortrait.height % 16)
        assertEquals(60, tiktokPortrait.fps)
    }

    @Test
    fun twitchIrcClient_parsesTagsDisplayNameAndSanitizesChannels() {
        assertEquals("ninja", TwitchIrcChatClient.sanitizeChannel("https://www.twitch.tv/Ninja?ref=mobile"))
        assertEquals("shroud", TwitchIrcChatClient.sanitizeChannel("@Shroud"))

        val parsed = TwitchIrcChatClient.parseIrcLine(
            "@badge-info=;badges=broadcaster/1;display-name=YunaStreamer;mod=0 :yunastreamer!yunastreamer@yunastreamer.tmi.twitch.tv PRIVMSG #yunastreamer :Does 9:16 vertical mode work on TikTok?"
        )
        assertNotNull(parsed)
        assertEquals("YunaStreamer", parsed!!.sender)
        assertEquals("Does 9:16 vertical mode work on TikTok?", parsed.text)
        assertTrue(parsed.isQuestion)

        assertNull(TwitchIrcChatClient.parseIrcLine("PING :tmi.twitch.tv"))
    }

    @Test
    fun viewModel_multiSocialSimulcastBuildsTargetsAndHasNoFakeChat() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]

        // Select TikTok (auto vertical) and toggle YouTube on as well for simultaneous simulcast
        vm.selectStreamPlatform(StreamSocialPlatform.TIKTOK)
        assertEquals(StreamSocialPlatform.TIKTOK, vm.uiState.value.streaming.selectedPlatform)
        assertEquals(StreamOrientationMode.PORTRAIT_9_16, vm.uiState.value.streaming.orientationMode)
        vm.saveStreamDestinationConfig(StreamSocialPlatform.TIKTOK, StreamSocialPlatform.TIKTOK.defaultRtmpUrl, "tt-key-111")
        vm.toggleStreamDestination(StreamSocialPlatform.TIKTOK, true)

        vm.toggleStreamDestination(StreamSocialPlatform.YOUTUBE, true)
        vm.saveStreamDestinationConfig(StreamSocialPlatform.YOUTUBE, StreamSocialPlatform.YOUTUBE.defaultRtmpUrl, "yt-key-222")

        val targets = vm.buildSimulcastTargets(StreamSocialPlatform.TIKTOK, StreamSocialPlatform.TIKTOK.defaultRtmpUrl, "")
        assertEquals(2, targets.size)
        assertTrue(targets.any { it.platform == StreamSocialPlatform.YOUTUBE && it.streamKey == "yt-key-222" })
        assertTrue(targets.any { it.platform == StreamSocialPlatform.TIKTOK && it.streamKey == "tt-key-111" })

        // Verify startStreaming does NOT inject fake GamerPro99 / 142-viewer data
        vm.startStreaming("rtmps://a.rtmp.youtube.com/live2/", "yt-key-222", "720p 30fps", 3500, mic = true, gameAudio = true)
        val activeState = vm.uiState.value.streaming
        assertTrue(activeState.isActive)
        assertEquals(0, activeState.viewersCount)
        assertTrue(activeState.chatFeed.none { it.sender == "GamerPro99" || it.sender == "PixelQueen" })

        vm.stopStreaming()
        store.clear()
    }

    @Test
    fun streamingStudioSheet_rendersSocialPlatformsSourceOrientationAndFiresActions() {
        var selectedPlatform: StreamSocialPlatform? = null
        var testedPlatform: StreamSocialPlatform? = null
        var selectedSource: StreamCaptureSource? = null
        var selectedOrientation: StreamOrientationMode? = null
        var launchedAppPlatform: StreamSocialPlatform? = null
        var startedStreamUrl: String? = null
        var startedStreamKey: String? = null

        composeRule.setContent {
            YunaTheme {
                YunaStreamingStudioSheet(
                    state = StreamingState(),
                    onSelectPlatform = { selectedPlatform = it },
                    onTestDestination = { p, _, _ -> testedPlatform = p },
                    onSelectCaptureSource = { selectedSource = it },
                    onSelectOrientation = { selectedOrientation = it },
                    onOpenSocialLiveApp = { launchedAppPlatform = it },
                    onStartStream = { url, key, _, _, _, _ ->
                        startedStreamUrl = url
                        startedStreamKey = key
                    },
                    onStopStream = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stream_platform_tiktok")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(StreamSocialPlatform.TIKTOK, selectedPlatform)

        composeRule.onNodeWithTag("stream_source_camera_front")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(StreamCaptureSource.CAMERA_FRONT, selectedSource)

        composeRule.onNodeWithTag("stream_orientation_portrait")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(StreamOrientationMode.PORTRAIT_9_16, selectedOrientation)

        composeRule.onNodeWithTag("btn_test_rtmp")
            .performScrollTo()
            .performClick()
        assertEquals(StreamSocialPlatform.YOUTUBE, testedPlatform)

        composeRule.onNodeWithTag("btn_open_social_app")
            .performScrollTo()
            .performClick()
        assertEquals(StreamSocialPlatform.YOUTUBE, launchedAppPlatform)

        composeRule.onNodeWithTag("stream_key_input")
            .performScrollTo()
            .performTextInput("live-secret-987")

        composeRule.onNodeWithTag("start_stream_button")
            .performScrollTo()
            .performClick()
        assertEquals(StreamSocialPlatform.YOUTUBE.defaultRtmpUrl, startedStreamUrl)
        assertEquals("live-secret-987", startedStreamKey)
    }
}
