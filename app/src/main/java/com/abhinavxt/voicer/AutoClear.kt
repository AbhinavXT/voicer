package com.abhinavxt.voicer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Ends the private session once Voicer has been out of sight, and quiet, for [minutes]. An alarm does so in time;
 * Android may hold that up, so the time is looked at again before anything is shown. Main thread only.
 */
class AutoClear(
    private val context: Context,
    private val minutes: () -> Int?,
    /** Something is being read aloud or saved, for which the session is still needed. */
    private val busy: () -> Boolean,
    /** Tells whether there was anything to close. */
    private val clear: () -> Boolean,
    /** Says that it was done, but only to someone who is back: over another app, it would tell on the listener. */
    private val tell: () -> Unit,
    /** Goes on while the phone sleeps. */
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    /** Null while the app is in sight. */
    private var quietSince: Long? = null
    private var untold = false
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val alarm: PendingIntent
        get() = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClearAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun onHidden() {
        quietSince = now()
        setAlarm()
    }

    /** Reading or saving has begun or ended: the time counts from its end. */
    fun onBusyChanged() {
        if (quietSince != null) onHidden()
    }

    /** Before anything is shown or opened. */
    fun onShown() {
        clearIfDue()
        quietSince = null
        alarms.cancel(alarm)
        if (untold) tell()
        untold = false
    }

    fun onAlarm() {
        if (quietSince == null || clearIfDue()) return
        setAlarm()
    }

    private fun clearIfDue(): Boolean {
        val since = quietSince ?: return false
        val patience = minutes() ?: return false
        if (busy() || now() - since < patience * 60_000L) return false
        quietSince = null
        if (clear()) untold = true
        return true
    }

    private fun setAlarm() {
        val since = quietSince ?: return
        val patience = minutes()
        // When it is quiet again, that is told.
        if (patience == null || busy()) return alarms.cancel(alarm)
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, since + patience * 60_000L, alarm)
    }
}

class ClearAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = (context.applicationContext as VoicerApp).onClearAlarm()
}
