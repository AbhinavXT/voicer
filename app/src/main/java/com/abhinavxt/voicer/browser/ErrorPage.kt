package com.abhinavxt.voicer.browser

import android.net.Uri
import android.text.TextUtils
import org.mozilla.geckoview.WebRequestError

object ErrorPage {
    fun uri(address: String, error: WebRequestError, encryptedDns: Boolean = false): String {
        val reason = when (error.code) {
            WebRequestError.ERROR_UNKNOWN_HOST -> if (encryptedDns) {
                "There is no site at this address, you are offline, or this network blocks the encrypted DNS server " +
                    "chosen under Settings, Browsing."
            } else "There is no site at this address, or you are offline."
            WebRequestError.ERROR_OFFLINE -> "You are offline."
            WebRequestError.ERROR_NET_TIMEOUT -> "The site took too long to answer."
            WebRequestError.ERROR_CONNECTION_REFUSED -> "The site refused the connection."
            WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT ->
                "The connection to this site is not secure, so it was stopped."
            else -> "The page could not be loaded (${error.code})."
        }
        val shown = TextUtils.htmlEncode(address)
        val retry = if (address.startsWith("http")) """<a href="$shown">Try again</a>""" else ""
        val html = """
            <!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width">
            <title>Page not loaded</title>
            <style>
            :root{color-scheme:light dark}
            body{font:17px/1.5 sans-serif;max-width:480px;margin:18vh auto;padding:0 28px;
              background:light-dark(#fcfaff,#13111a);color:light-dark(#1c1924,#e8e3f2)}
            h1{font-size:28px;line-height:1.25;margin:0}
            p{overflow-wrap:anywhere}
            small{color:light-dark(#5a5468,#b9b2c9)}
            a{display:inline-block;margin-top:8px;padding:11px 24px;border-radius:24px;text-decoration:none;
              font-weight:600;background:light-dark(#4527a0,#cbbeff);color:light-dark(#fff,#2c1376)}
            </style>
            <h1>Page not loaded</h1><p>$reason</p><p><small>$shown</small></p>$retry
        """.trimIndent()
        return "data:text/html;charset=utf-8," + Uri.encode(html)
    }
}
