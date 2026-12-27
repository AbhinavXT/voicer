package com.abhinavxt.voicer

import com.abhinavxt.voicer.browser.Address
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressTest {
    @Test
    fun addresses() {
        assertEquals("https://example.com", Address.resolve(" example.com "))
        assertEquals("https://example.com/a?b=c", Address.resolve("example.com/a?b=c"))
        assertEquals("http://example.com/x", Address.resolve("http://example.com/x"))
        assertEquals("http://192.168.1.4:8080/", Address.resolve("192.168.1.4:8080/"))
        assertEquals("http://localhost:3000", Address.resolve("localhost:3000"))
        assertEquals("https://bücher.de", Address.resolve("bücher.de"))
    }

    @Test
    fun searches() {
        assertEquals("https://duckduckgo.com/?q=what+is+node.js", Address.resolve("what is node.js"))
        assertEquals("https://duckduckgo.com/?q=weather", Address.resolve("weather"))
        assertEquals("https://duckduckgo.com/?q=3.14", Address.resolve("3.14"))
        assertEquals("https://duckduckgo.com/?q=javascript%3Aalert%281%29", Address.resolve("javascript:alert(1)"))
        assertEquals(null, Address.resolve("  "))
    }

    @Test
    fun searchesGoWhereTheUserWants() =
        assertEquals("https://example.org/?q=two+words", Address.resolve("two words", "https://example.org/?q=%s"))

    @Test
    fun linksAreGivenAwayWithoutTrackers() {
        assertEquals("https://a.org/x?id=3#top", Address.clean("https://a.org/x?utm_source=mail&id=3&fbclid=abc#top"))
        assertEquals("https://a.org/x", Address.clean("https://a.org/x?utm_source=mail"))
        assertEquals("https://a.org/x?q=1", Address.clean("https://a.org/x?q=1"))
    }

    @Test
    fun onlyTheSameSiteIsOpenedUnasked() {
        assertTrue(Address.sameSite("https://www.a.org/2", "https://a.org/1"))
        assertTrue(Address.sameSite("https://a.org/2", "http://a.org/1"))
        for (other in listOf("http://a.org/2", "https://b.org/2", "https://a.org.b.org/2", "javascript:x", "", "https://a.org@b.org/")) {
            assertFalse(other, Address.sameSite(other, "https://a.org/1"))
        }
    }

    @Test
    fun findsALinkInSharedText() {
        assertEquals("https://a.org/x", Address.find("A title\nhttps://a.org/x."))
        assertNull(Address.find("no link"))
    }
}
