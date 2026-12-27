package com.abhinavxt.voicer.browser

import java.net.URI
import java.net.URLEncoder

object Address {
    private val SCHEME = Regex("""^https?://\S+$""", RegexOption.IGNORE_CASE)
    private val HOST = Regex(
        """^(?:localhost|\d{1,3}(?:\.\d{1,3}){3}|\[[0-9a-f:]+]|(?:[\p{L}\p{N}_-]+\.)+\p{L}[\p{L}\p{N}-]+)(?::\d+)?(?:[/?#]\S*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val LOCAL = Regex("""^(?:localhost|\d{1,3}(?:\.\d{1,3}){3}|\[)""", RegexOption.IGNORE_CASE)

    /** What links carry to tell who shared them, and where a visitor came from. */
    private val TRACKING = Regex(
        """utm_\w+|fbclid|gclid|gbraid|wbraid|dclid|msclkid|yclid|twclid|ttclid|igshid|igsh|mc_eid|mc_cid|_hsenc|_hsmi|mkt_tok|""" +
            """oly_enc_id|oly_anon_id|vero_id|wickedid|s_cid|ref_src|ref_url|__twitter_impression""",
        RegexOption.IGNORE_CASE
    )

    /** [url] as it is fit to be given away: the same page, without the parts that follow people around. */
    fun clean(url: String): String {
        val start = url.indexOf('?')
        if (start < 0) return url
        val end = url.indexOf('#', start).takeIf { it >= 0 } ?: url.length
        val kept = url.substring(start + 1, end).split('&').filterNot { TRACKING.matches(it.substringBefore('=')) }
        return url.take(start) + (if (kept.isEmpty()) "" else kept.joinToString("&", "?")) + url.substring(end)
    }

    /** The first web address in a text from another app. */
    fun find(text: String): String? =
        Regex("""https?://\S+""", RegexOption.IGNORE_CASE).find(text)?.value?.trimEnd('.', ',', ')', '"', '\'', '>', '”')

    /** The address, if that is what a text from elsewhere is about: pages are often shared with their title before it. */
    fun link(text: String): String? = find(text)?.takeIf {
        text.length - it.length < 200 && text.lines().count(String::isNotBlank) <= 3
    }

    /** Whether both are web pages of one host, "www." aside, and the first is not less secure. */
    fun sameSite(url: String, other: String): Boolean {
        fun parts(address: String) = runCatching { URI(address) }.getOrNull()
            ?.takeIf { it.scheme == "http" || it.scheme == "https" }
            ?.let { it.scheme to it.host?.lowercase()?.removePrefix("www.") }?.takeIf { it.second != null }
        val a = parts(url) ?: return false
        val b = parts(other) ?: return false
        return a.second == b.second && (a.first == b.first || a.first == "https")
    }

    /** Turns what was typed into an address to open: itself, or a [search] for it. Null if blank. */
    fun resolve(typed: String, search: String = SearchEngine.DUCKDUCKGO.address): String? {
        val text = typed.trim()
        return when {
            text.isEmpty() -> null
            SCHEME.matches(text) -> text
            HOST.matches(text) -> (if (LOCAL.containsMatchIn(text)) "http://" else "https://") + text
            else -> search.replace("%s", URLEncoder.encode(text, "UTF-8"))
        }
    }
}
