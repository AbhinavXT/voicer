package com.abhinavxt.voicer

import android.app.Application
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performTextReplacement
import com.abhinavxt.voicer.browser.Place
import com.abhinavxt.voicer.browser.RememberedSite
import com.abhinavxt.voicer.browser.Suggestion
import com.abhinavxt.voicer.browser.Tab
import com.abhinavxt.voicer.browser.suggestionsFor
import com.abhinavxt.voicer.ui.SuggestionList
import com.abhinavxt.voicer.browser.Undoable
import com.abhinavxt.voicer.ui.AddressBar
import com.abhinavxt.voicer.ui.TabStrip
import com.abhinavxt.voicer.ui.TabsSheet
import com.abhinavxt.voicer.ui.UndoBar
import com.abhinavxt.voicer.ui.swipeThrough
import com.abhinavxt.voicer.ui.theme.VoicerTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabsTest {
    @get:Rule val compose = createComposeRule()

    /** For looking at, as in [ScreensTest]. */
    private fun picture(name: String) {
        val folder = System.getenv("SCREENS") ?: return
        compose.waitForIdle()
        val view = ShadowDialog.getLatestDialog()?.window?.decorView
            ?: (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tab(id: Int) = Tab(id, GeckoSession(), null).apply {
        title = "Page $id"
        url = "https://site$id.example.com/"
    }

    @Test
    fun `swiping goes right to the next tab, left to the one before, and on past several`() {
        val tabs = mutableStateListOf(1, 2, 3, 4, 5)
        var current by mutableStateOf(2)
        val aims = mutableListOf<Int?>()
        var taps = 0
        compose.setContent {
            Box(
                Modifier.testTag("bar").fillMaxWidth().height(60.dp)
                    .swipeThrough({ tabs }, { current }, { aims += it }, { current = it })
            ) { Box(Modifier.fillMaxSize().clickable { taps++ }) }
        }
        /** Moves the finger by so many dp, bit by bit. */
        fun swipe(vararg by: Int, lift: Boolean = true) {
            aims.clear()
            compose.onNodeWithTag("bar").performTouchInput {
                down(center)
                for (part in by) repeat(20) { moveBy(Offset(part.dp.toPx() / 20, 0f)) }
                if (lift) up() else cancel()
            }
            compose.waitForIdle()
        }

        swipe(60)
        assertEquals("right", 3, current)
        swipe(-60)
        assertEquals("left", 2, current)
        swipe(150)
        assertEquals("three on, in one swipe", 5, current)
        assertEquals(listOf(2, 3, 4, 5, null), aims)
        swipe(60)
        assertEquals("there is nothing after the last", 5, current)
        swipe(-150, 150)
        assertEquals("back to where it began", 5, current)
        swipe(300, -60)
        assertEquals("past the end, turning back counts at once", 4, current)
        swipe(-150, lift = false)
        assertEquals("broken off", 4, current)
        assertNull(aims.last())
        assertEquals("none of these was a tap", 0, taps)

        compose.onNodeWithTag("bar").performClick()
        assertEquals(1, taps)
        tabs.removeAll { it != 4 }
        swipe(60)
        assertTrue("with one tab there is nowhere to go", aims.isEmpty())
    }

    @Test
    fun `the strip shows where the swipe has got to`() {
        val tabs = List(10, ::tab)
        var aimed by mutableStateOf(tabs[2])
        compose.setContent { VoicerTheme { Surface(Modifier.fillMaxSize()) { Box { TabStrip(tabs, aimed) } } } }
        compose.onNodeWithText("3 of 10").assertExists()
        picture("strip")
        aimed = tabs[9]
        compose.onNodeWithText("10 of 10").assertExists()
        compose.onNodeWithText("Page 9").assertIsDisplayed()
        picture("strip-end")
    }

    @Test
    fun `tabs are thrown out of the list, and had back`() {
        val tabs = mutableStateListOf(*Array(20, ::tab))
        val second = tabs[15]
        var closed by mutableStateOf<Tab?>(null)
        compose.setContent {
            VoicerTheme {
                TabsSheet(
                    tabs, second, null, closed, onOpen = {}, onCloseTab = { closed = it; tabs -= it },
                    onUndo = { tabs.add(15, closed!!); closed = null }, onNew = {}, onClear = {}, onClose = {},
                )
            }
        }
        compose.onNodeWithText("Page 15").assertIsDisplayed()
        fun swipe(by: Float) = compose.onNodeWithText("Page 15").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(by.dp.toPx() / 10, 0f), 50) }
            advanceEventTime(300)
            up()
        }
        swipe(60f)
        compose.waitForIdle()
        assertNull("not far enough", closed)
        swipe(-250f)
        compose.waitForIdle()
        assertEquals(second, closed)
        picture("tabs-undo")
        compose.onNodeWithContentDescription("Undo closing Page 15").assertIsDisplayed().performClick()
        compose.onNodeWithText("Page 15").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertDoesNotExist()
        picture("tabs")
    }

    @Test
    fun `the page says what was closed`() {
        var undone = 0
        compose.setContent { VoicerTheme { UndoBar(tab(7), { undone++ }) } }
        compose.onNodeWithText("Closed Page 7").assertExists()
        picture("undo")
        compose.onNodeWithText("Undo").performClick()
        assertEquals(1, undone)
    }

    @Test
    fun `holding the address offers to paste, and what was pasted waits for a go`() {
        var pasted by mutableStateOf<String?>(null)
        var editing by mutableStateOf(false)
        val steps = mutableListOf<Int>()
        val gone = mutableListOf<String>()
        val page = tab(1)
        val typed = mutableListOf<String>()
        var sites = 0
        compose.setContent {
            VoicerTheme {
                AddressBar(
                    page, editing, pasted, { editing = it }, { pasted = "some words"; editing = true }, { steps += it },
                    { sites++ }, { typed += it },
                    Modifier.fillMaxWidth(),
                ) { gone += it }
            }
        }
        val address = compose.onNodeWithText("site1.example.com")
        address.fetchSemanticsNode().config[SemanticsActions.CustomActions].forEach { it.action() }
        assertEquals(listOf(1, -1), steps)
        address.performTouchInput { longClick() }
        compose.onNodeWithText("Copy link").performClick()
        val board = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
        assertEquals(page.url, board.primaryClip?.getItemAt(0)?.text)
        address.performTouchInput { longClick() }
        compose.onNodeWithText("Paste and go").performClick()
        compose.onNodeWithText("some words").assertExists()
        assertTrue("nothing is sent unseen", gone.isEmpty())
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("some words"), gone)
        assertTrue("nothing was typed yet", typed.isEmpty())
        address.performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("other")
        assertEquals(listOf("other"), typed)
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithContentDescription("About this site").performClick()
        assertEquals(1, sites)
    }

    @Test
    fun `what is typed is looked for in open tabs, and in remembered sites if wanted`() {
        val tabs = List(8, ::tab)
        tabs[2].title = "News of the day"
        fun found(typed: String, sites: List<RememberedSite> = emptyList()) = suggestionsFor(typed, tabs, tabs[0], sites).map { it.title }
        assertEquals(listOf("News of the day"), found("day news"))
        assertEquals(listOf("Page 5"), found("site5.ex"))
        assertEquals("three at most", 3, found("example").size)
        for (typed in listOf("", " ", "e", "http", "Page 0", "news zebra")) assertTrue(typed, found(typed).isEmpty())

        val site = RememberedSite("blog.org", places = List(5) { Place("https://blog.org/$it", "Post $it", 0) })
        assertEquals("the latest first", listOf("Post 4", "Post 3"), found("post", listOf(site)))
        assertEquals(listOf("blog.org"), found("blog", listOf(site.copy(places = emptyList()))))
        val here = RememberedSite("example.com", places = listOf(Place(tabs[5].url, "Page 5", 0)))
        assertEquals("not twice", listOf("Page 5"), found("site5", listOf(here)))
        var picked: Suggestion? = null
        compose.setContent { VoicerTheme { SuggestionList(suggestionsFor("e", tabs, null, emptyList()) + suggestionsFor("page", tabs, null, listOf(here)), { picked = it }) } }
        picture("suggestions")
        compose.onNodeWithText("Page 1").performClick()
        assertEquals(tabs[1], picked?.tab)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `what can be undone ends after a while, or when the next takes its place`() = runTest {
        val ended = mutableListOf<String>()
        val closing = Undoable<String>(this, { 5_000 }) { ended += it }
        closing.hold("a")
        advanceTimeBy(4_000)
        assertEquals("a", closing.takeBack())
        advanceTimeBy(9_000)
        assertTrue(ended.isEmpty())
        closing.hold("b")
        closing.hold("c")
        assertEquals(listOf("b"), ended)
        advanceTimeBy(4_999)
        assertEquals("c", closing.waiting)
        advanceTimeBy(2)
        assertEquals(listOf("b", "c"), ended)
        assertNull(closing.takeBack())
        closing.hold("d")
        closing.finishNow()
        advanceTimeBy(9_000)
        assertEquals("only once", listOf("b", "c", "d"), ended)
    }
}
