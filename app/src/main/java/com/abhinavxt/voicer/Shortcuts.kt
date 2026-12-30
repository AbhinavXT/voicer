package com.abhinavxt.voicer

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** What the app's icon offers when it is held down. The names stand in xml/shortcuts.xml too. */
enum class Shortcut {
    NEW_TAB, LISTEN, CLEAR;

    val action get() = "com.abhinavxt.voicer.$name"
}

/** Does what a shortcut or a tile stands for, and is gone at once. Not open to other apps, which could clear everything. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as VoicerApp
        // What is due to be closed must not take what is opened now with it.
        app.autoClear.onShown()
        if (savedInstanceState == null) when (Shortcut.entries.find { it.action == intent.action }) {
            Shortcut.NEW_TAB -> app.browser.newTab()
            Shortcut.LISTEN -> app.listenToCopied = true
            Shortcut.CLEAR -> app.clear()
            null -> Unit
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        fun intent(context: Context, shortcut: Shortcut): Intent =
            Intent(context, ShortcutActivity::class.java).setAction(shortcut.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

abstract class ShortcutTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE }?.updateTile()
    }

    protected fun open(intent: Intent) {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else @SuppressLint("StartActivityAndCollapseDeprecated") @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
}

/** Reads aloud what was copied last. */
class ListenTile : ShortcutTile() {
    override fun onClick() = unlockAndRun { open(ShortcutActivity.intent(this, Shortcut.LISTEN)) }
}

/** Ends the private session at once, even while the phone is locked. The app opens only if it has something to ask. */
class ClearTile : ShortcutTile() {
    override fun onClick() = (application as VoicerApp).clear { asks ->
        if (asks && !isLocked) open(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** What was copied last, or null with the reason said by [say]. Android gives it only to the app in front. */
internal fun copiedText(context: Context, say: (String) -> Unit, isLink: (String) -> Boolean): String? {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    if (text.isNullOrBlank()) {
        say("Nothing is copied")
        return null
    }
    // A password, most likely. Voicer marks links it copies in the same way.
    if (clip.description.extras?.getBoolean(SENSITIVE) == true && !isLink(text)) {
        say("What is copied is marked as secret, so Voicer leaves it alone")
        return null
    }
    return text
}

/** `ClipDescription.EXTRA_IS_SENSITIVE`, which older versions of Android lack but may heed. */
internal const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
