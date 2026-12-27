package com.abhinavxt.voicer

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import com.abhinavxt.voicer.browser.PageConnection
import com.abhinavxt.voicer.browser.Prompts
import com.abhinavxt.voicer.browser.SelectionMenu
import com.abhinavxt.voicer.ui.BrowserScreen
import com.abhinavxt.voicer.ui.LockScreen
import com.abhinavxt.voicer.ui.theme.VoicerTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as VoicerApp
    private val lock get() = app.lock
    private val check = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        lock.onAnswer(it.resultCode == RESULT_OK)
        prompts.hidden = lock.locked
    }
    private lateinit var prompts: Prompts
    /** Looked up anew each time the app is shown: it can change in the phone's settings. */
    private var canAsk by mutableStateOf(true)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, and a blank card in the recent apps list.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()

        prompts = Prompts(this).also { it.hidden = lock.locked }
        app.browser.prompts = prompts
        val selection = SelectionMenu(this) { listen(PageConnection.From.SELECTION) }
        if (savedInstanceState == null) open(intent)
        setContent {
            val look = app.saved.look
            val dark = look.isDark(isSystemInDarkTheme())
            VoicerTheme(look) {
                val background = MaterialTheme.colorScheme.background.toArgb()
                LaunchedEffect(look.followsSystem, dark, background) { dress(look.followsSystem, dark, background) }
                // What the browser shows is not merely covered: while locked, it is not there.
                val kept = rememberSaveableStateHolder()
                if (lock.locked) {
                    LockScreen(canAsk, { lock.ask(check::launch) }, ::setScreenLock, ::erase)
                } else kept.SaveableStateProvider("browser") {
                    BrowserScreen(
                        app.browser, app.player, app.voices, app.gestures, app.saved, selection, ::listen,
                        lock.enabled, ::toggleLock,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        canAsk = lock.available
        lock.onShown(check::launch)
    }

    override fun onStop() {
        lock.onHidden()
        prompts.hidden = lock.locked
        super.onStop()
    }

    private fun toggleLock() {
        val on = !lock.enabled
        // Asked for turning it on too, so that nobody locks out the owner of the phone, or themselves.
        if (!lock.ask(check::launch) { lock.set(on) }) {
            Toast.makeText(this, "Set a screen lock in the phone's settings first", Toast.LENGTH_LONG).show()
        }
    }

    private fun setScreenLock() {
        runCatching { startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)) }
            .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun erase() {
        app.browser.clearEverything()
        lock.set(false)
        prompts.hidden = false
    }

    /** What is not drawn by Compose follows the theme too: the bars' icons, the window, pages and their dialogs. */
    private fun dress(followsSystem: Boolean, dark: Boolean, background: Int) {
        enableEdgeToEdge(
            SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            // Behind a phone's three buttons; Android draws its own behind gestures.
            SystemBarStyle.auto(0xE6FFFFFF.toInt(), 0x801B1B1B.toInt()) { dark },
        )
        window.setBackgroundDrawable(background.toDrawable())
        prompts.dark = dark
        app.browser.preferDark(dark.takeUnless { followsSystem })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        val url = intent.dataString?.takeIf { intent.action == Intent.ACTION_VIEW }
        if (url != null) app.browser.newTab(url)
    }

    private fun listen(from: PageConnection.From) {
        // Only for the playback controls; reading works without it.
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        app.browser.listen(from)
    }

    override fun onDestroy() {
        app.browser.prompts = null
        // Closed for good, and nothing is being read: the private session is over.
        if (isFinishing && !app.player.state.value.active) app.browser.closeEverything()
        super.onDestroy()
    }
}
