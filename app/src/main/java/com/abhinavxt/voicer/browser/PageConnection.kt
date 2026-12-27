package com.abhinavxt.voicer.browser

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.PageLink
import com.abhinavxt.voicer.tts.PageText
import com.abhinavxt.voicer.tts.Sentence
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/**
 * One document's page script (assets/reader). Outlives the document, and can come back to life when the
 * document is restored by the Back button.
 */
class PageConnection(val docId: String, var port: WebExtension.Port?) : PageLink {
    enum class From(val id: String) { TOP("top"), SCREEN("screen"), SELECTION("selection") }

    private var lastRequest = 0
    private val waiting = mutableMapOf<Int, (JSONObject?) -> Unit>()

    /** Answers null if the page goes away first. */
    fun extract(from: From, answer: (PageText?) -> Unit) = ask("extract", { put("from", from.id) }) { reply ->
        answer(reply?.let {
            PageText(
                title = it.optString("title"),
                language = it.optString("lang"),
                blocks = blocks(it.getJSONArray("blocks")),
                startBlock = it.optInt("startBlock"),
                startOffset = it.optInt("startOffset"),
            )
        })
    }

    override fun more(answer: (List<Block>) -> Unit) =
        ask("more") { reply -> answer(reply?.let { blocks(it.getJSONArray("blocks")) }.orEmpty()) }

    override fun highlight(sentence: Sentence, wordStart: Int, wordEnd: Int, scroll: Boolean) = send("highlight") {
        put("block", sentence.block)
        put("start", sentence.start)
        put("end", sentence.end)
        put("wordStart", wordStart)
        put("wordEnd", wordEnd)
        put("scroll", scroll)
    }

    /** Asks for word of the page's place and storage from now on; [scroll] is where to go on, 0 for the top. */
    fun keepPlace(scroll: Int) = send("keepPlace") { put("scroll", scroll) }
    fun dropPlace() = send("dropPlace")

    override fun clearHighlight() = send("clear")

    fun onMessage(message: JSONObject) {
        waiting.remove(message.optInt("requestId"))?.invoke(message)
    }

    fun onDisconnect() {
        port = null
        waiting.values.toList().also { waiting.clear() }.forEach { it(null) }
    }

    private fun ask(type: String, fill: JSONObject.() -> Unit = {}, answer: (JSONObject?) -> Unit) {
        if (port == null) return answer(null)
        val id = ++lastRequest
        waiting[id] = answer
        send(type) {
            put("requestId", id)
            fill()
        }
    }

    private fun send(type: String, fill: JSONObject.() -> Unit = {}) {
        port?.postMessage(JSONObject().put("type", type).apply(fill))
    }

    private fun blocks(array: JSONArray) = List(array.length()) {
        val block = array.getJSONObject(it)
        Block(block.getInt("id"), block.getString("text"))
    }
}
