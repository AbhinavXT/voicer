package com.abhinavxt.voicer

import com.abhinavxt.voicer.browser.Address
import org.junit.Assert.assertEquals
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
}
