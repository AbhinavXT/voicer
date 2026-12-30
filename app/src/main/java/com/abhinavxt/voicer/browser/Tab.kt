package com.abhinavxt.voicer.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.abhinavxt.voicer.document.OpenDocument
import org.mozilla.geckoview.GeckoSession

/** A page in a tab's own history, which goes with the tab. [at] is its place there. */
class Visited(val at: Int, val url: String, val title: String)

/** An open page. Exists only in memory. */
class Tab(val id: Int, val session: GeckoSession, val openedBy: Tab?) {
    /** Blank on the start page. */
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var secure by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    /** The pages Back and Forward lead to, the nearest first. */
    var behind by mutableStateOf(emptyList<Visited>())
    var ahead by mutableStateOf(emptyList<Visited>())
    /** How far the page is scrolled down, in its own pixels. */
    var scrollY by mutableIntStateOf(0)
    /** A small picture of the page, for the list of tabs. It goes with the page. */
    var preview by mutableStateOf<ImageBitmap?>(null)
    /** Requests of this page that the browser engine's own protection has stopped. Some are [Blocker]'s too. */
    val stopped = mutableSetOf<String>()
    var fullScreen by mutableStateOf(false)

    /** The page script of the document now shown, once it has loaded. */
    var page by mutableStateOf<PageConnection?>(null)

    /** Shown in place of the page: a file, or the page's own text on its own. */
    var document by mutableStateOf<OpenDocument?>(null)
    var desktop by mutableStateOf(false)
    /** The browser is showing a PDF, which has no page script. */
    var pdf by mutableStateOf(false)
    var translated by mutableStateOf(false)

    val label get() = title.ifBlank { url.ifBlank { "New tab" } }
}
