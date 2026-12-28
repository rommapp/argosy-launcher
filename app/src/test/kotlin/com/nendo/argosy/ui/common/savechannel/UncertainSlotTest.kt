package com.nendo.argosy.ui.common.savechannel

import com.nendo.argosy.domain.model.UnifiedSaveEntry
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant

class UncertainSlotTest {

    private val holder = SaveChannelStateHolder()
    private val saves = mockk<SaveChannelSavesDelegate>(relaxed = true)
    private val delegate = SaveChannelDelegate(
        holder = holder,
        savesDelegate = saves,
        statesDelegate = mockk(relaxed = true),
        snapshotDelegate = mockk(relaxed = true),
        versionDelegate = mockk(relaxed = true),
        saveSyncRepository = mockk(relaxed = true),
        activeSaveRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true)
    )

    private fun entry(ms: Long, uncertainWith: String?) = UnifiedSaveEntry(
        localCacheId = ms, timestamp = Instant.ofEpochMilli(ms), size = 1, channelName = "traded",
        source = UnifiedSaveEntry.Source.LOCAL, uncertainWith = uncertainWith
    )

    private fun choose(vararg entries: UnifiedSaveEntry) {
        holder.rawEntries = entries.toList()
        holder.state.value = holder.state.value.copy(
            selectedTab = SaveTab.SAVES,
            saveFocusColumn = SaveFocusColumn.SLOTS,
            saveSlots = listOf(SaveSlotItem("traded", "traded", isActive = false, saveCount = entries.size, latestTimestamp = null)),
            selectedSlotIndex = 0
        )
        delegate.confirmSelection(TestScope(), "argosy", onSaveStatusChanged = {})
    }

    @Test
    fun `a slot whose latest save a friend may not have asks before it is used`() {
        val latest = entry(2, "Ana")
        choose(entry(1, null), latest)
        assertEquals(latest, holder.state.value.restoreSelectedEntry.takeIf { holder.state.value.showRestoreConfirmation })
        verify(exactly = 0) { saves.confirmSlotOrHistory(any(), any(), any(), any()) }
    }

    @Test
    fun `a slot the player saved in since is used right away`() {
        choose(entry(1, "Ana"), entry(2, null))
        assertFalse(holder.state.value.showRestoreConfirmation)
        verify(exactly = 1) { saves.confirmSlotOrHistory(any(), any(), any(), any()) }
    }
}
