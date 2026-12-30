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
    /** How its site is read, for making a file of it; null to go by the settings. */
    val voice: SiteVoice? = null,
) {
    fun with(voice: SiteVoice?) = PageText(title, language, blocks, startBlock, startOffset, voice)
}

enum class SpeechStatus { IDLE, LOADING, PLAYING, PAUSED }

data class SpeechState(
    val status: SpeechStatus = SpeechStatus.IDLE,
    val title: String = "",
    val position: Int = 0,
    val total: Int = 0,
    val language: Locale? = null,
    val voice: VoiceInfo? = null,
    val sleepMinutes: Int = 0,
    /** Stop where this page ends, whatever is waiting to be read after it. */
    val sleepAtEnd: Boolean = false,
    /** An estimate for the rest of the page, at the speed it is read now. */
    val secondsLeft: Int = 0,
    val hasHeadings: Boolean = false,
    /** The remembered site the page is of, if any. */
    val site: String? = null,
    /** That site has a speed and voice of its own. */
    val ownVoice: Boolean = false,
    val speed: Float = 1f,
) {
    val active get() = status != SpeechStatus.IDLE
    val ready get() = status == SpeechStatus.PLAYING || status == SpeechStatus.PAUSED
}

/**
 * Reads a page aloud, one sentence at a time. The whole text is held here, so reading goes on whatever
 * happens to the page. Main thread only.
 */
class SpeechPlayer(
    private val engine: TtsEngine,
    val settings: VoiceSettings,
    private val scope: CoroutineScope,
    /** How to say certain words. */
    private val words: () -> List<Word> = ::emptyList,
    private val onProblem: (String) -> Unit,
) {
    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private var blocks: List<Block> = emptyList()
    private var sentences: List<Sentence> = emptyList()
    /** How many characters are left from each sentence on. */
    private var left = IntArray(0)
    private var index = 0
    private var link: PageLink? = null
    private var dialogueVoice: VoiceInfo? = null
    private var pronunciation = Pronunciation(emptyList())
    /** Characters said in a second at normal speed; it is learnt from the voice in use. */
    private var pace = PACE

    /** Asked when a page has been read to its end. True if it has something more to read, and has called [begin]. */
    var afterwards: () -> Boolean = { false }
    /** The remembered site that what is being read belongs to. */
    var site: () -> ReadingSite? = { null }
    private var sleepTimer: Job? = null
    /** Goes on after a sentence of which nothing is said. */
    private var silent: Job? = null

    /** Bumped whenever playback is replaced or stopped, so answers meant for the old one are dropped. */
    private var session = 0

    /** Marks a new page as loading, replacing whatever is read now. The token is for [play] or [cancel]. */
    fun begin(): Int {
        endPlayback()
        _state.value = SpeechState(
            status = SpeechStatus.LOADING, sleepMinutes = _state.value.sleepMinutes, sleepAtEnd = _state.value.sleepAtEnd,
            speed = speed,
        )
        return session
    }

    fun play(token: Int, page: PageText, link: PageLink) {
        if (token != session) return
        val language = languageOf(page)
        blocks = page.blocks
        dialogueVoice = null
        split(language, page.startBlock, page.startOffset)
        if (sentences.isEmpty()) return fail("There is no text to read on this page")

        this.link = link
        pace = if (language.language in DENSE) DENSE_PACE else PACE
        _state.value = placed().copy(
            title = page.title, language = language, hasHeadings = page.blocks.any { it.heading },
        )

        engine.prepare { error ->
            if (token != session) return@prepare
            if (error != null) return@prepare fail(error)
            // Only now does the engine know its voices.
            chooseDialogueVoice(language)
            if (dialogueVoice != null) split(language, page.startBlock, page.startOffset)
            if (chooseVoice(language)) speak()
        }
    }

    private fun languageOf(page: PageText): Locale =
        page.language.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag)?.takeIf { it.language.isNotEmpty() }
            ?: Locale.getDefault()

    /** Makes the sentences anew, and finds the one at or after a place in the text. If there is none, it is [or]. */
    private fun split(language: Locale, block: Int, offset: Int, or: (List<Sentence>) -> Int = { 0 }) {
        sentences = Sentences.split(blocks, language, dialogueVoice != null, settings.reading)
        measure()
        val order = blocks.withIndex().associate { it.value.id to it.index }
        val startAt = order[block] ?: 0
        index = sentences.indexOfFirst {
            val at = order.getValue(it.block)
            at > startAt || (at == startAt && it.end > offset)
        }.takeIf { it >= 0 } ?: or(sentences)
    }

    private fun measure() {
        left = IntArray(sentences.size + 1)
        for (i in sentences.indices.reversed()) left[i] = left[i + 1] + sentences[i].spoken.length
    }

    /** The state, with the place the reading is at now. */
    private fun placed(): SpeechState {
        val site = site()
        return _state.value.copy(
            position = index, total = sentences.size,
            secondsLeft = ((left.getOrNull(index) ?: 0) / (pace * speed)).toInt(),
            site = site?.name, ownVoice = site?.voice != null, speed = speed,
        )
    }

    /** The site's own way of being read, looked up each time, as the site can be forgotten meanwhile. */
    private val own: SiteVoice? get() = if (_state.value.active) site()?.voice else null

    val speed: Float get() = own?.speed ?: settings.speed
    fun voiceFor(language: String): String? = own?.voices?.get(language) ?: settings.voiceFor(language)

    /** The text being read, for showing it elsewhere; null if there is none. */
    fun current(): PageText? = sentences.getOrNull(index)?.let {
        PageText(_state.value.title, _state.value.language?.toLanguageTag().orEmpty(), blocks, it.block, it.start)
    }

    /** The words of a sentence of the text being read, as they stand there; null if there is no such sentence. */
    fun sentence(at: Int): String? = sentences.getOrNull(at)?.let { one ->
        blocks.firstOrNull { it.id == one.block }?.text?.substring(one.start, one.end)?.trim()
    }

    /** The headings in the text being read, with the sentences they are. */
    fun headings(): List<Pair<Int, String>> {
        val headings = blocks.filter { it.heading }.associate { it.id to it.text }
        return sentences.withIndex().distinctBy { it.value.block }
            .mapNotNull { (at, sentence) -> headings[sentence.block]?.let { at to it } }
    }

    /** Another view of the same text takes over from the one that was marked until now. */
    fun follow(link: PageLink) {
        if (sentences.isEmpty()) return
        this.link?.clearHighlight()
        this.link = link
        link.highlight(sentences[index], 0, 0, scroll = true)
    }

    /** The page asked for with [begin] could not be read. */
    fun cancel(token: Int, message: String) {
        if (token == session) fail(message)
    }

    private fun chooseVoice(language: Locale): Boolean {
        val voices = engine.voices(language, settings.allowOnline)
        val picked = voiceFor(language.language)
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

    /** One that is gone, or that works online while that is not allowed, is not used. */
    private fun chooseDialogueVoice(language: Locale) {
        val picked = settings.dialogueVoiceFor(language.language)
        dialogueVoice = picked?.let { id -> engine.voices(language, settings.allowOnline).firstOrNull { it.id == id } }
    }

    private fun voiceFor(sentence: Sentence): VoiceInfo? = dialogueVoice?.takeIf { sentence.dialogue } ?: _state.value.voice

    private fun say(sentence: Sentence): Said {
        val words = words()
        if (words != pronunciation.words) pronunciation = Pronunciation(words)
        val said = pronunciation.apply(sentence.spoken)
        // Of a sentence whose words are all to be skipped, the label must not be left alone.
        return if (said.text.none(Char::isLetterOrDigit)) said else said.after(pronunciation.apply(sentence.label).text)
    }

    private fun speak() {
        val sentence = sentences[index]
        val now = session
        _state.value = placed().copy(status = SpeechStatus.PLAYING)
        link?.highlight(sentence, 0, 0, scroll = true)
        val said = say(sentence)
        if (said.text.none(Char::isLetterOrDigit)) {
            // All of it is passed over. Not at once: a page of such sentences would call this ever deeper.
            engine.stop()
            silent = scope.launch { if (now == session) next() }
            return
        }
        if (dialogueVoice != null) {
            val voice = voiceFor(sentence)
            if (voice == null || !engine.setVoice(voice.id)) _state.value.voice?.let { engine.setVoice(it.id) }
        }
        engine.speak(said.text, speed, settings.pitch, object : TtsEngine.Listener {
            private var began = 0L

            override fun onStart() {
                began = System.nanoTime()
            }

            override fun onWord(start: Int, end: Int) {
                if (now != session || !settings.highlightWords) return
                val word = said.range(start, end)
                val from = (sentence.start + word.first).coerceIn(sentence.start, sentence.end)
                val to = (sentence.start + word.last + 1).coerceIn(from, sentence.end)
                link?.highlight(sentence, from, to, scroll = false)
            }

            override fun onDone() {
                if (now != session) return
                learnPace(said.text.length, began)
                next()
            }

            override fun onError(message: String) {
                if (now != session) return
                // Keep the place: the listener can press play again.
                pause()
                onProblem(message)
            }
        })
        if (now != session || _state.value.status != SpeechStatus.PLAYING) return
        val coming = sentences.drop(index + 1).take(LOOK_AHEAD).mapNotNull { next ->
            val text = say(next).text.takeIf { it.any(Char::isLetterOrDigit) }
            voiceFor(next)?.let { voice -> text?.let { Utterance(it, voice.id) } }
        }
        engine.upcoming(coming, speed)
    }

    private fun learnPace(length: Int, began: Long) {
        val seconds = (System.nanoTime() - began) / 1e9f
        if (began == 0L || length < 20 || seconds < 0.5f) return
        pace = 0.85f * pace + 0.15f * (length / seconds / speed).coerceIn(2f, 40f)
    }

    private fun next() {
        if (index + 1 < sentences.size) {
            index++
            speak()
            return
        }
        val now = session
        val language = _state.value.language ?: Locale.getDefault()
        val page = link ?: return finish()
        page.more { more ->
            if (now != session) return@more
            val added = Sentences.split(more, language, dialogueVoice != null, settings.reading)
            // The listener may have skipped back, or paused, while the page was asked.
            val waiting = index == sentences.lastIndex
            if (added.isEmpty()) {
                // Passed over, but still part of the page.
                blocks = blocks + more
                if (waiting && _state.value.status == SpeechStatus.PLAYING) finish()
                return@more
            }
            blocks = blocks + more
            sentences = sentences + added
            measure()
            if (!waiting) return@more
            index++
            if (_state.value.status == SpeechStatus.PLAYING) speak() else _state.value = placed()
        }
    }

    private fun finish() {
        if (_state.value.sleepAtEnd || !afterwards()) stop()
    }

    fun pause() {
        if (_state.value.status != SpeechStatus.PLAYING) return
        silence()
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
        val target = (index + by).coerceIn(0, maxOf(0, sentences.lastIndex))
        if (target != index || by < 0) goTo(target)
    }

    /** To where the headphones' buttons lead back; what is after a page is not known here. */
    fun skipBack(by: SkipBy) = when (by) {
        SkipBy.SENTENCE -> skip(-1)
        SkipBy.PARAGRAPH -> skipParagraph(-1)
        SkipBy.PAGE -> goTo(0)
    }

    /** To the next paragraph, or back to the start of this one and then to those before it. */
    fun skipParagraph(by: Int) = skipTo(by) { true }

    fun skipHeading(by: Int) {
        val headings = blocks.filter { it.heading }.map { it.id }.toSet()
        skipTo(by) { it in headings }
    }

    private fun skipTo(by: Int, wanted: (block: Int) -> Boolean) {
        val starts = sentences.indices.filter {
            (it == 0 || sentences[it - 1].block != sentences[it].block) && wanted(sentences[it].block)
        }
        val target = if (by > 0) starts.firstOrNull { it > index } else starts.lastOrNull { it < index } ?: 0
        if (target != null) goTo(target)
    }

    /** Goes on from another sentence, counted from the start of the page. */
    fun goTo(sentence: Int) {
        if (!_state.value.ready || sentence !in sentences.indices) return
        index = sentence
        if (_state.value.status == SpeechStatus.PLAYING) {
            silence()
            speak()
        } else {
            _state.value = placed()
            link?.highlight(sentences[index], 0, 0, scroll = true)
        }
    }

    /** Goes on from a place in the text being read. */
    fun goTo(block: Int, offset: Int) =
        goTo(sentences.indexOfFirst { it.block == block && it.end > offset })

    fun stop() {
        endPlayback()
        endTimer()
        _state.value = SpeechState()
    }

    private fun silence() {
        silent?.cancel()
        engine.stop()
    }

    private fun endPlayback() {
        session++
        silence()
        link?.clearHighlight()
        link = null
        blocks = emptyList()
        sentences = emptyList()
        left = IntArray(0)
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
        val site = site().takeIf { own != null }
        if (site != null) site.voice = site.voice?.let { it.copy(voices = it.voices + (language.language to voice.id)) }
        else settings.setVoiceFor(language.language, voice.id)
        if (_state.value.active) _state.value = _state.value.copy(voice = voice)
        repeatSentence()
    }

    /** Null reads what people in a story say like the rest. */
    fun setDialogueVoice(voice: VoiceInfo?) {
        val language = _state.value.language ?: Locale.getDefault()
        settings.setDialogueVoiceFor(language.language, voice?.id)
        voicesChanged(false)
    }

    /** No online voice may go on once they are no longer allowed. */
    fun setAllowOnline(allow: Boolean) {
        settings.allowOnline = allow
        val replace = !allow && _state.value.voice?.online == true && _state.value.ready
        if (replace) {
            engine.stop()
            if (!chooseVoice(_state.value.language ?: Locale.getDefault())) return
        }
        voicesChanged(replace)
    }

    private fun voicesChanged(narrator: Boolean) {
        if (!_state.value.ready) return
        val language = _state.value.language ?: Locale.getDefault()
        val before = dialogueVoice
        chooseDialogueVoice(language)
        if (before == dialogueVoice && !narrator) return
        splitAgain(language)
    }

    private fun splitAgain(language: Locale) {
        val at = sentences[index]
        split(language, at.block, at.start) { it.lastIndex.coerceAtLeast(0) }
        if (sentences.isEmpty()) return fail("Nothing is left to read on this page with these settings")
        _state.value.voice?.let { engine.setVoice(it.id) }
        _state.value = placed()
        repeatSentence()
    }

    /** Applies at once, apart from descriptions of pictures that the page was not asked for. */
    fun setReading(options: ReadingOptions) {
        settings.reading = options
        if (_state.value.ready) splitAgain(_state.value.language ?: Locale.getDefault())
    }

    /** Gives the site being read a speed and voice of its own, or takes them away. */
    fun setForSite(on: Boolean) {
        val site = site()?.takeIf { _state.value.ready } ?: return
        val language = _state.value.language ?: Locale.getDefault()
        site.voice = if (!on) null
        else SiteVoice(speed, _state.value.voice?.let { mapOf(language.language to it.id) }.orEmpty())
        if (!on) {
            engine.stop()
            if (!chooseVoice(language)) return
        }
        _state.value = placed()
        if (!on) repeatSentence()
    }

    /**
     * What [page] is said with, for making a file of it: only voices that [usable] approves, and none that is online.
     * Null if there is no such voice.
     */
    fun script(page: PageText, usable: (VoiceInfo) -> Boolean): List<Utterance>? {
        val language = languageOf(page)
        val voices = engine.voices(language, false).filter(usable)
        val voice = voices.firstOrNull { it.id == (page.voice?.voices?.get(language.language) ?: settings.voiceFor(language.language)) }
            ?: voices.firstOrNull() ?: return null
        val dialogue = voices.firstOrNull { it.id == settings.dialogueVoiceFor(language.language) }
        return Sentences.split(page.blocks, language, dialogue != null, settings.reading).mapNotNull { sentence ->
            val text = say(sentence).text.takeIf { it.any(Char::isLetterOrDigit) } ?: return@mapNotNull null
            Utterance(text, (dialogue?.takeIf { sentence.dialogue } ?: voice).id)
        }
    }

    fun setSpeed(speed: Float) {
        val site = site().takeIf { own != null }
        if (site != null) site.voice = site.voice?.copy(speed = speed) else settings.speed = speed
        if (_state.value.ready) _state.value = placed()
        repeatSentence()
    }

    fun setPitch(pitch: Float) {
        settings.pitch = pitch
        repeatSentence()
    }

    /** Engines take a new voice or speed only at the start of an utterance. */
    private fun repeatSentence() {
        if (_state.value.status != SpeechStatus.PLAYING) return
        silence()
        speak()
    }

    /** Pauses after [minutes]; 0 turns the timer off. Paused rather than stopped, so the place is kept. */
    fun setSleepTimer(minutes: Int) {
        endTimer()
        _state.value = _state.value.copy(sleepMinutes = minutes, sleepAtEnd = false)
        if (minutes == 0) return
        sleepTimer = scope.launch {
            delay(minutes * 60_000L - FADE_MS)
            for (step in FADE_STEPS downTo 1) {
                engine.setVolume(step.toFloat() / FADE_STEPS)
                delay(FADE_MS / FADE_STEPS)
            }
            // Between two pages there is no place to keep.
            if (_state.value.status == SpeechStatus.LOADING) stop() else pause()
            engine.setVolume(1f)
            _state.value = _state.value.copy(sleepMinutes = 0)
        }
    }

    /** Stops where this page ends, instead of after some minutes. */
    fun setSleepAtEnd() {
        endTimer()
        _state.value = _state.value.copy(sleepMinutes = 0, sleepAtEnd = true)
    }

    private fun endTimer() {
        sleepTimer?.cancel()
        sleepTimer = null
        engine.setVolume(1f)
    }

    private companion object {
        /** Short sentences are read faster than a slow phone makes the next one. */
        const val LOOK_AHEAD = 3
        /** The voice grows quiet over this long before the timer ends. */
        const val FADE_MS = 30_000L
        const val FADE_STEPS = 30
        const val PACE = 15f
        /** Languages that say much with few characters. */
        val DENSE = setOf("zh", "ja", "ko")
        const val DENSE_PACE = 5f
    }
}
