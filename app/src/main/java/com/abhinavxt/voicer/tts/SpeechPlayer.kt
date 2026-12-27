package com.abhinavxt.voicer.tts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/** The page being read. It may be gone while its text is still read: then all of this does nothing. */
interface PageLink {
    /** [wordStart] and [wordEnd] are positions in the block, equal when there is no word to mark. */
    fun highlight(sentence: Sentence, wordStart: Int, wordEnd: Int, scroll: Boolean)
    fun clearHighlight()

    /** Text added since the last request. Always answers, with an empty list if there is none. */
    fun more(answer: (List<Block>) -> Unit)
}

class PageText(
    val title: String,
    /** Language tag, or blank if unknown. */
    val language: String,
    val blocks: List<Block>,
    val startBlock: Int = 0,
    val startOffset: Int = 0,
)

enum class SpeechStatus { IDLE, LOADING, PLAYING, PAUSED }

data class SpeechState(
    val status: SpeechStatus = SpeechStatus.IDLE,
    val title: String = "",
    val position: Int = 0,
    val total: Int = 0,
    val language: Locale? = null,
    val voice: VoiceInfo? = null,
    val sleepMinutes: Int = 0,
) {
    val active get() = status != SpeechStatus.IDLE
}

/**
 * Reads a page aloud, one sentence at a time. The whole text is held here, so reading goes on whatever
 * happens to the page. Main thread only.
 */
class SpeechPlayer(
    private val engine: TtsEngine,
    val settings: VoiceSettings,
    private val scope: CoroutineScope,
    private val onProblem: (String) -> Unit,
) {
    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private var sentences: List<Sentence> = emptyList()
    private var index = 0
    private var link: PageLink? = null
    private var sleepTimer: Job? = null

    /** Bumped whenever playback is replaced or stopped, so answers meant for the old one are dropped. */
    private var session = 0

    /** Marks a new page as loading, replacing whatever is read now. The token is for [play] or [cancel]. */
    fun begin(): Int {
        endPlayback()
        _state.value = SpeechState(status = SpeechStatus.LOADING, sleepMinutes = _state.value.sleepMinutes)
        return session
    }

    fun play(token: Int, page: PageText, link: PageLink) {
        if (token != session) return
        val language = page.language.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag)
            ?.takeIf { it.language.isNotEmpty() } ?: Locale.getDefault()
        val all = Sentences.split(page.blocks, language)
        if (all.isEmpty()) return fail("There is no text to read on this page")

        sentences = all
        this.link = link
        val order = page.blocks.withIndex().associate { it.value.id to it.index }
        val startAt = order[page.startBlock] ?: 0
        index = all.indexOfFirst {
            val at = order.getValue(it.block)
            at > startAt || (at == startAt && it.end > page.startOffset)
        }.coerceAtLeast(0)
        _state.value = _state.value.copy(title = page.title, language = language, position = index, total = all.size)

        engine.prepare { error ->
            if (token != session) return@prepare
            if (error != null) return@prepare fail(error)
            if (chooseVoice(language)) speak()
        }
    }

    /** The page asked for with [begin] could not be read. */
    fun cancel(token: Int, message: String) {
        if (token == session) fail(message)
    }

    private fun chooseVoice(language: Locale): Boolean {
        val voices = engine.voices(language, settings.allowOnline)
        val picked = settings.voiceFor(language.language)
        val candidates = voices.filter { it.id == picked } + voices.filter { it.id != picked }
        val voice = candidates.firstOrNull { engine.setVoice(it.id) }
        if (voice == null) {
            val name = language.displayLanguage
            fail(
                if (!settings.allowOnline && engine.voices(language, true).isNotEmpty())
                    "Only online voices are available for $name. Allow them in Voice settings, or install an offline one."
                else "No $name voice is installed. Download one in Voice settings, or add one in the phone's settings."
            )
            return false
        }
        _state.value = _state.value.copy(voice = voice)
        return true
    }

    private fun speak() {
        val sentence = sentences[index]
        val now = session
        _state.value = _state.value.copy(status = SpeechStatus.PLAYING, position = index, total = sentences.size)
        link?.highlight(sentence, 0, 0, scroll = true)
        engine.speak(sentence.spoken, settings.speed, settings.pitch, object : TtsEngine.Listener {
            override fun onStart() = Unit

            override fun onWord(start: Int, end: Int) {
                if (now != session || !settings.highlightWords) return
                val from = (sentence.start + start).coerceIn(sentence.start, sentence.end)
                val to = (sentence.start + end).coerceIn(from, sentence.end)
                link?.highlight(sentence, from, to, scroll = false)
            }

            override fun onDone() {
                if (now == session) next()
            }

            override fun onError(message: String) {
                if (now != session) return
                // Keep the place: the listener can press play again.
                pause()
                onProblem(message)
            }
        })
        if (now != session || _state.value.status != SpeechStatus.PLAYING) return
        engine.upcoming(sentences.drop(index + 1).take(LOOK_AHEAD).map { it.spoken }, settings.speed)
    }

    private fun next() {
        if (index + 1 < sentences.size) {
            index++
            speak()
            return
        }
        val now = session
        val language = _state.value.language ?: Locale.getDefault()
        val page = link ?: return stop()
        page.more { blocks ->
            if (now != session) return@more
            val added = Sentences.split(blocks, language)
            if (added.isEmpty()) return@more stop()
            val waiting = index == sentences.lastIndex
            sentences = sentences + added
            // The listener may have skipped back while the page was asked.
            if (!waiting) return@more
            index++
            if (_state.value.status == SpeechStatus.PLAYING) speak()
            else _state.value = _state.value.copy(position = index, total = sentences.size)
        }
    }

    fun pause() {
        if (_state.value.status != SpeechStatus.PLAYING) return
        engine.stop()
        _state.value = _state.value.copy(status = SpeechStatus.PAUSED)
    }

    fun resume() {
        if (_state.value.status != SpeechStatus.PAUSED) return
        val now = session
        // The engine may have been killed while paused.
        engine.prepare { error ->
            if (now != session || _state.value.status != SpeechStatus.PAUSED) return@prepare
            if (error != null) return@prepare onProblem(error)
            val voice = _state.value.voice
            // The voice may have been removed while paused.
            if ((voice != null && engine.setVoice(voice.id)) || chooseVoice(_state.value.language ?: Locale.getDefault())) {
                speak()
            }
        }
    }

    fun toggle() = if (_state.value.status == SpeechStatus.PLAYING) pause() else resume()

    fun skip(by: Int) {
        val status = _state.value.status
        if (status != SpeechStatus.PLAYING && status != SpeechStatus.PAUSED) return
        val target = (index + by).coerceIn(0, sentences.lastIndex)
        if (target == index && by > 0) return
        index = target
        if (status == SpeechStatus.PLAYING) {
            engine.stop()
            speak()
        } else {
            _state.value = _state.value.copy(position = index)
            link?.highlight(sentences[index], 0, 0, scroll = true)
        }
    }

    fun stop() {
        endPlayback()
        sleepTimer?.cancel()
        sleepTimer = null
        _state.value = SpeechState()
    }

    private fun endPlayback() {
        session++
        engine.stop()
        link?.clearHighlight()
        link = null
        sentences = emptyList()
        index = 0
    }

    private fun fail(message: String) {
        stop()
        onProblem(message)
    }

    // Settings

    /** Voices for the page being read, or for the phone's language. */
    fun voices(): List<VoiceInfo> =
        engine.voices(_state.value.language ?: Locale.getDefault(), settings.allowOnline)

    fun prepareVoices(onReady: () -> Unit) = engine.prepare { if (it == null) onReady() else onProblem(it) }

    fun setVoice(voice: VoiceInfo) {
        if (!engine.setVoice(voice.id)) return onProblem("That voice cannot be used right now")
        val language = _state.value.language ?: Locale.getDefault()
        settings.setVoiceFor(language.language, voice.id)
        if (_state.value.active) _state.value = _state.value.copy(voice = voice)
        repeatSentence()
    }

    fun setSpeed(speed: Float) {
        settings.speed = speed
        repeatSentence()
    }

    fun setPitch(pitch: Float) {
        settings.pitch = pitch
        repeatSentence()
    }

    /** Engines take a new voice or speed only at the start of an utterance. */
    private fun repeatSentence() {
        if (_state.value.status != SpeechStatus.PLAYING) return
        engine.stop()
        speak()
    }

    /** Pauses after [minutes]; 0 turns the timer off. Paused rather than stopped, so the place is kept. */
    fun setSleepTimer(minutes: Int) {
        sleepTimer?.cancel()
        sleepTimer = null
        _state.value = _state.value.copy(sleepMinutes = minutes)
        if (minutes == 0) return
        sleepTimer = scope.launch {
            delay(minutes * 60_000L)
            pause()
            _state.value = _state.value.copy(sleepMinutes = 0)
        }
    }

    private companion object {
        /** Short sentences are read faster than a slow phone makes the next one. */
        const val LOOK_AHEAD = 3
    }
}
