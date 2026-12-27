package com.abhinavxt.voicer.tts

/** Finds what is said by someone in a story, to give it a voice of its own. */
internal object Dialogue {
    private val CLOSERS = mapOf('“' to "”", '„' to "“”", '«' to "»", '「' to "」", '『' to "』", '"' to "\"")
    private const val SPOKEN_END = ".,!?…—–。！？、"

    /** The stretches of [text] in quotation marks that read like speech, marks included, in order. */
    fun ranges(text: String): List<IntRange> {
        // An odd one is an inch or a slip, and would turn the rest inside out.
        val straight = text.count { it == '"' } % 2 == 0
        val out = mutableListOf<IntRange>()
        var i = 0
        while (i < text.length) {
            val closers = CLOSERS[text[i]].takeIf { text[i] != '"' || straight }
            if (closers == null) {
                i++
                continue
            }
            val close = text.indexOfAny(closers.toCharArray(), i + 1)
            // Speech that goes on in the next paragraph is left open.
            if (close < 0) {
                out += i until text.length
                break
            }
            if (isSpeech(text, i, close)) out += i..close
            i = close + 1
        }
        return out
    }

    /** Titles and so-called “things” are in quotation marks too, but do not end like a sentence. */
    private fun isSpeech(text: String, open: Int, close: Int): Boolean {
        val inside = text.substring(open + 1, close).trimEnd()
        return inside.isNotEmpty() && (inside.last() in SPOKEN_END || text.getOrNull(close + 1) == ',')
    }
}
