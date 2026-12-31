package com.example.voice

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import com.example.model.UserVoiceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.sqrt

/**
 * Handles real user voice sample recording, SAF audio import, local acoustic pitch/tempo analysis,
 * sample playback, and real ElevenLabs Instant Voice Cloning (POST /v1/voices/add) when the user
 * supplies their own API key and confirms consent.
 */
object UserVoiceSampleManager {

    private const val SAMPLES_DIR = "user_voice_samples"
    private const val ELEVEN_VOICES_ADD_URL = "https://api.elevenlabs.io/v1/voices/add"
    private const val ELEVEN_VOICE_DELETE_URL = "https://api.elevenlabs.io/v1/voices/"
    private const val MAX_SAMPLE_BYTES = 18L * 1024L * 1024L // 18 MB safety cap
    private const val NEUTRAL_PITCH_HZ = 165f
    private const val CLONE_TIMEOUT_MS = 30_000L

    private var activeRecorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var activePlayer: MediaPlayer? = null

    fun samplesDir(context: Context): File =
        File(context.applicationContext.filesDir, SAMPLES_DIR).apply { mkdirs() }

    fun startRecording(context: Context): Result<File> = runCatching {
        stopRecording()
        stopPlayback()
        val file = File(samplesDir(context), "my_voice_${System.currentTimeMillis()}.m4a")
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
            setAudioEncodingBitRate(128_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        activeRecorder = recorder
        activeRecordingFile = file
        file
    }

    fun stopRecording(): File? {
        val file = activeRecordingFile
        val recorder = activeRecorder
        activeRecorder = null
        activeRecordingFile = null
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        return file?.takeIf { it.exists() && it.length() > 1024L }
    }

    fun isRecording(): Boolean = activeRecorder != null

    suspend fun importSampleFromUri(
        context: Context,
        uri: Uri,
        label: String
    ): Result<UserVoiceProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.applicationContext.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val ext = when {
                mime.contains("wav") -> "wav"
                mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                mime.contains("ogg") -> "ogg"
                else -> "m4a"
            }
            val target = File(samplesDir(context), "imported_${System.currentTimeMillis()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_SAMPLE_BYTES) {
                            throw IllegalArgumentException("Voice sample is too large (max 18 MB).")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: throw IOException("Couldn't open the selected audio file.")
            if (target.length() < 1024L) {
                target.delete()
                throw IllegalArgumentException("Selected audio file appears empty.")
            }
            buildLocalProfile(target, label)
        }
    }

    fun buildLocalProfile(
        audioFile: File,
        label: String,
        consentConfirmed: Boolean = true
    ): UserVoiceProfile {
        val durationSec = extractDurationSeconds(audioFile)
        val pitchHz = if (audioFile.extension.equals("wav", ignoreCase = true)) {
            estimatePitchHzFromWav(audioFile)
        } else {
            null
        }
        val pitchFactor = if (pitchHz != null && pitchHz in 75f..340f) {
            (pitchHz / NEUTRAL_PITCH_HZ).coerceIn(0.75f, 1.38f)
        } else {
            1.0f
        }
        return UserVoiceProfile(
            id = "uvoice_${UUID.randomUUID().toString().take(8)}",
            name = label.trim().ifBlank { "My Voice" }.take(40),
            sampleFilePath = audioFile.absolutePath,
            durationSec = durationSec,
            estimatedPitchHz = pitchHz,
            suggestedPitchFactor = pitchFactor,
            suggestedSpeedFactor = 1.0f,
            consentConfirmed = consentConfirmed
        )
    }

    /**
     * Real ElevenLabs Instant Voice Cloning API call (multipart/form-data upload).
     * Requires the user's own ElevenLabs API key and explicit consent confirmation.
     */
    suspend fun cloneWithElevenLabs(
        profile: UserVoiceProfile,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(profile.consentConfirmed) {
                "Please confirm this is your own voice or that you have permission."
            }
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotBlank()) { "ElevenLabs API key is required for neural voice cloning." }
            val sampleFile = File(profile.sampleFilePath)
            require(sampleFile.exists() && sampleFile.length() > 1024L) {
                "Voice sample file is missing."
            }

            val boundary = "----YunaVoiceBoundary${System.currentTimeMillis()}"
            val url = URL(ELEVEN_VOICES_ADD_URL)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "HTTPS is required for voice cloning."
            }
            val mime = when (sampleFile.extension.lowercase()) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "ogg" -> "audio/ogg"
                else -> "audio/mp4"
            }

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 28_000
                doOutput = true
                setRequestProperty("xi-api-key", cleanKey)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
            }

            try {
                withTimeout(CLONE_TIMEOUT_MS) {
                    DataOutputStream(conn.outputStream).use { dos ->
                        // name field
                        dos.writeBytes("--$boundary\r\n")
                        dos.writeBytes("Content-Disposition: form-data; name=\"name\"\r\n\r\n")
                        dos.write(profile.name.toByteArray(Charsets.UTF_8))
                        dos.writeBytes("\r\n")

                        // description field
                        dos.writeBytes("--$boundary\r\n")
                        dos.writeBytes("Content-Disposition: form-data; name=\"description\"\r\n\r\n")
                        dos.write("Personal voice profile cloned with user consent via Yuna".toByteArray(Charsets.UTF_8))
                        dos.writeBytes("\r\n")

                        // files field
                        dos.writeBytes("--$boundary\r\n")
                        dos.writeBytes(
                            "Content-Disposition: form-data; name=\"files\"; filename=\"${sampleFile.name}\"\r\n"
                        )
                        dos.writeBytes("Content-Type: $mime\r\n\r\n")
                        sampleFile.inputStream().use { input ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                dos.write(buf, 0, read)
                            }
                        }
                        dos.writeBytes("\r\n--$boundary--\r\n")
                        dos.flush()
                    }
                    val code = conn.responseCode
                    val bodyText = runCatching {
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        stream?.bufferedReader()?.readText().orEmpty()
                    }.getOrDefault("")
                    if (code !in 200..299) {
                        val msg = when (code) {
                            401 -> "Invalid ElevenLabs API key."
                            403 -> "Voice cloning requires an ElevenLabs plan that supports Instant Voice Cloning."
                            422 -> "Audio sample rejected — try a clear 10–60s recording with minimal noise."
                            429 -> "ElevenLabs rate limit or voice slot limit reached."
                            else -> "Voice clone failed (HTTP $code)."
                        }
                        throw IOException(msg)
                    }
                    val voiceId = JSONObject(bodyText).optString("voice_id").trim()
                    if (voiceId.isBlank()) {
                        throw IllegalStateException("ElevenLabs didn't return a voice ID.")
                    }
                    voiceId
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun deleteRemoteElevenVoice(voiceId: String, apiKey: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanId = voiceId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
                val cleanKey = apiKey.trim()
                if (cleanId.isBlank() || cleanKey.isBlank()) return@runCatching
                val conn = (URL("$ELEVEN_VOICE_DELETE_URL$cleanId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    setRequestProperty("xi-api-key", cleanKey)
                }
                try {
                    conn.responseCode
                } finally {
                    conn.disconnect()
                }
                Unit
            }
        }

    fun playSample(audioPath: String, onFinished: () -> Unit = {}): Boolean {
        stopPlayback()
        val file = File(audioPath)
        if (!file.exists()) return false
        return runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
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

    fun stopPlayback() {
        val player = activePlayer
        activePlayer = null
        if (player != null) {
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    fun deleteLocalSample(audioPath: String) {
        stopPlayback()
        runCatching { File(audioPath).delete() }
    }

    private fun extractDurationSeconds(file: File): Float {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000f).coerceAtLeast(0f)
        } catch (_: Exception) {
            0f
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Estimates fundamental pitch (F0 in Hz) from a WAV PCM16 file using normalized autocorrelation
     * over a voiced 40 ms speech window. Pure on-device signal processing with zero external deps.
     */
    internal fun estimatePitchHzFromWav(wavFile: File): Float? {
        return runCatching {
            val bytes = ByteArrayOutputStream().use { out ->
                wavFile.inputStream().use { input ->
                    val buf = ByteArray(4096)
                    var readTotal = 0
                    while (readTotal < 256_000) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        readTotal += r
                    }
                }
                out.toByteArray()
            }
            if (bytes.size < 44) return null
            val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = header.getInt(24).coerceIn(8000, 48000)
            val bitsPerSample = header.getShort(34).toInt()
            if (bitsPerSample != 16) return null
            val pcmOffset = 44
            val sampleCount = (bytes.size - pcmOffset) / 2
            val samples = ShortArray(sampleCount)
            ByteBuffer.wrap(bytes, pcmOffset, sampleCount * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(samples)
            estimatePitchHzFromPcm16(samples, sampleRate)
        }.getOrNull()
    }

    internal fun estimatePitchHzFromPcm16(samples: ShortArray, sampleRateHz: Int): Float? {
        val windowSize = (sampleRateHz * 0.04f).toInt().coerceAtLeast(320)
        if (samples.size < windowSize * 2) return null
        // Pick the loudest window to avoid leading silence
        var bestOffset = 0
        var bestEnergy = 0.0
        var offset = 0
        while (offset + windowSize <= samples.size) {
            var e = 0.0
            for (i in 0 until windowSize) {
                val s = samples[offset + i].toDouble() / 32768.0
                e += s * s
            }
            if (e > bestEnergy) {
                bestEnergy = e
                bestOffset = offset
            }
            offset += windowSize / 2
        }
        val rms = sqrt(bestEnergy / windowSize)
        if (rms < 0.015) return null

        val minLag = (sampleRateHz / 340f).toInt().coerceAtLeast(16)
        val maxLag = (sampleRateHz / 75f).toInt().coerceAtMost(windowSize - 2)
        var bestLag = -1
        var bestCorr = 0.0
        for (lag in minLag..maxLag) {
            var sum = 0.0
            var e1 = 0.0
            var e2 = 0.0
            val n = windowSize - lag
            for (i in 0 until n) {
                val a = samples[bestOffset + i].toDouble()
                val b = samples[bestOffset + i + lag].toDouble()
                sum += a * b
                e1 += a * a
                e2 += b * b
            }
            val denom = sqrt(e1 * e2)
            if (denom > 0.0) {
                val norm = sum / denom
                if (norm > bestCorr) {
                    bestCorr = norm
                    bestLag = lag
                }
            }
        }
        if (bestLag <= 0 || bestCorr < 0.45) return null
        return sampleRateHz.toFloat() / bestLag.toFloat()
    }
}
