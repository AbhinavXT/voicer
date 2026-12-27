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
}
