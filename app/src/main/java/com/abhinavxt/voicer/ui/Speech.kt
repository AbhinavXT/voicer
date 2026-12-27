package com.abhinavxt.voicer.ui

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechState
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.VoiceInfo
import com.abhinavxt.voicer.tts.SystemTtsEngine
import com.abhinavxt.voicer.tts.VoiceSource
import com.abhinavxt.voicer.tts.VoiceStore
import com.abhinavxt.voicer.ui.theme.Marker
import java.util.Locale
import kotlin.math.roundToInt

/** [onOpenPage] goes back to the page being read, when a tab other than the current one still shows it. */
@Composable
fun PlayerBar(speech: SpeechState, player: SpeechPlayer, onOpenPage: (() -> Unit)?) {
    val loading = speech.status == SpeechStatus.LOADING
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer) {
        Column {
            LinearProgressIndicator(
                progress = { if (speech.total == 0) 0f else (speech.position + 1f) / speech.total },
                Modifier.fillMaxWidth().height(3.dp),
                color = Marker.Word, trackColor = colors.outlineVariant,
                strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = player::stop) {
                    Icon(painterResource(R.drawable.ic_close), "Stop reading", Modifier.size(20.dp))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable(enabled = onOpenPage != null, onClickLabel = "Go to this page") { onOpenPage?.invoke() }
                        .padding(4.dp)
                ) {
                    Text(
                        if (loading) "Getting the text…" else speech.title.ifBlank { "Reading aloud" },
                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                    )
                    if (!loading) {
                        val place = "${speech.position + 1} of ${speech.total}"
                        Text(
                            when {
                                onOpenPage != null -> "Back to this page"
                                speech.sleepMinutes > 0 -> "$place · ${speech.sleepMinutes} min timer"
                                else -> "Sentence $place"
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (onOpenPage != null) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { player.skip(-1) }, enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_previous), "Previous sentence")
                }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(32.dp), Marker.Word)
                    else FilledIconButton(
                        onClick = player::toggle, Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(Marker.Sentence, Marker.Ink),
                    ) {
                        val playing = speech.status == SpeechStatus.PLAYING
                        Icon(
                            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                            if (playing) "Pause" else "Play",
                        )
                    }
                }
                IconButton(onClick = { player.skip(1) }, enabled = !loading) {
                    Icon(painterResource(R.drawable.ic_next), "Next sentence")
                }
            }
        }
    }
}

/** Voices shown before "Show all"; Kokoro alone brings dozens. */
private const val FEW = 4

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
    var showAll by remember { mutableStateOf(emptySet<VoiceSource>()) }
    var returned by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val google = remember(returned) { SystemTtsEngine.hasGoogle(context) }
    // Its voices can have been added or removed there.
    val visit = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { returned++ }

    LaunchedEffect(online, language, installed, returned) { player.prepareVoices { voices = player.voices() } }

    // The voice in use is always among the few. Picking another must not reorder them, so it is looked up once.
    val sections = remember(voices) {
        voices.sortedByDescending { it.id == chosen }.groupBy { it.source }
    }

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            item { Text("Voice settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
            item {
                Setting("Speed", speed, 0.5f..3f, { speed = it }) { player.setSpeed(speed) }
                Setting("Pitch", pitch, 0.5f..2f, { pitch = it }) { player.setPitch(pitch) }
            }
            if (speech.active) item {
                Text("Pause after", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (minutes in listOf(0, 15, 30, 45, 60)) {
                        FilterChip(
                            selected = speech.sleepMinutes == minutes,
                            onClick = { player.setSleepTimer(minutes) },
                            label = { Text(if (minutes == 0) "Off" else "$minutes min") },
                        )
                    }
                }
            }
            item {
                Row(Modifier.padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${language.displayLanguage} voices", Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FilledTonalButton(onClick = { showDownloads = true }) {
                        Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
                        Text("Get voices")
                    }
                }
            }
            if (voices.isEmpty()) item {
                Text(
                    "None on this phone yet. Get some here: they are free and sound natural.",
                    Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (source in VoiceSource.entries) {
                val all = sections[source].orEmpty()
                val isGoogle = source == VoiceSource.GOOGLE
                if (all.isEmpty() && !isGoogle) continue
                item {
                    Text(
                        source.label,
                        Modifier.padding(top = 12.dp, bottom = 6.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(if (source in showAll) all else all.take(FEW), key = { it.id }) { voice ->
                    VoiceRow(voice, voice.id == chosen) { chosen = voice.id; player.setVoice(voice) }
                }
                if (source !in showAll && all.size > FEW) item {
                    TextButton(onClick = { showAll += source }) { Text("Show all ${all.size}") }
                }
                if (isGoogle) item {
                    val hint = when {
                        !google -> "To use Google's voices, install Speech Services by Google from the Play Store."
                        !online -> "Some of Google's voices work only online. Allow online voices below to see them."
                        all.isEmpty() -> "Google has no voice for this language on this phone yet."
                        else -> null
                    }
                    if (hint != null) Text(
                        hint, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (google) TextButton(onClick = {
                        // Google's own list of voices to download, or else the phone's speech settings.
                        runCatching {
                            visit.launch(
                                Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(SystemTtsEngine.GOOGLE)
                            )
                        }.recoverCatching { visit.launch(Intent("com.android.settings.TTS_SETTINGS")) }
                    }) { Text("Download Google voices") }
                }
            }
            item {
                Text(
                    "While reading", Modifier.padding(top = 16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Toggle("Mark each word as it is read", "Kokoro, Kitten and Piper mark only the sentence", words) {
                    words = it
                    settings.highlightWords = it
                }
                Toggle("Allow online voices", "They send the page's text to the voice's provider", online) {
                    settings.allowOnline = it
                    online = it
                }
            }
        }
    }
    if (showDownloads) NeuralVoicesSheet(store, language) { showDownloads = false }
}

@Composable
private fun Setting(
    name: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit,
) {
    Row(Modifier.padding(top = 12.dp)) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(timesLabel(value), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
    Slider(
        value, { onChange(tenth(it)) },
        Modifier.semantics { contentDescription = name; stateDescription = timesLabel(value) },
        valueRange = range, onValueChangeFinished = onDone,
    )
}

@Composable
private fun VoiceRow(voice: VoiceInfo, chosen: Boolean, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (chosen) colors.secondaryContainer else colors.surfaceContainerLow)
            .selectable(chosen, role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(chosen, onClick = null)
        // "United Kingdom Emma · female, Kokoro 1.0", from VoiceNames.label.
        Column {
            Text(voice.name.substringBefore(" · "), style = MaterialTheme.typography.titleSmall)
            val detail = voice.name.substringAfter(" · ", "")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked, onCheckedChange = null)
    }
}

private fun tenth(value: Float) = (value * 10).roundToInt() / 10f
internal fun timesLabel(value: Float): String = String.format(Locale.getDefault(), "%.1f×", value)
