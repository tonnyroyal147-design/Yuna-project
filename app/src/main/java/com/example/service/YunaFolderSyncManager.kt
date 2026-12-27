package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.YunaMemory
import com.example.model.YunaMode
import com.example.model.YunaOutfit
import com.example.model.YunaRoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class FolderRestoreResult(
    val memory: YunaMemory?,
    val messages: List<ChatMessage>?,
    val selectedMode: YunaMode?,
    val selectedOutfit: YunaOutfit?,
    val selectedRoom: YunaRoom?
)

/**
 * Play-policy-compliant phone folder sync using Android Storage Access Framework
 * (OpenDocumentTree + DocumentsContract). Zero broad storage permissions required.
 * Mirrors Yuna's memory and chat history into `yuna_memory.json` and `yuna_chats.json`
 * inside the user-selected folder.
 */
class YunaFolderSyncManager(private val context: Context) {

    companion object {
        private const val TAG = "YunaFolderSync"
        private const val MEMORY_FILE = "yuna_memory.json"
        private const val CHATS_FILE = "yuna_chats.json"
        private const val JSON_MIME = "application/json"
    }

    fun persistFolderAccess(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not persist folder URI permission", e)
        }
    }

    fun releaseFolderAccess(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.releasePersistableUriPermission(treeUri, flags)
        } catch (_: Exception) {}
    }

    fun getDisplayFolderName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return docId.substringAfterLast(':').ifBlank { docId.ifBlank { "Selected folder" } }
    }

    suspend fun syncToFolder(
        treeUri: Uri,
        memory: YunaMemory,
        messages: List<ChatMessage>,
        mode: YunaMode,
        outfit: YunaOutfit,
        room: YunaRoom
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val memoryJson = JSONObject()
                .put("version", 1)
                .put("updatedAtMs", System.currentTimeMillis())
                .put("userName", memory.userName)
                .put("preferences", memory.preferences)
                .put("selectedMode", mode.id)
                .put("selectedOutfit", outfit.id)
                .put("selectedRoom", room.id)
                .toString(2)

            val chatArray = JSONArray()
            messages.filterNot { it.isError }.takeLast(120).forEach { msg ->
                chatArray.put(
                    JSONObject()
                        .put("id", msg.id)
                        .put("sender", msg.sender.name)
                        .put("text", msg.text)
                        .put("ts", msg.timestampMs)
                        .put("screen", msg.hasScreenAttachment)
                )
            }
            val chatsJson = JSONObject()
                .put("version", 1)
                .put("updatedAtMs", System.currentTimeMillis())
                .put("messages", chatArray)
                .toString(2)

            val okMem = writeTextFile(treeUri, MEMORY_FILE, memoryJson)
            val okChat = writeTextFile(treeUri, CHATS_FILE, chatsJson)
            okMem && okChat
        } catch (e: Exception) {
            Log.e(TAG, "Folder sync failed", e)
            false
        }
    }

    suspend fun restoreFromFolder(treeUri: Uri): FolderRestoreResult? = withContext(Dispatchers.IO) {
        try {
            val memText = readTextFile(treeUri, MEMORY_FILE)
            val chatText = readTextFile(treeUri, CHATS_FILE)
            if (memText == null && chatText == null) return@withContext null

            var memory: YunaMemory? = null
            var mode: YunaMode? = null
            var outfit: YunaOutfit? = null
            var room: YunaRoom? = null

            if (!memText.isNullOrBlank()) {
                val obj = JSONObject(memText)
                memory = YunaMemory(
                    userName = obj.optString("userName"),
                    preferences = obj.optString("preferences")
                )
                obj.optString("selectedMode").takeIf { it.isNotBlank() }?.let {
                    mode = YunaMode.fromId(it)
                }
                obj.optString("selectedOutfit").takeIf { it.isNotBlank() }?.let {
                    outfit = YunaOutfit.fromId(it)
                }
                obj.optString("selectedRoom").takeIf { it.isNotBlank() }?.let {
                    room = YunaRoom.fromId(it)
                }
            }

            val messages = if (!chatText.isNullOrBlank()) {
                val root = JSONObject(chatText)
                val arr = root.optJSONArray("messages") ?: JSONArray()
                buildList<ChatMessage> {
                    for (i in 0 until arr.length()) {
                        val o: JSONObject = arr.optJSONObject(i) ?: continue
                        val sender = runCatching {
                            MessageSender.valueOf(o.optString("sender", MessageSender.YUNA.name))
                        }.getOrDefault(MessageSender.YUNA)
                        add(
                            ChatMessage(
                                id = o.optString("id"),
                                sender = sender,
                                text = o.optString("text"),
                                timestampMs = o.optLong("ts", System.currentTimeMillis()),
                                hasScreenAttachment = o.optBoolean("screen", false)
                            )
                        )
                    }
                }
            } else null

            FolderRestoreResult(
                memory = memory,
                messages = messages,
                selectedMode = mode,
                selectedOutfit = outfit,
                selectedRoom = room
            )
        } catch (e: Exception) {
            Log.e(TAG, "Folder restore failed", e)
            null
        }
    }

    private fun findChildUri(treeUri: Uri, displayName: String): Uri? {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                if (name == displayName && idCol >= 0) {
                    val docId = cursor.getString(idCol)
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return null
    }

    private fun writeTextFile(treeUri: Uri, fileName: String, content: String): Boolean {
        val resolver = context.contentResolver
        val existing = findChildUri(treeUri, fileName)
        val targetUri = existing ?: run {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            DocumentsContract.createDocument(resolver, parentUri, JSON_MIME, fileName)
        } ?: return false

        resolver.openOutputStream(targetUri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
            return true
        }
        return false
    }

    private fun readTextFile(treeUri: Uri, fileName: String): String? {
        val docUri = findChildUri(treeUri, fileName) ?: return null
        return context.contentResolver.openInputStream(docUri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
        }
    }
}
