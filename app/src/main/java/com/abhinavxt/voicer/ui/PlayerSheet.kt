package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechState
import com.abhinavxt.voicer.tts.SpeechStatus
import kotlin.math.roundToInt

/** The player over the whole screen, for following along or for the dark: the text in large, and everything to move in it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(speech: SpeechState, player: SpeechPlayer, onVoice: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    var listing by remember { mutableStateOf(false) }
    val loading = speech.status == SpeechStatus.LOADING
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            Text(
                if (loading) "Getting the text…" else speech.title.ifBlank { "Reading aloud" },
                Modifier.fillMaxWidth().semantics { heading() }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                if (listing && !loading) Headings(speech, player) { listing = false }
                else if (!loading) Around(speech, player)
            }
            if (!loading) Place(speech, player)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                IconButton({ player.skipParagraph(-1) }, enabled = !loading) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous paragraph", Modifier.size(32.dp))
                }
                IconButton({ player.skip(-1) }, Modifier.size(56.dp), enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_previous), "Previous sentence", Modifier.size(32.dp))
                }
                PlayButton(speech, player, 80.dp)
                IconButton({ player.skip(1) }, Modifier.size(56.dp), enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_next), "Next sentence", Modifier.size(32.dp))
                }
                IconButton({ player.skipParagraph(1) }, enabled = !loading) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next paragraph", Modifier.size(32.dp))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                val speed = speech.speed
                AssistChip({ player.setSpeed(tenth(speed - 0.1f).coerceAtLeast(0.5f)) }, { Text("−") }, Modifier.semantics { contentDescription = "Slower" })
                AssistChip(onVoice, { Text(timesLabel(speed)) }, Modifier.semantics { contentDescription = "Voice and speed, ${timesLabel(speed)}" })
                AssistChip({ player.setSpeed(tenth(speed + 0.1f).coerceAtMost(3f)) }, { Text("+") }, Modifier.semantics { contentDescription = "Faster" })
                if (speech.hasHeadings) FilterChip(listing, { listing = !listing }, { Text("Headings") })
                AssistChip(onNext, { Text("Next page ›") }, Modifier.semantics { contentDescription = "Next page, or next in the queue" })
            }
            SleepTimer(speech, player)
        }
    }
}

/** The sentence being read, between the one before and the one after, which are read when tapped. */
@Composable
private fun Around(speech: SpeechState, player: SpeechPlayer) {
    val scroll = rememberScrollState()
    LaunchedEffect(speech.position) { scroll.scrollTo(0) }
    Column(Modifier.widthIn(max = 640.dp).verticalScroll(scroll), Arrangement.spacedBy(16.dp)) {
        for (at in speech.position - 1..speech.position + 1) {
            val text = remember(at, speech.title, speech.total) { player.sentence(at) } ?: continue
            val now = at == speech.position
            Text(
                text,
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall)
                    .clickable(!now, onClickLabel = "Read from here") { player.goTo(at) },
                color = if (now) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                // The one before only says where one is; the one being read must be seen.
                maxLines = if (now) Int.MAX_VALUE else if (at < speech.position) 1 else 3, overflow = TextOverflow.Ellipsis,
                style = if (now) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun Headings(speech: SpeechState, player: SpeechPlayer, onDone: () -> Unit) {
    val all = remember(speech.title, speech.total) { player.headings() }
    val now = all.indexOfLast { it.first <= speech.position }
    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState((now - 1).coerceAtLeast(0))) {
        itemsIndexed(all) { i, (at, text) ->
            Text(
                text,
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall)
                    .background(if (i == now) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .semantics { selected = i == now }
                    .clickable { player.goTo(at); onDone() }.padding(12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** The place in the whole text, to be dragged. */
@Composable
private fun Place(speech: SpeechState, player: SpeechPlayer) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val last = (speech.total - 1).coerceAtLeast(1)
    val at = dragged ?: speech.position.toFloat()
    val place = "${at.roundToInt() + 1} of ${speech.total}"
    Column {
        Slider(
            at.coerceIn(0f, last.toFloat()), { dragged = it },
            Modifier.semantics { contentDescription = "Place in the text"; stateDescription = place },
            valueRange = 0f..last.toFloat(),
            onValueChangeFinished = { dragged?.let { player.goTo(it.roundToInt().coerceIn(0, speech.total - 1)) }; dragged = null },
        )
        Row(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.bodySmall
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Text("Sentence $place", Modifier.weight(1f), color, style = style)
            Text(timeLeft(speech.secondsLeft), color = color, style = style)
        }
    }
}
