package com.abhinavxt.voicer.ui

import android.view.inputmethod.EditorInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.PageConnection.From
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.VoiceStore
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(
    browser: Browser,
    player: SpeechPlayer,
    voices: VoiceStore,
    selection: GeckoSession.SelectionActionDelegate,
    onListen: (From) -> Unit,
) {
    val tab = browser.current
    val speech by player.state.collectAsState()
    var showTabs by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    val fullScreen = tab?.fullScreen == true

    HideSystemBars(fullScreen)
    BackHandler(enabled = browser.canGoBack) { browser.back() }

    Surface(Modifier.fillMaxSize()) {
        Column(if (fullScreen) Modifier else Modifier.systemBarsPadding().imePadding()) {
            if (!fullScreen) {
                TopBar(
                    browser, tab,
                    // While something is read, the button would lose the listener's place. Stop comes first.
                    canListen = tab?.page != null && !speech.active,
                    onListen = onListen,
                    onTabs = { showTabs = true },
                    onVoice = { showVoice = true },
                )
                if (tab?.loading == true) {
                    LinearProgressIndicator(progress = { tab.progress / 100f }, Modifier.fillMaxWidth().height(2.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == null || tab.url.isBlank()) StartPage() else Page(tab, selection)
            }
            if (!fullScreen && speech.active) {
                PlayerBar(
                    speech, player,
                    onOpenPage = browser.readingTab?.let { reading -> { browser.select(reading) } },
                    onVoice = { showVoice = true },
                )
            }
        }
    }

    if (showTabs) TabsSheet(browser) { showTabs = false }
    if (showVoice) VoiceSheet(player, voices) { showVoice = false }
}

@Composable
private fun Page(tab: Tab, selection: GeckoSession.SelectionActionDelegate) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { GeckoView(it) },
        update = { view ->
            if (view.session !== tab.session) {
                view.releaseSession()
                tab.session.selectionActionDelegate = selection
                view.setSession(tab.session)
            }
        },
        // The tab lives on; only its view goes.
        onRelease = { it.releaseSession() },
    )
}

@Composable
private fun StartPage() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_headphones), null, Modifier.size(48.dp), MaterialTheme.colorScheme.primary)
        Text("Private, always", style = MaterialTheme.typography.titleLarge)
        Text(
            "No history, cookies or cache are kept once you close Voicer. Open a page and tap the headphones to listen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TopBar(
    browser: Browser,
    tab: Tab?,
    canListen: Boolean,
    onListen: (From) -> Unit,
    onTabs: () -> Unit,
    onVoice: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        AddressField(tab, Modifier.weight(1f)) { typed -> Address.resolve(typed)?.let { browser.load(it) } }
        IconButton(onClick = { onListen(From.SCREEN) }, enabled = canListen) {
            Icon(painterResource(R.drawable.ic_headphones), "Listen from here")
        }
        IconButton(onClick = onTabs) {
            Box(
                Modifier.size(22.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${browser.tabs.size}", style = MaterialTheme.typography.labelSmall)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                @Composable
                fun item(text: String, enabled: Boolean = true, action: () -> Unit) =
                    DropdownMenuItem({ Text(text) }, { menu = false; action() }, enabled = enabled)
                Row {
                    IconButton(
                        onClick = { menu = false; tab?.session?.goForward() },
                        enabled = tab?.canGoForward == true,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward") }
                    if (tab?.loading == true) {
                        IconButton(onClick = { menu = false; tab.session.stop() }) {
                            Icon(Icons.Default.Close, "Stop loading")
                        }
                    } else {
                        IconButton(
                            onClick = { menu = false; tab?.session?.reload() },
                            enabled = tab != null && tab.url.isNotBlank(),
                        ) { Icon(Icons.Default.Refresh, "Reload") }
                    }
                }
                item("New tab") { browser.newTab() }
                item("Listen from the top", canListen) { onListen(From.TOP) }
                item("Voice settings", action = onVoice)
                HorizontalDivider()
                item("Clear everything") { browser.clearEverything() }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AddressField(tab: Tab?, modifier: Modifier, onGo: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val url = tab?.url.orEmpty()
    var editing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(TextFieldValue()) }
    val shown = if (editing) typed else TextFieldValue(displayAddress(url))

    Row(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!editing && url.isNotBlank()) {
            if (tab?.secure == true) Icon(Icons.Default.Lock, "Secure", Modifier.padding(end = 6.dp).size(14.dp))
            else Text("Not secure  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        // Tells the keyboard not to learn from what is typed here.
        InterceptPlatformTextInput({ request, next ->
            next.startInputMethod(PlatformTextInputMethodRequest { info ->
                request.createInputConnection(info).also {
                    info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
            })
        }) {
            BasicTextField(
                value = shown,
                onValueChange = { if (editing) typed = it },
                modifier = Modifier.weight(1f).onFocusChanged {
                    if (it.isFocused && !editing) typed = TextFieldValue(url, TextRange(0, url.length))
                    editing = it.isFocused
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = {
                    val text = typed.text
                    focus.clearFocus()
                    onGo(text)
                }),
                decorationBox = { field ->
                    if (shown.text.isEmpty()) {
                        Text(
                            "Search or enter address",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    field()
                },
            )
        }
    }
}

private fun displayAddress(url: String): String =
    if (url.startsWith("data:")) "" else url.removePrefix("https://").removePrefix("http://").removeSuffix("/")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabsSheet(browser: Browser, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(browser.tabs, key = { it.id }) { tab ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { browser.select(tab); onClose() }
                        .background(
                            if (tab === browser.current) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow
                        )
                        .padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            displayAddress(tab.url), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { browser.close(tab) }) { Icon(Icons.Default.Close, "Close tab") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { browser.newTab(); onClose() }) {
                Icon(Icons.Default.Add, null)
                Text("New tab")
            }
            TextButton(onClick = { browser.clearEverything(); onClose() }) { Text("Clear everything") }
        }
    }
}

@Composable
private fun HideSystemBars(hide: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(hide) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (hide) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
