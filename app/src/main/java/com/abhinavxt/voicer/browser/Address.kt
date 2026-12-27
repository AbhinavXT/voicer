package com.abhinavxt.voicer.browser

import java.net.URLEncoder

object Address {
    private const val SEARCH = "https://duckduckgo.com/?q="
    private val SCHEME = Regex("""^https?://\S+$""", RegexOption.IGNORE_CASE)
    private val HOST = Regex(
        """^(?:localhost|\d{1,3}(?:\.\d{1,3}){3}|\[[0-9a-f:]+]|(?:[\p{L}\p{N}_-]+\.)+\p{L}[\p{L}\p{N}-]+)(?::\d+)?(?:[/?#]\S*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val LOCAL = Regex("""^(?:localhost|\d{1,3}(?:\.\d{1,3}){3}|\[)""", RegexOption.IGNORE_CASE)

    /** Turns what was typed into an address to open: itself, or a search for it. Null if blank. */
    fun resolve(typed: String): String? {
        val text = typed.trim()
        return when {
            text.isEmpty() -> null
            SCHEME.matches(text) -> text
            HOST.matches(text) -> (if (LOCAL.containsMatchIn(text)) "http://" else "https://") + text
            else -> SEARCH + URLEncoder.encode(text, "UTF-8")
        }
    }
}
