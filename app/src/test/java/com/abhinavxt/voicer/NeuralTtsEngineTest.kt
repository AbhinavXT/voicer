package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.Audio
import com.abhinavxt.voicer.tts.CombinedTtsEngine
import com.abhinavxt.voicer.tts.NeuralCatalog
import com.abhinavxt.voicer.tts.NeuralTtsEngine
import com.abhinavxt.voicer.tts.NeuralVoice
import com.abhinavxt.voicer.tts.Synthesizer
import com.abhinavxt.voicer.tts.TtsEngine
import com.abhinavxt.voicer.tts.Utterance
import com.abhinavxt.voicer.tts.VoiceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class NeuralTtsEngineTest {
    private val made = mutableListOf<String>()
    private var released = 0
    private var failure: Throwable? = null
    private val events = mutableListOf<String>()
    private var playback = CompletableDeferred<Unit>()
    private var installed = NeuralCatalog.models.filter { it.id == "kokoro-multi-lang-v1_0" }.flatMap { it.voices }

    private val synthesizer = object : Synthesizer {
        override fun generate(voice: NeuralVoice, text: String, speed: Float): Audio {
            failure?.let { throw it }
            made += text
            return Audio(FloatArray(1), 24000)
        }
        override fun release() { released++ }
    }

    private fun TestScope.engine() = NeuralTtsEngine(
        { installed }, synthesizer, backgroundScope, { _, _, _ -> playback.await() }, StandardTestDispatcher(testScheduler),
    ).apply { assertTrue(setVoice(installed.first().id)) }

    private fun coming(vararg texts: String) = texts.map { Utterance(it, installed.first().id) }

    private fun listener(name: String) = object : TtsEngine.Listener {
        override fun onStart() { events += "$name started" }
        override fun onWord(start: Int, end: Int) = Unit
        override fun onDone() { events += "$name done" }
        override fun onError(message: String) { events += "$name failed" }
    }

    @Test
    fun makesTheNextSentencesWhileOneIsHeard() = runTest {
        val engine = engine()
        engine.speak("one", 1f, 1f, listener("one"))
        engine.upcoming(coming("two", "three"), 1f)
        runCurrent()
        assertEquals(listOf("one", "two", "three"), made)
        assertEquals(listOf("one started"), events)
        playback.complete(Unit)
        runCurrent()
        engine.speak("two", 1f, 1f, listener("two"))
        runCurrent()
        assertEquals(listOf("one started", "one done", "two started", "two done"), events)
        assertEquals(3, made.size)
    }

    @Test
    fun skippingAwayDropsWhatIsNoLongerNeeded() = runTest {
        val engine = engine()
        engine.speak("one", 1f, 1f, listener("one"))
        engine.upcoming(coming("two", "three"), 1f)
        engine.stop()
        engine.speak("nine", 1f, 1f, listener("nine"))
        engine.upcoming(coming("ten"), 1f)
        runCurrent()
        assertEquals(listOf("nine", "ten"), made)
        assertEquals(listOf("nine started"), events)
    }

    @Test
    fun nothingIsReportedAfterStopAndTheVoiceIsUnloadedLater() = runTest {
        val engine = engine()
        engine.speak("one", 1f, 1f, listener("one"))
        runCurrent()
        engine.stop()
        playback.complete(Unit)
        advanceTimeBy(30_000)
        assertEquals(listOf("one started"), events)
        assertEquals(0, released)
        advanceTimeBy(31_000)
        assertEquals(1, released)
    }

    @Test
    fun aFailureIsReportedAndCanBeRetried() = runTest {
        val engine = engine()
        failure = UnsatisfiedLinkError("no library")
        engine.speak("one", 1f, 1f, listener("one"))
        runCurrent()
        assertEquals(listOf("one failed"), events)
        failure = null
        engine.speak("one", 1f, 1f, listener("one"))
        runCurrent()
        assertEquals("one started", events.last())
    }

    @Test
    fun listsVoicesOfTheLanguageWithTheRightAccentFirst() = runTest {
        val engine = engine()
        assertEquals(listOf("Spain Dora", "Spain Alex", "Spain Santa"), engine.voices(Locale.forLanguageTag("es"), false).map { it.name.substringBefore(" ·") })
        val british = engine.voices(Locale.UK, false)
        assertEquals(28, british.size)
        assertTrue(british.first().name.startsWith("United Kingdom Alice"))
        installed = emptyList()
        assertFalse(engine.setVoice(british.first().id))
    }

    @Test
    fun theCombinedEngineSpeaksWithTheEngineOfTheVoice() = runTest {
        val spoken = mutableListOf<String>()
        val system = object : TtsEngine {
            override fun prepare(onReady: (String?) -> Unit) = onReady("no engine")
            override fun voices(language: Locale?, allowOnline: Boolean) = listOf(VoiceInfo("own", "own", Locale.US, false))
            override fun setVoice(id: String) = id == "own"
            override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) { spoken += text }
            override fun stop() = Unit
        }
        val engine = CombinedTtsEngine(engine(), listOf(system))
        var error: String? = "not called"
        engine.prepare { error = it }
        assertEquals(null, error)
        assertEquals("own", engine.voices(Locale.US, false).last().id)
        assertTrue(engine.setVoice("own"))
        engine.speak("a", 1f, 1f, listener("a"))
        assertTrue(engine.setVoice(installed.first().id))
        engine.speak("b", 1f, 1f, listener("b"))
        runCurrent()
        assertEquals(listOf("a"), spoken)
        assertEquals(listOf("b"), made)
        installed = emptyList()
        engine.prepare { error = it }
        assertEquals("no engine", error)
    }

    @Test
    fun oneWorkingEngineIsEnoughAndTheFirstWithAVoiceSpeaksIt() = runTest {
        val neural = engine()
        installed = emptyList()
        val used = mutableListOf<String>()
        class Fake(val name: String, val error: String?, vararg val ids: String) : TtsEngine {
            var ready: ((String?) -> Unit)? = null
            override fun prepare(onReady: (String?) -> Unit) { ready = onReady }
            override fun voices(language: Locale?, allowOnline: Boolean) = ids.map { VoiceInfo(it, name, Locale.US, false) }
            override fun setVoice(id: String) = id in ids
            override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) { used += name }
            override fun stop() = Unit
        }
        val google = Fake("google", null, "a", "both")
        val phone = Fake("phone", "broken", "b", "both")
        val engine = CombinedTtsEngine(neural, listOf(google, phone))
        val answers = mutableListOf<String?>()
        engine.prepare { answers += it }
        phone.ready!!(phone.error)
        assertTrue("it waits for both", answers.isEmpty())
        google.ready!!(google.error)
        assertEquals(listOf<String?>(null), answers)
        assertEquals(listOf("a", "both", "b"), engine.voices(Locale.US, false).map { it.id })
        for (id in listOf("b", "both")) {
            assertTrue(engine.setVoice(id))
            engine.speak("x", 1f, 1f, listener("x"))
        }
        assertEquals(listOf("phone", "google"), used)
    }
}
