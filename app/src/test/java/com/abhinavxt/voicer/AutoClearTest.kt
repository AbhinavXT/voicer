package com.abhinavxt.voicer

import android.app.AlarmManager
import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AutoClearTest {
    private val context = RuntimeEnvironment.getApplication()
    private var minutes: Int? = 5
    private var busy = false
    private var now = 1_000L
    private var cleared = 0
    private var told = 0
    private val clearing = AutoClear(context, { minutes }, { busy }, { ++cleared > 0 }, { told++ }, { now })

    private val alarm get() = shadowOf(context.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()?.triggerAtMs
    private fun pass(minutes: Int) { now += minutes * 60_000L }

    @Test
    fun `tabs are closed by the alarm, once`() {
        clearing.onHidden()
        assertEquals(1_000L + 5 * 60_000, alarm)
        pass(5)
        clearing.onAlarm()
        clearing.onAlarm()
        assertEquals("not over another app", 0, told)
        clearing.onShown()
        clearing.onHidden()
        clearing.onShown()
        assertEquals(1, cleared)
        assertEquals(1, told)
    }

    @Test
    fun `an alarm that Android held up does not matter`() {
        clearing.onHidden()
        pass(6)
        clearing.onShown()
        assertEquals("before anything is shown", 1, cleared)
        assertNull(alarm)
        pass(60)
        clearing.onAlarm()
        assertEquals("not while in sight", 1, cleared)
    }

    @Test
    fun `coming back in time, or having it turned off, closes nothing`() {
        clearing.onHidden()
        pass(4)
        clearing.onShown()
        clearing.onHidden()
        pass(4)
        clearing.onAlarm()
        clearing.onShown()
        minutes = null
        clearing.onHidden()
        assertNull(alarm)
        pass(600)
        clearing.onShown()
        assertEquals(0, cleared)
    }

    @Test
    fun `while something is read aloud nothing is closed, and the time counts from its end`() {
        busy = true
        clearing.onHidden()
        assertNull(alarm)
        pass(60)
        clearing.onAlarm()
        busy = false
        clearing.onBusyChanged()
        assertEquals(now + 5 * 60_000, alarm)
        pass(4)
        clearing.onAlarm()
        assertEquals(0, cleared)
        pass(1)
        clearing.onAlarm()
        assertTrue(cleared == 1)
    }
}
