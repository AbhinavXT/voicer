package com.abhinavxt.voicer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechState
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.VoiceInfo
import com.abhinavxt.voicer.tts.VoiceStore
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlayerBar(speech: SpeechState, player: SpeechPlayer, onOpenPage: (() -> Unit)?, onVoice: () -> Unit) {
    val loading = speech.status == SpeechStatus.LOADING
    Surface(tonalElevation = 4.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            // Tapping the title goes back to the page being read, if a tab still shows it.
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = onOpenPage != null, onClickLabel = "Go to this page") { onOpenPage?.invoke() }
                    .padding(horizontal = 8.dp)
            ) {
                Text(
                    if (loading) "Getting the text…" else speech.title.ifBlank { "Reading aloud" },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                )
                if (!loading) {
                    val timer = if (speech.sleepMinutes > 0) "  •  ${speech.sleepMinutes} min timer" else ""
                    Text(
                        "Sentence ${speech.position + 1} of ${speech.total}$timer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = player::stop) { Icon(painterResource(R.drawable.ic_close), "Stop reading") }
                IconButton(onClick = { player.skip(-1) }, enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_previous), "Previous sentence")
                }
                if (loading) CircularProgressIndicator(Modifier.size(40.dp))
                else FilledIconButton(onClick = player::toggle) {
                    val playing = speech.status == SpeechStatus.PLAYING
                    Icon(
                        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                        if (playing) "Pause" else "Play",
                    )
                }
                IconButton(onClick = { player.skip(1) }, enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_next), "Next sentence")
                }
                IconButton(onClick = onVoice) { Icon(Icons.Default.Settings, "Voice settings") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(player: SpeechPlayer, store: VoiceStore, onClose: () -> Unit) {
    val speech by player.state.collectAsState()
    val settings = player.settings
    var speed by remember { mutableFloatStateOf(settings.speed) }
    var pitch by remember { mutableFloatStateOf(settings.pitch) }
    var online by remember { mutableStateOf(settings.allowOnline) }
    var words by remember { mutableStateOf(settings.highlightWords) }
    var voices by remember { mutableStateOf<List<VoiceInfo>>(emptyList()) }
    val language = speech.language ?: LocalLocale.current.platformLocale
    var chosen by remember(language, speech.voice) {
        mutableStateOf(speech.voice?.id ?: settings.voiceFor(language.language))
    }

    val installed by store.installed.collectAsState()
    var showDownloads by remember { mutableStateOf(false) }

    LaunchedEffect(online, language, installed) { player.prepareVoices { voices = player.voices() } }

    // Fully open at once, or the voice list would start out of sight.
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Speed ${label(speed)}")
            Slider(
                speed, { speed = tenth(it) }, valueRange = 0.5f..3f, onValueChangeFinished = { player.setSpeed(speed) },
            )
            Text("Pitch ${label(pitch)}")
            Slider(
                pitch, { pitch = tenth(it) }, valueRange = 0.5f..2f, onValueChangeFinished = { player.setPitch(pitch) },
            )
            Toggle("Mark each word as it is read", "Neural voices mark only the sentence", words) { words = it; settings.highlightWords = it }
            Toggle("Allow online voices", "They send the page's text to the voice's provider", online) {
                settings.allowOnline = it
                online = it
            }
            if (speech.active) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pause after")
                    for (minutes in listOf(0, 15, 30, 45, 60)) {
                        FilterChip(
                            selected = speech.sleepMinutes == minutes,
                            onClick = { player.setSleepTimer(minutes) },
                            label = { Text(if (minutes == 0) "Off" else "$minutes min") },
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${language.displayLanguage} voices", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                TextButton(onClick = { showDownloads = true }) { Text("Get neural voices") }
            }
        }
        LazyColumn(Modifier.heightIn(max = 320.dp).padding(horizontal = 12.dp)) {
            if (voices.isEmpty()) item {
                Text("None installed", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(voices, key = { it.id }) { voice ->
                val pick = { chosen = voice.id; player.setVoice(voice) }
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = pick),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = voice.id == chosen, onClick = pick)
                    Text(voice.name)
                }
            }
        }
    }
    if (showDownloads) NeuralVoicesSheet(store, language) { showDownloads = false }
}

@Composable
private fun Toggle(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (detail != null) {
                Text(
                    detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked, onChange)
    }
}

private fun tenth(value: Float) = (value * 10).roundToInt() / 10f
private fun label(value: Float) = String.format(Locale.getDefault(), "%.1f×", value)
