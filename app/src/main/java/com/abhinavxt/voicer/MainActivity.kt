package com.abhinavxt.voicer

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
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
import androidx.lifecycle.lifecycleScope
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.PageConnection
import com.abhinavxt.voicer.browser.Prompts
import com.abhinavxt.voicer.browser.SelectionMenu
import com.abhinavxt.voicer.browser.Uploads
import com.abhinavxt.voicer.ui.BrowserScreen
import com.abhinavxt.voicer.ui.LockScreen
import com.abhinavxt.voicer.ui.theme.VoicerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

        prompts = Prompts(this, ::pickFiles).also { it.hidden = lock.locked }
        app.browser.prompts = prompts
        val selection = SelectionMenu(this) { listen(PageConnection.From.SELECTION) }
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
                        app.browser, app.player, app.voices, app.words, app.saver, app.gestures, app.saved, selection, ::listen,
                        lock.enabled, ::toggleLock, app.backup,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.autoClear.onShown()
    }

    override fun onResume() {
        super.onResume()
        canAsk = lock.available
        lock.onShown(check::launch)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // After the app lock, whose check takes the focus away and gives it back.
        if (!hasFocus || lock.locked || !app.listenToCopied) return
        app.listenToCopied = false
        val text = copiedText(this, ::say) { Address.link(it) != null } ?: return
        askForNotifications()
        app.browser.listenTo(text)
    }

    override fun onStop() {
        lock.onHidden()
        prompts.hidden = lock.locked
        if (!isChangingConfigurations) app.autoClear.onHidden()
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

    private var onPicked: ((List<Uri>) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val answer = onPicked ?: return@registerForActivityResult
        onPicked = null
        val data = result.data?.takeIf { result.resultCode == RESULT_OK }
        val many = data?.clipData?.let { clip -> List(clip.itemCount) { clip.getItemAt(it).uri } }
        val picked = many ?: listOfNotNull(data?.data)
        if (picked.isEmpty()) return@registerForActivityResult answer(emptyList())
        lifecycleScope.launch {
            val copies = withContext(Dispatchers.IO) { picked.map { runCatching { Uploads.copy(this@MainActivity, it) } } }
            if (copies.any { it.isFailure }) say("A file could not be opened")
            answer(copies.mapNotNull { it.getOrNull() })
        }
    }

    private fun pickFiles(types: Array<String>, many: Boolean, answer: (List<Uri>) -> Unit) {
        // A page that asks again takes its first question back.
        onPicked?.invoke(emptyList())
        onPicked = answer
        val ask = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(types.singleOrNull() ?: "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many)
        if (types.size > 1) ask.putExtra(Intent.EXTRA_MIME_TYPES, types)
        runCatching { picker.launch(ask) }.onFailure {
            onPicked = null
            answer(emptyList())
        }
    }

    private fun say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    /** Only for the playback controls; reading works without it. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun listen(from: PageConnection.From) {
        askForNotifications()
        app.browser.listen(from)
    }

    override fun onDestroy() {
        app.browser.prompts = null
        // Closed for good, and nothing is being read: the private session is over.
        if (isFinishing && !app.player.state.value.active && app.saver.progress.value == null) app.browser.closeEverything()
        super.onDestroy()
    }
}
