package com.abhinavxt.voicer.tts

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKittenModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.IOException

/** Runs downloaded voices with Sherpa-ONNX. Holds one model at a time. */
class SherpaSynthesizer(private val store: VoiceStore) : Synthesizer {
    private var loaded: OfflineTts? = null
    private var loadedConfig: OfflineTtsConfig? = null

    override fun generate(voice: NeuralVoice, text: String, speed: Float): Audio {
        val config = config(voice)
        // Kokoro speaks one language per load, so another speaker can mean loading it again.
        if (config != loadedConfig) {
            release()
            // Checked here because the native code can end the whole app over a missing file.
            if (!store.isComplete(voice.model)) throw IOException("it is no longer on the phone")
            loaded = OfflineTts(config = config)
            loadedConfig = config
        }
        val made = loaded!!.generate(text, voice.speaker, speed)
        return Audio(made.samples, made.sampleRate)
    }

    override fun release() {
        loaded?.release()
        loaded = null
        loadedConfig = null
    }

    private fun config(voice: NeuralVoice): OfflineTtsConfig {
        val folder = store.folder(voice.model)
        fun path(name: String) = File(folder, name).path
        val model = path(voice.model.modelFile)
        val tokens = path(VoiceStore.TOKENS)
        val pronunciation = store.pronunciation.path
        val cores = Runtime.getRuntime().availableProcessors()
        val chinese = voice.locale.language == "zh"
        return OfflineTtsConfig(
            model = when (voice.model.family) {
                NeuralModel.Family.PIPER -> OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(model = model, tokens = tokens, dataDir = pronunciation),
                    numThreads = 2,
                )
                NeuralModel.Family.KITTEN -> OfflineTtsModelConfig(
                    kitten = OfflineTtsKittenModelConfig(
                        model = model, voices = path("voices.bin"), tokens = tokens, dataDir = pronunciation,
                    ),
                    numThreads = (cores / 2).coerceIn(2, 4),
                )
                NeuralModel.Family.KOKORO -> OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = model, voices = path("voices.bin"), tokens = tokens, dataDir = pronunciation,
                        lexicon = voice.lexicons.joinToString(",", transform = ::path),
                        lang = voice.espeakLanguage,
                    ),
                    numThreads = (cores / 2).coerceIn(2, 4),
                )
            },
            // These say numbers and dates in Chinese.
            ruleFsts = if (chinese) CHINESE_RULES.joinToString(",", transform = ::path) else "",
        )
    }

    private companion object {
        val CHINESE_RULES = listOf("phone-zh.fst", "date-zh.fst", "number-zh.fst")
    }
}
