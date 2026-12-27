package com.abhinavxt.voicer

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.abhinavxt.voicer.backup.Backup
import com.abhinavxt.voicer.backup.PasswordFile
import com.abhinavxt.voicer.browser.Keep
import com.abhinavxt.voicer.browser.RememberedSites
import com.abhinavxt.voicer.browser.SealedFile
import com.abhinavxt.voicer.tts.SiteVoice
import com.abhinavxt.voicer.tts.Word
import com.abhinavxt.voicer.tts.Words
import com.abhinavxt.voicer.ui.BackupSheet
import com.abhinavxt.voicer.ui.theme.VoicerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
class BackupTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val compose = createComposeRule()

    /** A phone of its own, on which everything is done at once. */
    private inner class Phone(private val name: String) {
        private val now = Dispatchers.Unconfined
        private val scope = CoroutineScope(now)
        private fun sealed(file: String) = SealedFile(File(folder.root, "$name-$file")) { SecretKeySpec(name.padEnd(32).toByteArray(), "AES") }
        val said = mutableListOf<String>()
        val steps = mutableListOf<String>()
        val sites = RememberedSites(sealed("sites"), scope, now) { said += it }
        val words = Words(sealed("words"), scope, now) { said += it }
        fun prefs(of: String): SharedPreferences =
            RuntimeEnvironment.getApplication().getSharedPreferences("$name-$of", Context.MODE_PRIVATE)
        val backup = Backup(
            sites, words, listOf("look", "voice", "gestures", "browsing").associateWith(::prefs), scope,
            { steps += "close" }, { steps += "reload" }, now,
        ) { said += it }

        fun file(password: String): ByteArray {
            backup.make(password)
            return ByteArrayOutputStream().also { out -> backup.save({ out }, {}) }.toByteArray()
        }
    }

    @Test
    fun `everything comes over to another phone`() = runBlocking {
        val old = Phone("old")
        old.sites.set("example.com", Keep.entries.toSet())
        old.sites.setCookies("example.com", JSONArray().put(JSONObject().put("name", "session").put("value", "token123")))
        old.sites.setVoice("example.com", SiteVoice(1.5f, mapOf("en" to "v")))
        old.words.set(Word("Siobhan", "Shi vawn"))
        old.prefs("look").edit().putString("theme", "NORD").putInt("seed", -5).apply()
        old.prefs("voice").edit().putFloat("speed", 1.7f).putString("voice_en", "v").putBoolean("skip_code", true).putInt("odd", 1).apply()
        val file = old.file("correct horse")
        assertEquals(listOf("Backup saved"), old.said)
        for (word in listOf("example", "token123", "Siobhan", "NORD")) assertFalse(word, String(file, Charsets.ISO_8859_1).contains(word))

        val new = Phone("new")
        new.sites.set("own.org", setOf(Keep.PAGES))
        new.words.set(Word("siobhan", "wrong"))
        new.words.set(Word("Mine", "My own"))
        new.prefs("voice").edit().putFloat("pitch", 2f).apply()
        new.backup.open { file.inputStream() }
        new.backup.restore("wrong horse")
        assertNotNull(new.backup.problem)
        assertTrue("nothing may be touched before the password is right", new.steps.isEmpty())

        new.backup.restore("correct horse")
        assertNull(new.backup.opened)
        assertEquals(listOf("close", "reload"), new.steps)
        assertEquals(listOf("own.org", "example.com"), new.sites.all.map { it.name })
        val site = new.sites.siteFor("example.com")!!
        assertEquals("token123", site.cookies.getJSONObject(0).getString("value"))
        assertEquals(SiteVoice(1.5f, mapOf("en" to "v")), site.voice)
        assertEquals(listOf(Word("Mine", "My own"), Word("Siobhan", "Shi vawn")), new.words.all)
        assertEquals("NORD", new.prefs("look").getString("theme", null))
        assertEquals(-5, new.prefs("look").getInt("seed", 0))
        assertEquals(mapOf("speed" to 1.7f, "voice_en" to "v", "skip_code" to true), new.prefs("voice").all)
    }

    @Test
    fun `a file opens only whole and with its password`() {
        val file = PasswordFile.seal("secret".toByteArray(), "one")
        assertArrayEquals("secret".toByteArray(), PasswordFile.open(file, "one"))
        assertThrows(PasswordFile.WrongPassword::class.java) { PasswordFile.open(file, "two") }
        for (at in listOf(15, 30, file.lastIndex)) {
            val other = file.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertTrue("byte $at", runCatching { PasswordFile.open(other, "one") }.isFailure)
        }
        assertThrows(PasswordFile.NotOne::class.java) { PasswordFile.open("something else".toByteArray(), "one") }
        val weak = file.copyOf().also { it[8] = 0; it[9] = 0; it[10] = 0; it[11] = 1 }
        assertFalse(PasswordFile.isOne(weak))
    }

    @Test
    fun `settings of the wrong kind are left out`() {
        assertTrue(Backup.fits("voice", "speed", 1f) && Backup.fits("voice", "dialogue_en", "v"))
        assertFalse(Backup.fits("voice", "speed", "fast") || Backup.fits("voice", "speed", Float.NaN))
        assertFalse(Backup.fits("lock", "enabled", false) || Backup.fits("look", "seed", "red") || Backup.fits("voice", "x", "v"))
    }

    @Test
    fun `what is no backup, or cannot be saved, is said`() {
        val phone = Phone("p")
        phone.backup.open { "text".byteInputStream() }
        assertNull(phone.backup.opened)
        var discarded = false
        phone.backup.make("0123456789")
        phone.backup.save({ throw IOException() }, { discarded = true })
        assertTrue(discarded)
        assertEquals(listOf("This is not a backup made by Voicer", "The backup could not be saved"), phone.said)
    }

    @Test
    fun `a backup needs a long password, typed twice`() {
        compose.setContent { VoicerTheme { BackupSheet(Phone("s").backup) {} } }
        val make = compose.onNodeWithText("Make a backup")
        compose.onNodeWithText("Password").performTextInput("0123456789")
        make.assertIsNotEnabled()
        compose.onNodeWithText("Password again").performTextInput("0123456789")
        make.assertIsEnabled()
    }
}
