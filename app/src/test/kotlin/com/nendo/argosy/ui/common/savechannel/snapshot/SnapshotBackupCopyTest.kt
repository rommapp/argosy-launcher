package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.sync.snapshot.LocalSaveCopy
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelEntry
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
import com.nendo.argosy.ui.common.savechannel.SaveChannelStateHolder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SnapshotBackupCopyTest {

    private val holder = SaveChannelStateHolder()
    private val runner = mockk<SnapshotActionRunner>(relaxed = true)
    private val delegate = SnapshotViewDelegate(holder, runner)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val channel = RomMChannel(id = "c-1", label = "default", isOwn = true)
    private val library = SnapshotLibrary(
        romFileId = 9L,
        mine = listOf(SnapshotChannelEntry(channel, emptyList())),
        community = emptyList(),
        backups = listOf(RomMSave(id = 7, romId = 1, userId = 1, fileName = "server.srm", updatedAt = "2026-12-23T00:00:00Z")),
        deviceChannelId = "c-1"
    )

    @Before
    fun setUp() {
        every { runner.ownChannels() } returns listOf(channel)
        every { runner.entryOf("c-1") } returns library.mine.single()
        val local = LocalSaveCopy(cacheId = 5L, fileName = "local.srm", cachedAt = Instant.EPOCH, uncertainWith = "Ana")
        val state = SnapshotUiMapper(mediaUrl = { null }).applyLibrary(SnapshotViewState(), library, listOf(local))
        holder.state.value = holder.state.value.copy(snapshot = state)
    }

    private val picker get() = holder.state.value.snapshot?.copyPicker

    private fun open(index: Int) {
        holder.updateSnapshot { it.copy(stop = SnapshotStop.Backup(index)) }
        delegate.confirm(scope) {}
    }

    private fun choose(row: Int) {
        repeat(row) { delegate.moveVertical(1) }
        delegate.confirm(scope) {}
    }

    @Test
    fun `saves on this device are listed before the server's`() {
        assertEquals(listOf("local.srm" to true, "server.srm" to false), holder.state.value.snapshot?.backups?.map { it.fileName to it.isOnDevice })
    }

    @Test
    fun `the menu names the friend who may not have the save`() {
        open(0)
        assertEquals("Ana", picker?.uncertainWith)
        delegate.back()

        open(1)
        assertNull(picker?.uncertainWith)
    }

    @Test
    fun `only a save on this device can go back to it`() {
        open(0)
        assertEquals(listOf(SnapshotCopyRow.THIS_DEVICE, SnapshotCopyRow.NEW_CHANNEL), picker?.leadingRows)
        delegate.back()

        open(1)
        assertEquals(listOf(SnapshotCopyRow.NEW_CHANNEL), picker?.leadingRows)
    }

    @Test
    fun `each row of a local save's menu does what it says`() {
        val source = SnapshotSaveSource.LocalCopy(5L)
        open(0)
        choose(0)
        verify(exactly = 1) { runner.useLocalCopy(scope, 5L, any()) }

        delegate.back()
        open(0)
        choose(2)
        verify(exactly = 1) { runner.push(scope, match { it is SnapshotPush.MakeSnapshot && it.source == source && it.channel == channel }) }

        delegate.back()
        open(0)
        choose(1)
        assertNull(picker)
        assertEquals(source, holder.state.value.snapshot?.labelEntry?.backup)
    }
}
