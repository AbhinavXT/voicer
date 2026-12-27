package com.abhinavxt.voicer.browser

import androidx.compose.runtime.mutableStateListOf
import com.abhinavxt.voicer.document.OpenDocument

/** Something to be read later: a page by its address, or a document. */
class Queued(val id: Int, val title: String, val url: String?, val document: OpenDocument?)

/** What to listen to next. Exists only in memory, and a page is not fetched before its turn. */
class ReadingQueue {
    val all = mutableStateListOf<Queued>()
    private var lastId = 0

    /** False if it is waiting already. */
    fun add(title: String, url: String): Boolean {
        if (all.any { it.url == url }) return false
        return all.add(Queued(++lastId, title.ifBlank { url }, url, null))
    }

    fun add(document: OpenDocument): Boolean {
        if (all.any { it.document === document }) return false
        return all.add(Queued(++lastId, document.title, null, document))
    }

    fun remove(item: Queued) {
        all.remove(item)
    }

    fun moveUp(item: Queued) {
        val at = all.indexOf(item)
        if (at > 0) all.add(at - 1, all.removeAt(at))
    }

    fun clear() = all.clear()

    fun next(): Queued? = all.removeFirstOrNull()
}
