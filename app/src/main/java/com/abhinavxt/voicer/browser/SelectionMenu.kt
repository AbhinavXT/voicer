package com.abhinavxt.voicer.browser

import android.app.Activity
import android.view.MenuItem
import org.mozilla.geckoview.BasicSelectionActionDelegate

/** The usual copy and paste menu, plus "Listen from here". */
class SelectionMenu(activity: Activity, private val onListen: () -> Unit) : BasicSelectionActionDelegate(activity) {

    /** Whether text is selected, and a finger may be dragging its ends. */
    val showing get() = mSelection != null

    override fun getAllActions(): Array<String> = arrayOf(LISTEN) + super.getAllActions()

    override fun isActionAvailable(id: String): Boolean =
        if (id == LISTEN) mSelection?.let { it.text.isNotBlank() && it.flags and FLAG_IS_EDITABLE == 0 } == true
        else super.isActionAvailable(id)

    override fun prepareAction(id: String, item: MenuItem) {
        if (id == LISTEN) item.title = "Listen from here" else super.prepareAction(id, item)
    }

    override fun performAction(id: String, item: MenuItem): Boolean {
        if (id != LISTEN) return super.performAction(id, item)
        onListen()
        return true
    }

    private companion object {
        const val LISTEN = "com.abhinavxt.voicer.LISTEN"
    }
}
