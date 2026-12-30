package com.abhinavxt.voicer.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Puts off the end of one thing for as long as [patience] says, in milliseconds, so that it can be taken back.
 * Never more than one: the next makes the last one final. Main thread only.
 */
class Undoable<T : Any>(
    private val scope: CoroutineScope,
    private val patience: () -> Long,
    private val finish: (T) -> Unit,
) {
    /** What can be taken back now. */
    var waiting by mutableStateOf<T?>(null)
        private set
    private var timer: Job? = null

    fun hold(thing: T) {
        finishNow()
        waiting = thing
        timer = scope.launch {
            delay(patience())
            finishNow()
        }
    }

    fun takeBack(): T? = waiting.also {
        timer?.cancel()
        waiting = null
    }

    fun finishNow() {
        takeBack()?.let(finish)
    }
}
