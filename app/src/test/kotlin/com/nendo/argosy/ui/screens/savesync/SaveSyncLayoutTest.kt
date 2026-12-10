package com.nendo.argosy.ui.screens.savesync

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

    @Test
    fun `conflict rows sit under their header`() {
        assertEquals(1, saveSyncListIndex(attention = 2, inProgress = 1, contentIndex = 0))
        assertEquals(2, saveSyncListIndex(attention = 2, inProgress = 1, contentIndex = 1))
    }

    @Test
    fun `in progress rows follow the conflict group and their own header`() {
        assertEquals(4, saveSyncListIndex(attention = 2, inProgress = 1, contentIndex = 2))
        assertEquals(1, saveSyncListIndex(attention = 0, inProgress = 1, contentIndex = 0))
    }

    @Test
    fun `game rows follow every group above them`() {
        assertEquals(6, saveSyncListIndex(attention = 2, inProgress = 1, contentIndex = 3))
        assertEquals(1, saveSyncListIndex(attention = 0, inProgress = 0, contentIndex = 0))
        assertEquals(5, saveSyncListIndex(attention = 2, inProgress = 0, contentIndex = 3))
        assertEquals(4, saveSyncListIndex(attention = 0, inProgress = 2, contentIndex = 2))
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
