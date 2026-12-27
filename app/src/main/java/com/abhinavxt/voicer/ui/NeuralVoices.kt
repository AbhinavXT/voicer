package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.tts.NeuralCatalog
import com.abhinavxt.voicer.tts.NeuralModel
import com.abhinavxt.voicer.tts.VoiceStore
import com.abhinavxt.voicer.tts.sameLanguage
import java.util.Locale

/** Downloads and removes neural voices. Those for [language], the one being read, come first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralVoicesSheet(store: VoiceStore, language: Locale, onClose: () -> Unit) {
    val installed by store.installed.collectAsState()
    val downloads by store.downloads.collectAsState()
    val sections = remember(language) { sections(language) }

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text("Get voices", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Kokoro, Kitten and Piper voices run on this phone: what they read is not sent anywhere. " +
                        "Kokoro sounds best but needs a fast phone. Voices come from GitHub; keep Voicer open meanwhile.",
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for ((title, models) in sections) {
                item(key = title) {
                    Text(
                        title, Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(models, key = { it.id }) { ModelRow(it, it in installed, downloads[it.id], store) }
            }
        }
    }
}

private fun sections(first: Locale): List<Pair<String, List<NeuralModel>>> {
    val (matching, others) = NeuralCatalog.models.partition { model -> model.languages.any { sameLanguage(it, first) } }
    val (several, single) = others.partition { it.languages.size > 1 }
    return buildList {
        for ((family, models) in matching.groupBy { it.family }) {
            add("${first.displayLanguage} · ${family.source.label}" to models)
        }
        add("Several languages" to several)
        addAll(single.groupBy { it.languages.single().displayLanguage }.toSortedMap().toList())
    }.filter { it.second.isNotEmpty() }
}

@Composable
private fun ModelRow(model: NeuralModel, installed: Boolean, download: VoiceStore.Download?, store: VoiceStore) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(model.name, style = MaterialTheme.typography.titleSmall)
            val details = buildList {
                if (model.voices.size > 1) add("${model.voices.size} voices")
                if (model.languages.size > 1) add(model.languages.joinToString { it.displayLanguage })
                add("${model.megabytes}\u00A0MB")
            }
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (download) {
                is VoiceStore.Download.Running ->
                    LinearProgressIndicator({ download.percent / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp))
                is VoiceStore.Download.Failed -> Text(
                    download.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
                null -> Unit
            }
        }
        when {
            installed -> TextButton(onClick = { store.remove(model) }) { Text("Remove") }
            download is VoiceStore.Download.Running ->
                TextButton(onClick = { store.cancel(model) }) { Text("Cancel") }
            else -> FilledTonalButton(onClick = { store.download(model) }) { Text("Download") }
        }
    }
}
