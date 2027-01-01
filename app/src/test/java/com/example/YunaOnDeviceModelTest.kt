package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.OnDeviceModelUtils
import com.example.model.AiFeatureCapability
import com.example.model.AiModelsState
import com.example.model.AiProvider
import com.example.model.AiProviderCapabilities
import com.example.model.AiTaskSlot
import com.example.model.OnDeviceModelState
import com.example.model.PendingOnlineSendPrompt
import com.example.ui.components.OnlineSendConfirmDialog
import com.example.ui.components.YunaAiModelsScreen
import com.example.ui.theme.YunaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.OnDeviceLiteRtRepository
import com.example.model.OnDeviceModelCatalog
import com.example.ui.components.YunaOnDeviceCatalogCard
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaOnDeviceModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onDeviceProvider_hasExpectedDefaultsAndNoCloudCapabilities() {
        val provider = AiProvider.ON_DEVICE
        assertTrue(provider.isOnDevice)
        assertFalse(provider.supportsListModels)
        assertFalse(provider.requiresCustomBaseUrl)
        assertEquals("", provider.defaultBaseUrl)
        assertTrue(
            AiProviderCapabilities.supportedCapabilities(provider, "gemma-3-1b.litertlm").isEmpty()
        )
        val unsupported = AiProviderCapabilities.unsupportedFor(
            provider,
            "gemma-3-1b.litertlm",
            listOf(AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH)
        )
        assertEquals(listOf(AiFeatureCapability.IMAGES, AiFeatureCapability.SEARCH), unsupported)
    }

    @Test
    fun effectiveModel_usesImportedFileNameWhenOnDeviceSelected() {
        val state = AiModelsState(
            quickProvider = AiProvider.ON_DEVICE,
            hardProvider = AiProvider.GEMINI,
            onDevice = OnDeviceModelState(
                fileName = "gemma3-1b-it-int4.litertlm",
                filePath = "/files/litertlm/gemma3-1b-it-int4.litertlm",
                fileSizeBytes = 550L * 1024L * 1024L
            )
        )
        assertEquals("gemma3-1b-it-int4.litertlm", state.effectiveModel(AiTaskSlot.QUICK_CHAT))
        assertEquals(AiProvider.GEMINI.defaultQuickModel, state.effectiveModel(AiTaskSlot.HARD_TASKS))
    }

    @Test
    fun validationHelpers_checkExtensionSanitizeAndStorageBuffer() {
        assertTrue(OnDeviceModelUtils.isValidModelFileName("gemma.litertlm"))
        assertTrue(OnDeviceModelUtils.isValidModelFileName("GEMMA.LITERTLM"))
        assertFalse(OnDeviceModelUtils.isValidModelFileName("model.onnx"))
        assertFalse(OnDeviceModelUtils.isValidModelFileName("model.bin"))

        assertEquals("my_model.litertlm", OnDeviceModelUtils.sanitizeFileName("../dir/my model.litertlm"))
        assertEquals("custom.litertlm", OnDeviceModelUtils.sanitizeFileName("custom"))

        assertTrue(OnDeviceModelUtils.hasEnoughStorage(500L * 1024 * 1024, 900L * 1024 * 1024))
        assertFalse(OnDeviceModelUtils.hasEnoughStorage(500L * 1024 * 1024, 550L * 1024 * 1024))

        assertEquals("512.0 MB", OnDeviceModelUtils.formatBytes(512L * 1024 * 1024))
        assertEquals("1.50 GB", OnDeviceModelUtils.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("0 MB", OnDeviceModelUtils.formatBytes(0L))
    }

    @Test
    fun aiModelsScreen_onDeviceTab_showsImportStorageProgressErrorAndHidesApiKey() {
        var importClicks = 0
        var deleteClicks = 0
        val state = AiModelsState(
            quickProvider = AiProvider.ON_DEVICE,
            hardProvider = AiProvider.GEMINI,
            onDevice = OnDeviceModelState(
                fileName = "gemma-3-1b.litertlm",
                filePath = "/tmp/gemma-3-1b.litertlm",
                fileSizeBytes = 640L * 1024 * 1024,
                freeStorageBytes = 4L * 1024 * 1024 * 1024,
                isCopying = true,
                copyProgress = 0.45f,
                statusMessage = "Copying model into app storage… 45%",
                errorMessage = "Sample error banner"
            )
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaAiModelsScreen(
                    aiModels = state,
                    onClose = {},
                    onSelectQuickProvider = {},
                    onSelectHardProvider = {},
                    onUpdateModelName = { _, _ -> },
                    onUpdateBaseUrl = { _, _ -> },
                    onSaveApiKey = { _, _ -> },
                    onDeleteApiKey = {},
                    onLoadModels = { _, _ -> },
                    onTestConnection = { _, _ -> },
                    onImportOnDeviceModel = { importClicks++ },
                    onDeleteOnDeviceModel = { deleteClicks++ },
                    initialSelectedProvider = AiProvider.ON_DEVICE
                )
            }
        }

        composeRule.onNodeWithTag("ai_ondevice_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_no_key_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_storage_info").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_progress_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_error_text").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_api_key_input").assertDoesNotExist()
        composeRule.onNodeWithTag("ai_load_models_button").assertDoesNotExist()
        composeRule.onNodeWithText("Model size: 640.0 MB", substring = true).assertExists()
        composeRule.onNodeWithText("Free storage: 4.00 GB", substring = true).assertExists()

        // While copying, import & delete are disabled
        composeRule.onNodeWithTag("ai_ondevice_import_button").performClick()
        composeRule.onNodeWithTag("ai_ondevice_delete_button").performClick()
        assertEquals(0, importClicks)
        assertEquals(0, deleteClicks)
    }

    @Test
    fun onlineSendConfirmDialog_triggersSendKeepLocalAndCancel() {
        var sentOnline = 0
        var keptLocal = 0
        var cancelled = 0

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                OnlineSendConfirmDialog(
                    prompt = PendingOnlineSendPrompt(
                        targetProvider = AiProvider.OPENAI,
                        targetModel = "gpt-4.1",
                        reasonLabel = "hard task",
                        pendingUserMessage = "Explain quantum tunneling",
                        canAnswerOnDevice = true
                    ),
                    onSendOnline = { sentOnline++ },
                    onKeepOnDevice = { keptLocal++ },
                    onCancel = { cancelled++ }
                )
            }
        }

        composeRule.onNodeWithTag("online_send_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("OpenAI", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("online_send_keep_local").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("online_send_confirm").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("online_send_cancel").assertIsDisplayed().performClick()

        assertEquals(1, keptLocal)
        assertEquals(1, sentOnline)
        assertEquals(1, cancelled)
    }

    @Test
    fun modelCatalog_containsVerifiedHttpsLitertlmEntries() {
        val models = OnDeviceModelCatalog.models
        assertTrue(models.size >= 8)
        assertEquals(models.size, models.map { it.id }.toSet().size)
        models.forEach { m ->
            assertTrue("Expected https URL for ${m.id}", m.downloadUrl.startsWith("https://"))
            assertTrue("Expected .litertlm file for ${m.id}", OnDeviceModelUtils.isValidModelFileName(m.fileName))
            assertTrue("Expected positive byte size for ${m.id}", m.sizeBytes > 1024L)
            assertTrue("Expected positive RAM for ${m.id}", m.recommendedRamGb >= 2)
        }
        val gated = models.firstOrNull { it.requiresToken }
        assertTrue("Expected gated Gemma 3 1B entry flagged requiresToken", gated != null)
        val freeModels = models.filterNot { it.requiresToken }
        assertTrue("Expected at least 8 ungated direct-install models", freeModels.size >= 8)
    }

    @Test
    fun onDeviceRepository_downloadsViaRedirectValidatesSavesAndDeletesOnPhoneStorage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = OnDeviceLiteRtRepository(context, allowInsecureLocalForTests = true)
        val payload = ByteArray(16 * 1024) { idx -> ((idx * 31) + 7).toByte() } // non-zero valid header & > 1KB

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port

        server.createContext("/resolve") { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:$port/cdn/model.litertlm")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/cdn/model.litertlm") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.createContext("/broken") { exchange ->
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.start()
        try {
            val progressMarks = mutableListOf<Float>()
            val result = repo.downloadModelFromUrl(
                downloadUrl = "http://127.0.0.1:$port/resolve",
                fileName = "test_android_model.litertlm",
                expectedSizeBytes = payload.size.toLong(),
                authToken = null
            ) { progress, _, _, _ ->
                progressMarks.add(progress)
            }
            assertTrue("Expected download success, got: ${result.exceptionOrNull()}", result.isSuccess)
            val installed = result.getOrThrow()
            assertEquals("test_android_model.litertlm", installed.fileName)
            assertEquals(payload.size.toLong(), installed.fileSizeBytes)
            assertTrue(File(installed.filePath).exists())
            assertTrue(repo.hasExistingModel(installed.filePath))
            assertTrue("Expected progress reaching 100%", progressMarks.any { it >= 0.99f })

            // Verify 401 failure returns clear HF token message and leaves no temp file
            val failRes = repo.downloadModelFromUrl(
                downloadUrl = "http://127.0.0.1:$port/broken",
                fileName = "gated_fail.litertlm",
                expectedSizeBytes = 2048L
            ) { _, _, _, _ -> }
            assertTrue(failRes.isFailure)
            assertTrue(failRes.exceptionOrNull()?.message?.contains("token", ignoreCase = true) == true)

            // Verify delete removes the file cleanly
            repo.deleteModel(installed.filePath)
            assertFalse(File(installed.filePath).exists())
            assertTrue(repo.modelsDir.listFiles()?.none { it.name.endsWith(".tmp") } == true)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun catalogCard_showsStorageCapacityPathAndTriggersInstall() {
        var clickedModelId: String? = null
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaOnDeviceCatalogCard(
                    onDevice = OnDeviceModelState(
                        freeStorageBytes = 10L * 1024L * 1024L * 1024L,
                        storageLocationPath = "/storage/emulated/0/Android/data/com.example/files/litertlm"
                    ),
                    onInstallModel = { id, _ -> clickedModelId = id },
                    onCancelDownload = {}
                )
            }
        }
        composeRule.onNodeWithTag("ai_ondevice_catalog_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_storage_path").assertIsDisplayed()
        composeRule.onNodeWithText("SmolLM2 135M Instruct", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("ondevice_catalog_install_smollm2_135m").assertIsDisplayed().performClick()
        assertEquals("smollm2_135m", clickedModelId)
    }

    @Test
    fun ramFitEvaluation_classifiesGreatTightLowAndUnknown() {
        assertEquals(OnDeviceModelUtils.RamFit.GREAT, OnDeviceModelUtils.evaluateRamFit(4, 8))
        assertEquals(OnDeviceModelUtils.RamFit.GREAT, OnDeviceModelUtils.evaluateRamFit(4, 4))
        assertEquals(OnDeviceModelUtils.RamFit.TIGHT, OnDeviceModelUtils.evaluateRamFit(6, 5))
        assertEquals(OnDeviceModelUtils.RamFit.LOW, OnDeviceModelUtils.evaluateRamFit(8, 4))
        assertEquals(OnDeviceModelUtils.RamFit.UNKNOWN, OnDeviceModelUtils.evaluateRamFit(4, 0))
    }

    @Test
    fun onDeviceRepository_resumesPartialDownloadViaHttpRange206AndDiscards(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = OnDeviceLiteRtRepository(context, allowInsecureLocalForTests = true)
        val payload = ByteArray(16 * 1024) { idx -> ((idx * 17) + 13).toByte() }
        val split = payload.size / 2
        val fileName = "resumable_test.litertlm"
        val partFile = File(repo.modelsDir, ".downloading_$fileName.part")
        partFile.writeBytes(payload.copyOfRange(0, split))

        var seenRangeHeader: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        server.createContext("/resumable.litertlm") { exchange ->
            seenRangeHeader = exchange.requestHeaders.getFirst("Range")
            val start = seenRangeHeader?.removePrefix("bytes=")?.substringBefore('-')?.toIntOrNull() ?: 0
            if (start > 0 && start < payload.size) {
                val slice = payload.copyOfRange(start, payload.size)
                exchange.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                exchange.sendResponseHeaders(206, slice.size.toLong())
                exchange.responseBody.use { it.write(slice) }
            } else {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }
        server.start()
        try {
            assertEquals(split.toLong(), repo.partialDownloadBytes(fileName))
            val res = repo.downloadModelFromUrl(
                downloadUrl = "http://127.0.0.1:$port/resumable.litertlm",
                fileName = fileName,
                expectedSizeBytes = payload.size.toLong(),
                resumeIfAvailable = true
            ) { _, _, _, _ -> }
            assertTrue("Expected resume success, got: ${res.exceptionOrNull()}", res.isSuccess)
            assertEquals("bytes=$split-", seenRangeHeader)
            val installed = res.getOrThrow()
            assertTrue(File(installed.filePath).readBytes().contentEquals(payload))
            assertEquals(0L, repo.partialDownloadBytes(fileName))

            // Verify discard removes a .part file
            val discardName = "discard_test.litertlm"
            val discardPart = File(repo.modelsDir, ".downloading_$discardName.part")
            discardPart.writeBytes(ByteArray(2048) { 9 })
            assertEquals(2048L, repo.partialDownloadBytes(discardName))
            repo.discardPartialDownload(discardName)
            assertEquals(0L, repo.partialDownloadBytes(discardName))
            assertFalse(discardPart.exists())

            repo.deleteModel(installed.filePath)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun catalogCard_showsRamBadgeWifiSwitchAndResumeDiscardControls() {
        var resumedModelId: String? = null
        var discardedModelId: String? = null
        var wifiToggledTo: Boolean? = null
        val targetModel = OnDeviceModelCatalog.models.first()

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaOnDeviceCatalogCard(
                    onDevice = OnDeviceModelState(
                        freeStorageBytes = 10L * 1024L * 1024L * 1024L,
                        deviceRamGb = 6,
                        wifiOnlyDownloads = true,
                        partialBytesByFileName = mapOf(targetModel.fileName to targetModel.sizeBytes / 2L)
                    ),
                    onInstallModel = { id, _ -> resumedModelId = id },
                    onDiscardPartialDownload = { id -> discardedModelId = id },
                    onToggleWifiOnlyDownloads = { enabled -> wifiToggledTo = enabled }
                )
            }
        }

        composeRule.onNodeWithTag("ai_ondevice_ram_info").assertIsDisplayed()
        composeRule.onNodeWithTag("ondevice_ram_fit_${targetModel.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_ondevice_wifi_only_switch").performClick()
        assertEquals(false, wifiToggledTo)

        composeRule.onNodeWithTag("ondevice_catalog_resume_${targetModel.id}").assertIsDisplayed().performClick()
        assertEquals(targetModel.id, resumedModelId)

        composeRule.onNodeWithTag("ondevice_catalog_discard_${targetModel.id}").assertIsDisplayed().performClick()
        assertEquals(targetModel.id, discardedModelId)
    }
}
