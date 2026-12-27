package com.abhinavxt.voicer.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.ui.theme.Accent
import com.abhinavxt.voicer.ui.theme.AccentSwatches
import com.abhinavxt.voicer.ui.theme.AppTheme
import com.abhinavxt.voicer.ui.theme.BackgroundSwatches
import com.abhinavxt.voicer.ui.theme.Look
import com.abhinavxt.voicer.ui.theme.TextSwatches
import com.abhinavxt.voicer.ui.theme.ThemeMode
import com.abhinavxt.voicer.ui.theme.VoicerLight
import com.abhinavxt.voicer.ui.theme.previewOf

/** NovelForge's theme picker. Choices apply at once, so the whole app is their preview. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSheet(look: Look, onChange: (Look) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            item { Text("Theme", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
            // Whatever a choice adds comes after the grid, so that nothing moves under the finger.
            item {
                Heading("Light")
                Themes(listOf(AppTheme.DEFAULT) + AppTheme.entries.filter { it.isDark == false }, look, onChange)
                Heading("Dark")
                Themes(AppTheme.entries.filter { it.isDark == true }, look, onChange)
                Heading("Your own")
                Themes(listOf(AppTheme.CUSTOM), look, onChange)
            }
            if (look.theme == AppTheme.DEFAULT) item {
                Heading("Default theme")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mode in ThemeMode.entries) FilterChip(
                        look.mode == mode, onClick = { onChange(look.copy(mode = mode)) }, label = { Text(mode.label) },
                    )
                }
                Heading("Accent colour")
                val accents = Accent.entries.filter { it != Accent.DYNAMIC || Build.VERSION.SDK_INT >= 31 }
                Grid(accents) { accent ->
                    val color = when (accent) {
                        Accent.DYNAMIC -> null
                        Accent.PURPLE -> VoicerLight.primary
                        Accent.CUSTOM -> look.seed
                        else -> accent.light!!.primary
                    }
                    Circle(accent.label, look.accent == accent, color, { onChange(look.copy(accent = accent)) }) {
                        // The wallpaper's colours are not known here unless they are on.
                        if (color == null) Text("Auto", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (look.accent == Accent.CUSTOM) {
                    Swatches("Custom colour", AccentSwatches, look.seed) { onChange(look.copy(seed = it!!)) }
                }
            }
            if (look.theme == AppTheme.CUSTOM) item {
                Swatches("Background", BackgroundSwatches, look.background) { onChange(look.copy(background = it!!)) }
                Swatches("Text", listOf(null) + TextSwatches, look.text) { onChange(look.copy(text = it)) }
                Swatches("Accent", AccentSwatches, look.seed) { onChange(look.copy(seed = it!!)) }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text, Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Themes(themes: List<AppTheme>, look: Look, onChange: (Look) -> Unit) = Grid(themes) { theme ->
    val (background, text) = previewOf(theme, look)
        ?: MaterialTheme.colorScheme.run { surfaceContainerHighest to primary }
    Circle(theme.label, look.theme == theme, background, { onChange(look.copy(theme = theme)) }) {
        Text("A", color = text, style = MaterialTheme.typography.titleMedium)
    }
}

private const val COLUMNS = 4

@Composable
private fun <T> Grid(all: List<T>, cell: @Composable (T) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in all.chunked(COLUMNS)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (one in row) Box(Modifier.weight(1f)) { cell(one) }
            repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

@Composable
private fun Circle(
    label: String, chosen: Boolean, color: Color?, onPick: () -> Unit, content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(chosen, role = Role.RadioButton, onClick = onPick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Disc(chosen, color, Modifier.clearAndSetSemantics {}, content)
        Text(
            label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
            color = if (chosen) colors.primary else colors.onSurfaceVariant,
        )
    }
}

/** The ring of the chosen one stands clear of the colour, which may be the same as the ring's. */
@Composable
private fun Disc(chosen: Boolean, color: Color?, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .size(48.dp)
            .then(if (chosen) Modifier.border(3.dp, colors.primary, CircleShape) else Modifier)
            .padding(5.dp)
            .clip(CircleShape)
            .background(color ?: colors.surfaceContainerHighest)
            .border(1.dp, colors.outline.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Null among [swatches] is "Auto". */
@Composable
private fun Swatches(title: String, swatches: List<Color?>, chosen: Color?, onPick: (Color?) -> Unit) {
    Heading(title)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        for (swatch in swatches) {
            val name = swatch?.let { "%s %06X".format(title, it.toArgb() and 0xFFFFFF) } ?: "$title automatic"
            Disc(
                swatch == chosen, swatch,
                Modifier
                    .clip(CircleShape)
                    .selectable(swatch == chosen, role = Role.RadioButton) { onPick(swatch) }
                    .semantics { contentDescription = name },
            ) { if (swatch == null) Text("Auto", style = MaterialTheme.typography.labelSmall) }
        }
    }
}
