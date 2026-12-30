package com.abhinavxt.voicer

import android.app.Application
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.BrowseSettings
import com.abhinavxt.voicer.browser.ClearAfter
import com.abhinavxt.voicer.browser.Visited
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.ui.BarHider
import com.abhinavxt.voicer.ui.BetweenBars
import com.abhinavxt.voicer.ui.HistoryButton
import com.abhinavxt.voicer.ui.pullDown
import com.abhinavxt.voicer.ui.strokes
import com.abhinavxt.voicer.ui.theme.VoicerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xhdpi")
class BarsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `bars go when scrolling down, and come back when turning round or at the top`() {
        val hider = BarHider()
        fun scroll(vararg to: Int, byHand: Boolean = true) = to.forEach { hider.scrolled(it, byHand) }
        scroll(0, 10, 25)
        assertFalse("a little is nothing", hider.hidden)
        scroll(40, 300)
        assertTrue(hider.hidden)
        scroll(280, 310, 290)
        assertTrue("trembling", hider.hidden)
        scroll(270)
        assertFalse("turned round", hider.hidden)
        scroll(400)
        scroll(5, 0)
        assertFalse("at the top", hider.hidden)
        scroll(500, 900, byHand = false)
        assertFalse("the page moved itself", hider.hidden)
        scroll(910)
        assertFalse(hider.hidden)
        scroll(950)
        assertTrue(hider.hidden)
        scroll(400, byHand = false)
        assertTrue(hider.hidden)
    }

    @Test
    fun `bars lie on the page only when they can go`() {
        var overlap by mutableStateOf(true)
        var gone by mutableFloatStateOf(0f)
        var heights = 0 to 0
        compose.setContent {
            BetweenBars(
                overlap, { gone }, { top, bottom -> heights = top to bottom },
                top = { Box(Modifier.testTag("top").fillMaxWidth().height(60.dp)) },
                bottom = { Box(Modifier.testTag("bottom").fillMaxWidth().height(80.dp)) },
                belowTop = { Box(Modifier.testTag("below").size(10.dp)) },
                aboveBottom = { Box(Modifier.testTag("above").size(10.dp)) },
                modifier = Modifier.height(500.dp),
            ) { Box(Modifier.testTag("page").fillMaxSize()) }
        }
        fun at(tag: String, y: Int) = compose.onNodeWithTag(tag).assertTopPositionInRootIsEqualTo(y.dp)
        at("top", 0); at("bottom", 420); at("below", 60); at("above", 410)
        at("page", 0).assertHeightIsEqualTo(500.dp)
        assertEquals("in pixels, two to a dp", 120 to 160, heights)
        gone = 1f
        at("top", -60); at("bottom", 500); at("below", 0); at("above", 490)
        at("page", 0).assertHeightIsEqualTo(500.dp)
        overlap = false
        at("top", 0); at("bottom", 420)
        at("page", 60).assertHeightIsEqualTo(360.dp)
    }

    @Test
    fun `pulling far enough and letting go reloads, and nothing else does`() {
        var can = true
        var far = 0f
        val done = mutableListOf<Boolean>()
        compose.setContent {
            Box(
                Modifier.testTag("page").fillMaxSize()
                    .strokes({ true }, { it == listOf(Stroke.DOWN, Stroke.RIGHT) }, {}, {})
                    .pullDown({ can }, { far = it }, { done += it })
            ) { Box(Modifier.fillMaxSize().clickable { }) }
        }
        fun drag(vararg by: Pair<Int, Int>, last: TouchInjectionScope.() -> Unit = { up() }): List<Boolean> {
            done.clear()
            compose.onNodeWithTag("page").performTouchInput {
                down(center)
                for ((x, y) in by) repeat(10) { moveBy(Offset((x / 10f).dp.toPx(), (y / 10f).dp.toPx())) }
                last()
            }
            compose.waitForIdle()
            return done.toList()
        }
        assertEquals(listOf(true), drag(0 to 160))
        assertTrue(far >= 1f)
        assertEquals("not far enough", listOf(false), drag(0 to 80))
        assertEquals("thought better of it", false, drag(0 to 160, 0 to -100).last())
        assertEquals("up", emptyList<Boolean>(), drag(0 to -160))
        assertEquals("sideways", emptyList<Boolean>(), drag(160 to 0))
        assertEquals("a gesture", listOf(false), drag(0 to 160, 120 to 0))
        assertEquals("two fingers", listOf(false), drag(0 to 160) { down(1, topLeft); up(1); up() })
        assertEquals("broken off", false, drag(0 to 160) { cancel() }.last())
        assertEquals("selecting", emptyList<Boolean>(), drag(0 to 0) {
            advanceEventTime(600)
            repeat(10) { moveBy(Offset(0f, 16.dp.toPx())) }
            up()
        })
        can = false
        assertEquals("the page takes its time to answer", listOf(true), drag(0 to 100) {
            advanceEventTime(600)
            can = true
            repeat(10) { moveBy(Offset(0f, 6.dp.toPx())) }
            up()
        })
        can = false
        assertEquals("not at the top", emptyList<Boolean>(), drag(0 to 160))
    }

    @Test
    fun `holding Back lists the pages behind, and goes straight to one`() {
        val pages = listOf(Visited(1, "https://example.com/b", "Second"), Visited(0, "https://example.org/a", ""))
        var behind by mutableStateOf(emptyList<Visited>())
        val done = mutableListOf<Any>()
        compose.setContent {
            VoicerTheme {
                HistoryButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", true, behind, { behind = pages }, { done += "back" }, { done += it.at })
            }
        }
        val button = compose.onNodeWithContentDescription("Back")
        button.performClick()
        button.performTouchInput { longClick() }
        compose.onNodeWithText("Second").assertExists()
        compose.onNodeWithText("example.org", useUnmergedTree = false).performClick()
        assertEquals(listOf<Any>("back", 0), done)
        behind = emptyList()
        compose.onNodeWithText("Second").assertDoesNotExist()
    }

    @Test
    fun `how the bars, pulling and closing go is kept`() {
        fun saved() = BrowseSettings(RuntimeEnvironment.getApplication().getSharedPreferences("browsing", Context.MODE_PRIVATE))
        saved().run {
            assertTrue(hideBars && pullToReload)
            assertEquals("tabs are only closed if that is chosen", ClearAfter.NEVER, clearAfter)
            hideBars(false)
            pullToReload(false)
            clearAfter(ClearAfter.MINUTES_15)
        }
        assertFalse(saved().hideBars || saved().pullToReload)
        assertEquals(15, saved().clearAfter.minutes)
    }
}
