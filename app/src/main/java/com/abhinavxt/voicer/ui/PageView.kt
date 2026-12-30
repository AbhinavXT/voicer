package com.abhinavxt.voicer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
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

    /** Gives a small picture of what is on screen, if there is one. It is only ever in memory. */
    fun picture(answer: (ImageBitmap) -> Unit) {
        val from = session ?: return
        val taken = runCatching { capturePixels() }.getOrNull() ?: return
        taken.accept({ if (it != null && session === from) answer(small(it)) }, {})
    }

    /** The upper part, as tall as it is shown. In colours that take half the room. */
    private fun small(full: Bitmap): ImageBitmap {
        val height = minOf(full.height, (full.width * PICTURE_SHAPE).toInt()).coerceAtLeast(1)
        val to = createBitmap(PICTURE_WIDTH, (PICTURE_WIDTH * height / full.width).coerceAtLeast(1), Bitmap.Config.RGB_565)
        Canvas(to).drawBitmap(full, Rect(0, 0, full.width, height), Rect(0, 0, to.width, to.height), Paint(Paint.FILTER_BITMAP_FLAG))
        full.recycle()
        return to.asImageBitmap()
    }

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

    companion object {
        /** Height by width. */
        const val PICTURE_SHAPE = 1.1f
        private const val PICTURE_WIDTH = 400
    }
}
