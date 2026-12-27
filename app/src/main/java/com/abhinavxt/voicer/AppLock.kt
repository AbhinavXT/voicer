package com.abhinavxt.voicer

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Hides the browser behind the phone's own fingerprint, face or PIN check, from the moment the app is left.
 * Reading aloud goes on meanwhile, as it does when the phone is locked. Main thread only.
 */
class AppLock(context: Context) {
    private val saved = context.getSharedPreferences("lock", Context.MODE_PRIVATE)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    var enabled by mutableStateOf(saved.getBoolean("enabled", false))
        private set
    var locked by mutableStateOf(enabled)
        private set

    /** The phone's check is on screen; what it stands for is done by [onAnswer]. */
    private var asking = false
    private var afterwards: () -> Unit = {}
    /** Asked unbidden once each time the app is opened: after a refusal, it waits for the button. */
    private var offered = false

    /** Whether the phone has a PIN, pattern or password, without which there is nothing to ask for. */
    val available get() = keyguard.isDeviceSecure

    /** Shows the phone's check, then does [then] if it is passed. False if the phone has none. */
    fun ask(show: (Intent) -> Unit, then: () -> Unit = {}): Boolean {
        // The only call that works alike on every Android version. It offers fingerprint and face too.
        @Suppress("DEPRECATION")
        val check = keyguard.createConfirmDeviceCredentialIntent("Voicer", "Confirm it is you") ?: return false
        if (asking) return true
        asking = true
        afterwards = then
        show(check)
        return true
    }

    fun onAnswer(passed: Boolean) {
        asking = false
        val then = afterwards
        afterwards = {}
        if (!passed) return
        locked = false
        then()
    }

    fun onShown(show: (Intent) -> Unit) {
        if (!locked || offered) return
        offered = true
        ask(show)
    }

    fun onHidden() {
        if (enabled) locked = true
        // Hidden by the check itself, the app has not been left.
        if (!asking) offered = false
    }

    /** Only once [ask] has been passed, or when there is nothing left to protect. */
    fun set(on: Boolean) {
        enabled = on
        if (!on) locked = false
        // Written at once: being killed must not undo it.
        saved.edit().putBoolean("enabled", on).commit()
    }
}
