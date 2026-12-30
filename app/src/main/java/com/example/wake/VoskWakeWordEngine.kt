package com.example.wake

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Wraps the on-device Vosk speech recognizer for offline wake-word spotting and
 * single-command recognition. Never records or saves audio to disk.
 */
class VoskWakeWordEngine(private val context: Context) {

    companion object {
        const val MODEL_DIR_NAME = "vosk-model"
        private const val SAMPLE_RATE = 16000f
        private const val MAX_IMPORT_BYTES = 180L * 1024L * 1024L // 180 MB safety cap

        fun modelDirectory(context: Context): File =
            File(context.applicationContext.filesDir, MODEL_DIR_NAME)

        fun isModelInstalled(context: Context): Boolean {
            val dir = modelDirectory(context)
            return dir.isDirectory && File(dir, "am").isDirectory && File(dir, "conf").isDirectory
        }

        /** Unzips the model file exactly as downloaded from the Vosk website. */
        suspend fun importModelFromZip(context: Context, zipUri: Uri): Result<Unit> =
            withContext(Dispatchers.IO) {
                val staging = File(context.applicationContext.filesDir, "vosk-import")
                val result = runCatching {
                    staging.deleteRecursively()
                    staging.mkdirs()
                    val root = staging.canonicalPath + File.separator
                    var totalBytes = 0L
                    val input = context.contentResolver.openInputStream(zipUri)
                        ?: throw IllegalStateException("Could not open that file.")
                    ZipInputStream(input.buffered()).use { zip ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            val target = File(staging, entry.name)
                            if (!target.canonicalPath.startsWith(root)) continue
                            if (entry.isDirectory) {
                                target.mkdirs()
                                continue
                            }
                            target.parentFile?.mkdirs()
                            target.outputStream().use { output ->
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > MAX_IMPORT_BYTES) {
                                        throw IllegalStateException("That model is too big. Use the small English model.")
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                    val found = staging.walkTopDown().maxDepth(3).firstOrNull {
                        File(it, "am").isDirectory && File(it, "conf").isDirectory
                    } ?: throw IllegalStateException("That is not a Vosk model .zip file.")
                    val targetDir = modelDirectory(context)
                    targetDir.deleteRecursively()
                    if (!found.renameTo(targetDir)) {
                        found.copyRecursively(targetDir, overwrite = true)
                    }
                }
                staging.deleteRecursively()
                result
            }

        /**
         * Copies a user-selected Vosk model directory via zero-permission Storage Access Framework
         * into app-private filesDir/vosk-model, enforcing path-traversal checks and a size cap.
         */
        suspend fun importModelFromTree(context: Context, treeUri: Uri): Result<Unit> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val docId = DocumentsContract.getTreeDocumentId(treeUri)
                    val targetRoot = modelDirectory(context)
                    if (targetRoot.exists()) targetRoot.deleteRecursively()
                    targetRoot.mkdirs()

                    var totalBytes = 0L
                    fun copyNode(parentDocId: String, destDir: File) {
                        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                        resolver.query(
                            childrenUri,
                            arrayOf(
                                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_MIME_TYPE,
                                DocumentsContract.Document.COLUMN_SIZE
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
                                // Guard against path traversal names
                                val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                                if (safeName.isBlank() || safeName == "." || safeName == "..") continue
                                val mime = cursor.getString(mimeCol)
                                val target = File(destDir, safeName)
                                val canonicalDest = destDir.canonicalPath
                                if (!target.canonicalPath.startsWith(canonicalDest)) continue

                                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                    target.mkdirs()
                                    copyNode(childId, target)
                                } else {
                                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                    resolver.openInputStream(fileUri)?.use { input ->
                                        target.outputStream().use { output ->
                                            val buf = ByteArray(8192)
                                            while (true) {
                                                val read = input.read(buf)
                                                if (read <= 0) break
                                                totalBytes += read
                                                if (totalBytes > MAX_IMPORT_BYTES) {
                                                    throw IllegalStateException("Model folder is too large (max 180 MB).")
                                                }
                                                output.write(buf, 0, read)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    copyNode(docId, targetRoot)
                    if (!isModelInstalled(context)) {
                        targetRoot.deleteRecursively()
                        throw IllegalStateException("That folder doesn't look like a Vosk model (missing am/ and conf/).")
                    }
                }
            }
    }

    private var model: Model? = null
    private var wakeRecognizer: Recognizer? = null

    val isReady: Boolean get() = wakeRecognizer != null

    fun initialize(): Boolean {
        if (!isModelInstalled(context)) return false
        return runCatching {
            val loadedModel = Model(modelDirectory(context).absolutePath)
            val recognizer = Recognizer(loadedModel, SAMPLE_RATE, WakeWordDetectorCore.VOSK_GRAMMAR)
            model = loadedModel
            wakeRecognizer = recognizer
            true
        }.getOrDefault(false)
    }

    /**
     * Feeds a short 16kHz mono PCM chunk in RAM into Vosk grammar recognizer.
     * Returns true only when the target wake phrase ("Hey Yuna") is spotted.
     */
    fun feedPcmForWakeWord(pcm: ShortArray, count: Int): Boolean {
        val rec = wakeRecognizer ?: return false
        if (count <= 0) return false
        val isFinal = runCatching { rec.acceptWaveForm(pcm, count) }.getOrDefault(false)
        val json = runCatching {
            if (isFinal) rec.result else rec.partialResult
        }.getOrDefault("")
        if (WakeWordDetectorCore.isWakePhraseMatch(json)) {
            runCatching { rec.reset() }
            return true
        }
        return false
    }

    /**
     * Opens a temporary full-vocabulary offline recognizer for one single command after wake word.
     */
    fun createCommandRecognizer(): Recognizer? {
        val loaded = model ?: return null
        return runCatching { Recognizer(loaded, SAMPLE_RATE) }.getOrNull()
    }

    fun release() {
        runCatching { wakeRecognizer?.close() }
        wakeRecognizer = null
        runCatching { model?.close() }
        model = null
    }
}
