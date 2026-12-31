package com.example.voice

import android.content.Context
import android.os.Build
import android.speech.SpeechRecognizer
import com.example.model.VoiceProfile
import com.example.model.VoiceSettingsState
import com.example.wake.DeviceActionExecutor
import com.example.wake.VoskWakeWordEngine

data class OfflineVoiceCheckReport(
    val isDeviceOnline: Boolean,
    val androidOnDeviceSttReady: Boolean,
    val systemSpeechRecognizerReady: Boolean,
    val voskModelInstalled: Boolean,
    val offlinePhoneVoiceCount: Int,
    val piperVoicesCount: Int,
    val preferredLanguageTag: String,
    val preferredLanguageOfflineTtsReady: Boolean,
    val offlineSttReady: Boolean,
    val offlineTtsReady: Boolean,
    val summaryBadge: String,
    val detailMessage: String
)

/**
 * Evaluates zero-internet speech recognition (STT) and speech synthesis (TTS) readiness
 * so Yuna can diagnose offline voice gaps cleanly in-app.
 */
object OfflineVoiceDiagnostics {

    fun evaluate(
        context: Context,
        settings: VoiceSettingsState,
        offlinePhoneVoiceCount: Int,
        preferredLanguageOfflineTtsReady: Boolean,
        sherpaNativeBundled: Boolean = SherpaOnnxTtsEngine.isNativeLibraryBundled()
    ): OfflineVoiceCheckReport {
        val online = DeviceActionExecutor.isOnline(context)
        val onDeviceStt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        val sysStt = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        val voskOk = VoskWakeWordEngine.isModelInstalled(context)
        val piperCount = if (sherpaNativeBundled) settings.importedPiperVoices.size else 0

        return evaluateCounts(
            isDeviceOnline = online,
            androidOnDeviceSttReady = onDeviceStt,
            systemSpeechRecognizerReady = sysStt,
            voskModelInstalled = voskOk,
            offlinePhoneVoiceCount = offlinePhoneVoiceCount,
            piperVoicesCount = piperCount,
            preferredLanguageTag = settings.preferredLanguageTag,
            preferredLanguageOfflineTtsReady = preferredLanguageOfflineTtsReady
        )
    }

    fun evaluateCounts(
        isDeviceOnline: Boolean,
        androidOnDeviceSttReady: Boolean,
        systemSpeechRecognizerReady: Boolean,
        voskModelInstalled: Boolean,
        offlinePhoneVoiceCount: Int,
        piperVoicesCount: Int,
        preferredLanguageTag: String,
        preferredLanguageOfflineTtsReady: Boolean
    ): OfflineVoiceCheckReport {
        val sttReady = androidOnDeviceSttReady || voskModelInstalled
        val ttsReady = offlinePhoneVoiceCount > 0 || piperVoicesCount > 0

        val badge = when {
            sttReady && ttsReady -> "Offline Voice Ready"
            sttReady || ttsReady -> "Partial Offline Setup"
            else -> "Offline Voice Setup Needed"
        }

        val sttPart = buildString {
            append("Offline Mic (STT): ")
            when {
                androidOnDeviceSttReady && voskModelInstalled -> append("Android on-device + Vosk ready")
                androidOnDeviceSttReady -> append("Android on-device ready")
                voskModelInstalled -> append("Vosk offline model ready")
                systemSpeechRecognizerReady ->
                    append("Not downloaded offline yet — download an offline language pack or import a Vosk .zip in Settings")
                else ->
                    append("Unavailable — import an offline Vosk .zip model in Settings")
            }
        }

        val ttsPart = buildString {
            append("Offline Reply (TTS): ")
            when {
                piperVoicesCount > 0 && offlinePhoneVoiceCount > 0 ->
                    append("$offlinePhoneVoiceCount phone voice(s) + $piperVoicesCount Piper voice ready")
                offlinePhoneVoiceCount > 0 ->
                    append("$offlinePhoneVoiceCount offline phone voice(s) ready")
                piperVoicesCount > 0 ->
                    append("$piperVoicesCount Piper offline voice(s) ready")
                else ->
                    append("No offline voice packs detected yet — tap 'Download more phone voices' below")
            }
            if (!preferredLanguageOfflineTtsReady && preferredLanguageTag != "auto") {
                append(" (Preferred language $preferredLanguageTag may need an offline TTS pack)")
            }
        }

        val connectionPart = if (isDeviceOnline) "Network: Online (tested for offline readiness)" else "Network: Offline"
        val detail = "$badge — $sttPart. $ttsPart. $connectionPart."

        return OfflineVoiceCheckReport(
            isDeviceOnline = isDeviceOnline,
            androidOnDeviceSttReady = androidOnDeviceSttReady,
            systemSpeechRecognizerReady = systemSpeechRecognizerReady,
            voskModelInstalled = voskModelInstalled,
            offlinePhoneVoiceCount = offlinePhoneVoiceCount,
            piperVoicesCount = piperVoicesCount,
            preferredLanguageTag = preferredLanguageTag,
            preferredLanguageOfflineTtsReady = preferredLanguageOfflineTtsReady,
            offlineSttReady = sttReady,
            offlineTtsReady = ttsReady,
            summaryBadge = badge,
            detailMessage = detail
        )
    }

    fun countOfflinePhoneVoicesFromCatalog(voices: List<VoiceProfile>): Int =
        voices.count { !it.isNetworkRequired }
}
