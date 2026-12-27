package com.abhinavxt.voicer

import android.app.Application
import android.widget.Toast
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechService
import com.abhinavxt.voicer.tts.StoredVoiceSettings
import com.abhinavxt.voicer.tts.SystemTtsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Holds what must outlive the window: reading aloud, and the tabs. */
class VoicerApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Lazy: Gecko starts this class again in each of its page processes, which need none of it.
    val player by lazy {
        SpeechPlayer(
            SystemTtsEngine(this), StoredVoiceSettings(getSharedPreferences("voice", MODE_PRIVATE)), scope, ::say
        ).also { player ->
            scope.launch {
                player.state.map { it.active }.distinctUntilChanged().collect {
                    if (it) SpeechService.start(this@VoicerApp)
                }
            }
        }
    }
    val browser by lazy { Browser(this, player, ::say) }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
