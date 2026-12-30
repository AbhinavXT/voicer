package com.abhinavxt.voicer.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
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
        LazyVerticalGrid(
            GridCells.Adaptive(minSize = 150.dp),
            Modifier.weight(1f, fill = false),
            // Among many tabs, it opens where the current one is, with those before it in sight.
            state = rememberLazyGridState((tabs.indexOf(current) - 2).coerceAtLeast(0)),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tabs, key = { it.id }) { tab ->
                TabCard(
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
private fun TabCard(
    tab: Tab,
    current: Boolean,
    beingRead: Boolean,
    onOpen: () -> Unit,
    onCloseTab: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .swipeAway(onCloseTab)
            .fillMaxWidth()
            .clip(shape)
            .background(if (current) colors.secondaryContainer else colors.surfaceContainerHigh)
            .border(2.dp, if (current) colors.primary else Color.Transparent, shape)
            .semantics { selected = current }
            .clickable(onClick = onOpen),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tab.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            IconButton(onClick = onCloseTab) {
                Icon(Icons.Default.Close, "Close ${tab.label}", Modifier.size(20.dp), colors.onSurfaceVariant)
            }
        }
        Box(
            Modifier
                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                .fillMaxWidth()
                .aspectRatio(1 / PageView.PICTURE_SHAPE)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(colors.surfaceContainerLowest),
        ) {
            Preview(tab)
            if (beingRead) Icon(
                painterResource(R.drawable.ic_headphones), "Being read",
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(Marker.Sentence).padding(6.dp),
                Marker.Ink,
            )
        }
        val host = hostOf(tab.url)
        if (host.isNotEmpty()) Text(
            host, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), maxLines = 1, overflow = TextOverflow.StartEllipsis,
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        )
    }
}

/** What the tab looked like when last seen, or the start of its text; for a page not yet seen, its site's letter. */
@Composable
private fun BoxScope.Preview(tab: Tab) {
    val colors = MaterialTheme.colorScheme
    val document = tab.document
    val picture = tab.preview
    when {
        document != null -> Text(
            document.blocks.take(6).joinToString("\n") { it.text.take(200) },
            // It is only there to be recognised, not to be read out.
            Modifier.fillMaxSize().padding(8.dp).clearAndSetSemantics {}, color = colors.onSurfaceVariant,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
        )
        picture != null -> Image(picture, null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop)
        else -> Text(
            hostOf(tab.url).firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "+",
            Modifier.align(Alignment.Center).clearAndSetSemantics {}, colors.onSurfaceVariant, style = MaterialTheme.typography.displaySmall,
        )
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
fun UndoBar(closed: Tab, onUndo: () -> Unit, modifier: Modifier = Modifier) =
    Notice("Closed ${closed.label}", "Undo", onUndo, modifier, lines = 1)

/** Something said at the edge of the page, with one answer to it. */
@Composable
fun Notice(text: String, answer: String, onAnswer: () -> Unit, modifier: Modifier = Modifier, lines: Int = 3) {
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
            text, Modifier.weight(1f).padding(vertical = 8.dp), maxLines = lines, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = colors.inverseOnSurface,
        )
        TextButton(onAnswer, colors = ButtonDefaults.textButtonColors(contentColor = colors.inversePrimary)) { Text(answer) }
    }
}
