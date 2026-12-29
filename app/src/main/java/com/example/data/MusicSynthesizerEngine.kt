package com.example.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.MusicGenre
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin

class MusicSynthesizerEngine {

    private var synthJob: Job? = null
    private var audioTrack: AudioTrack? = null
    @Volatile var isPlaying = false
        private set

    @Volatile private var activeGenre: MusicGenre = MusicGenre.CHIPTUNE
    @Volatile private var activeTempoBpm: Int = 140
    @Volatile private var isDucked: Boolean = false
    @Volatile private var masterVolume: Float = 0.8f

    fun start(
        scope: CoroutineScope,
        genre: MusicGenre,
        tempoBpm: Int,
        ducking: Boolean = false,
        volume: Float = 0.8f
    ) {
        stop()
        activeGenre = genre
        activeTempoBpm = tempoBpm
        isDucked = ducking
        masterVolume = volume.coerceIn(0.1f, 1.0f)
        isPlaying = true

        synthJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 22050
            val bufferSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ) * 2

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(bufferSize, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            runCatching { track.play() }

            var noteIndex = 0
            while (isActive && isPlaying) {
                val currentGenre = activeGenre
                val notes = when (currentGenre) {
                    MusicGenre.CHIPTUNE -> listOf(261.63, 329.63, 392.00, 523.25, 440.00, 349.23, 392.00, 329.63)
                    MusicGenre.LOFI -> listOf(196.00, 246.94, 293.66, 349.23, 392.00, 440.00)
                    MusicGenre.SYNTHWAVE -> listOf(220.00, 261.63, 329.63, 392.00, 493.88, 523.25)
                    MusicGenre.EPIC -> listOf(130.81, 164.81, 196.00, 261.63, 329.63)
                    MusicGenre.AMBIENT -> listOf(146.83, 220.00, 293.66, 329.63, 440.00)
                }

                val currentTempo = maxOf(activeTempoBpm, 40)
                val beatDurationSec = 60.0 / currentTempo
                val samplesPerNote = (sampleRate * (beatDurationSec * 0.5)).toInt()
                val pcmBuffer = ByteArray(samplesPerNote * 2)

                val freq = notes[noteIndex % notes.size]
                noteIndex++

                val gain = masterVolume * if (isDucked) 0.22f else 1.0f

                for (i in 0 until samplesPerNote) {
                    val t = i.toDouble() / sampleRate
                    val envelope = 1.0 - (i.toDouble() / samplesPerNote)
                    val rawSample = when (currentGenre) {
                        MusicGenre.CHIPTUNE -> {
                            val square = if (sin(2.0 * Math.PI * freq * t) >= 0) 1.0 else -1.0
                            val pulse = if (sin(2.0 * Math.PI * (freq * 1.5) * t) >= 0) 0.3 else -0.3
                            square * 0.4 + pulse * 0.2
                        }
                        MusicGenre.AMBIENT, MusicGenre.LOFI -> {
                            sin(2.0 * Math.PI * freq * t) * 0.5 + sin(2.0 * Math.PI * (freq * 0.5) * t) * 0.3
                        }
                        else -> {
                            sin(2.0 * Math.PI * freq * t) * 0.6
                        }
                    }
                    val sampleVal = (rawSample * envelope * 12000.0 * gain).toInt().coerceIn(-32768, 32767)
                    val idx = i * 2
                    pcmBuffer[idx] = (sampleVal and 0xFF).toByte()
                    pcmBuffer[idx + 1] = ((sampleVal shr 8) and 0xFF).toByte()
                }

                runCatching {
                    track.write(pcmBuffer, 0, pcmBuffer.size)
                }
            }

            runCatching {
                track.stop()
                track.release()
            }
            audioTrack = null
        }
    }

    fun setAdaptiveGenreAndTempo(genre: MusicGenre, tempoBpm: Int) {
        activeGenre = genre
        activeTempoBpm = tempoBpm
    }

    fun setDucking(duck: Boolean) {
        isDucked = duck
    }

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0.1f, 1.0f)
    }

    fun stop() {
        isPlaying = false
        synthJob?.cancel()
        synthJob = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
