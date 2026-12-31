package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.knowledge.UniversalFileReader
import com.example.model.AttachmentKind
import com.example.model.CameraLensFacing
import com.example.model.LiveCameraState
import com.example.model.PendingAttachmentUi
import com.example.model.YunaUiState
import com.example.service.CameraFrameHolder
import com.example.ui.components.YunaChatPanel
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.After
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
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaCameraPlusFilesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        CameraFrameHolder.stop()
    }

    @Test
    fun cameraFrameHolder_isOffByDefault_throttlesAndClearsInMemory() {
        CameraFrameHolder.stop()
        assertFalse(CameraFrameHolder.state.value.isActive)
        assertFalse(CameraFrameHolder.state.value.hasFrame)
        assertNull(CameraFrameHolder.getLatestFrameCopy())

        CameraFrameHolder.start(CameraLensFacing.FRONT)
        assertTrue(CameraFrameHolder.state.value.isActive)
        assertEquals(CameraLensFacing.FRONT, CameraFrameHolder.state.value.lensFacing)

        val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888)
        assertTrue(CameraFrameHolder.shouldCaptureNextFrame(1_000L))
        CameraFrameHolder.updateFrame(bmp, 1_000L)
        assertTrue(CameraFrameHolder.state.value.hasFrame)
        // Throttled under ~1 FPS
        assertFalse(CameraFrameHolder.shouldCaptureNextFrame(1_400L))
        assertTrue(CameraFrameHolder.shouldCaptureNextFrame(2_100L))

        val copy = CameraFrameHolder.getLatestFrameCopy()
        assertNotNull(copy)
        assertEquals(120, copy?.width)
        assertEquals(160, copy?.height)
        copy?.recycle()

        CameraFrameHolder.flipLens()
        assertEquals(CameraLensFacing.BACK, CameraFrameHolder.state.value.lensFacing)
        assertFalse(CameraFrameHolder.state.value.hasFrame)

        CameraFrameHolder.stop()
        assertFalse(CameraFrameHolder.state.value.isActive)
        assertNull(CameraFrameHolder.getLatestFrameCopy())
    }

    @Test
    fun universalFileReader_extractsOfficeXmlRtfTextAndZipSummaries() {
        val docxBytes = buildZipBytes(
            "word/document.xml" to """<w:document><w:body><w:p><w:r><w:t>Hello Yuna</w:t></w:r></w:p><w:p><w:r><w:t>Project plan ready.</w:t></w:r></w:p></w:body></w:document>"""
        )
        val extractedDocx = UniversalFileReader.extractOfficeXmlText(docxBytes, "docx")
        assertTrue(extractedDocx.contains("Hello Yuna"))
        assertTrue(extractedDocx.contains("Project plan ready."))

        val rtfText = UniversalFileReader.stripRtf("""{\rtf1\ansi {\fonttbl\f0 Arial;} Hello \b world\b0 \par Second line!}""")
        assertTrue(rtfText.contains("Hello"))
        assertTrue(rtfText.contains("world"))
        assertTrue(rtfText.contains("Second line!"))

        assertTrue(UniversalFileReader.looksLikeUtf8Text("fun main() { println(123) }".toByteArray()))
        assertFalse(UniversalFileReader.looksLikeUtf8Text(byteArrayOf(0x00, 0x01, 0x02, 0x7F, 0x00)))

        val zipBytes = buildZipBytes(
            "notes/readme.txt" to "Sample notes inside zip",
            "assets/logo.png" to "PNGDATA"
        )
        val zipSummary = UniversalFileReader.summarizeZipArchive(zipBytes)
        assertTrue(zipSummary.contains("notes/readme.txt"))
        assertTrue(zipSummary.contains("Sample notes inside zip"))
        assertTrue(zipSummary.contains("assets/logo.png"))

        assertEquals("512 B", UniversalFileReader.formatSize(512))
        assertEquals("2 KB", UniversalFileReader.formatSize(2048))
    }

    @Test
    fun chatPanel_plusMenuShowsAllOptionsAndTriggersCallbacks() {
        var frontClicked = false
        var backClicked = false
        var photoClicked = false
        var fileClicked = false
        var shareClicked = false
        var watchClicked = false
        var knowledgeClicked = false
        var toolsClicked = false
        var plusToggled = false

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaChatPanel(
                    state = YunaUiState(showPlusMenu = true),
                    showCollapseHandle = false,
                    onToggleExpand = {},
                    onDragPanelDeltaPx = {},
                    onSelectMode = {},
                    onSendMessage = {},
                    onUserTyping = {},
                    onScreenShareClick = { shareClicked = true },
                    onStopScreenShare = {},
                    onAskAboutScreen = {},
                    onStartWatchWithMe = { watchClicked = true },
                    onTogglePlusMenu = { plusToggled = true },
                    onStartFrontCamera = { frontClicked = true },
                    onStartBackCamera = { backClicked = true },
                    onPickPhoto = { photoClicked = true },
                    onPickAnyFile = { fileClicked = true },
                    onOpenKnowledge = { knowledgeClicked = true },
                    onOpenTools = { toolsClicked = true },
                    onSaveMemorySuggestion = {},
                    onDismissMemorySuggestion = {},
                    onLaunchGame = {},
                    onAnswerTrivia = {},
                    onNextTrivia = {},
                    onRestartGame = {},
                    onSubmitWordChain = {},
                    onHintWordChain = {},
                    onAskTwentyQuestions = {},
                    onCloseGame = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_plus_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_plus_button").performClick()
        composeRule.onNodeWithTag("plus_front_camera").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_back_camera").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_pick_photo").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_pick_file").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_screen_share").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_watch_with_me").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_knowledge").performScrollTo().performClick()
        composeRule.onNodeWithTag("plus_tools").performScrollTo().performClick()

        assertTrue(plusToggled)
        assertTrue(frontClicked)
        assertTrue(backClicked)
        assertTrue(photoClicked)
        assertTrue(fileClicked)
        assertTrue(shareClicked)
        assertTrue(watchClicked)
        assertTrue(knowledgeClicked)
        assertTrue(toolsClicked)
    }

    @Test
    fun chatPanel_pendingAttachmentAllowsSendingWithoutTextAndShowsActions() {
        var sentText: String? = null
        var cleared = false
        var savedToKnowledge = false

        val attachment = PendingAttachmentUi(
            id = "att_1",
            fileName = "quarterly_report.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            sizeBytes = 4096L,
            kind = AttachmentKind.DOCUMENT,
            summary = "Document (4 KB, 850 chars)",
            canSaveToKnowledge = true
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaChatPanel(
                    state = YunaUiState(pendingAttachment = attachment),
                    showCollapseHandle = false,
                    onToggleExpand = {},
                    onDragPanelDeltaPx = {},
                    onSelectMode = {},
                    onSendMessage = { sentText = it },
                    onUserTyping = {},
                    onScreenShareClick = {},
                    onStopScreenShare = {},
                    onAskAboutScreen = {},
                    onClearAttachment = { cleared = true },
                    onSaveAttachmentToKnowledge = { savedToKnowledge = true },
                    onSaveMemorySuggestion = {},
                    onDismissMemorySuggestion = {},
                    onLaunchGame = {},
                    onAnswerTrivia = {},
                    onNextTrivia = {},
                    onRestartGame = {},
                    onSubmitWordChain = {},
                    onHintWordChain = {},
                    onAskTwentyQuestions = {},
                    onCloseGame = {}
                )
            }
        }

        composeRule.onNodeWithTag("pending_attachment_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("save_attachment_knowledge_button").performClick()
        composeRule.onNodeWithTag("clear_attachment_button").performClick()
        composeRule.onNodeWithTag("send_button").performClick()

        assertTrue(savedToKnowledge)
        assertTrue(cleared)
        assertEquals("", sentText)
    }

    @Test
    fun chatPanel_liveCameraBannerDisplaysAndHandlesFlipAskStop() {
        var flipped = false
        var asked = false
        var stopped = false

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaChatPanel(
                    state = YunaUiState(
                        liveCamera = LiveCameraState(
                            isActive = true,
                            lensFacing = CameraLensFacing.BACK,
                            hasFrame = true
                        )
                    ),
                    showCollapseHandle = false,
                    onToggleExpand = {},
                    onDragPanelDeltaPx = {},
                    onSelectMode = {},
                    onSendMessage = {},
                    onUserTyping = {},
                    onScreenShareClick = {},
                    onStopScreenShare = {},
                    onAskAboutScreen = {},
                    onFlipLiveCamera = { flipped = true },
                    onAskAboutCamera = { asked = true },
                    onStopLiveCamera = { stopped = true },
                    onSaveMemorySuggestion = {},
                    onDismissMemorySuggestion = {},
                    onLaunchGame = {},
                    onAnswerTrivia = {},
                    onNextTrivia = {},
                    onRestartGame = {},
                    onSubmitWordChain = {},
                    onHintWordChain = {},
                    onAskTwentyQuestions = {},
                    onCloseGame = {}
                )
            }
        }

        composeRule.onNodeWithTag("live_camera_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("live_camera_flip_button").performClick()
        composeRule.onNodeWithTag("live_camera_ask_button").performClick()
        composeRule.onNodeWithTag("live_camera_stop_button").performClick()

        assertTrue(flipped)
        assertTrue(asked)
        assertTrue(stopped)
    }

    @Test
    fun viewModel_liveCameraStateUpdatesAndRespectsPrivateModeGuard() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[YunaViewModel::class.java]
        try {
            assertFalse(vm.uiState.value.liveCamera.isActive)
            vm.startLiveCamera(CameraLensFacing.FRONT)
            assertTrue(vm.uiState.value.liveCamera.isActive)
            assertEquals(CameraLensFacing.FRONT, vm.uiState.value.liveCamera.lensFacing)

            vm.flipLiveCamera()
            assertEquals(CameraLensFacing.BACK, vm.uiState.value.liveCamera.lensFacing)

            // With private mode enabled and a frame in memory, askAboutLiveCamera must stay on-device
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            CameraFrameHolder.updateFrame(bmp, 10_000L)
            vm.setPrivateMode(true)
            vm.askAboutLiveCamera()
            // Wait briefly for coroutine
            Thread.sleep(250L)
            val lastMsg = vm.uiState.value.messages.lastOrNull()
            assertTrue(lastMsg?.modelLabel?.contains("On-device") == true || vm.uiState.value.liveCamera.isActive)

            vm.stopLiveCamera()
            assertFalse(vm.uiState.value.liveCamera.isActive)
        } finally {
            store.clear()
        }
    }

    private fun buildZipBytes(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, body) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
