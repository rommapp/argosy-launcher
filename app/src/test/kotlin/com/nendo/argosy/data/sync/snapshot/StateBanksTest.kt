package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StateBanksTest {

    @Test
    fun `cores the web player names differently go by its name`() {
        assertEquals("mupen64plus_next", StateBanks.serverCoreOf(GLES3))
        assertEquals("mupen64plus_next", StateBanks.serverCoreOf("mupen64plus_next_gles2"))
        assertEquals("beetle_vb", StateBanks.serverCoreOf("mednafen_vb"))
        assertEquals("snes9x", StateBanks.serverCoreOf("snes9x"))
        assertTrue(StateBanks.hasOwnServerName(GLES3))
        assertFalse(StateBanks.hasOwnServerName("snes9x"))
    }

    @Test
    fun `a bank is read under the web player's name, under Argosy's own id, and under both`() {
        val web = SERVER_NAME to mapOf("1" to state(1, "web"))
        val older = GLES3 to mapOf("2" to state(2, "argosy"))

        assertEquals(mapOf("1" to "web"), hashes(snapshot(web)))
        assertEquals(mapOf("2" to "argosy"), hashes(snapshot(older)))
        assertEquals(mapOf("1" to "web", "2" to "argosy"), hashes(snapshot(web, older)))
    }

    @Test
    fun `a slot in both banks gives the state uploaded last, whichever bank has it`() {
        val webIsNewer = snapshot(SERVER_NAME to mapOf("auto" to state(9, "web")), GLES3 to mapOf("auto" to state(4, "argosy")))
        val argosyIsNewer = snapshot(SERVER_NAME to mapOf("auto" to state(4, "web")), GLES3 to mapOf("auto" to state(9, "argosy")))

        assertEquals(mapOf("auto" to "web"), hashes(webIsNewer))
        assertEquals(mapOf("auto" to "argosy"), hashes(argosyIsNewer))
    }

    @Test
    fun `a push names the web player's bank, and keeps an older one in step only where there is one`() {
        val live = listOf(StatePart(GLES3, "1", File("one"), "new", null, false))
        val slots = mapOf("1" to "new")

        assertEquals(mapOf(SERVER_NAME to slots), StateBanks.manifestOf(live, null))
        assertEquals(mapOf(SERVER_NAME to slots), StateBanks.manifestOf(live, snapshot(SERVER_NAME to mapOf("1" to state(1, "web")))))
        assertEquals(
            mapOf(SERVER_NAME to slots, GLES3 to slots),
            StateBanks.manifestOf(live, snapshot(GLES3 to mapOf("2" to state(2, "gone"))))
        )
    }

    @Test
    fun `a core with two banks is listed once, and every other core stays`() {
        val listed = StateBanks.allOf(
            snapshot(
                SERVER_NAME to mapOf("1" to state(1, "web")),
                GLES3 to mapOf("1" to state(4, "argosy"), "2" to state(2, "argosy")),
                "snes9x" to mapOf("1" to state(3, "snes"))
            )
        )

        assertEquals(setOf(SERVER_NAME, "snes9x"), listed.keys)
        assertEquals(mapOf("1" to 4L, "2" to 2L), listed.getValue(SERVER_NAME).mapValues { it.value.id })
        assertEquals(setOf(GLES3), StateBanks.allOf(snapshot(GLES3 to mapOf("1" to state(1, "argosy")))).keys)
    }

    private fun hashes(snapshot: RomMSnapshot) = StateBanks.statesOf(snapshot, GLES3).mapValues { it.value.contentHash }

    private fun state(id: Long, hash: String) = RomMSnapshotState(id = id, contentHash = hash)

    private fun snapshot(vararg banks: Pair<String, Map<String, RomMSnapshotState>>) =
        RomMSnapshot(id = 1L, digest = "d", states = banks.toMap())

    private companion object {
        const val GLES3 = "mupen64plus_next_gles3"
        const val SERVER_NAME = "mupen64plus_next"
    }
}
