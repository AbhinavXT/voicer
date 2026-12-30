package com.abhinavxt.voicer.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.Visited
import kotlinx.coroutines.delay

/**
 * Back or Forward. Held down, it lists the [pages] that way, the nearest first, to go straight to one. They may be
 * looked up in [onHold], and come a little later.
 */
@Composable
fun HistoryButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    pages: List<Visited>,
    onHold: () -> Unit,
    onClick: () -> Unit,
    onGo: (Visited) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // Nothing that way, but the tab this one was opened from.
    LaunchedEffect(open, pages.isEmpty()) {
        if (!open || pages.isNotEmpty()) return@LaunchedEffect
        delay(1_000)
        open = false
    }
    Box(
        Modifier.size(48.dp).clip(CircleShape).combinedClickable(
            enabled, role = Role.Button, onLongClickLabel = "Choose a page",
            onLongClick = {
                onHold()
                open = true
            },
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f))
        DropdownMenu(open && pages.isNotEmpty(), { open = false }) {
            for (page in pages.take(MOST)) DropdownMenuItem(
                {
                    Column(Modifier.widthIn(max = 280.dp)) {
                        val host = hostOf(page.url)
                        Text(
                            page.title.ifBlank { host.ifEmpty { "Page not loaded" } }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (host.isNotEmpty()) Text(
                            host, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = {
                    open = false
                    onGo(page)
                },
            )
        }
    }
}

private const val MOST = 12
