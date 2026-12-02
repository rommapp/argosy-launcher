package com.nendo.argosy.domain.model

import com.nendo.argosy.data.model.SourceFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TileStackSourceTest {

    @Test
    fun `a library link reads its stack from its filters`() {
        val filters = LibraryLinkFilters(source = SourceFilter.FAVORITES)
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = filters)

        assertEquals(TileStackSource.LibraryLink(filters), link.stackSource)
    }

    @Test
    fun `a library link with no stored filters reads the whole library`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)

        assertEquals(TileStackSource.LibraryLink(LibraryLinkFilters()), link.stackSource)
    }

    @Test
    fun `a collection in its stack look reads its own members`() {
        val collection = HomeTileTargetRef.Collection(collectionId = 4L, look = CollectionTileLook.STACK)

        assertEquals(TileStackSource.Collection(4L), collection.stackSource)
    }

    @Test
    fun `a collection in its cover look draws no stack`() {
        assertNull(HomeTileTargetRef.Collection(collectionId = 4L).stackSource)
    }

    @Test
    fun `a queue collection draws no stack whatever its look`() {
        val queue = HomeTileTargetRef.Collection(collectionId = 4L, focusGameId = 9L, look = CollectionTileLook.STACK)

        assertNull(queue.stackSource)
    }

    @Test
    fun `other tiles draw no stack`() {
        assertNull(HomeTileTargetRef.Game(1L).stackSource)
        assertNull(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME).stackSource)
        assertNull(HomeTileTargetRef.Folder(name = "RPGs").stackSource)
    }

    @Test
    fun `a stored look reads back, and anything unknown reads as the cover`() {
        assertEquals(CollectionTileLook.STACK, CollectionTileLook.fromStored("STACK"))
        assertEquals(CollectionTileLook.COVER, CollectionTileLook.fromStored("SPIRAL"))
        assertEquals(CollectionTileLook.COVER, CollectionTileLook.fromStored(null))
    }
}
