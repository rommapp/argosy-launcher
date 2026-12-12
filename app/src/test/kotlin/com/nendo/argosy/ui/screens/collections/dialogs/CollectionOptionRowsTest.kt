package com.nendo.argosy.ui.screens.collections.dialogs

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.ui.common.GameListDetails
import com.nendo.argosy.ui.screens.collections.DownloadAllProgress
import com.nendo.argosy.ui.screens.collections.GameSetListing
import com.nendo.argosy.ui.screens.collections.VirtualCategoryUiState
import com.nendo.argosy.ui.screens.library.LibraryGameUi
import com.nendo.argosy.ui.screens.library.LibraryGridItem
import com.nendo.argosy.ui.screens.library.LibraryListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionOptionRowsTest {

    private fun game(id: Long, isDownloaded: Boolean) = LibraryGameUi(
        id = id,
        title = "Game $id",
        sortTitle = "game $id",
        platformId = 7,
        platformSlug = "psp",
        platformDisplayName = "PSP",
        coverPath = null,
        source = GameSource.ROMM_SYNCED,
        isFavorite = false,
        isDownloaded = isDownloaded,
        isRommGame = true,
        isAndroidApp = false,
        emulatorName = null,
        listDetails = GameListDetails()
    )

    private fun categoryWith(
        vararg games: LibraryGameUi,
        isPinned: Boolean = false,
        progress: DownloadAllProgress = DownloadAllProgress()
    ) = VirtualCategoryUiState(
        listing = GameSetListing(
            listing = LibraryListing(
                gridItems = games.mapIndexed { index, game -> LibraryGridItem.Game(game, index) }
            ),
            totalCount = games.size,
            rommGameIds = games.map { it.id }.toSet(),
            isLoaded = true
        ),
        isPinned = isPinned,
        downloadAllProgress = progress
    )

    @Test
    fun `an editable collection offers download all, pin, rename and delete in that order`() {
        assertEquals(
            listOf(
                CollectionOption.DOWNLOAD_ALL,
                CollectionOption.PIN,
                CollectionOption.RENAME,
                CollectionOption.DELETE
            ),
            collectionOptionRows(downloadableCount = 3, pinned = false)
        )
    }

    @Test
    fun `an editable collection with nothing to download starts at pin`() {
        assertEquals(
            listOf(CollectionOption.PIN, CollectionOption.RENAME, CollectionOption.DELETE),
            collectionOptionRows(downloadableCount = 0, pinned = true)
        )
    }

    @Test
    fun `the shelves modal offers rename and delete only`() {
        assertEquals(listOf(CollectionOption.RENAME, CollectionOption.DELETE), collectionOptionRows())
    }

    @Test
    fun `a non-editable list never offers rename or delete`() {
        assertEquals(
            listOf(CollectionOption.DOWNLOAD_ALL, CollectionOption.PIN),
            collectionOptionRows(downloadableCount = 3, pinned = false, editable = false)
        )
    }

    @Test
    fun `a non-editable list with nothing to download and no pin state is empty`() {
        assertTrue(collectionOptionRows(downloadableCount = 0, editable = false).isEmpty())
    }

    @Test
    fun `a virtual category with everything downloaded offers pin only`() {
        val state = categoryWith(game(1, isDownloaded = true))

        assertEquals(listOf(CollectionOption.PIN), state.optionRows)
    }

    @Test
    fun `a virtual category with a download pending offers download all before pin`() {
        val state = categoryWith(game(1, isDownloaded = false), isPinned = true)

        assertEquals(listOf(CollectionOption.DOWNLOAD_ALL, CollectionOption.PIN), state.optionRows)
    }

    @Test
    fun `a virtual category on download cooldown hides download all`() {
        val state = categoryWith(
            game(1, isDownloaded = false),
            progress = DownloadAllProgress(isOnCooldown = true)
        )

        assertEquals(listOf(CollectionOption.PIN), state.optionRows)
    }
}
