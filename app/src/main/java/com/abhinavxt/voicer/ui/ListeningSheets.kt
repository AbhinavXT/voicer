package com.abhinavxt.voicer.ui

import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.backup.Backup
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.ClearAfter
import com.abhinavxt.voicer.browser.Dns
import com.abhinavxt.voicer.browser.Queued
import com.abhinavxt.voicer.browser.SearchEngine
import com.abhinavxt.voicer.tts.ReadingOptions
import com.abhinavxt.voicer.tts.SkipBy
import com.abhinavxt.voicer.tts.VoiceSettings
import com.abhinavxt.voicer.tts.Word
import java.io.IOException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, detail: String, onClose: () -> Unit, content: LazyListScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (detail.isNotEmpty()) Text(
                    detail, Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }

/** What is to be read next, in order. */
@Composable
fun QueueSheet(
    queue: List<Queued>, onPlay: (Queued) -> Unit, onUp: (Queued) -> Unit, onRemove: (Queued) -> Unit, onClose: () -> Unit,
) = Sheet(
    "Listening queue",
    if (queue.isEmpty()) "Nothing is waiting. Add pages with “Listen later” in the menu, or by holding down a link."
    else "These are read one after another. The list is forgotten when you close Voicer.",
    onClose,
) {
    itemsIndexed(queue, key = { _, item -> item.id }) { i, item ->
        SheetRow(item.title, item.url?.let(::hostOf) ?: "File", { onPlay(item) }) {
            if (i > 0) IconButton({ onUp(item) }) { Icon(Icons.Default.KeyboardArrowUp, "Move ${item.title} up") }
            IconButton({ onRemove(item) }) { Icon(Icons.Default.Close, "Remove ${item.title}") }
        }
    }
}

/** Teaches the voices how to say names and abbreviations. */
@Composable
fun WordsSheet(words: List<Word>, onSet: (Word) -> Unit, onRemove: (Word) -> Unit, onClose: () -> Unit) {
    var written by remember { mutableStateOf("") }
    var said by remember { mutableStateOf("") }
    Sheet(
        "How words are said",
        "Spell a name the way it sounds, or leave the second field empty to skip the word. Kept on this phone, encrypted, until you clear everything.",
        onClose,
    ) {
        item {
            PrivateTyping {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val how = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false)
                    OutlinedTextField(written, { written = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Written") }, singleLine = true, keyboardOptions = how)
                    OutlinedTextField(said, { said = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Said") }, singleLine = true, keyboardOptions = how)
                    Button(
                        { onSet(Word(written.trim(), said.trim())); written = ""; said = "" },
                        enabled = written.any(Char::isLetterOrDigit),
                    ) { Text("Add") }
                }
            }
        }
        items(words.sortedBy { it.written.lowercase() }, key = { it.written }) { word ->
            SheetRow(word.written, word.said.ifEmpty { "Skipped" }, { written = word.written; said = word.said }) {
                IconButton({ onRemove(word) }) { Icon(Icons.Default.Close, "Remove ${word.written}") }
            }
        }
    }
}

@Composable
private fun SheetRow(title: String, detail: String, onClick: () -> Unit, buttons: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        buttons()
    }
}

@Composable
fun BrowsingSheet(settings: BrowseSettings, onBlockAds: (Boolean) -> Unit, onDns: () -> Unit, onClose: () -> Unit) {
    var own by remember { mutableStateOf(settings.ownSearch) }
    var ownDns by remember { mutableStateOf(settings.ownDns) }
    Sheet("Browsing", "", onClose) {
        item {
            Toggle(
                "Go on to the next page", "At the end, opens and reads the next page or chapter of the same site", settings.goOn,
                settings::goOn,
            )
            Toggle(
                "Block ads", "The list is part of the app, so nothing is sent anywhere to check it. Reload open pages after a change", settings.blockAds,
                onBlockAds,
            )
            Toggle("Hide the bars", "While a page is scrolled down. Scroll up a little to have them back", settings.hideBars, settings::hideBars)
            Toggle("Pull down to reload", "From the top of a page", settings.pullToReload, settings::pullToReload)
            Text(
                "Close all tabs when you are away", Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "Ends the private session with its cookies and sign-ins, once Voicer has been out of sight for this long. Not while " +
                    "it reads aloud. Remembered sites and taught words stay.",
                Modifier.padding(vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(ClearAfter.entries, key = { "clear ${it.name}" }) { time ->
            Choice(time.label, "", time == settings.clearAfter) { settings.clearAfter(time) }
        }
        item {
            Text(
                "Search with", Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(SearchEngine.entries) { engine ->
            Choice(engine.label, engine.detail, engine == settings.search) { settings.searchWith(engine) }
        }
        if (settings.search == SearchEngine.OWN) item {
            PrivateTyping {
                OutlinedTextField(
                    own, { own = it; settings.setOwn(it) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Address, with %s for the search") },
                    placeholder = { Text("https://example.org/search?q=%s") },
                    isError = own.isNotBlank() && !BrowseSettings.isSearchAddress(own),
                    supportingText = {
                        if (!BrowseSettings.isSearchAddress(own)) Text("Until this is a full address with %s, DuckDuckGo is used")
                    },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                )
            }
        }
        item {
            Text(
                "Look up sites with", Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "To open a site, its name is first sent to a DNS server. Apart from the phone's, these are asked over an " +
                    "encrypted connection, so your network cannot read along, but the server you choose can. If it cannot be " +
                    "reached, pages do not load. Downloads of voices still use the phone's.",
                Modifier.padding(vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(Dns.entries, key = { "dns ${it.name}" }) { server ->
            Choice(server.label, server.detail, server == settings.dns) { settings.askDns(server); onDns() }
        }
        if (settings.dns == Dns.OWN) item {
            PrivateTyping {
                OutlinedTextField(
                    ownDns, { ownDns = it; settings.askOwnDns(it); onDns() }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Address of the server") },
                    placeholder = { Text("https://dns.example.org/dns-query") },
                    isError = ownDns.isNotBlank() && !BrowseSettings.isDnsAddress(ownDns),
                    supportingText = {
                        if (!BrowseSettings.isDnsAddress(ownDns)) Text("Until this is a full https address, the phone's is used")
                    },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                )
            }
        }
    }
}

@Composable
private fun Choice(label: String, detail: String, chosen: Boolean, onPick: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .selectable(chosen, role = Role.RadioButton, onClick = onPick)
        .padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    RadioButton(chosen, onClick = null)
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What is passed over, and how far the buttons of headphones go. */
@Composable
fun ReadingSheet(settings: VoiceSettings, onChange: (ReadingOptions) -> Unit, onClose: () -> Unit) {
    var options by remember { mutableStateOf(settings.reading) }
    var skipBy by remember { mutableStateOf(settings.skipBy) }
    fun set(changed: ReadingOptions) {
        options = changed
        onChange(changed)
    }
    Sheet("What is read", "", onClose) {
        item {
            Toggle("Skip links", "Lines that are only links, and web addresses. Links within a sentence are read", options.skipLinks) {
                set(options.copy(skipLinks = it))
            }
            Toggle("Skip citation marks", "Such as [12] or [3–5]", options.skipCitations) { set(options.copy(skipCitations = it)) }
            Toggle("Skip code", "Blocks of program code", options.skipCode) { set(options.copy(skipCode = it)) }
            Toggle(
                "Describe pictures", "Reads the description a page gives of a picture, if any. On an open page, press Listen again",
                options.describeImages,
            ) { set(options.copy(describeImages = it)) }
            Toggle(
                "Name table columns", "“Price: 20” instead of “20”, in tables that have headings", options.nameColumns,
            ) { set(options.copy(nameColumns = it)) }
            Text(
                "Headphone and notification buttons skip", Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(SkipBy.entries) { by ->
            val detail = if (by == SkipBy.PAGE) "On to the next page or what is queued, back to the start of this one" else ""
            Choice(by.label, detail, by == skipBy) {
                skipBy = by
                settings.skipBy = by
            }
        }
    }
}

/** Fewer characters could be guessed by whoever gets hold of the file. */
private const val SHORTEST_PASSWORD = 10

/** Saves a backup, or reads one back. */
@Composable
fun BackupSheet(backup: Backup, onClose: () -> Unit) {
    val content = LocalContext.current.contentResolver
    var password by remember(backup.opened, backup.made) { mutableStateOf("") }
    var again by remember(backup.opened, backup.made) { mutableStateOf("") }
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
        if (to != null) backup.save(
            { content.openOutputStream(to) ?: throw IOException() }, { DocumentsContract.deleteDocument(content, to) },
        )
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from ->
        if (from != null) backup.open { content.openInputStream(from) ?: throw IOException() }
    }
    val restoring = backup.opened != null
    Sheet(
        if (restoring) "Restore a backup" else "Backup",
        when {
            backup.made != null -> "The backup is ready. Choose where to save it."
            restoring -> "This closes all tabs. The settings in the backup replace the ones here, and its remembered sites and words are added to yours."
            else -> "One encrypted file with your remembered sites, taught words, gestures, theme and settings. Whoever has the file and " +
                "its password may be signed in to those sites as you. Without the password nobody can open it, not even you."
        },
        { backup.forget(); onClose() },
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (backup.made != null) {
                    Button({ place.launch("Voicer.backup") }) { Text("Save the file") }
                    return@Column
                }
                val how = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password)
                PrivateTyping {
                    OutlinedTextField(
                        password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = how, enabled = !backup.busy,
                        isError = backup.problem != null,
                        supportingText = {
                            val hint = backup.problem ?: "At least $SHORTEST_PASSWORD characters".takeIf { !restoring }
                            if (hint != null) Text(hint)
                        },
                    )
                    if (!restoring) OutlinedTextField(
                        again, { again = it }, Modifier.fillMaxWidth(), label = { Text("Password again") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = how, enabled = !backup.busy,
                        isError = again.isNotEmpty() && !password.startsWith(again),
                    )
                }
                if (restoring) Button({ backup.restore(password) }, enabled = password.isNotEmpty() && !backup.busy) { Text("Restore") }
                else {
                    Button(
                        { backup.make(password) }, enabled = password.length >= SHORTEST_PASSWORD && password == again && !backup.busy,
                    ) { Text("Make a backup") }
                    TextButton({ pick.launch(arrayOf("*/*")) }, enabled = !backup.busy) { Text("Restore a backup") }
                }
                if (backup.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
