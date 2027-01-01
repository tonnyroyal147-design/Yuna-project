package com.example.viewmodel

import android.net.Uri
import com.example.data.OnDeviceLiteRtRepository
import com.example.data.OnDeviceModelUtils
import com.example.model.ActionLogSanitizer
import com.example.model.AiUrlValidator
import com.example.model.OnDeviceModelCatalog
import com.example.model.OnDeviceModelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates all on-device LiteRT-LM (.litertlm) model lifecycle operations outside
 * YunaViewModel: RAM detection, Wi-Fi-only download guard, resumable HTTP Range downloads,
 * pause/discard, file import, test loading, idle unload, and deletion.
 */
class OnDeviceModelCoordinator(
    private val repo: OnDeviceLiteRtRepository,
    private val scope: CoroutineScope,
    private val getState: () -> OnDeviceModelState,
    private val updateState: ((OnDeviceModelState) -> OnDeviceModelState) -> Unit,
    private val persistMeta: () -> Unit,
    private val showSnack: (String) -> Unit,
    private val isOnline: () -> Boolean,
    private val idleTimeoutMsProvider: () -> Long
) {
    private var downloadJob: Job? = null
    private var idleUnloadJob: Job? = null

    private fun catalogFileNames(): List<String> = OnDeviceModelCatalog.models.map { it.fileName }

    fun syncInitialState(stored: OnDeviceModelState): OnDeviceModelState {
        val exists = repo.hasExistingModel(stored.filePath)
        return stored.copy(
            fileName = if (exists) stored.fileName else "",
            filePath = if (exists) stored.filePath else "",
            fileSizeBytes = if (exists) File(stored.filePath).length() else 0L,
            freeStorageBytes = repo.freeStorageBytes(),
            storageLocationPath = repo.storageDisplayPath(),
            deviceRamGb = repo.deviceRamGb(),
            partialBytesByFileName = repo.listPartialDownloads(catalogFileNames()),
            isLoaded = exists && repo.isModelLoaded(stored.filePath)
        )
    }

    fun refreshMetadata() {
        updateState {
            it.copy(
                freeStorageBytes = repo.freeStorageBytes(),
                storageLocationPath = repo.storageDisplayPath(),
                deviceRamGb = repo.deviceRamGb(),
                partialBytesByFileName = repo.listPartialDownloads(catalogFileNames())
            )
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        updateState { it.copy(wifiOnlyDownloads = enabled) }
        persistMeta()
    }

    fun importFromUri(uri: Uri) {
        scope.launch {
            updateState {
                it.copy(
                    isCopying = true,
                    copyProgress = 0f,
                    errorMessage = null,
                    statusMessage = "Checking .litertlm file…",
                    isLoaded = false,
                    freeStorageBytes = repo.freeStorageBytes(),
                    storageLocationPath = repo.storageDisplayPath(),
                    deviceRamGb = repo.deviceRamGb()
                )
            }
            val result = repo.importModelFromUri(uri) { progress, label ->
                updateState { it.copy(copyProgress = progress, statusMessage = label) }
            }
            result.fold(
                onSuccess = { imported ->
                    updateState {
                        it.copy(
                            fileName = imported.fileName,
                            filePath = imported.filePath,
                            fileSizeBytes = imported.fileSizeBytes,
                            freeStorageBytes = imported.freeStorageBytes,
                            storageLocationPath = repo.storageDisplayPath(),
                            partialBytesByFileName = repo.listPartialDownloads(catalogFileNames()),
                            isCopying = false,
                            copyProgress = 1f,
                            isLoaded = false,
                            errorMessage = null,
                            statusMessage = "Imported ${imported.fileName} (${OnDeviceModelUtils.formatBytes(imported.fileSizeBytes)})."
                        )
                    }
                    persistMeta()
                    showSnack("On-device model imported!")
                },
                onFailure = { err ->
                    updateState {
                        it.copy(
                            isCopying = false,
                            copyProgress = 0f,
                            errorMessage = err.message ?: "Couldn't import that .litertlm file.",
                            statusMessage = null,
                            freeStorageBytes = repo.freeStorageBytes()
                        )
                    }
                }
            )
        }
    }

    fun downloadCatalogModel(
        modelId: String,
        hfToken: String? = null,
        allowMeteredOnce: Boolean = false
    ) {
        val entry = OnDeviceModelCatalog.findById(modelId) ?: return
        val current = getState()
        if (current.isBusyTransfer) {
            showSnack("Another model transfer is already in progress.")
            return
        }
        if (!isOnline()) {
            updateState {
                it.copy(
                    errorMessage = "Device appears offline — connect to Wi-Fi or mobile data to download ${entry.displayName}.",
                    freeStorageBytes = repo.freeStorageBytes(),
                    storageLocationPath = repo.storageDisplayPath(),
                    partialBytesByFileName = repo.listPartialDownloads(catalogFileNames())
                )
            }
            return
        }
        if (current.wifiOnlyDownloads && !allowMeteredOnce && !repo.isUnmeteredWifi()) {
            updateState {
                it.copy(
                    errorMessage = "Wi-Fi only downloads is on. Connect to Wi-Fi or turn off Wi-Fi only downloads to use mobile data for ${entry.displayName} (${OnDeviceModelUtils.formatBytes(entry.sizeBytes)}).",
                    statusMessage = null,
                    freeStorageBytes = repo.freeStorageBytes(),
                    storageLocationPath = repo.storageDisplayPath()
                )
            }
            return
        }

        downloadJob?.cancel()
        idleUnloadJob?.cancel()
        val existingPart = repo.partialDownloadBytes(entry.fileName)
        downloadJob = scope.launch {
            updateState {
                it.copy(
                    isDownloading = true,
                    isCopying = false,
                    activeDownloadModelId = entry.id,
                    downloadBytesReceived = existingPart,
                    downloadBytesTotal = entry.sizeBytes,
                    copyProgress = if (entry.sizeBytes > 0L) (existingPart.toFloat() / entry.sizeBytes.toFloat()).coerceIn(0f, 1f) else 0f,
                    isLoaded = false,
                    errorMessage = null,
                    statusMessage = if (existingPart > 0L) {
                        "Resuming ${entry.displayName} from ${OnDeviceModelUtils.formatBytes(existingPart)}…"
                    } else {
                        "Connecting to download ${entry.displayName}…"
                    },
                    freeStorageBytes = repo.freeStorageBytes(),
                    storageLocationPath = repo.storageDisplayPath(),
                    deviceRamGb = repo.deviceRamGb()
                )
            }
            val result = repo.downloadModelFromUrl(
                downloadUrl = entry.downloadUrl,
                fileName = entry.fileName,
                expectedSizeBytes = entry.sizeBytes,
                authToken = hfToken,
                resumeIfAvailable = true
            ) { progress, received, total, label ->
                updateState {
                    it.copy(
                        copyProgress = progress,
                        downloadBytesReceived = received,
                        downloadBytesTotal = total,
                        statusMessage = label
                    )
                }
            }
            result.fold(
                onSuccess = { installed ->
                    updateState {
                        it.copy(
                            fileName = installed.fileName,
                            filePath = installed.filePath,
                            fileSizeBytes = installed.fileSizeBytes,
                            freeStorageBytes = installed.freeStorageBytes,
                            storageLocationPath = repo.storageDisplayPath(),
                            partialBytesByFileName = repo.listPartialDownloads(catalogFileNames()),
                            isDownloading = false,
                            activeDownloadModelId = null,
                            downloadBytesReceived = installed.fileSizeBytes,
                            downloadBytesTotal = installed.fileSizeBytes,
                            copyProgress = 1f,
                            isLoaded = false,
                            errorMessage = null,
                            statusMessage = "Installed ${entry.displayName} (${OnDeviceModelUtils.formatBytes(installed.fileSizeBytes)}) on phone storage."
                        )
                    }
                    persistMeta()
                    showSnack("${entry.displayName} saved to phone storage!")
                },
                onFailure = { err ->
                    val safeMsg = ActionLogSanitizer.sanitize(
                        AiUrlValidator.sanitizeErrorText(err.message, hfToken)
                    )
                    updateState {
                        it.copy(
                            isDownloading = false,
                            activeDownloadModelId = null,
                            copyProgress = 0f,
                            errorMessage = safeMsg.ifBlank { "Couldn't download ${entry.displayName}." },
                            statusMessage = null,
                            freeStorageBytes = repo.freeStorageBytes(),
                            storageLocationPath = repo.storageDisplayPath(),
                            partialBytesByFileName = repo.listPartialDownloads(catalogFileNames())
                        )
                    }
                }
            )
            downloadJob = null
        }
    }

    /** Pauses the active download and keeps its `.part` file on phone storage for resuming. */
    fun pauseDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val partials = repo.listPartialDownloads(catalogFileNames())
        updateState {
            it.copy(
                isDownloading = false,
                activeDownloadModelId = null,
                copyProgress = 0f,
                statusMessage = "Download paused — tap Resume to continue where you left off.",
                errorMessage = null,
                freeStorageBytes = repo.freeStorageBytes(),
                storageLocationPath = repo.storageDisplayPath(),
                partialBytesByFileName = partials
            )
        }
    }

    /** Cancels and deletes any partial `.part` file for a catalog model. */
    fun discardPartialDownload(modelId: String) {
        val entry = OnDeviceModelCatalog.findById(modelId) ?: return
        if (getState().activeDownloadModelId == modelId) {
            downloadJob?.cancel()
            downloadJob = null
        }
        repo.discardPartialDownload(entry.fileName)
        updateState {
            it.copy(
                isDownloading = if (it.activeDownloadModelId == modelId) false else it.isDownloading,
                activeDownloadModelId = if (it.activeDownloadModelId == modelId) null else it.activeDownloadModelId,
                downloadBytesReceived = 0L,
                downloadBytesTotal = 0L,
                copyProgress = 0f,
                statusMessage = "Discarded partial download for ${entry.displayName}.",
                errorMessage = null,
                freeStorageBytes = repo.freeStorageBytes(),
                partialBytesByFileName = repo.listPartialDownloads(catalogFileNames())
            )
        }
    }

    fun loadAndTestModel() {
        val modelPath = getState().filePath
        if (modelPath.isBlank()) {
            updateState { it.copy(errorMessage = "Install or import a .litertlm model first.") }
            return
        }
        scope.launch {
            updateState {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    statusMessage = "Loading model into memory…"
                )
            }
            val result = repo.testModel(modelPath) { msg ->
                updateState { it.copy(statusMessage = msg) }
            }
            result.fold(
                onSuccess = { message ->
                    updateState {
                        it.copy(
                            isLoading = false,
                            isLoaded = true,
                            errorMessage = null,
                            statusMessage = message
                        )
                    }
                    scheduleIdleUnload()
                },
                onFailure = { err ->
                    updateState {
                        it.copy(
                            isLoading = false,
                            isLoaded = false,
                            errorMessage = err.message ?: "Failed to load on-device model.",
                            statusMessage = null
                        )
                    }
                }
            )
        }
    }

    fun unloadModel() {
        idleUnloadJob?.cancel()
        scope.launch {
            repo.unload()
            updateState {
                it.copy(
                    isLoaded = false,
                    isLoading = false,
                    statusMessage = "Model unloaded — memory freed.",
                    errorMessage = null,
                    freeStorageBytes = repo.freeStorageBytes()
                )
            }
        }
    }

    fun deleteModel() {
        downloadJob?.cancel()
        downloadJob = null
        idleUnloadJob?.cancel()
        val path = getState().filePath
        scope.launch {
            val freeAfter = repo.deleteModel(path)
            updateState {
                it.copy(
                    fileName = "",
                    filePath = "",
                    fileSizeBytes = 0L,
                    freeStorageBytes = freeAfter,
                    storageLocationPath = repo.storageDisplayPath(),
                    partialBytesByFileName = emptyMap(),
                    isCopying = false,
                    isDownloading = false,
                    activeDownloadModelId = null,
                    downloadBytesReceived = 0L,
                    downloadBytesTotal = 0L,
                    copyProgress = 0f,
                    isLoading = false,
                    isLoaded = false,
                    errorMessage = null,
                    statusMessage = "Model deleted from phone storage."
                )
            }
            persistMeta()
            showSnack("On-device model deleted.")
        }
    }

    fun scheduleIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            delay(idleTimeoutMsProvider())
            repo.unload()
            updateState {
                if (it.isLoaded) {
                    it.copy(
                        isLoaded = false,
                        statusMessage = "Idle memory freed automatically."
                    )
                } else it
            }
        }
    }

    fun cancelIdleUnload() {
        idleUnloadJob?.cancel()
    }

    fun onCleared() {
        downloadJob?.cancel()
        idleUnloadJob?.cancel()
        repo.unloadBlocking()
    }
}
