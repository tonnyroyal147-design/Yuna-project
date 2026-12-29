package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class SavedVrmInfo(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long
)

/**
 * Safely copies and serves user-imported .vrm/.glb models from app-private storage
 * (`filesDir/vrm/active_yuna.vrm`) so Yuna automatically loads her saved 3D model on launch.
 */
object VrmStorageManager {
    private const val VRM_DIR_NAME = "vrm"
    const val ACTIVE_VRM_FILE_NAME = "active_yuna.vrm"

    private const val LEGACY_VRM_FILE_NAME = "yuna.vrm"

    fun getVrmDir(context: Context): File = File(context.filesDir, VRM_DIR_NAME).apply { mkdirs() }

    fun getActiveVrmFile(context: Context): File = File(getVrmDir(context), ACTIVE_VRM_FILE_NAME)

    fun getLegacyVrmFile(context: Context): File = File(context.filesDir, LEGACY_VRM_FILE_NAME)

    fun hasSavedVrm(context: Context): Boolean {
        val primary = getActiveVrmFile(context)
        if (primary.exists() && primary.isFile && primary.length() > 0L) return true
        val legacy = getLegacyVrmFile(context)
        return legacy.exists() && legacy.isFile && legacy.length() > 0L
    }

    fun saveVrmFromUri(context: Context, uri: Uri): SavedVrmInfo? {
        val resolver = context.contentResolver
        var displayName = "yuna.vrm"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
            }
        }
        val lower = displayName.lowercase()
        val hasVrmExt = lower.endsWith(".vrm") || lower.endsWith(".glb")

        val destDir = getVrmDir(context)
        val tmpFile = File(destDir, "$ACTIVE_VRM_FILE_NAME.tmp")
        val targetFile = File(destDir, ACTIVE_VRM_FILE_NAME)

        return runCatching {
            resolver.openInputStream(uri)?.use { input ->
                tmpFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return null

            if (tmpFile.length() <= 4L) {
                tmpFile.delete()
                return null
            }

            if (!hasVrmExt) {
                val header = ByteArray(4)
                val read = tmpFile.inputStream().use { it.read(header) }
                val isGlbMagic = read == 4 &&
                    header[0] == 'g'.code.toByte() &&
                    header[1] == 'l'.code.toByte() &&
                    header[2] == 'T'.code.toByte() &&
                    header[3] == 'F'.code.toByte()
                if (!isGlbMagic) {
                    tmpFile.delete()
                    return null
                }
                displayName = "$displayName.vrm"
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            SavedVrmInfo(
                fileName = displayName,
                filePath = targetFile.absolutePath,
                sizeBytes = targetFile.length()
            )
        }.getOrElse {
            runCatching { tmpFile.delete() }
            null
        }
    }

    fun resolveSafeLocalVrmFile(context: Context, requestedName: String): File? {
        val raw = requestedName.trim()
        if (raw.contains("..") || raw.contains('\\')) return null
        val clean = raw.removePrefix("/")
        if (clean != ACTIVE_VRM_FILE_NAME) return null
        val baseDir = getVrmDir(context).canonicalFile
        val target = File(baseDir, clean).canonicalFile
        if (!target.path.startsWith(baseDir.path + File.separator)) return null
        if (target.exists() && target.isFile && target.length() > 0L) return target
        val legacy = getLegacyVrmFile(context).canonicalFile
        if (legacy.parentFile == context.filesDir.canonicalFile &&
            legacy.exists() && legacy.isFile && legacy.length() > 0L
        ) {
            return legacy
        }
        return null
    }
}
