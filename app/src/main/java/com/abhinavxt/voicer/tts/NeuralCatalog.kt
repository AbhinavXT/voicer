package com.abhinavxt.voicer.tts

import java.util.Locale

/** A downloadable file set for Sherpa-ONNX, with one voice or many. */
class NeuralModel(
    /** Its name among Sherpa-ONNX's releases, and that of its folder here. */
    val id: String,
    val name: String,
    val family: Family,
    /** Size of the download. Unpacked it takes a little more. */
    val megabytes: Int,
    val modelFile: String,
    voices: (NeuralModel) -> List<NeuralVoice>,
) {
    enum class Family(val source: VoiceSource) {
        PIPER(VoiceSource.PIPER), KITTEN(VoiceSource.KITTEN), KOKORO(VoiceSource.KOKORO)
    }

    val url get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$id.tar.bz2"

    val voices: List<NeuralVoice> = voices(this)
    val languages: List<Locale> = this.voices.map { it.locale }.distinctBy { it.language }

    /** Without any of these the native code cannot run it, and may end the app. */
    val files: Set<String> = buildSet {
        add(modelFile)
        add(VoiceStore.TOKENS)
        if (family != Family.PIPER) add("voices.bin")
        this@NeuralModel.voices.forEach { addAll(it.lexicons) }
    }
}

class NeuralVoice(
    val model: NeuralModel,
    /** Its number in the model. */
    val speaker: Int,
    name: String,
    val locale: Locale,
    gender: String? = null,
    source: String = model.name,
    /** Kokoro only: the pronunciation lists to use, or the language of the espeak rules used in place of them. */
    val lexicons: List<String> = emptyList(),
    val espeakLanguage: String = "",
) {
    val id = "$PREFIX${model.id}:$speaker"
    val label = VoiceNames.label(locale.displayCountry, name, gender, source)

    companion object {
        const val PREFIX = "neural:"
    }
}

/** The neural voices Voicer offers. Kokoro, the most natural, comes first. */
object NeuralCatalog {
    private val KOKORO_0_19 =
        "af af_bella af_nicole af_sarah af_sky am_adam am_michael bf_emma bf_isabella bm_george bm_lewis".split(" ")

    private val KOKORO_1_0 = (
        "af_alloy af_aoede af_bella af_heart af_jessica af_kore af_nicole af_nova af_river af_sarah af_sky am_adam " +
            "am_echo am_eric am_fenrir am_liam am_michael am_onyx am_puck am_santa bf_alice bf_emma bf_isabella " +
            "bf_lily bm_daniel bm_fable bm_george bm_lewis ef_dora em_alex ff_siwis hf_alpha hf_beta hm_omega hm_psi " +
            "if_sara im_nicola jf_alpha jf_gongitsune jf_nezumi jf_tebukuro jm_kumo pf_dora pm_alex pm_santa " +
            "zf_xiaobei zf_xiaoni zf_xiaoxiao zf_xiaoyi zm_yunjian zm_yunxi zm_yunxia zm_yunyang em_santa"
        ).split(" ")

    private val KOKORO_1_1 = "af_maple af_sol bf_vale".split(" ") + (
        "001 002 003 004 005 006 007 008 017 018 019 021 022 023 024 026 027 028 032 036 038 039 040 042 043 044 046 " +
            "047 048 049 051 059 060 067 070 071 072 073 074 075 076 077 078 079 083 084 085 086 087 088 090 092 093 " +
            "094 099"
        ).split(" ").map { "zf_$it" } + (
        "009 010 011 012 013 014 015 016 020 025 029 030 031 033 034 035 037 041 045 050 052 053 054 055 056 057 058 " +
            "061 062 063 064 065 066 068 069 080 081 082 089 091 095 096 097 098 100"
        ).split(" ").map { "zm_$it" }

    /** LibriTTS-R has 904 unnamed speakers; more than these would bury every other voice. */
    private const val MOST_SPEAKERS = 100

    val models: List<NeuralModel> = listOf(
        kokoro("kokoro-multi-lang-v1_0", "Kokoro 1.0", 350, KOKORO_1_0),
        kokoro("kokoro-multi-lang-v1_1", "Kokoro 1.1", 365, KOKORO_1_1),
        kokoro("kokoro-en-v0_19", "Kokoro 0.19", 320, KOKORO_0_19, several = false),
        kitten("kitten-mini-en-v0_1-fp16", "Kitten Mini 0.1", 157),
        kitten("kitten-nano-en-v0_2-fp16", "Kitten Nano 0.2", 27),
        kitten("kitten-nano-en-v0_1-fp16", "Kitten Nano 0.1", 27),

        piper("en_US-amy-low", "Amy", 67, "female"),
        piper("en_US-amy-medium", "Amy", 67, "female"),
        piper("en_US-lessac-low", "Lessac", 67, "female"),
        piper("en_US-lessac-medium", "Lessac", 67, "female"),
        piper("en_US-lessac-high", "Lessac", 116, "female"),
        piper("en_US-ryan-medium", "Ryan", 67, "male"),
        piper("en_US-ryan-high", "Ryan", 116, "male"),
        piper("en_US-joe-medium", "Joe", 67, "male"),
        piper("en_US-john-medium", "John", 67, "male"),
        piper("en_US-kristin-medium", "Kristin", 67, "female"),
        piper("en_US-kathleen-low", "Kathleen", 67, "female"),
        piper("en_US-norman-medium", "Norman", 67, "male"),
        piper("en_US-kusal-medium", "Kusal", 67, "male"),
        piper("en_US-danny-low", "Danny", 67, "male"),
        piper("en_US-hfc_female-medium", "HFC Female", 67, "female", unnamed = true),
        piper("en_US-hfc_male-medium", "HFC Male", 67, "male", unnamed = true),
        piper("en_US-libritts_r-medium", "LibriTTS-R", 82, speakers = 904),
        piper("en_US-ljspeech-medium", "LJSpeech", 67, "female", unnamed = true),
        piper("en_US-ljspeech-high", "LJSpeech", 116, "female", unnamed = true),
        piper("en_GB-alan-medium", "Alan", 67, "male"),
        piper("en_GB-alba-medium", "Alba", 67, "female"),
        piper("en_GB-aru-medium", "Aru", 80, speakers = 12),
        piper("en_GB-cori-high", "Cori", 116, "female"),
        piper("en_GB-jenny_dioco-medium", "Jenny", 67, "female"),
        piper("en_GB-northern_english_male-medium", "Northern Male", 67, "male", unnamed = true),
        piper("en_GB-semaine-medium", "Semaine", 80, speakers = 4),
        piper("en_GB-southern_english_female-low", "Southern Female", 67, "female", unnamed = true),
        piper("hi_IN-priyamvada-medium", "Priyamvada", 67, "female"),
        piper("hi_IN-pratham-medium", "Pratham", 67, "male"),
        piper("hi_IN-rohan-medium", "Rohan", 67, "male"),
        piper("de_DE-thorsten-high", "Thorsten", 116, "male"),
        piper("de_DE-thorsten-medium", "Thorsten", 67, "male"),
        piper("de_DE-eva_k-x_low", "Eva", 27, "female"),
        piper("fr_FR-siwis-medium", "Siwis", 67, "female"),
        piper("fr_FR-tom-medium", "Tom", 67, "male"),
        piper("fr_FR-gilles-low", "Gilles", 67, "male"),
        piper("fr_FR-upmc-medium", "UPMC", 80, speakers = 2),
        piper("es_ES-davefx-medium", "Davefx", 67, "male"),
        piper("es_MX-ald-medium", "Ald", 67, "male"),
        piper("es_MX-claude-high", "Claude", 67, "male"),
        piper("it_IT-paola-medium", "Paola", 67, "female"),
        piper("it_IT-riccardo-x_low", "Riccardo", 26, "male"),
        piper("pt_BR-faber-medium", "Faber", 67, "male"),
        piper("ru_RU-irina-medium", "Irina", 67, "female"),
        piper("ru_RU-denis-medium", "Denis", 67, "male"),
        piper("nl_NL-miro-high", "Miro", 67, "male"),
        piper("pl_PL-gosia-medium", "Gosia", 67, "female"),
        piper("uk_UA-ukrainian_tts-medium", "Ukrainian TTS", 80, speakers = 3),
        piper("sv_SE-nst-medium", "NST", 67, unnamed = true),
        piper("tr_TR-fettah-medium", "Fettah", 67, "male"),
        piper("vi_VN-vais1000-medium", "VAIS1000", 67, unnamed = true),
        piper("ar_JO-kareem-medium", "Kareem", 67, "male"),
        piper("hu_HU-anna-medium", "Anna", 67, "female"),
        piper("cs_CZ-jirka-medium", "Jirka", 67, "male"),
        piper("fi_FI-harri-medium", "Harri", 67, "male"),
        piper("ro_RO-mihai-medium", "Mihai", 67, "male"),
        piper("da_DK-talesyntese-medium", "Talesyntese", 67, unnamed = true),
        piper("no_NO-talesyntese-medium", "Talesyntese", 67, unnamed = true),
        piper("ka_GE-natia-medium", "Natia", 67, "female"),
        piper("ne_NP-google-medium", "Google Nepali", 80, speakers = 18),
    )

    /** [unnamed] when [name] is that of the recordings, not of the person heard. So it is with several [speakers]. */
    private fun piper(
        code: String, name: String, megabytes: Int, gender: String? = null, speakers: Int = 1, unnamed: Boolean = false,
    ): NeuralModel {
        val locale = Locale.forLanguageTag(code.substringBefore('-').replace('_', '-'))
        val quality = code.substringAfterLast('-').replace("x_low", "very low")
        return NeuralModel(
            "vits-piper-$code", "Piper $name, $quality", NeuralModel.Family.PIPER, megabytes, "$code.onnx",
        ) { model ->
            List(minOf(speakers, MOST_SPEAKERS)) {
                when {
                    speakers > 1 -> NeuralVoice(model, it, VoiceNames.at(it), locale, gender)
                    unnamed -> NeuralVoice(model, it, VoiceNames.forCodes(listOf(name)).getValue(name), locale, gender)
                    else -> NeuralVoice(model, it, name, locale, gender, "Piper, $quality")
                }
            }
        }
    }

    private fun kitten(id: String, name: String, megabytes: Int) =
        NeuralModel(id, name, NeuralModel.Family.KITTEN, megabytes, "model.fp16.onnx") { model ->
            // Speakers alternate, starting with a male one.
            List(8) { NeuralVoice(model, it, VoiceNames.at(it), Locale.US, if (it % 2 == 0) "male" else "female") }
        }

    /**
     * [codes] in speaker order: the first letter is the accent, the second the gender. Japanese speakers are
     * left out, because Sherpa-ONNX skips the kanji in what they read.
     */
    private fun kokoro(id: String, name: String, megabytes: Int, codes: List<String>, several: Boolean = true) =
        NeuralModel(id, name, NeuralModel.Family.KOKORO, megabytes, "model.onnx") { model ->
            codes.mapIndexedNotNull { speaker, code ->
                val own = code.substringAfter('_', "standard").replaceFirstChar { it.uppercase() }
                // Most of version 1.1's speakers have only a number.
                val called = own.toIntOrNull()?.let { VoiceNames.at(it - 1) } ?: own
                val gender = if (code[1] == 'f') "female" else "male"
                fun voice(tag: String, vararg lexicons: String, espeak: String = "") = NeuralVoice(
                    model, speaker, called, Locale.forLanguageTag(tag), gender, name,
                    // The older, English-only model has its rules built in.
                    if (several) lexicons.toList() else emptyList(), espeak,
                )
                when (code[0]) {
                    'a' -> voice("en-US", "lexicon-us-en.txt")
                    'b' -> voice("en-GB", "lexicon-gb-en.txt")
                    'e' -> voice("es-ES", espeak = "es")
                    'f' -> voice("fr-FR", espeak = "fr")
                    'h' -> voice("hi-IN", espeak = "hi")
                    'i' -> voice("it-IT", espeak = "it")
                    'p' -> voice("pt-BR", espeak = "pt-br")
                    'z' -> voice("zh-CN", "lexicon-us-en.txt", "lexicon-zh.txt")
                    else -> null
                }
            }
        }
}
