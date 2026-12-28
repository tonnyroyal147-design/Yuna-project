package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Plays synthesized speech through AudioTrack and emits real-time RMS amplitude
 * directly from the PCM samples being played so Yuna's mouth matches the actual audio.
 */
class PcmAudioPlayer(
    private val onVolumeChanged: (Float) -> Unit
) {
    @Volatile
    private var stopRequested = false

    @Volatile
    private var activeTrack: AudioTrack? = null

    fun stop() {
        stopRequested = true
        runCatching {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.release()
        }
        activeTrack = null
        onVolumeChanged(0f)
    }

    suspend fun playPcm16(
        pcmBytes: ByteArray,
        sampleRateHz: Int,
        pitchFactor: Float = 1.0f
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (pcmBytes.size < 2) {
            return@withContext Result.failure(IllegalStateException("Audio output was empty."))
        }
        stopRequested = false
        val safeRate = sampleRateHz.coerceIn(8000, 48000)
        // Applying subtle playback pitch factor shifts both speed & pitch gently like a companion slider
        val targetRate = (safeRate * pitchFactor.coerceIn(0.75f, 1.35f)).toInt().coerceIn(8000, 48000)
        val minBuf = AudioTrack.getMinBufferSize(
            targetRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(targetRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrElse {
            return@withContext Result.failure(it)
        }

        activeTrack = track
        try {
            track.play()
            // ~40ms chunks for responsive, audio-matched mouth lip-sync
            val bytesPerChunk = ((targetRate * 2) / 25).coerceIn(1024, 4096).let { it - (it % 2) }
            var offset = 0
            while (offset < pcmBytes.size && !stopRequested) {
                val len = (pcmBytes.size - offset).coerceAtMost(bytesPerChunk)
                val evenLen = len - (len % 2)
                if (evenLen <= 0) break
                val rms = computeRms16(pcmBytes, offset, evenLen)
                onVolumeChanged(rms)
                val written = track.write(pcmBytes, offset, evenLen)
                if (written < 0) {
                    return@withContext Result.failure(IllegalStateException("AudioTrack write failed ($written)."))
                }
                offset += evenLen
            }
            onVolumeChanged(0f)
            Result.success(Unit)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (activeTrack === track) activeTrack = null
            onVolumeChanged(0f)
        }
    }

    suspend fun playEncodedAudio(
        context: Context,
        encodedBytes: ByteArray,
        extension: String,
        pitchFactor: Float = 1.0f
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("yuna_tts_", ".$extension", context.cacheDir)
        try {
            tempFile.writeBytes(encodedBytes)
            val decoded = decodeToPcm16Mono(tempFile)
                ?: return@withContext Result.failure(IllegalStateException("Couldn't decode audio stream."))
            playPcm16(decoded.first, decoded.second, pitchFactor)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun decodeToPcm16Mono(file: File): Pair<ByteArray, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val outStream = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && !stopRequested) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val chunk = ByteArray(info.size)
                        outBuf.get(chunk)
                        if (channels <= 1) {
                            outStream.write(chunk)
                        } else {
                            outStream.write(downmixToMono(chunk, channels))
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }
            outStream.toByteArray() to sampleRate
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun downmixToMono(pcm: ByteArray, channels: Int): ByteArray {
        val frameSize = channels * 2
        val frames = pcm.size / frameSize
        val mono = ByteArray(frames * 2)
        val inBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val outBuf = ByteBuffer.wrap(mono).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                sum += inBuf.short.toInt()
            }
            val avg = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            outBuf.putShort(avg.toShort())
        }
        return mono
    }

    companion object {
        fun computeRms16(pcm: ByteArray, offset: Int, length: Int): Float {
            val samples = length / 2
            if (samples <= 0) return 0f
            var sumSq = 0.0
            var i = offset
            val end = (offset + length - 1).coerceAtMost(pcm.size - 1)
            while (i < end) {
                val lo = pcm[i].toInt() and 0xFF
                val hi = pcm[i + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort().toDouble() / 32768.0
                sumSq += sample * sample
                i += 2
            }
            val rms = sqrt(sumSq / samples).toFloat()
            return (rms * 3.4f).coerceIn(0f, 1f)
        }

        fun floatSamplesToPcm16(samples: FloatArray): ByteArray {
            val pcm = ByteArray(samples.size * 2)
            val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                val clamped = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                buf.putShort(clamped)
            }
            return pcm
        }

        fun extractWavPayloadIfPresent(bytes: ByteArray, defaultSampleRate: Int): Pair<ByteArray, Int> {
            if (bytes.size >= 44 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()
            ) {
                val hdr = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
                val sr = hdr.getInt(24).takeIf { it in 8000..48000 } ?: defaultSampleRate
                // Locate "data" chunk cleanly in case extra metadata chunks exist
                var pos = 12
                while (pos + 8 <= bytes.size) {
                    val id = String(bytes, pos, 4, Charsets.US_ASCII)
                    val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    pos += 8
                    if (id == "data" && chunkSize > 0) {
                        val end = (pos + chunkSize).coerceAtMost(bytes.size)
                        return bytes.copyOfRange(pos, end) to sr
                    }
                    if (chunkSize < 0) break
                    pos += chunkSize
                }
            }
            return bytes to defaultSampleRate
        }
    }
}
