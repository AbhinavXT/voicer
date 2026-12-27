package com.abhinavxt.voicer.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.GeckoSession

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
    var fullScreen by mutableStateOf(false)

    /** The page script of the document now shown, once it has loaded. */
    var page by mutableStateOf<PageConnection?>(null)

    val label get() = title.ifBlank { url.ifBlank { "New tab" } }
}
