package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.gesture.GestureAction
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.gesture.Stroke

/** The user's gestures, and a pad to draw new ones on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GesturesSheet(gestures: Gestures, onClose: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        if (adding) NewGesture(gestures) { adding = false }
        else LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            item {
                Text("Gestures", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Toggle(
                    "Use gestures on pages", "Draw the strokes in one go, without lifting your finger", gestures.on,
                ) { gestures.switch(it) }
                Text(
                    "To change tabs, you can also swipe the bar with the address: right for the next tab, left for the one " +
                        "before. Keep going to pass several.",
                    Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(gestures.all.toList(), key = { (strokes, _) -> strokes.joinToString() }) { (strokes, action) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).animateItem(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Arrows(strokes, Modifier.width(112.dp))
                    Text(action.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { gestures.remove(strokes) }) {
                        Icon(
                            Icons.Default.Close, "Remove ${action.label}", Modifier.size(20.dp),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                FilledTonalButton(onClick = { adding = true }, Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
                    Text("Add a gesture")
                }
            }
        }
    }
}

@Composable
private fun NewGesture(gestures: Gestures, onDone: () -> Unit) {
    var strokes by remember { mutableStateOf(emptyList<Stroke>()) }
    var action by remember { mutableStateOf<GestureAction?>(null) }
    val fits = strokes.size in Gestures.FEWEST..Gestures.MOST
    val colors = MaterialTheme.colorScheme

    Column(Modifier.padding(horizontal = 24.dp)) {
        Text("New gesture", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Box(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(200.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(colors.surfaceContainerHighest)
                .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
                .strokes(
                    enabled = { true },
                    claims = { true },
                    onChange = { strokes = it },
                    onDone = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (strokes.isEmpty()) {
                Text(
                    "Draw it here, for example up then left", Modifier.padding(24.dp),
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            } else Arrows(strokes)
        }
        Text(
            when {
                strokes.isNotEmpty() && strokes.size < Gestures.FEWEST ->
                    "One stroke only scrolls the page. Turn a corner before you lift your finger."
                strokes.size > Gestures.MOST -> "That is too many strokes. ${Gestures.MOST} is the most."
                gestures.all[strokes] != null -> "This now does “${gestures.all[strokes]?.label}”. Saving replaces that."
                else -> "Then choose what it does:"
            },
            Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(GestureAction.entries, key = { it.name }) { one ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .selectable(one == action, role = Role.RadioButton) { action = one },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(one == action, onClick = null, Modifier.padding(horizontal = 12.dp))
                    Text(one.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onDone, Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            Button(
                onClick = { action?.let { gestures.put(strokes, it) }; onDone() },
                Modifier.heightIn(min = 48.dp), enabled = fits && action != null,
            ) { Text("Save") }
        }
    }
}

@Composable
fun Arrows(strokes: List<Stroke>, modifier: Modifier = Modifier) = Text(
    strokes.joinToString(" ") { it.arrow },
    modifier.clearAndSetSemantics { contentDescription = strokes.joinToString(" then ") { it.word } },
    style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
)

/** Names what lifting the finger will do. */
@Composable
fun GestureHint(strokes: List<Stroke>, action: GestureAction, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Arrows(strokes)
        Text(action.label, style = MaterialTheme.typography.titleMedium)
    }
}
