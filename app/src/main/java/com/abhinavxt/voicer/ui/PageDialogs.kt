package com.abhinavxt.voicer.ui

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.Download
import com.abhinavxt.voicer.browser.HeldLink
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.browser.Uploads
import com.abhinavxt.voicer.document.DocumentReader
import com.abhinavxt.voicer.tts.AudioSaver
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.VoiceSource
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.SessionFinder
import org.mozilla.geckoview.TranslationsController.Language
import java.io.IOException
import java.util.Locale

/** Saving is the one way for something to stay behind, so it is never done without asking. */
@Composable
fun DownloadDialog(download: Download, onSave: (Uri) -> Unit, onListen: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(download.type)) { to ->
        if (to != null) onSave(to)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(download.name, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            val size = download.size?.let { " (${Formatter.formatShortFileSize(context, it)})" }.orEmpty()
            Text(
                "Save this file$size? It stays on the phone after you close Voicer, and other apps may be able to see it." +
                    if (DocumentReader.canRead(download.name, download.type)) " Listening to it keeps nothing." else ""
            )
        },
        confirmButton = {
            if (DocumentReader.canRead(download.name, download.type)) TextButton(onListen) { Text("Open to listen") }
            TextButton({ save.launch(download.name) }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun LinkDialog(link: HeldLink, onOpen: () -> Unit, onBehind: () -> Unit, onQueue: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Column {
                if (link.title.isNotBlank()) {
                    Text(link.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    link.url, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column {
                for ((text, action) in listOf(
                    "Open in a new tab" to onOpen, "Open in the background" to onBehind, "Listen later" to onQueue,
                    "Copy link" to { copyLink(context, link.url) }, "Share link" to { shareLink(context, link.url) },
                )) {
                    Text(
                        text, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onClose(); action() }.padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
fun TranslateDialog(browser: Browser, tab: Tab, onClose: () -> Unit) {
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    var fromAll by remember { mutableStateOf(emptyList<Language>()) }
    var toAll by remember { mutableStateOf(emptyList<Language>()) }
    var from by remember { mutableStateOf<Language?>(null) }
    var to by remember { mutableStateOf<Language?>(null) }
    var size by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(tab) {
        val known = runCatching { browser.languages() }.getOrNull()
            ?: return@LaunchedEffect Unit.also { problem = "The list of languages is not available. You may be offline, or this phone cannot translate." }
        fromAll = known.fromLanguages.orEmpty().sorted()
        toAll = known.toLanguages.orEmpty().sorted()
        val mine = Locale.getDefault().language
        to = toAll.firstOrNull { it.code.substringBefore('-') == mine }
        tab.page?.language { page -> if (from == null) from = fromAll.firstOrNull { it.code.substringBefore('-') == page.substringBefore('-') } }
    }
    LaunchedEffect(from, to) {
        size = null
        val pair = (from ?: return@LaunchedEffect) to (to ?: return@LaunchedEffect)
        size = runCatching { browser.downloadSize(pair.first.code, pair.second.code) }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Translate this page") },
        text = {
            Column {
                Text(problem ?: "This is done on the phone: the page's text is sent to nobody.")
                if (problem == null) {
                    LanguagePicker("From", from, fromAll) { from = it }
                    LanguagePicker("To", to, toAll) { to = it }
                    size?.takeIf { it > 0 }?.let {
                        Text(
                            "It first gets ${Formatter.formatShortFileSize(context, it)} of language data from Mozilla, " +
                                "who can see which languages, but not the page. The data stays on the phone.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (problem == null) TextButton(
                { onClose(); browser.translate(tab, from!!.code, to!!.code) },
                enabled = from != null && to != null && from?.code != to?.code,
            ) { Text("Translate") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
private fun LanguagePicker(label: String, chosen: Language?, all: List<Language>, onPick: (Language) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun name(language: Language) = language.localizedDisplayName ?: Locale.forLanguageTag(language.code).displayName
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Box {
            TextButton({ open = true }, enabled = all.isNotEmpty()) { Text(chosen?.let(::name) ?: "Choose") }
            DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
                for (language in all) DropdownMenuItem({ Text(name(language)) }, { open = false; onPick(language) })
            }
        }
    }
}

@Composable
fun RecordDialog(page: PageText, player: SpeechPlayer, saver: AudioSaver, onClose: () -> Unit) {
    val context = LocalContext.current
    // Google's and the phone's own voices would leave files with the text's sound about while they work.
    val script = remember(page) { player.script(page) { it.source != VoiceSource.GOOGLE && it.source != VoiceSource.PHONE } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { to ->
        val content = context.contentResolver
        if (to != null && script != null) saver.save(
            script, page.voice?.speed ?: player.settings.speed,
            { content.openFileDescriptor(to, "rw") ?: throw IOException("it cannot be opened") },
            { DocumentsContract.deleteDocument(content, to) },
        )
        if (to != null) onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Save as audio") },
        text = {
            Text(
                when {
                    script == null -> "This works with a Kokoro, Kitten or Piper voice for this page's language. Get one under Settings, Voice."
                    script.isEmpty() -> "There is no text to read on this page."
                    else -> "The voice makes the file on this phone, which can take a while. It stays there after you close Voicer, " +
                        "and other apps may be able to play it."
                }
            )
        },
        confirmButton = {
            if (!script.isNullOrEmpty()) TextButton({ save.launch(Uploads.safe(page.title.take(80).ifBlank { "Page" }) + ".m4a") }) { Text("Save") }
        },
        dismissButton = { TextButton(onClose) { Text(if (script.isNullOrEmpty()) "Close" else "Cancel") } },
    )
}

@Composable
fun SavingBar(progress: Float, onStop: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(3.dp))
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Saving audio, ${(progress * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onStop) { Text("Stop") }
            }
        }
    }
}

/** Takes the place of the address while something is looked for in the page. */
@Composable
fun FindBar(finder: SessionFinder, modifier: Modifier, onClose: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var found by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }

    fun find(text: String?, flags: Int) {
        finder.find(text, flags).accept({
            found = if (it == null || typed.isEmpty()) "" else if (!it.found) "None" else "${it.current} of ${it.total}"
        }, {})
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    DisposableEffect(finder) {
        finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
        onDispose { finder.clear() }
    }
    Row(
        modifier.height(48.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrivateTyping {
            BasicTextField(
                typed,
                {
                    typed = it
                    if (it.isEmpty()) {
                        finder.clear()
                        found = ""
                    } else find(it, 0)
                },
                Modifier.weight(1f).padding(start = 18.dp).focusRequester(focus).semantics { contentDescription = "Find in page" },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { find(null, 0) }),
                decorationBox = { field ->
                    if (typed.isEmpty()) Text("Find in page", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    field()
                },
            )
        }
        Text(found, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        IconButton({ find(null, GeckoSession.FINDER_FIND_BACKWARDS) }, enabled = typed.isNotEmpty()) {
            Icon(Icons.Default.KeyboardArrowUp, "Previous match")
        }
        IconButton({ find(null, 0) }, enabled = typed.isNotEmpty()) { Icon(Icons.Default.KeyboardArrowDown, "Next match") }
        IconButton(onClose) { Icon(Icons.Default.Close, "Close search") }
    }
}
