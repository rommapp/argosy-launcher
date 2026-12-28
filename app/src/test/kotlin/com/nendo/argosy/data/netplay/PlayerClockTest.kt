package com.nendo.argosy.data.netplay

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PlayerClockTest {

    private val moment = Instant.parse("2026-12-28T12:00:00Z")

    @Test
    fun `each zone keeps its own offset, half hours and summer time included`() {
        val offsets = mapOf("Asia/Tokyo" to 9.0, "Asia/Kolkata" to 5.5, "Asia/Kathmandu" to 5.75, "America/New_York" to -5.0, "Pacific/Kiritimati" to 14.0)
        for ((zone, hours) in offsets) {
            val clock = PlayerClock.now(moment, ZoneId.of(zone))
            assertEquals(zone, PlayerClock(moment.epochSecond, (hours * 3600).toInt()), clock)
            assertEquals(zone, clock, PlayerClock.of(JSONObject(clock.toJson().toString())))
        }
        assertEquals(-4 * 3600, PlayerClock.now(Instant.parse("2026-07-01T12:00:00Z"), ZoneId.of("America/New_York")).utcOffset)
    }

    @Test
    fun `an offset no zone has and an impossible time are refused`() {
        val seconds = moment.epochSecond
        val allowed = listOf(seconds to -12 * 3600, seconds to 14 * 3600, 946_771_200L to 0)
        val refused = listOf(
            seconds to -12 * 3600 - 1, seconds to 14 * 3600 + 1, seconds to Int.MAX_VALUE,
            0L to 0, -1L to 0, 946_684_799L to 0, 4_102_444_800L to 0, Long.MAX_VALUE to 0
        )
        fun read(clock: Pair<Long, Int>) = PlayerClock.of(PlayerClock(clock.first, clock.second).toJson())
        allowed.forEach { assertEquals(PlayerClock(it.first, it.second), read(it)) }
        refused.forEach { assertNull("$it", read(it)) }
    }

    @Test
    fun `anything but two numbers is refused`() {
        for (text in listOf("{}", """{"seconds": 1798459200}""", """{"seconds": "now", "utc_offset": 0}""", """{"seconds": null, "utc_offset": null}""", """{"seconds": 1e300, "utc_offset": 0}""", """{"seconds": 1798459200, "utc_offset": 4294967296}""")) {
            assertNull(text, PlayerClock.of(JSONObject(text)))
        }
        assertNull(PlayerClock.of(null))
    }
}
