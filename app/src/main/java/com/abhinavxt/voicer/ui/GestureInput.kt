package com.abhinavxt.voicer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.gesture.Stroke
import com.abhinavxt.voicer.gesture.StrokePath

/**
 * Watches one-finger strokes on their way to what is underneath. Once [claims] says yes to them, the touch is taken
 * from there: a page stops scrolling, and nothing in it is tapped. [onChange] then follows the strokes, and
 * [onDone] is told of the last ones, or null if the touch was broken off.
 */
@Composable
fun Modifier.strokes(
    enabled: () -> Boolean,
    claims: (List<Stroke>) -> Boolean,
    onChange: (List<Stroke>) -> Unit,
    onDone: (List<Stroke>?) -> Unit,
): Modifier {
    // The watching goes on while these are replaced.
    val isEnabled by rememberUpdatedState(enabled)
    val claim by rememberUpdatedState(claims)
    val changed by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    return pointerInput(Unit) {
        awaitEachGesture { follow({ isEnabled() }, { claim(it) }, { changed(it) }, { done(it) }) }
    }
}

private suspend fun AwaitPointerEventScope.follow(
    enabled: () -> Boolean,
    claims: (List<Stroke>) -> Boolean,
    onChange: (List<Stroke>) -> Unit,
    onDone: (List<Stroke>?) -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    if (!enabled()) return
    val path = StrokePath(SHORTEST.toPx(), down.position.x, down.position.y)
    var claimed = false
    if (claims(emptyList())) {
        claimed = true
        down.consume()
    }
    try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.first()
            val elapsed = change.uptimeMillis - down.uptimeMillis
            // Two fingers zoom; a finger that rests first selects text; a slow one is reading.
            if (event.changes.size > 1) break
            if (!claimed && (elapsed > SLOWEST || path.still && elapsed > RESTING)) break
            val before = path.strokes
            path.moveTo(change.position.x, change.position.y)
            if (!claimed && path.strokes != before) claimed = claims(path.strokes)
            if (claimed) {
                change.consume()
                if (path.strokes != before) onChange(path.strokes)
            }
            if (!change.pressed) {
                if (claimed) onDone(path.strokes)
                claimed = false
                break
            }
        }
    } finally {
        if (claimed) onDone(null)
    }
}

private val SHORTEST = 48.dp
private const val SLOWEST = 1500L
private const val RESTING = 350L
