package com.abhinavxt.voicer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController

/** Shows a page, and tells what fingers do on it. */
@SuppressLint("ClickableViewAccessibility") // The browser engine tells of clicks by itself.
class PageView(context: Context) : GeckoView(context) {
    var touched by mutableStateOf(false)
        private set
    private var touchedAt = 0L

    /** Whether the page moves because of a finger, on it or just lifted, and not by itself. */
    val movedByHand get() = touched || SystemClock.uptimeMillis() - touchedAt < 1_000

    /** The finger came down at the top of a page that has no use of its own for being pulled down. */
    var canPull = false
        private set
    private var touches = 0

    override fun onTouchEvent(event: MotionEvent): Boolean {
        touchedAt = SystemClock.uptimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touched = true
                canPull = false
                val touch = ++touches
                // In place of the usual way in, not besides it. The page may take its time to answer.
                onTouchEventForDetailResult(event).accept { answer ->
                    if (touch == touches && answer != null) canPull =
                        answer.handledResult() != PanZoomController.INPUT_RESULT_HANDLED_CONTENT &&
                        answer.scrollableDirections() and PanZoomController.SCROLLABLE_FLAG_TOP == 0 &&
                        answer.overscrollDirections() and PanZoomController.OVERSCROLL_FLAG_VERTICAL != 0
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touched = false
        }
        return super.onTouchEvent(event)
    }
}
