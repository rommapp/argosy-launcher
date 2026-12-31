package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.data.local.entity.GameArtEntity
import com.nendo.argosy.data.local.entity.toResolvedArt
import com.nendo.argosy.data.local.migrations.MigrationRegistry
import com.nendo.argosy.data.local.migrations.Migration_254_255
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnsArtPickTest {

    private val picture = ArtCandidate(source = "https://example.test/a.png")

    private fun preferences(layout: HomeLayoutKind) =
        UserPreferences(display = DisplayPreferences(homeLayout = HomeLayoutSettings(selected = layout)))

    @Test
    fun `the Columns tab is offered only while Columns is the Home layout`() {
        assertEquals(PICKABLE_ART_SLOTS + ArtSlot.COLUMNS, pickableArtSlots(preferences(HomeLayoutKind.COLUMNS)))
        assertEquals(PICKABLE_ART_SLOTS, pickableArtSlots(preferences(HomeLayoutKind.CAROUSEL)))
        assertEquals(PICKABLE_ART_SLOTS, pickableArtSlots(null))
    }

    @Test
    fun `Columns leads with automatic and the title card`() {
        val listed = withColumnsTiles("/covers/a.jpg", listOf(picture))

        assertTrue(listed[0].isRevert)
        assertEquals("/covers/a.jpg", listed[1].titleCardCover)
        assertEquals(picture, listed[2])
    }

    @Test
    fun `without a cover on the device there is no title card to offer`() {
        listOf(null, "https://example.test/cover.png").forEach { cover ->
            assertEquals(2, withColumnsTiles(cover, listOf(picture)).size)
        }
    }

    @Test
    fun `a picture slides to its edges and stops`() {
        val framing = ArtFraming(picture)

        assertEquals(0f, framing.focusX, 0f)
        assertEquals(0.1f, framing.moved(1).focusX, 0.0001f)
        assertEquals(1f, framing.moved(50).focusX, 0f)
        assertEquals(-1f, framing.moved(-50).focusX, 0f)
        assertEquals(-0.3f, framing.movedTo(-0.32f).focusX, 0.0001f)
    }

    @Test
    fun `a pick and its position reach the resolved art without touching the background`() {
        val art = listOf(
            GameArtEntity(gameId = 1, slot = ArtSlot.BACKGROUND.name, cachedPath = "/bg.jpg"),
            GameArtEntity(gameId = 1, slot = ArtSlot.COLUMNS.name, overridePath = "/columns.jpg", focusX = -0.5f)
        ).toResolvedArt()

        assertEquals("/bg.jpg", art.backgroundPath)
        assertEquals("/columns.jpg", art.columnsPath)
        assertEquals(-0.5f, art.columnsFocusX)
        assertNull(listOf(GameArtEntity(gameId = 1, slot = ArtSlot.BACKGROUND.name)).toResolvedArt().columnsPath)
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_254_255, MigrationRegistry.byKey(254, 255))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}
