package com.nendo.argosy.data.emulator.savepath

import org.junit.Assert.assertEquals
import org.junit.Test

class SaveTreeSnapTest {

    private val builtin3ds = listOf(listOf("Azahar", "sdmc", "Nintendo 3DS"))
    private val saves = "/storage/emulated/0/Argosy/saves"

    @Test
    fun `a pick inside the appended layout climbs back above it`() {
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar/sdmc", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/azahar/sdmc/Nintendo 3DS/", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar/sdmc/Nintendo 3DS/0000/title", builtin3ds))
    }

    @Test
    fun `a pick outside the layout stays as picked`() {
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/", builtin3ds))
        assertEquals("$saves/Azahar Old", SaveTreeSnap.baseAbove("$saves/Azahar Old", builtin3ds))
        assertEquals("$saves/Azahar/backup", SaveTreeSnap.baseAbove("$saves/Azahar/backup", builtin3ds))
    }

    @Test
    fun `packaged patterns give the chain below their root token`() {
        assertEquals(listOf("Azahar", "sdmc", "Nintendo 3DS"), SaveTreeSnap.chainOf("{builtinSaves}/Azahar/sdmc/Nintendo 3DS"))
        assertEquals(null, SaveTreeSnap.chainOf("{builtinSaves}/{gameId}"))
    }
}
