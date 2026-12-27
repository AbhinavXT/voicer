package com.abhinavxt.voicer

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.abhinavxt.voicer.browser.PageConnection
import com.abhinavxt.voicer.browser.Prompts
import com.abhinavxt.voicer.browser.SelectionMenu
import com.abhinavxt.voicer.ui.BrowserScreen
import com.abhinavxt.voicer.ui.VoicerTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as VoicerApp
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, and a blank card in the recent apps list.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()

        app.browser.prompts = Prompts(this)
        val selection = SelectionMenu(this) { listen(PageConnection.From.SELECTION) }
        if (savedInstanceState == null) open(intent)
        setContent {
            VoicerTheme {
                BrowserScreen(app.browser, app.player, app.voices, selection, ::listen)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The window outlives a change between light and dark; the status bar's icons have to follow it.
        enableEdgeToEdge()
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
