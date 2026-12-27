package com.abhinavxt.voicer.tts

import java.text.BreakIterator
import java.util.Locale

/** What a block is, where that decides whether it is read. LINK: nothing but links. IMAGE: what a picture shows. */
enum class BlockKind { TEXT, LINK, CODE, IMAGE }

/** A run of text on the page. [id] is the page script's name for it. */
data class Block(
    val id: Int,
    val text: String,
    val heading: Boolean = false,
    val kind: BlockKind = BlockKind.TEXT,
    /** The heading of the table column it stands in, if any. */
    val column: String = "",
)

/**
 * One utterance: characters [start, end) of its block. [spoken] has the same length as that slice. [dialogue]: it is
 * said by someone in the story. [label] is said before it, but does not stand there on the page.
 */
data class Sentence(
    val block: Int, val start: Int, val end: Int, val spoken: String, val dialogue: Boolean = false, val label: String = "",
)

object Sentences {
    /** Longer sentences are cut at a comma or space: engines refuse very long text, and pausing would lose more. */
    private const val MAX_LENGTH = 600

    private val URL = Regex("""(?:https?://|www\.)\S*[\w/]""", RegexOption.IGNORE_CASE)
    private val CITATION = Regex("""\[(?:\d{1,3}|[1-9]\d{0,2}(?:\s*[,;–—-]\s*[1-9]\d{0,2})+|citation needed|note \d+)]""")
    private val ABBREVIATION =
        Regex("""(?:^|[\s(“"'])(?:Mr|Mrs|Ms|Dr|Prof|St|Sr|Jr|vs|etc|e\.g|i\.e|No|Fig|[A-Z])\.\s*$""")

    /** With [dialogue], what is in quotation marks and what is around it become sentences of their own. */
    fun split(
        blocks: List<Block>, locale: Locale, dialogue: Boolean = false, options: ReadingOptions = ReadingOptions(),
    ): List<Sentence> = blocks.filterNot { passedOver(it, options) }.flatMap { block ->
        val sentences = split(block, locale, dialogue, options)
        val label = when {
            block.kind == BlockKind.IMAGE -> IMAGE[locale.language] ?: "Image"
            options.nameColumns -> block.column
            else -> ""
        }
        if (label.isEmpty()) sentences
        else sentences.mapIndexed { i, sentence -> if (i == 0) sentence.copy(label = label) else sentence }
    }

    private fun passedOver(block: Block, options: ReadingOptions) = when (block.kind) {
        BlockKind.TEXT -> false
        BlockKind.LINK -> options.skipLinks
        BlockKind.CODE -> options.skipCode
        BlockKind.IMAGE -> !options.describeImages
    }

    private fun split(block: Block, locale: Locale, dialogue: Boolean, options: ReadingOptions): List<Sentence> {
        // Masked first: the "?" in a web address must not end a sentence.
        val text = spoken(block.text, options)
        val breaks = BreakIterator.getSentenceInstance(locale).apply { setText(text) }
        val speech = if (dialogue) Dialogue.ranges(text) else emptyList()
        val out = mutableListOf<Sentence>()
        var start = 0
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            // "Dr. Smith" and "J. R. R. Tolkien" are not sentence ends.
            if (end == text.length || !ABBREVIATION.containsMatchIn(text.substring(start, end))) {
                addVoices(block.id, text, start, end, speech, out)
                start = end
            }
            end = breaks.next()
        }
        return out
    }

    /** Cuts [from, to) where the speaker changes. */
    private fun addVoices(
        block: Int, text: String, from: Int, to: Int, speech: List<IntRange>, out: MutableList<Sentence>,
    ) {
        var start = from
        while (start < to) {
            val now = speech.firstOrNull { start in it }
            val end = minOf(to, now?.let { it.last + 1 } ?: speech.firstOrNull { it.first > start }?.first ?: to)
            addPieces(block, text, start, end, now != null, out)
            start = end
        }
    }

    private fun addPieces(
        block: Int, text: String, from: Int, to: Int, dialogue: Boolean, out: MutableList<Sentence>,
    ) {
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
            add(block, text, start, end, dialogue, out)
            start = end
        }
    }

    private fun add(block: Int, text: String, from: Int, to: Int, dialogue: Boolean, out: MutableList<Sentence>) {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        val spoken = text.substring(start, end)
        if (spoken.codePoints().anyMatch(Character::isLetterOrDigit)) out += Sentence(block, start, end, spoken, dialogue)
    }

    /**
     * What to say for [text]: web addresses become "link" or nothing, and citation marks are silent. Padded with
     * spaces to the same length, so the engine's word positions still fit the page.
     */
    private fun spoken(text: String, options: ReadingOptions): String = text
        .replace(URL) { (if (options.skipLinks) "" else "link").padEnd(it.value.length) }
        .let { said -> if (options.skipCitations) said.replace(CITATION) { " ".repeat(it.value.length) } else said }

    /** Said before a picture's description, in the voice's language. */
    private val IMAGE = mapOf(
        "de" to "Bild", "es" to "Imagen", "fr" to "Image", "it" to "Immagine", "pt" to "Imagem", "nl" to "Afbeelding",
        "sv" to "Bild", "da" to "Billede", "nb" to "Bilde", "no" to "Bilde", "pl" to "Obraz", "cs" to "Obrázek",
        "ru" to "Изображение", "uk" to "Зображення", "tr" to "Görsel", "hi" to "चित्र", "zh" to "图片", "ja" to "画像",
        "ko" to "이미지",
    )
}
