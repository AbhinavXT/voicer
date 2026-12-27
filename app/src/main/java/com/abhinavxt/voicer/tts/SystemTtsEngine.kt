package com.abhinavxt.voicer.tts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/**
 * A text-to-speech engine installed on the phone: Google's, or the one the phone is set to use. When those are the
 * same, only the first has voices.
 */
class SystemTtsEngine(private val context: Context, private val source: VoiceSource) : TtsEngine {

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private val waiting = mutableListOf<(String?) -> Unit>()

    private var utterance = 0L
    private var listener: TtsEngine.Listener? = null
    private var volume = 1f

    override fun prepare(onReady: (error: String?) -> Unit) {
        if (ready) return onReady(null)
        waiting += onReady
        if (tts != null) return
        // Asked for an engine that is missing, Android would quietly start another.
        if (source == VoiceSource.GOOGLE && !hasGoogle(context)) return answer("Google's voices are not installed.")
        // Posted, because some engines call back before the constructor has returned.
        val onInit = TextToSpeech.OnInitListener { status -> main.post { onInit(status) } }
        tts = if (source == VoiceSource.GOOGLE) TextToSpeech(context, onInit, GOOGLE) else TextToSpeech(context, onInit)
    }

    private fun onInit(status: Int) {
        val engine = tts
        if (source == VoiceSource.PHONE && engine?.defaultEngine == GOOGLE) {
            // Ready, with no voices of its own.
            engine.shutdown()
            tts = null
            ready = true
        } else if (status == TextToSpeech.SUCCESS && engine != null) {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            engine.setOnUtteranceProgressListener(progress)
            ready = true
        } else {
            engine?.shutdown()
            tts = null
        }
        answer(if (ready) null else "No text-to-speech engine is available. Install one in the phone's settings.")
    }

    private fun answer(error: String?) {
        waiting.toList().also { waiting.clear() }.forEach { it(error) }
    }

    override fun voices(language: Locale?, allowOnline: Boolean): List<VoiceInfo> {
        val usable = usable()
        val names = names()
        if (usable.isEmpty() && language != null) return listOfNotNull(unnamedVoice(language))
        return usable
            .filter { language == null || sameLanguage(it.locale, language) }
            .filter { allowOnline || !it.isNetworkConnectionRequired }
            .sortedWith(
                compareByDescending<Voice> { language != null && it.locale.country.equals(language.country, true) }
                    .thenByDescending { it.locale.country.equals(Locale.getDefault().country, true) }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )
            .map { VoiceInfo(it.name, displayName(it, names), it.locale, it.isNetworkConnectionRequired, source) }
    }

    // Some engines throw or return null here.
    private fun listed(): List<Voice> = runCatching { tts?.voices }.getOrNull().orEmpty().filterNotNull()

    /** Google's engine marks online voices as not installed too, though they need no installing. */
    private fun usable(): List<Voice> = listed().filter {
        it.isNetworkConnectionRequired || TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
    }

    /** Engines that list no voices at all can still know the language. */
    private fun unnamedVoice(language: Locale): VoiceInfo? {
        val known = listed().isEmpty() &&
            (tts?.isLanguageAvailable(language) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        return if (known) VoiceInfo(LANGUAGE + language.toLanguageTag(), language.displayName, language, false, source) else null
    }

    override fun setVoice(id: String): Boolean {
        if (id.startsWith(LANGUAGE)) {
            val result = tts?.setLanguage(Locale.forLanguageTag(id.removePrefix(LANGUAGE)))
            return result != null && result >= TextToSpeech.LANG_AVAILABLE
        }
        val voice = usable().firstOrNull { it.name == id } ?: return false
        return tts?.setVoice(voice) == TextToSpeech.SUCCESS
    }

    override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) {
        val engine = tts ?: return listener.onError("Text-to-speech is not running")
        this.listener = listener
        val id = ++utterance
        engine.setSpeechRate(speed)
        engine.setPitch(pitch)
        val how = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) }
        if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, how, id.toString()) != TextToSpeech.SUCCESS) {
            // The engine may have died; a new one is started by the next prepare().
            engine.shutdown()
            tts = null
            ready = false
            main.post { deliver(id.toString()) { it.onError("The text-to-speech engine stopped") } }
        }
    }

    override fun setVolume(volume: Float) {
        this.volume = volume
    }

    override fun stop() {
        utterance++
        listener = null
        tts?.stop()
    }

    private fun deliver(id: String?, call: (TtsEngine.Listener) -> Unit) {
        if (id == utterance.toString()) listener?.let(call)
    }

    private val progress = object : UtteranceProgressListener() {
        private fun post(id: String?, call: (TtsEngine.Listener) -> Unit) {
            main.post { deliver(id, call) }
        }

        override fun onStart(id: String?) = post(id) { it.onStart() }
        override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) = post(id) { it.onWord(start, end) }
        override fun onDone(id: String?) = post(id) { it.onDone() }

        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) = onError(id, TextToSpeech.ERROR)
        override fun onError(id: String?, code: Int) = post(id) {
            it.onError(
                when (code) {
                    TextToSpeech.ERROR_NETWORK, TextToSpeech.ERROR_NETWORK_TIMEOUT ->
                        "This voice needs a network connection"
                    TextToSpeech.ERROR_NOT_INSTALLED_YET -> "This voice is still being installed"
                    else -> "The text-to-speech engine reported an error ($code)"
                }
            )
        }
    }

    /** By place, then code. From every voice listed, so that installing one does not rename the others. */
    private fun names(): Map<String, Map<String, String>> =
        listed().groupBy(::place).mapValues { (_, voices) -> VoiceNames.forCodes(voices.map(::code)) }

    private fun displayName(voice: Voice, names: Map<String, Map<String, String>>): String {
        val place = place(voice)
        val name = names[place]?.get(code(voice)) ?: voice.name
        val from = if (source == VoiceSource.GOOGLE) "Google" else "phone voice"
        return VoiceNames.label(place, name, from, "online".takeIf { voice.isNetworkConnectionRequired })
    }

    private fun place(voice: Voice) = voice.locale.displayCountry.ifBlank { voice.locale.displayLanguage }

    /** Google's "en-gb-x-gba-network" and "en-gb-x-gba-local" are the same speaker, online and offline. */
    private fun code(voice: Voice) = voice.name.removeSuffix("-network").removeSuffix("-local")

    companion object {
        /** Speech Services by Google. */
        const val GOOGLE = "com.google.android.tts"
        private const val LANGUAGE = "language:"

        fun hasGoogle(context: Context): Boolean = context.packageManager
            .queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE).setPackage(GOOGLE), 0)
            .isNotEmpty()
    }
}

/** Compares languages whether an engine writes them as "en" or "eng". */
internal fun sameLanguage(a: Locale, b: Locale): Boolean = iso3(a) == iso3(b)

private fun iso3(locale: Locale): String {
    val code = runCatching { locale.isO3Language }.getOrDefault(locale.language).lowercase(Locale.ROOT)
    // Pages call Norwegian "no" or, more exactly, Bokmål.
    return if (code == "nob") "nor" else code
}
