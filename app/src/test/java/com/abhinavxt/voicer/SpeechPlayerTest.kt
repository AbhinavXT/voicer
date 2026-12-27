package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.PageLink
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.Sentence
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.TtsEngine
import com.abhinavxt.voicer.tts.VoiceInfo
import com.abhinavxt.voicer.tts.VoiceSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechPlayerTest {

    private class FakeEngine : TtsEngine {
        val spoken = mutableListOf<String>()
        var listener: TtsEngine.Listener? = null
        var all = listOf(
            VoiceInfo("en1", "en1", Locale.UK, false),
            VoiceInfo("en2", "en2", Locale.US, false),
            VoiceInfo("fr-online", "fr", Locale.FRANCE, true),
        )
        var voice: String? = null

        override fun prepare(onReady: (String?) -> Unit) = onReady(null)
        override fun voices(language: Locale?, allowOnline: Boolean) =
            all.filter { (language == null || it.locale.language == language.language) && (allowOnline || !it.online) }
        override fun setVoice(id: String): Boolean {
            voice = id
            return true
        }
        override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) {
            spoken += text
            this.listener = listener
        }
        var next = emptyList<String>()
        override fun upcoming(texts: List<String>, speed: Float) {
            next = texts
        }
        override fun stop() {
            listener = null
        }
        fun finish() = listener!!.onDone()
    }

    private class FakeSettings : VoiceSettings {
        override var speed = 1f
        override var pitch = 1f
        override var allowOnline = false
        override var highlightWords = true
        val voices = mutableMapOf<String, String>()
        override fun voiceFor(language: String) = voices[language]
        override fun setVoiceFor(language: String, voice: String) { voices[language] = voice }
    }

    private class FakePage : PageLink {
        val marks = mutableListOf<List<Int>>()
        var cleared = 0
        val later = ArrayDeque<List<Block>>()
        override fun highlight(sentence: Sentence, wordStart: Int, wordEnd: Int, scroll: Boolean) {
            marks += listOf(sentence.block, sentence.start, sentence.end, wordStart, wordEnd)
        }
        override fun clearHighlight() { cleared++ }
        override fun more(answer: (List<Block>) -> Unit) = answer(later.removeFirstOrNull().orEmpty())
    }

    private val engine = FakeEngine()
    private val settings = FakeSettings()
    private val page = FakePage()
    private val problems = mutableListOf<String>()

    private fun TestScope.player() = SpeechPlayer(engine, settings, backgroundScope) { problems += it }

    private fun text(vararg blocks: String, lang: String = "en", block: Int = 0, offset: Int = 0) =
        PageText("Title", lang, blocks.mapIndexed(::Block), block, offset)

    @Test
    fun readsToTheEndThenWhatLoadedLater() = runTest {
        val player = player()
        page.later += listOf(Block(2, "Five."))
        player.play(player.begin(), text("One. Two.", "Three."), page)
        repeat(3) { engine.finish() }
        assertEquals(listOf("One.", "Two.", "Three.", "Five."), engine.spoken)
        engine.finish()
        assertEquals(SpeechStatus.IDLE, player.state.value.status)
    }

    @Test
    fun startsAtTheSelection() = runTest {
        val player = player()
        player.play(player.begin(), text("One.", "Two. Three.", block = 1, offset = 6), page)
        assertEquals(listOf("Three."), engine.spoken)
    }

    @Test
    fun tellsTheEngineWhatComesNext() = runTest {
        val player = player()
        player.play(player.begin(), text("One. Two. Three. Four. Five."), page)
        assertEquals(listOf("Two.", "Three.", "Four."), engine.next)
        repeat(4) { engine.finish() }
        assertEquals(emptyList<String>(), engine.next)
    }

    @Test
    fun marksWordsWhereTheyAreInTheBlock() = runTest {
        val player = player()
        player.play(player.begin(), text("One. Two three."), page)
        engine.finish()
        engine.listener!!.onWord(4, 9)
        assertEquals(listOf(0, 5, 15, 9, 14), page.marks.last())
    }

    @Test
    fun pauseKeepsThePlaceAndSkipMovesIt() = runTest {
        val player = player()
        player.play(player.begin(), text("One. Two. Three."), page)
        player.pause()
        player.skip(1)
        assertEquals(listOf("One."), engine.spoken)
        player.resume()
        assertEquals(listOf("One.", "Two."), engine.spoken)
        player.skip(-1)
        assertEquals("One.", engine.spoken.last())
    }

    @Test
    fun aNewerRequestReplacesOneStillLoading() = runTest {
        val player = player()
        val old = player.begin()
        val new = player.begin()
        player.play(old, text("Old."), page)
        assertTrue(engine.spoken.isEmpty())
        player.play(new, text("New."), page)
        player.cancel(old, "gone")
        assertEquals(listOf("New."), engine.spoken)
        assertEquals(SpeechStatus.PLAYING, player.state.value.status)
    }

    @Test
    fun usesThePickedVoiceForTheLanguage() = runTest {
        settings.voices["en"] = "en2"
        val player = player()
        player.play(player.begin(), text("One."), page)
        assertEquals("en2", engine.voice)
    }

    @Test
    fun onlineVoicesAreNeverUsedUnasked() = runTest {
        val player = player()
        player.play(player.begin(), text("Bonjour.", lang = "fr"), page)
        assertTrue(engine.spoken.isEmpty())
        assertTrue(problems.single().contains("online"))
        settings.allowOnline = true
        player.play(player.begin(), text("Bonjour.", lang = "fr"), page)
        assertEquals("fr-online", engine.voice)
    }

    @Test
    fun anErrorPausesAtTheSamePlace() = runTest {
        val player = player()
        player.play(player.begin(), text("One. Two."), page)
        engine.finish()
        engine.listener!!.onError("broken")
        assertEquals(SpeechStatus.PAUSED, player.state.value.status)
        player.resume()
        assertEquals(listOf("One.", "Two.", "Two."), engine.spoken)
    }

    @Test
    fun theSleepTimerPauses() = runTest {
        val player = player()
        player.play(player.begin(), text("One."), page)
        player.setSleepTimer(15)
        advanceTimeBy(15 * 60_000L + 1)
        assertEquals(SpeechStatus.PAUSED, player.state.value.status)
        assertEquals(0, player.state.value.sleepMinutes)
    }

    @Test
    fun emptyPagesSaySo() = runTest {
        val player = player()
        player.play(player.begin(), text("***"), page)
        assertEquals(SpeechStatus.IDLE, player.state.value.status)
        assertEquals(1, problems.size)
    }
}
