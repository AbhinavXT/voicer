package com.abhinavxt.voicer.browser

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhinavxt.voicer.tts.SpeechPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * The tabs and the engine behind them. Every tab is a Gecko private session: cookies, cache and site storage
 * stay in memory (see [MemoryOnly]) and go when the last one closes. Only for [remembered] sites is a copy kept,
 * encrypted, and put back when tabs are next opened. Main thread only.
 */
class Browser(
    context: Context,
    private val player: SpeechPlayer,
    val remembered: RememberedSites,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {

    init {
        MemoryOnly.removeLeftovers(context)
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
    private var reading: PageConnection? = null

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
        val tab = createTab(null)
        tab.session.open(runtime)
        if (tabs.size == 1) beginSession()
        select(tab)
        if (url != null) load(url, tab)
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

    /** Closing the page being read does not stop the reading: the player has its text. */
    fun close(tab: Tab) {
        val at = tabs.indexOf(tab)
        if (at < 0) return
        tabs.removeAt(at)
        pending.remove(tab)
        val last = tabs.isEmpty()
        if (last) endSession()
        tab.page?.onDisconnect()
        if (tab === current) {
            current = null
            (tab.openedBy?.takeIf { it in tabs } ?: tabs.getOrNull(at) ?: tabs.lastOrNull())?.let(::select)
        }
        tab.session.close()
        if (last) wipe()
    }

    fun load(url: String, tab: Tab? = current) {
        val target = tab ?: newTab()
        target.url = url
        if (ready) target.session.loadUri(url) else pending[target] = url
    }

    /** Goes back, or closes a tab that a link opened. False if there is nowhere to go. */
    fun back(): Boolean {
        val tab = current ?: return false
        when {
            tab.fullScreen -> tab.session.exitFullScreen()
            tab.canGoBack -> tab.session.goBack()
            tab.openedBy in tabs -> close(tab)
            else -> return false
        }
        return true
    }

    val canGoBack: Boolean
        get() = current?.let { it.fullScreen || it.canGoBack || it.openedBy in tabs } == true

    /** Ends the private session: speech, tabs, cookies, cache. Only the copy of remembered sites stays. */
    fun closeEverything() {
        player.stop()
        reading = null
        pending.clear()
        current = null
        endSession()
        val closing = tabs.toList()
        tabs.clear()
        closing.forEach {
            it.page?.onDisconnect()
            it.session.close()
        }
        wipe()
    }

    private fun wipe() {
        val done = CompletableDeferred<Unit>().also { clearing = it }
        runtime.storageController.clearData(StorageController.ClearFlags.ALL)
            .accept({ done.complete(Unit) }, { done.complete(Unit) })
    }

    /** As [closeEverything], and forgets the remembered sites too. */
    fun clearEverything() {
        closeEverything()
        remembered.clear()
    }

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

    fun listen(from: PageConnection.From) {
        val page = current?.page ?: return notify("Wait for the page to load")
        reading = page
        val token = player.begin()
        page.extract(from) { text ->
            if (text != null) player.play(token, text, page)
            else player.cancel(token, "The page closed before it could be read")
        }
    }

    /** The tab still showing the page being read, if any. */
    val readingTab: Tab? get() = tabs.firstOrNull { it.page != null && it.page === reading }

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
            val known = reading?.takeIf { it.docId == docId }
            val page = known?.also { it.port = port } ?: PageConnection(docId, port)
            connection = page
            tab.page = page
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
            response.body?.close()
            notify("Downloads are not supported")
        }

        override fun onCrash(session: GeckoSession) = reopen()
        override fun onKill(session: GeckoSession) = reopen()

        /** Android ended the page's process, usually for memory. */
        private fun reopen() {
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
            return GeckoResult.fromValue(ErrorPage.uri(uri.orEmpty(), error))
        }
    }

    private inner class Progress(private val tab: Tab) : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            tab.loading = true
            tab.progress = 0
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            tab.loading = false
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
        val PAGE_SCHEMES = setOf("http", "https", "about", "data", "blob", "javascript", "moz-extension", "resource")
    }
}
