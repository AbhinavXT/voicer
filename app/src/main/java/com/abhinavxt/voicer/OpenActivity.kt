package com.abhinavxt.voicer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.Uploads

/**
 * Takes links, texts and files from other apps, hands them to the browser and is gone at once. Android writes down
 * what the apps in its recent list were opened with, so the main window must never be given any of it.
 */
class OpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as VoicerApp
        if (savedInstanceState == null) take(app, intent)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun take(app: VoicerApp, intent: Intent) {
        val file = if (intent.action == Intent.ACTION_SEND) sentFile(intent) else intent.data
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT) ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        when {
            file?.scheme == "http" || file?.scheme == "https" -> app.browser.newTab(file.toString())
            file?.scheme == "content" -> open(app, file)
            text == null -> refuse()
            // Browsers share a page as its address, often after its title. Anything longer is meant as a text.
            intent.action == Intent.ACTION_SEND && isLink(text.toString()) -> app.browser.newTab(Address.find(text.toString()))
            else -> app.browser.openText(text.toString())
        }
    }

    private fun isLink(text: String): Boolean {
        val link = Address.find(text) ?: return false
        return text.length - link.length < 200 && text.lines().count { it.isNotBlank() } <= 3
    }

    @Suppress("DEPRECATION")
    private fun sentFile(intent: Intent): Uri? = intent.getParcelableExtra(Intent.EXTRA_STREAM)

    private fun open(app: VoicerApp, file: Uri) {
        // Now, as the permission to open it ends with this activity. Reading it can wait.
        val content = runCatching { contentResolver.openInputStream(file) }.getOrNull() ?: return refuse()
        app.browser.openFile(Uploads.nameOf(this, file)) { content }
    }

    private fun refuse() = Toast.makeText(this, "Voicer cannot open this", Toast.LENGTH_LONG).show()
}
