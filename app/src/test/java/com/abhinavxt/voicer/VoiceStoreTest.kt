package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.NeuralCatalog
import com.abhinavxt.voicer.tts.NeuralModel
import com.abhinavxt.voicer.tts.VoiceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val amy = model("vits-piper-en_US-amy-medium")
    private val kokoro = model("kokoro-multi-lang-v1_0")
    private val folder by lazy { File(temporary.root, "voices") }

    private fun model(id: String) = NeuralCatalog.models.single { it.id == id }

    private fun archive(names: Collection<String>, root: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(bytes)).use { tar ->
            for (name in names) {
                tar.putArchiveEntry(TarArchiveEntry("$root/$name").apply { size = 3 })
                tar.write("abc".toByteArray())
                tar.closeArchiveEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun complete(model: NeuralModel) = archive(model.files + "espeak-ng-data/lang/en", model.id)

    private fun TestScope.store(answer: (NeuralModel) -> ByteArray = ::complete) =
        VoiceStore(folder, backgroundScope, StandardTestDispatcher(testScheduler)) { url ->
            answer(NeuralCatalog.models.single { it.url == url }).inputStream()
        }

    @Test
    fun voicesShareThePronunciationsAndOutliveARestart() = runTest {
        val store = store()
        store.download(amy)
        store.download(kokoro)
        runBackground()
        assertEquals(listOf(kokoro, amy), store.installed.value)
        assertTrue(store.downloads.value.isEmpty())
        assertEquals(setOf(amy.id, kokoro.id, "espeak-ng-data"), folder.list()!!.toSet())
        assertEquals(amy.files, store.folder(amy).list()!!.toSet())
        assertEquals(listOf(kokoro, amy), store().installed.value)

        store.remove(amy)
        runBackground()
        assertEquals(setOf(kokoro.id, "espeak-ng-data"), folder.list()!!.toSet())
        store.remove(kokoro)
        runBackground()
        assertTrue(folder.list()!!.isEmpty())
    }

    @Test
    fun aBrokenDownloadLeavesNothing() = runTest {
        for ((answer, message) in listOf<Pair<(NeuralModel) -> ByteArray, String>>(
            { m: NeuralModel -> complete(m).copyOf(60) } to "interrupted",
            { m: NeuralModel -> archive(listOf("tokens.txt"), m.id) } to "incomplete",
            { m: NeuralModel -> archive(listOf("../../outside"), m.id) } to "damaged",
            { _: NeuralModel -> throw UnknownHostException() } to "internet",
        )) {
            val store = store(answer)
            store.download(amy)
            runBackground()
            val shown = store.downloads.value.getValue(amy.id) as VoiceStore.Download.Failed
            assertTrue(shown.message, message in shown.message)
            assertTrue(store.installed.value.isEmpty())
            assertTrue(folder.list()!!.isEmpty())
            assertFalse(File(temporary.root, "outside").exists())
        }
    }

    @Test
    fun cancellingForgetsTheDownload() = runTest {
        val store = store()
        store.download(amy)
        store.cancel(amy)
        runBackground()
        assertTrue(store.downloads.value.isEmpty())
        assertTrue(store.installed.value.isEmpty())
    }

    @Test
    fun theCatalogIsConsistent() {
        assertEquals(66, NeuralCatalog.models.size)
        assertEquals(66, NeuralCatalog.models.distinctBy { it.id }.size)
        val voices = NeuralCatalog.models.flatMap { it.voices }
        assertEquals(voices.size, voices.distinctBy { it.id }.size)
        // 54 and 103 speakers, five of them Japanese.
        assertEquals(49, kokoro.voices.size)
        assertEquals(103, model("kokoro-multi-lang-v1_1").voices.size)
        assertEquals(53, kokoro.voices.single { it.label.startsWith("Santa · Spain") }.speaker)
        assertTrue(voices.none { it.locale.country.isEmpty() })
    }

    /** Background work is not waited for by advanceUntilIdle. */
    private fun TestScope.runBackground() = testScheduler.runCurrent()
}
