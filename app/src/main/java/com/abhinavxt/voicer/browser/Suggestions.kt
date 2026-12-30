package com.abhinavxt.voicer.browser

/** Something the phone knows already that what is typed may be meant for: an open [tab], or a page to load. */
data class Suggestion(val title: String, val url: String, val tab: Tab? = null)

/**
 * What to offer while an address is typed. Nobody is asked, so nothing that is typed leaves the phone. Every word must be
 * in the title or the address.
 */
fun suggestionsFor(typed: String, tabs: List<Tab>, current: Tab?, remembered: List<RememberedSite>): List<Suggestion> {
    val words = typed.trim().split(Regex("\\s+"))
    if (typed.isBlank() || words.sumOf { it.length } < SHORTEST) return emptyList()
    fun fits(vararg texts: String) = words.all { word -> texts.any { it.contains(word, ignoreCase = true) } }

    val open = tabs.filter { it !== current && it.label != EMPTY && fits(it.title, shown(it.url)) }.map { Suggestion(it.label, it.url, it) }
    val known = remembered.flatMap { site ->
        val pages = site.places.asReversed().filter { fits(it.title, shown(it.url)) }.map { Suggestion(it.title.ifBlank { shown(it.url) }, it.url) }
        pages.take(PER_SITE).ifEmpty { if (fits(site.name)) listOf(Suggestion(site.name, "https://${site.name}/")) else emptyList() }
    }
    return (open.take(MOST_TABS) + known.filter { page -> open.none { it.url == page.url } }).take(MOST)
}

/** Without what every address has, or "ht" would fit them all. */
private fun shown(url: String) = if (url.startsWith("data:")) "" else url.substringAfter("://").removePrefix("www.")

private const val EMPTY = "New tab"
private const val SHORTEST = 2
private const val PER_SITE = 2
private const val MOST_TABS = 3
private const val MOST = 5
