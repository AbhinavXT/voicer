package com.abhinavxt.voicer.document

import com.abhinavxt.voicer.tts.Block
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.jsoup.Jsoup
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** Why a file cannot be read, in words for its reader. */
class UnreadableFile(message: String) : IOException(message)

/** Gets the text out of files. All of it happens in memory: nothing of them is written anywhere. */
object DocumentReader {
    /** What can be opened, for Android's file picker. */
    val TYPES = arrayOf("application/pdf", "application/epub+zip", "text/plain", "text/html", "application/xhtml+xml", "text/markdown")
    private const val MOST_BYTES = 150 shl 20

    fun canRead(name: String, type: String?): Boolean =
        type?.substringBefore(';')?.trim()?.lowercase() in TYPES ||
            name.substringAfterLast('.', "").lowercase() in setOf("pdf", "epub", "txt", "htm", "html", "xhtml", "md")

    fun read(input: InputStream, name: String): Document {
        val bytes = readAll(input)
        val title = name.substringBeforeLast('.').ifBlank { "Document" }
        val document = when {
            starts(bytes, "%PDF") -> pdf(bytes, title)
            starts(bytes, "PK\u0003\u0004") -> Epub.read(bytes, title)
            isHtml(bytes, name) -> html(bytes, title)
            else -> text(decode(bytes), title)
        }
        if (document.blocks.isEmpty()) throw UnreadableFile("There is no text in this file")
        if (document.language.isNotBlank()) return document
        return Document(document.title, Languages.guess(document.blocks), document.blocks)
    }

    /** Text from another app. */
    fun shared(text: String): Document {
        val document = text(text, text.trim().lineSequence().first().take(60))
        return Document(document.title, Languages.guess(document.blocks), document.blocks)
    }

    internal fun readAll(input: InputStream, most: Int = MOST_BYTES): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > most) throw UnreadableFile("This file is too large")
            out.write(buffer, 0, count)
        }
    }

    private fun starts(bytes: ByteArray, with: String) =
        bytes.size >= with.length && with.indices.all { bytes[it] == with[it].code.toByte() }

    private fun isHtml(bytes: ByteArray, name: String): Boolean {
        if (name.substringAfterLast('.', "").lowercase() in setOf("htm", "html", "xhtml")) return true
        val start = String(bytes, 0, minOf(bytes.size, 500), Charsets.ISO_8859_1).trimStart().lowercase()
        return start.startsWith("<!doctype html") || start.startsWith("<html")
    }

    private fun html(bytes: ByteArray, title: String): Document {
        val page = Jsoup.parse(bytes.inputStream(), null, "")
        return Document(page.title().ifBlank { title }, page.selectFirst("html")?.attr("lang").orEmpty(), Html.blocks(page))
    }

    private fun text(text: String, title: String): Document {
        val all = text.replace("\r\n", "\n").replace('\r', '\n')
        // Files wrapped at a fixed width have an empty line between paragraphs; others have a paragraph on each line.
        val lines = all.split('\n')
        val wrapped = lines.count { it.isBlank() } > 0 && lines.maxOf { it.length } <= 100
        val parts = if (wrapped) all.split(Regex("""\n\s*\n""")) else lines
        return Document(title, "", numbered(parts))
    }

    private fun numbered(parts: List<String>): List<Block> =
        parts.map(Html::clean).filter { it.any(Char::isLetterOrDigit) }.mapIndexed { i, text -> Block(i, text) }

    private fun decode(bytes: ByteArray): String {
        fun has(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        return when {
            has(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            has(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            has(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (e: CharacterCodingException) {
                String(bytes, Charset.forName("windows-1252"))
            }
        }
    }

    private fun pdf(bytes: ByteArray, name: String): Document {
        val document = try {
            // The library would otherwise use temporary files for large ones.
            PDDocument.load(bytes, "", null, null, MemoryUsageSetting.setupMainMemoryOnly())
        } catch (e: InvalidPasswordException) {
            throw UnreadableFile("This PDF is locked with a password")
        }
        return document.use {
            val stripper = PDFTextStripper().apply {
                lineSeparator = "\n"
                paragraphEnd = PARAGRAPH
                pageEnd = PARAGRAPH
                sortByPosition = false
            }
            val blocks = numbered(pdfParagraphs(stripper.getText(it)))
            if (blocks.isEmpty()) throw UnreadableFile("This PDF holds only pictures of text, which cannot be read aloud")
            val title = it.documentInformation?.title?.trim()?.takeIf { title -> title.length > 3 } ?: name
            Document(title, it.documentCatalog?.language.orEmpty(), blocks)
        }
    }

    internal const val PARAGRAPH = "\n\u000c\n"
    private val SENTENCE_END = Regex("""[.!?:;…。！？]["'”’»)\]]*$""")
    private val PAGE_NUMBER = Regex("""(?:page\s*)?[-–—\s]*\d{1,4}[-–—\s]*(?:(?:of|/)\s*\d{1,4})?""", RegexOption.IGNORE_CASE)

    /** A PDF knows only lines: they are put together again, across hyphens and the ends of pages. */
    internal fun pdfParagraphs(text: String): List<String> {
        val out = mutableListOf<String>()
        for (part in text.split('\u000c')) {
            val lines = part.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val joined = StringBuilder()
            for (line in lines) append(joined, line)
            if (joined.isEmpty() || PAGE_NUMBER.matches(joined)) continue
            val last = out.lastOrNull()
            // Goes on in the middle of a sentence.
            if (last != null && !SENTENCE_END.containsMatchIn(last) && joined.first().isLowerCase()) {
                out[out.lastIndex] = StringBuilder(last).also { append(it, joined.toString()) }.toString()
            } else out += joined.toString()
        }
        return out
    }

    private fun append(to: StringBuilder, line: String) {
        val hyphen = to.length > 1 && (to.last() == '-' || to.last() == '\u00ad' || to.last() == '\u2010') && to[to.length - 2].isLetter()
        if (hyphen && line.first().isLowerCase()) to.setLength(to.length - 1)
        else if (to.isNotEmpty() && !hyphen) to.append(' ')
        to.append(line)
    }
}
