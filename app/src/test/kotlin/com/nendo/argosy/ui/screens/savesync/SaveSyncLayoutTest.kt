package com.nendo.argosy.ui.screens.savesync

import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.domain.model.DeviceKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SaveSyncLayoutTest {

    private fun device(name: String) = DeviceSummary(
        deviceId = name,
        deviceName = name,
        kind = DeviceKind.UNKNOWN,
        client = null,
        clientVersion = null,
        saveCount = 1,
        latestSyncAt = null
    )

    private fun slot(status: String) = SaveSlotEntry(
        saveSyncId = 1L,
        channelName = null,
        channelDisplay = "",
        syncStatus = status,
        lastSyncedAt = null,
        localUpdatedAt = null,
        serverUpdatedAt = null,
        lastSyncDeviceName = null,
        isLastSyncThisDevice = false,
        isJustSynced = false
    )

    private fun game(id: Long, status: String) = GameSaveRow(
        gameId = id,
        title = "Game $id",
        platformDisplayName = "",
        coverPath = null,
        slots = listOf(slot(status))
    )

    @Test
    fun `conflict rows sit under their header`() {
        assertEquals(1, saveSyncListIndex(listOf(2, 1, 0, 4), contentIndex = 0))
        assertEquals(2, saveSyncListIndex(listOf(2, 1, 0, 4), contentIndex = 1))
    }

    @Test
    fun `in progress rows follow the conflict group and their own header`() {
        assertEquals(4, saveSyncListIndex(listOf(2, 1, 0, 4), contentIndex = 2))
        assertEquals(1, saveSyncListIndex(listOf(0, 1, 0, 4), contentIndex = 0))
    }

    @Test
    fun `game rows follow every group above them`() {
        assertEquals(6, saveSyncListIndex(listOf(2, 1, 0, 4), contentIndex = 3))
        assertEquals(1, saveSyncListIndex(listOf(0, 0, 0, 4), contentIndex = 0))
        assertEquals(5, saveSyncListIndex(listOf(2, 0, 0, 4), contentIndex = 3))
        assertEquals(4, saveSyncListIndex(listOf(0, 2, 0, 4), contentIndex = 2))
    }

    @Test
    fun `waiting rows take their own header above the settled games`() {
        assertEquals(1, saveSyncListIndex(listOf(0, 0, 2, 4), contentIndex = 0))
        assertEquals(4, saveSyncListIndex(listOf(0, 0, 2, 4), contentIndex = 2))
        assertEquals(8, saveSyncListIndex(listOf(1, 1, 2, 4), contentIndex = 4))
    }

    @Test
    fun `games with a save waiting to upload lead the settled games in focus order`() {
        val state = SaveSyncUiState(
            gameRows = listOf(
                game(1L, SaveSyncEntity.STATUS_SYNCED),
                game(2L, SaveSyncEntity.STATUS_PENDING_UPLOAD),
                game(3L, SaveSyncEntity.STATUS_SERVER_NEWER),
                game(4L, SaveSyncEntity.STATUS_LOCAL_NEWER)
            )
        )

        assertEquals(listOf(2L, 4L), state.waitingRows.map { it.gameId })
        assertEquals(listOf(1L, 3L), state.settledRows.map { it.gameId })
        assertEquals(listOf("game:2", "game:4", "game:1", "game:3"), state.contentRows.map { it.key })
        assertEquals(false, state.settledGamesSynced)
        assertEquals(4, state.copy(focusedRowKey = "game:1").focusedListIndex)
    }

    @Test
    fun `the device group names the most recent device and counts the rest`() {
        val group = saveSyncDeviceGroup(listOf(device("Thor"), device("Odin"), device("Web")))
        assertEquals(listOf("Thor"), group.named.map { it.deviceName })
        assertEquals(2, group.more)
    }

    @Test
    fun `one other device leaves nothing to count`() {
        val group = saveSyncDeviceGroup(listOf(device("Thor")))
        assertEquals(1, group.named.size)
        assertEquals(0, group.more)
    }

    @Test
    fun `no other devices names none`() {
        val group = saveSyncDeviceGroup(emptyList())
        assertEquals(0, group.named.size)
        assertEquals(0, group.more)
    }

    @Test
    fun `the scan stop leads the rows only while connected`() {
        assertEquals(emptyList<SaveSyncRow>(), SaveSyncUiState().allRows)
        val connected = SaveSyncUiState(deviceCard = ThisDeviceCard(isConnected = true))
        assertEquals(listOf<SaveSyncRow>(ScanRow), connected.allRows)
    }

    @Test
    fun `a header stop has no list index`() {
        val state = SaveSyncUiState(
            deviceCard = ThisDeviceCard(isConnected = true),
            focusedRowKey = ScanRow.key
        )
        assertEquals(null, state.focusedListIndex)
    }

    @Test
    fun `the verdict puts conflicts ahead of the rest`() {
        assertEquals(SaveSyncVerdict.NOT_CONNECTED, SaveSyncUiState().verdict)
        val connected = SaveSyncUiState(deviceCard = ThisDeviceCard(isConnected = true), isLoading = false)
        assertEquals(SaveSyncVerdict.UP_TO_DATE, connected.verdict)
        assertEquals(SaveSyncVerdict.LOADING, connected.copy(isLoading = true).verdict)
    }
}
