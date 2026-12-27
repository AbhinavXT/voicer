package com.abhinavxt.voicer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.SENSITIVE
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.PageConnection.From
import com.abhinavxt.voicer.browser.Tab

private enum class Part { MAIN, PAGE, SETTINGS }

/** Everything that has no button of its own. What concerns the page, and the settings, each open in its place. */
@Composable
fun Menu(
    browser: Browser,
    tab: Tab?,
    canListen: Boolean,
    saving: Boolean,
    appLock: Boolean,
    onListen: (From) -> Unit,
    onOpenFile: () -> Unit,
    onQueue: () -> Unit,
    onRecord: () -> Unit,
    onFind: () -> Unit,
    onTranslate: () -> Unit,
    onRemember: () -> Unit,
    onVoice: () -> Unit,
    onReading: () -> Unit,
    onWords: () -> Unit,
    onBrowsing: () -> Unit,
    onRemembered: () -> Unit,
    onTheme: () -> Unit,
    onGestures: () -> Unit,
    onAppLock: () -> Unit,
    onBackup: () -> Unit,
    onClear: () -> Unit,
) {
    var open by remember { mutableStateOf<Part?>(null) }
    val context = LocalContext.current
    val onWeb = tab?.url.orEmpty().startsWith("http")
    val readable = tab?.page != null || tab?.document != null || tab?.pdf == true
    Box {
        IconButton(onClick = { open = Part.MAIN }) { Icon(Icons.Default.MoreVert, "Menu") }
        DropdownMenu(open != null, onDismissRequest = { open = null }) {
            @Composable
            fun item(
                text: String, enabled: Boolean = true, danger: Boolean = false, checked: Boolean = false, action: () -> Unit,
            ) = DropdownMenuItem(
                { Text(text, style = MaterialTheme.typography.bodyLarge) },
                { open = null; action() },
                enabled = enabled,
                trailingIcon = if (checked) ({ Icon(Icons.Default.Check, "On") }) else null,
                colors = if (danger) MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error)
                else MenuDefaults.itemColors(),
            )

            @Composable
            fun more(text: String, part: Part, enabled: Boolean = true) = DropdownMenuItem(
                { Text(text, style = MaterialTheme.typography.bodyLarge) }, { open = part }, enabled = enabled,
                trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )

            @Composable
            fun back(text: String) {
                DropdownMenuItem(
                    { Text(text, style = MaterialTheme.typography.titleMedium) }, { open = Part.MAIN },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the menu") },
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }

            when (open) {
                Part.MAIN, null -> {
                    item("New tab") { browser.newTab() }
                    item("Open a file", action = onOpenFile)
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    item("Listen from the top", canListen) { onListen(From.TOP) }
                    item("Listen later", tab != null && (onWeb || tab.document != null)) { tab?.let(browser::queueUp) }
                    val waiting = browser.queue.all.size
                    item(if (waiting == 0) "Listening queue" else "Listening queue ($waiting)", action = onQueue)
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    more("This page", Part.PAGE, tab != null && (onWeb || tab.document != null))
                    more("Settings", Part.SETTINGS)
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    item("Clear everything", danger = true) { onClear() }
                }
                Part.PAGE -> if (tab != null) {
                    val page = onWeb && tab.document == null
                    back("This page")
                    if (tab.document == null) item("Text only", readable) { browser.showReader(tab) }
                    else if (onWeb) item("Text only", checked = true) { browser.back() }
                    item(if (saving) "Stop saving audio" else "Save as audio", saving || readable, action = onRecord)
                    item("Find in page", page, action = onFind)
                    if (tab.translated) item("Show the original", page) { browser.showOriginal(tab) }
                    else item("Translate", page && tab.page != null, action = onTranslate)
                    item("Desktop site", page, checked = tab.desktop) { browser.setDesktop(tab, !tab.desktop) }
                    if (browser.settings.blockAds) {
                        val allowed = browser.adsAllowed(tab)
                        item("Allow ads on this site", page, checked = allowed) { browser.allowAds(tab, !allowed) }
                    }
                    item("Share link", onWeb) { shareLink(context, tab.url) }
                    item("Copy link", onWeb) { copyLink(context, tab.url) }
                    val known = browser.rememberedSite(tab) != null
                    item(
                        if (known) "What is remembered here" else "Remember this site",
                        enabled = known || onWeb, action = onRemember,
                    )
                }
                Part.SETTINGS -> {
                    back("Settings")
                    item("Voice", action = onVoice)
                    item("What is read", action = onReading)
                    item("How words are said", action = onWords)
                    item("Browsing", action = onBrowsing)
                    item("Theme", action = onTheme)
                    item("Gestures", action = onGestures)
                    if (browser.remembered.all.isNotEmpty()) item("Remembered sites", action = onRemembered)
                    item("App lock", checked = appLock, action = onAppLock)
                    item("Backup", action = onBackup)
                }
            }
        }
    }
}

internal fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Address.clean(url))
    context.startActivity(Intent.createChooser(send, null))
}

internal fun copyLink(context: Context, url: String) {
    val clip = ClipData.newPlainText("Link", Address.clean(url))
    // Keeps it out of the preview that Android shows of what was copied.
    clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
