package com.abhinavxt.voicer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.SENSITIVE
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.PageConnection.From
import com.abhinavxt.voicer.browser.Tab

/** One thing that the menu can do. [checked] is null for what is not switched on and off. */
class MenuItem(
    val text: String,
    val icon: Any,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val danger: Boolean = false,
    val action: () -> Unit,
)

/** Everything that has no button of its own. What is wanted most is on top, in large. */
@Composable
fun Menu(
    browser: Browser,
    tab: Tab?,
    canListen: Boolean,
    saving: Boolean,
    onListen: (From) -> Unit,
    onOpenFile: () -> Unit,
    onQueue: () -> Unit,
    onRecord: () -> Unit,
    onFind: () -> Unit,
    onTranslate: () -> Unit,
    onRemember: () -> Unit,
    onSettings: () -> Unit,
    onClear: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Menu") }
    if (!open) return

    val onWeb = tab?.url.orEmpty().startsWith("http")
    val page = onWeb && tab?.document == null
    val readable = tab?.page != null || tab?.document != null || tab?.pdf == true
    val waiting = browser.queue.all.size
    val textOnly = onWeb && tab?.document != null
    val quick = listOf(
        MenuItem("Text only", R.drawable.ic_text_only, page && readable || textOnly, textOnly) {
            if (textOnly) browser.back() else tab?.let(browser::showReader)
        },
        MenuItem("Find in page", Icons.Default.Search, page, action = onFind),
        MenuItem("Share", Icons.Default.Share, onWeb) { tab?.let { shareLink(context, it.url) } },
        MenuItem("Listen later", R.drawable.ic_listen_later, onWeb || tab?.document != null) { tab?.let(browser::queueUp) },
    )
    val general = listOf(
        MenuItem("New tab", Icons.Default.Add) { browser.newTab() },
        MenuItem("Open a file", R.drawable.ic_file, action = onOpenFile),
        MenuItem("Listen from the top", R.drawable.ic_headphones, canListen) { onListen(From.TOP) },
        MenuItem(if (waiting == 0) "Listening queue" else "Listening queue ($waiting)", R.drawable.ic_queue, action = onQueue),
    )
    val ofPage = if (tab == null || !onWeb && tab.document == null) emptyList() else buildList {
        add(MenuItem(if (saving) "Stop saving audio" else "Save as audio", R.drawable.ic_save, saving || readable, action = onRecord))
        if (!onWeb) return@buildList
        if (tab.translated) add(MenuItem("Show the original", R.drawable.ic_translate, page) { browser.showOriginal(tab) })
        else add(MenuItem("Translate", R.drawable.ic_translate, page && tab.page != null, action = onTranslate))
        add(MenuItem("Desktop site", R.drawable.ic_desktop, page, tab.desktop) { browser.setDesktop(tab, !tab.desktop) })
        val known = browser.rememberedSite(tab) != null
        add(MenuItem(if (known) "What is remembered here" else "Remember this site", Icons.Default.Star, action = onRemember))
        add(MenuItem("Copy link", R.drawable.ic_copy) { copyLink(context, tab.url) })
    }
    val app = listOf(
        MenuItem("Settings", Icons.Default.Settings, action = onSettings),
        MenuItem("Clear everything", Icons.Default.Delete, danger = true, action = onClear),
    )
    MenuSheet(quick, listOf(general, ofPage, app).filter { it.isNotEmpty() }) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(quick: List<MenuItem>, groups: List<List<MenuItem>>, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                for (item in quick) QuickItem(item, Modifier.weight(1f).fillMaxHeight()) { onClose(); item.action() }
            }
            for ((i, group) in groups.withIndex()) {
                if (i == 0) Spacer(Modifier.height(8.dp)) else HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                for (item in group) MenuRow(item) { onClose(); item.action() }
            }
        }
    }
}

private fun Modifier.pressed(item: MenuItem, onClick: () -> Unit) =
    if (item.checked == null) clickable(item.enabled, role = Role.Button, onClick = onClick)
    else toggleable(item.checked, item.enabled, Role.Switch) { onClick() }

@Composable
private fun QuickItem(item: MenuItem, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val on = item.checked == true
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (on) colors.primary else colors.surfaceContainerHighest)
            .pressed(item, onClick)
            .alpha(if (item.enabled) 1f else DISABLED)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        val color = if (on) colors.onPrimary else colors.onSurface
        ItemIcon(item, color)
        Text(item.text, color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MenuRow(item: MenuItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = if (item.danger) colors.error else colors.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .pressed(item, onClick)
            .alpha(if (item.enabled) 1f else DISABLED)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        ItemIcon(item, if (item.danger) color else colors.onSurfaceVariant)
        Text(item.text, Modifier.weight(1f), color, style = MaterialTheme.typography.bodyLarge)
        // The row says so already to those who hear it.
        if (item.checked == true) Icon(Icons.Default.Check, null, tint = colors.primary)
    }
}

@Composable
private fun ItemIcon(item: MenuItem, color: Color) = when (val icon = item.icon) {
    is ImageVector -> Icon(icon, null, Modifier.size(24.dp), color)
    else -> Icon(painterResource(icon as Int), null, Modifier.size(24.dp), color)
}

private const val DISABLED = 0.38f

internal fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Address.clean(url))
    context.startActivity(Intent.createChooser(send, null))
}

internal fun copyLink(context: Context, url: String) {
    val clip = ClipData.newPlainText("Link", Address.clean(url))
    // Keeps it out of the preview that Android shows of what was copied.
    clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
