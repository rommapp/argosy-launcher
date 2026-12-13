package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ScummvmGame
import org.junit.Assert.assertEquals
import org.junit.Test

class ScummvmSaveNamesTest {

    private val folder = listOf(
        "tentacle.s00", "tentacle.s12", "tentacle.iq", "tentacle-cd.s01", "TENTACLE.S03",
        "tentacle.srm", "tentacle.state", "tentacle.state.auto", "tentacle.state1.png", "tentacle.png",
        "monkey.s01", "SKY-VM.000", "SKY-VM.SAV", "sword1.001", "myst-001.mys", "msn_save.001", "Crystal.srm"
    )

    private fun owned(engine: String?, target: String) =
        ScummvmSaveNames(ScummvmGame(engine, target)).let { names -> folder.filter(names::owns) }

    @Test
    fun `a game owns every slot under its target and nothing RetroArch wrote`() {
        assertEquals(listOf("tentacle.s00", "tentacle.s12", "tentacle.iq", "TENTACLE.S03"), owned("scumm", "tentacle"))
    }

    @Test
    fun `a longer target does not mix with the shorter one`() {
        assertEquals(listOf("tentacle-cd.s01"), owned("scumm", "tentacle-cd"))
    }

    @Test
    fun `engines with fixed names match by engine or by target`() {
        assertEquals(listOf("SKY-VM.000", "SKY-VM.SAV"), owned("sky", "sky"))
        assertEquals(listOf("SKY-VM.000", "SKY-VM.SAV"), owned(null, "sky-cd"))
        assertEquals(listOf("sword1.001"), owned("sword1", "sword1mac"))
        assertEquals(listOf("msn_save.001"), owned("supernova", "msn1"))
        assertEquals(listOf("myst-001.mys"), owned("mohawk", "myst"))
    }

    @Test
    fun `a path is never a save name`() {
        val names = ScummvmSaveNames(ScummvmGame("scumm", "tentacle"))
        assertEquals(emptyList<String>(), listOf("tentacle./../x", "../tentacle.s01", "tentacle.").filter(names::owns))
    }
}
