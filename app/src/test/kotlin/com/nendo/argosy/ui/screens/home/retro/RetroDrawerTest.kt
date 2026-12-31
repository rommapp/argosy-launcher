package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.common.savechannel.SaveChannelState
import com.nendo.argosy.ui.common.savechannel.SaveHistoryItem
import com.nendo.argosy.ui.common.savechannel.SaveSlotItem
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotCardUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotDeviceSaveUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotPastSavesUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotTileUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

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

    private fun local(
        id: Long, at: String, label: String = "a", isActive: Boolean = false, isOnServer: Boolean = false, serverId: Long? = null
    ) = SnapshotDeviceSaveUi(
        cacheId = id, channelLabel = label, savedAt = Instant.parse(at), thumbnailUrl = null, contentHash = "h$id",
        serverSaveId = serverId, isActive = isActive, isHardcore = false, isOnServer = isOnServer
    )

    private fun SaveChannelState.with(vararg saves: SnapshotDeviceSaveUi) = copy(snapshot = snapshot!!.copy(onDevice = saves.toList()))

    private val newer = "2026-12-31T12:00:00Z"
    private val older = "2026-12-31T08:00:00Z"

    @Test
    fun `saves only this device has stand among RomM's by age`() {
        val state = snapshots(card(2, isCurrent = true, isActive = true), card(1)).with(local(7, newer, isActive = true), local(8, older))

        val saves = retroSaves(state).saves

        assertEquals(listOf("d-7", "s-2", "s-1", "d-8"), saves.map { it.key })
        assertEquals("d-7", saves.single { it.isActive }.key)
        assertTrue("RomM's latest is not the newest", saves.none { it.isLatest })
        assertEquals("d-7", drawer().showing(retroSaves(state)).save?.key)
        assertTrue(drawer().showing(retroSaves(state)).copy(saveIndex = 3).canCarryOn)
    }

    @Test
    fun `the cursor goes to the save in use once RomM's list is there`() {
        val waiting = snapshots(isLoading = true).with(local(7, newer))
        val arrived = snapshots(card(2, isActive = true)).with(local(7, newer))

        val open = drawer().showing(retroSaves(waiting)).showing(retroSaves(arrived))

        assertEquals("s-2", open.save?.key)
    }

    @Test
    fun `a save RomM has too is shown once`() {
        val byId = card(2).copy(serverSaveId = 70)
        val byContent = card(1).copy(contentHash = "h8")
        val state = snapshots(byId, byContent).with(local(7, newer, serverId = 70, isOnServer = true), local(8, older, isOnServer = true))

        assertEquals(listOf("s-2", "s-1"), retroSaves(state).saves.map { it.key })
    }

    @Test
    fun `a sent save RomM hasn't listed waits for the rest of the list, or shows when there is none to get`() {
        val state = snapshots(card(2)).with(local(7, older, isOnServer = true))
        fun keys(change: SnapshotPastSavesUi.() -> SnapshotPastSavesUi) =
            retroSaves(state.copy(snapshot = state.snapshot!!.let { it.copy(pastSaves = it.pastSaves!!.change()) })).saves.map { it.key }

        assertEquals(listOf("s-2"), keys { copy(hasMore = true) })
        assertEquals(listOf("s-2", "d-7"), keys { copy(hasMore = true, hasOlderFailed = true) })
        assertEquals(listOf("s-2", "d-7"), keys { this })
    }

    @Test
    fun `a channel only this device has can be chosen, and other channels keep their saves apart`() {
        val state = snapshots(card(2)).with(local(7, newer, label = "Mine", isActive = true))

        assertEquals(listOf("Mine", "a", "b"), retroSaves(state).channels.map { it.label })
        assertEquals(listOf("s-2"), retroSaves(state).saves.map { it.key })
        val mine = retroSaves(state, localChannel = "local:mine")
        assertEquals("Mine", mine.channel?.label)
        assertEquals(listOf("d-7"), mine.saves.map { it.key })
        assertFalse(mine.isLoading)
    }

    @Test
    fun `without a server the saves on this device still show`() {
        val state = SaveChannelState(snapshot = SnapshotViewState(isLoading = false, loadFailed = true))
            .with(local(7, newer, label = "default", isActive = true, isOnServer = true), local(8, older, label = "default"))

        val open = drawer().showing(retroSaves(state))

        assertEquals(RetroDrawerPage.SAVES, open.page)
        assertEquals(listOf("d-7", "d-8"), open.saves.saves.map { it.key })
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
            saveHistory = listOf(history(20).copy(wasNeverSent = true), history(10, isActive = true))
        )

        val saves = retroSaves(state)

        assertEquals(listOf(false, true), saves.saves.map { it.isOnServer })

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
