package com.nendo.argosy.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AltPathSpellingTest {

    private val altPath = "/àAndroid/"
    private val spelling = AltPathSpelling(altPath)
    private val save = "/storage/emulated/0/Android/data/org.example/files/saves/Game.sav"

    private fun spelled(with: String) = save.replaceFirst("/Android/", with)

    @Test
    fun `no spelling is given twice`() {
        val given = List(5_000) { spelling.fresh() }

        assertEquals(given.size, given.toSet().size)
        assertFalse(altPath in given)
    }

    @Test
    fun `two runs of the app start from different spellings`() {
        assertFalse(AltPathSpelling(altPath).fresh() == AltPathSpelling(altPath).fresh())
    }

    @Test
    fun `every spelling is recognised and leads back to the plain path`() {
        listOf(altPath, spelling.fresh(), spelling.fresh()).forEach {
            assertTrue(spelling.isIn(spelled(it)))
            assertEquals(save, spelling.replaceIn(spelled(it), "/Android/"))
        }
    }

    @Test
    fun `a plain path is left alone`() {
        assertFalse(spelling.isIn(save))
        assertEquals(save, spelling.replaceIn(save, "/Android/"))
    }

    @Test
    fun `a spelled folder name stays within what a file system allows`() {
        val folder = spelling.fresh().trim('/')

        assertTrue(folder.length * MAX_UTF8_BYTES <= MAX_NAME_BYTES)
    }

    @Test
    fun `a route with nothing to vary keeps its one spelling`() {
        val fixed = AltPathSpelling("/alt/")

        assertEquals("/alt/", fixed.fresh())
        assertTrue(fixed.isIn("/storage/emulated/0/alt/data"))
        assertEquals("/storage/emulated/0/Android/data", fixed.replaceIn("/storage/emulated/0/alt/data", "/Android/"))
    }

    private companion object {
        const val MAX_UTF8_BYTES = 3
        const val MAX_NAME_BYTES = 255
    }
}
