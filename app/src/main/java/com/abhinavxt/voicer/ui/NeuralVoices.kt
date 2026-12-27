package com.abhinavxt.voicer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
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
        LazyColumn(Modifier.padding(horizontal = 20.dp)) {
            item {
                Text("Neural voices", style = MaterialTheme.typography.titleLarge)
                Text(
                    "They sound more natural, and run on this phone: what they read is not sent anywhere. " +
                        "Kokoro sounds best but needs a fast phone. Voices come from GitHub; keep Voicer open meanwhile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for ((title, models) in sections) {
                item(key = title) {
                    Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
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
        add(first.displayLanguage to matching)
        add("Several languages" to several)
        addAll(single.groupBy { it.languages.single().displayLanguage }.toSortedMap().toList())
    }.filter { it.second.isNotEmpty() }
}

@Composable
private fun ModelRow(model: NeuralModel, installed: Boolean, download: VoiceStore.Download?, store: VoiceStore) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(model.name)
            val details = buildList {
                if (model.voices.size > 1) add("${model.voices.size} voices")
                if (model.languages.size > 1) add(model.languages.joinToString { it.displayLanguage })
                add("${model.megabytes} MB")
            }
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (download) {
                is VoiceStore.Download.Running ->
                    LinearProgressIndicator({ download.percent / 100f }, Modifier.fillMaxWidth().padding(top = 4.dp))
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
            else -> TextButton(onClick = { store.download(model) }) { Text("Download") }
        }
    }
}
