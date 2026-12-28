package com.example.voice

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ImportedPiperVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

data class PiperValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val modelFile: File? = null,
    val tokensFile: File? = null,
    val espeakDataDir: File? = null,
    val configFile: File? = null,
    val sampleRate: Int = 22050,
    val language: String = "en",
    val numSpeakers: Int = 1,
    val totalSizeBytes: Long = 0L
)

/**
 * Validates and imports Piper voice packages prepared for sherpa-onnx using zero-permission SAF.
 * Strictly checks required model, tokens, and data files, rejects executable extensions,
 * and protects against Zip Slip / path traversal.
 */
object PiperVoiceValidator {
    const val VOICES_ROOT_DIR = "piper_voices"
    private const val MAX_IMPORT_BYTES = 260L * 1024L * 1024L // 260 MB safety cap
    private val BLOCKED_EXTENSIONS = setOf("so", "dex", "jar", "apk", "sh", "exe", "bat", "js")

    fun voicesRoot(context: Context): File =
        File(context.applicationContext.filesDir, VOICES_ROOT_DIR).apply { mkdirs() }

    fun validateDirectory(dir: File): PiperValidationResult {
        if (!dir.exists() || !dir.isDirectory) {
            return PiperValidationResult(false, "Selected voice folder could not be read.")
        }
        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        if (allFiles.isEmpty()) {
            return PiperValidationResult(false, "The selected folder is empty. Choose a Piper voice folder containing .onnx, tokens.txt, and espeak-ng-data.")
        }

        // Security check: reject any executable payload disguised in a voice package
        val blocked = allFiles.firstOrNull { it.extension.lowercase() in BLOCKED_EXTENSIONS }
        if (blocked != null) {
            return PiperValidationResult(
                false,
                "Unsafe file \"${blocked.name}\" rejected. Only voice data files (.onnx, .json, tokens.txt, espeak-ng-data) are allowed."
            )
        }

        val totalSize = allFiles.sumOf { it.length() }

        // 1. Check .onnx model file
        val onnxFiles = allFiles.filter { it.name.lowercase().endsWith(".onnx") }
        if (onnxFiles.isEmpty()) {
            return PiperValidationResult(
                false,
                "Missing model file (*.onnx). Include a Piper voice model exported for sherpa-onnx."
            )
        }
        val modelFile = onnxFiles.maxByOrNull { it.length() }
            ?: return PiperValidationResult(
                false,
                "Missing model file (*.onnx). Include a Piper voice model exported for sherpa-onnx."
            )
        if (modelFile.length() == 0L) {
            return PiperValidationResult(
                false,
                "Model file \"${modelFile.name}\" is empty (0 bytes)."
            )
        }

        // 2. Check tokens.txt
        val tokensFile = allFiles.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) }
        if (tokensFile == null) {
            return PiperValidationResult(
                false,
                "Missing tokens.txt. A sherpa-onnx Piper package must include tokens.txt."
            )
        }
        val tokenLines = runCatching {
            tokensFile.useLines { lines -> lines.count { it.isNotBlank() } }
        }.getOrDefault(0)
        if (tokenLines < 2) {
            return PiperValidationResult(
                false,
                "tokens.txt appears invalid or empty (expected phoneme token entries)."
            )
        }

        // 3. Check data files (espeak-ng-data folder OR lexicon/onnx.json metadata)
        val espeakDir = dir.walkTopDown()
            .firstOrNull { it.isDirectory && it.name.equals("espeak-ng-data", ignoreCase = true) }
        val espeakValid = espeakDir != null && espeakDir.listFiles()?.isNotEmpty() == true
        val configFile = allFiles.firstOrNull {
            it.name.equals("${modelFile.name}.json", ignoreCase = true) ||
                it.name.lowercase().endsWith(".onnx.json")
        }
        val lexiconFile = allFiles.firstOrNull { it.name.equals("lexicon.txt", ignoreCase = true) && it.length() > 0L }

        if (!espeakValid && configFile == null && lexiconFile == null) {
            return PiperValidationResult(
                false,
                "Missing data files. Include espeak-ng-data/ (with phoneme files) or the model .onnx.json config."
            )
        }

        var sampleRate = 22050
        var language = "en"
        var numSpeakers = 1
        if (configFile != null) {
            runCatching {
                val json = JSONObject(configFile.readText())
                json.optJSONObject("audio")?.optInt("sample_rate", 22050)?.let {
                    if (it in 8000..48000) sampleRate = it
                }
                json.optJSONObject("espeak")?.optString("voice")?.takeIf { it.isNotBlank() }?.let {
                    language = it
                }
                json.optJSONObject("language")?.optString("code")?.takeIf { it.isNotBlank() }?.let {
                    language = it
                }
                numSpeakers = json.optInt("num_speakers", 1).coerceAtLeast(1)
            }
        } else {
            // Infer language prefix from common Piper model filename pattern (e.g. en_US-amy-medium.onnx)
            val match = Regex("^([a-z]{2}[_-][A-Z]{2})").find(modelFile.name)
            if (match != null) language = match.groupValues[1]
        }

        return PiperValidationResult(
            isValid = true,
            modelFile = modelFile,
            tokensFile = tokensFile,
            espeakDataDir = espeakDir,
            configFile = configFile,
            sampleRate = sampleRate,
            language = language,
            numSpeakers = numSpeakers,
            totalSizeBytes = totalSize
        )
    }

    suspend fun importFromTree(context: Context, treeUri: Uri): Result<ImportedPiperVoice> =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString().take(8)
            val destRoot = File(voicesRoot(context), id).apply { mkdirs() }
            runCatching {
                val resolver = context.contentResolver
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                var totalBytes = 0L

                fun copyNode(parentDocId: String, destDir: File) {
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                    resolver.query(
                        childrenUri,
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        while (cursor.moveToNext()) {
                            val childId = cursor.getString(idCol)
                            val rawName = cursor.getString(nameCol) ?: continue
                            val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                            if (safeName.isBlank() || safeName == "." || safeName == "..") continue
                            val mime = cursor.getString(mimeCol)
                            val target = File(destDir, safeName)
                            if (!target.canonicalPath.startsWith(destDir.canonicalPath)) continue

                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                target.mkdirs()
                                copyNode(childId, target)
                            } else {
                                val ext = target.extension.lowercase()
                                if (ext in BLOCKED_EXTENSIONS) {
                                    throw IllegalArgumentException("Unsupported or unsafe file \"$safeName\" in voice folder.")
                                }
                                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                resolver.openInputStream(fileUri)?.use { input ->
                                    target.outputStream().use { out ->
                                        val buf = ByteArray(8192)
                                        while (true) {
                                            val read = input.read(buf)
                                            if (read <= 0) break
                                            totalBytes += read
                                            if (totalBytes > MAX_IMPORT_BYTES) {
                                                throw IllegalStateException("Voice package exceeds the 260 MB limit.")
                                            }
                                            out.write(buf, 0, read)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                copyNode(docId, destRoot)
                finalizeImportedVoice(id, destRoot)
            }.onFailure {
                destRoot.deleteRecursively()
            }
        }

    suspend fun importFromZip(context: Context, zipUri: Uri): Result<ImportedPiperVoice> =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString().take(8)
            val destRoot = File(voicesRoot(context), id).apply { mkdirs() }
            runCatching {
                val input = context.contentResolver.openInputStream(zipUri)
                    ?: throw IllegalStateException("Could not open the selected archive.")
                var totalBytes = 0L
                val canonicalRoot = destRoot.canonicalPath + File.separator
                input.use { stream ->
                    ZipInputStream(stream.buffered()).use { zis ->
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            val entryName = entry.name.replace('\\', '/')
                            if (entryName.isBlank() || entryName.contains("__MACOSX")) {
                                zis.closeEntry()
                                continue
                            }
                            val target = File(destRoot, entryName)
                            if (!target.canonicalPath.startsWith(canonicalRoot)) {
                                throw SecurityException("Unsafe archive path detected: $entryName")
                            }
                            if (entry.isDirectory) {
                                target.mkdirs()
                            } else {
                                val ext = target.extension.lowercase()
                                if (ext in BLOCKED_EXTENSIONS) {
                                    throw IllegalArgumentException("Unsafe file \"${target.name}\" inside archive.")
                                }
                                target.parentFile?.mkdirs()
                                target.outputStream().use { out ->
                                    val buf = ByteArray(8192)
                                    while (true) {
                                        val read = zis.read(buf)
                                        if (read <= 0) break
                                        totalBytes += read
                                        if (totalBytes > MAX_IMPORT_BYTES) {
                                            throw IllegalStateException("Voice archive exceeds the 260 MB limit.")
                                        }
                                        out.write(buf, 0, read)
                                    }
                                }
                            }
                            zis.closeEntry()
                        }
                    }
                }
                finalizeImportedVoice(id, destRoot)
            }.onFailure {
                destRoot.deleteRecursively()
            }
        }

    private fun finalizeImportedVoice(id: String, destRoot: File): ImportedPiperVoice {
        val check = validateDirectory(destRoot)
        if (!check.isValid || check.modelFile == null) {
            throw IllegalStateException(check.errorMessage ?: "Invalid Piper voice package.")
        }
        val prettyName = check.modelFile.nameWithoutExtension
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "Piper Voice" }
        return ImportedPiperVoice(
            id = id,
            name = prettyName,
            modelFileName = check.modelFile.name,
            sampleRate = check.sampleRate,
            language = check.language,
            numSpeakers = check.numSpeakers,
            totalSizeBytes = check.totalSizeBytes,
            dirPath = destRoot.absolutePath
        )
    }

    fun deleteVoiceFiles(voice: ImportedPiperVoice) {
        runCatching {
            val dir = File(voice.dirPath)
            if (dir.exists()) dir.deleteRecursively()
        }
    }
}
