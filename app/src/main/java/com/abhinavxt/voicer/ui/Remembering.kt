package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.Keep
import com.abhinavxt.voicer.browser.RememberedSite

/** The questions about remembered sites; each names what will happen. */
sealed interface Asking {
    /** [keeps] is null for a site that is not remembered yet. */
    data class Remember(val site: String, val keeps: Set<Keep>?) : Asking
    data class Forget(val site: String) : Asking
    data object ClearAll : Asking
}

@Composable
fun AskDialog(
    asking: Asking,
    onDismiss: () -> Unit,
    onRemember: (String, Set<Keep>) -> Unit,
    onForget: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val (title, text, yes) = when (asking) {
        is Asking.Remember -> return RememberDialog(asking, onDismiss, onRemember, onForget)
        is Asking.Forget -> Triple(
            "Forget ${asking.site}?",
            "The saved sign-in and pages are deleted. You stay signed in until you close Voicer.",
            "Forget",
        )
        Asking.ClearAll -> Triple(
            "Clear everything?",
            "This closes all tabs, and also forgets the sites you asked Voicer to remember and the words you taught it. You will have to sign in again.",
            "Clear everything",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, null) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    if (asking is Asking.Forget) onForget(asking.site) else onClearAll()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(yes) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RememberDialog(
    asking: Asking.Remember,
    onDismiss: () -> Unit,
    onRemember: (String, Set<Keep>) -> Unit,
    onForget: (String) -> Unit,
) {
    var keeps by remember(asking) { mutableStateOf(asking.keeps ?: Keep.entries.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, null) },
        title = { Text(if (asking.keeps == null) "Remember ${asking.site}?" else asking.site) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Kept on this phone after you close Voicer, encrypted:")
                for (part in Keep.entries) {
                    val (title, detail) = when (part) {
                        Keep.SIGN_IN -> "Sign-in" to "The site's cookies"
                        Keep.DATA -> "Site data" to "Progress and settings the site saves. A few sites keep the sign-in here"
                        Keep.PAGES -> "My pages" to "What you open there and how far you have read"
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .toggleable(part in keeps, role = Role.Checkbox) { keeps = if (it) keeps + part else keeps - part }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(part in keeps, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (Keep.SIGN_IN in keeps || Keep.DATA in keeps) {
                    Text(
                        "Anyone who can open Voicer on this phone may be signed in there too.",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton({ onDismiss(); onRemember(asking.site, keeps) }, enabled = keeps.isNotEmpty()) {
                Text(if (asking.keeps == null) "Remember" else "Save")
            }
        },
        dismissButton = {
            if (asking.keeps != null) {
                TextButton(
                    onClick = { onDismiss(); onForget(asking.site) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Forget site") }
            }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Remembered sites, each leading back to where its reader stopped. Only the menu leads here, so that nobody sees them
 * in passing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RememberedSheet(
    sites: List<RememberedSite>, onOpen: (String) -> Unit, onForget: (String) -> Unit, onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text("Remembered sites", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(
                    if (sites.isEmpty()) "There are none now."
                    else "What you chose to keep is there whenever you visit them. Tap one to go on where you stopped.",
                    Modifier.padding(top = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
            items(sites, key = { it.name }) { site ->
                val place = site.latest
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(colors.surfaceContainer)
                        .clickable { onOpen(place?.url ?: "https://${site.name}") }
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(MaterialTheme.shapes.extraSmall).background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            site.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            place?.title?.ifBlank { null } ?: site.name,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            site.name, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onForget(site.name) }) {
                        Icon(Icons.Default.Close, "Forget ${site.name}", Modifier.size(20.dp), colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
