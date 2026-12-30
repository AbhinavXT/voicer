package com.abhinavxt.voicer.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.ui.theme.Marker
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsSheet(
    tabs: List<Tab>,
    current: Tab?,
    beingRead: Tab?,
    /** Closed a moment ago, so that it can still be had back. */
    closed: Tab?,
    onOpen: (Tab) -> Unit,
    onCloseTab: (Tab) -> Unit,
    onUndo: () -> Unit,
    onNew: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    // Opened halfway, it would hide the end of a long list, with the current tab perhaps.
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (val count = tabs.size) {
                    0 -> "No open tabs"
                    1 -> "1 tab"
                    else -> "$count tabs"
                },
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            )
            // Up here it moves no row away from under the finger, and is in sight however long the list is.
            if (closed != null) {
                TextButton(onUndo, Modifier.semantics { contentDescription = "Undo closing ${closed.label}" }) { Text("Undo") }
            }
            FilledTonalButton(onClick = { onNew(); onClose() }) {
                Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
                Text("New tab")
            }
        }
        LazyColumn(
            Modifier.weight(1f, fill = false),
            // Among many tabs, it opens where the current one is, with the one before it in sight.
            state = rememberLazyListState((tabs.indexOf(current) - 1).coerceAtLeast(0)),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(tabs, key = { it.id }) { tab ->
                TabRow(
                    tab, current = tab === current, beingRead = tab === beingRead,
                    onOpen = { onOpen(tab); onClose() },
                    onCloseTab = { onCloseTab(tab) },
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
            .swipeAway(onCloseTab)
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

/** Swiped far enough to either side, or thrown there, a row is gone; otherwise it goes back to its place. */
@Composable
private fun Modifier.swipeAway(onGone: () -> Unit): Modifier {
    var width by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    val thrownFrom = with(LocalDensity.current) { 500.dp.toPx() }
    return onSizeChanged { width = it.width }
        .graphicsLayer {
            translationX = offset
            alpha = if (width == 0) 1f else 1f - (abs(offset) / width).coerceAtMost(1f)
        }
        .draggable(
            rememberDraggableState { offset += it },
            Orientation.Horizontal,
            onDragStopped = { velocity ->
                val thrown = abs(velocity) > thrownFrom && velocity * offset > 0
                if (abs(offset) > width * 0.4f || thrown) onGone()
                else animate(offset, 0f, velocity) { value, _ -> offset = value }
            },
        )
}

/** For a few seconds after a tab was closed. */
@Composable
fun UndoBar(closed: Tab, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.inverseSurface)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Closed ${closed.label}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = colors.inverseOnSurface,
        )
        TextButton(onUndo, colors = ButtonDefaults.textButtonColors(contentColor = colors.inversePrimary)) { Text("Undo") }
    }
}
