package com.abhinavxt.voicer.document

import com.abhinavxt.voicer.tts.Block
import org.jsoup.nodes.Document as Page
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** The text of an HTML file or a chapter of a book, paragraph by paragraph. Nothing it refers to is ever loaded. */
internal object Html {
    private val SILENT = setOf("head", "script", "style", "noscript", "template", "svg", "math", "iframe", "object", "rt", "rp")
    private val HEADING = Regex("h[1-6]")

    /** Blocks numbered from [firstId]. */
    fun blocks(page: Page, firstId: Int = 0): List<Block> {
        val out = mutableListOf<Block>()
        val text = StringBuilder()
        var heading = false

        fun flush() {
            val clean = clean(text)
            text.clear()
            if (clean.any(Char::isLetterOrDigit)) out += Block(firstId + out.size, clean, heading)
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> text.append(node.wholeText)
                is Element -> {
                    val name = node.normalName()
                    if (name in SILENT) return
                    if (name == "br") return flush()
                    val block = node.isBlock || name == "td" || name == "th"
                    if (block) flush()
                    val before = heading
                    if (HEADING.matches(name)) heading = true
                    node.childNodes().forEach(::walk)
                    if (block) flush()
                    heading = before
                }
            }
        }
        walk(page.body())
        flush()
        return out
    }

    private val SPACE = Regex("""[\s\u00a0]+""")
    private val INVISIBLE = Regex("[\u00ad\u200b\ufeff]")
    fun clean(text: CharSequence) = text.replace(INVISIBLE, "").replace(SPACE, " ").trim()
}
