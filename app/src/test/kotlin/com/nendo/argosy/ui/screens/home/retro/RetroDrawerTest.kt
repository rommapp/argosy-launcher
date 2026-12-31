package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.common.savechannel.SaveChannelState
import com.nendo.argosy.ui.common.savechannel.SaveHistoryItem
import com.nendo.argosy.ui.common.savechannel.SaveSlotItem
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotCardUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotPastSavesUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotTileUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroDrawerTest {

    private fun tile(id: String, hasSnapshot: Boolean = true) = SnapshotTileUi(
        channelId = id,
        label = id,
        thumbnailUrl = null,
        isOwn = true,
        isHardcore = false,
        isShared = false,
        ownerName = null,
        hasOnlyOlderSaves = false,
        isDeviceChannel = false,
        savedAt = null,
        device = null,
        hasSnapshot = hasSnapshot
    )

    private fun card(id: Long, isActive: Boolean = false, isCurrent: Boolean = false) = SnapshotCardUi(
        key = "s-$id",
        snapshotId = id,
        saveId = null,
        savedAt = "2026-12-31T10:00:00Z",
        device = null,
        fileName = null,
        thumbnailUrl = null,
        isCurrent = isCurrent,
        isBranch = false,
        isPinned = false,
        isHardcore = false,
        isActive = isActive
    )

    private fun snapshots(vararg cards: SnapshotCardUi, open: String = "a", isLoading: Boolean = false) = SaveChannelState(
        snapshot = SnapshotViewState(
            isLoading = false,
            mine = listOf(tile("a"), tile("empty", hasSnapshot = false), tile("b")),
            pastSaves = SnapshotPastSavesUi(open, open, cards = cards.toList(), isLoading = isLoading)
        )
    )

    private fun drawer() = RetroDrawer(gameId = 1)

    @Test
    fun `channels without saves are left out and the open one is current`() {
        val saves = retroSaves(snapshots(card(1), open = "b"))

        assertEquals(listOf("a", "b"), saves.channels.map { it.label })
        assertEquals("b", saves.channel?.label)
        assertTrue(saves.usesSnapshots)
    }

    @Test
    fun `the drawer starts on the save this device has`() {
        val open = drawer().showing(retroSaves(snapshots(card(3, isCurrent = true), card(2, isActive = true), card(1))))

        assertEquals(RetroDrawerPage.SAVES, open.page)
        assertEquals(1, open.saveIndex)
        assertTrue(open.save!!.isActive)
    }

    @Test
    fun `the cursor stays on its save as the list grows`() {
        val open = drawer().showing(retroSaves(snapshots(card(3), card(2), card(1)))).copy(saveIndex = 2)

        val grown = open.showing(retroSaves(snapshots(card(4), card(3), card(2), card(1))))

        assertEquals(1L, grown.save?.snapshotId)
    }

    @Test
    fun `a save from before channels can't be played from the drawer`() {
        val open = drawer().showing(retroSaves(snapshots(card(3), card(2).copy(snapshotId = null))))

        assertTrue(open.canCarryOn)
        assertFalse(open.copy(saveIndex = 1).canCarryOn)
    }

    @Test
    fun `another channel starts over`() {
        val open = drawer().showing(retroSaves(snapshots(card(3), card(2), card(1)))).copy(saveIndex = 2, asksToReplace = true)

        val other = open.showing(retroSaves(snapshots(card(9), card(8, isActive = true), open = "b")))

        assertEquals(8L, other.save?.snapshotId)
        assertFalse(other.asksToReplace)
    }

    @Test
    fun `a game with no saves shows its preview, and one still loading says so`() {
        val none = SaveChannelState(snapshot = SnapshotViewState(isLoading = false))
        val loading = SaveChannelState(snapshot = SnapshotViewState(isLoading = true))
        val failed = SaveChannelState(snapshot = SnapshotViewState(isLoading = false, loadFailed = true))

        assertEquals(RetroDrawerPage.PREVIEW, drawer().showing(retroSaves(none)).page)
        assertEquals(RetroDrawerPage.LOADING, drawer().showing(retroSaves(loading)).page)
        assertEquals(RetroDrawerPage.FAILED, drawer().showing(retroSaves(failed)).page)
    }

    @Test
    fun `a server without channels shows its slots that hold saves`() {
        val state = SaveChannelState(
            saveSlots = listOf(slot("autosave", 0), slot("Run", 2), slot(null, 0, isCreate = true)),
            selectedSlotIndex = 1,
            saveHistory = listOf(history(20), history(10, isActive = true))
        )

        val saves = retroSaves(state)

        assertEquals(listOf(1), retroSlotIndexes(state))
        assertEquals(listOf("Run"), saves.channels.map { it.label })
        assertEquals(listOf(0, 1), saves.saves.map { it.historyIndex })
        assertFalse(saves.usesSnapshots)
        assertEquals(1, drawer().showing(saves).saveIndex)
    }

    @Test
    fun `slots without saves wait for the server before the preview shows`() {
        val waiting = SaveChannelState(saveSlots = listOf(slot("autosave", 0)), isLoadingServer = true)

        assertEquals(RetroDrawerPage.LOADING, drawer().showing(retroSaves(waiting)).page)
        assertEquals(RetroDrawerPage.PREVIEW, drawer().showing(retroSaves(waiting.copy(isLoadingServer = false))).page)
    }

    private fun slot(name: String?, count: Int, isCreate: Boolean = false) = SaveSlotItem(
        channelName = name,
        displayName = name.orEmpty(),
        isActive = false,
        saveCount = count,
        latestTimestamp = null,
        isCreateAction = isCreate
    )

    private fun history(time: Long, isActive: Boolean = false) = SaveHistoryItem(
        cacheId = time,
        timestamp = time,
        size = 1,
        channelName = "Run",
        isLocal = true,
        isSynced = false,
        isActiveRestorePoint = isActive,
        isLatest = false,
        isHardcore = false,
        isRollback = false
    )
}
