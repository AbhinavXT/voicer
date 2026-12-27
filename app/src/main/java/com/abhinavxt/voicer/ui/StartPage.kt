package com.abhinavxt.voicer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.RememberedSite
import com.abhinavxt.voicer.ui.theme.Marker

private val HEADLINE = "Any page on the web, read aloud.".split(" ")

/** [greeted] is true once the headline has been read out, so that it is not on every new tab. */
@Composable
fun StartPage(
    greeted: Boolean,
    onGreeted: () -> Unit,
    remembered: List<RememberedSite>,
    onOpen: (String) -> Unit,
    onForget: (String) -> Unit,
    onSearch: () -> Unit,
    onVoice: () -> Unit,
) {
    val word = remember { Animatable(if (greeted) HEADLINE.lastIndex.toFloat() else 0f) }
    LaunchedEffect(Unit) {
        // An animation rather than a timer: it obeys the phone's "remove animations" setting.
        word.animateTo(HEADLINE.lastIndex.toFloat(), tween(1600, delayMillis = 400, easing = LinearEasing))
        onGreeted()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).widthIn(max = 480.dp).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            MarkedHeadline(word.value.toInt())
            Text(
                "Open a page and tap Listen. To start somewhere else, select text there and choose “Listen from here”.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onSearch, Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Search, null, Modifier.padding(end = 8.dp).size(20.dp))
                    Text("Find a page")
                }
                TextButton(onVoice, Modifier.heightIn(min = 48.dp)) { Text("Choose a voice") }
            }
            if (remembered.isNotEmpty()) ContinueList(remembered, onOpen, onForget)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    Icons.Default.Lock, null, Modifier.padding(top = 2.dp).size(16.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (remembered.isEmpty()) "Always private. No history, cookies or cache are kept once you close Voicer."
                    else "Only the sites above are remembered, encrypted on this phone. Nothing else is kept once you close Voicer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Marked as the reader marks a page: the sentence, and within it the word being said. */
@Composable
private fun MarkedHeadline(at: Int) {
    val sentence = SpanStyle(color = Marker.Ink, background = Marker.Sentence)
    Text(
        buildAnnotatedString {
            withStyle(sentence) {
                HEADLINE.forEachIndexed { i, word ->
                    if (i > 0) append(" ")
                    if (i == at) withStyle(SpanStyle(background = Marker.Word)) { append(word) } else append(word)
                }
            }
        },
        style = MaterialTheme.typography.displaySmall,
    )
}
