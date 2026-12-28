package com.nendo.argosy.ui.screens.buildinglibrary

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryWallLayoutTest {

    @Test
    fun `a wall with room keeps its columns and its empty row`() {
        assertEquals(LibraryWallFit(columns = 6, keepsEmptyRow = true), libraryWallFit(960.dp, 720.dp, 6))
    }

    @Test
    fun `a wall one row tall fills that row with covers`() {
        assertEquals(LibraryWallFit(columns = 6, keepsEmptyRow = false), libraryWallFit(620.dp, 160.dp, 6))
    }

    @Test
    fun `a strip shorter than a row takes smaller covers`() {
        assertEquals(LibraryWallFit(columns = 8, keepsEmptyRow = false), libraryWallFit(620.dp, 114.dp, 6))
    }

    @Test
    fun `a strip too short for the smallest row has no wall`() {
        assertNull(libraryWallFit(387.dp, 40.dp, 6))
        assertNull(libraryWallFit(387.dp, 0.dp, 6))
    }

    @Test
    fun `the progress sits beside the wall on wide pages only`() {
        assertTrue(librarySitsBesideWall(1280.dp, 720.dp))
        assertTrue(librarySitsBesideWall(711.dp, 533.dp))
        assertTrue(librarySitsBesideWall(692.dp, 389.dp))
        assertFalse(librarySitsBesideWall(444.dp, 333.dp))
        assertFalse(librarySitsBesideWall(620.dp, 620.dp))
    }
}
