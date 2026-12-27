package com.abhinavxt.voicer.document

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.BlockKind
import org.jsoup.nodes.Document as Page
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.util.IdentityHashMap

/** The text of an HTML file or a chapter of a book, paragraph by paragraph. Nothing it refers to is ever loaded. */
internal object Html {
    private val SILENT = setOf("head", "script", "style", "noscript", "template", "svg", "math", "iframe", "object", "rt", "rp")
    private val HEADING = Regex("h[1-6]")

    /** Blocks numbered from [firstId]. */
    fun blocks(page: Page, firstId: Int = 0): List<Block> {
        val out = mutableListOf<Block>()
        val text = StringBuilder()
        var heading = false
        var code = false
        var link = false
        /** How much of [text] is in links. */
        var linked = 0
        var column = ""
        var named = false

        val columns = IdentityHashMap<Element, String>()

        fun flush() {
            val clean = clean(text)
            val onlyLinks = linked >= text.count { !it.isWhitespace() } * 0.9
            text.clear()
            linked = 0
            if (clean.none(Char::isLetterOrDigit)) return
            val kind = when {
                code -> BlockKind.CODE
                onlyLinks && !heading && !named -> BlockKind.LINK
                else -> BlockKind.TEXT
            }
            out += Block(firstId + out.size, clean, heading, kind, column)
            // Said once for a cell of several lines.
            column = ""
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    text.append(node.wholeText)
                    if (link) linked += node.wholeText.count { !it.isWhitespace() }
                }
                is Element -> {
                    val name = node.normalName()
                    if (name in SILENT) return
                    if (name == "br") return flush()
                    if (name == "img") {
                        // In the middle of a line it stands for a character. Whether to read it is the player's choice.
                        val shows = clean(node.attr("alt"))
                        if (text.isBlank() && shows.length > 2 && !FILE_NAME.matches(shows) && shows.any(Char::isLetterOrDigit)) {
                            out += Block(firstId + out.size, shows, kind = BlockKind.IMAGE)
                        }
                        return
                    }
                    val block = node.isBlock || name == "td" || name == "th"
                    if (block) flush()
                    val before = heading
                    val codeBefore = code
                    val linkBefore = link
                    val namedBefore = named
                    if (HEADING.matches(name)) heading = true
                    if (name == "pre") code = true
                    if (name == "a" && node.hasAttr("href")) link = true
                    if (name == "table") columns += columnsOf(node).also { named = it.isNotEmpty() }
                    if (name == "td") column = columns[node].orEmpty()
                    node.childNodes().forEach(::walk)
                    if (block) flush()
                    heading = before
                    code = codeBefore
                    link = linkBefore
                    named = namedBefore
                    if (name == "td") column = ""
                }
            }
        }
        walk(page.body())
        flush()
        return out
    }

    private val FILE_NAME = Regex("""\S+\.(jpe?g|png|gif|webp|svg)""", RegexOption.IGNORE_CASE)
    private const val LONGEST_NAME = 60

    /** The heading of the column of each cell under a heading row, as assets/reader/extract.js finds it in a page. */
    private fun columnsOf(table: Element): Map<Element, String> {
        val names = IdentityHashMap<Element, String>()
        if (table.select("table").size > 1) return names
        fun span(cell: Element, of: String) = (cell.attr(of).toIntOrNull() ?: 1).coerceIn(1, 100)
        var heads = emptyMap<Int, String>()
        var taken = mutableMapOf<Int, Int>()
        for (row in table.select("tr")) {
            val cells = row.children().filter { it.normalName() == "td" || it.normalName() == "th" }
            val head = cells.size > 1 && (row.parent()?.normalName() == "thead" || cells.all { it.normalName() == "th" })
            val now = mutableMapOf<Int, String>()
            var at = 0
            for (cell in cells) {
                while ((taken[at] ?: 0) > 0) at++
                val wide = span(cell, "colspan")
                for (i in at until at + wide) {
                    if (head) now[i] = clean(cell.text())
                    if (span(cell, "rowspan") > 1) taken[i] = span(cell, "rowspan")
                }
                val name = heads[at].orEmpty()
                if (!head && cell.normalName() == "td" && wide == 1 && name.length in 1..LONGEST_NAME && name != clean(cell.text())) {
                    names[cell] = name
                }
                at += wide
            }
            taken = taken.mapValues { it.value - 1 }.filterValues { it > 0 }.toMutableMap()
            if (head) heads = if (names.isEmpty()) heads + now else now
        }
        return names
    }

    private val SPACE = Regex("""[\s\u00a0]+""")
    private val INVISIBLE = Regex("[\u00ad\u200b\ufeff]")
    fun clean(text: CharSequence) = text.replace(INVISIBLE, "").replace(SPACE, " ").trim()
}
