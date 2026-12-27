package com.abhinavxt.voicer.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/** The app's end of assets/reader/block.js, which stops requests to advertisers. Main thread only. */
class Blocker(private val settings: BrowseSettings) : WebExtension.MessageDelegate {
    private var port: WebExtension.Port? = null

    /** Hosts whose pages may load everything. Never saved, as they tell where someone has been. */
    var allowed by mutableStateOf(emptySet<String>())
        private set

    override fun onConnect(port: WebExtension.Port) {
        if (port.sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION) return
        this.port = port
        tell()
    }

    fun set(on: Boolean) {
        settings.blockAds(on)
        tell()
    }

    fun allow(host: String, allow: Boolean) {
        allowed = if (allow) allowed + host else allowed - host
        tell()
    }

    fun forget() {
        allowed = emptySet()
        tell()
    }

    private fun tell() {
        port?.postMessage(JSONObject().put("on", settings.blockAds).put("allowed", JSONArray(allowed)))
    }
}
