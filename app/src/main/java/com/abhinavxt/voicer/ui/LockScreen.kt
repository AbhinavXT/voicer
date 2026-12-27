package com.abhinavxt.voicer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * All that shows of the app while it is locked. [canAsk] is false once the phone's own screen lock has been removed:
 * whoever holds the phone cannot be checked then, and gets in only by setting one, or by erasing everything.
 */
@Composable
fun LockScreen(canAsk: Boolean, onUnlock: () -> Unit, onSetScreenLock: () -> Unit, onErase: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Lock, null, Modifier.size(40.dp), MaterialTheme.colorScheme.primary)
            Text(
                "Voicer is locked", Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
            )
            if (canAsk) {
                Button(onUnlock, Modifier.heightIn(min = 48.dp).widthIn(min = 160.dp)) { Text("Unlock") }
            } else {
                Text(
                    "This phone no longer has a screen lock, so Voicer cannot check that it is you. Set one to open " +
                        "Voicer, or clear all tabs and remembered sites.",
                    Modifier.widthIn(max = 420.dp),
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onSetScreenLock, Modifier.heightIn(min = 48.dp)) { Text("Set a screen lock") }
                TextButton(
                    onErase, Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Clear everything and open") }
            }
        }
    }
}
