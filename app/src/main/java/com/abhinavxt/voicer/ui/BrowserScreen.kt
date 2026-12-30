package com.abhinavxt.voicer.ui

import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.abhinavxt.voicer.R
import com.abhinavxt.voicer.backup.Backup
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.Browser
import com.abhinavxt.voicer.browser.Dns
import com.abhinavxt.voicer.browser.PageConnection.From
import com.abhinavxt.voicer.browser.SelectionMenu
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.browser.Tip
import com.abhinavxt.voicer.browser.Uploads
import com.abhinavxt.voicer.browser.suggestionsFor
import com.abhinavxt.voicer.copiedText
import com.abhinavxt.voicer.document.DocumentReader
import com.abhinavxt.voicer.gesture.GestureAction
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.tts.AudioSaver
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.SpeechStatus
import com.abhinavxt.voicer.tts.VoiceStore
import com.abhinavxt.voicer.tts.Words
import com.abhinavxt.voicer.ui.theme.Marker
import com.abhinavxt.voicer.ui.theme.SavedLook
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(
    browser: Browser,
    player: SpeechPlayer,
    voices: VoiceStore,
    words: Words,
    saver: AudioSaver,
    gestures: Gestures,
    saved: SavedLook,
    selection: SelectionMenu,
    onListen: (From) -> Unit,
    appLock: Boolean,
    onAppLock: () -> Unit,
    backup: Backup,
) {
    val tab = browser.current
    val speech by player.state.collectAsState()
    val saving by saver.progress.collectAsState()
    var showTabs by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var showRemembered by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showGestures by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showDns by remember { mutableStateOf(false) }
    var showClearAfter by remember { mutableStateOf(false) }
    var showPlayer by remember { mutableStateOf(false) }
    /** The tab whose site is told about. */
    var site by remember { mutableStateOf<Tab?>(null) }
    var showWords by remember { mutableStateOf(false) }
    var showReading by remember { mutableStateOf(false) }
    var showBackup by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    /** The tab to look for words in, and to translate. */
    var finding by remember { mutableStateOf<Tab?>(null) }
    var translating by remember { mutableStateOf<Tab?>(null) }
    var drawn by remember { mutableStateOf(emptyList<Stroke>()) }
    var editing by remember { mutableStateOf(false) }
    /** What was pasted, to be looked at before it is sent anywhere. */
    var pasted by remember { mutableStateOf<String?>(null) }
    /** What has been typed since the address was opened. */
    var typed by remember { mutableStateOf("") }
    /** The tab that a swipe along a bar has got to. */
    var aimed by remember { mutableStateOf<Tab?>(null) }
    var greeted by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Asking?>(null) }
    val scope = rememberCoroutineScope()
    val fullScreen = tab?.fullScreen == true
    // Tablets, and phones on their side, have room for everything in one row at the top.
    val wide = LocalWindowInfo.current.containerDpSize.width >= 600.dp
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Nothing is lost that was not going to be, unless sites are remembered.
    val onClear = { if (browser.keepsSomething) asking = Asking.ClearAll else browser.clearEverything() }
    val context = LocalContext.current
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) browser.openFile(Uploads.nameOf(context, file)) {
            context.contentResolver.openInputStream(file) ?: throw IOException()
        }
    }

    // Cleared from outside the app.
    LaunchedEffect(browser.askToForget) {
        if (!browser.askToForget) return@LaunchedEffect
        asking = Asking.ClearAll
        browser.asked()
    }

    HideSystemBars(fullScreen)
    BackHandler(enabled = browser.canGoBack) { browser.back() }
    BackHandler(enabled = editing) { editing = false }
    BackHandler(enabled = finding != null) { finding = null }
    // What is looked for is on that page.
    LaunchedEffect(tab, tab?.url, tab?.document) { finding = null }
    LaunchedEffect(editing) { typed = "" }

    var pageView by remember { mutableStateOf<PageView?>(null) }
    /** For the list of tabs, before another takes this one's place. */
    fun takePicture() {
        if (tab != null && !tab.loading && tab.document == null) pageView?.picture { if (!tab.loading) tab.preview = it }
    }
    // Tabs also change without a warning, so there is one of each page soon after it is there.
    LaunchedEffect(tab, tab?.loading, tab?.url, pageView) {
        delay(PAINTED)
        takePicture()
    }
    val onRemember: (Tab) -> Unit = { of ->
        val known = browser.rememberedSite(of)
        if (known != null) asking = Asking.Remember(known.name, known.keeps)
        else scope.launch { browser.siteName(of)?.let { asking = Asking.Remember(it, null) } }
    }

    val canListen = tab != null && (tab.page != null || tab.document != null || tab.pdf) && !speech.active
    val actions: @Composable RowScope.() -> Unit = {
        Actions(
            browser, tab,
            // While something is read, the button would lose the listener's place. Stop comes first.
            canListen = canListen,
            speed = if (speech.active) speech.speed else null,
            onListen = onListen,
            onTabs = { takePicture(); showTabs = true },
            onVoice = { showVoice = true },
        ) {
            Menu(
                browser, tab, canListen, saving != null,
                onListen = onListen,
                onOpenFile = { openFile.launch(DocumentReader.TYPES) },
                onQueue = { showQueue = true },
                onRecord = {
                    if (saving != null) saver.cancel()
                    else tab?.let { browser.text(it) { text -> browser.recording = text } }
                },
                onFind = { finding = tab },
                onTranslate = { translating = tab },
                onRemember = { tab?.let(onRemember) },
                onSettings = { takePicture(); showSettings = true },
                onClear = onClear,
            )
        }
    }

    fun perform(action: GestureAction) {
        when (action) {
            GestureAction.PREVIOUS_TAB -> browser.step(-1)
            GestureAction.NEXT_TAB -> browser.step(1)
            GestureAction.CLOSE_TAB -> tab?.let { browser.close(it, undo = true) }
            GestureAction.NEW_TAB -> browser.newTab()
            GestureAction.SHOW_TABS -> { takePicture(); showTabs = true }
            GestureAction.BACK -> browser.back()
            GestureAction.FORWARD -> tab?.session?.goForward()
            GestureAction.RELOAD -> tab?.session?.reload()
            GestureAction.TOP -> tab?.session?.panZoomController?.scrollToTop()
            GestureAction.BOTTOM -> tab?.session?.panZoomController?.scrollToBottom()
            GestureAction.LISTEN -> when {
                speech.status == SpeechStatus.PAUSED -> player.resume()
                speech.active -> player.pause()
                canListen -> onListen(From.SCREEN)
            }
        }
    }

    val haptics = LocalHapticFeedback.current
    val swiping = Modifier.swipeThrough(
        // While typing, a finger there moves the cursor.
        things = { if (editing || finding != null) emptyList() else browser.tabs },
        current = { browser.current },
        onAim = {
            if (it != null && aimed == null) takePicture()
            if (it != null && aimed != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            aimed = it
        },
        onChosen = { if (it in browser.tabs) browser.select(it) },
    )

    val document = tab?.document
    val onPage = tab != null && tab.url.isNotBlank() && document == null
    val overlap = (onPage || document != null) && browser.settings.hideBars
    val hider = remember { BarHider() }
    // The player's buttons, and what is typed, must stay at hand. So must everything for those who find it by touch.
    val stay = !overlap || editing || finding != null || typing || speech.active || saving != null || browser.opening
    LaunchedEffect(tab, tab?.loading, document, stay) { hider.show() }
    val access = remember { context.getSystemService(AccessibilityManager::class.java) }
    LaunchedEffect(tab, stay) {
        if (tab == null || stay) return@LaunchedEffect
        snapshotFlow { tab.scrollY }.collect {
            hider.scrolled(it, pageView?.movedByHand == true && !tab.loading && !access.isTouchExplorationEnabled)
        }
    }
    /** From 0, in place, to 1, gone. */
    val gone = remember { Animatable(0f) }
    // Not under the finger: the page moves with them, which would look to it like a finger that moves back.
    LaunchedEffect(hider.hidden, pageView?.touched) {
        if (pageView?.touched != true) gone.animateTo(if (hider.hidden) 1f else 0f, tween(180))
    }
    var barHeights by remember { mutableStateOf(IntSize.Zero) }
    var pull by remember { mutableFloatStateOf(0f) }

    val atBottom = browser.settings.addressAtBottom
    val address: @Composable () -> Unit = {
        Surface {
            Row(
                swiping.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val searched = finding
                if (searched != null) FindBar(searched.session.finder, Modifier.weight(1f)) { finding = null }
                else AddressBar(
                    tab, editing, pasted,
                    onEditing = {
                        editing = it
                        pasted = null
                    },
                    onPaste = {
                        copiedText(context, { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }) {
                            Address.link(it) != null
                        }?.let { text ->
                            val link = Address.link(text)
                            if (link != null) browser.load(link)
                            else {
                                pasted = text.trim().replace(Regex("\\s+"), " ")
                                editing = true
                            }
                        }
                    },
                    onStep = if (browser.tabs.size > 1) browser::step else null,
                    onSite = { site = tab },
                    onTyped = { typed = it },
                    Modifier.weight(1f),
                ) { wanted ->
                    Address.resolve(wanted, browser.settings.searchAddress)?.let { browser.load(it) }
                }
                if (wide) actions()
            }
        }
    }
    val suggested = if (!editing) emptyList() else remember(typed, browser.tabs.size, browser.settings.suggestRemembered) {
        suggestionsFor(typed, browser.tabs, tab, if (browser.settings.suggestRemembered) browser.remembered.all else emptyList())
    }
    /** What a swipe has got to, or typing may be meant for. It comes up at the address. */
    val besideAddress: @Composable () -> Unit = {
        if (suggested.isNotEmpty()) SuggestionList(suggested, {
            editing = false
            if (it.tab == null) browser.load(it.url) else if (it.tab in browser.tabs) browser.select(it.tab)
        })
        aimed?.let { TabStrip(browser.tabs, it) }
    }

    val calm = tab != null && !fullScreen && !showSettings && !editing && finding == null && !typing && browser.closed == null
    val tip = tipFor(browser.settings, calm) {
        when (it) {
            Tip.SWIPE_TABS -> browser.tabs.size > 1
            Tip.PLAYER -> speech.ready
            Tip.HOLD_BACK -> tab?.behind.orEmpty().size > 1
            Tip.HOLD_LINK -> onPage && tab.page != null && tab.canGoBack
            // Once there is a page to look at.
            Tip.HOLD_ADDRESS -> onPage && tab.page != null
        }
    }

    if (showSettings) {
        val settings = browser.settings
        val groups = listOf(
            OptionGroup("Privacy", listOfNotNull(
                Option("Block ads", "And trackers, by a list inside the app. Reload open pages after a change", "advertisements tracking", settings.blockAds) {
                    browser.blocker.set(!settings.blockAds)
                },
                Option("Close all tabs when you are away", settings.clearAfter.label, "automatic clear minutes background cookies") { showClearAfter = true },
                Option("App lock", "Asks for the phone's fingerprint, face or PIN", "password security", appLock, onAppLock),
                Option("Look up sites with", if (settings.dns == Dns.PHONE) "The phone's DNS" else settings.dns.label, "encrypted dns server quad9 mullvad cloudflare") {
                    showDns = true
                },
                Option("Remembered sites", "${browser.remembered.all.size} kept, encrypted", "sign-in login cookies forget") { showRemembered = true }
                    .takeIf { browser.remembered.all.isNotEmpty() },
            )),
            OptionGroup("Browsing", listOf(
                Option("Search with", settings.search.label, "engine duckduckgo startpage brave google searxng") { showSearch = true },
                Option("Address bar at the bottom", "Within reach of the thumb, above the buttons", "position toolbar", settings.addressAtBottom) {
                    settings.addressAtBottom(!settings.addressAtBottom)
                },
                Option("Hide the bars", "While a page is scrolled down. Scroll up a little to have them back", "full screen toolbar", settings.hideBars) {
                    settings.hideBars(!settings.hideBars)
                },
                Option("Pull down to reload", "From the top of a page", "refresh swipe", settings.pullToReload) {
                    settings.pullToReload(!settings.pullToReload)
                },
                Option("Suggest remembered sites", "While you type an address. Whoever looks on can see them too", "autocomplete", settings.suggestRemembered) {
                    settings.suggestRemembered(!settings.suggestRemembered)
                },
                Option("Gestures", if (gestures.on) "On" else "Off", "draw strokes swipe") { showGestures = true },
            )),
            OptionGroup("Reading aloud", listOf(
                Option("Voice", "Speed, pitch, and voices to download", "kokoro kitten piper google dialogue online highlight") { showVoice = true },
                Option("What is read", "Links, citations, code, pictures and tables. What headphone buttons do", "skip") { showReading = true },
                Option("How words are said", "Teach it names and abbreviations", "pronunciation dictionary") { showWords = true },
                Option("Go on to the next page", "At the end, opens and reads the next page or chapter of the same site", "automatic", settings.goOn) {
                    settings.goOn(!settings.goOn)
                },
            )),
            OptionGroup("Look and backup", listOf(
                Option("Theme", saved.look.theme.label, "dark light colour color accent amoled night") { showTheme = true },
                Option("Backup", "One encrypted file to take to another phone, or to restore", "export import move") { showBackup = true },
                Option("Show the tips again", "Each is shown once", "help hints") {
                    settings.showTipsAgain()
                    Toast.makeText(context, "They come up again as you browse", Toast.LENGTH_LONG).show()
                },
            )),
        )
        SettingsScreen(groups) { showSettings = false }
    } else Surface(Modifier.fillMaxSize()) {
        BetweenBars(
            overlap, { gone.value }, { top, bottom -> barHeights = IntSize(top, bottom) },
            modifier = if (fullScreen) Modifier else Modifier.systemBarsPadding().imePadding(),
            top = {
                if (!fullScreen && !atBottom) address()
            },
            bottom = {
                if (!fullScreen) Surface {
                    Column {
                        // Not animated: the page would be laid out again for every frame.
                        saving?.let { SavingBar(it, saver::cancel) }
                        if (speech.active) {
                            val reading = browser.readingTab
                            PlayerBar(
                                speech, player,
                                // Only from another page: on this one there is nowhere to go.
                                onOpenPage = reading?.takeIf { it !== tab }?.let { { browser.select(it) } },
                                onExpand = { showPlayer = true },
                            )
                        }
                        if (atBottom) address()
                        // Typing needs the room more.
                        if (!wide && !typing) {
                            Row(
                                swiping.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                content = actions,
                            )
                        }
                    }
                }
            },
            belowTop = {
                Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
                    if (browser.opening) LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
                    else if (!fullScreen && tab?.loading == true && document == null) {
                        LinearProgressIndicator(
                            progress = { tab.progress / 100f }, Modifier.fillMaxWidth().height(3.dp),
                            strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {},
                        )
                    }
                    if (pull > 0f) PullHint(pull)
                    if (!atBottom) besideAddress()
                }
            },
            aboveBottom = {
                if (!fullScreen) Column {
                    val closed = browser.closed
                    if (closed != null) UndoBar(closed.tab, browser::undoClose, Modifier.padding(12.dp))
                    else if (tip.value != null && calm) Notice(tip.value!!.text, "Got it", { tip.value = null }, Modifier.padding(12.dp))
                    if (atBottom) besideAddress()
                }
            },
        ) {
            Box(
                Modifier.fillMaxSize().strokes(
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
                ).pullDown(
                    canPull = {
                        onPage && browser.settings.pullToReload && !fullScreen && !selection.showing && !tab.loading &&
                            pageView?.canPull == true
                    },
                    onPull = { pull = it },
                    onDone = { enough ->
                        pull = 0f
                        if (enough) tab?.session?.reload()
                    },
                )
            ) {
                if (document != null) {
                    ReaderView(
                        document, browser.settings, if (overlap) barHeights else IntSize.Zero, { gone.value },
                        onScroll = { if (!stay) hider.scrolled(it, !access.isTouchExplorationEnabled) },
                    ) { block, offset ->
                        // Tapping a sentence goes on from there, if this is what is being read.
                        if (browser.readingTab === tab) player.goTo(block, offset)
                    }
                } else if (tab == null || tab.url.isBlank()) {
                    StartPage(
                        greeted, { greeted = true },
                        onSearch = { pasted = null; editing = true }, onVoice = { showVoice = true },
                    )
                } else {
                    Page(tab, selection, if (overlap) barHeights else IntSize.Zero, { gone.value }) { pageView = it }
                }
                gestures.all[drawn]?.let { GestureHint(drawn, it, Modifier.align(Alignment.Center)) }
            }
        }
    }

    if (showTabs) {
        TabsSheet(
            browser.tabs, browser.current, browser.readingTab.takeIf { speech.active }, browser.closed?.tab,
            onOpen = browser::select, onCloseTab = { browser.close(it, undo = true) }, onUndo = browser::undoClose,
            onNew = { browser.newTab() }, onClear = onClear, onClose = { showTabs = false },
        )
    }
    if (showRemembered) {
        RememberedSheet(
            browser.remembered.all, onOpen = { showRemembered = false; showSettings = false; browser.load(it) },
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
    if (showSearch) SearchSheet(browser.settings) { showSearch = false }
    if (showDns) DnsSheet(browser.settings, browser::applyDns) { showDns = false }
    if (showClearAfter) ClearAfterSheet(browser.settings) { showClearAfter = false }
    if (showPlayer && speech.active) {
        PlayerSheet(speech, player, onVoice = { showVoice = true }, onNext = browser::skipToNext) { showPlayer = false }
    }
    // Not to come up by itself with the next page that is read.
    LaunchedEffect(speech.active) { if (!speech.active) showPlayer = false }
    site?.let { of ->
        var stopped by remember(of.page) { mutableStateOf<Int?>(null) }
        LaunchedEffect(of.page) { of.page?.stopped { urls -> stopped = urls?.let { (it + of.stopped).size } } }
        SiteSheet(
            hostOf(of.url),
            secure = if (of.secure) true else if (of.loading || of.progress == 0) null else false,
            stopped = stopped,
            adsAllowed = browser.adsAllowed(of).takeIf { browser.settings.blockAds },
            remembered = browser.rememberedSite(of) != null,
            onAllowAds = { browser.allowAds(of, it) }, onRemember = { onRemember(of) }, onClear = { browser.clearSite(of) },
            onClose = { site = null },
        )
    }
    if (showReading) ReadingSheet(player.settings, player::setReading) { showReading = false }
    if (showBackup) BackupSheet(backup) { showBackup = false }
    if (showWords) WordsSheet(words.all, words::set, words::remove) { showWords = false }
    if (showQueue) {
        QueueSheet(
            browser.queue.all, onPlay = { showQueue = false; browser.play(it) },
            onUp = browser.queue::moveUp, onRemove = browser.queue::remove, onClose = { showQueue = false },
        )
    }
    browser.download?.let { DownloadDialog(it, browser::saveDownload, browser::readDownload, browser::discardDownload) }
    browser.heldLink?.let { link ->
        LinkDialog(
            link, onOpen = { browser.newTab(link.url) }, onBehind = { browser.openBehind(link.url) }, onQueue = { browser.queueUp(link.title, link.url) },
            onClose = { browser.heldLink = null },
        )
    }
    translating?.let { TranslateDialog(browser, it) { translating = null } }
    browser.recording?.let { RecordDialog(it, player, saver) { browser.recording = null } }
}

/** Something that can now be of use and was not said yet; one at a time, and not soon after another. */
@Composable
private fun tipFor(settings: BrowseSettings, calm: Boolean, useful: (Tip) -> Boolean): MutableState<Tip?> {
    val shown = remember { mutableStateOf<Tip?>(null) }
    var last by remember { mutableLongStateOf(-TIPS_APART) }
    val next = if (!calm || shown.value != null) null else Tip.entries.firstOrNull { it !in settings.tipsSeen && useful(it) }
    LaunchedEffect(next) {
        if (next == null) return@LaunchedEffect
        delay((last + TIPS_APART - SystemClock.elapsedRealtime()).coerceAtLeast(1_500))
        last = SystemClock.elapsedRealtime()
        settings.seen(next)
        shown.value = next
    }
    val access = LocalAccessibilityManager.current
    LaunchedEffect(shown.value) {
        if (shown.value == null) return@LaunchedEffect
        delay(access?.calculateRecommendedTimeoutMillis(TIP_STAYS, containsText = true, containsControls = true) ?: TIP_STAYS)
        shown.value = null
    }
    return shown
}

private const val TIPS_APART = 60_000L
private const val TIP_STAYS = 8_000L
/** For a page to be drawn once it has loaded. */
private const val PAINTED = 800L

/** [bars] are the heights of what lies on the page, if anything does, and [gone] how far that is out of the way. */
@Composable
private fun Page(tab: Tab, selection: SelectionMenu, bars: IntSize, gone: () -> Float, onView: (PageView?) -> Unit) {
    val background = MaterialTheme.colorScheme.background.toArgb()
    var shown by remember { mutableStateOf<PageView?>(null) }
    val height = bars.width + bars.height
    LaunchedEffect(shown, height, tab) {
        val view = shown ?: return@LaunchedEffect
        // Keeps what the page fastens to the bottom of the screen above the bar.
        snapshotFlow { (height * gone()).roundToInt() }.collect { view.setVerticalClipping(-it) }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize().offset { IntOffset(0, (bars.width * (1 - gone())).roundToInt()) },
        // Until a page draws, it would be a white flash in the dark theme.
        factory = { context ->
            PageView(context).apply {
                coverUntilFirstPaint(background)
                shown = this
                onView(this)
            }
        },
        update = { view ->
            if (view.session !== tab.session) {
                view.releaseSession()
                tab.session.selectionActionDelegate = selection
                view.setSession(tab.session)
            }
            view.setDynamicToolbarMaxHeight(height)
        },
        // The tab lives on; only its view goes.
        onRelease = {
            onView(null)
            it.releaseSession()
        },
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
    menu: @Composable () -> Unit,
) {
    HistoryButton(
        Icons.AutoMirrored.Filled.ArrowBack, "Back", browser.canGoBack, tab?.behind.orEmpty(),
        browser::lookUpHistory, { browser.back() }, browser::goTo,
    )
    HistoryButton(
        Icons.AutoMirrored.Filled.ArrowForward, "Forward", tab?.canGoForward == true, tab?.ahead.orEmpty(),
        browser::lookUpHistory, { tab?.session?.goForward() }, browser::goTo,
    )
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
    Box(
        Modifier.size(48.dp).clip(CircleShape).combinedClickable(
            role = Role.Button, onLongClickLabel = "New tab", onLongClick = { browser.newTab() }, onClick = onTabs,
        ),
        contentAlignment = Alignment.Center,
    ) {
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
    menu()
}

/**
 * Shows which site this is; tapped, it becomes a field with the whole address, or with what was [pasted]. Held down,
 * it offers to paste and to give the link away.
 */
@Composable
internal fun AddressBar(
    tab: Tab?,
    editing: Boolean,
    pasted: String?,
    onEditing: (Boolean) -> Unit,
    onPaste: () -> Unit,
    /** Goes to the next tab, or by -1 to the one before, for those who cannot swipe. */
    onStep: ((Int) -> Unit)?,
    /** To what is known of the site. */
    onSite: () -> Unit,
    /** Told what is typed, but not of the address that stands there at first. */
    onTyped: (String) -> Unit,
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
            val address = tab?.url.orEmpty().takeUnless { it.startsWith("data:") }.orEmpty()
            AddressField(address, pasted, onTyped, { onEditing(false) }) {
                onEditing(false)
                onGo(it)
            }
            return@Row
        }
        val host = hostOf(tab?.url.orEmpty())
        var held by remember { mutableStateOf(false) }
        if (host.isNotEmpty()) IconButton(onSite) {
            when {
                tab?.secure == true -> Icon(Icons.Default.Lock, "Secure. About this site", Modifier.size(18.dp), colors.onSurfaceVariant)
                // Known only once the page has answered.
                tab?.loading == false && tab.progress > 0 ->
                    Icon(Icons.Default.Warning, "Not secure. About this site", Modifier.size(18.dp), colors.error)
                else -> Icon(Icons.Default.Info, "About this site", Modifier.size(18.dp), colors.onSurfaceVariant)
            }
        }
        AddressMenu(held, tab?.url.orEmpty(), onPaste) { held = false }
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .combinedClickable(
                    onClickLabel = "Edit the address", onLongClickLabel = "Paste, copy or share",
                    onLongClick = { held = true },
                ) { onEditing(true) }
                .semantics {
                    if (onStep != null) customActions = listOf(
                        CustomAccessibilityAction("Next tab") { onStep(1); true },
                        CustomAccessibilityAction("Previous tab") { onStep(-1); true },
                    )
                }
                .padding(start = if (host.isEmpty()) 16.dp else 0.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (host.isEmpty()) Icon(Icons.Default.Search, null, Modifier.size(20.dp), colors.onSurfaceVariant)
            else if (tab?.secure == false && !tab.loading && tab.progress > 0) {
                Text("Not secure", style = MaterialTheme.typography.labelMedium, color = colors.error)
            }
            Text(
                host.ifEmpty { tab?.document?.title ?: "Search or enter address" },
                maxLines = 1,
                // The end of a host name tells whose site it is.
                overflow = TextOverflow.StartEllipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = if (host.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
            )
        }
        if (tab != null && tab.url.isNotBlank() && tab.document == null) {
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

@Composable
private fun AddressMenu(open: Boolean, url: String, onPaste: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    DropdownMenu(open, onClose) {
        @Composable
        fun item(text: String, action: () -> Unit) = DropdownMenuItem(
            { Text(text, style = MaterialTheme.typography.bodyLarge) }, { onClose(); action() },
        )
        // Always there: whether anything is copied is not looked up before it is asked for.
        item("Paste and go", onPaste)
        if (url.startsWith("http")) {
            item("Copy link") { copyLink(context, url) }
            item("Share link") { shareLink(context, url) }
        }
    }
}

/** Tells the keyboard not to learn from what is typed in [content]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PrivateTyping(content: @Composable () -> Unit) = InterceptPlatformTextInput({ request, next ->
    next.startInputMethod(PlatformTextInputMethodRequest { info ->
        request.createInputConnection(info).also {
            info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
    })
}, content)

@Composable
private fun RowScope.AddressField(url: String, pasted: String?, onTyped: (String) -> Unit, onLeave: () -> Unit, onGo: (String) -> Unit) {
    var typed by remember {
        mutableStateOf(
            // An address is there to be typed over; what was pasted, to be sent or changed.
            if (pasted != null) TextFieldValue(pasted, TextRange(pasted.length)) else TextFieldValue(url, TextRange(0, url.length))
        )
    }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    PrivateTyping {
        BasicTextField(
            value = typed,
            onValueChange = {
                if (it.text != typed.text) onTyped(it.text)
                typed = it
            },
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
        IconButton(onClick = { typed = TextFieldValue(); onTyped("") }) {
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
