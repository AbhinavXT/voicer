package com.abhinavxt.voicer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abhinavxt.voicer.browser.Tab
import kotlin.math.abs
import kotlin.math.sign

/**
 * Swiping sideways goes through [things] from [current]: right to the next, left to the one before, and on to further
 * ones for as long as the finger keeps moving. [onAim] is told what it has reached, and null once it is over;
 * [onChosen] where it was lifted. With fewer than two things, touches are left alone.
 */
@Composable
fun <T : Any> Modifier.swipeThrough(
    things: () -> List<T>,
    current: () -> T?,
    onAim: (T?) -> Unit,
    onChosen: (T) -> Unit,
): Modifier {
    val all by rememberUpdatedState(things)
    val now by rememberUpdatedState(current)
    val aim by rememberUpdatedState(onAim)
    val choose by rememberUpdatedState(onChosen)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var moved = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                if (all().size > 1 && now() in all()) {
                    change.consume()
                    moved = over
                }
            } ?: return@awaitEachGesture
            // As they are now: tabs that pages open or close must not move the aim.
            val row = all().toList()
            val from = row.indexOf(now())
            if (from < 0) return@awaitEachGesture
            val swipe = Swipe(FIRST.toPx(), FURTHER.toPx(), -from..row.lastIndex - from)
            var steps = swipe.move(moved)
            try {
                aim(row[from + steps])
                val lifted = horizontalDrag(start.id) {
                    val reached = swipe.move(it.positionChange().x)
                    it.consume()
                    if (reached != steps) {
                        steps = reached
                        aim(row[from + steps])
                    }
                }
                if (lifted && steps != 0) choose(row[from + steps])
            } finally {
                aim(null)
            }
        }
    }
}

/** Counts steps along a swipe. Past either end of [range] the finger moves nothing, so turning back counts at once. */
internal class Swipe(private val first: Float, private val further: Float, private val range: IntRange) {
    private var distance = 0f

    fun move(by: Float): Int {
        distance = (distance + by).coerceIn(reach(range.first), reach(range.last))
        // The little extra is for what rounding takes away at the very end.
        val passed = abs(distance) + 0.01f - first
        return if (passed < 0) 0 else (1 + (passed / further).toInt()) * distance.sign.toInt()
    }

    private fun reach(steps: Int) = if (steps == 0) 0f else (first + (abs(steps) - 1) * further) * steps.sign
}

/** The open tabs in a row, with the one that lifting the finger goes to in the middle. */
@Composable
fun TabStrip(tabs: List<Tab>, aimed: Tab, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val at = tabs.indexOf(aimed).coerceAtLeast(0)
    Surface(modifier.fillMaxWidth(), color = colors.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints {
                val list = rememberLazyListState(at)
                LaunchedEffect(at) { list.animateScrollToItem(at) }
                LazyRow(
                    state = list,
                    // So that a tab scrolled to is in the middle, the first and last too.
                    contentPadding = PaddingValues(horizontal = ((maxWidth - CELL) / 2).coerceAtLeast(0.dp)),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    userScrollEnabled = false,
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        val chosen = tab === aimed
                        val ink = if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant
                        Column(
                            Modifier
                                .width(CELL)
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (chosen) colors.primaryContainer else colors.surfaceContainerLow)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                hostOf(tab.url), maxLines = 1, overflow = TextOverflow.StartEllipsis, color = ink,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            Text(
                "${at + 1} of ${tabs.size}", Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            )
        }
    }
}

private val FIRST = 24.dp
private val FURTHER = 48.dp
private val CELL = 168.dp
