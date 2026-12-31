package com.example.knowledge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AttachmentKind
import com.example.model.PendingAttachmentUi
import com.example.service.OnDeviceScreenOcr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

data class ReadFileAttachment(
    val ui: PendingAttachmentUi,
    val extractedText: String = "",
    val bitmap: Bitmap? = null
)

/**
 * Zero-permission SAF / Photo Picker reader that lets Yuna inspect virtually any file kind:
 * - Images (decoded Bitmap + on-device ML Kit OCR fallback)
 * - PDFs (stream text extraction + PdfRenderer ML Kit OCR for scanned pages)
 * - Office & E-book XML archives (.docx, .xlsx, .pptx, .odt, .ods, .odp, .epub)
 * - Rich text (.rtf)
 * - Text, Markdown, CSV, JSON, XML, YAML, logs, and any source code (with UTF-8 text sniffing)
 * - ZIP / JAR archives (safe entry listing + small text preview, never executing code)
 * - Audio / Video / Other binaries (safe MediaMetadataRetriever metadata + honest summary)
 */
object UniversalFileReader {

    private const val MAX_FILE_BYTES = 20L * 1024L * 1024L // 20 MB cap
    private const val MAX_TEXT_CHARS = 22_000
    private const val MAX_IMAGE_DIM = 1280
    private const val MAX_OCR_PAGES = 8

    private val textOrCodeExtensions = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "jsonl", "xml", "yaml", "yml",
        "toml", "ini", "conf", "cfg", "log", "properties", "gradle", "kts", "kt",
        "java", "py", "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "sql",
        "sh", "bash", "zsh", "bat", "ps1", "c", "cpp", "cc", "h", "hpp", "cs", "go",
        "rs", "rb", "php", "swift", "dart", "r", "tex", "srt", "vtt", "svg", "diff", "patch"
    )

    private val officeXmlExtensions = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp", "epub")
    private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")

    suspend fun readFromUri(context: Context, uri: Uri): Result<ReadFileAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "file"
            var sizeBytes = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
            require(sizeBytes <= MAX_FILE_BYTES) {
                "\"$displayName\" is larger than 20 MB — please choose a smaller file."
            }
            val mime = resolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val id = "att_${UUID.randomUUID().toString().take(8)}"

            // 1. Images
            if (mime.startsWith("image/") || ext in imageExtensions) {
                val bmp = decodeScaledBitmap(context, uri, MAX_IMAGE_DIM)
                    ?: error("Couldn't decode image \"$displayName\".")
                val ocrText = runCatching { OnDeviceScreenOcr.recognizeText(bmp) }.getOrDefault("").trim()
                val actualSize = if (sizeBytes > 0L) sizeBytes else (bmp.byteCount.toLong())
                val ui = PendingAttachmentUi(
                    id = id,
                    fileName = displayName,
                    mimeType = mime.ifBlank { "image/*" },
                    sizeBytes = actualSize,
                    kind = AttachmentKind.IMAGE,
                    summary = if (ocrText.isNotBlank()) "Image + ${ocrText.length} OCR chars" else "Image (${bmp.width}×${bmp.height})",
                    canSaveToKnowledge = ocrText.length >= 24
                )
                return@runCatching ReadFileAttachment(
                    ui = ui,
                    extractedText = ocrText,
                    bitmap = bmp
                )
            }

            // Read raw bytes safely up to MAX_FILE_BYTES
            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                readCappedBytes(input, MAX_FILE_BYTES.toInt())
            } ?: error("Couldn't open \"$displayName\".")
            val realSize = if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong()

            // 2. PDF
            if (mime.contains("pdf") || ext == "pdf") {
                val direct = KnowledgeDocumentImporter.extractPdfTextStrings(rawBytes)
                val pdfText = if (direct.length >= 60) direct else extractPdfOcr(context, uri)
                val trimmed = pdfText.take(MAX_TEXT_CHARS).trim()
                val summary = if (trimmed.isNotBlank()) {
                    "PDF (${formatSize(realSize)}, ${trimmed.length} chars)"
                } else {
                    "PDF (${formatSize(realSize)}, no readable text extracted)"
                }
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = "application/pdf",
                        sizeBytes = realSize,
                        kind = AttachmentKind.DOCUMENT,
                        summary = summary,
                        canSaveToKnowledge = trimmed.isNotBlank()
                    ),
                    extractedText = trimmed
                )
            }

            // 3. Office / E-book ZIP-XML (.docx, .xlsx, .pptx, .odt, .epub)
            if (ext in officeXmlExtensions ||
                mime.contains("wordprocessingml") ||
                mime.contains("spreadsheetml") ||
                mime.contains("presentationml") ||
                mime.contains("opendocument") ||
                mime.contains("epub")
            ) {
                val extracted = extractOfficeXmlText(rawBytes, ext).take(MAX_TEXT_CHARS).trim()
                val summary = if (extracted.isNotBlank()) {
                    "${ext.uppercase(Locale.ROOT).ifBlank { "Doc" }} (${formatSize(realSize)}, ${extracted.length} chars)"
                } else {
                    "${ext.uppercase(Locale.ROOT).ifBlank { "Doc" }} (${formatSize(realSize)}, empty or encrypted)"
                }
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = mime.ifBlank { "application/octet-stream" },
                        sizeBytes = realSize,
                        kind = AttachmentKind.DOCUMENT,
                        summary = summary,
                        canSaveToKnowledge = extracted.isNotBlank()
                    ),
                    extractedText = extracted
                )
            }

            // 4. RTF
            if (ext == "rtf" || mime.contains("rtf")) {
                val plain = stripRtf(String(rawBytes, Charsets.UTF_8)).take(MAX_TEXT_CHARS).trim()
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = mime.ifBlank { "application/rtf" },
                        sizeBytes = realSize,
                        kind = AttachmentKind.DOCUMENT,
                        summary = "RTF (${formatSize(realSize)})",
                        canSaveToKnowledge = plain.isNotBlank()
                    ),
                    extractedText = plain
                )
            }

            // 5. ZIP / Archive
            if (ext == "zip" || ext == "jar" || ext == "apk" || mime == "application/zip") {
                val listing = summarizeZipArchive(rawBytes).take(MAX_TEXT_CHARS).trim()
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = mime.ifBlank { "application/zip" },
                        sizeBytes = realSize,
                        kind = AttachmentKind.ARCHIVE,
                        summary = "Archive (${formatSize(realSize)})",
                        canSaveToKnowledge = false
                    ),
                    extractedText = listing
                )
            }

            // 6. Plain text / code / markup / UTF-8 sniff
            if (mime.startsWith("text/") ||
                mime.contains("json") ||
                mime.contains("xml") ||
                mime.contains("javascript") ||
                mime.contains("csv") ||
                ext in textOrCodeExtensions ||
                looksLikeUtf8Text(rawBytes)
            ) {
                val content = String(rawBytes, Charsets.UTF_8).take(MAX_TEXT_CHARS).trim()
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = mime.ifBlank { "text/plain" },
                        sizeBytes = realSize,
                        kind = AttachmentKind.CODE_TEXT,
                        summary = "${ext.uppercase(Locale.ROOT).ifBlank { "Text" }} (${formatSize(realSize)}, ${content.length} chars)",
                        canSaveToKnowledge = content.isNotBlank()
                    ),
                    extractedText = content
                )
            }

            // 7. Audio / Video metadata
            if (mime.startsWith("audio/") || mime.startsWith("video/") ||
                ext in setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "mp4", "mov", "mkv", "webm")
            ) {
                val meta = readMediaMetadataSummary(context, uri, displayName, mime, realSize)
                return@runCatching ReadFileAttachment(
                    ui = PendingAttachmentUi(
                        id = id,
                        fileName = displayName,
                        mimeType = mime.ifBlank { "application/octet-stream" },
                        sizeBytes = realSize,
                        kind = AttachmentKind.MEDIA,
                        summary = "Media (${formatSize(realSize)})",
                        canSaveToKnowledge = false
                    ),
                    extractedText = meta
                )
            }

            // 8. Any other binary file: honest metadata summary
            val binaryNote = buildString {
                appendLine("File: $displayName")
                appendLine("Type: ${mime.ifBlank { "binary ($ext)" }}")
                appendLine("Size: ${formatSize(realSize)}")
                append("Note: This is a binary file format without plain-text content to read directly.")
            }
            ReadFileAttachment(
                ui = PendingAttachmentUi(
                    id = id,
                    fileName = displayName,
                    mimeType = mime.ifBlank { "application/octet-stream" },
                    sizeBytes = realSize,
                    kind = AttachmentKind.BINARY,
                    summary = "Binary (${formatSize(realSize)})",
                    canSaveToKnowledge = false
                ),
                extractedText = binaryNote
            )
        }
    }

    internal fun looksLikeUtf8Text(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 2048)
        var weirdControl = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D) {
                weirdControl++
            }
        }
        return weirdControl <= (sampleLen / 20)
    }

    internal fun extractOfficeXmlText(bytes: ByteArray, ext: String): String {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && sb.length < MAX_TEXT_CHARS) {
                    val name = entry.name.lowercase(Locale.ROOT)
                    val relevant = when (ext) {
                        "docx" -> name == "word/document.xml" || name.startsWith("word/header") || name.startsWith("word/footer")
                        "pptx" -> name.startsWith("ppt/slides/slide") && name.endsWith(".xml")
                        "xlsx" -> name == "xl/sharedstrings.xml" || (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                        "odt", "ods", "odp" -> name == "content.xml"
                        "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm")
                        else -> name.endsWith(".xml") || name.endsWith(".html")
                    }
                    if (!entry.isDirectory && relevant) {
                        val xml = readCappedBytes(zis, 512 * 1024).toString(Charsets.UTF_8)
                        val cleaned = stripXmlTags(xml)
                        if (cleaned.isNotBlank()) {
                            sb.append(cleaned).append('\n')
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return sb.toString().replace(Regex("\\s{2,}"), " ").trim()
    }

    internal fun stripXmlTags(xml: String): String {
        return xml
            .replace(Regex("</(w:p|p|w:tr|tr|text:p|text:h|div|li|h[1-6]|row|si)>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    internal fun stripRtf(rtf: String): String {
        return rtf
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\'[0-9a-fA-F]{2}"), " ")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
            .replace(Regex("[ \\t]+"), " ")
            .trim()
    }

    internal fun summarizeZipArchive(bytes: ByteArray): String {
        val entries = mutableListOf<String>()
        val previews = StringBuilder()
        var previewBudget = 1600
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 80) {
                    if (!entry.isDirectory) {
                        val sz = if (entry.size >= 0) " (${formatSize(entry.size)})" else ""
                        entries.add("• ${entry.name}$sz")
                        count++
                        val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (previewBudget > 80 && ext in textOrCodeExtensions) {
                            val raw = readCappedBytes(zis, minOf(previewBudget, 1024))
                            if (raw.isNotEmpty() && looksLikeUtf8Text(raw)) {
                                val text = raw.toString(Charsets.UTF_8).trim()
                                if (text.isNotBlank()) {
                                    val snippet = text.take(previewBudget)
                                    previews.append("\n--- ").append(entry.name).append(" ---\n")
                                    previews.append(snippet).append('\n')
                                    previewBudget -= snippet.length
                                }
                            }
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return if (entries.isEmpty()) {
            "Empty or unreadable ZIP archive."
        } else {
            buildString {
                append("Archive contents:\n")
                append(entries.joinToString("\n"))
                if (previews.isNotEmpty()) {
                    append("\n").append(previews.toString().trim())
                }
            }
        }
    }

    private fun readMediaMetadataSummary(
        context: Context,
        uri: Uri,
        displayName: String,
        mime: String,
        sizeBytes: Long
    ): String {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            buildString {
                appendLine("Media file: $displayName ($mime, ${formatSize(sizeBytes)})")
                if (!title.isNullOrBlank()) appendLine("Title: $title")
                if (!artist.isNullOrBlank()) appendLine("Artist: $artist")
                if (durationMs != null && durationMs > 0L) appendLine("Duration: ${durationMs / 1000}s")
                if (!w.isNullOrBlank() && !h.isNullOrBlank()) appendLine("Resolution: ${w}x$h")
            }.trim()
        } catch (_: Exception) {
            "Media file: $displayName ($mime, ${formatSize(sizeBytes)})"
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private suspend fun extractPdfOcr(context: Context, uri: Uri): String {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return ""
        val sb = StringBuilder()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(MAX_OCR_PAGES)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val w = (page.width * 1.4f).toInt().coerceIn(480, 1280)
                        val h = (page.height * 1.4f).toInt().coerceIn(480, 1600)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val ocr = OnDeviceScreenOcr.recognizeText(bmp)
                            if (ocr.isNotBlank()) {
                                sb.append("\n[Page ").append(i + 1).append("]\n").append(ocr)
                            }
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }
            }
        }
        return sb.toString().trim()
    }

    private fun readCappedBytes(input: java.io.InputStream, capBytes: Int): ByteArray {
        val buf = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < capBytes) {
            val r = input.read(buf, 0, minOf(buf.size, capBytes - total))
            if (r <= 0) break
            out.write(buf, 0, r)
            total += r
        }
        return out.toByteArray()
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
