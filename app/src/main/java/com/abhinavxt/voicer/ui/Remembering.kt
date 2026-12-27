package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.RememberedSite

/** The three questions about remembered sites; each names what will happen. */
sealed interface Asking {
    data class Remember(val site: String) : Asking
    data class Forget(val site: String) : Asking
    data object ClearAll : Asking
}

@Composable
fun AskDialog(asking: Asking, onDismiss: () -> Unit, onYes: () -> Unit) {
    val (title, text, yes) = when (asking) {
        is Asking.Remember -> Triple(
            "Remember ${asking.site}?",
            "Your sign-in, what the site stores, the pages you open there and how far you have read are kept on this " +
                "phone after you close Voicer. They are encrypted. Other sites stay private as before.\n\n" +
                "Anyone who can open Voicer on this phone will be signed in there too.",
            "Remember",
        )
        is Asking.Forget -> Triple(
            "Forget ${asking.site}?",
            "The saved sign-in and pages are deleted. You stay signed in until you close Voicer.",
            "Forget",
        )
        Asking.ClearAll -> Triple(
            "Clear everything?",
            "This closes all tabs, and also forgets the sites you asked Voicer to remember. You will have to sign in again.",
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
                onClick = { onDismiss(); onYes() },
                colors = if (asking is Asking.Remember) ButtonDefaults.textButtonColors()
                else ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(yes) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Remembered sites, each leading back to where its reader stopped. */
@Composable
fun ContinueList(sites: List<RememberedSite>, onOpen: (String) -> Unit, onForget: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Continue", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        for (site in sites) {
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
