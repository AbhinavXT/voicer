package com.abhinavxt.voicer.document

import com.abhinavxt.voicer.tts.Block
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLDecoder
import java.util.zip.ZipInputStream

/** Reads an e-book: the chapters named in its reading order, one after the other. */
internal object Epub {
    private const val MOST_TEXT = 200 shl 20
    private val TEXT = setOf("xml", "opf", "xhtml", "html", "htm")

    fun read(bytes: ByteArray, name: String): Document {
        val files = unpack(bytes)
        fun xml(path: String) = files[path]?.let { Jsoup.parse(it.inputStream(), null, "", Parser.xmlParser()) }

        val root = xml("META-INF/container.xml")?.getElementsByTag("rootfile")?.first()?.attr("full-path")
        val book = root?.let(::xml) ?: throw UnreadableFile("This kind of file cannot be read aloud")
        val locked = xml("META-INF/encryption.xml")?.select("*|CipherReference")?.map { decode(it.attr("URI")) }.orEmpty().toSet()

        val folder = root.substringBeforeLast('/', "")
        val items = book.select("*|manifest > *|item").associate { it.attr("id") to resolve(folder, it.attr("href")) }
        val chapters = book.select("*|spine > *|itemref")
            .filter { it.attr("linear") != "no" }.mapNotNull { items[it.attr("idref")] }
        if (chapters.isNotEmpty() && chapters.all { it in locked }) {
            throw UnreadableFile("This book is copy-protected, so only its own app can open it")
        }
        val blocks = mutableListOf<Block>()
        for (chapter in chapters) {
            val content = files[chapter]?.takeIf { chapter !in locked } ?: continue
            blocks += Html.blocks(Jsoup.parse(content.inputStream(), null, ""), blocks.size)
        }
        return Document(
            Html.clean(book.select("*|metadata > dc|title").first()?.text().orEmpty()).ifBlank { name },
            Html.clean(book.select("*|metadata > dc|language").first()?.text().orEmpty()),
            blocks,
        )
    }

    /** Only the files with text, so that pictures take no memory. */
    private fun unpack(bytes: ByteArray): Map<String, ByteArray> {
        val files = mutableMapOf<String, ByteArray>()
        var room = MOST_TEXT
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || entry.name.substringAfterLast('.', "").lowercase() !in TEXT) continue
                val content = DocumentReader.readAll(zip, room)
                room -= content.size
                files[entry.name] = content
            }
        }
        return files
    }

    private fun decode(path: String) = URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")

    private fun resolve(folder: String, href: String): String {
        val parts = mutableListOf<String>()
        for (part in "$folder/${decode(href.substringBefore('#'))}".split('/')) when (part) {
            "", "." -> Unit
            ".." -> parts.removeLastOrNull()
            else -> parts += part
        }
        return parts.joinToString("/")
    }
}
