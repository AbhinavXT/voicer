package com.abhinavxt.voicer.gesture

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.hypot

enum class Stroke(val arrow: String, val word: String) {
    UP("↑", "up"), DOWN("↓", "down"), LEFT("←", "left"), RIGHT("→", "right")
}

/** What a gesture can do. The names are saved, so they must not change. */
enum class GestureAction(val label: String) {
    PREVIOUS_TAB("Previous tab"),
    NEXT_TAB("Next tab"),
    CLOSE_TAB("Close tab"),
    NEW_TAB("New tab"),
    SHOW_TABS("Show all tabs"),
    BACK("Back"),
    FORWARD("Forward"),
    RELOAD("Reload"),
    TOP("Go to the top"),
    BOTTOM("Go to the bottom"),
    LISTEN("Listen, pause or go on"),
}

/** The user's gestures: strokes drawn without lifting the finger, such as up then left. */
class Gestures(private val prefs: SharedPreferences) {
    var on by mutableStateOf(prefs.getBoolean("on", true))
        private set
    var all by mutableStateOf(prefs.getString("all", null)?.let(::decode) ?: DEFAULTS)
        private set

    /** After what is saved has been replaced from a backup. */
    fun reload() {
        on = prefs.getBoolean("on", true)
        all = prefs.getString("all", null)?.let(::decode) ?: DEFAULTS
    }

    fun switch(on: Boolean) {
        this.on = on
        prefs.edit().putBoolean("on", on).apply()
    }

    /** Takes the place of what the same [strokes] did before. */
    fun put(strokes: List<Stroke>, action: GestureAction) = save(all + (strokes to action))

    fun remove(strokes: List<Stroke>) = save(all - setOf(strokes))

    private fun save(gestures: Map<List<Stroke>, GestureAction>) {
        all = gestures
        prefs.edit().putString("all", encode(gestures)).apply()
    }

    companion object {
        /** One stroke alone is how pages are scrolled. */
        const val FEWEST = 2
        const val MOST = 4

        private val DEFAULTS = mapOf(
            listOf(Stroke.UP, Stroke.LEFT) to GestureAction.PREVIOUS_TAB,
            listOf(Stroke.UP, Stroke.RIGHT) to GestureAction.NEXT_TAB,
            listOf(Stroke.DOWN, Stroke.RIGHT) to GestureAction.CLOSE_TAB,
        )

        internal fun encode(gestures: Map<List<Stroke>, GestureAction>) =
            gestures.entries.joinToString(";") { (strokes, action) -> strokes.joinToString(",") + "=" + action }

        internal fun decode(text: String): Map<List<Stroke>, GestureAction> = text.split(";").mapNotNull { one ->
            // One that a later version knows and this one does not must not cost the others.
            runCatching {
                val (strokes, action) = one.split("=")
                strokes.split(",").map(Stroke::valueOf) to GestureAction.valueOf(action)
            }.getOrNull()
        }.toMap()
    }
}

/**
 * Turns a finger's path into strokes. Fingers draw round corners and crooked lines, so slanted bits count for
 * nothing, and a direction counts only once it has been kept for [shortest].
 */
class StrokePath(private val shortest: Float, private var x: Float, private var y: Float) {
    var strokes: List<Stroke> = emptyList()
        private set
    /** Whether the finger is still where it came down. */
    var still = true
        private set

    private var direction: Stroke? = null
    private var length = 0f

    fun moveTo(toX: Float, toY: Float) {
        val dx = toX - x
        val dy = toY - y
        if (hypot(dx, dy) < shortest / 4) return
        still = false
        x = toX
        y = toY
        val now = when {
            abs(dx) > abs(dy) * CLEARLY -> if (dx > 0) Stroke.RIGHT else Stroke.LEFT
            abs(dy) > abs(dx) * CLEARLY -> if (dy > 0) Stroke.DOWN else Stroke.UP
            else -> return
        }
        val step = maxOf(abs(dx), abs(dy))
        length = if (now == direction) length + step else step
        direction = now
        if (length >= shortest && strokes.lastOrNull() != now) strokes = strokes + now
    }

    private companion object {
        const val CLEARLY = 1.5f
    }
}
