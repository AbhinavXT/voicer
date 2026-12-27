package com.abhinavxt.voicer.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.Queued
import com.abhinavxt.voicer.browser.SearchEngine
import com.abhinavxt.voicer.tts.Word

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
fun BrowsingSheet(settings: BrowseSettings, onBlockAds: (Boolean) -> Unit, onClose: () -> Unit) {
    var own by remember { mutableStateOf(settings.ownSearch) }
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
            Text(
                "Search with", Modifier.padding(top = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(SearchEngine.entries) { engine ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(engine == settings.search, role = Role.RadioButton) { settings.searchWith(engine) }
                    .padding(vertical = 8.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                RadioButton(engine == settings.search, onClick = null)
                Column {
                    Text(engine.label, style = MaterialTheme.typography.titleSmall)
                    Text(engine.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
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
    }
}
