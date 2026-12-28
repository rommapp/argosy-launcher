package com.nendo.argosy.data.netplay

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * A player's time as a link match begins: [seconds] since 1970 in UTC, and how many seconds their
 * local time is ahead of UTC.
 */
data class PlayerClock(val seconds: Long, val utcOffset: Int) {

    fun toJson(): JSONObject = JSONObject().put("seconds", seconds).put("utc_offset", utcOffset)

    companion object {
        private const val HOUR = 3600
        private val OFFSETS = -12 * HOUR..14 * HOUR
        private val TIMES = Instant.parse("2000-01-02T00:00:00Z").epochSecond..Instant.parse("2099-12-30T00:00:00Z").epochSecond

        fun now(at: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) =
            PlayerClock(at.epochSecond, zone.rules.getOffset(at).totalSeconds)

        /**
         * The clock in [json], or null for a time a cartridge can't show or an offset no zone has.
         */
        fun of(json: JSONObject?): PlayerClock? {
            val seconds = json?.opt("seconds") as? Number ?: return null
            val offset = json.opt("utc_offset") as? Number ?: return null
            return PlayerClock(seconds.toLong(), offset.toInt()).takeIf { it.seconds in TIMES && offset.toLong() in OFFSETS }
        }
    }
}
