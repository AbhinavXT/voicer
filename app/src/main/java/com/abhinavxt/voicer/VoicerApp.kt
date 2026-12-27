package com.abhinavxt.voicer

import android.app.Application
import android.widget.Toast
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.RememberedSites
import com.abhinavxt.voicer.browser.SealedFile
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.tts.AudioSaver
import com.abhinavxt.voicer.tts.CombinedTtsEngine
import com.abhinavxt.voicer.tts.NeuralTtsEngine
import com.abhinavxt.voicer.tts.SherpaSynthesizer
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechService
import com.abhinavxt.voicer.tts.StoredVoiceSettings
import com.abhinavxt.voicer.tts.SystemTtsEngine
import com.abhinavxt.voicer.tts.VoiceSource
import com.abhinavxt.voicer.tts.VoiceStore
import com.abhinavxt.voicer.tts.Words
import com.abhinavxt.voicer.ui.theme.SavedLook
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

/** Holds what must outlive the window: reading aloud, and the tabs. */
class VoicerApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Lazy: Gecko starts this class again in each of its page processes, which need none of it.
    val voices by lazy { VoiceStore(File(filesDir, "voices"), scope) }
    private val neural by lazy {
        NeuralTtsEngine({ voices.installed.value.flatMap { it.voices } }, SherpaSynthesizer(voices), scope)
    }
    val words by lazy {
        Words(
            SealedFile(File(noBackupFilesDir, "words")) { SealedFile.phoneKey(SealedFile.WORDS) }, scope,
            Dispatchers.IO.limitedParallelism(1), { SealedFile.destroyPhoneKey(SealedFile.WORDS) }, ::say,
        )
    }
    val saver by lazy {
        AudioSaver(scope, neural, ::say).also { saver ->
            scope.launch {
                saver.progress.map { it != null }.distinctUntilChanged().collect {
                    if (it) SpeechService.start(this@VoicerApp)
                }
            }
        }
    }
    val player by lazy {
        SpeechPlayer(
            CombinedTtsEngine(
                neural, listOf(SystemTtsEngine(this, VoiceSource.GOOGLE), SystemTtsEngine(this, VoiceSource.PHONE)),
            ),
            StoredVoiceSettings(getSharedPreferences("voice", MODE_PRIVATE)), scope, { words.all }, ::say,
        ).also { player ->
            scope.launch {
                player.state.map { it.active }.distinctUntilChanged().collect {
                    if (it) SpeechService.start(this@VoicerApp)
                }
            }
        }
    }
    val browser by lazy {
        // Finds its tables of letters in the app.
        PDFBoxResourceLoader.init(this)
        val kept = RememberedSites(
            SealedFile(File(noBackupFilesDir, "remembered")) { SealedFile.phoneKey(SealedFile.SITES) }, scope,
            Dispatchers.IO.limitedParallelism(1), { SealedFile.destroyPhoneKey(SealedFile.SITES) }, ::say,
        )
        Browser(this, player, kept, words, browsing, scope, ::say)
    }

    val browsing by lazy { BrowseSettings(getSharedPreferences("browsing", MODE_PRIVATE)) }
    val gestures by lazy { Gestures(getSharedPreferences("gestures", MODE_PRIVATE)) }
    val saved by lazy { SavedLook(getSharedPreferences("look", MODE_PRIVATE)) }
    val lock by lazy { AppLock(this) }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
