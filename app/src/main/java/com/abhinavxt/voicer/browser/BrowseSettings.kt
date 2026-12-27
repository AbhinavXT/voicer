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

/** How to browse. Like the voice settings, they say nothing about what was visited. */
class BrowseSettings(private val prefs: SharedPreferences) {
    var search by mutableStateOf(SearchEngine.entries.find { it.name == prefs.getString("search", null) } ?: SearchEngine.DUCKDUCKGO)
        private set
    var ownSearch by mutableStateOf(prefs.getString("own_search", null).orEmpty())
        private set
    var blockAds by mutableStateOf(prefs.getBoolean("block_ads", true))
        private set
    /** At the end of a page, read the one its "Next" link leads to. */
    var goOn by mutableStateOf(prefs.getBoolean("go_on", true))
        private set
    /** Of the text in the reader, relative to the usual. */
    var textSize by mutableFloatStateOf(prefs.getFloat("text_size", 1f))
        private set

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

    fun blockAds(on: Boolean) {
        blockAds = on
        prefs.edit().putBoolean("block_ads", on).apply()
    }

    fun goOn(on: Boolean) {
        goOn = on
        prefs.edit().putBoolean("go_on", on).apply()
    }

    fun textSize(size: Float) {
        textSize = size
        prefs.edit().putFloat("text_size", size).apply()
    }

    companion object {
        fun isSearchAddress(address: String) = Regex("""https?://[^\s/]+\S*%s\S*""").matches(address.trim())
    }
}
