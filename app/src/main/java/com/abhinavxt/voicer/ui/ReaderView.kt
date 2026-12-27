package com.abhinavxt.voicer.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.document.Mark
import com.abhinavxt.voicer.document.OpenDocument
import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.BlockKind
import com.abhinavxt.voicer.ui.theme.Marker

private const val SMALLEST = 0.8f
private const val LARGEST = 2.4f

/** A document's text and nothing else, in a size of the reader's choice. [onTap] tells which character was tapped. */
@Composable
fun ReaderView(document: OpenDocument, settings: BrowseSettings, onTap: (block: Int, offset: Int) -> Unit) {
    val list = rememberLazyListState(document.top)
    val mark = document.mark
    LaunchedEffect(document) { snapshotFlow { list.firstVisibleItemIndex }.collect { document.top = it } }
    LaunchedEffect(document, mark?.scroll) {
        val at = document.blocks.indexOfFirst { it.id == mark?.block }
        // Not from under a finger, and not while it can be seen in full.
        if (at < 0 || list.isScrollInProgress) return@LaunchedEffect
        val room = list.layoutInfo
        val shown = room.visibleItemsInfo.firstOrNull { it.index == at }
        val whole = shown != null && shown.offset >= 0 && shown.offset + shown.size <= room.viewportEndOffset
        // A paragraph longer than the screen is moved along by how much of it has been read.
        val length = document.blocks[at].text.length.coerceAtLeast(1)
        val into = if (shown == null) 0 else shown.size * mark!!.start / length
        val seen = shown != null && shown.offset + into in 0..(room.viewportEndOffset * 3 / 4)
        if (!whole && !seen) list.animateScrollToItem(at, (into - room.viewportEndOffset / 5).coerceAtLeast(-room.viewportEndOffset / 5))
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.fillMaxSize(), list,
                PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(document.blocks) { _, block ->
                    Paragraph(block, mark?.takeIf { it.block == block.id }, settings.textSize) { onTap(block.id, it) }
                }
            }
            Surface(
                Modifier.align(Alignment.BottomEnd).padding(12.dp), MaterialTheme.shapes.large,
                MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp,
            ) {
                Row {
                    TextButton(
                        { settings.textSize((settings.textSize - 0.2f).coerceAtLeast(SMALLEST)) },
                        Modifier.semantics { contentDescription = "Smaller text" }, settings.textSize > SMALLEST,
                    ) { Text("A", style = MaterialTheme.typography.bodyMedium) }
                    TextButton(
                        { settings.textSize((settings.textSize + 0.2f).coerceAtMost(LARGEST)) },
                        Modifier.semantics { contentDescription = "Larger text" }, settings.textSize < LARGEST,
                    ) { Text("A", style = MaterialTheme.typography.headlineSmall) }
                }
            }
        }
    }
}

@Composable
private fun Paragraph(block: Block, mark: Mark?, size: Float, onTap: (Int) -> Unit) {
    val style = if (block.heading) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val text = buildAnnotatedString {
        append(block.text)
        // The text may have changed since it was marked.
        if (mark != null && mark.end <= block.text.length) {
            addStyle(SpanStyle(Marker.Ink, background = Marker.Sentence), mark.start, mark.end)
            if (mark.wordEnd > mark.wordStart) {
                addStyle(SpanStyle(Marker.Ink, background = Marker.Word), mark.wordStart, mark.wordEnd)
            }
        }
    }
    Text(
        text,
        Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .padding(top = if (block.heading) 20.dp else 0.dp, bottom = 14.dp)
            .semantics { if (block.heading) heading() }
            .pointerInput(block) { detectTapGestures { at -> layout?.let { onTap(it.getOffsetForPosition(at)) } } },
        style = style.copy(
            fontSize = style.fontSize * size, lineHeight = style.fontSize * size * 1.55f,
            // Not the author's text, but what a picture shows.
            fontStyle = if (block.kind == BlockKind.IMAGE) FontStyle.Italic else style.fontStyle,
        ),
        onTextLayout = { layout = it },
    )
}
