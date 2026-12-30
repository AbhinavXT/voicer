package com.abhinavxt.voicer

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.abhinavxt.voicer.browser.Keep
import com.abhinavxt.voicer.browser.Place
import com.abhinavxt.voicer.browser.RememberedSite
import com.abhinavxt.voicer.gesture.GestureAction
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.gesture.Stroke.DOWN
import com.abhinavxt.voicer.gesture.Stroke.LEFT
import com.abhinavxt.voicer.gesture.Stroke.RIGHT
import com.abhinavxt.voicer.gesture.Stroke.UP
import com.abhinavxt.voicer.ui.AskDialog
import com.abhinavxt.voicer.ui.Asking
import com.abhinavxt.voicer.ui.GestureHint
import com.abhinavxt.voicer.ui.GesturesSheet
import com.abhinavxt.voicer.ui.LockScreen
import com.abhinavxt.voicer.ui.RememberedSheet
import com.abhinavxt.voicer.ui.StartPage
import com.abhinavxt.voicer.ui.ThemeSheet
import com.abhinavxt.voicer.ui.VoiceSheet
import com.abhinavxt.voicer.ui.strokes
import com.abhinavxt.voicer.ui.theme.Accent
import com.abhinavxt.voicer.ui.theme.AppTheme
import com.abhinavxt.voicer.ui.theme.Look
import com.abhinavxt.voicer.ui.theme.SavedLook
import com.abhinavxt.voicer.ui.theme.VoicerTheme
import com.abhinavxt.voicer.tts.SpeechPlayer
import com.abhinavxt.voicer.tts.StoredVoiceSettings
import com.abhinavxt.voicer.tts.TtsEngine
import com.abhinavxt.voicer.tts.VoiceInfo
import com.abhinavxt.voicer.tts.VoiceSource
import com.abhinavxt.voicer.tts.VoiceStore
import kotlinx.coroutines.MainScope
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.ReadingQueue
import com.abhinavxt.voicer.browser.SealedFile
import com.abhinavxt.voicer.browser.SearchEngine
import com.abhinavxt.voicer.document.OpenDocument
import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.Word
import com.abhinavxt.voicer.tts.Words
import androidx.compose.ui.test.swipe
import com.abhinavxt.voicer.browser.LineSpacing
import com.abhinavxt.voicer.browser.Margins
import com.abhinavxt.voicer.browser.ReaderFont
import com.abhinavxt.voicer.browser.Tip
import com.abhinavxt.voicer.ui.DnsSheet
import com.abhinavxt.voicer.ui.MenuItem
import com.abhinavxt.voicer.ui.MenuSheet
import com.abhinavxt.voicer.ui.Option
import com.abhinavxt.voicer.ui.OptionGroup
import com.abhinavxt.voicer.ui.PlayerSheet
import com.abhinavxt.voicer.ui.SearchSheet
import com.abhinavxt.voicer.ui.SettingsScreen
import com.abhinavxt.voicer.ui.SiteSheet
import com.abhinavxt.voicer.ui.PlayerBar
import com.abhinavxt.voicer.ui.QueueSheet
import com.abhinavxt.voicer.ui.ReaderView
import com.abhinavxt.voicer.ui.WordsSheet
import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import com.abhinavxt.voicer.browser.Address
import com.abhinavxt.voicer.tts.ReadingOptions
import com.abhinavxt.voicer.tts.ReadingSite
import com.abhinavxt.voicer.tts.SiteVoice
import com.abhinavxt.voicer.tts.SkipBy
import com.abhinavxt.voicer.ui.ReadingSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.util.Locale

/** The app class itself would start the browser engine, which only runs on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = RuntimeEnvironment.getApplication()
    private val gestures by lazy { Gestures(context.getSharedPreferences("gestures", Context.MODE_PRIVATE)) }

    /** For looking at: SCREENS=folder ./gradlew :app:testDebugUnitTest */
    private fun picture(name: String) {
        val folder = System.getenv("SCREENS") ?: return
        compose.waitForIdle()
        val window = ShadowDialog.getLatestDialog()?.window
        val view = window?.decorView ?: (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // App lock

    private fun phoneLock(on: Boolean) =
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(on)

    @Test
    fun `the lock closes when the app is left, asks once, and opens only when passed`() {
        phoneLock(true)
        val shown = mutableListOf<Intent>()
        val lock = AppLock(context)
        assertFalse(lock.locked)
        assertTrue(lock.ask({ shown += it }) { lock.set(true) })
        lock.onAnswer(false)
        assertFalse("refused, so not turned on", lock.enabled)
        lock.ask({ shown += it }) { lock.set(true) }
        lock.onHidden()
        lock.onAnswer(true)
        assertTrue(lock.enabled && !lock.locked)

        shown.clear()
        lock.onHidden()
        assertTrue(lock.locked)
        lock.onShown { shown += it }
        lock.onHidden() // behind the phone's own check
        lock.onAnswer(false)
        lock.onShown { shown += it }
        assertEquals("a refusal must not bring the check straight back", 1, shown.size)
        assertTrue(lock.locked)
        lock.ask({ shown += it })
        lock.onAnswer(true)
        assertFalse(lock.locked)
        lock.onHidden()
        lock.onShown { shown += it }
        assertEquals("opened anew, it asks again", 3, shown.size)
    }

    @Test
    fun `the lock outlives the app, and needs a check to be turned off`() {
        phoneLock(true)
        AppLock(context).run { ask({}) { set(true) }; onAnswer(true) }
        val again = AppLock(context)
        assertTrue(again.locked)
        again.ask({}) { again.set(false) }
        again.onAnswer(false)
        assertTrue(again.locked && AppLock(context).enabled)
        phoneLock(false)
        assertFalse(again.ask({ error("there is nothing to show") }))
        assertTrue("removing the phone's lock must not open this one", again.locked)
    }

    @Test
    fun `without a screen lock the lock screen offers only to set one or erase`() {
        var canAsk by mutableStateOf(true)
        val done = mutableListOf<String>()
        compose.setContent {
            VoicerTheme { LockScreen(canAsk, { done += "unlock" }, { done += "set" }, { done += "erase" }) }
        }
        picture("lock")
        compose.onNodeWithText("Unlock").performClick()
        canAsk = false
        compose.onNodeWithText("Unlock").assertDoesNotExist()
        picture("lock-none")
        compose.onNodeWithText("Set a screen lock").performClick()
        compose.onNodeWithText("Clear everything and open").performClick()
        assertEquals(listOf("unlock", "set", "erase"), done)
    }

    // Gestures

    private class Page(context: Context) : View(context) {
        val touches = mutableListOf<Int>()
        override fun onTouchEvent(event: MotionEvent) = true.also { touches += event.actionMasked }
    }

    private fun TouchInjectionScope.draw(vararg strokes: Stroke, start: Offset = center) {
        down(start)
        for (stroke in strokes) repeat(10) {
            val by = 10.dp.toPx()
            moveBy(
                when (stroke) {
                    UP -> Offset(0f, -by)
                    DOWN -> Offset(0f, by)
                    LEFT -> Offset(-by, 0f)
                    RIGHT -> Offset(by, 0f)
                }
            )
        }
    }

    @Test
    fun `a gesture is taken from the page, and everything else is left to it`() {
        lateinit var page: Page
        var enabled = true
        var seen = emptyList<Stroke>()
        val done = mutableListOf<GestureAction?>()
        compose.setContent {
            Box(
                Modifier.fillMaxSize().testTag("page").strokes(
                    { enabled }, { it in gestures.all }, { seen = it }, { done += it?.let(gestures.all::get) },
                )
            ) { AndroidView({ Page(it).also { made -> page = made } }, Modifier.fillMaxSize()) }
        }
        fun touch(block: TouchInjectionScope.() -> Unit) {
            page.touches.clear()
            compose.onNodeWithTag("page").performTouchInput(block)
            compose.waitForIdle()
        }

        touch { draw(UP, LEFT); up() }
        assertEquals(listOf(GestureAction.PREVIOUS_TAB), done)
        assertEquals("the page must not see a tap or a fling", MotionEvent.ACTION_CANCEL, page.touches.last())

        done.clear()
        touch { draw(UP); up() }
        touch { draw(LEFT, UP); up() }
        touch { down(center); advanceEventTime(600); moveBy(Offset(0f, -300f)); moveBy(Offset(-300f, 0f)); up() }
        enabled = false
        touch { draw(UP, LEFT); up() }
        enabled = true
        assertTrue("scrolling, unknown strokes, text selection and gestures turned off", done.isEmpty())
        assertEquals(MotionEvent.ACTION_UP, page.touches.last())

        touch { draw(UP, LEFT, DOWN); up() }
        assertNull("going on to strokes that mean nothing calls it off", done.single())
        assertEquals(listOf(UP, LEFT, DOWN), seen)

        done.clear()
        touch { draw(UP, LEFT); down(1, topLeft); up(1); up() }
        assertNull("a second finger breaks it off", done.single())
    }

    @Test
    fun `a gesture is drawn, given an action, and removed`() {
        compose.setContent { VoicerTheme { GesturesSheet(gestures) {} } }
        picture("gestures")
        compose.onNodeWithText("Add a gesture").performClick()
        val pad = compose.onNodeWithText("Draw it here, for example up then left")
        pad.performTouchInput { draw(DOWN); up() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reload"))
        compose.onNodeWithText("Reload").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("down").performTouchInput { draw(DOWN, LEFT); up() }
        picture("new-gesture")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(GestureAction.RELOAD, gestures.all[listOf(DOWN, LEFT)])

        compose.onNodeWithContentDescription("Remove Close tab").performClick()
        val kept = Gestures(context.getSharedPreferences("gestures", Context.MODE_PRIVATE)).all
        assertNull(kept[listOf(DOWN, RIGHT)])
        assertEquals(3, kept.size)
    }

    // Remembering

    @Test
    fun `what to remember is chosen, and can be changed`() {
        var asking by mutableStateOf(Asking.Remember("example.com", null))
        val done = mutableListOf<Any>()
        compose.setContent {
            VoicerTheme {
                AskDialog(asking, {}, { site, keeps -> done += site to keeps }, { done += "forget $it" }, {})
            }
        }
        picture("remember")
        compose.onNodeWithText("Site data").performClick()
        compose.onNodeWithText("My pages").performClick()
        compose.onNodeWithText("Remember").performClick()
        assertEquals(listOf<Any>("example.com" to setOf(Keep.SIGN_IN)), done)
        compose.onNodeWithText("Sign-in").performClick()
        compose.onNodeWithText("Remember").assertIsNotEnabled()

        done.clear()
        asking = Asking.Remember("example.com", setOf(Keep.PAGES))
        compose.onNodeWithText("My pages").assertIsOn()
        compose.onNodeWithText("Sign-in").assertIsOff()
        compose.onNodeWithText("Forget site").performClick()
        assertEquals(listOf<Any>("forget example.com"), done)
        picture("remembered")
    }

    @Test
    fun `a remembered site is opened where it was left, or forgotten`() {
        val sites = listOf(
            RememberedSite("example.com", places = listOf(Place("https://blog.example.com/3", "Chapter three", 900))),
            RememberedSite("example.org", setOf(Keep.SIGN_IN)),
        )
        val done = mutableListOf<String>()
        compose.setContent { VoicerTheme { RememberedSheet(sites, { done += it }, { done += "forget $it" }, {}) } }
        picture("sites")
        compose.onNodeWithText("Chapter three").performClick()
        compose.onNodeWithContentDescription("Forget example.org").performClick()
        assertEquals(listOf("https://blog.example.com/3", "forget example.org"), done)
    }

    @Test
    fun `the hint names the gesture`() {
        compose.setContent { VoicerTheme { GestureHint(listOf(UP, LEFT), GestureAction.CLOSE_TAB) } }
        compose.onNodeWithContentDescription("up then left").assertExists()
        compose.onNodeWithText("Close tab").assertExists()
    }

    // Themes

    @Test
    fun `a theme is picked, applies at once and is kept`() {
        fun saved() = SavedLook(context.getSharedPreferences("look", Context.MODE_PRIVATE))
        val now = saved()
        compose.setContent {
            VoicerTheme(now.look) { ThemeSheet(now.look, now::change) {} }
        }
        picture("theme-default")
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Teal"))
        compose.onNodeWithText("Teal").performClick()
        assertEquals(Accent.TEAL, saved().look.accent)
        compose.onNodeWithText("Nord").performClick()
        compose.onNodeWithText("Accent colour").assertDoesNotExist()
        picture("theme-nord")
        list.performScrollToNode(hasText("Custom"))
        compose.onNodeWithText("Custom").performClick()
        compose.onNodeWithContentDescription("Background F5F0E8").performClick()
        compose.onNodeWithContentDescription("Text 5F4B32").performClick()
        compose.onNodeWithText("Your own").assertExists()
        picture("theme-custom")
        assertEquals(now.look, saved().look)
        assertEquals(AppTheme.CUSTOM, saved().look.theme)
        compose.onNodeWithContentDescription("Text automatic").performClick()
        assertNull(saved().look.text)
    }

    @Test
    fun `the start page in every theme`() {
        var look by mutableStateOf(Look())
        compose.setContent {
            VoicerTheme(look) {
                androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
                    StartPage(true, {}, {}, {})
                }
            }
        }
        for (theme in AppTheme.entries) {
            look = Look(theme)
            picture("start-$theme")
        }
        compose.onNodeWithText("Choose a voice", substring = true).assertExists()
    }

    // Voices

    @Test
    fun `each maker's voices have a place of their own`() {
        val engine = object : TtsEngine {
            override fun prepare(onReady: (String?) -> Unit) = onReady(null)
            override fun voices(language: Locale?, allowOnline: Boolean) =
                listOf(VoiceInfo("n", "United Kingdom Emma · female, Kokoro 1.0", Locale.UK, false, VoiceSource.KOKORO)) +
                    VoiceInfo("r", "United States Ryan · male, Piper, high", Locale.US, false, VoiceSource.PIPER) +
                    listOf("Blake", "Avery", "Quinn", "Rowan", "Casey", "Morgan").map {
                        VoiceInfo("g$it", "United States $it · Google", Locale.US, false, VoiceSource.GOOGLE)
                    } + VoiceInfo("p", "United States Riley · phone voice", Locale.US, false)
            override fun setVoice(id: String) = true
            override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) = Unit
            override fun stop() = Unit
        }
        val scope = MainScope()
        val settings = StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE))
        settings.setVoiceFor(Locale.getDefault().language, "gMorgan")
        val player = SpeechPlayer(engine, settings, scope) {}
        compose.setContent { VoicerTheme { VoiceSheet(player, VoiceStore(File(context.filesDir, "v"), scope)) {} } }
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Piper"))
        list.performScrollToNode(hasText("United States Morgan"))
        picture("voices")
        list.performScrollToNode(hasText("Show all 6"))
        compose.onNodeWithText("Show all 6").performClick()
        list.performScrollToNode(hasText("United States Casey"))
        compose.onNodeWithText("United States Casey").performClick()
        assertEquals("gCasey", settings.voiceFor(Locale.getDefault().language))
        list.performScrollToNode(hasText("This phone's own"))
        picture("voices-end")
    }

    // Listening

    private val quiet = object : TtsEngine {
        val spoken = mutableListOf<String>()
        override fun prepare(onReady: (String?) -> Unit) = onReady(null)
        override fun voices(language: Locale?, allowOnline: Boolean) = listOf(VoiceInfo("v", "v", Locale.US, false))
        override fun setVoice(id: String) = true
        override fun speak(text: String, speed: Float, pitch: Float, listener: TtsEngine.Listener) { spoken += text }
        override fun stop() = Unit
    }

    @Test
    fun `text on its own is marked, resized, and read on from a tap`() {
        val document = OpenDocument(
            "Title", "en", listOf(Block(0, "Chapter", heading = true)) + (1..40).map { Block(it, "Paragraph $it is here. It goes on.") },
        )
        val settings = BrowseSettings(context.getSharedPreferences("browsing", Context.MODE_PRIVATE))
        val player = SpeechPlayer(quiet, StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE)), MainScope()) {}
        compose.setContent { VoicerTheme { ReaderView(document, settings, onTap = player::goTo) } }
        player.play(player.begin(), document.text(true), document)
        player.goTo(1, 0)
        picture("reader")
        compose.onNodeWithText("Paragraph 3 is here. It goes on.").performTouchInput { click(centerLeft) }
        assertEquals("Paragraph 3 is here.", quiet.spoken.last())
        player.goTo(30, 0)
        compose.waitForIdle()
        compose.onNodeWithText("Paragraph 30 is here. It goes on.").assertExists()
        compose.onNodeWithContentDescription("How the text looks").performClick()
        compose.onNodeWithContentDescription("Larger text").performClick()
        assertTrue(settings.textSize > 1f)
        compose.onNodeWithText("Serif").performClick()
        compose.onNodeWithContentDescription("Lines: Wide").performClick()
        compose.onNodeWithContentDescription("Margins: Narrow").performClick()
        picture("reader-comfort")
        BrowseSettings(context.getSharedPreferences("browsing", Context.MODE_PRIVATE)).run {
            assertEquals(Triple(ReaderFont.SERIF, LineSpacing.WIDE, Margins.NARROW), Triple(readerFont, lineSpacing, margins))
        }
        compose.onNodeWithContentDescription("Done").performClick()
        compose.onNodeWithContentDescription("Larger text").assertDoesNotExist()
        player.stop()
        assertNull(document.mark)
    }

    @Test
    fun `the player shows the time left, and skips`() {
        val player = SpeechPlayer(quiet, StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE)), MainScope()) {}
        val document = OpenDocument("Title", "en", (0..200).map { Block(it, "This is paragraph $it, which says a little.") })
        player.play(player.begin(), document.text(true), document)
        var next = 0
        var full by mutableStateOf(false)
        compose.setContent {
            VoicerTheme {
                val speech = player.state.collectAsState().value
                Box(Modifier.testTag("bar")) { PlayerBar(speech, player, null) { full = true } }
                if (full) PlayerSheet(speech, player, {}, { next++ }) { full = false }
            }
        }
        picture("player-bar")
        compose.onNodeWithTag("bar").performTouchInput { swipe(center, center - Offset(0f, 60.dp.toPx())) }
        assertTrue("swiped up", full)
        compose.onNodeWithContentDescription("Next paragraph").performClick()
        assertEquals("This is paragraph 1, which says a little.", quiet.spoken.last())
        compose.onNodeWithText("Sentence 2 of 201").assertExists()
        compose.onNodeWithText("This is paragraph 1, which says a little.").assertExists()
        picture("player")
        compose.onNodeWithText("This is paragraph 2, which says a little.").performClick()
        assertEquals("This is paragraph 2, which says a little.", quiet.spoken.last())
        compose.onNodeWithContentDescription("Faster").performScrollTo().performClick()
        assertEquals(1.1f, player.settings.speed)
        compose.onNodeWithContentDescription("Next page, or next in the queue").performScrollTo().performClick()
        assertEquals(1, next)
        player.setSleepAtEnd()
        compose.onNodeWithText("then stops", substring = true).assertExists()
    }

    @Test
    fun `a heading is gone to from the player`() {
        val player = SpeechPlayer(quiet, StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE)), MainScope()) {}
        val blocks = (0..5).flatMap { listOf(Block(it * 2, "Chapter $it", heading = true), Block(it * 2 + 1, "Some text. More of it.")) }
        val document = OpenDocument("Title", "en", blocks)
        player.play(player.begin(), document.text(true), document)
        assertEquals(List(6) { it * 3 to "Chapter $it" }, player.headings())
        compose.setContent { VoicerTheme { PlayerSheet(player.state.collectAsState().value, player, {}, {}) {} } }
        compose.onNodeWithText("Headings").performScrollTo().performClick()
        picture("headings")
        compose.onNodeWithText("Chapter 4").performClick()
        assertEquals("Chapter 4", quiet.spoken.last())
        compose.onNodeWithText("Chapter 5").assertDoesNotExist()
    }

    @Test
    fun `settings are found by what they are about`() {
        val pressed = mutableListOf<String>()
        fun option(title: String, detail: String, words: String = "", checked: Boolean? = null) =
            Option(title, detail, words, checked) { pressed += title }
        val groups = listOf(
            OptionGroup("Privacy", listOf(option("Block ads", "By a list", checked = true), option("Look up sites with", "Quad9", "dns"))),
            OptionGroup("Look", listOf(option("Theme", "Default", "dark night"))),
        )
        compose.setContent { VoicerTheme { SettingsScreen(groups) {} } }
        picture("settings")
        compose.onNodeWithText("Block ads").assertIsOn().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("DNS")
        compose.onNodeWithText("Look up sites with").performClick()
        compose.onNodeWithText("Theme").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear the search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("look night")
        compose.onNodeWithText("Theme").performClick()
        assertEquals(listOf("Block ads", "Look up sites with", "Theme"), pressed)
        compose.onNode(hasSetTextAction()).performTextInput(" zebra")
        compose.onNodeWithText("Nothing found").assertExists()
    }

    @Test
    fun `the menu closes, and does what was chosen`() {
        val done = mutableListOf<String>()
        fun item(text: String, enabled: Boolean = true, checked: Boolean? = null, danger: Boolean = false) =
            MenuItem(text, R.drawable.ic_text_only, enabled, checked, danger) { done += text }
        compose.setContent {
            VoicerTheme {
                MenuSheet(
                    listOf(item("Text only", checked = true), item("Find in page"), item("Share", enabled = false), item("Listen later")),
                    listOf(
                        listOf("New tab", "Open a file", "Listen from the top", "Listening queue").map { item(it) },
                        listOf(item("Translate"), item("Desktop site", checked = false), item("Remember this site"), item("Copy link")),
                        listOf(item("Settings"), item("Clear everything", danger = true)),
                    ),
                ) { done += "closed" }
            }
        }
        picture("menu")
        compose.onNodeWithText("Text only").assertIsOn().performClick()
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithText("Desktop site").assertIsOff().performClick()
        assertEquals(listOf("closed", "Text only", "closed", "Desktop site"), done)
    }

    @Test
    fun `a site's data is deleted only after a question`() {
        var cleared = 0
        val ads = mutableListOf<Boolean>()
        compose.setContent {
            VoicerTheme { SiteSheet("example.com", true, 12, false, false, { ads += it }, {}, { cleared++ }) {} }
        }
        compose.onNodeWithText("12 requests to ads and trackers stopped").assertExists()
        picture("site")
        compose.onNodeWithText("Allow ads on this site").performClick()
        assertEquals(listOf(true), ads)
        compose.onNodeWithText("Delete this site's data").performClick()
        assertEquals(0, cleared)
        compose.onNodeWithText("Delete").performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun `a tip is kept as seen until they are wanted again`() {
        fun saved() = BrowseSettings(context.getSharedPreferences("browsing", Context.MODE_PRIVATE))
        saved().seen(Tip.PLAYER)
        saved().seen(Tip.HOLD_BACK)
        assertEquals(setOf(Tip.PLAYER, Tip.HOLD_BACK), saved().tipsSeen)
        saved().showTipsAgain()
        assertTrue(saved().tipsSeen.isEmpty())
    }

    @Test
    fun `the queue is played, sorted and emptied`() {
        val queue = ReadingQueue()
        assertTrue(queue.add("First", "https://example.com/1") && queue.add("Second", "https://example.com/2"))
        assertFalse("twice", queue.add("First", "https://example.com/1"))
        val played = mutableListOf<String>()
        compose.setContent { VoicerTheme { QueueSheet(queue.all, { played += it.title }, queue::moveUp, queue::remove) {} } }
        picture("queue")
        compose.onNodeWithContentDescription("Move Second up").performClick()
        assertEquals(listOf("Second", "First"), queue.all.map { it.title })
        compose.onNodeWithText("First").performClick()
        compose.onNodeWithContentDescription("Remove Second").performClick()
        assertEquals("First", queue.next()?.title)
        assertNull(queue.next())
        assertEquals(listOf("First"), played)
    }

    @Test
    fun `words are taught, kept encrypted, and forgotten`() {
        val key = javax.crypto.spec.SecretKeySpec(ByteArray(32), "AES")
        val file = File(context.filesDir, "words")
        val dispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        fun words() = Words(SealedFile(file) { key }, kotlinx.coroutines.CoroutineScope(dispatcher), dispatcher) { error(it) }
        val words = words()
        compose.setContent { VoicerTheme { WordsSheet(words.all, words::set, words::remove) {} } }
        compose.onNodeWithText("Written").performTextInput("Siobhan")
        compose.onNodeWithText("Said").performTextInput("Shi vawn")
        compose.onNodeWithText("Add").performClick()
        picture("words")
        assertEquals(listOf(Word("Siobhan", "Shi vawn")), words().all)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("Siobhan"))
        compose.onNodeWithContentDescription("Remove Siobhan").performClick()
        assertFalse(file.exists())
    }

    @Test
    fun `searches can go to a server of one's own`() {
        fun saved() = BrowseSettings(context.getSharedPreferences("browsing", Context.MODE_PRIVATE))
        val now = saved()
        val asked = mutableListOf<String?>()
        var dns by mutableStateOf(false)
        compose.setContent { VoicerTheme { if (dns) DnsSheet(now, { asked += now.dnsAddress }) {} else SearchSheet(now) {} } }
        picture("search")
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Your own"))
        compose.onNodeWithText("Your own").performClick()
        assertEquals(SearchEngine.DUCKDUCKGO.address, saved().searchAddress)
        list.performScrollToNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("https://s.example.org/?q=%s")
        assertEquals("https://s.example.org/?q=%s", saved().searchAddress)

        dns = true
        compose.waitForIdle()
        list.performScrollToNode(hasText("Quad9"))
        picture("dns")
        compose.onNodeWithText("Quad9").performClick()
        assertEquals("https://dns.quad9.net/dns-query", saved().dnsAddress)
        list.performScrollToNode(hasText("Any server for DNS over HTTPS"))
        compose.onNodeWithText("Any server for DNS over HTTPS").performClick()
        assertNull("nothing typed yet", saved().dnsAddress)
        list.performScrollToNode(hasText("Address of the server"))
        compose.onNodeWithText("Address of the server").performTextInput("http://dns.example.org")
        assertNull("not encrypted", saved().dnsAddress)
        saved().run { askOwnDns("https://dns.example.org/q"); assertEquals("https://dns.example.org/q", dnsAddress) }
        assertEquals(listOf("https://dns.quad9.net/dns-query", null, null), asked)
    }

    @Test
    fun `what is read is chosen, and kept`() {
        fun saved() = StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE))
        val now = saved()
        compose.setContent { VoicerTheme { ReadingSheet(now, { now.reading = it }) {} } }
        picture("reading")
        compose.onNodeWithText("Skip code").performClick()
        compose.onNodeWithText("Skip citation marks").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("The page"))
        compose.onNodeWithText("The page").performClick()
        assertEquals(ReadingOptions(skipCode = true, skipCitations = false), saved().reading)
        assertEquals(SkipBy.PAGE, saved().skipBy)
    }

    @Test
    fun `a remembered site is given a speed of its own`() {
        val site = object : ReadingSite {
            override val name = "example.com"
            override var voice: SiteVoice? = null
        }
        val scope = MainScope()
        val player = SpeechPlayer(quiet, StoredVoiceSettings(context.getSharedPreferences("voice", Context.MODE_PRIVATE)), scope) {}
        player.site = { site }
        val document = OpenDocument("Title", "en", listOf(Block(0, "One.")))
        player.play(player.begin(), document.text(true), document)
        compose.setContent { VoicerTheme { VoiceSheet(player, VoiceStore(File(context.filesDir, "v"), scope)) {} } }
        compose.onNodeWithText("Only for example.com").assertIsOff().performClick()
        compose.onNodeWithText("Only for example.com").assertIsOn()
        picture("site-voice")
        assertEquals(SiteVoice(1f, mapOf("en" to "v")), site.voice)
    }

    // From outside the app

    @Test
    fun `copied text is read, but not a password`() {
        val said = mutableListOf<String>()
        fun copied() = copiedText(context, { said += it }) { Address.link(it) != null }
        val board = context.getSystemService(ClipboardManager::class.java)
        assertNull(copied())
        board.setPrimaryClip(ClipData.newPlainText("", "Some words"))
        assertEquals("Some words", copied())
        fun secret(text: String) = board.setPrimaryClip(
            ClipData.newPlainText("", text).apply {
                description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
            }
        )
        secret("hunter2")
        assertNull(copied())
        secret("https://example.com/a")
        assertEquals("https://example.com/a", copied())
        assertEquals(2, said.size)
    }

    @Test
    fun `every shortcut leads to something the app knows`() {
        val parser = context.resources.getXml(R.xml.shortcuts)
        val android = "http://schemas.android.com/apk/res/android"
        val actions = mutableListOf<String>()
        while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != org.xmlpull.v1.XmlPullParser.START_TAG || parser.name != "intent") continue
            actions += parser.getAttributeValue(android, "action")
            assertEquals(ShortcutActivity::class.java.name, parser.getAttributeValue(android, "targetClass"))
            assertEquals(context.packageName, parser.getAttributeValue(android, "targetPackage"))
        }
        assertEquals(Shortcut.entries.map { it.action }, actions)
    }
}
