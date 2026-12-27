package com.abhinavxt.voicer

import com.abhinavxt.voicer.browser.Keep
import com.abhinavxt.voicer.browser.Place
import com.abhinavxt.voicer.browser.RememberedSites
import com.abhinavxt.voicer.browser.SealedFile
import com.abhinavxt.voicer.tts.SiteVoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.spec.SecretKeySpec

@OptIn(ExperimentalCoroutinesApi::class)
class RememberedSitesTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var file: File
    private var key = SecretKeySpec(ByteArray(32) { 7 }, "AES")
    private var erased = 0
    private val all = Keep.entries.toSet()
    private val sealed get() = SealedFile(file) { key }

    @Before
    fun setUp() {
        file = File(folder.root, "remembered")
    }

    private fun TestScope.open() =
        RememberedSites(sealed, this, StandardTestDispatcher(testScheduler), { erased++ }) { error(it) }

    @Test
    fun `a sealed file opens only unaltered and with its key`() {
        sealed.write("secret".toByteArray())
        val bytes = file.readBytes()
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("secret"))
        assertArrayEquals("secret".toByteArray(), sealed.read())
        sealed.write("secret".toByteArray())
        assertFalse("the same text must not look the same twice", bytes.contentEquals(file.readBytes()))

        file.writeBytes(bytes.also { it[20] = (it[20] + 1).toByte() })
        assertNull(sealed.read())
        sealed.write("secret".toByteArray())
        key = SecretKeySpec(ByteArray(32) { 8 }, "AES")
        assertNull(sealed.read())
    }

    @Test
    fun `a site comes back whole, and nothing of it can be read in the file`() = runTest {
        val sites = open()
        sites.set("example.com", all)
        sites.setCookies("example.com", JSONArray().put(JSONObject().put("name", "session").put("value", "token123")))
        sites.setStorage("example.com", "https://blog.example.com", JSONObject().put("progress", "42"))
        sites.setPlace("example.com", "https://blog.example.com/post", "A post", 900)
        advanceUntilIdle()
        val bytes = String(file.readBytes(), Charsets.ISO_8859_1)
        for (word in listOf("example", "token123", "progress", "post")) assertFalse(word, bytes.contains(word))

        val again = open()
        again.load()
        val site = again.siteFor("blog.example.com")!!
        assertEquals("token123", site.cookies.getJSONObject(0).getString("value"))
        assertEquals("42", site.storage.getValue("https://blog.example.com").getString("progress"))
        assertEquals(Place("https://blog.example.com/post", "A post", 900), site.latest)
        assertNull(again.siteFor("notexample.com"))
    }

    @Test
    fun `opening a page keeps its place, and the start page of a site does not hide it`() = runTest {
        val sites = open()
        sites.set("example.com", all)
        sites.setPlace("example.com", "https://example.com/post", "A post", 900)
        sites.setPlace("example.com", "https://example.com/post", "A post", null)
        sites.setPlace("example.com", "https://example.com/", "Home", null)
        assertEquals("https://example.com/post", sites.all.single().latest!!.url)
        assertEquals(900, sites.all.single().latest!!.scroll)
        advanceUntilIdle()
    }

    @Test
    fun `sites not asked for are never kept`() = runTest {
        val sites = open()
        sites.setPlace("other.org", "https://other.org/", "Other", 5)
        sites.setCookies("other.org", JSONArray().put(JSONObject()))
        advanceUntilIdle()
        assertTrue(sites.all.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `forgetting the last site, or all, leaves no file and no key`() = runTest {
        val sites = open()
        sites.set("example.com", all)
        advanceUntilIdle()
        assertTrue(file.exists())
        sites.remove("example.com")
        advanceUntilIdle()
        assertFalse(file.exists())
        assertEquals(1, erased)

        sites.set("example.com", all)
        advanceUntilIdle()
        // Cleared before the file has been read.
        val again = open()
        again.clear()
        advanceUntilIdle()
        assertTrue(again.all.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `only what was chosen is kept, and the rest is deleted when the choice changes`() = runTest {
        val sites = open()
        fun fill() {
            sites.setCookies("example.com", JSONArray().put(JSONObject().put("name", "session")))
            sites.setStorage("example.com", "https://example.com", JSONObject().put("progress", "42"))
            sites.setPlace("example.com", "https://example.com/post", "A post", 900)
        }
        sites.set("example.com", setOf(Keep.SIGN_IN))
        fill()
        advanceUntilIdle()
        var site = open().apply { load() }.all.single()
        assertEquals(setOf(Keep.SIGN_IN), site.keeps)
        assertEquals(1, site.cookies.length())
        assertTrue(site.storage.isEmpty() && site.places.isEmpty())

        sites.set("example.com", all)
        fill()
        sites.set("example.com", setOf(Keep.PAGES))
        advanceUntilIdle()
        site = open().apply { load() }.all.single()
        assertEquals(0, site.cookies.length())
        assertTrue(site.storage.isEmpty())
        assertEquals(900, site.latest!!.scroll)
    }

    @Test
    fun `a file from before there was a choice holds everything`() {
        val old = """{"sites":[{"name":"example.com","cookies":[],"storage":{},"places":[]}]}"""
        assertEquals(all, RememberedSites.decode(old).single().keeps)
    }

    @Test
    fun `a site's own voice is kept with it, whatever else is`() = runTest {
        val sites = open()
        val voice = SiteVoice(1.5f, mapOf("en" to "piper-ryan"))
        sites.set("example.com", all)
        sites.setVoice("example.com", voice)
        sites.setVoice("other.org", voice)
        sites.set("example.com", setOf(Keep.PAGES))
        advanceUntilIdle()
        assertEquals(voice, open().apply { load() }.all.single().voice)
        sites.setVoice("example.com", null)
        advanceUntilIdle()
        assertNull(open().apply { load() }.all.single().voice)
    }
}
