package com.abhinavxt.voicer

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.ReadingOptions
import com.abhinavxt.voicer.tts.Sentences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SentencesTest {
    private fun split(text: String, locale: Locale = Locale.ENGLISH) = Sentences.split(listOf(Block(7, text)), locale)

    @Test
    fun positionsPointIntoTheBlock() {
        val text = "First one. Second one?  Third."
        val got = split(text)
        assertEquals(listOf("First one.", "Second one?", "Third."), got.map { text.substring(it.start, it.end) })
        assertEquals(setOf(7), got.map { it.block }.toSet())
    }

    @Test
    fun abbreviationsDoNotEndSentences() {
        assertEquals(
            listOf("Dr. Smith met J. R. R. Tolkien.", "They talked."),
            split("Dr. Smith met J. R. R. Tolkien. They talked.").map { it.spoken }
        )
    }

    @Test
    fun linksAndCitationsKeepWordPositions() {
        val text = "See https://example.com/a?b=1, which says so.[12]"
        val spoken = split(text).single().spoken
        assertEquals(text.length - "[12]".length, spoken.length)
        assertEquals(text.indexOf("which"), spoken.indexOf("which"))
        assertEquals("See link, which says so.", spoken.replace(Regex(" +"), " ").replace(" ,", ",").trim())
    }

    @Test
    fun longSentencesAreCutWithoutLosingText() {
        val text = (1..400).joinToString(" ") { "word$it" }
        val got = split(text)
        assertTrue(got.size > 1 && got.all { it.spoken.length <= 600 })
        assertEquals(text, got.joinToString(" ") { it.spoken })
    }

    @Test
    fun longTextWithoutSpacesNeverSplitsACharacter() {
        val got = split("x" + "\uD842\uDFB7".repeat(700), Locale.JAPANESE)
        assertTrue(got.all { !it.spoken.last().isHighSurrogate() && !it.spoken.first().isLowSurrogate() })
        assertEquals(1401, got.sumOf { it.spoken.length })
    }

    @Test
    fun punctuationAloneIsSilent() = assertTrue(split("* * *").isEmpty())

    @Test
    fun citationMarksAndAddressesAreSaidOnlyIfWanted() {
        fun said(text: String, options: ReadingOptions) =
            Sentences.split(listOf(Block(0, text)), Locale.ENGLISH, options = options).joinToString("|") { it.spoken.replace(Regex(" +"), " ") }
        val text = "Known [1, 2] and shown [3–5] at www.example.com today."
        assertEquals("Known and shown at link today.", said(text, ReadingOptions()))
        assertEquals("Known and shown at today.", said(text, ReadingOptions(skipLinks = true)))
        assertEquals("Known [1, 2] and shown [3–5] at link today.", said(text, ReadingOptions(skipCitations = false)))
        assertEquals("a range of numbers is no citation", "In [0, 1] too.", said("In [0, 1] too.", ReadingOptions()))
    }
}
