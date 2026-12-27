package com.abhinavxt.voicer.browser

import android.net.Uri
import android.text.TextUtils
import org.mozilla.geckoview.WebRequestError

object ErrorPage {
    fun uri(address: String, error: WebRequestError): String {
        val reason = when (error.code) {
            WebRequestError.ERROR_UNKNOWN_HOST -> "There is no site at this address, or you are offline."
            WebRequestError.ERROR_OFFLINE -> "You are offline."
            WebRequestError.ERROR_NET_TIMEOUT -> "The site took too long to answer."
            WebRequestError.ERROR_CONNECTION_REFUSED -> "The site refused the connection."
            WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT ->
                "The connection to this site is not secure, so it was stopped."
            else -> "The page could not be loaded (${error.code})."
        }
        val html = """
            <!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <title>Page not loaded</title>
            <style>body{font:16px/1.5 sans-serif;margin:15vh 24px;color-scheme:light dark}p{word-break:break-word}</style>
            <h2>Page not loaded</h2><p>$reason</p><p><small>${TextUtils.htmlEncode(address)}</small></p>
        """.trimIndent()
        return "data:text/html;charset=utf-8," + Uri.encode(html)
    }
}
