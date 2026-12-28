package com.example.voice

import com.example.model.ImportedPiperVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SynthesizedPcmAudio(
    val pcm16Bytes: ByteArray,
    val sampleRateHz: Int
)

/**
 * Offline TTS bridge for Piper voice packages via sherpa-onnx.
 * Dynamically checks whether the prebuilt sherpa-onnx native AAR classes are bundled
 * in the app (never downloads executable code at runtime). When present, invokes
 * com.k2fsa.sherpa.onnx.OfflineTts directly; otherwise returns a clear error so
 * YunaTtsRouter falls back transparently to a phone voice.
 */
class SherpaOnnxTtsEngine {

    companion object {
        private const val CLASS_OFFLINE_TTS = "com.k2fsa.sherpa.onnx.OfflineTts"
        private const val CLASS_TTS_CONFIG = "com.k2fsa.sherpa.onnx.OfflineTtsConfig"
        private const val CLASS_MODEL_CONFIG = "com.k2fsa.sherpa.onnx.OfflineTtsModelConfig"
        private const val CLASS_VITS_CONFIG = "com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig"

        fun isNativeLibraryBundled(): Boolean = runCatching {
            Class.forName(CLASS_OFFLINE_TTS)
            true
        }.getOrDefault(false)
    }

    private var cachedVoiceDir: String? = null
    private var cachedEngine: Any? = null

    suspend fun synthesize(
        voice: ImportedPiperVoice,
        text: String,
        speed: Float
    ): Result<SynthesizedPcmAudio> = withContext(Dispatchers.IO) {
        if (!isNativeLibraryBundled()) {
            return@withContext Result.failure(
                IllegalStateException("sherpa-onnx native engine isn't bundled in this build yet")
            )
        }
        val dir = File(voice.dirPath)
        val check = PiperVoiceValidator.validateDirectory(dir)
        if (!check.isValid || check.modelFile == null || check.tokensFile == null) {
            return@withContext Result.failure(
                IllegalStateException(check.errorMessage ?: "Piper voice files are missing or invalid")
            )
        }
        runCatching {
            val engine = getOrCreateEngine(dir.absolutePath, check)
            val generateMethod = engine.javaClass.methods.firstOrNull {
                it.name == "generate" && it.parameterTypes.size >= 3
            } ?: throw IllegalStateException("Incompatible sherpa-onnx OfflineTts API")

            val audioObj = generateMethod.invoke(
                engine,
                text,
                0,
                speed.coerceIn(0.6f, 1.6f)
            ) ?: throw IllegalStateException("sherpa-onnx returned no audio")

            val samples = (audioObj.javaClass.methods.firstOrNull { it.name == "getSamples" }?.invoke(audioObj)
                ?: audioObj.javaClass.fields.firstOrNull { it.name == "samples" }?.get(audioObj)) as? FloatArray
                ?: throw IllegalStateException("sherpa-onnx returned invalid audio samples")

            val sampleRate = (audioObj.javaClass.methods.firstOrNull { it.name == "getSampleRate" }?.invoke(audioObj)
                ?: audioObj.javaClass.fields.firstOrNull { it.name == "sampleRate" }?.get(audioObj)) as? Int
                ?: check.sampleRate

            SynthesizedPcmAudio(
                pcm16Bytes = PcmAudioPlayer.floatSamplesToPcm16(samples),
                sampleRateHz = sampleRate.coerceIn(8000, 48000)
            )
        }
    }

    private fun getOrCreateEngine(dirPath: String, check: PiperValidationResult): Any {
        val existing = cachedEngine
        if (cachedVoiceDir == dirPath && existing != null) return existing
        release()

        val modelFile = check.modelFile ?: throw IllegalStateException("Piper model file (.onnx) is missing.")
        val tokensFile = check.tokensFile ?: throw IllegalStateException("Piper tokens.txt file is missing.")

        val vitsCls = Class.forName(CLASS_VITS_CONFIG)
        val modelCls = Class.forName(CLASS_MODEL_CONFIG)
        val cfgCls = Class.forName(CLASS_TTS_CONFIG)
        val ttsCls = Class.forName(CLASS_OFFLINE_TTS)

        val vitsCfg = vitsCls.getDeclaredConstructor().newInstance()
        setStringProperty(vitsCfg, "model", modelFile.absolutePath)
        setStringProperty(vitsCfg, "tokens", tokensFile.absolutePath)
        check.espeakDataDir?.let { setStringProperty(vitsCfg, "dataDir", it.absolutePath) }

        val modelCfg = modelCls.getDeclaredConstructor().newInstance()
        setObjectProperty(modelCfg, "vits", vitsCfg)
        setIntProperty(modelCfg, "numThreads", 2)
        setStringProperty(modelCfg, "provider", "cpu")

        val ttsCfg = cfgCls.getDeclaredConstructor().newInstance()
        setObjectProperty(ttsCfg, "model", modelCfg)

        val ctor = ttsCls.constructors.firstOrNull { it.parameterTypes.size == 1 }
            ?: throw IllegalStateException("OfflineTts(config) constructor not found")
        val instance = ctor.newInstance(ttsCfg)
        cachedVoiceDir = dirPath
        cachedEngine = instance
        return instance
    }

    private fun setStringProperty(target: Any, name: String, value: String) {
        val setter = "set${name.replaceFirstChar { it.uppercase() }}"
        val m = target.javaClass.methods.firstOrNull { it.name == setter && it.parameterTypes.size == 1 }
        if (m != null) {
            m.invoke(target, value)
        } else {
            target.javaClass.getField(name).set(target, value)
        }
    }

    private fun setIntProperty(target: Any, name: String, value: Int) {
        val setter = "set${name.replaceFirstChar { it.uppercase() }}"
        val m = target.javaClass.methods.firstOrNull { it.name == setter && it.parameterTypes.size == 1 }
        if (m != null) {
            m.invoke(target, value)
        } else {
            target.javaClass.getField(name).setInt(target, value)
        }
    }

    private fun setObjectProperty(target: Any, name: String, value: Any) {
        val setter = "set${name.replaceFirstChar { it.uppercase() }}"
        val m = target.javaClass.methods.firstOrNull { it.name == setter && it.parameterTypes.size == 1 }
        if (m != null) {
            m.invoke(target, value)
        } else {
            target.javaClass.getField(name).set(target, value)
        }
    }

    fun release() {
        cachedEngine?.let { eng ->
            runCatching {
                eng.javaClass.methods.firstOrNull { it.name == "release" }?.invoke(eng)
            }
        }
        cachedEngine = null
        cachedVoiceDir = null
    }
}
