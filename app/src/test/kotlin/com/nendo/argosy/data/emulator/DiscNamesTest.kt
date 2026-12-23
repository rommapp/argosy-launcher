package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.remote.romm.RomMRom
import com.nendo.argosy.data.remote.romm.RomMRomFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscNamesTest {

    @Test
    fun `every style in use gives the disc's number`() {
        mapOf(
            "Xenogears (USA) (Disc 2).chd" to 2,
            "Enemy Zero (USA) (Disc 0).chd" to 0,
            "Policenauts (1995)(Konami)(JP)(Disc 1 of 2)[!].zip" to 1,
            "D (USA) (Disc II).chd" to 2,
            "Game (Disk B).chd" to 2,
            "Game [CD3].cue" to 3,
            "Chrono_Cross_CD1_(NTSC-U)_[SLUS-01041].chd" to 1,
            "Game - Disc 2.cue" to 2,
            "Game (Amiga CD32) (Disc 1).iso" to 1
        ).forEach { (name, number) -> assertEquals(name, number, DiscNames.numberOf(name)) }
    }

    @Test
    fun `other numbers are not discs`() {
        listOf(
            "Sonic CD (USA).chd", "Final Fantasy VII (USA).chd", "Discworld 2 (Europe).chd", "Game [SLUS-01041].chd",
            "Doom 32X.chd", "ACD1.chd"
        ).forEach { assertNull(it, DiscNames.numberOf(it)) }
    }

    @Test
    fun `a set needs two different discs`() {
        assertTrue(DiscNames.isSet(listOf("Game_CD1.chd", "Game_CD2.chd")))
        assertFalse(DiscNames.isSet(listOf("Game_CD1.cue", "Game_CD1.bin")))
        assertFalse(DiscNames.isSet(listOf("Game (CD32).iso", "Other (CD32).iso")))
    }

    @Test
    fun `a soundtrack over two discs does not make the game multi-disc`() {
        val game = file("Game.chd", null)
        val tracks = listOf(file("CD1 - 01 Theme.flac", "soundtrack"), file("CD2 - 01 Ending.flac", "soundtrack"))

        assertFalse(RomMRom.holdsDiscs(listOf(game) + tracks))
        assertTrue(RomMRom.holdsDiscs(listOf(file("Game_CD1.chd", null), file("Game_CD2.chd", "game"))))
        assertTrue(RomMRom.holdsDiscs(listOf(file("Game (Disc 1).cue", null), file("Game (Disc 1).bin", null))))
    }

    private fun file(name: String, category: String?) =
        RomMRomFile(id = 1L, romId = 1L, fileName = name, filePath = "p", fileSizeBytes = 1L, fullPath = "p/$name", category = category)
}
