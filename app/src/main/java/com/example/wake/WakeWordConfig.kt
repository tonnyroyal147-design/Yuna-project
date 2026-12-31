package com.example.wake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sqrt

enum class WakeWordRuntimeStatus {
    OFF,
    LISTENING_VOSK,
    LISTENING_LOCAL,
    HEARING_COMMAND,
    PAUSED_LOW_BATTERY,
    ERROR
}

object WakeWordStateHolder {
    private val _status = MutableStateFlow(WakeWordRuntimeStatus.OFF)
    val status: StateFlow<WakeWordRuntimeStatus> = _status.asStateFlow()

    private val _lastTranscript = MutableStateFlow<String?>(null)
    val lastTranscript: StateFlow<String?> = _lastTranscript.asStateFlow()

    private val _stopRequestedByNotif = MutableStateFlow(0L)
    val stopRequestedByNotif: StateFlow<Long> = _stopRequestedByNotif.asStateFlow()

    fun setStatus(next: WakeWordRuntimeStatus) {
        _status.value = next
    }

    fun emitTranscript(text: String) {
        _lastTranscript.value = text
    }

    fun notifyStoppedFromNotification() {
        _status.value = WakeWordRuntimeStatus.OFF
        _stopRequestedByNotif.value = System.currentTimeMillis()
    }
}

object WakeWordPolicy {
    const val LOW_BATTERY_THRESHOLD_PCT = 15

    fun shouldPauseForBattery(
        pauseOnLowBattery: Boolean,
        batteryPercent: Int,
        isCharging: Boolean
    ): Boolean = pauseOnLowBattery && !isCharging && batteryPercent in 0..LOW_BATTERY_THRESHOLD_PCT
}

/**
 * Pure-Kotlin, strictly in-memory wake-word detector.
 * - `isWakePhraseMatch` validates Vosk JSON / text output against target wake phrases.
 * - `processPcmFrame` is a zero-asset acoustic fallback using an adaptive ambient noise floor,
 *   human-speech ZCR band filtering, and two-syllable burst cadence ("Hey Yu-na").
 * No audio is ever buffered to disk or sent off-device.
 */
class WakeWordDetectorCore(
    @Volatile var sensitivity: Float = 0.5f,
    private val cooldownMs: Long = 3_500L
) {
    private var noiseFloorRms: Double = 240.0
    private var burstCount: Int = 0
    private var inBurst: Boolean = false
    private var burstStartMs: Long = 0L
    private var lastBurstEndMs: Long = 0L
    private var lastTriggerMs: Long = -cooldownMs

    fun reset() {
        burstCount = 0
        inBurst = false
        burstStartMs = 0L
        lastBurstEndMs = 0L
    }

    fun processPcmFrame(samples: ShortArray, sampleRateHz: Int, nowMs: Long): Boolean {
        if (samples.isEmpty() || sampleRateHz <= 0) return false
        if (nowMs - lastTriggerMs < cooldownMs) return false

        val sens = sensitivity.coerceIn(0f, 1f)
        // Compute frame RMS energy and zero-crossing rate strictly in RAM.
        var sumSq = 0.0
        var zeroCrossings = 0
        var prev = samples[0].toInt()
        for (i in samples.indices) {
            val v = samples[i].toInt()
            sumSq += (v.toDouble() * v.toDouble())
            if ((v >= 0 && prev < 0) || (v < 0 && prev >= 0)) zeroCrossings++
            prev = v
        }
        val rms = sqrt(sumSq / samples.size)
        val zcrPerSec = (zeroCrossings.toDouble() * sampleRateHz) / samples.size

        // Higher sensitivity lowers required SNR multiplier and minimum RMS.
        val snrMultiplier = 4.6 - (sens * 2.2) // 4.6 (strict noisy room) .. 2.4 (quiet/sensitive)
        val minSpeechRms = 1800.0 - (sens * 1050.0) // 1800 (strict) .. 750 (sensitive)
        val speechThreshold = maxOf(minSpeechRms, noiseFloorRms * snrMultiplier)

        // Human speech typically lives between ~200 and ~4200 zero crossings/sec.
        val speechLikeZcr = zcrPerSec in 160.0..4800.0
        val isActive = rms >= speechThreshold && speechLikeZcr

        // Adapt ambient noise floor slowly when frame is not an active speech burst.
        if (!isActive) {
            noiseFloorRms = (noiseFloorRms * 0.94 + rms * 0.06).coerceIn(120.0, 2600.0)
        }

        if (isActive) {
            if (!inBurst) {
                inBurst = true
                burstStartMs = nowMs
                // Reset chain if silence gap was too long for "Hey Yuna".
                if (burstCount > 0 && nowMs - lastBurstEndMs > 700L) {
                    burstCount = 0
                }
            }
        } else if (inBurst) {
            val durationMs = nowMs - burstStartMs
            inBurst = false
            // Valid syllable duration: 60ms..520ms (filters clicks/bangs and continuous TV/fan drone).
            if (durationMs in 60L..520L) {
                burstCount++
                lastBurstEndMs = nowMs
                val requiredBursts = if (sens >= 0.78f) 2 else 2
                if (burstCount >= requiredBursts) {
                    burstCount = 0
                    lastTriggerMs = nowMs
                    return true
                }
            } else {
                burstCount = 0
            }
        }
        return false
    }

    companion object {
        val VOSK_GRAMMAR = "[\"hey yuna\", \"ok yuna\", \"hi yuna\", \"[unk]\"]"
        private val TARGET_PHRASES = listOf("hey yuna", "ok yuna", "hi yuna")

        fun isWakePhraseMatch(rawResult: String): Boolean {
            if (rawResult.isBlank()) return false
            val extracted = runCatching {
                val obj = JSONObject(rawResult)
                obj.optString("text").ifBlank { obj.optString("partial") }
            }.getOrDefault(rawResult)
            val normalized = extracted.lowercase()
                .replace(Regex("[^a-z\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (normalized.isBlank() || normalized == "unk") return false
            return TARGET_PHRASES.any { phrase -> normalized.contains(phrase) }
        }
    }
}

enum class BlockedLockReason(val userMessage: String) {
    PRIVATE_INFO("Your phone is locked. Please unlock it first so I can keep your private info safe."),
    SEND_MESSAGE("Your phone is locked. Unlock it first before I send any messages or make calls."),
    PURCHASE("Your phone is locked. Unlock it first before making any purchases or payments."),
    DELETE("Your phone is locked. Unlock it first before deleting or clearing anything.")
}

/**
 * Enforces lock-screen safety: never reads private info, sends messages, makes purchases,
 * or deletes anything while the device keyguard is locked.
 */
object LockScreenGuard {
    private val deleteRegex = Regex("\\b(delete|remove|erase|wipe|forget me|clear chat|clear history|clear all|clear reminders?|clear memory|delete memory|delete reminders?|remove reminders?|cancel alarm|cancel reminder)\\b")
    private val purchaseRegex = Regex("\\b(buy|purchase|order|checkout|pay|send money|transfer|subscribe|shop|add to cart)\\b")
    private val messageRegex = Regex("\\b(send|text|sms|email|dm|message|whatsapp|reply to|call)\\b")
    private val privateInfoRegex = Regex(
        "\\b(my reminders?|read reminders?|list reminders?|show reminders?|show my reminders?|what are my reminders?|messages?|texts?|emails?|inbox|notifications?|notes?|calendar|schedule|contacts?|passwords?|bank|balance|credit card|what do you remember|who am i|what is my name|whats my name|about me|my profile|my name|my preferences?|my chats?|chat history|what did i say|previous chat|outreach|leads|morning briefing|briefing|address|phone number)\\b"
    )

    fun classify(command: String): BlockedLockReason? {
        val lower = command.lowercase().trim()
        if (lower.isBlank()) return null
        return when {
            deleteRegex.containsMatchIn(lower) -> BlockedLockReason.DELETE
            purchaseRegex.containsMatchIn(lower) -> BlockedLockReason.PURCHASE
            messageRegex.containsMatchIn(lower) -> BlockedLockReason.SEND_MESSAGE
            privateInfoRegex.containsMatchIn(lower) -> BlockedLockReason.PRIVATE_INFO
            else -> null
        }
    }
}

enum class MediaAction {
    PLAY_PAUSE,
    NEXT,
    PREVIOUS,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    UNMUTE
}

sealed class OfflineCommand {
    data object Time : OfflineCommand()
    data object Date : OfflineCommand()
    data object Battery : OfflineCommand()
    data class Torch(val on: Boolean) : OfflineCommand()
    data class Timer(val seconds: Int, val label: String) : OfflineCommand()
    data class Alarm(val hour24: Int, val minute: Int, val label: String) : OfflineCommand()
    data object ReadReminders : OfflineCommand()
    data class AddReminder(val message: String, val delayMinutes: Int) : OfflineCommand()
    data class Media(val action: MediaAction) : OfflineCommand()
    data class OpenApp(val name: String) : OfflineCommand()
}

/**
 * Parses spoken commands handled completely offline with spoken TTS replies.
 */
object OfflineCommandRouter {

    private val numberWords = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11,
        "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "twenty" to 20,
        "twenty five" to 25, "thirty" to 30, "forty" to 40, "forty five" to 45, "fifty" to 50,
        "sixty" to 60
    )

    private fun normalizeSpokenNumbers(input: String): String {
        var out = input.replace("half an hour", "30 minutes")
            .replace("half hour", "30 minutes")
            .replace("a minute", "1 minute")
            .replace("a second", "1 second")
            .replace("an hour", "1 hour")
        numberWords.entries.sortedByDescending { it.key.length }.forEach { (word, value) ->
            if (word == "a" || word == "an") return@forEach
            out = out.replace(Regex("\\b${Regex.escape(word)}\\b"), value.toString())
        }
        return out
    }

    fun parse(rawText: String): OfflineCommand? {
        val cleaned = rawText.lowercase()
            .replace(Regex("[^a-z0-9:\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return null
        val text = normalizeSpokenNumbers(cleaned)

        // Open apps: "open google", "launch camera"
        AppOpener.requestedName(text)?.let { return OfflineCommand.OpenApp(it) }

        // Time & date
        if (
            text.contains("what time") ||
            text.contains("whats the time") ||
            text.contains("what s the time") ||
            text.contains("tell me the time") ||
            text == "time" ||
            text == "time now" ||
            text.contains("current time")
        ) {
            return OfflineCommand.Time
        }
        if (
            text.contains("what day") ||
            text.contains("what date") ||
            text.contains("what s the date") ||
            text.contains("whats the date") ||
            text.contains("the date today") ||
            text.contains("today s date") ||
            text.contains("todays date") ||
            text.contains("current date") ||
            text == "date"
        ) {
            return OfflineCommand.Date
        }

        // Battery
        if (text.contains("battery") || text.contains("charge level") || text.contains("am i charging")) {
            return OfflineCommand.Battery
        }

        // Torch / Flashlight
        if (text.contains("flashlight") || text.contains("torch") || text.contains("flash light")) {
            val turnOff = text.contains("off") || text.contains("disable") || text.contains("stop")
            return OfflineCommand.Torch(on = !turnOff)
        }

        // Timers
        val timerMatch = Regex("(?:timer|countdown)\\s*(?:for\\s*)?(\\d+)\\s*(second|seconds|sec|secs|minute|minutes|min|mins|hour|hours|hr|hrs)").find(text)
            ?: Regex("(\\d+)\\s*(second|seconds|sec|secs|minute|minutes|min|mins|hour|hours|hr|hrs)\\s*(?:timer|countdown)").find(text)
        if (timerMatch != null) {
            val amount = timerMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 720) ?: 1
            val unit = timerMatch.groupValues[2]
            val seconds = when {
                unit.startsWith("h") -> amount * 3600
                unit.startsWith("m") -> amount * 60
                else -> amount
            }
            return OfflineCommand.Timer(seconds = seconds, label = "Yuna timer")
        }

        // Alarms (supports "7:30 am", "6 30 am", "7 am", "at 7")
        if (text.contains("alarm") || text.contains("wake me up")) {
            val candidate = text.substringAfter("for", text.substringAfter("at", text))
            val timeMatch = Regex("(\\d{1,2})(?:[:\\s](\\d{2}))?\\s*(am|pm|a m|p m)?").find(candidate)
            if (timeMatch != null) {
                var hour = timeMatch.groupValues[1].toIntOrNull() ?: 7
                val minute = timeMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val meridiem = timeMatch.groupValues[3].replace(" ", "")
                if (meridiem == "pm" && hour in 1..11) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                return OfflineCommand.Alarm(hour24 = hour.coerceIn(0, 23), minute = minute, label = "Yuna alarm")
            }
        }

        // Saved reminders (read & add)
        if (
            text.contains("read my reminder") ||
            text.contains("list my reminder") ||
            text.contains("list reminder") ||
            text.contains("what are my reminder") ||
            text.contains("my reminders") ||
            text.contains("show reminder")
        ) {
            return OfflineCommand.ReadReminders
        }
        val remindMatch = Regex("remind me to (.+?) in (\\d+)\\s*(minute|minutes|min|mins|hour|hours|hr|hrs)").find(text)
            ?: Regex("add (?:a )?reminder to (.+?) in (\\d+)\\s*(minute|minutes|min|mins|hour|hours|hr|hrs)").find(text)
        if (remindMatch != null) {
            val msg = remindMatch.groupValues[1].trim()
            val amount = remindMatch.groupValues[2].toIntOrNull()?.coerceIn(1, 720) ?: 10
            val mins = if (remindMatch.groupValues[3].startsWith("h")) amount * 60 else amount
            return OfflineCommand.AddReminder(message = msg, delayMinutes = mins)
        }
        val remindTimeFirstMatch = Regex("remind me in (\\d+)\\s*(minute|minutes|min|mins|hour|hours|hr|hrs) to (.+)").find(text)
        if (remindTimeFirstMatch != null) {
            val amount = remindTimeFirstMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 720) ?: 10
            val mins = if (remindTimeFirstMatch.groupValues[2].startsWith("h")) amount * 60 else amount
            val msg = remindTimeFirstMatch.groupValues[3].trim()
            if (msg.isNotBlank()) {
                return OfflineCommand.AddReminder(message = msg, delayMinutes = mins)
            }
        }

        // Media controls
        return when {
            text.contains("next song") || text.contains("next track") || text.contains("skip song") || text.contains("skip track") ->
                OfflineCommand.Media(MediaAction.NEXT)
            text.contains("previous song") || text.contains("previous track") || text.contains("last song") || text.contains("go back a song") ->
                OfflineCommand.Media(MediaAction.PREVIOUS)
            text.contains("pause music") || text.contains("pause song") || text == "pause" ||
                text.contains("play music") || text.contains("resume music") || text == "resume" ||
                text.contains("stop music") ->
                OfflineCommand.Media(MediaAction.PLAY_PAUSE)
            text.contains("volume up") || text.contains("turn up volume") || text.contains("turn up the volume") ||
                text.contains("increase volume") || text.contains("turn it up") || text.contains("louder") ->
                OfflineCommand.Media(MediaAction.VOLUME_UP)
            text.contains("volume down") || text.contains("turn down volume") || text.contains("turn down the volume") ||
                text.contains("decrease volume") || text.contains("lower volume") || text.contains("turn it down") || text.contains("quieter") ->
                OfflineCommand.Media(MediaAction.VOLUME_DOWN)
            text.contains("unmute") || text.contains("turn off mute") ->
                OfflineCommand.Media(MediaAction.UNMUTE)
            text.contains("mute") ->
                OfflineCommand.Media(MediaAction.MUTE)
            else -> null
        }
    }
}
