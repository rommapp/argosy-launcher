package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.FolderAppearance
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileArtSlot
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.TileRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingPictureFileTest {

    private fun tile(id: Long, target: HomeTileTargetRef) =
        HomeTile(id = id, pageIndex = 0, rect = TileRect(0, 0), target = target)

    private val folder = tile(
        7,
        HomeTileTargetRef.Folder(
            name = "Favourites",
            appearance = FolderAppearance(
                coverSource = TileImageSource.File("/sdcard/cover.png"),
                backdropSource = TileImageSource.File("/sdcard/backdrop.png")
            )
        )
    )

    @Test
    fun `an image tile waiting on a new picture hands over the file it shows`() {
        val state = CustomGridState(
            tiles = listOf(tile(3, HomeTileTargetRef.Image(TileImageSource.File("/sdcard/decor.png")))),
            pendingPicture = PicturePurpose.DecorPicture(3)
        )

        assertEquals("/sdcard/decor.png", state.pendingPictureFile)
    }

    @Test
    fun `a folder hands over its cover or its backdrop, whichever is being replaced`() {
        val cover = CustomGridState(tiles = listOf(folder), pendingPicture = PicturePurpose.FolderCover(7))
        val backdrop = CustomGridState(tiles = listOf(folder), pendingPicture = PicturePurpose.FolderBackdrop(7))

        assertEquals("/sdcard/cover.png", cover.pendingPictureFile)
        assertEquals("/sdcard/backdrop.png", backdrop.pendingPictureFile)
    }

    @Test
    fun `a collection tile hands over its chosen cover file`() {
        val state = CustomGridState(
            tiles = listOf(
                tile(5, HomeTileTargetRef.Collection(5, coverSource = TileImageSource.File("/sdcard/shelf.png")))
            ),
            pendingPicture = PicturePurpose.TileCover(5)
        )

        assertEquals("/sdcard/shelf.png", state.pendingPictureFile)
    }

    @Test
    fun `game art, a decoration not yet placed and an idle chooser hand over nothing`() {
        val art = tile(4, HomeTileTargetRef.Image(TileImageSource.GameArt(1, TileArtSlot.COVER)))

        assertNull(CustomGridState(tiles = listOf(art), pendingPicture = PicturePurpose.DecorPicture(4)).pendingPictureFile)
        assertNull(CustomGridState(tiles = listOf(folder), pendingPicture = PicturePurpose.Decor(DecorKind.IMAGE)).pendingPictureFile)
        assertNull(CustomGridState(tiles = listOf(folder)).pendingPictureFile)
    }
}
