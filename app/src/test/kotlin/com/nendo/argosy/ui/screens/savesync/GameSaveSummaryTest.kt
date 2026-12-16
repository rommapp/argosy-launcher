package com.nendo.argosy.ui.screens.savesync

import com.nendo.argosy.data.local.entity.SaveSyncEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class GameSaveSummaryTest {

    private val older = Instant.parse("2026-06-01T10:00:00Z")
    private val newer = Instant.parse("2026-06-05T10:00:00Z")

    private fun slot(
        id: Long,
        status: String = SaveSyncEntity.STATUS_SYNCED,
        syncedAt: Instant? = older,
        device: String? = null,
        thisDevice: Boolean = false
    ) = SaveSlotEntry(
        saveSyncId = id,
        channelName = "channel$id",
        channelDisplay = "channel$id",
        syncStatus = status,
        lastSyncedAt = syncedAt,
        localUpdatedAt = syncedAt,
        serverUpdatedAt = syncedAt,
        lastSyncDeviceName = device,
        isLastSyncThisDevice = thisDevice,
        isJustSynced = false
    )

    @Test
    fun `all synced reads as synced with the newest time and its device`() {
        val summary = summarizeGameSaves(
            listOf(slot(1, device = "Thor"), slot(2, syncedAt = newer, device = "Odin3"))
        )
        assertEquals(GameSaveState.SYNCED, summary.state)
        assertEquals(newer, summary.newestAt)
        assertEquals(2, summary.playthroughs)
        assertEquals("Odin3", summary.lastDeviceName)
        assertEquals(false, summary.lastWriteThisDevice)
    }

    @Test
    fun `one channel waiting makes the game wait`() {
        val summary = summarizeGameSaves(
            listOf(slot(1), slot(2, status = SaveSyncEntity.STATUS_PENDING_UPLOAD))
        )
        assertEquals(GameSaveState.WAITING_UPLOAD, summary.state)
        assertEquals(1, summary.waiting)
    }

    @Test
    fun `a local newer channel counts as waiting`() {
        val summary = summarizeGameSaves(listOf(slot(1, status = SaveSyncEntity.STATUS_LOCAL_NEWER)))
        assertEquals(GameSaveState.WAITING_UPLOAD, summary.state)
    }

    @Test
    fun `a server newer channel reads as a newer save on the server`() {
        val summary = summarizeGameSaves(listOf(slot(1), slot(2, status = SaveSyncEntity.STATUS_SERVER_NEWER)))
        assertEquals(GameSaveState.SERVER_NEWER, summary.state)
    }

    @Test
    fun `a conflict outranks every other state and counts as a playthrough`() {
        val summary = summarizeGameSaves(
            listOf(slot(1, status = SaveSyncEntity.STATUS_PENDING_UPLOAD)),
            conflicts = 1
        )
        assertEquals(GameSaveState.CONFLICT, summary.state)
        assertEquals(2, summary.playthroughs)
    }

    @Test
    fun `an unknown device leaves the device out`() {
        val summary = summarizeGameSaves(listOf(slot(1, device = null)))
        assertEquals(null, summary.lastDeviceName)
        assertEquals(false, summary.lastWriteThisDevice)
        assertEquals(null, summarizeGameSaves(listOf(slot(1, device = " "))).lastDeviceName)
    }

    @Test
    fun `a device whose model repeats its maker is named once`() {
        assertEquals("AYN Thor", summarizeGameSaves(listOf(slot(1, device = "AYN AYN Thor"))).lastDeviceName)
    }

    @Test
    fun `a write from this device names no other device`() {
        val summary = summarizeGameSaves(listOf(slot(1, device = "Nova", thisDevice = true)))
        assertEquals(null, summary.lastDeviceName)
        assertEquals(true, summary.lastWriteThisDevice)
    }

    @Test
    fun `a single channel is one playthrough`() {
        val summary = summarizeGameSaves(listOf(slot(1)))
        assertEquals(1, summary.playthroughs)
        assertEquals(GameSaveState.SYNCED, summary.state)
    }

    @Test
    fun `a synced save from another device trails with this device has it`() {
        val fromThor = summarizeGameSaves(listOf(slot(1, device = "Thor")))
        assertEquals(GameRowTrailingFact.THIS_DEVICE_HAS_IT, gameRowTrailingFact(fromThor))

        val fromHere = summarizeGameSaves(listOf(slot(1, device = "Nova", thisDevice = true)))
        assertEquals(GameRowTrailingFact.NONE, gameRowTrailingFact(fromHere))

        val serverOnly = summarizeGameSaves(listOf(slot(1, device = "Thor").copy(localUpdatedAt = null)))
        assertEquals(GameRowTrailingFact.NONE, gameRowTrailingFact(serverOnly))

        val serverNewer = summarizeGameSaves(
            listOf(slot(1, status = SaveSyncEntity.STATUS_SERVER_NEWER, device = "Thor"))
        )
        assertEquals(GameRowTrailingFact.NONE, gameRowTrailingFact(serverNewer))
    }

    @Test
    fun `several playthroughs trail with their count ahead of the device fact`() {
        val summary = summarizeGameSaves(listOf(slot(1, device = "Thor"), slot(2, device = "Thor")))
        assertEquals(GameRowTrailingFact.PLAYTHROUGHS, gameRowTrailingFact(summary))
    }

    @Test
    fun `no saves reads as none`() {
        val summary = summarizeGameSaves(emptyList())
        assertEquals(GameSaveState.NONE, summary.state)
        assertEquals(null, summary.newestAt)
        assertEquals(0, summary.playthroughs)
    }
}
