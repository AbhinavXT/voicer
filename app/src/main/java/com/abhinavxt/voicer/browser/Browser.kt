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
 * stay in memory (see [MemoryOnly]) and go when the last one closes. Main thread only.
 */
class Browser(context: Context, private val player: SpeechPlayer, private val notify: (String) -> Unit) {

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

    /** Pages wait for the page script, which only enters documents that load after it is installed. */
    private var ready = false
    private val pending = mutableMapOf<Tab, String>()

    init {
        val extensions = runtime.webExtensionController
        extensions.ensureBuiltIn("resource://android/assets/reader/", "reader@voicer")
            .then { extensions.setAllowedInPrivateBrowsing(it!!, true) }
            .accept(
                { extension ->
                    reader = extension
                    tabs.forEach(::listen)
                    openPending()
                },
                {
                    notify("Reading aloud is unavailable: the page reader did not start")
                    openPending()
                }
            )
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
        tab.page?.onDisconnect()
        if (tab === current) {
            current = null
            (tab.openedBy?.takeIf { it in tabs } ?: tabs.getOrNull(at) ?: tabs.lastOrNull())?.let(::select)
        }
        tab.session.close()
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

    /** Ends the private session: speech, tabs, cookies, cache, everything. */
    fun clearEverything() {
        player.stop()
        reading = null
        pending.clear()
        current = null
        val closing = tabs.toList()
        tabs.clear()
        closing.forEach {
            it.page?.onDisconnect()
            it.session.close()
        }
        runtime.storageController.clearData(StorageController.ClearFlags.ALL)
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
            if (message.optString("type") != "hello") {
                connection?.onMessage(message)
                return
            }
            val docId = message.optString("docId")
            // The page being read, restored by Back, picks its highlighting up again.
            val known = reading?.takeIf { it.docId == docId }
            val page = known?.also { it.port = port } ?: PageConnection(docId, port)
            connection = page
            tab.page = page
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
