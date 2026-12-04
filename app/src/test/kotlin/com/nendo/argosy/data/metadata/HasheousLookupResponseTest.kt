package com.nendo.argosy.data.metadata

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HasheousLookupResponseTest {

    private val adapter = Moshi.Builder().build().adapter(HasheousLookupResponse::class.java)

    @Test
    fun `provider ids come from the metadata items of their source, parsed from strings`() {
        val json = """
            {
              "id": 4821,
              "name": "Chrono Trigger",
              "platform": {"name": "Super Nintendo Entertainment System"},
              "signature": {
                "game": {"name": "Chrono Trigger (USA)", "system": "Nintendo - Super Nintendo Entertainment System"},
                "rom": {"name": "Chrono Trigger (USA).sfc", "crc": "2d206bf7"}
              },
              "metadata": [
                {"objectType": "Game", "id": "1234", "source": "IGDB", "status": "Mapped"},
                {"objectType": "Game", "id": "319", "source": "RetroAchievements", "status": "Mapped"},
                {"objectType": "Game", "id": "77", "source": "TheGamesDb", "status": "Mapped"}
              ]
            }
        """.trimIndent()

        val match = adapter.fromJson(json)!!.toMatch()

        assertEquals(HasheousMatch(4821, "Chrono Trigger", "Chrono Trigger (USA)", 1234, 319), match)
    }

    @Test
    fun `a metadata item without a numeric id names nothing`() {
        val json = """{"id": 1, "metadata": [{"source": "IGDB", "id": "chrono-trigger"}, {"source": "RetroAchievements"}]}"""

        val match = adapter.fromJson(json)!!.toMatch()

        assertNull(match.igdbId)
        assertNull(match.raId)
        assertNull(match.signatureName)
    }
}
