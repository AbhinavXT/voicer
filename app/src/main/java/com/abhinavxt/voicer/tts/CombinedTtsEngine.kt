package com.abhinavxt.voicer.tts

import java.util.Locale

/**
 * The downloaded neural voices, and those of the engines installed on the phone, as one engine. The [installed]
 * ones come in order of preference: should two have a voice of the same id, the first one's is used.
 */
class CombinedTtsEngine(private val neural: TtsEngine, private val installed: List<TtsEngine>) : TtsEngine {
    private var current = neural

    /** Any engine will do, and neural voices work even on a phone that has none. */
    override fun prepare(onReady: (error: String?) -> Unit) {
        val errors = mutableListOf<String?>()
        for (engine in installed) engine.prepare { error ->
            errors += error
            if (errors.size == installed.size) {
                onReady(errors.last().takeIf { null !in errors && neural.voices(null, false).isEmpty() })
            }
        }
    }

    /** Neural voices first: the listener went and got them. */
    override fun voices(language: Locale?, allowOnline: Boolean): List<VoiceInfo> =
        (listOf(neural) + installed).flatMap { it.voices(language, allowOnline) }.distinctBy { it.id }

    override fun setVoice(id: String): Boolean {
        val engines = if (id.startsWith(NeuralVoice.PREFIX)) listOf(neural) else installed
        val engine = engines.firstOrNull { it.setVoice(id) } ?: return false
        if (engine !== current) current.stop()
        current = engine
        return true
    }

    override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) =
        current.speak(text, speed, pitch, listener)

    /** Only neural voices need the time. One may take turns with a voice of another engine. */
    override fun upcoming(next: List<Utterance>, speed: Float) =
        neural.upcoming(next.filter { it.voice.startsWith(NeuralVoice.PREFIX) }, speed)

    override fun setVolume(volume: Float) = (installed + neural).forEach { it.setVolume(volume) }

    override fun stop() {
        current.stop()
        // What it has made ahead, for a voice that takes turns with another engine's.
        if (current !== neural) neural.stop()
    }
}
