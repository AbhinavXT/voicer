package com.abhinavxt.voicer.browser

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/**
 * The app's end of assets/reader/remember.js, which moves sign-ins between the private session and
 * [RememberedSites]. Main thread only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SiteKeeper(private val sites: RememberedSites, private val scope: CoroutineScope) :
    WebExtension.MessageDelegate, WebExtension.PortDelegate {
    private var port = CompletableDeferred<WebExtension.Port>()

    /** Raised whenever a private session begins or ends, so that news of an earlier one is dropped. */
    private var epoch = 0

    /** Whether the session holds the remembered sites' data, so that what it reports may replace what is saved. */
    var active = false
        private set
    private var restored: CompletableDeferred<Unit>? = null

    private var lastRequest = 0
    private val asked = mutableMapOf<Int, CompletableDeferred<String>>()

    override fun onConnect(port: WebExtension.Port) {
        if (port.sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION) return
        port.setDelegate(this)
        port.postMessage(JSONObject().put("type", "hi"))
        if (this.port.isCompleted) this.port = CompletableDeferred()
        this.port.complete(port)
    }

    override fun onDisconnect(port: WebExtension.Port) {
        // The end of a call that was given up is no news of the one that got through.
        if (!this.port.isCompleted || this.port.getCompleted() !== port) return
        this.port = CompletableDeferred()
        active = false
    }

    /** Puts every remembered site back into the session that has just begun. Pages must not load before. */
    suspend fun begin() {
        sites.load()
        // With nothing to put back, nothing needs waiting for.
        if (sites.all.isEmpty()) scope.launch { restore() } else restore()
    }

    private suspend fun restore() {
        val now = ++epoch
        active = false
        val done = CompletableDeferred<Unit>().also { restored = it }
        val finished = withTimeoutOrNull(PATIENCE) {
            port.await().postMessage(JSONObject().put("type", "restore").put("epoch", now).put("sites", JSONArray().apply {
                for (site in sites.all) put(
                    JSONObject().put("name", site.name).put("cookies", site.cookies).put("storage", JSONObject(site.storage))
                )
            }))
            done.await()
        }
        // Otherwise the session lacks the sign-ins, and must not teach the saved copy that they are gone.
        if (now == epoch) active = finished != null
    }

    /** Before the session's data goes. */
    fun end() {
        epoch++
        active = false
    }

    /** The registrable domain of [host], or null if the extension does not answer. */
    suspend fun siteOf(host: String): String? = withTimeoutOrNull(PATIENCE) {
        val id = ++lastRequest
        val answer = CompletableDeferred<String>().also { asked[id] = it }
        port.await().postMessage(JSONObject().put("type", "site").put("requestId", id).put("host", host))
        answer.await()
    }

    /** Deletes the cookies of a site from the session. If it is remembered, the saved ones follow. False if any may be left. */
    suspend fun signOut(name: String): Boolean = withTimeoutOrNull(PATIENCE) {
        val id = ++lastRequest
        val answer = CompletableDeferred<String>().also { asked[id] = it }
        port.await().postMessage(JSONObject().put("type", "signOut").put("requestId", id).put("site", name))
        answer.await() == name
    } == true

    suspend fun remember(name: String, keeps: Set<Keep>) {
        sites.set(name, keeps)
        tell("remember", name)
    }

    suspend fun forget(name: String) {
        sites.remove(name)
        tell("forget", name)
    }

    private suspend fun tell(type: String, site: String) {
        withTimeoutOrNull(PATIENCE) { port.await().postMessage(JSONObject().put("type", type).put("site", site)) }
    }

    override fun onPortMessage(message: Any, port: WebExtension.Port) {
        if (message !is JSONObject) return
        when (message.optString("type")) {
            "restored" -> if (message.optInt("epoch") == epoch) restored?.complete(Unit)
            "site" -> asked.remove(message.optInt("requestId"))?.complete(message.getString("site"))
            "cookies" -> if (active && message.optInt("epoch") == epoch) {
                sites.setCookies(message.getString("site"), message.getJSONArray("cookies"))
            }
        }
    }

    private companion object {
        const val PATIENCE = 10_000L
    }
}
