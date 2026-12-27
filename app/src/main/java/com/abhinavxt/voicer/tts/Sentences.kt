package com.abhinavxt.voicer.tts

import java.text.BreakIterator
import java.util.Locale

/** A run of text on the page. [id] is the page script's name for it. */
data class Block(val id: Int, val text: String)

/** One utterance: characters [start, end) of its block. [spoken] has the same length as that slice. */
data class Sentence(val block: Int, val start: Int, val end: Int, val spoken: String)

object Sentences {
    /** Longer sentences are cut at a comma or space: engines refuse very long text, and pausing would lose more. */
    private const val MAX_LENGTH = 600

    private val URL = Regex("""(?:https?://|www\.)\S*[\w/]""", RegexOption.IGNORE_CASE)
    private val CITATION = Regex("""\[(?:\d{1,3}|citation needed|note \d+)]""")
    private val ABBREVIATION =
        Regex("""(?:^|[\s(“"'])(?:Mr|Mrs|Ms|Dr|Prof|St|Sr|Jr|vs|etc|e\.g|i\.e|No|Fig|[A-Z])\.\s*$""")

    fun split(blocks: List<Block>, locale: Locale): List<Sentence> = blocks.flatMap { split(it, locale) }

    private fun split(block: Block, locale: Locale): List<Sentence> {
        // Masked first: the "?" in a web address must not end a sentence.
        val text = spoken(block.text)
        val breaks = BreakIterator.getSentenceInstance(locale).apply { setText(text) }
        val out = mutableListOf<Sentence>()
        var start = 0
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            // "Dr. Smith" and "J. R. R. Tolkien" are not sentence ends.
            if (end == text.length || !ABBREVIATION.containsMatchIn(text.substring(start, end))) {
                addPieces(block.id, text, start, end, out)
                start = end
            }
            end = breaks.next()
        }
        return out
    }

    private fun addPieces(block: Int, text: String, from: Int, to: Int, out: MutableList<Sentence>) {
        var start = from
        while (start < to) {
            var end = to
            if (end - start > MAX_LENGTH) {
                val window = text.substring(start, start + MAX_LENGTH)
                val cut = window.lastIndexOfAny(charArrayOf(',', ';', ':', '，', '、', '；'))
                    .takeIf { it > MAX_LENGTH / 3 } ?: window.lastIndexOf(' ').takeIf { it > MAX_LENGTH / 3 }
                end = start + (cut?.plus(1) ?: MAX_LENGTH)
                // Never cut a character that takes two chars in half.
                if (Character.isHighSurrogate(text[end - 1])) end--
            }
            add(block, text, start, end, out)
            start = end
        }
    }

    private fun add(block: Int, text: String, from: Int, to: Int, out: MutableList<Sentence>) {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        val spoken = text.substring(start, end)
        if (spoken.codePoints().anyMatch(Character::isLetterOrDigit)) out += Sentence(block, start, end, spoken)
    }

    /**
     * What to say for [text]: web addresses become "link" and citation marks are silent. Padded with spaces to
     * the same length, so the engine's word positions still fit the page.
     */
    internal fun spoken(text: String): String = text
        .replace(URL) { "link".padEnd(it.value.length) }
        .replace(CITATION) { " ".repeat(it.value.length) }
}
