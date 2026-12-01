package com.nendo.argosy.domain.usecase.download

import com.nendo.argosy.data.local.entity.GameFileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatchingBaseRowTest {

    private fun row(id: Long, name: String, size: Long, category: String = "game") = GameFileEntity(
        id = id,
        gameId = 1,
        rommFileId = id,
        fileName = name,
        filePath = "roms/switch/Luigis Mansion 3",
        category = category,
        fileSize = size
    )

    private val nsz = row(1, "Luigis Mansion 3.nsz", 7_309_884_282)
    private val xci = row(2, "Luigis Mansion 3.xci", 7_985_954_816)
    private val update = row(3, "Luigi's Mansion 3 1.4.0 [0100DCA0064A6800][v327680][UPD].nsp", 1_083_921_760, "update")

    @Test
    fun `a rom saved under the game title matches the server file with its format and size`() {
        assertEquals(xci, matchingBaseRow("Luigi's Mansion 3.xci", 7_985_954_816, listOf(nsz, xci, update)))
        assertEquals(nsz, matchingBaseRow("Luigi's Mansion 3.NSZ", 7_309_884_282, listOf(xci, nsz, update)))
    }

    @Test
    fun `the same size in another format matches nothing`() {
        assertNull(matchingBaseRow("Luigi's Mansion 3.nsp", 7_985_954_816, listOf(nsz, xci)))
    }

    @Test
    fun `a different size matches nothing`() {
        assertNull(matchingBaseRow("Luigi's Mansion 3.xci", 7_985_954_815, listOf(nsz, xci)))
    }

    @Test
    fun `two base files that both fit match neither`() {
        val twin = row(4, "Luigis Mansion 3 (Rev 1).xci", 7_985_954_816)
        assertNull(matchingBaseRow("Luigi's Mansion 3.xci", 7_985_954_816, listOf(xci, twin)))
    }

    @Test
    fun `an add-on with the same format and size is never the base`() {
        assertNull(matchingBaseRow("Update.nsp", 1_083_921_760, listOf(update)))
    }

    @Test
    fun `a file with no extension matches nothing`() {
        assertNull(matchingBaseRow("Luigi's Mansion 3", 7_985_954_816, listOf(xci)))
    }
}
