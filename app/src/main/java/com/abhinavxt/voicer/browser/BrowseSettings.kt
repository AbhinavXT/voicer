package com.abhinavxt.voicer.browser

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where searches go. The names are saved, so they must not change. "%s" stands for what is looked for. */
enum class SearchEngine(val label: String, val detail: String, val address: String) {
    DUCKDUCKGO("DuckDuckGo", "Says it keeps no record of who searches", "https://duckduckgo.com/?q=%s"),
    STARTPAGE("Startpage", "Asks Google for you, without saying who you are", "https://www.startpage.com/do/search?q=%s"),
    BRAVE("Brave Search", "Has an index of its own", "https://search.brave.com/search?q=%s"),
    MOJEEK("Mojeek", "Has an index of its own", "https://www.mojeek.com/search?q=%s"),
    QWANT("Qwant", "From France", "https://www.qwant.com/?q=%s"),
    GOOGLE("Google", "Not private: it uses searches to profile people", "https://www.google.com/search?q=%s"),
    OWN("Your own", "Such as a SearXNG server you trust", ""),
}

/** Who is asked where a site is. The names are saved, so they must not change. */
enum class Dns(val label: String, val detail: String, val address: String) {
    PHONE("The phone's", "Usually your internet provider's, which can see the name of every site you open", ""),
    QUAD9("Quad9", "A Swiss foundation. Refuses addresses known to be harmful", "https://dns.quad9.net/dns-query"),
    MULLVAD("Mullvad", "From a Swedish VPN provider. Needs no account", "https://dns.mullvad.net/dns-query"),
    CLOUDFLARE("Cloudflare", "A large American network that also serves many sites", "https://cloudflare-dns.com/dns-query"),
    OWN("Your own", "Any server for DNS over HTTPS", ""),
}

/** How long after leaving the app its tabs are closed. The names are saved, so they must not change. */
enum class ClearAfter(val label: String, val minutes: Int?) {
    NEVER("Never", null),
    MINUTES_5("After 5 minutes", 5),
    MINUTES_15("After 15 minutes", 15),
    HOUR("After an hour", 60),
}

/** How text on its own looks. All these names are saved, so they must not change. */
enum class ReaderFont(val label: String) { CLEAR("Clear"), SERIF("Serif"), PHONE("Phone's own") }

/** [times] is the height of a line, relative to that of its letters. */
enum class LineSpacing(val label: String, val times: Float) { TIGHT("Tight", 1.3f), NORMAL("Normal", 1.55f), WIDE("Wide", 1.9f) }

enum class Margins(val label: String, val dp: Int) { NARROW("Narrow", 10), NORMAL("Normal", 20), WIDE("Wide", 44) }

/** What is easily missed, said once when it can first be of use. The names are saved, so they must not change. */
enum class Tip(val text: String) {
    SWIPE_TABS("Swipe the address bar to change tabs"),
    PLAYER("Swipe the player up to follow the text in large letters"),
    HOLD_BACK("Hold Back to see the pages before this one"),
    HOLD_LINK("Hold a link to open it in the background, or to listen to it later"),
    HOLD_ADDRESS("Hold the address to paste, copy or share it"),
}

/** How to browse. Like the voice settings, they say nothing about what was visited. */
class BrowseSettings(private val prefs: SharedPreferences) {
    var search by mutableStateOf(SearchEngine.DUCKDUCKGO)
        private set
    var ownSearch by mutableStateOf("")
        private set
    var blockAds by mutableStateOf(true)
        private set
    /** At the end of a page, read the one its "Next" link leads to. */
    var goOn by mutableStateOf(true)
        private set
    /** The bars go while a page is scrolled down. */
    var hideBars by mutableStateOf(true)
        private set
    var pullToReload by mutableStateOf(true)
        private set
    var addressAtBottom by mutableStateOf(false)
        private set
    /** Offer remembered sites while an address is typed. Whoever looks on can see them then. */
    var suggestRemembered by mutableStateOf(false)
        private set
    var tipsSeen by mutableStateOf(emptySet<Tip>())
        private set
    var clearAfter by mutableStateOf(ClearAfter.NEVER)
        private set
    /** Of the text in the reader, relative to the usual. */
    var textSize by mutableFloatStateOf(1f)
        private set
    var readerFont by mutableStateOf(ReaderFont.CLEAR)
        private set
    var lineSpacing by mutableStateOf(LineSpacing.NORMAL)
        private set
    var margins by mutableStateOf(Margins.NORMAL)
        private set

    var dns by mutableStateOf(Dns.PHONE)
        private set
    var ownDns by mutableStateOf("")
        private set

    init {
        reload()
    }

    /** Also after what is saved has been replaced from a backup. */
    fun reload() {
        search = SearchEngine.entries.find { it.name == prefs.getString("search", null) } ?: SearchEngine.DUCKDUCKGO
        ownSearch = prefs.getString("own_search", null).orEmpty()
        blockAds = prefs.getBoolean("block_ads", true)
        goOn = prefs.getBoolean("go_on", true)
        hideBars = prefs.getBoolean("hide_bars", true)
        pullToReload = prefs.getBoolean("pull_to_reload", true)
        clearAfter = ClearAfter.entries.find { it.name == prefs.getString("clear_after", null) } ?: ClearAfter.NEVER
        addressAtBottom = prefs.getBoolean("address_at_bottom", false)
        suggestRemembered = prefs.getBoolean("suggest_remembered", false)
        val seen = prefs.getString("tips_seen", null).orEmpty().split(',')
        tipsSeen = Tip.entries.filter { it.name in seen }.toSet()
        textSize = prefs.getFloat("text_size", 1f)
        readerFont = ReaderFont.entries.find { it.name == prefs.getString("reader_font", null) } ?: ReaderFont.CLEAR
        lineSpacing = LineSpacing.entries.find { it.name == prefs.getString("line_spacing", null) } ?: LineSpacing.NORMAL
        margins = Margins.entries.find { it.name == prefs.getString("margins", null) } ?: Margins.NORMAL
        dns = Dns.entries.find { it.name == prefs.getString("dns", null) } ?: Dns.PHONE
        ownDns = prefs.getString("own_dns", null).orEmpty()
    }

    /** The server to ask; null for the phone's. */
    val dnsAddress: String?
        get() = if (dns == Dns.OWN) ownDns.takeIf(::isDnsAddress) else dns.address.ifEmpty { null }

    val searchAddress: String
        get() = if (search == SearchEngine.OWN && isSearchAddress(ownSearch)) ownSearch
        else search.address.ifEmpty { SearchEngine.DUCKDUCKGO.address }

    fun searchWith(engine: SearchEngine) {
        search = engine
        prefs.edit().putString("search", engine.name).apply()
    }

    fun setOwn(address: String) {
        ownSearch = address.trim()
        prefs.edit().putString("own_search", ownSearch).apply()
    }

    /** Takes effect with [Browser.applyDns]. */
    fun askDns(server: Dns) {
        dns = server
        prefs.edit().putString("dns", server.name).apply()
    }

    fun askOwnDns(address: String) {
        ownDns = address.trim()
        prefs.edit().putString("own_dns", ownDns).apply()
    }

    fun blockAds(on: Boolean) {
        blockAds = on
        prefs.edit().putBoolean("block_ads", on).apply()
    }

    fun goOn(on: Boolean) {
        goOn = on
        prefs.edit().putBoolean("go_on", on).apply()
    }

    fun hideBars(on: Boolean) {
        hideBars = on
        prefs.edit().putBoolean("hide_bars", on).apply()
    }

    fun pullToReload(on: Boolean) {
        pullToReload = on
        prefs.edit().putBoolean("pull_to_reload", on).apply()
    }

    fun addressAtBottom(on: Boolean) {
        addressAtBottom = on
        prefs.edit().putBoolean("address_at_bottom", on).apply()
    }

    fun suggestRemembered(on: Boolean) {
        suggestRemembered = on
        prefs.edit().putBoolean("suggest_remembered", on).apply()
    }

    fun seen(tip: Tip) {
        tipsSeen = tipsSeen + tip
        prefs.edit().putString("tips_seen", tipsSeen.joinToString(",") { it.name }).apply()
    }

    fun showTipsAgain() {
        tipsSeen = emptySet()
        prefs.edit().remove("tips_seen").apply()
    }

    fun readerFont(font: ReaderFont) {
        readerFont = font
        prefs.edit().putString("reader_font", font.name).apply()
    }

    fun lineSpacing(spacing: LineSpacing) {
        lineSpacing = spacing
        prefs.edit().putString("line_spacing", spacing.name).apply()
    }

    fun margins(wanted: Margins) {
        margins = wanted
        prefs.edit().putString("margins", wanted.name).apply()
    }

    fun clearAfter(time: ClearAfter) {
        clearAfter = time
        prefs.edit().putString("clear_after", time.name).apply()
    }

    fun textSize(size: Float) {
        textSize = size
        prefs.edit().putFloat("text_size", size).apply()
    }

    companion object {
        fun isDnsAddress(address: String) = Regex("""https://[^\s/@?#]+(/\S*)?""").matches(address.trim())
        fun isSearchAddress(address: String) = Regex("""https?://[^\s/]+\S*%s\S*""").matches(address.trim())
    }
}
