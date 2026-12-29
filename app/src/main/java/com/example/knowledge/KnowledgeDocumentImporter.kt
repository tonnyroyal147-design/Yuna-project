package com.example.knowledge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.service.OnDeviceScreenOcr
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stage 7: Imports .txt, .md, and .pdf files offline via zero-permission Storage Access Framework.
 * - For PDFs, tries fast pure-Kotlin text/FlateDecode extraction first.
 * - If no embedded text is found (e.g., scanned PDF), renders pages locally with PdfRenderer
 *   and runs on-device ML Kit OCR (capped at 12 pages for memory safety).
 */
object KnowledgeDocumentImporter {

    private const val MAX_FILE_BYTES = 18L * 1024L * 1024L // 18 MB safety cap
    private const val MAX_OCR_PAGES = 12

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        db: KnowledgeLibraryDatabase
    ): Result<KnowledgeDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "guide.txt"
            var sizeBytes = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
            require(sizeBytes <= MAX_FILE_BYTES) { "File is larger than 18 MB — please import a smaller guide." }
            val mimeType = resolver.getType(uri).orEmpty()
            val lowerName = displayName.lowercase()
            val isPdf = mimeType.contains("pdf", ignoreCase = true) || lowerName.endsWith(".pdf")

            val extractedText = if (isPdf) {
                val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Couldn't open PDF file.")
                val direct = extractPdfTextStrings(rawBytes)
                if (direct.length >= 60) {
                    direct
                } else {
                    extractPdfViaOnDeviceOcr(context, uri)
                }
            } else {
                val universal = UniversalFileReader.readFromUri(context, uri).getOrNull()
                val uniText = universal?.extractedText
                universal?.bitmap?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
                if (!uniText.isNullOrBlank()) {
                    uniText
                } else {
                    resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Couldn't read text from file.")
                }
            }

            require(extractedText.isNotBlank()) { "No readable text found in \"$displayName\"." }
            val docId = "doc_${UUID.randomUUID().toString().take(10)}"
            val actualSize = if (sizeBytes > 0L) sizeBytes else extractedText.toByteArray().size.toLong()
            db.upsertDocument(
                id = docId,
                fileName = displayName,
                mimeType = if (isPdf) "application/pdf" else (mimeType.ifBlank { "text/plain" }),
                sizeBytes = actualSize,
                fullText = extractedText
            )
        }
    }

    /**
     * Extracts literal PDF text operators (Tj / TJ) from uncompressed or FlateDecode streams.
     */
    fun extractPdfTextStrings(bytes: ByteArray): String {
        val sb = StringBuilder()
        val rawAscii = String(bytes, Charsets.ISO_8859_1)

        // 1. Direct literal strings inside uncompressed text streams
        appendLiteralStrings(rawAscii, sb)

        // 2. Try inflating FlateDecode streams
        var searchPos = 0
        val streamMarker = "stream"
        val endMarker = "endstream"
        while (searchPos < rawAscii.length) {
            val sIdx = rawAscii.indexOf(streamMarker, searchPos)
            if (sIdx < 0) break
            var dataStart = sIdx + streamMarker.length
            if (dataStart < bytes.size && bytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < bytes.size && bytes[dataStart] == '\n'.code.toByte()) dataStart++
            val eIdx = rawAscii.indexOf(endMarker, dataStart)
            if (eIdx < 0) break
            val headerStart = (sIdx - 220).coerceAtLeast(0)
            val header = rawAscii.substring(headerStart, sIdx)
            if (header.contains("FlateDecode", ignoreCase = true) && eIdx > dataStart) {
                val slice = bytes.copyOfRange(dataStart, eIdx)
                runCatching {
                    InflaterInputStream(slice.inputStream()).use { inf ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        var total = 0
                        while (total < 262_144) {
                            val read = inf.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        appendLiteralStrings(String(out.toByteArray(), Charsets.ISO_8859_1), sb)
                    }
                }
            }
            searchPos = eIdx + endMarker.length
        }
        return sb.toString().replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun appendLiteralStrings(content: String, out: StringBuilder) {
        val tjRegex = Regex("\\(([^()\\\\]{2,180})\\)\\s*Tj")
        tjRegex.findAll(content).forEach { m ->
            val chunk = m.groupValues[1].trim()
            if (chunk.any { it.isLetterOrDigit() }) {
                out.append(chunk).append(' ')
            }
        }
        val arrayRegex = Regex("\\[(.*?)\\]\\s*TJ")
        val innerRegex = Regex("\\(([^()\\\\]{1,120})\\)")
        arrayRegex.findAll(content).forEach { arr ->
            val piece = innerRegex.findAll(arr.groupValues[1])
                .joinToString("") { it.groupValues[1] }
                .trim()
            if (piece.length >= 2 && piece.any { it.isLetterOrDigit() }) {
                out.append(piece).append(' ')
            }
        }
    }

    private suspend fun extractPdfViaOnDeviceOcr(context: Context, uri: Uri): String {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return ""
        val sb = StringBuilder()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount.coerceAtMost(MAX_OCR_PAGES)
                for (i in 0 until pageCount) {
                    renderer.openPage(i).use { page ->
                        val w = (page.width * 1.5f).toInt().coerceIn(480, 1400)
                        val h = (page.height * 1.5f).toInt().coerceIn(480, 1800)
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
}
