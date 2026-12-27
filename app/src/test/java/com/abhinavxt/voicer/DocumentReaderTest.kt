package com.abhinavxt.voicer

import android.app.Application
import com.abhinavxt.voicer.browser.PageDates
import com.abhinavxt.voicer.browser.Uploads
import com.abhinavxt.voicer.document.DocumentReader
import com.abhinavxt.voicer.document.UnreadableFile
import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.BlockKind
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt.Type
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DocumentReaderTest {
    private fun read(content: ByteArray, name: String) = DocumentReader.read(content.inputStream(), name)

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, text) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }.toByteArray()

    private val container = "META-INF/container.xml" to
        """<?xml version="1.0"?><container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/book.opf"/></rootfiles></container>"""
    private val opf = "OEBPS/book.opf" to """<?xml version="1.0"?>
        <package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
        <dc:title>A Book</dc:title><dc:language>en-GB</dc:language></metadata>
        <manifest><item id="b" href="text/two.xhtml"/><item id="a" href="text/one%20a.xhtml"/><item id="n" href="nav.xhtml"/></manifest>
        <spine><itemref idref="a"/><itemref idref="n" linear="no"/><itemref idref="b"/></spine></package>"""

    @Test
    fun `a book is read in its own order`() {
        val book = read(
            zip(
                container, opf, "OEBPS/nav.xhtml" to "<html><body><p>Contents</p></body></html>",
                "OEBPS/text/two.xhtml" to "<html><body><h2>Two</h2><p>The end.</p></body></html>",
                "OEBPS/text/one a.xhtml" to
                    "<html><head><title>x</title><style>p{}</style></head><body><h1>One</h1><div>It <i>be</i>gan.<p>Then\n more.</p></div></body></html>",
            ),
            "file.epub",
        )
        assertEquals("A Book" to "en-GB", book.title to book.language)
        assertEquals(listOf("One", "It began.", "Then more.", "Two", "The end."), book.blocks.map { it.text })
        assertEquals(listOf(0, 1, 2, 3, 4), book.blocks.map { it.id })
        assertEquals(listOf("One", "Two"), book.blocks.filter { it.heading }.map { it.text })
    }

    @Test
    fun `a protected book says so`() {
        val locks = """<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">""" +
            listOf("OEBPS/text/one%20a.xhtml", "OEBPS/text/two.xhtml").joinToString("") {
                """<enc:EncryptedData><enc:CipherData><enc:CipherReference URI="$it"/></enc:CipherData></enc:EncryptedData>"""
            } + "</encryption>"
        val problem = assertThrows(UnreadableFile::class.java) { read(zip(container, opf, "META-INF/encryption.xml" to locks), "x.epub") }
        assertTrue(problem.message!!.contains("copy-protected"))
    }

    @Test
    fun `plain text is put into paragraphs`() {
        assertEquals(listOf("One line that is wrapped.", "Two."), read("One line\nthat is wrapped.\n\nTwo.".toByteArray(), "a.txt").blocks.map { it.text })
        assertEquals(listOf("One.", "Two."), read("One.\r\nTwo.".toByteArray(), "a.txt").blocks.map { it.text })
        assertEquals("Café", read("Café".toByteArray(Charsets.ISO_8859_1), "a.txt").blocks.single().text)
        assertEquals("fr", DocumentReader.shared("Il est dans la maison et les enfants jouent pour le chat.").language)
        assertThrows(UnreadableFile::class.java) { read(ByteArray(0), "a.txt") }
    }

    @Test
    fun `the lines of a PDF are put together again`() {
        val text = "A long para-\ngraph that goes" + DocumentReader.PARAGRAPH + "12" + DocumentReader.PARAGRAPH +
            "on over the page." + DocumentReader.PARAGRAPH + "Another one."
        assertEquals(listOf("A long paragraph that goes on over the page.", "Another one."), DocumentReader.pdfParagraphs(text))
    }

    @Test
    fun `a PDF is read, and one without text says so`() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
        fun pdf(vararg lines: String) = ByteArrayOutputStream().also { out ->
            PDDocument().use { document ->
                val page = PDPage().also(document::addPage)
                PDPageContentStream(document, page).use { stream ->
                    for ((i, line) in lines.withIndex()) {
                        stream.beginText()
                        stream.setFont(PDType1Font.HELVETICA, 12f)
                        stream.newLineAtOffset(72f, 700f - i * 14)
                        stream.showText(line)
                        stream.endText()
                    }
                }
                document.save(out)
            }
        }.toByteArray()
        val read = read(pdf("The first line of the text", "and its second line."), "paper.pdf")
        assertEquals("The first line of the text and its second line.", read.blocks.joinToString(" ") { it.text })
        assertEquals("paper", read.title)
        assertThrows(UnreadableFile::class.java) { read(pdf(), "scan.pdf") }
    }

    @Test
    fun `dates are written as forms want them`() {
        assertEquals("2026-W53", PageDates.format(LocalDate.of(2027, 1, 1), Type.WEEK))
        assertEquals(LocalDate.of(2026, 12, 28), PageDates.date("2026-W53", Type.WEEK))
        assertEquals("2026-02", PageDates.format(LocalDate.of(2026, 2, 9), Type.MONTH))
        assertEquals(LocalDate.of(2026, 2, 9), PageDates.date("2026-02-09T10:00", Type.DATETIME_LOCAL))
        assertEquals(null, PageDates.date("nonsense", Type.DATE))
    }

    @Test
    fun `a picked file's name cannot lead anywhere else`() {
        assertEquals("_.._evil", Uploads.safe("/../evil"))
        assertEquals("file", Uploads.safe(".."))
    }

    @Test
    fun `tables, code, links and pictures are told apart`() {
        val page = """<html lang="en"><body><p>Text with <a href="x">a link</a> and <img alt="smile"> more.</p>
            <img alt="A tree in snow"><img alt="photo.jpg"><p><a href="1">Chapter 1</a></p><pre>let x = 1</pre>
            <table><tr><th>Name</th><th>Price</th></tr><tr><td><a href="a">Apple</a></td><td>20<br>euros</td></tr></table>
            <table><tr><td>Plain</td></tr></table></body></html>"""
        assertEquals(
            listOf(
                Block(0, "Text with a link and more."), Block(1, "A tree in snow", kind = BlockKind.IMAGE),
                Block(2, "Chapter 1", kind = BlockKind.LINK), Block(3, "let x = 1", kind = BlockKind.CODE),
                Block(4, "Name"), Block(5, "Price"), Block(6, "Apple", column = "Name"), Block(7, "20", column = "Price"),
                Block(8, "euros"), Block(9, "Plain"),
            ),
            read(page.toByteArray(), "a.html").blocks,
        )
    }
}
