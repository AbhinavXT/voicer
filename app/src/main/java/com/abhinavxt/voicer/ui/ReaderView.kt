package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.LineSpacing
import com.abhinavxt.voicer.browser.Margins
import com.abhinavxt.voicer.browser.ReaderFont
import com.abhinavxt.voicer.document.Mark
import com.abhinavxt.voicer.document.OpenDocument
import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.BlockKind
import com.abhinavxt.voicer.ui.theme.Marker
import kotlin.math.roundToInt

private const val SMALLEST = 0.8f
private const val LARGEST = 2.4f

/**
 * A document's text and nothing else, looking as the reader wants it. [bars] are the heights of what lies on it, if anything
 * does, and [gone] how far that is out of the way. [onScroll] is told how far down it was moved by hand, 0 being the
 * top, and [onTap] which character was tapped.
 */
@Composable
fun ReaderView(
    document: OpenDocument,
    settings: BrowseSettings,
    bars: IntSize = IntSize.Zero,
    gone: () -> Float = { 0f },
    onScroll: (Int) -> Unit = {},
    onTap: (block: Int, offset: Int) -> Unit,
) {
    val list = rememberLazyListState(document.top)
    val mark = document.mark
    val density = LocalDensity.current
    val scrolled by rememberUpdatedState(onScroll)
    val byHand = remember(document) {
        object : NestedScrollConnection {
            var far = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                far = if (list.canScrollBackward) (far - consumed.y / density.density).coerceAtLeast(1f) else 0f
                scrolled(far.roundToInt())
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(document) { snapshotFlow { list.firstVisibleItemIndex }.collect { document.top = it } }
    LaunchedEffect(document, mark?.scroll) {
        val at = document.blocks.indexOfFirst { it.id == mark?.block }
        // Not from under a finger, and not while it can be seen in full.
        if (at < 0 || list.isScrollInProgress) return@LaunchedEffect
        val room = list.layoutInfo
        val end = room.viewportEndOffset - bars.height
        val shown = room.visibleItemsInfo.firstOrNull { it.index == at }
        val whole = shown != null && shown.offset >= 0 && shown.offset + shown.size <= end
        // A paragraph longer than the screen is moved along by how much of it has been read.
        val length = document.blocks[at].text.length.coerceAtLeast(1)
        val into = if (shown == null) 0 else shown.size * mark!!.start / length
        val seen = shown != null && shown.offset + into in 0..(end * 3 / 4)
        if (!whole && !seen) list.animateScrollToItem(at, (into - end / 5).coerceAtLeast(-end / 5))
    }
    Surface(Modifier.fillMaxSize().nestedScroll(byHand), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.TopCenter) {
            val (above, below) = with(density) { bars.width.toDp() to bars.height.toDp() }
            LazyColumn(
                Modifier.fillMaxSize(), list,
                PaddingValues(start = settings.margins.dp.dp, end = settings.margins.dp.dp, top = 24.dp + above, bottom = 96.dp + below),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(document.blocks) { _, block ->
                    Paragraph(block, mark?.takeIf { it.block == block.id }, settings) { onTap(block.id, it) }
                }
            }
            var choosing by remember { mutableStateOf(false) }
            val away by remember { derivedStateOf { gone() >= 1f } }
            if (!away) Surface(
                Modifier.align(Alignment.BottomEnd)
                    .offset { IntOffset(0, -(bars.height * (1 - gone())).roundToInt()) }
                    .graphicsLayer { alpha = 1 - gone() }
                    .padding(12.dp),
                MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp,
            ) {
                if (choosing) Comfort(settings) { choosing = false }
                else TextButton({ choosing = true }, Modifier.semantics { contentDescription = "How the text looks" }) {
                    Text("Aa", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** Not in a sheet of its own, so that the text shows at once what a choice does. */
@Composable
private fun Comfort(settings: BrowseSettings, onClose: () -> Unit) = Column(Modifier.widthIn(max = 400.dp).padding(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Size", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        TextButton(
            { settings.textSize((settings.textSize - 0.2f).coerceAtLeast(SMALLEST)) },
            Modifier.semantics { contentDescription = "Smaller text" }, settings.textSize > SMALLEST,
        ) { Text("A", style = MaterialTheme.typography.bodyMedium) }
        Text("${(settings.textSize * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
        TextButton(
            { settings.textSize((settings.textSize + 0.2f).coerceAtMost(LARGEST)) },
            Modifier.semantics { contentDescription = "Larger text" }, settings.textSize < LARGEST,
        ) { Text("A", style = MaterialTheme.typography.headlineSmall) }
        IconButton(onClose) { Icon(Icons.Default.Close, "Done") }
    }
    Chips("Font", ReaderFont.entries, settings.readerFont, { it.label }, settings::readerFont)
    Chips("Lines", LineSpacing.entries, settings.lineSpacing, { it.label }, settings::lineSpacing)
    Chips("Margins", Margins.entries, settings.margins, { it.label }, settings::margins)
}

@Composable
private fun <T> Chips(title: String, all: List<T>, chosen: T, label: (T) -> String, onPick: (T) -> Unit) {
    Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        // "Normal" alone would not tell of what.
        for (one in all) FilterChip(one == chosen, { onPick(one) }, { Text(label(one)) }, Modifier.semantics { contentDescription = "$title: ${label(one)}" })
    }
}

@Composable
private fun Paragraph(block: Block, mark: Mark?, settings: BrowseSettings, onTap: (Int) -> Unit) {
    val style = if (block.heading) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    val size = settings.textSize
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
            fontSize = style.fontSize * size, lineHeight = style.fontSize * size * settings.lineSpacing.times,
            fontFamily = when (settings.readerFont) {
                ReaderFont.CLEAR -> style.fontFamily
                ReaderFont.SERIF -> FontFamily.Serif
                ReaderFont.PHONE -> FontFamily.Default
            },
            // Not the author's text, but what a picture shows.
            fontStyle = if (block.kind == BlockKind.IMAGE) FontStyle.Italic else style.fontStyle,
        ),
        onTextLayout = { layout = it },
    )
}
