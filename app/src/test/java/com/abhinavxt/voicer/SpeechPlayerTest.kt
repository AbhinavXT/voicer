package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.PageLink
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.Sentence
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.TtsEngine
import com.abhinavxt.voicer.tts.Utterance
import com.abhinavxt.voicer.tts.VoiceInfo
import com.abhinavxt.voicer.tts.VoiceSettings
import com.abhinavxt.voicer.tts.Word
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechPlayerTest {

    private class FakeEngine : TtsEngine {
        val spoken = mutableListOf<String>()
        val said = mutableListOf<Pair<String?, String>>()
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
            said += voice to text
            this.listener = listener
        }
        var next = emptyList<String>()
        override fun upcoming(next: List<Utterance>, speed: Float) {
            this.next = next.map { it.text }
        }
        val volumes = mutableListOf<Float>()
        override fun setVolume(volume: Float) { volumes += volume }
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
        var dialogue: String? = null
        override fun dialogueVoiceFor(language: String) = dialogue
        override fun setDialogueVoiceFor(language: String, voice: String?) { dialogue = voice }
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
    private var words = emptyList<Word>()

    private fun TestScope.player() = SpeechPlayer(engine, settings, backgroundScope, { words }) { problems += it }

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

    @Test
    fun goesOnToWhatComesAfterThePageUnlessToldToStopThere() = runTest {
        val player = player()
        var asked = 0
        player.afterwards = { asked++; player.play(player.begin(), text("Next page."), FakePage()); true }
        player.play(player.begin(), text("One."), page)
        engine.finish()
        assertEquals(listOf("One.", "Next page."), engine.spoken)
        player.setSleepAtEnd()
        engine.finish()
        assertEquals(1, asked)
        assertEquals(SpeechStatus.IDLE, player.state.value.status)
    }

    @Test
    fun aPausedPageDoesNotGoOnWhenThereIsNoMore() = runTest {
        val player = player()
        var asked = 0
        player.afterwards = { asked++; false }
        lateinit var later: (List<Block>) -> Unit
        val slow = object : PageLink {
            override fun highlight(sentence: Sentence, wordStart: Int, wordEnd: Int, scroll: Boolean) = Unit
            override fun clearHighlight() = Unit
            override fun more(answer: (List<Block>) -> Unit) { later = answer }
        }
        player.play(player.begin(), text("One."), slow)
        engine.finish()
        player.pause()
        later(emptyList())
        assertEquals(SpeechStatus.PAUSED, player.state.value.status)
        assertEquals(0, asked)
    }

    @Test
    fun wordsAreSaidAsTaughtAndStillMarkedInPlace() = runTest {
        words = listOf(Word("Siobhan", "Shi vawn"), Word("Ugh", ""))
        val player = player()
        player.play(player.begin(), text("Then Siobhan left. Ugh. Good."), page)
        assertEquals("Then Shi vawn left.", engine.spoken.last())
        engine.listener!!.onWord(9, 13)
        assertEquals("a part of the replacement marks the whole word", listOf(0, 0, 18, 5, 12), page.marks.last())
        engine.listener!!.onWord(14, 18)
        assertEquals(listOf(0, 0, 18, 13, 17), page.marks.last())
        engine.finish()
        runCurrent()
        assertEquals("a sentence of skipped words is passed over", "Good.", engine.spoken.last())
    }

    @Test
    fun dialogueHasItsOwnVoice() = runTest {
        settings.dialogue = "en2"
        val player = player()
        player.play(player.begin(), text("“Good morning,” she said. The “thing” was gone."), page)
        repeat(2) { engine.finish() }
        assertEquals(
            listOf("en2" to "“Good morning,”", "en1" to "she said.", "en1" to "The “thing” was gone."), engine.said,
        )
        player.setDialogueVoice(null)
        assertEquals("en1" to "The “thing” was gone.", engine.said.last())
        player.skipParagraph(-1)
        assertEquals("en1" to "“Good morning,” she said.", engine.said.last())
    }

    @Test
    fun anOnlineVoiceStopsBeingUsedAsSoonAsItIsNotAllowed() = runTest {
        engine.all = listOf(VoiceInfo("net", "net", Locale.UK, true), VoiceInfo("en1", "en1", Locale.UK, false))
        settings.allowOnline = true
        settings.voices["en"] = "net"
        settings.dialogue = "net"
        val player = player()
        player.play(player.begin(), text("“Hello.” She left. “Bye.”"), page)
        assertEquals("net", engine.said.last().first)
        player.setAllowOnline(false)
        engine.said.clear()
        player.skip(1)
        assertEquals(SpeechStatus.PLAYING, player.state.value.status)
        assertEquals(setOf<String?>("en1"), engine.said.map { it.first }.toSet())
        assertEquals(null, player.script(text("One."), { it.online }))
    }

    @Test
    fun skipsByParagraphAndHeading() = runTest {
        val player = player()
        val blocks = listOf(
            Block(0, "Title", heading = true), Block(1, "One. Two."), Block(2, "Three."),
            Block(3, "Part", heading = true), Block(4, "Four."),
        )
        player.play(player.begin(), PageText("T", "en", blocks), page)
        player.skipParagraph(1)
        player.skip(1)
        assertEquals("Two.", engine.spoken.last())
        player.skipParagraph(-1)
        assertEquals("One.", engine.spoken.last())
        player.skipHeading(1)
        assertEquals("Part", engine.spoken.last())
        player.skipHeading(1)
        assertEquals("nothing after the last heading", "Part", engine.spoken.last())
        player.goTo(2, 3)
        assertEquals("Three.", engine.spoken.last())
        assertTrue(player.state.value.hasHeadings)
    }

    @Test
    fun theVoiceFadesBeforeTheTimerEnds() = runTest {
        val player = player()
        player.play(player.begin(), text("One."), page)
        player.setSleepTimer(15)
        advanceTimeBy(15 * 60_000L - 10_000)
        assertTrue(engine.volumes.last() in 0.2f..0.5f)
        advanceTimeBy(10_001)
        assertEquals(1f, engine.volumes.last())
        assertEquals(SpeechStatus.PAUSED, player.state.value.status)
    }
}
