package com.nendo.argosy.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowResizeTest {

    private val linkRow = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)

    private val collectionRow = HomeTileTargetRef.Collection(collectionId = 3L, look = TileLook.STACK)

    private val collectionCover = HomeTileTargetRef.Collection(collectionId = 3L, look = TileLook.COVER)

    private fun rect(columns: Int, rows: Int) = TileRect(0, 0, columnSpan = columns, rowSpan = rows)

    @Test
    fun `a row may be square or wider than tall`() {
        assertTrue(allowsResize(linkRow, rect(2, 1), rect(2, 2)))
        assertTrue(allowsResize(linkRow, rect(2, 2), rect(3, 2)))
        assertTrue(allowsResize(collectionRow, rect(4, 1), rect(3, 1)))
    }

    @Test
    fun `a row may not grow taller than wide or shrink narrower than tall`() {
        assertFalse(allowsResize(linkRow, rect(2, 2), rect(2, 3)))
        assertFalse(allowsResize(linkRow, rect(2, 2), rect(1, 2)))
        assertFalse(allowsResize(collectionRow, rect(1, 1), rect(1, 2)))
    }

    @Test
    fun `a row stored taller than wide may only move toward square`() {
        assertTrue(allowsResize(linkRow, rect(1, 3), rect(1, 2)))
        assertTrue(allowsResize(linkRow, rect(1, 3), rect(2, 3)))
        assertFalse(allowsResize(linkRow, rect(1, 3), rect(1, 4)))
        assertFalse(allowsResize(linkRow, rect(2, 3), rect(1, 3)))
    }

    @Test
    fun `a tile that draws no stack takes any shape`() {
        assertTrue(allowsResize(HomeTileTargetRef.Game(1L), rect(1, 1), rect(1, 3)))
        assertTrue(allowsResize(collectionCover, rect(1, 1), rect(1, 3)))
        assertTrue(allowsResize(collectionRow.copy(focusGameId = 9L), rect(1, 1), rect(1, 3)))
    }
}
