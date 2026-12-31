package com.example.service

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CallJournalSnapshot(
    val entries: List<CallEventLog>,
    val people: List<CallerPersonProfile>,
    val filePath: String,
    val fileSizeBytes: Long,
    val documentText: String
)

/**
 * Maintains Yuna's on-device Call Journal document (`call_journal/yuna_call_journal.md`)
 * plus structured JSON backing files for fast updates and learned caller profiles.
 *
 * Every call made, received, or answered records Date, Time, Direction, Caller Name,
 * Phone/Handle, Platform, Relationship, Details/Notes, and optional explicit Voice Note memo.
 */
object CallJournalDocumentStore {

    private const val DIR_NAME = "call_journal"
    private const val MEMOS_DIR_NAME = "memos"
    const val DOCUMENT_FILE_NAME = "yuna_call_journal.md"
    private const val ENTRIES_FILE_NAME = "yuna_call_entries.json"
    private const val PEOPLE_FILE_NAME = "yuna_call_people.json"
    private const val MAX_ENTRIES = 200
    private const val MAX_PEOPLE = 120

    private val lock = Any()
    private val dateFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val timeFmt = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }

    private var activeRecorder: MediaRecorder? = null
    private var activeMemoFile: File? = null
    private var activeMemoCallId: String = ""
    private var activePlayer: MediaPlayer? = null

    fun journalDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun memosDir(context: Context): File =
        File(journalDir(context), MEMOS_DIR_NAME).apply { mkdirs() }

    fun documentFile(context: Context): File =
        File(journalDir(context), DOCUMENT_FILE_NAME)

    private fun entriesFile(context: Context): File =
        File(journalDir(context), ENTRIES_FILE_NAME)

    private fun peopleFile(context: Context): File =
        File(journalDir(context), PEOPLE_FILE_NAME)

    fun loadSnapshot(context: Context): CallJournalSnapshot = synchronized(lock) {
        val entries = readEntries(entriesFile(context))
        val people = readPeople(peopleFile(context))
        val docFile = documentFile(context)
        val docText = if (docFile.exists()) {
            runCatching { docFile.readText(Charsets.UTF_8) }.getOrElse {
                renderMarkdownDocument(people, entries)
            }
        } else {
            val rendered = renderMarkdownDocument(people, entries)
            writeAtomic(docFile, rendered)
            rendered
        }
        CallJournalSnapshot(
            entries = entries,
            people = people,
            filePath = docFile.absolutePath,
            fileSizeBytes = docFile.length(),
            documentText = docText
        )
    }

    fun appendCallEntry(context: Context, rawEntry: CallEventLog): CallJournalSnapshot = synchronized(lock) {
        val existingEntries = readEntries(entriesFile(context))
        val existingPeople = readPeople(peopleFile(context)).toMutableList()

        val matchedPerson = findMatchingPersonInList(
            existingPeople,
            rawEntry.phoneNumber.ifBlank { rawEntry.callerLabel }
        ) ?: findMatchingPersonInList(existingPeople, rawEntry.callerLabel)

        val resolvedName = when {
            rawEntry.callerLabel.isNotBlank() &&
                !rawEntry.callerLabel.equals(rawEntry.phoneNumber, ignoreCase = true) &&
                !rawEntry.callerLabel.equals("Private Caller", ignoreCase = true) -> rawEntry.callerLabel.trim()
            matchedPerson != null && matchedPerson.displayName.isNotBlank() -> matchedPerson.displayName
            else -> rawEntry.callerLabel.ifBlank { rawEntry.phoneNumber.ifBlank { "Unknown Caller" } }
        }
        val resolvedRelationship = rawEntry.relationship.trim().ifBlank { matchedPerson?.relationship.orEmpty() }
        val entry = rawEntry.copy(
            callerLabel = resolvedName.take(80),
            relationship = resolvedRelationship.take(60),
            platform = rawEntry.platform.trim().ifBlank { CallPlatform.PHONE.displayName }.take(32),
            direction = rawEntry.direction.trim().ifBlank { "Incoming" }.take(24),
            notes = rawEntry.notes.trim().take(500)
        )

        val updatedEntries = (listOf(entry) + existingEntries.filterNot { it.id == entry.id }).take(MAX_ENTRIES)

        // Update or learn caller person profile (skip synthetic test previews unless caller named/numbered)
        val shouldLearnPerson = entry.phoneNumber.isNotBlank() ||
            (!entry.callerLabel.equals("Private Caller", ignoreCase = true) &&
                !entry.callerLabel.startsWith("Preview (", ignoreCase = true))
        if (shouldLearnPerson) {
            mergePersonFromCall(existingPeople, entry, matchedPerson)
        }

        val updatedPeople = existingPeople
            .sortedByDescending { it.lastCalledAtMs }
            .take(MAX_PEOPLE)

        return persistAndRender(context, updatedEntries, updatedPeople)
    }

    fun upsertPersonProfile(context: Context, profile: CallerPersonProfile): CallJournalSnapshot = synchronized(lock) {
        val entries = readEntries(entriesFile(context))
        val people = readPeople(peopleFile(context)).toMutableList()
        val cleanProfile = profile.copy(
            id = profile.id.ifBlank { "person_${UUID.randomUUID().toString().take(8)}" },
            displayName = profile.displayName.trim().ifBlank { "Unnamed Contact" }.take(80),
            phoneOrHandle = profile.phoneOrHandle.trim().take(60),
            relationship = profile.relationship.trim().take(60),
            preferredPlatform = profile.preferredPlatform.trim().ifBlank { CallPlatform.PHONE.displayName }.take(32),
            notes = profile.notes.trim().take(500),
            callCount = profile.callCount.coerceAtLeast(1)
        )
        val idx = people.indexOfFirst { it.id == cleanProfile.id }
        if (idx >= 0) {
            people[idx] = cleanProfile
        } else {
            people.add(0, cleanProfile)
        }
        val sortedPeople = people.sortedByDescending { it.lastCalledAtMs }.take(MAX_PEOPLE)
        return persistAndRender(context, entries, sortedPeople)
    }

    fun deletePersonProfile(context: Context, personId: String): CallJournalSnapshot = synchronized(lock) {
        val entries = readEntries(entriesFile(context))
        val people = readPeople(peopleFile(context)).filterNot { it.id == personId }
        return persistAndRender(context, entries, people)
    }

    fun updateEntryDetails(
        context: Context,
        entryId: String,
        callerName: String? = null,
        relationship: String? = null,
        notes: String? = null,
        memoAudioPath: String? = null
    ): CallJournalSnapshot = synchronized(lock) {
        val entries = readEntries(entriesFile(context)).toMutableList()
        val people = readPeople(peopleFile(context)).toMutableList()
        val idx = entries.indexOfFirst { it.id == entryId }
        if (idx < 0) return loadSnapshot(context)

        val current = entries[idx]
        val updated = current.copy(
            callerLabel = callerName?.trim()?.takeIf { it.isNotBlank() }?.take(80) ?: current.callerLabel,
            relationship = relationship?.trim()?.take(60) ?: current.relationship,
            notes = notes?.trim()?.take(500) ?: current.notes,
            memoAudioPath = memoAudioPath?.trim() ?: current.memoAudioPath
        )
        entries[idx] = updated

        val matched = findMatchingPersonInList(people, updated.phoneNumber.ifBlank { updated.callerLabel })
            ?: findMatchingPersonInList(people, current.callerLabel)
        if (matched != null) {
            val pIdx = people.indexOfFirst { it.id == matched.id }
            if (pIdx >= 0) {
                val mergedNotes = mergeNotes(matched.notes, updated.notes)
                people[pIdx] = matched.copy(
                    displayName = if (callerName != null && callerName.isNotBlank()) updated.callerLabel else matched.displayName,
                    relationship = updated.relationship.ifBlank { matched.relationship },
                    notes = mergedNotes,
                    preferredPlatform = updated.platform.ifBlank { matched.preferredPlatform }
                )
            }
        } else if (updated.callerLabel.isNotBlank() && !updated.callerLabel.startsWith("Preview (")) {
            mergePersonFromCall(people, updated, null)
        }

        return persistAndRender(context, entries, people.sortedByDescending { it.lastCalledAtMs }.take(MAX_PEOPLE))
    }

    fun clearAll(context: Context): CallJournalSnapshot = synchronized(lock) {
        stopMemoPlayback()
        runCatching { memosDir(context).listFiles()?.forEach { it.delete() } }
        return persistAndRender(context, emptyList(), emptyList())
    }

    fun findMatchingPerson(context: Context, query: String): CallerPersonProfile? = synchronized(lock) {
        findMatchingPersonInList(readPeople(peopleFile(context)), query)
    }

    fun buildCallerKnowledgeSummary(context: Context): String = synchronized(lock) {
        val people = readPeople(peopleFile(context))
        val entries = readEntries(entriesFile(context)).take(8)
        if (people.isEmpty() && entries.isEmpty()) return ""
        return buildString {
            if (people.isNotEmpty()) {
                append("Known callers & people from your local call journal: ")
                people.take(16).forEachIndexed { i, p ->
                    if (i > 0) append("; ")
                    append(p.displayName)
                    if (p.relationship.isNotBlank()) append(" (${p.relationship})")
                    if (p.preferredPlatform.isNotBlank()) append(" via ${p.preferredPlatform}")
                    if (p.phoneOrHandle.isNotBlank()) append(" [${p.phoneOrHandle}]")
                    if (p.notes.isNotBlank()) append(" — ${p.notes.take(80)}")
                }
                append(". ")
            }
            if (entries.isNotEmpty()) {
                append("Recent calls: ")
                entries.take(5).forEachIndexed { i, e ->
                    if (i > 0) append("; ")
                    val date = dateFmt.get()?.format(Date(e.timestampMs)).orEmpty()
                    val time = timeFmt.get()?.format(Date(e.timestampMs)).orEmpty()
                    append("${e.direction} ${e.callerLabel} on ${e.platform} ($date $time)")
                    if (e.notes.isNotBlank()) append(" note: ${e.notes.take(60)}")
                }
                append(".")
            }
        }
    }

    fun exportToUri(context: Context, destinationUri: Uri): Result<Long> = runCatching {
        val snap = loadSnapshot(context)
        val docFile = File(snap.filePath)
        val bytes = docFile.readBytes()
        context.applicationContext.contentResolver.openOutputStream(destinationUri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("Couldn't open destination file.")
        bytes.size.toLong()
    }

    fun createShareIntent(context: Context): Result<Intent> = runCatching {
        val docFile = documentFile(context)
        if (!docFile.exists()) {
            loadSnapshot(context)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            docFile
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Yuna Call Journal")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Starts recording an explicit user-triggered call note memo (saved locally as `.m4a`).
     */
    fun startCallMemoRecording(context: Context, callId: String): Result<File> = runCatching {
        stopCallMemoRecording()
        stopMemoPlayback()
        val safeId = callId.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "note" }
        val file = File(memosDir(context), "memo_${safeId}_${System.currentTimeMillis()}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(96_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        activeRecorder = recorder
        activeMemoFile = file
        activeMemoCallId = callId
        file
    }

    fun stopCallMemoRecording(): Pair<String, File>? {
        val file = activeMemoFile
        val callId = activeMemoCallId
        val recorder = activeRecorder
        activeRecorder = null
        activeMemoFile = null
        activeMemoCallId = ""
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        return if (file != null && file.exists() && file.length() > 512L) {
            callId to file
        } else {
            runCatching { file?.delete() }
            null
        }
    }

    fun playCallMemo(audioPath: String, onFinished: () -> Unit = {}): Boolean {
        stopMemoPlayback()
        val file = File(audioPath)
        if (!file.exists()) return false
        return runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopMemoPlayback()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    stopMemoPlayback()
                    onFinished()
                    true
                }
                prepare()
                start()
            }
            activePlayer = player
            true
        }.getOrDefault(false)
    }

    fun stopMemoPlayback() {
        val player = activePlayer
        activePlayer = null
        if (player != null) {
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    internal fun renderMarkdownDocument(
        people: List<CallerPersonProfile>,
        entries: List<CallEventLog>
    ): String {
        val nowDate = dateFmt.get()?.format(Date()).orEmpty()
        val nowTime = timeFmt.get()?.format(Date()).orEmpty()
        return buildString {
            appendLine("# Yuna Call Journal")
            appendLine()
            appendLine("Updated: $nowDate $nowTime")
            appendLine("Total Calls Logged: ${entries.size}")
            appendLine("People Learned: ${people.size}")
            appendLine()
            appendLine("---")
            appendLine()
            appendLine("## People I Know")
            if (people.isEmpty()) {
                appendLine("_No callers saved yet. Yuna updates this section automatically as you place, receive, or log calls._")
            } else {
                for (person in people) {
                    val lastDate = dateFmt.get()?.format(Date(person.lastCalledAtMs)).orEmpty()
                    val lastTime = timeFmt.get()?.format(Date(person.lastCalledAtMs)).orEmpty()
                    appendLine("### ${person.displayName}")
                    if (person.relationship.isNotBlank()) appendLine("- **Relationship:** ${person.relationship}")
                    if (person.phoneOrHandle.isNotBlank()) appendLine("- **Phone / Handle:** ${person.phoneOrHandle}")
                    appendLine("- **Preferred Platform:** ${person.preferredPlatform}")
                    appendLine("- **Calls:** ${person.callCount} (Last: $lastDate $lastTime)")
                    if (person.notes.isNotBlank()) appendLine("- **Details Learned:** ${person.notes}")
                    appendLine()
                }
            }
            appendLine("---")
            appendLine()
            appendLine("## Call History")
            if (entries.isEmpty()) {
                appendLine("_No calls recorded yet._")
            } else {
                for (entry in entries) {
                    val date = dateFmt.get()?.format(Date(entry.timestampMs)).orEmpty()
                    val time = timeFmt.get()?.format(Date(entry.timestampMs)).orEmpty()
                    appendLine("### $date $time — ${entry.callerLabel}")
                    appendLine("- **Direction:** ${entry.direction}")
                    appendLine("- **Platform:** ${entry.platform}")
                    if (entry.phoneNumber.isNotBlank()) appendLine("- **Number / Handle:** ${entry.phoneNumber}")
                    if (entry.relationship.isNotBlank()) appendLine("- **Relationship:** ${entry.relationship}")
                    appendLine("- **Language:** ${entry.languageName} (${entry.languageCode})")
                    appendLine("- **Action:** ${entry.actionTaken}")
                    if (entry.notes.isNotBlank()) appendLine("- **Details / Notes:** ${entry.notes}")
                    if (entry.memoAudioPath.isNotBlank()) {
                        appendLine("- **Voice Note File:** ${File(entry.memoAudioPath).name}")
                    }
                    appendLine()
                }
            }
        }
    }

    private fun mergePersonFromCall(
        people: MutableList<CallerPersonProfile>,
        entry: CallEventLog,
        existing: CallerPersonProfile?
    ) {
        if (existing != null) {
            val idx = people.indexOfFirst { it.id == existing.id }
            if (idx >= 0) {
                people[idx] = existing.copy(
                    displayName = if (
                        existing.displayName.isBlank() ||
                        existing.displayName == existing.phoneOrHandle
                    ) entry.callerLabel else existing.displayName,
                    phoneOrHandle = existing.phoneOrHandle.ifBlank { entry.phoneNumber },
                    relationship = existing.relationship.ifBlank { entry.relationship },
                    preferredPlatform = entry.platform.ifBlank { existing.preferredPlatform },
                    notes = mergeNotes(existing.notes, entry.notes),
                    callCount = existing.callCount + 1,
                    lastCalledAtMs = maxOf(existing.lastCalledAtMs, entry.timestampMs)
                )
            }
        } else {
            people.add(
                0,
                CallerPersonProfile(
                    id = "person_${UUID.randomUUID().toString().take(8)}",
                    displayName = entry.callerLabel,
                    phoneOrHandle = entry.phoneNumber,
                    relationship = entry.relationship,
                    preferredPlatform = entry.platform.ifBlank { CallPlatform.PHONE.displayName },
                    notes = entry.notes,
                    callCount = 1,
                    lastCalledAtMs = entry.timestampMs
                )
            )
        }
    }

    private fun mergeNotes(existing: String, incoming: String): String {
        val a = existing.trim()
        val b = incoming.trim()
        return when {
            b.isBlank() -> a
            a.isBlank() -> b
            a.contains(b, ignoreCase = true) -> a
            else -> "$a | $b".take(500)
        }
    }

    private fun findMatchingPersonInList(
        people: List<CallerPersonProfile>,
        query: String
    ): CallerPersonProfile? {
        val q = query.trim()
        if (q.isBlank()) return null
        val digits = normalizePhoneDigits(q)
        val qLower = q.lowercase().removePrefix("@")
        return people.firstOrNull { p ->
            val pName = p.displayName.lowercase()
            val pHandle = p.phoneOrHandle.lowercase().removePrefix("@")
            val pRel = p.relationship.lowercase()
            val pDigits = normalizePhoneDigits(p.phoneOrHandle)
            pName == qLower ||
                (pHandle.isNotBlank() && pHandle == qLower) ||
                (pRel.isNotBlank() && pRel == qLower) ||
                (digits.length >= 6 && pDigits.isNotBlank() &&
                    (pDigits == digits || pDigits.endsWith(digits.takeLast(7)) || digits.endsWith(pDigits.takeLast(7))))
        } ?: people.firstOrNull { p ->
            qLower.length >= 3 && (p.displayName.lowercase().contains(qLower) || p.relationship.lowercase() == qLower)
        }
    }

    private fun normalizePhoneDigits(raw: String): String =
        raw.filter { it.isDigit() }

    private fun persistAndRender(
        context: Context,
        entries: List<CallEventLog>,
        people: List<CallerPersonProfile>
    ): CallJournalSnapshot {
        writeAtomic(entriesFile(context), encodeEntries(entries))
        writeAtomic(peopleFile(context), encodePeople(people))
        val docFile = documentFile(context)
        val rendered = renderMarkdownDocument(people, entries)
        writeAtomic(docFile, rendered)
        return CallJournalSnapshot(
            entries = entries,
            people = people,
            filePath = docFile.absolutePath,
            fileSizeBytes = docFile.length(),
            documentText = rendered
        )
    }

    private fun writeAtomic(file: File, content: String) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        runCatching {
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun encodeEntries(entries: List<CallEventLog>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("ts", e.timestampMs)
                    .put("label", e.callerLabel)
                    .put("phone", e.phoneNumber)
                    .put("lang", e.languageCode)
                    .put("langName", e.languageName)
                    .put("action", e.actionTaken)
                    .put("greeting", e.greetingUsed)
                    .put("platform", e.platform)
                    .put("direction", e.direction)
                    .put("relationship", e.relationship)
                    .put("notes", e.notes)
                    .put("memo", e.memoAudioPath)
            )
        }
        return arr.toString()
    }

    private fun readEntries(file: File): List<CallEventLog> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        CallEventLog(
                            id = id,
                            timestampMs = o.optLong("ts", 0L),
                            callerLabel = o.optString("label").ifBlank { "Caller" },
                            phoneNumber = o.optString("phone"),
                            languageCode = o.optString("lang").ifBlank { "en-US" },
                            languageName = o.optString("langName").ifBlank { "English" },
                            actionTaken = o.optString("action").ifBlank { "Logged" },
                            greetingUsed = o.optString("greeting"),
                            platform = o.optString("platform").ifBlank { CallPlatform.PHONE.displayName },
                            direction = o.optString("direction").ifBlank { "Incoming" },
                            relationship = o.optString("relationship"),
                            notes = o.optString("notes"),
                            memoAudioPath = o.optString("memo")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePeople(people: List<CallerPersonProfile>): String {
        val arr = JSONArray()
        for (p in people) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.displayName)
                    .put("phone", p.phoneOrHandle)
                    .put("rel", p.relationship)
                    .put("platform", p.preferredPlatform)
                    .put("notes", p.notes)
                    .put("count", p.callCount)
                    .put("lastTs", p.lastCalledAtMs)
            )
        }
        return arr.toString()
    }

    private fun readPeople(file: File): List<CallerPersonProfile> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        CallerPersonProfile(
                            id = id,
                            displayName = o.optString("name").ifBlank { "Contact" },
                            phoneOrHandle = o.optString("phone"),
                            relationship = o.optString("rel"),
                            preferredPlatform = o.optString("platform").ifBlank { CallPlatform.PHONE.displayName },
                            notes = o.optString("notes"),
                            callCount = o.optInt("count", 1).coerceAtLeast(1),
                            lastCalledAtMs = o.optLong("lastTs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
