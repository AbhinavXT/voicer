package com.abhinavxt.voicer.ui

import android.net.Uri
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.abhinavxt.voicer.browser.SelectionMenu
import com.abhinavxt.voicer.gesture.GestureAction
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.VoiceStore
import com.abhinavxt.voicer.ui.theme.Marker
import com.abhinavxt.voicer.ui.theme.SavedLook
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(
    browser: Browser,
    player: SpeechPlayer,
    voices: VoiceStore,
    gestures: Gestures,
    saved: SavedLook,
    selection: SelectionMenu,
    onListen: (From) -> Unit,
    appLock: Boolean,
    onAppLock: () -> Unit,
) {
    val tab = browser.current
    val speech by player.state.collectAsState()
    var showTabs by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var showRemembered by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showGestures by remember { mutableStateOf(false) }
    var drawn by remember { mutableStateOf(emptyList<Stroke>()) }
    var editing by remember { mutableStateOf(false) }
    var greeted by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Asking?>(null) }
    val scope = rememberCoroutineScope()
    val fullScreen = tab?.fullScreen == true
    // Tablets, and phones on their side, have room for everything in one row at the top.
    val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Nothing is lost that was not going to be, unless sites are remembered.
    val onClear = { if (browser.remembered.all.isEmpty()) browser.clearEverything() else asking = Asking.ClearAll }

    HideSystemBars(fullScreen)
    BackHandler(enabled = browser.canGoBack) { browser.back() }
    BackHandler(enabled = editing) { editing = false }

    val actions: @Composable RowScope.() -> Unit = {
        Actions(
            browser, tab,
            // While something is read, the button would lose the listener's place. Stop comes first.
            canListen = tab?.page != null && !speech.active,
            // The setting changes only in the voice sheet.
            speed = if (speech.active) remember(showVoice) { player.settings.speed } else null,
            onListen = onListen,
            onTabs = { showTabs = true },
            onVoice = { showVoice = true },
            onRemember = {
                val known = tab?.let(browser::rememberedSite)
                if (known != null) asking = Asking.Remember(known.name, known.keeps)
                else if (tab != null) scope.launch { browser.siteName(tab)?.let { asking = Asking.Remember(it, null) } }
            },
            onRemembered = { showRemembered = true },
            onTheme = { showTheme = true },
            onGestures = { showGestures = true },
            appLock = appLock,
            onAppLock = onAppLock,
            onClear = onClear,
        )
    }

    fun perform(action: GestureAction) {
        when (action) {
            GestureAction.PREVIOUS_TAB -> browser.step(-1)
            GestureAction.NEXT_TAB -> browser.step(1)
            GestureAction.CLOSE_TAB -> tab?.let(browser::close)
            GestureAction.NEW_TAB -> browser.newTab()
            GestureAction.SHOW_TABS -> showTabs = true
            GestureAction.BACK -> browser.back()
            GestureAction.FORWARD -> tab?.session?.goForward()
            GestureAction.RELOAD -> tab?.session?.reload()
            GestureAction.TOP -> tab?.session?.panZoomController?.scrollToTop()
            GestureAction.BOTTOM -> tab?.session?.panZoomController?.scrollToBottom()
            GestureAction.LISTEN -> when {
                speech.status == SpeechStatus.PAUSED -> player.resume()
                speech.active -> player.pause()
                tab?.page != null -> onListen(From.SCREEN)
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(if (fullScreen) Modifier else Modifier.systemBarsPadding().imePadding()) {
            if (!fullScreen) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AddressBar(tab, editing, { editing = it }, Modifier.weight(1f)) { typed ->
                        Address.resolve(typed)?.let { browser.load(it) }
                    }
                    if (wide) actions()
                }
            }
            val haptics = LocalHapticFeedback.current
            Box(
                Modifier.weight(1f).fillMaxWidth().strokes(
                    // The ends of a selection are dragged about in the same way.
                    enabled = { gestures.on && !selection.showing },
                    claims = { it in gestures.all },
                    onChange = {
                        drawn = it
                        if (it in gestures.all) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDone = { strokes ->
                        drawn = emptyList()
                        strokes?.let(gestures.all::get)?.let(::perform)
                    },
                )
            ) {
                if (tab == null || tab.url.isBlank()) {
                    StartPage(
                        greeted, { greeted = true },
                        onSearch = { editing = true }, onVoice = { showVoice = true },
                    )
                } else {
                    Page(tab, selection)
                }
                gestures.all[drawn]?.let { GestureHint(drawn, it, Modifier.align(Alignment.Center)) }
                if (!fullScreen && tab?.loading == true) {
                    LinearProgressIndicator(
                        progress = { tab.progress / 100f }, Modifier.fillMaxWidth().height(3.dp),
                        strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
                    )
                }
            }
            if (!fullScreen) {
                // Not animated: the page would be laid out again for every frame.
                if (speech.active) {
                    val reading = browser.readingTab
                    PlayerBar(
                        speech, player,
                        // Only from another page: on this one there is nowhere to go.
                        onOpenPage = reading?.takeIf { it !== tab }?.let { { browser.select(it) } },
                    )
                }
                // Typing needs the room more.
                if (!wide && !typing) {
                    Row(
                        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
            }
        }
    }

    if (showTabs) TabsSheet(browser, browser.readingTab.takeIf { speech.active }, onClear) { showTabs = false }
    if (showRemembered) {
        RememberedSheet(
            browser.remembered.all, onOpen = { showRemembered = false; browser.load(it) },
            onForget = { asking = Asking.Forget(it) }, onClose = { showRemembered = false },
        )
    }
    asking?.let { question ->
        AskDialog(
            question, onDismiss = { asking = null },
            onRemember = browser::remember, onForget = browser::forget, onClearAll = browser::clearEverything,
        )
    }
    if (showTheme) ThemeSheet(saved.look, saved::change) { showTheme = false }
    if (showGestures) GesturesSheet(gestures) { showGestures = false }
    if (showVoice) VoiceSheet(player, voices) { showVoice = false }
}

@Composable
private fun Page(tab: Tab, selection: SelectionMenu) {
    val background = MaterialTheme.colorScheme.background.toArgb()
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        // Until a page draws, it would be a white flash in the dark theme.
        factory = { context -> GeckoView(context).apply { coverUntilFirstPaint(background) } },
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

/** Back, Forward, Listen, tabs and the menu. While something is read, [speed] takes the place of Listen. */
@Composable
private fun Actions(
    browser: Browser,
    tab: Tab?,
    canListen: Boolean,
    speed: Float?,
    onListen: (From) -> Unit,
    onTabs: () -> Unit,
    onVoice: () -> Unit,
    onRemember: () -> Unit,
    onRemembered: () -> Unit,
    onTheme: () -> Unit,
    onGestures: () -> Unit,
    appLock: Boolean,
    onAppLock: () -> Unit,
    onClear: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    IconButton(onClick = { browser.back() }, enabled = browser.canGoBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
    }
    IconButton(onClick = { tab?.session?.goForward() }, enabled = tab?.canGoForward == true) {
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward")
    }
    if (speed == null) {
        Button(
            onClick = { onListen(From.SCREEN) },
            Modifier.height(48.dp).widthIn(min = 120.dp),
            enabled = canListen,
            colors = ButtonDefaults.buttonColors(containerColor = Marker.Sentence, contentColor = Marker.Ink),
        ) {
            Icon(painterResource(R.drawable.ic_headphones), null, Modifier.padding(end = 8.dp).size(20.dp))
            Text("Listen", maxLines = 1)
        }
    } else {
        FilledTonalButton(onClick = onVoice, Modifier.height(48.dp).widthIn(min = 120.dp)) {
            Icon(Icons.Default.Settings, "Voice and speed", Modifier.padding(end = 8.dp).size(20.dp))
            Text(timesLabel(speed), maxLines = 1)
        }
    }
    IconButton(onClick = onTabs) {
        val count = browser.tabs.size
        Box(
            Modifier
                .size(24.dp)
                .border(2.dp, LocalContentColor.current, RoundedCornerShape(7.dp))
                .clearAndSetSemantics { contentDescription = "Tabs, $count open" },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) "∞" else "$count", style = MaterialTheme.typography.labelSmall)
        }
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
        DropdownMenu(menu, onDismissRequest = { menu = false }) {
            @Composable
            fun item(text: String, enabled: Boolean = true, danger: Boolean = false, action: () -> Unit) =
                DropdownMenuItem(
                    { Text(text, style = MaterialTheme.typography.bodyLarge) },
                    { menu = false; action() },
                    enabled = enabled,
                    colors = if (danger) MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error)
                    else MenuDefaults.itemColors(),
                )
            item("New tab") { browser.newTab() }
            item("Listen from the top", canListen) { onListen(From.TOP) }
            item("Voice settings", action = onVoice)
            val known = tab?.let(browser::rememberedSite) != null
            item(
                if (known) "What is remembered here" else "Remember this site",
                enabled = known || tab?.url.orEmpty().startsWith("http"), action = onRemember,
            )
            if (browser.remembered.all.isNotEmpty()) item("Remembered sites", action = onRemembered)
            item("Theme", action = onTheme)
            item("Gestures", action = onGestures)
            item(if (appLock) "Turn off app lock" else "Turn on app lock", action = onAppLock)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            item("Clear everything", danger = true) { onClear() }
        }
    }
}

/** Shows which site this is; tapped, it becomes a field with the whole address. */
@Composable
private fun AddressBar(
    tab: Tab?,
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    modifier: Modifier,
    onGo: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val outline = if (editing) colors.primary else colors.surfaceContainerHigh
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .border(2.dp, outline, CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editing) {
            AddressField(tab?.url.orEmpty().takeUnless { it.startsWith("data:") }.orEmpty(), { onEditing(false) }) {
                onEditing(false)
                onGo(it)
            }
            return@Row
        }
        val host = hostOf(tab?.url.orEmpty())
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clickable(onClickLabel = "Edit the address") { onEditing(true) }
                .padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                host.isEmpty() -> Icon(Icons.Default.Search, null, Modifier.size(20.dp), colors.onSurfaceVariant)
                tab?.secure == true -> Icon(Icons.Default.Lock, "Secure", Modifier.size(16.dp), colors.onSurfaceVariant)
                // Known only once the page has answered.
                tab?.loading == false && tab.progress > 0 -> {
                    Icon(Icons.Default.Warning, null, Modifier.size(16.dp), colors.error)
                    Text("Not secure", style = MaterialTheme.typography.labelMedium, color = colors.error)
                }
            }
            Text(
                host.ifEmpty { "Search or enter address" },
                maxLines = 1,
                // The end of a host name tells whose site it is.
                overflow = TextOverflow.StartEllipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = if (host.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
            )
        }
        if (tab != null && tab.url.isNotBlank()) {
            if (tab.loading) {
                IconButton(onClick = { tab.session.stop() }) {
                    Icon(Icons.Default.Close, "Stop loading", Modifier.size(20.dp), colors.onSurfaceVariant)
                }
            } else {
                IconButton(onClick = { tab.session.reload() }) {
                    Icon(Icons.Default.Refresh, "Reload", Modifier.size(20.dp), colors.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RowScope.AddressField(url: String, onLeave: () -> Unit, onGo: (String) -> Unit) {
    var typed by remember { mutableStateOf(TextFieldValue(url, TextRange(0, url.length))) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    // Tells the keyboard not to learn from what is typed here.
    InterceptPlatformTextInput({ request, next ->
        next.startInputMethod(PlatformTextInputMethodRequest { info ->
            request.createInputConnection(info).also {
                info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
        })
    }) {
        BasicTextField(
            value = typed,
            onValueChange = { typed = it },
            modifier = Modifier.weight(1f).padding(start = 18.dp).focusRequester(focus).onFocusChanged {
                if (focused && !it.isFocused) onLeave()
                focused = it.isFocused
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onGo(typed.text) }),
            decorationBox = { field ->
                if (typed.text.isEmpty()) {
                    Text(
                        "Search or enter address",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                field()
            },
        )
    }
    if (typed.text.isNotEmpty()) {
        IconButton(onClick = { typed = TextFieldValue() }) {
            Icon(Icons.Default.Close, "Clear the address", Modifier.size(20.dp))
        }
    }
}

/** The site an address belongs to, such as "en.wikipedia.org"; blank for the app's own pages. */
internal fun hostOf(url: String): String {
    if (url.isBlank() || url.startsWith("data:")) return ""
    val address = Uri.parse(url)
    val host = address.host?.removePrefix("www.")?.ifBlank { null } ?: return url
    return if (address.port == -1) host else "$host:${address.port}"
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
