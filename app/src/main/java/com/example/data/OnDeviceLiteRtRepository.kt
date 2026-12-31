package com.example.data

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.YunaClockContext
import com.example.model.YunaMemory
import com.example.model.YunaMode
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
        StatFs(dir.absolutePath).availableBytes
    }.getOrDefault(0L)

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
class OnDeviceLiteRtRepository(private val context: Context) {

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedModelPath: String? = null
    private var loadedSystemPrompt: String? = null
    @Volatile
    private var lastUsedAtMs: Long = 0L

    val modelsDir: File
        get() = File(context.filesDir, "litertlm").apply { if (!exists()) mkdirs() }

    fun freeStorageBytes(): Long = OnDeviceModelUtils.getFreeStorageBytes(modelsDir)

    fun isModelLoaded(path: String): Boolean =
        engine != null && loadedModelPath == path && path.isNotBlank()

    fun hasExistingModel(path: String): Boolean {
        if (path.isBlank()) return false
        val f = File(path)
        return f.exists() && f.isFile && f.length() >= OnDeviceModelUtils.MIN_VALID_MODEL_BYTES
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

                // Remove any previous imported .litertlm files before renaming into place.
                dir.listFiles()?.forEach { existing ->
                    if (existing != tempFile && existing.isFile && OnDeviceModelUtils.isValidModelFileName(existing.name)) {
                        existing.delete()
                    }
                }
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

    suspend fun ensureLoaded(
        modelPath: String,
        onStatus: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!hasExistingModel(modelPath)) {
                    throw IllegalStateException("No valid .litertlm model file found. Import one first.")
                }
                if (engine != null && loadedModelPath == modelPath) {
                    lastUsedAtMs = System.currentTimeMillis()
                    return@runCatching
                }
                unloadLocked()
                onStatus("Loading model into memory…")
                runCatching { Engine.setNativeMinLogSeverity(LogSeverity.ERROR) }
                val config = EngineConfig(
                    modelPath = modelPath,
                    backend = Backend.CPU(),
                    maxNumTokens = 2048,
                    cacheDir = context.cacheDir.absolutePath
                )
                val newEngine = Engine(config)
                try {
                    newEngine.initialize()
                } catch (initErr: Throwable) {
                    runCatching { newEngine.close() }
                    throw initErr
                }
                engine = newEngine
                loadedModelPath = modelPath
                lastUsedAtMs = System.currentTimeMillis()
            }.recoverCatching { err ->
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
            val reply = streamReply(
                modelPath = modelPath,
                mode = YunaMode.CHAT,
                memory = YunaMemory(),
                history = emptyList(),
                userMessage = "Say OK in one word.",
                onPartial = {}
            )
            if (reply.isBlank()) {
                throw IllegalStateException("Model loaded, but returned an empty test reply.")
            }
            "Ready on-device! Test reply: ${reply.take(40)}"
        }.recoverCatching { err ->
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
        val prompt = buildContextualPrompt(history, YunaClockContext.wrapUserMessageForModel(userMessage))

        val fullReply = mutex.withLock {
            val activeEngine = engine ?: throw IllegalStateException("On-device engine isn't loaded.")
            val existingConv = conversation
            val activeConv = if (existingConv != null && loadedSystemPrompt == systemPrompt) {
                existingConv
            } else {
                runCatching { existingConv?.close() }
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt)
                )
                activeEngine.createConversation(convConfig).also {
                    conversation = it
                    loadedSystemPrompt = systemPrompt
                }
            }

            val builder = StringBuilder()
            activeConv.sendMessageStream(prompt).collect { chunk ->
                val text = extractChunkText(chunk)
                if (text.isNotEmpty()) {
                    builder.append(text)
                    onPartial(builder.toString())
                }
            }
            lastUsedAtMs = System.currentTimeMillis()
            builder.toString().trim()
        }
        fullReply
    }

    private fun extractChunkText(message: com.google.ai.edge.litertlm.Message): String {
        val parts = message.contents.contents
        if (parts.isNotEmpty()) {
            val textParts = parts.filterIsInstance<Content.Text>().joinToString("") { it.text }
            if (textParts.isNotEmpty()) return textParts
        }
        return message.toString()
    }

    private fun buildSystemPrompt(mode: YunaMode, memory: YunaMemory): String {
        val sb = StringBuilder()
        sb.append("You are Yuna, a friendly, concise, helpful on-device companion. ")
        sb.append("Reply briefly in 1 to 3 short sentences unless asked for detail. ")
        sb.append("Start with one mood tag: [MOOD:HAPPY], [MOOD:THINKING], [MOOD:SURPRISED], [MOOD:SLEEPY], or [MOOD:TALKING]. ")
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
    }

    private fun unloadLocked() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
        loadedSystemPrompt = null
    }

    suspend fun deleteModel(path: String): Long = withContext(Dispatchers.IO) {
        unload()
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
        modelsDir.listFiles()?.forEach { f ->
            if (f.isFile && (OnDeviceModelUtils.isValidModelFileName(f.name) || f.name.endsWith(".tmp"))) {
                runCatching { f.delete() }
            }
        }
        freeStorageBytes()
    }
}
