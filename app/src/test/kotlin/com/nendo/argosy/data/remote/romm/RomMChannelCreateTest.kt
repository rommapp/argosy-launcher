package com.nendo.argosy.data.remote.romm

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Test

class RomMChannelCreateTest {

    private val adapter = Moshi.Builder().build().adapter(RomMChannelCreate::class.java)

    @Test
    fun `a file channel names only its rom file`() {
        assertEquals("""{"rom_file_id":99,"label":"default"}""", adapter.toJson(RomMChannelCreate(99L, "default")))
    }

    @Test
    fun `a physical game channel names only its rom`() {
        assertEquals(
            """{"label":"Steam Cloud","rom_id":70}""",
            adapter.toJson(RomMChannelCreate.forPhysicalGame(70L, "Steam Cloud"))
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `naming both keys is refused`() {
        RomMChannelCreate(romFileId = 99L, label = "default", romId = 70L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `naming neither key is refused`() {
        RomMChannelCreate(romFileId = null, label = "default")
    }
}
