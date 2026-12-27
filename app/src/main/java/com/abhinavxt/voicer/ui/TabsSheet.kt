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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.ui.theme.Marker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsSheet(browser: Browser, beingRead: Tab?, onClear: () -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (val count = browser.tabs.size) {
                    0 -> "No open tabs"
                    1 -> "1 tab"
                    else -> "$count tabs"
                },
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            )
            FilledTonalButton(onClick = { browser.newTab(); onClose() }) {
                Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
                Text("New tab")
            }
        }
        LazyColumn(
            Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(browser.tabs, key = { it.id }) { tab ->
                TabRow(
                    tab, current = tab === browser.current, beingRead = tab === beingRead,
                    onOpen = { browser.select(tab); onClose() },
                    onCloseTab = { browser.close(tab) },
                    Modifier.animateItem(),
                )
            }
        }
        TextButton(
            onClick = { onClose(); onClear() },
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Default.Delete, null, Modifier.padding(end = 8.dp).size(18.dp))
            Text("Clear everything")
        }
    }
}

@Composable
private fun TabRow(
    tab: Tab,
    current: Boolean,
    beingRead: Boolean,
    onOpen: () -> Unit,
    onCloseTab: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val host = hostOf(tab.url)
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (current) colors.secondaryContainer else colors.surfaceContainerLow)
            .semantics { selected = current }
            .clickable(onClick = onOpen)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(if (beingRead) Marker.Sentence else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (beingRead) {
                Icon(painterResource(R.drawable.ic_headphones), "Being read", Modifier.size(20.dp), Marker.Ink)
            } else {
                Text(
                    host.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "+",
                    style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            if (host.isNotEmpty()) {
                Text(
                    host, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onCloseTab) {
            Icon(Icons.Default.Close, "Close ${tab.label}", Modifier.size(20.dp), colors.onSurfaceVariant)
        }
    }
}
