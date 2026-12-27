package com.abhinavxt.voicer.tts

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class Audio(val samples: FloatArray, val sampleRate: Int)

/** Turns text into sound. Called from one thread at a time, never the main one. */
interface Synthesizer {
    fun generate(voice: NeuralVoice, text: String, speed: Float): Audio

    /** Frees the voice in memory; the next [generate] loads it again. */
    fun release()
}

/**
 * Downloaded neural voices, run on the phone. Speech is made a few sentences ahead, so that there is no gap
 * between them. These voices do not say which word they are at.
 */
class NeuralTtsEngine(
    /** The voices on the phone now. */
    private val installed: () -> List<NeuralVoice>,
    private val synthesizer: Synthesizer,
    private val scope: CoroutineScope,
    private val play: suspend (audio: Audio, pitch: Float) -> Unit = ::playAudio,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : TtsEngine {

    private data class Request(val voice: NeuralVoice, val text: String, val speed: Float)

    // One at a time: the native engine is not thread-safe, and each run uses several cores already.
    private val worker = dispatcher.limitedParallelism(1)

    private val made = LinkedHashMap<Request, Deferred<Result<Audio>>>()
    private var voice: NeuralVoice? = null
    private var current: Request? = null
    private var playing: Job? = null
    private var unloading: Job? = null

    override fun prepare(onReady: (error: String?) -> Unit) = onReady(null)

    override fun voices(language: Locale?, allowOnline: Boolean): List<VoiceInfo> = installed()
        .filter { language == null || sameLanguage(it.locale, language) }
        .sortedWith(
            compareByDescending<NeuralVoice> { language != null && it.locale.country.equals(language.country, true) }
                .thenByDescending { it.locale.country.equals(Locale.getDefault().country, true) }
        )
        .map { VoiceInfo(it.id, it.label, it.locale, online = false, it.model.family.source) }

    override fun setVoice(id: String): Boolean {
        voice = installed().firstOrNull { it.id == id } ?: return false
        return true
    }

    override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) {
        val voice = voice ?: return listener.onError("Choose a voice first")
        playing?.cancel()
        unloading?.cancel()
        val request = Request(voice, text, speed)
        current = request
        val audio = make(request)
        playing = scope.launch {
            val problem = audio.await().mapCatching {
                listener.onStart()
                play(it, pitch)
            }.exceptionOrNull()
            when (problem) {
                null -> listener.onDone()
                is kotlinx.coroutines.CancellationException -> throw problem
                else -> {
                    made.remove(request)
                    listener.onError(
                        if (problem is OutOfMemoryError) "There is not enough free memory for this voice"
                        else "This voice could not be used: ${problem.message ?: problem.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    override fun upcoming(texts: List<String>, speed: Float) {
        val now = current ?: return
        val next = texts.map { Request(now.voice, it, speed) }
        keep(next.toSet() + now)
        next.forEach(::make)
    }

    private fun make(request: Request): Deferred<Result<Audio>> = made.getOrPut(request) {
        // Caught here, and errors too: loading native code fails with those.
        scope.async(worker) { runCatching { synthesizer.generate(request.voice, request.text, request.speed) } }
    }

    private fun keep(wanted: Set<Request>) {
        val unwanted = made.filterKeys { it !in wanted }
        unwanted.values.forEach { it.cancel() }
        made.keys.removeAll(unwanted.keys)
    }

    /** The current sentence is kept, for a quick resume, until the voice is unloaded. */
    override fun stop() {
        playing?.cancel()
        playing = null
        keep(setOfNotNull(current))
        unloading?.cancel()
        // The larger voices take hundreds of megabytes.
        unloading = scope.launch {
            delay(UNLOAD_AFTER_MS)
            keep(emptySet())
            current = null
            withContext(worker) { synthesizer.release() }
        }
    }

    private companion object {
        const val UNLOAD_AFTER_MS = 60_000L
    }
}
