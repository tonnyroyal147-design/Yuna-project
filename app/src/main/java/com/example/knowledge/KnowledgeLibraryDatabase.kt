package com.example.knowledge

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class KnowledgeDocument(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val chunkCount: Int,
    val importedAtMs: Long
)

data class KnowledgeChunkHit(
    val docId: String,
    val fileName: String,
    val chunkIndex: Int,
    val content: String
)

/**
 * Stage 7: Offline Knowledge Library backed by SQLite FTS4 full-text search.
 * All document text stays strictly on-device with zero network calls.
 */
class KnowledgeLibraryDatabase(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "yuna_knowledge_fts.db"
        private const val DB_VERSION = 1

        private const val TABLE_DOCS = "knowledge_docs"
        private const val TABLE_CHUNKS_FTS = "knowledge_chunks_fts"
        private const val CHUNK_SIZE_CHARS = 520
        private const val CHUNK_OVERLAP_CHARS = 90

        fun chunkDocumentText(text: String): List<String> {
            val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
            if (normalized.isBlank()) return emptyList()
            if (normalized.length <= CHUNK_SIZE_CHARS) return listOf(normalized)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < normalized.length) {
                var end = (start + CHUNK_SIZE_CHARS).coerceAtMost(normalized.length)
                if (end < normalized.length) {
                    val paraBreak = normalized.lastIndexOf("\n\n", end)
                    val lineBreak = normalized.lastIndexOf('\n', end)
                    val spaceBreak = normalized.lastIndexOf(' ', end)
                    val best = listOf(paraBreak, lineBreak, spaceBreak)
                        .firstOrNull { it > start + 180 }
                    if (best != null) end = best
                }
                val slice = normalized.substring(start, end).trim()
                if (slice.isNotBlank()) chunks += slice
                if (end >= normalized.length) break
                start = (end - CHUNK_OVERLAP_CHARS).coerceAtLeast(start + 1)
            }
            return chunks
        }

        fun buildFtsQuery(userQuery: String): String {
            val tokens = userQuery.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 2 && it !in STOP_WORDS }
                .distinct()
                .take(8)
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" OR ") { "${it}*" }
        }

        private val STOP_WORDS = setOf(
            "the", "and", "for", "that", "this", "with", "from", "what", "how",
            "does", "can", "you", "your", "are", "was", "were", "have", "has",
            "about", "into", "tell", "show", "give", "find", "use", "using"
        )
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DOCS (
                id TEXT PRIMARY KEY,
                file_name TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                size_bytes INTEGER NOT NULL,
                chunk_count INTEGER NOT NULL,
                imported_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS $TABLE_CHUNKS_FTS USING fts4(
                doc_id,
                file_name,
                chunk_index,
                content
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations go here.
    }

    fun upsertDocument(
        id: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        fullText: String,
        importedAtMs: Long = System.currentTimeMillis()
    ): KnowledgeDocument {
        val chunks = chunkDocumentText(fullText)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_CHUNKS_FTS, "doc_id = ?", arrayOf(id))
            db.delete(TABLE_DOCS, "id = ?", arrayOf(id))

            val docValues = ContentValues().apply {
                put("id", id)
                put("file_name", fileName)
                put("mime_type", mimeType)
                put("size_bytes", sizeBytes)
                put("chunk_count", chunks.size)
                put("imported_at_ms", importedAtMs)
            }
            db.insertOrThrow(TABLE_DOCS, null, docValues)

            chunks.forEachIndexed { idx, chunk ->
                val cv = ContentValues().apply {
                    put("doc_id", id)
                    put("file_name", fileName)
                    put("chunk_index", idx)
                    put("content", chunk)
                }
                db.insertOrThrow(TABLE_CHUNKS_FTS, null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return KnowledgeDocument(id, fileName, mimeType, sizeBytes, chunks.size, importedAtMs)
    }

    fun listDocuments(): List<KnowledgeDocument> {
        val db = readableDatabase
        val out = mutableListOf<KnowledgeDocument>()
        db.rawQuery(
            "SELECT id, file_name, mime_type, size_bytes, chunk_count, imported_at_ms FROM $TABLE_DOCS ORDER BY imported_at_ms DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out += KnowledgeDocument(
                    id = cursor.getString(0),
                    fileName = cursor.getString(1),
                    mimeType = cursor.getString(2),
                    sizeBytes = cursor.getLong(3),
                    chunkCount = cursor.getInt(4),
                    importedAtMs = cursor.getLong(5)
                )
            }
        }
        return out
    }

    fun deleteDocument(docId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_CHUNKS_FTS, "doc_id = ?", arrayOf(docId))
            db.delete(TABLE_DOCS, "id = ?", arrayOf(docId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun searchRelevantChunks(userQuery: String, limit: Int = 3): List<KnowledgeChunkHit> {
        val ftsQuery = buildFtsQuery(userQuery)
        if (ftsQuery.isBlank()) return emptyList()
        val db = readableDatabase
        val hits = mutableListOf<KnowledgeChunkHit>()
        runCatching {
            db.rawQuery(
                """
                SELECT doc_id, file_name, chunk_index, content
                FROM $TABLE_CHUNKS_FTS
                WHERE $TABLE_CHUNKS_FTS MATCH ?
                LIMIT ?
                """.trimIndent(),
                arrayOf(ftsQuery, limit.coerceIn(1, 10).toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    hits += KnowledgeChunkHit(
                        docId = cursor.getString(0),
                        fileName = cursor.getString(1),
                        chunkIndex = cursor.getInt(2),
                        content = cursor.getString(3)
                    )
                }
            }
        }
        return hits
    }
}
