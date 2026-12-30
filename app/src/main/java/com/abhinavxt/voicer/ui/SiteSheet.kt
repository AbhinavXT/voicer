package com.abhinavxt.voicer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What can be told of the site that is open, and done about it. */
@Composable
fun SiteSheet(
    host: String,
    /** Null while it is not known. */
    secure: Boolean?,
    /** How many requests of this page were stopped; null if that is not known. */
    stopped: Int?,
    /** Null if ads are not blocked anywhere. */
    adsAllowed: Boolean?,
    remembered: Boolean,
    onAllowAds: (Boolean) -> Unit,
    onRemember: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Sheet(host, "", onClose) {
        item {
            when (secure) {
                true -> Fact(Icons.Default.Lock, colors.primary, "The connection is secure", "Nobody on the way can read or change what is sent.")
                false -> Fact(
                    Icons.Default.Warning, colors.error, "The connection is not secure",
                    "Others on the network can read and change this page. Type nothing private here.",
                )
                null -> Fact(Icons.Default.Info, colors.onSurfaceVariant, "The page is still loading", "Whether the connection is secure is not known yet.")
            }
            val count = when (stopped) {
                null -> "Ads and trackers are not counted yet"
                0 -> "No ads or trackers stopped"
                1 -> "1 request to ads or trackers stopped"
                else -> "$stopped requests to ads and trackers stopped"
            }
            Fact(Icons.Default.Check, colors.primary, count, "On this page, since it was opened. Nobody is told.")
            if (adsAllowed != null) Toggle(
                "Allow ads on this site", "Until all tabs are closed. The page is loaded again", adsAllowed, onAllowAds,
            )
            TextButton({ onClose(); onRemember() }) { Text(if (remembered) "What is remembered here" else "Remember this site") }
            TextButton({ asking = true }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                Text("Delete this site's data")
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Delete what $host has stored?") },
        text = { Text("Its cookies and stored data go, and those of its other addresses. You are signed out there, in all tabs.") },
        confirmButton = { TextButton({ asking = false; onClose(); onClear() }) { Text("Delete") } },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Fact(icon: ImageVector, color: Color, title: String, detail: String) = Row(
    Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp),
) {
    Icon(icon, null, Modifier.size(24.dp), color)
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
