package com.abhinavxt.voicer.tts

/** How the listener wants something said. With [said] blank it is passed over in silence. */
data class Word(val written: String, val said: String)

/** Text as it is given to a voice, and where each part of it stands in the sentence it was made from. */
class Said(val text: String, private val changes: List<Change>) {
    /** Characters [start, end) of the sentence became [saidStart, saidEnd) of [text]. */
    data class Change(val start: Int, val end: Int, val saidStart: Int, val saidEnd: Int)

    /** The place in the sentence of the words [from, to) of [text], for marking them. */
    fun range(from: Int, to: Int): IntRange = place(from, false) until place(to, true)

    /** The same with [label] said first, which stands nowhere in the sentence. */
    fun after(label: String): Said {
        if (label.isEmpty()) return this
        val first = "$label: "
        return Said(
            first + text,
            listOf(Change(0, 0, 0, first.length)) +
                changes.map { it.copy(saidStart = it.saidStart + first.length, saidEnd = it.saidEnd + first.length) },
        )
    }

    private fun place(at: Int, end: Boolean): Int {
        var shift = 0
        for (change in changes) {
            if (at < change.saidStart || (at == change.saidStart && end)) break
            if (at < change.saidEnd || (at == change.saidEnd && end)) return if (end) change.end else change.start
            shift = change.end - change.saidEnd
        }
        return at + shift
    }
}

/** Puts the listener's [words] into what the voice is given. The page itself is never changed. */
class Pronunciation(val words: List<Word>) {
    private val usable = words.filter { it.written.isNotBlank() }.sortedByDescending { it.written.length }
    private val pattern = usable.takeIf { it.isNotEmpty() }
        ?.joinToString("|") { "(" + pattern(it.written.trim()) + ")" }?.let(::Regex)

    fun apply(text: String): Said {
        val changes = mutableListOf<Said.Change>()
        val out = StringBuilder()
        var from = 0
        for (match in pattern?.findAll(text).orEmpty()) {
            out.append(text, from, match.range.first)
            val start = out.length
            val which = (1..usable.size).first { match.groups[it] != null }
            out.append(usable[which - 1].said.trim())
            from = match.range.last + 1
            changes += Said.Change(match.range.first, from, start, out.length)
        }
        out.append(text, from, text.length)
        return Said(out.toString(), changes)
    }

    private fun pattern(written: String): String {
        // "US" is not "us", but "Siobhan" is also "SIOBHAN".
        val exact = written.length > 1 && written.any { it.isLetter() } && written == written.uppercase()
        val escaped = Regex.escape(written).let { if (exact) it else "(?iu:$it)" }
        // Whole words only, in scripts that put spaces between them.
        val before = if (spaced(written.first())) "(?<![\\p{L}\\p{N}])" else ""
        val after = if (spaced(written.last())) "(?![\\p{L}\\p{N}])" else ""
        return before + escaped + after
    }

    private fun spaced(c: Char) = c.isLetterOrDigit() && c !in '\u3040'..'\u30ff' && c !in '\u3400'..'\u9fff'
}
