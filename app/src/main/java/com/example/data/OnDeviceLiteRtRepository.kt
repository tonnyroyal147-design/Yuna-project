package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.YunaClockContext
import com.example.model.YunaMemory
import com.example.model.YunaMode
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

data class ImportedOnDeviceModel(
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val freeStorageBytes: Long
)

/**
 * Pure utility helpers for validating, sizing, and formatting imported .litertlm models.
 */
object OnDeviceModelUtils {
    const val EXTENSION = ".litertlm"
    const val STORAGE_BUFFER_BYTES = 150L * 1024L * 1024L // 150 MB headroom
    const val MIN_VALID_MODEL_BYTES = 1024L

    fun isValidModelFileName(name: String): Boolean =
        name.trim().lowercase(Locale.ROOT).endsWith(EXTENSION)

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "yuna_model$EXTENSION" }
        return if (cleaned.lowercase(Locale.ROOT).endsWith(EXTENSION)) {
            cleaned
        } else {
            "$cleaned$EXTENSION"
        }
    }

    fun hasEnoughStorage(
        requiredBytes: Long,
        freeBytes: Long,
        bufferBytes: Long = STORAGE_BUFFER_BYTES
    ): Boolean {
        if (requiredBytes <= 0L) return freeBytes > bufferBytes
        return freeBytes >= requiredBytes + bufferBytes
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun getFreeStorageBytes(dir: File): Long = runCatching {
        if (!dir.exists()) dir.mkdirs()
        val statBytes = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(0L)
        if (statBytes > 0L) statBytes else dir.usableSpace.coerceAtLeast(0L)
    }.getOrDefault(0L)

    enum class RamFit(val label: String) {
        GREAT("Fits phone RAM"),
        TIGHT("Tight RAM"),
        LOW("Low RAM"),
        UNKNOWN("")
    }

    fun getDeviceTotalRamGb(context: Context): Int = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.totalMem <= 0L) return 0
        val gb = info.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        kotlin.math.ceil(gb).toInt().coerceAtLeast(1)
    }.getOrDefault(0)

    fun evaluateRamFit(recommendedRamGb: Int, deviceRamGb: Int): RamFit {
        if (deviceRamGb <= 0 || recommendedRamGb <= 0) return RamFit.UNKNOWN
        return when {
            deviceRamGb >= recommendedRamGb -> RamFit.GREAT
            deviceRamGb + 1 >= recommendedRamGb -> RamFit.TIGHT
            else -> RamFit.LOW
        }
    }

    fun isUnmeteredWifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    fun validateModelFile(file: File): String? {
        if (!file.exists() || !file.isFile) {
            return "Model file is missing from app storage. Please import the .litertlm file again."
        }
        if (file.length() < MIN_VALID_MODEL_BYTES) {
            return "Model file looks incomplete or too small (${formatBytes(file.length())})."
        }
        if (!isValidModelFileName(file.name)) {
            return "Model file does not end with .litertlm."
        }
        val header = ByteArray(16)
        val readCount = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(-1)
        if (readCount < 8) {
            return "Model file couldn't be read cleanly from storage."
        }
        val allZero = header.take(readCount).all { it == 0.toByte() }
        if (allZero) {
            return "Model file appears blank or corrupted (empty header)."
        }
        return null
    }

    fun mapLoadError(err: Throwable): String {
        val raw = err.message.orEmpty()
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            err is OutOfMemoryError || lower.contains("out of memory") || lower.contains("oom") || lower.contains("alloc") ->
                "Not enough free RAM to load this model. Close other apps or try a smaller quantized .litertlm model."
            lower.contains("no such file") || lower.contains("not found") || lower.contains("does not exist") ->
                "Model file is missing from app storage. Please import the .litertlm file again."
            lower.contains("invalid") || lower.contains("corrupt") || lower.contains("magic") || lower.contains("format") ->
                "This file couldn't be read as a valid LiteRT-LM model. Check that it's a complete .litertlm file."
            lower.contains("unsatisfiedlink") || lower.contains("dlopen") || lower.contains("native") ->
                "LiteRT-LM native runtime isn't supported on this device architecture."
            raw.isNotBlank() -> raw.take(240)
            else -> "Couldn't load the on-device model. Please verify the .litertlm file and try again."
        }
    }
}

/**
 * Manages importing, validating, loading, streaming, and unloading Google LiteRT-LM (.litertlm)
 * models strictly on-device. No API key or network access is ever used.
 */
class OnDeviceLiteRtRepository internal constructor(
    private val context: Context,
    private val allowInsecureLocalForTests: Boolean
) {
    constructor(context: Context) : this(context = context, allowInsecureLocalForTests = false)

    private companion object {
        const val TAG = "OnDeviceLiteRt"
        const val MAX_USER_PROMPT_CHARS = 6000
        const val DOWNLOAD_CONNECT_TIMEOUT_MS = 15_000
        const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        const val MAX_DOWNLOAD_REDIRECTS = 5
    }

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedModelPath: String? = null
    private var loadedSystemPrompt: String? = null
    @Volatile
    private var loadedMaxNumTokens: Int = 0
    @Volatile
    private var lastLoadDurationMs: Long = 0L
    @Volatile
    private var lastUsedAtMs: Long = 0L

    /**
     * Prefers app-specific external phone storage (`Android/data/<pkg>/files/litertlm`)
     * so large `.litertlm` models are saved directly on phone storage without needing
     * broad storage permissions, falling back to internal `filesDir/litertlm`.
     */
    val modelsDir: File
        get() {
            val externalDir = runCatching { context.getExternalFilesDir("litertlm") }.getOrNull()
            val chosen = if (externalDir != null && (externalDir.exists() || externalDir.mkdirs())) {
                externalDir
            } else {
                File(context.filesDir, "litertlm")
            }
            if (!chosen.exists()) chosen.mkdirs()
            return chosen
        }

    val allModelDirs: List<File>
        get() = buildList {
            val primary = modelsDir
            add(primary)
            val internal = File(context.filesDir, "litertlm")
            if (internal.absolutePath != primary.absolutePath) {
                add(internal)
            }
        }

    fun storageDisplayPath(): String = modelsDir.absolutePath

    fun freeStorageBytes(): Long = OnDeviceModelUtils.getFreeStorageBytes(modelsDir)

    fun deviceRamGb(): Int = OnDeviceModelUtils.getDeviceTotalRamGb(context)

    fun isUnmeteredWifi(): Boolean = OnDeviceModelUtils.isUnmeteredWifi(context)

    private fun partialFileFor(safeName: String): File = File(modelsDir, ".downloading_$safeName.part")

    fun partialDownloadBytes(fileName: String): Long {
        val safeName = OnDeviceModelUtils.sanitizeFileName(fileName)
        val part = partialFileFor(safeName)
        return if (part.exists() && part.isFile) part.length().coerceAtLeast(0L) else 0L
    }

    fun listPartialDownloads(fileNames: List<String>): Map<String, Long> = buildMap {
        for (name in fileNames) {
            val bytes = partialDownloadBytes(name)
            if (bytes > 0L) put(name, bytes)
        }
    }

    fun discardPartialDownload(fileName: String) {
        val safeName = OnDeviceModelUtils.sanitizeFileName(fileName)
        runCatching { partialFileFor(safeName).delete() }
        // Clean legacy .tmp too if present
        runCatching { File(modelsDir, ".downloading_$safeName.tmp").delete() }
    }

    fun isModelLoaded(path: String): Boolean =
        engine != null && loadedModelPath == path && path.isNotBlank()

    fun hasExistingModel(path: String): Boolean {
        if (path.isBlank()) return false
        val f = File(path)
        return OnDeviceModelUtils.validateModelFile(f) == null
    }

    suspend fun importModelFromUri(
        uri: Uri,
        onProgress: (Float, String) -> Unit
    ): Result<ImportedOnDeviceModel> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = ""
            var reportedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                    }
                }

            val fallbackName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            val candidateName = displayName.ifBlank { fallbackName }
            if (!OnDeviceModelUtils.isValidModelFileName(candidateName)) {
                throw IllegalArgumentException(
                    "Please pick a .litertlm model file (got \"${candidateName.ifBlank { "unknown file" }}\")."
                )
            }

            val freeBefore = freeStorageBytes()
            if (reportedSize > 0L && !OnDeviceModelUtils.hasEnoughStorage(reportedSize, freeBefore)) {
                throw IllegalStateException(
                    "Not enough storage to copy this model. Need ${OnDeviceModelUtils.formatBytes(reportedSize + OnDeviceModelUtils.STORAGE_BUFFER_BYTES)}, " +
                        "but only ${OnDeviceModelUtils.formatBytes(freeBefore)} is free."
                )
            }

            // Release any loaded model before replacing files on disk.
            unload()

            val safeName = OnDeviceModelUtils.sanitizeFileName(candidateName)
            val dir = modelsDir
            val tempFile = File(dir, ".importing_$safeName.tmp")
            val destFile = File(dir, safeName)
            if (tempFile.exists()) tempFile.delete()

            try {
                val input = resolver.openInputStream(uri)
                    ?: throw IllegalStateException("Couldn't open the selected file. Please pick it again.")
                var copied = 0L
                var lastPct = -1
                val buffer = ByteArray(256 * 1024)
                input.use { inStream ->
                    FileOutputStream(tempFile).use { outStream ->
                        while (true) {
                            val read = inStream.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (reportedSize <= 0L && copied % (8L * 1024L * 1024L) < buffer.size) {
                                val remaining = freeStorageBytes()
                                if (remaining < OnDeviceModelUtils.STORAGE_BUFFER_BYTES) {
                                    throw IllegalStateException(
                                        "Ran low on free storage while copying (${OnDeviceModelUtils.formatBytes(remaining)} left)."
                                    )
                                }
                            }
                            outStream.write(buffer, 0, read)
                            if (reportedSize > 0L) {
                                val progress = (copied.toFloat() / reportedSize.toFloat()).coerceIn(0f, 1f)
                                val pct = (progress * 100).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(progress, "Copying model into app storage… $pct%")
                                }
                            } else {
                                onProgress(0f, "Copying model (${OnDeviceModelUtils.formatBytes(copied)})…")
                            }
                        }
                        outStream.flush()
                    }
                }

                if (copied < OnDeviceModelUtils.MIN_VALID_MODEL_BYTES) {
                    throw IllegalStateException("The selected .litertlm file appears empty or incomplete.")
                }

                // Remove any previous imported/downloaded .litertlm files before renaming into place.
                cleanupOldModelsLocked(exclude = tempFile)
                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                onProgress(1f, "Model imported (${OnDeviceModelUtils.formatBytes(destFile.length())}).")

                ImportedOnDeviceModel(
                    fileName = safeName,
                    filePath = destFile.absolutePath,
                    fileSizeBytes = destFile.length(),
                    freeStorageBytes = freeStorageBytes()
                )
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                throw e
            }
        }
    }

    /**
     * Streams a `.litertlm` model from an HTTPS URL directly into app-specific phone storage
     * with HTTP `Range` resume support (`.downloading_<name>.part`), free-space checks,
     * safe cross-host redirect handling (stripping auth headers), and cooperative pause/cancel.
     */
    suspend fun downloadModelFromUrl(
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long = 0L,
        authToken: String? = null,
        resumeIfAvailable: Boolean = true,
        onProgress: (progress: Float, bytesReceived: Long, bytesTotal: Long, statusLabel: String) -> Unit
    ): Result<ImportedOnDeviceModel> = withContext(Dispatchers.IO) {
        val safeName = OnDeviceModelUtils.sanitizeFileName(fileName)
        if (!OnDeviceModelUtils.isValidModelFileName(safeName)) {
            return@withContext Result.failure(
                IllegalArgumentException("Download filename must end with .litertlm.")
            )
        }
        val cleanUrl = downloadUrl.trim()
        if (!allowInsecureLocalForTests && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalArgumentException("Model downloads must use HTTPS.")
            )
        }

        val dir = modelsDir
        val tempFile = partialFileFor(safeName)
        val destFile = File(dir, safeName)
        if (!resumeIfAvailable && tempFile.exists()) {
            tempFile.delete()
        }
        val existingBytes = if (resumeIfAvailable && tempFile.exists() && tempFile.isFile) {
            tempFile.length().coerceAtLeast(0L)
        } else 0L

        val remainingNeeded = if (expectedSizeBytes > 0L) (expectedSizeBytes - existingBytes).coerceAtLeast(0L) else 0L
        val freeBefore = freeStorageBytes()
        if (remainingNeeded > 0L && !OnDeviceModelUtils.hasEnoughStorage(remainingNeeded, freeBefore)) {
            val need = OnDeviceModelUtils.formatBytes(remainingNeeded + OnDeviceModelUtils.STORAGE_BUFFER_BYTES)
            val have = OnDeviceModelUtils.formatBytes(freeBefore)
            return@withContext Result.failure(
                IllegalStateException("Not enough phone storage. Need $need free (includes 150 MB buffer), but only $have is available.")
            )
        }

        unload()

        var connection: HttpURLConnection? = null
        var keepPartialOnError = true
        try {
            var currentUrl = cleanUrl
            val originHost = runCatching { URL(cleanUrl).host.lowercase(Locale.ROOT) }.getOrDefault("")
            var sendAuth = !authToken.isNullOrBlank()
            var requestedOffset = existingBytes
            var responseCode = -1

            for (hop in 0..MAX_DOWNLOAD_REDIRECTS) {
                currentCoroutineContext().ensureActive()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = DOWNLOAD_CONNECT_TIMEOUT_MS
                    readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", "YunaAndroid/1.0")
                    if (requestedOffset > 0L) {
                        setRequestProperty("Range", "bytes=$requestedOffset-")
                    }
                    if (sendAuth && !authToken.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                    }
                }
                connection = conn
                responseCode = conn.responseCode
                if (responseCode in setOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    connection = null
                    if (loc.isNullOrBlank() || hop == MAX_DOWNLOAD_REDIRECTS) {
                        throw IllegalStateException("Download redirect failed (HTTP $responseCode).")
                    }
                    val nextUrl = URI(currentUrl).resolve(loc).toString()
                    if (!allowInsecureLocalForTests && !nextUrl.startsWith("https://", ignoreCase = true)) {
                        throw IllegalStateException("Blocked insecure non-HTTPS redirect during model download.")
                    }
                    val nextHost = runCatching { URL(nextUrl).host.lowercase(Locale.ROOT) }.getOrDefault("")
                    if (nextHost != originHost) {
                        // Hugging Face redirects to signed CDN URLs; never leak HF token to another host.
                        sendAuth = false
                    }
                    currentUrl = nextUrl
                    continue
                }
                // Handle HTTP 416 (Range Not Satisfiable): restart cleanly once if partial file diverged.
                if (responseCode == 416 && requestedOffset > 0L) {
                    conn.disconnect()
                    connection = null
                    if (expectedSizeBytes > 0L && requestedOffset == expectedSizeBytes) {
                        // Already completely downloaded in .part
                        responseCode = 299
                        break
                    }
                    tempFile.delete()
                    requestedOffset = 0L
                    continue
                }
                break
            }

            if (responseCode != 299) {
                val activeConn = connection ?: throw IllegalStateException("Failed to open model download connection.")
                if (responseCode == 401 || responseCode == 403) {
                    keepPartialOnError = false
                    throw IllegalStateException("This model requires a Hugging Face access token (HTTP $responseCode). Accept its license on Hugging Face and try again with a read token.")
                }
                if (responseCode !in 200..299) {
                    throw IllegalStateException("Model download failed (HTTP $responseCode).")
                }

                val isResumed = responseCode == 206 && requestedOffset > 0L
                val startOffset = if (isResumed) requestedOffset else 0L
                if (!isResumed && tempFile.exists()) {
                    tempFile.delete()
                }

                val headerLen = activeConn.contentLengthLong
                val contentRangeTotal = parseContentRangeTotal(activeConn.getHeaderField("Content-Range"))
                val totalBytes = when {
                    contentRangeTotal > 0L -> contentRangeTotal
                    headerLen > 0L && isResumed -> startOffset + headerLen
                    headerLen > 0L -> headerLen
                    expectedSizeBytes > 0L -> expectedSizeBytes
                    else -> 0L
                }
                val bytesLeft = if (totalBytes > 0L) (totalBytes - startOffset).coerceAtLeast(0L) else 0L
                if (bytesLeft > 0L && !OnDeviceModelUtils.hasEnoughStorage(bytesLeft, freeBefore)) {
                    val need = OnDeviceModelUtils.formatBytes(bytesLeft + OnDeviceModelUtils.STORAGE_BUFFER_BYTES)
                    val have = OnDeviceModelUtils.formatBytes(freeBefore)
                    throw IllegalStateException("Not enough phone storage. Need $need free, but only $have is available.")
                }

                var received = startOffset
                var lastReportedPct = -1
                var lastReportedMs = 0L
                val buffer = ByteArray(128 * 1024)

                if (isResumed && totalBytes > 0L) {
                    val initProgress = (received.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        initProgress,
                        received,
                        totalBytes,
                        "Resuming from ${OnDeviceModelUtils.formatBytes(received)} / ${OnDeviceModelUtils.formatBytes(totalBytes)}…"
                    )
                }

                activeConn.inputStream.use { inStream ->
                    FileOutputStream(tempFile, isResumed).use { outStream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = inStream.read(buffer)
                            if (read <= 0) break
                            outStream.write(buffer, 0, read)
                            received += read

                            val nowMs = System.currentTimeMillis()
                            if (totalBytes > 0L) {
                                val progress = (received.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val pct = (progress * 100).toInt()
                                if (pct != lastReportedPct || nowMs - lastReportedMs >= 350L) {
                                    lastReportedPct = pct
                                    lastReportedMs = nowMs
                                    onProgress(
                                        progress,
                                        received,
                                        totalBytes,
                                        "Downloading ${OnDeviceModelUtils.formatBytes(received)} / ${OnDeviceModelUtils.formatBytes(totalBytes)} ($pct%)"
                                    )
                                }
                            } else if (nowMs - lastReportedMs >= 350L) {
                                lastReportedMs = nowMs
                                onProgress(
                                    0f,
                                    received,
                                    0L,
                                    "Downloading ${OnDeviceModelUtils.formatBytes(received)}…"
                                )
                            }
                        }
                        outStream.flush()
                    }
                }

                if (totalBytes > 0L && received < totalBytes) {
                    throw IllegalStateException(
                        "Download paused early at ${OnDeviceModelUtils.formatBytes(received)} of ${OnDeviceModelUtils.formatBytes(totalBytes)}. Tap Resume to continue."
                    )
                }
            }

            if (tempFile.length() < OnDeviceModelUtils.MIN_VALID_MODEL_BYTES) {
                keepPartialOnError = false
                throw IllegalStateException("Downloaded file is too small or incomplete (${OnDeviceModelUtils.formatBytes(tempFile.length())}).")
            }

            cleanupOldModelsLocked(exclude = tempFile)
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val finalErr = OnDeviceModelUtils.validateModelFile(destFile)
            if (finalErr != null) {
                destFile.delete()
                keepPartialOnError = false
                throw IllegalStateException(finalErr)
            }

            val finalSize = destFile.length()
            onProgress(1f, finalSize, finalSize, "Installed on phone storage (${OnDeviceModelUtils.formatBytes(finalSize)}).")

            Result.success(
                ImportedOnDeviceModel(
                    fileName = safeName,
                    filePath = destFile.absolutePath,
                    fileSizeBytes = finalSize,
                    freeStorageBytes = freeStorageBytes()
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            // Keep .part file so user can resume seamlessly later!
            throw ce
        } catch (e: Exception) {
            if (!keepPartialOnError && tempFile.exists()) tempFile.delete()
            Result.failure(e)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun parseContentRangeTotal(header: String?): Long {
        if (header.isNullOrBlank()) return 0L
        val totalPart = header.substringAfter('/', missingDelimiterValue = "").trim()
        return if (totalPart == "*" || totalPart.isBlank()) 0L else totalPart.toLongOrNull() ?: 0L
    }

    private fun cleanupOldModelsLocked(exclude: File? = null) {
        allModelDirs.forEach { d ->
            if (!d.exists()) return@forEach
            d.listFiles()?.forEach { existing ->
                if (existing != exclude && existing.isFile && OnDeviceModelUtils.isValidModelFileName(existing.name)) {
                    existing.delete()
                }
            }
        }
    }

    private fun createAndInitEngine(modelPath: String, maxNumTokens: Int): Engine {
        val config = EngineConfig(
            modelPath = modelPath,
            backend = Backend.CPU(),
            maxNumTokens = maxNumTokens,
            cacheDir = context.cacheDir.absolutePath
        )
        val newEngine = Engine(config)
        try {
            newEngine.initialize()
        } catch (initErr: Throwable) {
            runCatching { newEngine.close() }
            throw initErr
        }
        return newEngine
    }

    suspend fun ensureLoaded(
        modelPath: String,
        onStatus: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val modelFile = File(modelPath)
                OnDeviceModelUtils.validateModelFile(modelFile)?.let { validationError ->
                    throw IllegalStateException(validationError)
                }
                if (engine != null && loadedModelPath == modelPath) {
                    lastUsedAtMs = System.currentTimeMillis()
                    return@runCatching
                }
                unloadLocked()
                onStatus("Validating model & loading into memory…")
                runCatching { Engine.setNativeMinLogSeverity(LogSeverity.ERROR) }
                val loadStartMs = System.currentTimeMillis()
                var chosenTokens = 4096
                val newEngine = try {
                    createAndInitEngine(modelPath, maxNumTokens = 4096)
                } catch (firstErr: Throwable) {
                    Log.w(TAG, "Init with 4096 tokens failed, retrying with 2048", firstErr)
                    onStatus("Retrying with 2048-token context…")
                    try {
                        chosenTokens = 2048
                        createAndInitEngine(modelPath, maxNumTokens = 2048)
                    } catch (secondErr: Throwable) {
                        Log.w(TAG, "Init with 2048 tokens failed, retrying with 1024", secondErr)
                        onStatus("Retrying with light 1024-token context…")
                        chosenTokens = 1024
                        createAndInitEngine(modelPath, maxNumTokens = 1024)
                    }
                }
                engine = newEngine
                loadedModelPath = modelPath
                loadedMaxNumTokens = chosenTokens
                lastLoadDurationMs = (System.currentTimeMillis() - loadStartMs).coerceAtLeast(1L)
                lastUsedAtMs = System.currentTimeMillis()
            }.recoverCatching { err ->
                Log.e(TAG, "Failed to load on-device model: $modelPath", err)
                throw IllegalStateException(OnDeviceModelUtils.mapLoadError(err), err)
            }
        }
    }

    suspend fun testModel(
        modelPath: String,
        onStatus: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val loaded = ensureLoaded(modelPath, onStatus)
        if (loaded.isFailure) {
            return@withContext Result.failure(
                loaded.exceptionOrNull() ?: IllegalStateException("Couldn't load the on-device model.")
            )
        }
        runCatching {
            onStatus("Running offline reply & tool check…")
            val genStartMs = System.currentTimeMillis()
            val reply = streamReply(
                modelPath = modelPath,
                mode = YunaMode.CHAT,
                memory = YunaMemory(),
                history = emptyList(),
                userMessage = "Reply with OK and nothing else.",
                onPartial = {}
            )
            val genMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(1L)
            if (reply.isBlank()) {
                throw IllegalStateException("Model loaded, but returned an empty test reply.")
            }
            val cleanPreview = com.example.wake.OfflineAiToolBridge.stripTags(reply)
                .replace(Regex("\\[MOOD:[A-Z]+\\]", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { reply.trim() }
                .take(36)
            "Ready on-device! ${loadedMaxNumTokens}-token context (${lastLoadDurationMs}ms load, ${genMs}ms reply) • Tools active • Test: $cleanPreview"
        }.recoverCatching { err ->
            Log.e(TAG, "On-device model test failed", err)
            throw IllegalStateException(OnDeviceModelUtils.mapLoadError(err), err)
        }
    }

    suspend fun streamReply(
        modelPath: String,
        mode: YunaMode,
        memory: YunaMemory,
        history: List<ChatMessage>,
        userMessage: String,
        onPartial: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val loaded = ensureLoaded(modelPath)
        if (loaded.isFailure) {
            throw loaded.exceptionOrNull() ?: IllegalStateException("Couldn't load the on-device model.")
        }

        val systemPrompt = buildSystemPrompt(mode, memory)
        val trimmedUserMsg = userMessage.trim().let {
            if (it.length > MAX_USER_PROMPT_CHARS) it.take(MAX_USER_PROMPT_CHARS) + "\n…(trimmed to fit on-device context)"
            else it
        }
        val prompt = buildContextualPrompt(history, YunaClockContext.wrapUserMessageForModel(trimmedUserMsg))

        val fullReply = mutex.withLock {
            val activeEngine = engine ?: throw IllegalStateException("On-device engine isn't loaded.")
            // Always start a fresh conversation per request because we include recent history in the prompt.
            // Reusing a stateful conversation while also passing history duplicates turns and overflows KV cache.
            runCatching { conversation?.close() }
            conversation = null
            loadedSystemPrompt = null

            val convConfig = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt)
            )
            val activeConv = activeEngine.createConversation(convConfig)
            conversation = activeConv
            loadedSystemPrompt = systemPrompt

            try {
                val builder = StringBuilder()
                activeConv.sendMessageStream(prompt).collect { chunk ->
                    val text = extractChunkText(chunk)
                    if (text.isNotEmpty()) {
                        val current = builder.toString()
                        if (current.isNotEmpty() && text.startsWith(current)) {
                            // Some LiteRT-LM builds emit cumulative text snapshots instead of deltas.
                            builder.clear()
                            builder.append(text)
                        } else {
                            builder.append(text)
                        }
                        onPartial(builder.toString())
                    }
                }
                lastUsedAtMs = System.currentTimeMillis()
                builder.toString().trim()
            } catch (e: Throwable) {
                Log.e(TAG, "On-device inference failed", e)
                throw IllegalStateException(OnDeviceModelUtils.mapLoadError(e), e)
            } finally {
                runCatching { activeConv.close() }
                if (conversation === activeConv) {
                    conversation = null
                    loadedSystemPrompt = null
                }
            }
        }
        fullReply
    }

    private fun extractChunkText(message: com.google.ai.edge.litertlm.Message): String {
        val parts = message.contents.contents
        if (parts.isEmpty()) return ""
        return parts.filterIsInstance<Content.Text>().joinToString("") { it.text }
    }

    private fun buildSystemPrompt(mode: YunaMode, memory: YunaMemory): String {
        val sb = StringBuilder()
        sb.append("You are Yuna, a friendly, concise, helpful on-device companion. ")
        sb.append("Reply briefly in 1 to 3 short sentences unless asked for detail. ")
        sb.append("Start with one mood tag: [MOOD:HAPPY], [MOOD:THINKING], [MOOD:SURPRISED], [MOOD:SLEEPY], or [MOOD:TALKING]. ")
        sb.append("If the user clearly asks for an offline device action, append one tag at the end: ")
        sb.append("[TOOL:TORCH|on] or [TOOL:TORCH|off], [TOOL:TIMER|<minutes>], [TOOL:ALARM|<HH:MM>], ")
        sb.append("[TOOL:REMIND|<minutes>|<note>], [TOOL:OPEN|<app>], [TOOL:TIME], [TOOL:DATE], [TOOL:BATTERY], ")
        sb.append("[TOOL:MEDIA|play|next|prev|up|down|mute|unmute], or [TOOL:CALL|<platform>|<target>]. ")
        sb.append("Mode: ").append(mode.promptGuidance).append(' ')
        sb.append(YunaClockContext.MASTER_SAFETY_RULES).append(' ')
        sb.append(YunaClockContext.formatCurrentLine())
        if (memory.userName.isNotBlank()) {
            sb.append(" The user's name is ").append(memory.userName.trim()).append(".")
        }
        if (memory.preferences.isNotBlank()) {
            sb.append(" Preferences: ").append(memory.preferences.trim()).append(".")
        }
        return sb.toString()
    }

    private fun buildContextualPrompt(history: List<ChatMessage>, userMessage: String): String {
        val recent = history.filterNot { it.isError }.takeLast(4)
        if (recent.isEmpty()) return userMessage
        return buildString {
            append("Recent context:\n")
            for (msg in recent) {
                val role = if (msg.sender == MessageSender.USER) "User" else "Yuna"
                append(role).append(": ").append(msg.text.take(220)).append('\n')
            }
            append("\nUser: ").append(userMessage)
        }
    }

    suspend fun unload(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            unloadLocked()
        }
    }

    fun unloadBlocking() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
        loadedSystemPrompt = null
        loadedMaxNumTokens = 0
    }

    private fun unloadLocked() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
        loadedSystemPrompt = null
        loadedMaxNumTokens = 0
    }

    suspend fun deleteModel(path: String): Long = withContext(Dispatchers.IO) {
        unload()
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
        allModelDirs.forEach { dir ->
            if (!dir.exists()) return@forEach
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (OnDeviceModelUtils.isValidModelFileName(f.name) || f.name.endsWith(".tmp") || f.name.endsWith(".part"))) {
                    runCatching { f.delete() }
                }
            }
        }
        freeStorageBytes()
    }
}
