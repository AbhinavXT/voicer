package com.abhinavxt.voicer

import com.abhinavxt.voicer.gesture.GestureAction
import com.abhinavxt.voicer.gesture.Gestures
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.gesture.Stroke.DOWN
import com.abhinavxt.voicer.gesture.Stroke.LEFT
import com.abhinavxt.voicer.gesture.Stroke.RIGHT
import com.abhinavxt.voicer.gesture.Stroke.UP
import com.abhinavxt.voicer.gesture.StrokePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GesturesTest {
    /** Draws through [points] in steps of 5, with a shaking hand. */
    private fun draw(vararg points: Pair<Float, Float>): List<Stroke> {
        val path = StrokePath(48f, points[0].first, points[0].second)
        for ((from, to) in points.toList().zipWithNext()) {
            val steps = (maxOf(kotlin.math.abs(to.first - from.first), kotlin.math.abs(to.second - from.second)) / 5).toInt()
            for (i in 1..steps) {
                val shake = if (i % 2 == 0) 1.5f else -1.5f
                path.moveTo(
                    from.first + (to.first - from.first) * i / steps + shake,
                    from.second + (to.second - from.second) * i / steps + shake,
                )
            }
        }
        return path.strokes
    }

    @Test
    fun `corners make strokes`() {
        assertEquals(listOf(UP, LEFT), draw(200f to 300f, 200f to 150f, 60f to 150f))
        assertEquals(listOf(DOWN, RIGHT, UP), draw(0f to 0f, 0f to 100f, 100f to 100f, 100f to 0f))
        assertEquals(listOf(UP, DOWN), draw(0f to 200f, 0f to 50f, 0f to 200f))
    }

    @Test
    fun `scrolling is one stroke, even when it is crooked`() {
        assertEquals(listOf(UP), draw(200f to 400f, 230f to 250f, 200f to 100f))
        // The thumb drifts aside at the end, but not far.
        assertEquals(listOf(UP), draw(200f to 400f, 200f to 150f, 235f to 145f))
        assertTrue(draw(0f to 0f, 200f to 200f).isEmpty())
    }

    @Test
    fun `a round corner is still a corner`() {
        val path = StrokePath(48f, 200f, 400f)
        for (y in 395 downTo 200 step 5) path.moveTo(200f, y.toFloat())
        for (i in 1..10) {
            val turn = i / 10f * PI / 2
            path.moveTo((160 + 40 * cos(turn)).toFloat(), (200 - 40 * sin(turn)).toFloat())
        }
        for (x in 155 downTo 60 step 5) path.moveTo(x.toFloat(), 160f)
        assertEquals(listOf(UP, LEFT), path.strokes)
    }

    @Test
    fun `a resting finger is still`() {
        val path = StrokePath(48f, 10f, 10f)
        path.moveTo(14f, 12f)
        assertTrue(path.still)
        path.moveTo(30f, 12f)
        assertFalse(path.still)
    }

    @Test
    fun `gestures are saved, and an unknown one does not cost the others`() {
        val mine = mapOf(
            listOf(UP, LEFT) to GestureAction.CLOSE_TAB,
            listOf(DOWN, RIGHT, UP) to GestureAction.LISTEN,
        )
        assertEquals(mine, Gestures.decode(Gestures.encode(mine)))
        assertEquals(mine, Gestures.decode(Gestures.encode(mine) + ";UP,RIGHT=FLY"))
        assertTrue(Gestures.decode(Gestures.encode(emptyMap())).isEmpty())
    }
}
