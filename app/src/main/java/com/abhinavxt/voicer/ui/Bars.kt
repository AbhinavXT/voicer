package com.abhinavxt.voicer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Decides from how a page is scrolled whether the bars should be out of its way. */
class BarHider {
    var hidden by mutableStateOf(false)
        private set
    /** Where the page last turned round. */
    private var turned = 0

    /** [y] is in the page's own pixels. Only [byHand] can scrolling hide the bars: a page that moves itself does not. */
    fun scrolled(y: Int, byHand: Boolean) {
        turned = when {
            y <= 0 || !byHand -> y
            hidden -> maxOf(turned, y)
            else -> minOf(turned, y)
        }
        if (y <= 0) hidden = false
        else if (abs(y - turned) > ENOUGH) {
            hidden = !hidden
            turned = y
        }
    }

    fun show() {
        hidden = false
    }

    private companion object {
        const val ENOUGH = 32
    }
}

/**
 * The [page] between the bars. With [overlap], it takes all the room and the bars lie on it, so that they can go
 * without its being laid out anew; [hidden] says how far they are gone, from 0 to 1. It is only asked while placing.
 */
@Composable
fun BetweenBars(
    overlap: Boolean,
    hidden: () -> Float,
    /** The heights of the bars, in pixels. */
    onHeights: (top: Int, bottom: Int) -> Unit,
    top: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
    /** What appears for a while at the edges of the bars, on the page. */
    belowTop: @Composable () -> Unit,
    aboveBottom: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable () -> Unit,
) = Layout(
    listOf<@Composable () -> Unit>(
        { Box { page() } }, { Box { belowTop() } }, { Box { aboveBottom() } }, { Box { top() } }, { Box { bottom() } },
    ),
    modifier.clipToBounds(),
) { (pages, belows, aboves, tops, bottoms), room ->
    val loose = room.copy(minWidth = 0, minHeight = 0)
    val above = tops.single().measure(loose)
    val under = bottoms.single().measure(loose)
    val between = (room.maxHeight - above.height - under.height).coerceAtLeast(0)
    val height = if (overlap) room.maxHeight else between
    val shown = pages.single().measure(room.copy(minWidth = room.maxWidth, minHeight = height, maxHeight = height))
    val atTop = belows.single().measure(loose.copy(maxHeight = between))
    val atBottom = aboves.single().measure(loose.copy(maxHeight = between))
    onHeights(above.height, under.height)
    layout(room.maxWidth, room.maxHeight) {
        val gone = if (overlap) hidden() else 0f
        val from = above.height - (above.height * gone).roundToInt()
        val to = room.maxHeight - under.height + (under.height * gone).roundToInt()
        shown.place(0, if (overlap) 0 else above.height)
        atTop.place(0, from)
        atBottom.place(0, to - atBottom.height)
        above.place(0, from - above.height)
        under.place(0, to)
    }
}

/**
 * Pulling down from where [canPull] says yes. [onPull] is told how far it has come, 1 being enough, and [onDone]
 * whether it was let go there. Touches are only watched, never taken; one that a gesture takes is no pull.
 */
@Composable
fun Modifier.pullDown(canPull: () -> Boolean, onPull: (Float) -> Unit, onDone: (Boolean) -> Unit): Modifier {
    val can by rememberUpdatedState(canPull)
    val pulled by rememberUpdatedState(onPull)
    val done by rememberUpdatedState(onDone)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var far = 0f
            var moving = false
            var enough = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.first()
                    val by = change.position - down.position
                    // Zooming, a gesture, or a finger that rests to select.
                    if (event.changes.size > 1 || change.isConsumed) break
                    moving = moving || by.y > viewConfiguration.touchSlop
                    if (!moving && change.uptimeMillis - down.uptimeMillis > RESTING) break
                    if (abs(by.x) > viewConfiguration.touchSlop && abs(by.x) > by.y / 2) break
                    if (!change.pressed) {
                        enough = far >= 1f && can()
                        break
                    }
                    val now = ((by.y - START.toPx()) / ENOUGH.toPx()).coerceIn(0f, 1.3f)
                    // The answer may come while the finger is well on its way.
                    if (now != far && can()) {
                        far = now
                        pulled(far)
                    }
                }
            } finally {
                if (far > 0f || enough) done(enough)
            }
        }
    }
}

/** Comes down with the finger, and changes colour once letting go reloads. */
@Composable
fun PullHint(far: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val enough = far >= 1f
    Surface(
        modifier.padding(top = (28 * far).dp).size(44.dp), CircleShape,
        if (enough) colors.primary else colors.surfaceContainerHighest, shadowElevation = 4.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Refresh, if (enough) "Let go to reload" else null,
                Modifier.size(24.dp).graphicsLayer { rotationZ = far * 270 },
            )
        }
    }
}

private const val RESTING = 350L
private val START = 24.dp
private val ENOUGH = 110.dp
