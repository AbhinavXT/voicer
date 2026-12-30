package com.abhinavxt.voicer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.Suggestion

/** What is offered while an address is typed. */
@Composable
fun SuggestionList(all: List<Suggestion>, onPick: (Suggestion) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = colors.surfaceContainer, shadowElevation = 4.dp) {
        // Where the keyboard leaves little room, the rest can be scrolled to.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (one in all) Row(
                Modifier.fillMaxWidth().clickable { onPick(one) }.padding(horizontal = 24.dp, vertical = 10.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Icon(
                    if (one.tab != null) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.Star, null,
                    Modifier.size(20.dp), colors.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Text(one.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    val host = hostOf(one.url)
                    Text(
                        if (one.tab == null) "$host · remembered" else if (host.isEmpty()) "Open tab" else "$host · open tab",
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
