package com.nendo.argosy.util

import android.app.usage.UsageEvents
import com.nendo.argosy.util.PermissionHelper.Companion.activityHoldsScreen
import com.nendo.argosy.util.PermissionHelper.Companion.awakeMsBetween
import com.nendo.argosy.util.PermissionHelper.Companion.awakeMsSince
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepAwarePresenceTest {

    private val stopped = UsageEvents.Event.ACTIVITY_STOPPED
    private val resumed = UsageEvents.Event.ACTIVITY_RESUMED

    @Test
    fun `an activity stopped by the screen turning off still holds the screen`() {
        assertTrue(activityHoldsScreen(stopped, at = 10_500L, screenOffAt = 10_000L))
        assertTrue(activityHoldsScreen(stopped, at = 9_800L, screenOffAt = 10_000L))
    }

    @Test
    fun `an activity stopped while the screen stayed on has left`() {
        assertFalse(activityHoldsScreen(stopped, at = 60_000L, screenOffAt = 10_000L))
        assertFalse(activityHoldsScreen(stopped, at = 60_000L, screenOffAt = null))
    }

    @Test
    fun `an activity stopped long before a later sleep has left`() {
        assertFalse(activityHoldsScreen(stopped, at = 10_000L, screenOffAt = 60_000L))
    }

    @Test
    fun `a resumed activity holds the screen whatever the screen did`() {
        assertTrue(activityHoldsScreen(resumed, at = 10_000L, screenOffAt = null))
    }

    @Test
    fun `time asleep does not count toward the recent use window`() {
        val events = listOf(20_000L to false, 3_620_000L to true)
        assertEquals(15_000L, awakeMsBetween(10_000L, 3_625_000L, events))
    }

    @Test
    fun `a span that started asleep counts only the time after wake`() {
        assertEquals(5_000L, awakeMsBetween(0L, 105_000L, listOf(100_000L to true)))
    }

    @Test
    fun `a span with no screen events counts in full`() {
        assertEquals(12_000L, awakeMsBetween(0L, 12_000L, emptyList()))
    }

    @Test
    fun `screen events from the shared scan before the last use are ignored`() {
        val events = listOf(5_000L to false, 8_000L to true, 20_000L to false, 3_620_000L to true)
        assertEquals(15_000L, awakeMsSince(10_000L, 3_625_000L, screenEvents = events))
    }

    @Test
    fun `a sleep that began before the scanned window still does not count`() {
        val twentyHours = 20 * 60 * 60 * 1000L
        val wokeAt = twentyHours
        val scanOnlySawTheWake = listOf(wokeAt to true)
        assertEquals(5_000L, awakeMsSince(0L, wokeAt + 5_000L, screenEvents = scanOnlySawTheWake))
    }

    @Test
    fun `an awake device with no screen events counts the whole span`() {
        assertEquals(30_000L, awakeMsSince(10_000L, 40_000L, screenEvents = emptyList()))
    }
}
