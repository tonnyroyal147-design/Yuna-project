package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.PendingSkillProposal
import com.example.model.SkillPolicyGuard
import com.example.model.YunaSkill
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stores and loads Yuna Skills as individual JSON data files in app-private filesDir/skills/.
 * Enforces canonical path confinement and SkillPolicyGuard validation on every read/write/import.
 */
object SkillsStorageManager {

    private const val SKILLS_DIR = "skills"
    private const val MAX_SKILL_FILE_BYTES = 256 * 1024 // 256 KB cap for declarative JSON

    fun skillsDirectory(context: Context): File =
        File(context.filesDir, SKILLS_DIR).apply { mkdirs() }

    private fun skillFileForId(context: Context, id: String): File {
        val dir = skillsDirectory(context).canonicalFile
        val safeId = SkillPolicyGuard.sanitizeId(id)
        val file = File(dir, "$safeId.json").canonicalFile
        require(file.path.startsWith(dir.path + File.separator)) {
            "Skill path escapes skills directory."
        }
        return file
    }

    suspend fun loadAllSkills(context: Context): List<YunaSkill> = withContext(Dispatchers.IO) {
        val dir = skillsDirectory(context)
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
            .orEmpty()
        files.mapNotNull { file ->
            runCatching {
                if (file.length() > MAX_SKILL_FILE_BYTES) return@mapNotNull null
                val raw = file.readText(Charsets.UTF_8)
                SkillPolicyGuard.fromJson(raw, fallbackSource = "Saved file").getOrNull()
            }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }
    }

    suspend fun saveSkill(context: Context, skill: YunaSkill): Result<YunaSkill> =
        withContext(Dispatchers.IO) {
            runCatching {
                val validated = SkillPolicyGuard.validate(skill).getOrThrow()
                val file = skillFileForId(context, validated.id)
                val tmp = File(file.parentFile, "${file.name}.tmp").canonicalFile
                require(tmp.path.startsWith(skillsDirectory(context).canonicalPath + File.separator)) {
                    "Temp skill file escapes skills directory."
                }
                tmp.writeText(SkillPolicyGuard.toJson(validated).toString(2), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
                validated
            }
        }

    suspend fun deleteSkill(context: Context, skillId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = skillFileForId(context, skillId)
                if (file.exists()) file.delete() else true
            }.getOrDefault(false)
        }

    suspend fun parseSkillImportForApproval(
        context: Context,
        uri: Uri
    ): Result<PendingSkillProposal> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Could not read selected skill file.")
            val bytes = stream.use { input ->
                val out = ArrayList<Byte>()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_SKILL_FILE_BYTES) {
                        error("Skill file is too large (max 256 KB).")
                    }
                    for (i in 0 until read) out.add(buf[i])
                }
                out.toByteArray()
            }
            val rawText = String(bytes, Charsets.UTF_8)
            val parsed = SkillPolicyGuard.fromJson(rawText, fallbackSource = "Imported file").getOrThrow()
            SkillPolicyGuard.toProposal(parsed, isEdit = false).getOrThrow()
        }
    }
}
