package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown
import com.nendo.argosy.domain.usecase.storage.GameStorageBucket
import com.nendo.argosy.domain.usecase.storage.GameStorageBucketRow
import com.nendo.argosy.domain.usecase.storage.GameStorageFile
import com.nendo.argosy.domain.usecase.storage.GameStorageLocation
import com.nendo.argosy.ui.screens.settings.StoragePlatformFocusZone
import com.nendo.argosy.ui.screens.settings.StoragePlatformGamesState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoragePlatformGamesFocusTest {

    private fun file(path: String, bucket: GameStorageBucket, location: GameStorageLocation) =
        GameStorageFile(path = path, bytes = 10L, location = location, bucket = bucket)

    private fun game(
        id: Long,
        files: List<GameStorageFile>,
        buckets: List<GameStorageBucket> = listOf(GameStorageBucket.BASE)
    ) = GameStorageBreakdown(
        gameId = id,
        title = "Game $id",
        source = GameSource.LOCAL_ONLY,
        buckets = buckets.map { bucket ->
            GameStorageBucketRow(bucket = bucket, fileCount = 1, totalBytes = 10L, rommFileIds = listOf(id))
        },
        totalBytes = 10L,
        unsyncedSaves = 0,
        files = files
    )

    private val internalGame = game(
        1L,
        listOf(file("/storage/emulated/0/roms/a.nsp", GameStorageBucket.BASE, GameStorageLocation.INTERNAL))
    )
    private val cardGame = game(
        2L,
        listOf(file("/storage/1234-5678/roms/b.nsp", GameStorageBucket.BASE, GameStorageLocation.REMOVABLE))
    )

    @Test
    fun `up from the list lands on sort and then on the location tabs`() {
        val state = StoragePlatformGamesState(games = listOf(internalGame, cardGame))

        assertEquals(StoragePlatformFocusZone.SORT, storagePlatformZoneAbove(state))
        assertEquals(
            StoragePlatformFocusZone.TABS,
            storagePlatformZoneAbove(state.copy(focusZone = StoragePlatformFocusZone.SORT))
        )
        assertNull(storagePlatformZoneAbove(state.copy(focusZone = StoragePlatformFocusZone.TABS)))
    }

    @Test
    fun `a platform on one volume has no tabs above sort`() {
        val state = StoragePlatformGamesState(
            games = listOf(internalGame),
            focusZone = StoragePlatformFocusZone.SORT
        )

        assertFalse(state.showsLocationTabs)
        assertNull(storagePlatformZoneAbove(state))
    }

    @Test
    fun `down walks tabs to sort to the list`() {
        val state = StoragePlatformGamesState(
            games = listOf(internalGame, cardGame),
            focusZone = StoragePlatformFocusZone.TABS
        )

        assertEquals(StoragePlatformFocusZone.SORT, storagePlatformZoneBelow(state))
        assertEquals(
            StoragePlatformFocusZone.LIST,
            storagePlatformZoneBelow(state.copy(focusZone = StoragePlatformFocusZone.SORT))
        )
        assertNull(storagePlatformZoneBelow(state.copy(focusZone = StoragePlatformFocusZone.LIST)))
    }

    @Test
    fun `an empty local only list keeps focus on its tabs`() {
        val state = StoragePlatformGamesState(localOnly = true, focusZone = StoragePlatformFocusZone.TABS)

        assertTrue(state.showsLocationTabs)
        assertNull(storagePlatformZoneBelow(state))
        assertEquals(
            StoragePlatformFocusZone.TABS,
            storagePlatformZoneAbove(state.copy(focusZone = StoragePlatformFocusZone.LIST))
        )
    }

    @Test
    fun `delete game is the last stop after every content group`() {
        val stops = storagePlatformDetailStops(
            game(3L, emptyList(), listOf(GameStorageBucket.BASE, GameStorageBucket.UPDATES, GameStorageBucket.DLC))
        )

        assertEquals(4, stops.size)
        assertEquals(GameStorageBucket.BASE, (stops.first() as StoragePlatformDetailStop.Group).row.bucket)
        assertEquals(StoragePlatformDetailStop.DeleteGame, stops.last())
    }

    @Test
    fun `base carries no delete of its own`() {
        val stops = storagePlatformDetailStops(
            game(4L, emptyList(), listOf(GameStorageBucket.BASE, GameStorageBucket.UPDATES))
        ).filterIsInstance<StoragePlatformDetailStop.Group>()

        assertFalse(stops[0].row.selectable)
        assertTrue(stops[1].row.selectable)
    }

    @Test
    fun `only updates and dlc are marked as time loss`() {
        assertTrue(groupTrashIsDanger(GameStorageBucket.UPDATES))
        assertTrue(groupTrashIsDanger(GameStorageBucket.DLC))
        assertFalse(groupTrashIsDanger(GameStorageBucket.SOUNDTRACK))
        assertFalse(groupTrashIsDanger(GameStorageBucket.HACKS))
        assertFalse(groupTrashIsDanger(GameStorageBucket.OTHER))
    }

    @Test
    fun `the folder is the deepest directory every file shares`() {
        assertEquals(
            "/roms/switch/Game",
            storageCommonFolder(listOf("/roms/switch/Game/base.nsp", "/roms/switch/Game/dlc/pack.nsp"))
        )
        assertEquals("/roms", storageCommonFolder(listOf("/roms/switch/a.nsp", "/roms/switchlite/b.nsp")))
        assertEquals("/roms/switch", storageCommonFolder(listOf("/roms/switch/a.nsp")))
        assertNull(storageCommonFolder(emptyList()))
        assertNull(storageCommonFolder(listOf("/a/x.bin", "b/y.bin")))
    }

    @Test
    fun `files sit under their group with names relative to the folder`() {
        val breakdown = game(
            5L,
            listOf(
                file("/roms/Game/base.nsp", GameStorageBucket.BASE, GameStorageLocation.INTERNAL),
                file("/roms/Game/dlc/pack.nsp", GameStorageBucket.DLC, GameStorageLocation.INTERNAL)
            ),
            listOf(GameStorageBucket.BASE, GameStorageBucket.DLC)
        )

        val entries = storageDetailEntries(breakdown, "/roms/Game")

        assertEquals(5, entries.size)
        assertTrue(entries[0] is StorageDetailEntry.Group)
        assertEquals("base.nsp", (entries[1] as StorageDetailEntry.File).name)
        assertEquals(1, (entries[2] as StorageDetailEntry.Group).stopIndex)
        assertEquals("dlc/pack.nsp", (entries[3] as StorageDetailEntry.File).name)
        assertEquals(2, (entries[4] as StorageDetailEntry.DeleteGame).stopIndex)
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
    }
}
