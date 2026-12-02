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
    fun `a library link starts in its stack look`() {
        assertEquals(TileLook.STACK, HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK).tileLook)
    }

    @Test
    fun `a library link in its cover look draws no stack`() {
        val link = HomeTileTargetRef.Feature(
            FeatureTileKind.LIBRARY_LINK,
            libraryLink = LibraryLinkFilters(source = SourceFilter.FAVORITES),
            look = TileLook.COVER
        )

        assertNull(link.stackSource)
    }

    @Test
    fun `a collection in its stack look reads its own members`() {
        val collection = HomeTileTargetRef.Collection(collectionId = 4L, look = TileLook.STACK)

        assertEquals(TileStackSource.Collection(4L), collection.stackSource)
    }

    @Test
    fun `a collection in its cover look draws no stack`() {
        assertNull(HomeTileTargetRef.Collection(collectionId = 4L).stackSource)
    }

    @Test
    fun `a queue collection draws no stack whatever its look`() {
        val queue = HomeTileTargetRef.Collection(collectionId = 4L, focusGameId = 9L, look = TileLook.STACK)

        assertNull(queue.stackSource)
        assertNull(queue.tileLook)
    }

    @Test
    fun `other tiles draw no stack and have no look to choose`() {
        assertNull(HomeTileTargetRef.Game(1L).stackSource)
        assertNull(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME).stackSource)
        assertNull(HomeTileTargetRef.Folder(name = "RPGs").stackSource)
        assertNull(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME).tileLook)
        assertNull(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME).withTileLook(TileLook.COVER))
    }

    @Test
    fun `a look is set on a collection and a library link alike`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK).withTileLook(TileLook.COVER)
        val collection = HomeTileTargetRef.Collection(collectionId = 4L).withTileLook(TileLook.STACK)

        assertEquals(TileLook.COVER, link?.tileLook)
        assertEquals(TileLook.STACK, collection?.tileLook)
    }

    @Test
    fun `a stored look reads back, and anything unknown reads as the default it is given`() {
        assertEquals(TileLook.STACK, TileLook.fromStored("STACK", TileLook.COVER))
        assertEquals(TileLook.COVER, TileLook.fromStored("COVER", TileLook.STACK))
        assertEquals(TileLook.COVER, TileLook.fromStored("SPIRAL", TileLook.COVER))
        assertEquals(TileLook.STACK, TileLook.fromStored("", TileLook.STACK))
        assertEquals(TileLook.STACK, TileLook.fromStored(null, TileLook.STACK))
    }
}
