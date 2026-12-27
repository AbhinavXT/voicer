package com.abhinavxt.voicer.tts

import java.util.Locale

/** Where a voice comes from. In the order they are listed in: the downloaded ones first, the most natural on top. */
enum class VoiceSource(val label: String) {
    KOKORO("Kokoro"), KITTEN("Kitten"), PIPER("Piper"), GOOGLE("Google"), PHONE("This phone's own")
}

data class VoiceInfo(
    val id: String,
    val name: String,
    val locale: Locale,
    /** The voice's provider receives the text it reads. */
    val online: Boolean,
    val source: VoiceSource = VoiceSource.PHONE,
)

/** Something to say, and the id of the voice to say it with. */
data class Utterance(val text: String, val voice: String)

/**
 * A speech synthesiser. [SpeechPlayer] owns the queue and asks for one sentence at a time.
 *
 * Every callback arrives on the main thread. After [stop], or once a newer [speak] starts, callbacks of the
 * earlier utterance never arrive.
 */
interface TtsEngine {
    /** Starts the engine if needed. [onReady] gets null, or why it cannot be used. */
    fun prepare(onReady: (error: String?) -> Unit)

    /** Usable voices for [language], best first; all languages when null. */
    fun voices(language: Locale?, allowOnline: Boolean): List<VoiceInfo>

    /** False if the voice cannot be used. */
    fun setVoice(id: String): Boolean

    fun speak(text: String, speed: Float, pitch: Float, listener: Listener)

    /** The sentences that follow the one just given to [speak], for engines that need time to make speech. */
    fun upcoming(next: List<Utterance>, speed: Float) = Unit

    /** From 0 to 1. Engines that cannot change it in mid-sentence do so from the next one. */
    fun setVolume(volume: Float) = Unit

    fun stop()

    interface Listener {
        fun onStart()
        /** The [start, end) range of the spoken text now being said. Not every engine reports it. */
        fun onWord(start: Int, end: Int)
        fun onDone()
        fun onError(message: String)
    }
}
