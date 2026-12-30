package com.abhinavxt.voicer.browser

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityManager
import android.webkit.URLUtil
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhinavxt.voicer.document.DocumentReader
import com.abhinavxt.voicer.document.OpenDocument
import com.abhinavxt.voicer.document.UnreadableFile
import com.abhinavxt.voicer.tts.PageLink
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.ReadingSite
import com.abhinavxt.voicer.tts.SiteVoice
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.Words
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.TranslationsController.RuntimeTranslation
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What a page offers to save. [size] is in bytes, if known. */
class Download(val name: String, val type: String, val size: Long?, val body: InputStream)

class HeldLink(val url: String, val title: String)

/** Waits for Gecko's answer. */
private suspend fun <T> GeckoResult<T>.await(): T? = suspendCancellableCoroutine { waiting ->
    accept({ waiting.resume(it) }, { waiting.resumeWithException(it ?: IOException("No answer")) })
}

/**
 * The tabs and the engine behind them. Every tab is a Gecko private session: cookies, cache and site storage
 * stay in memory (see [MemoryOnly]) and go when the last one closes. Only for [remembered] sites is a copy kept,
 * encrypted, and put back when tabs are next opened. Main thread only.
 */
class Browser(
    private val context: Context,
    private val player: SpeechPlayer,
    val remembered: RememberedSites,
    private val words: Words,
    val settings: BrowseSettings,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {

    init {
        MemoryOnly.removeLeftovers(context)
        Uploads.delete(context)
    }

    private val runtime = GeckoRuntime.create(
        context,
        GeckoRuntimeSettings.Builder()
            .configFilePath(MemoryOnly.configFile(context))
            .remoteDebuggingEnabled(false)
            .aboutConfigEnabled(false)
            .loginAutofillEnabled(false)
            .contentBlocking(
                ContentBlocking.Settings.Builder()
                    .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                    .cookieBehaviorPrivateMode(
                        ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                    )
                    .build()
            )
            .build()
    )

    init {
        applyDns()
    }

    /** Asks the chosen server, over an encrypted connection, where sites are; or, if there is none, the phone. */
    fun applyDns() {
        val server = settings.dnsAddress
        if (server != null) runtime.settings.setTrustedRecursiveResolverUri(server)
        // "Only": were the phone's asked when the server fails, everybody on the way would see what for.
        runtime.settings.setTrustedRecursiveResolverMode(
            if (server != null) GeckoRuntimeSettings.TRR_MODE_ONLY else GeckoRuntimeSettings.TRR_MODE_OFF
        )
    }

    /** Which of their looks pages should show, if they have two. Null goes by the phone. */
    fun preferDark(dark: Boolean?) {
        runtime.settings.preferredColorScheme = when (dark) {
            null -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
            true -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            false -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        }
    }

    private val main = Handler(Looper.getMainLooper())

    val tabs = mutableStateListOf<Tab>()
    var current by mutableStateOf<Tab?>(null)
        private set

    /** Draws the prompts pages ask for; set while the window exists. */
    var prompts: GeckoSession.PromptDelegate? = null
        set(value) {
            field = value
            tabs.forEach { it.session.promptDelegate = value }
        }

    /** The page being read, to find the way back to it. */
    private var reading: PageLink? = null
    /** What has been read since the listener last chose a page, so that pages leading to each other end at some point. */
    private val trail = mutableSetOf<String>()
    private var awaited: Awaited? = null
    /** The tab that pages from the queue are opened in. */
    private var queueTab: Tab? = null
    val queue = ReadingQueue()

    /** A page on its way that is to be read aloud once it is there. */
    private class Awaited(val tab: Tab, val token: Int, val asReader: Boolean, val patience: Job)

    init {
        player.afterwards = ::goOn
        player.site = { pageOf(reading)?.let { siteVoice(it.url) } }
    }

    val blocker = Blocker(settings)

    /** A file is being opened. */
    var opening by mutableStateOf(false)
        private set
    /** What a page offers to save, until the user has decided. */
    var download by mutableStateOf<Download?>(null)
        private set
    /** A text to be made into an audio file. Here, as the screen is taken down when the app lock closes. */
    var recording by mutableStateOf<PageText?>(null)
    /** A link that was held down. */
    var heldLink by mutableStateOf<HeldLink?>(null)

    private var nextId = 1
    private var reader: WebExtension? = null

    /**
     * Pages wait for the page script, which only enters documents that load after it is installed, and for the
     * remembered sites' data, which they may look for at once.
     */
    private var ready = false
    private val installed = CompletableDeferred<Unit>()
    private val keeper = SiteKeeper(remembered, scope)
    private var beginning: Job? = null
    /** Data of an ended session on its way out: a new one's must not go with it. */
    private var clearing: CompletableDeferred<Unit>? = null
    private val pending = mutableMapOf<Tab, String>()

    init {
        val extensions = runtime.webExtensionController
        extensions.ensureBuiltIn("resource://android/assets/reader/", "reader@voicer")
            .then { extensions.setAllowedInPrivateBrowsing(it!!, true) }
            .accept(
                { extension ->
                    reader = extension
                    extension!!.setMessageDelegate(keeper, "remember")
                    extension.setMessageDelegate(blocker, "block")
                    tabs.forEach(::listen)
                    installed.complete(Unit)
                },
                {
                    notify("Reading aloud is unavailable: the page reader did not start")
                    installed.complete(Unit)
                }
            )
    }

    /** The first tab has opened a private session. */
    private fun beginSession() {
        beginning = scope.launch {
            installed.await()
            withTimeoutOrNull(5_000) { clearing?.await() }
            if (reader != null) keeper.begin()
            openPending()
        }
    }

    /** The last tab is about to close, and the session with it. */
    private fun endSession() {
        beginning?.cancel()
        keeper.end()
        ready = false
    }

    private fun openPending() {
        ready = true
        val waiting = pending.toMap()
        pending.clear()
        waiting.forEach { (tab, url) -> tab.session.loadUri(url) }
    }

    // Tabs

    fun newTab(url: String? = null): Tab {
        val tab = openTab()
        select(tab)
        if (url != null) load(url, tab)
        return tab
    }

    private fun openTab(): Tab {
        val tab = createTab(null)
        tab.session.open(runtime)
        if (tabs.size == 1) beginSession()
        return tab
    }

    private fun createTab(openedBy: Tab?): Tab {
        val session = GeckoSession(
            GeckoSessionSettings.Builder()
                .usePrivateMode(true)
                .useTrackingProtection(true)
                .suspendMediaWhenInactive(true)
                .build()
        )
        val tab = Tab(nextId++, session, openedBy)
        session.contentDelegate = Content(tab)
        session.navigationDelegate = Navigation(tab)
        session.progressDelegate = Progress(tab)
        session.promptDelegate = prompts
        session.historyDelegate = object : GeckoSession.HistoryDelegate {
            override fun onHistoryStateChange(session: GeckoSession, historyList: GeckoSession.HistoryDelegate.HistoryList) {
                val at = historyList.currentIndex
                val pages = historyList.mapIndexed { i, page -> Visited(i, page.uri, page.title) }
                tab.behind = pages.take(at.coerceAtLeast(0)).asReversed()
                tab.ahead = pages.drop(at + 1)
            }
        }
        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                if (event.isBlocking && event.antiTrackingCategory != ContentBlocking.AntiTracking.NONE) tab.stopped += event.uri
            }
        }
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                tab.scrollY = scrollY
            }
        }
        session.translationsSessionDelegate = object : TranslationsController.SessionTranslation.Delegate {
            override fun onTranslationStateChange(
                session: GeckoSession, state: TranslationsController.SessionTranslation.TranslationState?,
            ) {
                tab.translated = state?.requestedTranslationPair != null && state.error == null
            }
        }
        listen(tab)
        val at = openedBy?.let { tabs.indexOf(it) + 1 }?.takeIf { it > 0 } ?: tabs.size
        tabs.add(at, tab)
        return tab
    }

    fun select(tab: Tab) {
        if (tab === current) return
        current?.session?.setActive(false)
        current = tab
        if (tab.session.isOpen) tab.session.setActive(true)
    }

    /** A tab that is closed for the user, but not yet for good. [url] is what it had still to load. */
    class ClosedTab(val tab: Tab, internal val at: Int, internal val url: String?)

    private val closing = Undoable<ClosedTab>(scope, ::undoTime) { end(it.tab) }
    val closed: ClosedTab? get() = closing.waiting

    /**
     * Closing the page being read does not stop the reading: the player has its text. With [undo], the tab can be
     * had back for a few seconds. Not so the last one: the private session ends with it, at once.
     */
    fun close(tab: Tab, undo: Boolean = false) {
        val at = tabs.indexOf(tab)
        if (at < 0) return
        tabs.removeAt(at)
        val url = pending.remove(tab)
        val last = tabs.isEmpty()
        if (last) {
            closing.finishNow()
            endSession()
        }
        if (awaited?.tab === tab) giveUp("The page was closed before it could be read")
        if (tab === current) {
            current = null
            (tab.openedBy?.takeIf { it in tabs } ?: tabs.getOrNull(at) ?: tabs.lastOrNull())?.let(::select)
        }
        if (undo && !last) {
            // Out of sight, it must not be heard either, nor ask for anything.
            if (tab.session.isOpen) tab.session.setActive(false)
            tab.session.promptDelegate = null
            closing.hold(ClosedTab(tab, at, url))
        } else end(tab)
        if (last) wipe()
    }

    private fun end(tab: Tab) {
        tab.page?.onDisconnect()
        tab.session.close()
    }

    /** Puts the tab closed last back as it was, with all that was typed in it. */
    fun undoClose() {
        val back = closing.takeBack() ?: return
        tabs.add(back.at.coerceAtMost(tabs.size), back.tab)
        back.tab.session.promptDelegate = prompts
        listen(back.tab)
        select(back.tab)
        back.url?.let { load(it, back.tab) }
    }

    /** Longer for those who have told Android that they need more time. */
    private fun undoTime(): Long {
        if (Build.VERSION.SDK_INT < 29) return UNDO.toLong()
        return context.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(
            UNDO, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
        ).toLong()
    }

    fun load(url: String, tab: Tab? = current) {
        val target = tab ?: newTab()
        target.url = url
        target.document = null
        if (ready) target.session.loadUri(url) else pending[target] = url
    }

    /** Next to the current tab, which stays in front. Back leads from the new one to it. */
    fun openBehind(url: String) {
        val tab = createTab(current)
        tab.session.open(runtime)
        if (tabs.size == 1) beginSession()
        tab.session.setActive(false)
        load(url, tab)
        notify("Opened in the background")
    }

    /** Goes back, or closes a tab that a link opened. False if there is nowhere to go. */
    fun back(): Boolean {
        val tab = current ?: return false
        when {
            tab.fullScreen -> tab.session.exitFullScreen()
            hasPageBehind(tab) -> closeReader(tab)
            tab.canGoBack -> tab.session.goBack()
            tab.openedBy in tabs -> close(tab)
            else -> return false
        }
        return true
    }

    /** Gecko tells of a tab's history only every few seconds, unless it is asked. It stays in memory. */
    fun lookUpHistory() {
        current?.session?.takeIf { it.isOpen }?.flushSessionState()
    }

    /** Straight to a page of the current tab's history. */
    fun goTo(page: Visited) {
        val tab = current ?: return
        if (hasPageBehind(tab)) closeReader(tab)
        tab.session.gotoHistoryIndex(page.at)
    }

    val canGoBack: Boolean
        get() = current?.let { it.fullScreen || hasPageBehind(it) || it.canGoBack || it.openedBy in tabs } == true

    /** Ends the private session: speech, tabs, cookies, cache. Only the copy of remembered sites stays. */
    fun closeEverything() {
        player.stop()
        reading = null
        dropAwaited()
        trail.clear()
        queueTab = null
        queue.clear()
        discardDownload()
        heldLink = null
        recording = null
        opened++
        opening = false
        pending.clear()
        current = null
        closing.finishNow()
        endSession()
        val open = tabs.toList()
        tabs.clear()
        open.forEach(::end)
        wipe()
    }

    private fun wipe() {
        blocker.forget()
        scope.launch(Dispatchers.IO) { Uploads.delete(context) }
        val done = CompletableDeferred<Unit>().also { clearing = it }
        runtime.storageController.clearData(StorageController.ClearFlags.ALL)
            .accept({ done.complete(Unit) }, { done.complete(Unit) })
    }

    /** As [closeEverything], and forgets the remembered sites and the listener's words too. */
    fun clearEverything() {
        closeEverything()
        remembered.clear()
        words.clear()
    }

    /** Whether the listener, having cleared everything from outside the app, is still to be asked about what is kept. */
    var askToForget by mutableStateOf(false)
        private set

    /**
     * "Clear everything" from outside the app. The session ends at once. Remembered sites and words cannot be got
     * back, so they wait for an answer inside the app. [then] is told whether there is something to ask about.
     */
    fun clearFromOutside(then: (Boolean) -> Unit) {
        closeEverything()
        scope.launch {
            remembered.load()
            words.load()
            askToForget = keepsSomething
            if (!askToForget) notify("Everything is cleared")
            then(askToForget)
        }
    }

    fun asked() {
        askToForget = false
    }

    /** Whether [clearEverything] deletes more than closing Voicer would. */
    val keepsSomething get() = remembered.all.isNotEmpty() || words.all.isNotEmpty()

    // Remembered sites

    /** The name [tab]'s site would be remembered by; null if it has none. */
    suspend fun siteName(tab: Tab): String? = hostOf(tab.url)?.let { remembered.siteFor(it)?.name ?: keeper.siteOf(it) }

    fun rememberedSite(tab: Tab): RememberedSite? = hostOf(tab.url)?.let(remembered::siteFor)

    /** Remembers a site, or changes what is kept of it. */
    fun remember(name: String, keeps: Set<Keep>) {
        if (!keeper.active) return notify("This site cannot be remembered right now. Close all tabs and try again.")
        scope.launch { keeper.remember(name, keeps) }
        // Started anew, pages tell all they have, and not only what has changed since.
        eachPageOf(name) { it.dropPlace(); it.keepPlace(0) }
    }

    fun forget(name: String) {
        eachPageOf(name) { it.dropPlace() }
        scope.launch { keeper.forget(name) }
    }

    private fun eachPageOf(name: String, action: (PageConnection) -> Unit) = tabs
        .filter { hostOf(it.url)?.let(RememberedSite(name)::covers) == true }
        .forEach { it.page?.let(action) }

    private fun hostOf(url: String): String? =
        Uri.parse(url).takeIf { it.scheme == "http" || it.scheme == "https" }?.host?.lowercase()?.ifBlank { null }

    /** The tab [by] places after the current one, going round. */
    fun step(by: Int) {
        val at = tabs.indexOf(current ?: return)
        if (at >= 0) select(tabs[(at + by).mod(tabs.size)])
    }

    // Reading aloud

    /** The web page that something being read was taken from. */
    private fun pageOf(link: PageLink?): PageConnection? = (link as? OpenDocument)?.source as? PageConnection ?: link as? PageConnection

    private fun siteVoice(url: String): ReadingSite? {
        val site = hostOf(url)?.let(remembered::siteFor) ?: return null
        return object : ReadingSite {
            override val name = site.name
            override var voice: SiteVoice?
                get() = remembered.all.firstOrNull { it.name == name }?.voice
                set(value) = remembered.setVoice(name, value)
        }
    }

    private val describeImages get() = player.settings.reading.describeImages

    fun listen(from: PageConnection.From) {
        val tab = current ?: return
        dropAwaited()
        trail.clear()
        trail += withoutPart(tab.url)
        tab.document?.let { return read(it, from == PageConnection.From.TOP) }
        if (tab.pdf) return openPdf(tab) { read(it, fromTop = true) }
        val page = tab.page ?: return notify("Wait for the page to load")
        read(page, from)
    }

    private fun read(page: PageConnection, from: PageConnection.From) {
        val token = player.begin()
        setReading(page)
        page.extract(from, describeImages) { text ->
            if (text != null) player.play(token, text, page)
            else player.cancel(token, "The page closed before it could be read")
        }
    }

    private fun read(document: OpenDocument, fromTop: Boolean) {
        val token = player.begin()
        setReading(document)
        player.play(token, document.text(fromTop), document)
    }

    private fun setReading(link: PageLink) {
        // Android ends the processes of pages out of sight first; this one is needed for what comes next.
        readingTab?.session?.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
        reading = link
        readingTab?.session?.setPriorityHint(GeckoSession.PRIORITY_HIGH)
    }

    /** The tab still showing the page being read, if any. */
    val readingTab: Tab? get() = reading?.let { link -> tabs.firstOrNull { it.page === link || it.document === link } }

    /** Goes on to what comes after the page being read, without waiting for its end. */
    fun skipToNext() {
        if (!goOn()) notify("There is nothing after this page")
    }

    /** At the end of what is read: first what the listener has chosen, then the page that the last one leads to. */
    private fun goOn(): Boolean {
        queue.next()?.let {
            play(it)
            return true
        }
        if (!settings.goOn) return false
        val page = pageOf(reading) ?: return false
        val next = page.next?.takeIf { withoutPart(it) !in trail } ?: return false
        readWhenThere(next, readingTab, asReader = reading is OpenDocument)
        return true
    }

    /** Reads something from the queue at once. */
    fun play(item: Queued) {
        queue.remove(item)
        dropAwaited()
        trail.clear()
        val watching = watching()
        if (item.document != null) {
            val tab = tabs.firstOrNull { it.document === item.document } ?: openTab().also { show(item.document, it) }
            if (watching) select(tab)
            return read(item.document, fromTop = true)
        }
        val url = item.url ?: return
        val open = tabs.firstOrNull { it.url == url && it.page != null && it.document == null }
        val page = open?.page
        if (page != null) {
            if (watching) select(open)
            trail += withoutPart(url)
            return read(page, PageConnection.From.TOP)
        }
        // Its last page has been heard, so the tab can go on to this one.
        readWhenThere(url, queueTab?.takeIf { it in tabs && it === readingTab }, asReader = false)
        queueTab = awaited?.tab
    }

    /** Whether the listener follows on screen, and should go on seeing what is read. */
    private fun watching() = current == null || !player.state.value.active || current === readingTab

    private fun readWhenThere(url: String, into: Tab?, asReader: Boolean) {
        val watching = watching()
        dropAwaited()
        trail += withoutPart(url)
        val token = player.begin()
        val tab = into ?: openTab()
        if (watching) select(tab)
        tab.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        val patience = scope.launch {
            delay(PATIENCE)
            giveUp("The next page took too long to load")
        }
        awaited = Awaited(tab, token, asReader, patience)
        load(url, tab)
    }

    private fun arrived(page: PageConnection, wanted: Awaited) = page.extract(PageConnection.From.TOP, describeImages) { text ->
        // Without a text, the page has already been replaced by another, which will report too.
        if (awaited !== wanted || text == null) return@extract
        dropAwaited()
        val shown = if (wanted.asReader) reader(text, page).also { wanted.tab.document = it } else page
        setReading(shown)
        player.play(wanted.token, text, shown)
    }

    private fun giveUp(why: String) {
        val token = awaited?.token ?: return
        dropAwaited()
        player.cancel(token, why)
    }

    private fun dropAwaited() {
        awaited?.patience?.cancel()
        awaited = null
    }

    private fun withoutPart(url: String) = url.substringBefore('#')

    fun queueUp(tab: Tab) {
        val document = tab.document?.takeIf { it.source == null }
        added(if (document != null) queue.add(document) else queue.add(tab.title, tab.url))
    }

    fun queueUp(title: String, url: String) = added(queue.add(title, url))

    private fun added(new: Boolean) =
        notify(if (new) "Added to the listening queue" else "It is in the listening queue already")

    // Reading on its own, and files

    /** Shows only the text of [tab]'s page. If it is being read, that goes on there. */
    fun showReader(tab: Tab) {
        if (tab.pdf) return openPdf(tab)
        val page = tab.page ?: return notify("Wait for the page to load")
        val now = player.current().takeIf { reading === page }
        if (now != null) {
            val document = reader(now, page)
            tab.document = document
            setReading(document)
            return player.follow(document)
        }
        page.extract(PageConnection.From.SCREEN, describeImages) { text ->
            when {
                text == null || tab.page !== page -> Unit
                text.blocks.isEmpty() -> notify("There is no text on this page")
                else -> tab.document = reader(text, page)
            }
        }
    }

    private fun reader(text: PageText, page: PageConnection) =
        OpenDocument(text.title, text.language, text.blocks, page).apply {
            top = text.blocks.indexOfFirst { it.id == text.startBlock }.coerceAtLeast(0)
        }

    private fun hasPageBehind(tab: Tab) = tab.document != null && tab.url.isNotBlank()

    private fun closeReader(tab: Tab) {
        val document = tab.document ?: return
        tab.document = null
        val page = tab.page
        if (reading !== document || page == null || document.source !== page) return
        setReading(page)
        player.follow(page)
    }

    private fun show(document: OpenDocument, tab: Tab) {
        tab.title = document.title
        tab.document = document
    }

    /** Opens a file's text in a tab of its own. The file is read into memory and not kept. */
    fun openFile(name: String, open: () -> InputStream) = whenRead(name, open) { show(it, newTab()) }

    fun openText(text: String) {
        if (text.isBlank()) return notify("There is no text to read")
        show(OpenDocument(DocumentReader.shared(text)), newTab())
    }

    /** Reads out what was copied: the page, if it is a link, or else the text itself. */
    fun listenTo(text: String) {
        if (text.isBlank()) return notify("There is no text to read")
        // Nothing is read any more, so the page is shown.
        player.stop()
        val link = Address.link(text)
        if (link != null) return play(Queued(0, link, link, null))
        openText(text)
        listen(PageConnection.From.TOP)
    }

    private var opened = 0

    private fun whenRead(name: String, open: () -> InputStream, then: (OpenDocument) -> Unit) {
        val now = ++opened
        opening = true
        scope.launch {
            val document = runCatching {
                withContext(Dispatchers.IO) { open().use { DocumentReader.read(it, name) } }
            }
            // Another has been asked for, or everything closed.
            if (now != opened) return@launch
            opening = false
            document.onSuccess { then(OpenDocument(it)) }.onFailure {
                notify(
                    when (it) {
                        is UnreadableFile -> it.message.orEmpty()
                        is OutOfMemoryError -> "This file is too large"
                        else -> "This file could not be opened"
                    }
                )
            }
        }
    }

    /** The browser shows PDFs by itself, but their text has to be taken out before it can be read. */
    private fun openPdf(tab: Tab, then: (OpenDocument) -> Unit = {}) {
        val url = tab.url
        tab.session.pdfFileSaver.save().accept({ response ->
            val body = response?.body ?: return@accept notify("This PDF could not be read")
            whenRead(tab.title.ifBlank { "PDF" }, { body }) {
                if (tab !in tabs || tab.url != url) return@whenRead
                tab.document = it
                then(it)
            }
        }, { notify("This PDF could not be read") })
    }

    // Downloads

    /** How many downloads are on their way. */
    val saving = MutableStateFlow(0)

    /** Leaves the private session behind: it is only ever saved where the user says. */
    fun saveDownload(to: Uri) {
        val wanted = download ?: return
        download = null
        notify("Saving ${wanted.name}")
        saving.value++
        scope.launch(Dispatchers.IO) {
            val done = runCatching {
                wanted.body.use { from ->
                    (context.contentResolver.openOutputStream(to) ?: throw IOException()).use(from::copyTo)
                }
            }
            if (done.isFailure) runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) }
            withContext(Dispatchers.Main) {
                saving.value--
                notify(if (done.isSuccess) "Saved ${wanted.name}" else "${wanted.name} could not be saved")
            }
        }
    }

    fun readDownload() {
        val wanted = download ?: return
        download = null
        openFile(wanted.name) { wanted.body }
    }

    fun discardDownload() {
        val unwanted = download ?: return
        download = null
        scope.launch(Dispatchers.IO) { runCatching { unwanted.body.close() } }
    }

    // The page

    fun setDesktop(tab: Tab, on: Boolean) {
        tab.desktop = on
        tab.session.settings.userAgentMode =
            if (on) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        tab.session.settings.viewportMode =
            if (on) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        tab.session.reload()
    }

    fun adsAllowed(tab: Tab) = hostOf(tab.url) in blocker.allowed

    fun allowAds(tab: Tab, allow: Boolean) {
        blocker.allow(hostOf(tab.url) ?: return, allow)
        tab.session.reload()
    }

    /** Signs out of [tab]'s site and deletes all it has stored. If it is remembered it stays so, but signed out. */
    fun clearSite(tab: Tab) {
        scope.launch {
            val name = siteName(tab) ?: return@launch
            val stored = runCatching { runtime.storageController.clearDataFromBaseDomain(name, SITE).await() }
            // The copy goes too, or the next session would put it back.
            remembered.siteFor(name)?.storage?.keys?.forEach { remembered.setStorage(name, it, JSONObject()) }
            val signedOut = keeper.signOut(name)
            notify(if (stored.isSuccess && signedOut) "Deleted what $name had stored" else "Not everything of $name could be deleted. Close all tabs to be sure")
            if (tab in tabs) tab.session.reload()
        }
    }

    /** The current text of [tab], for making a file of it. */
    fun text(tab: Tab, answer: (PageText?) -> Unit) {
        val voice = siteVoice(tab.url)?.voice
        take(tab) { answer(it?.with(voice)) }
    }

    private fun take(tab: Tab, answer: (PageText?) -> Unit) {
        val document = tab.document
        when {
            document != null -> answer(document.text(fromTop = true))
            tab.pdf -> openPdf(tab) { answer(it.text(fromTop = true)) }
            // Asked anew, the page would number its text afresh while that is being marked.
            tab.page != null && reading === tab.page && player.current() != null -> answer(player.current())
            else -> tab.page?.extract(PageConnection.From.TOP, describeImages, answer) ?: notify("Wait for the page to load")
        }
    }

    // Translation: done on the phone, by models from Mozilla.

    suspend fun languages(): TranslationsController.RuntimeTranslation.TranslationSupport? {
        if (RuntimeTranslation.isTranslationsEngineSupported().await() != true) return null
        return RuntimeTranslation.listSupportedLanguages().await()
    }

    suspend fun downloadSize(from: String, to: String): Long = RuntimeTranslation.checkPairDownloadSize(from, to).await() ?: 0

    fun translate(tab: Tab, from: String, to: String) {
        notify("Translating on this phone…")
        val how = TranslationsController.SessionTranslation.TranslationOptions.Builder().downloadModel(true).build()
        val translation = tab.session.sessionTranslation ?: return
        translation.translate(from, to, how).accept({}, { notify("This page could not be translated") })
    }

    fun showOriginal(tab: Tab) {
        tab.session.sessionTranslation?.restoreOriginalPage()?.accept({}, { notify("Reload the page to see the original") })
    }

    private fun listen(tab: Tab) {
        val extension = reader ?: return
        tab.session.webExtensionController.setMessageDelegate(extension, object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                if (port.sender.isTopLevel) port.setDelegate(PortEvents(tab))
            }
        }, "browser")
    }

    private inner class PortEvents(private val tab: Tab) : WebExtension.PortDelegate {
        private var connection: PageConnection? = null

        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            if (message !is JSONObject) return
            when (message.optString("type")) {
                "hello" -> Unit
                "place" -> return keep(message, port)
                else -> {
                    connection?.onMessage(message)
                    return
                }
            }
            val docId = message.optString("docId")
            // The page being read, restored by Back, picks its highlighting up again.
            val known = (reading as? PageConnection)?.takeIf { it.docId == docId }
            val page = known?.also { it.port = port } ?: PageConnection(docId, port, port.sender.url)
            connection = page
            tab.page = page
            awaited?.takeIf { it.tab === tab }?.let { arrived(page, it) }
            val site = hostOf(port.sender.url)?.let(remembered::siteFor) ?: return
            // The address with its #part, which the sender's lacks, is known to the tab only.
            if (keeper.active) page.keepPlace(site.places.lastOrNull { it.url == tab.url }?.scroll ?: 0)
        }

        private fun keep(message: JSONObject, port: WebExtension.Port) {
            val site = hostOf(port.sender.url)?.let(remembered::siteFor)?.takeIf { keeper.active } ?: return
            val url = message.getString("url")
            if (hostOf(url)?.let(site::covers) != true) return
            val scroll = if (message.has("scroll")) message.getInt("scroll") else null
            remembered.setPlace(site.name, url, message.optString("title"), scroll)
            message.optJSONObject("storage")?.let { remembered.setStorage(site.name, message.getString("origin"), it) }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            val page = connection ?: return
            if (page.port !== port) return
            page.onDisconnect()
            if (tab.page === page) tab.page = null
        }
    }

    // Gecko events

    private inner class Content(private val tab: Tab) : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            tab.title = title.orEmpty()
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            tab.fullScreen = fullScreen
        }

        override fun onCloseRequest(session: GeckoSession) = close(tab)

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            if (awaited?.tab === tab) giveUp("The next page is a file, not a page")
            val body = response.body ?: return notify("There is nothing to save")
            discardDownload()
            val type = response.headers["Content-Type"]?.substringBefore(';')?.trim()?.ifBlank { null }
            val name = URLUtil.guessFileName(response.uri, response.headers["Content-Disposition"], type)
            download = Download(
                Uploads.safe(name), type ?: "application/octet-stream",
                response.headers["Content-Length"]?.toLongOrNull(), body,
            )
        }

        override fun onContextMenu(
            session: GeckoSession, screenX: Int, screenY: Int, element: GeckoSession.ContentDelegate.ContextElement,
        ) {
            val link = element.linkUri?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return
            heldLink = HeldLink(link, element.linkText?.trim().orEmpty().ifBlank { element.title.orEmpty() })
        }

        override fun onCrash(session: GeckoSession) = reopen()
        override fun onKill(session: GeckoSession) = reopen()

        /** Android ended the page's process, usually for memory. */
        private fun reopen() {
            // Closed, with only the undo left: there is nothing to go back to.
            if (closed?.tab === tab) return closing.finishNow()
            tab.page?.onDisconnect()
            tab.page = null
            tab.fullScreen = false
            tab.session.open(runtime)
            tab.session.setActive(tab === current)
            if (tab.url.isNotBlank()) tab.session.loadUri(tab.url)
        }
    }

    private inner class Navigation(private val tab: Tab) : GeckoSession.NavigationDelegate {
        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            // A new session reports about:blank before its first page.
            if (url != null && url != "about:blank") tab.url = url
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            tab.canGoBack = canGoBack
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            tab.canGoForward = canGoForward
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny> {
            // Links into other apps (intent:, mailto:, market:) would carry browsing out of the private session.
            val scheme = Uri.parse(request.uri).scheme?.lowercase()
            if (scheme in PAGE_SCHEMES) return GeckoResult.allow()
            if (request.hasUserGesture) notify("Links to other apps are blocked")
            return GeckoResult.deny()
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            // Gecko opens the session itself once it has this answer; only then can the tab be shown.
            val opened = createTab(tab)
            opened.url = uri
            val result = GeckoResult.fromValue(opened.session)
            result.accept { main.post { if (opened in tabs) select(opened) } }
            return result
        }

        override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String> {
            tab.title = "Page not loaded"
            if (awaited?.tab === tab) giveUp("The next page could not be loaded")
            return GeckoResult.fromValue(ErrorPage.uri(uri.orEmpty(), error, settings.dnsAddress != null))
        }
    }

    private inner class Progress(private val tab: Tab) : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            tab.loading = true
            tab.progress = 0
            tab.pdf = false
            tab.translated = false
            tab.preview = null
            tab.stopped.clear()
            // The text of the page that is now being left.
            if (tab.document?.source != null) tab.document = null
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            tab.loading = false
            session.flushSessionState()
            session.isPdfJs.accept({ tab.pdf = it == true }, {})
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            tab.progress = progress
        }

        override fun onSecurityChange(
            session: GeckoSession,
            securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
        ) {
            tab.secure = securityInfo.isSecure
        }
    }

    private companion object {
        /** For a page to load, on a slow connection. */
        const val PATIENCE = 60_000L
        /** For taking back the closing of a tab, in milliseconds. */
        const val UNDO = 5_000
        const val SITE = StorageController.ClearFlags.SITE_DATA or StorageController.ClearFlags.ALL_CACHES or
            StorageController.ClearFlags.AUTH_SESSIONS
        val PAGE_SCHEMES = setOf("http", "https", "about", "data", "blob", "javascript", "moz-extension", "resource")
    }
}
