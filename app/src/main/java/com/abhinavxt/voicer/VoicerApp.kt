package com.abhinavxt.voicer

import android.app.Application
import android.widget.Toast
import com.abhinavxt.voicer.backup.Backup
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
import com.abhinavxt.voicer.tts.SpeechStatus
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
import kotlinx.coroutines.flow.combine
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
            StoredVoiceSettings(prefs("voice")), scope, { words.all }, ::say,
        ).also { player ->
            scope.launch {
                player.state.map { it.active }.distinctUntilChanged().collect {
                    if (it) SpeechService.start(this@VoicerApp)
                }
            }
        }
    }
    private val remembered by lazy {
        RememberedSites(
            SealedFile(File(noBackupFilesDir, "remembered")) { SealedFile.phoneKey(SealedFile.SITES) }, scope,
            Dispatchers.IO.limitedParallelism(1), { SealedFile.destroyPhoneKey(SealedFile.SITES) }, ::say,
        )
    }
    val browser by lazy {
        // Finds its tables of letters in the app.
        PDFBoxResourceLoader.init(this)
        Browser(this, player, remembered, words, browsing, scope, ::say)
    }

    private fun prefs(name: String) = getSharedPreferences(name, MODE_PRIVATE)
    val browsing by lazy { BrowseSettings(prefs("browsing")) }
    val gestures by lazy { Gestures(prefs("gestures")) }
    val saved by lazy { SavedLook(prefs("look")) }
    val backup by lazy {
        Backup(
            remembered, words, listOf("browsing", "gestures", "look", "voice").associateWith(::prefs), scope,
            beforeRestoring = {
                saver.cancel()
                browser.closeEverything()
            },
            afterRestoring = {
                gestures.reload()
                saved.reload()
                browsing.reload()
                browser.blocker.set(browsing.blockAds)
                browser.applyDns()
            },
            say = ::say,
        )
    }
    val lock by lazy { AppLock(this) }
    private val clearing = lazy {
        fun busy() = player.state.value.status.let { it == SpeechStatus.PLAYING || it == SpeechStatus.LOADING } ||
            saver.progress.value != null || browser.saving.value > 0
        AutoClear(
            this, { browsing.clearAfter.minutes }, ::busy,
            clear = { browser.tabs.isNotEmpty().also { browser.closeEverything() } },
            tell = { say("Voicer closed its tabs while you were away") },
        ).also { clearing ->
            scope.launch {
                combine(player.state, saver.progress, browser.saving) { _, _, _ -> busy() }.distinctUntilChanged()
                    .collect { clearing.onBusyChanged() }
            }
        }
    }
    val autoClear by clearing

    /** If Android has ended the app since it was set, there is nothing left to clear. */
    fun onClearAlarm() {
        if (clearing.isInitialized()) autoClear.onAlarm()
    }

    /** What was copied is to be read aloud, as soon as the app is in front and may see it. */
    var listenToCopied = false

    /** "Clear everything" from outside the app. [then] is told whether the app has something to ask first. */
    fun clear(then: (Boolean) -> Unit = {}) {
        listenToCopied = false
        saver.cancel()
        browser.clearFromOutside(then)
    }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
