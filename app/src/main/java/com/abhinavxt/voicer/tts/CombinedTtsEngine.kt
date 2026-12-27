package com.abhinavxt.voicer.tts

import java.util.Locale

/** The downloaded neural voices and the phone's own, as one engine. */
class CombinedTtsEngine(private val neural: TtsEngine, private val system: TtsEngine) : TtsEngine {
    private var current = system

    /** Neural voices work even on a phone that has no speech engine. */
    override fun prepare(onReady: (error: String?) -> Unit) = system.prepare { error ->
        onReady(error?.takeIf { neural.voices(null, false).isEmpty() })
    }

    /** Neural voices first: the listener went and got them. */
    override fun voices(language: Locale?, allowOnline: Boolean): List<VoiceInfo> =
        neural.voices(language, allowOnline) + system.voices(language, allowOnline)

    override fun setVoice(id: String): Boolean {
        val engine = if (id.startsWith(NeuralVoice.PREFIX)) neural else system
        if (!engine.setVoice(id)) return false
        if (engine !== current) current.stop()
        current = engine
        return true
    }

    override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) =
        current.speak(text, speed, pitch, listener)

    override fun upcoming(texts: List<String>, speed: Float) = current.upcoming(texts, speed)

    override fun stop() = current.stop()
}
