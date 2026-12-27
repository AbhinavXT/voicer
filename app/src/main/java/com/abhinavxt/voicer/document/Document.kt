package com.abhinavxt.voicer.document

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.PageLink
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.Sentence

/** Text taken out of a file, or shared with the app. */
class Document(val title: String, val language: String, val blocks: List<Block>)

/** What is marked in a document: characters of one of its blocks. An empty word is none. */
data class Mark(val block: Int, val start: Int, val end: Int, val wordStart: Int, val wordEnd: Int, val scroll: Int)

/**
 * A document on screen: a file's text, or that of the web page [source]. Exists only in memory. It can be read
 * aloud like a page.
 */
class OpenDocument(val title: String, val language: String, blocks: List<Block>, val source: PageLink? = null) : PageLink {
    constructor(document: Document) : this(document.title, document.language, document.blocks)

    val blocks = mutableStateListOf<Block>().apply { addAll(blocks) }
    var mark by mutableStateOf<Mark?>(null)
        private set

    /** The block at the top of the screen, by its place in [blocks]. */
    var top = 0
    private var scrolls = 0

    fun text(fromTop: Boolean): PageText {
        val start = blocks.getOrNull(if (fromTop) 0 else top)?.id ?: 0
        return PageText(title, language, blocks.toList(), start)
    }

    override fun highlight(sentence: Sentence, wordStart: Int, wordEnd: Int, scroll: Boolean) {
        if (scroll) scrolls++
        mark = Mark(sentence.block, sentence.start, sentence.end, wordStart, wordEnd, scrolls)
    }

    override fun clearHighlight() {
        mark = null
    }

    override fun more(answer: (List<Block>) -> Unit) {
        if (source == null) return answer(emptyList())
        source.more {
            blocks.addAll(it)
            answer(it)
        }
    }
}
