package com.abhinavxt.voicer.browser

import com.abhinavxt.voicer.tts.Block
import com.abhinavxt.voicer.tts.BlockKind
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
class PageConnection(val docId: String, var port: WebExtension.Port?, val url: String = "") : PageLink {
    enum class From(val id: String) { TOP("top"), SCREEN("screen"), SELECTION("selection") }

    /** Where the page's link to the next page or chapter leads, as of when its text was last asked for. */
    var next: String? = null
        private set

    private var lastRequest = 0
    private val waiting = mutableMapOf<Int, (JSONObject?) -> Unit>()

    /** With [images], also what the page says its pictures show. Answers null if the page goes away first. */
    fun extract(from: From, images: Boolean, answer: (PageText?) -> Unit) = ask("extract", {
        put("from", from.id)
        put("images", images)
    }) { reply ->
        if (reply != null) next = nextFrom(reply)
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
        ask("more") { reply ->
            if (reply != null) next = nextFrom(reply)
            answer(reply?.let { blocks(it.getJSONArray("blocks")) }.orEmpty())
        }

    /** A page may name any address as the next; only one on the same site is ever opened unasked. */
    private fun nextFrom(reply: JSONObject): String? = reply.optString("next").takeIf { Address.sameSite(it, url) }

    /** Its language, as detected by the browser on the phone. Leaves what is being read alone. */
    fun language(answer: (String) -> Unit) = ask("language") { answer(it?.optString("lang").orEmpty()) }

    /** The page's requests to advertisers and the like that [Blocker] has stopped; null if nobody can tell. */
    fun stopped(answer: (Set<String>?) -> Unit) = ask("stopped") { reply ->
        answer(reply?.optJSONArray("urls")?.let { urls -> List(urls.length(), urls::getString).toSet() })
    }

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
        Block(
            block.getInt("id"), block.getString("text"), block.optBoolean("heading"),
            when (block.optString("kind")) {
                "link" -> BlockKind.LINK
                "code" -> BlockKind.CODE
                "image" -> BlockKind.IMAGE
                else -> BlockKind.TEXT
            },
            block.optString("column"),
        )
    }
}
