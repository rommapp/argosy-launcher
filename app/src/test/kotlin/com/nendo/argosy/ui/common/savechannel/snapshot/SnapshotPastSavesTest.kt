package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelEntry
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.domain.usecase.savechannel.UseSnapshotChannelOnDeviceUseCase
import com.nendo.argosy.hardware.SaveScreenshotCapture
import com.nendo.argosy.ui.common.savechannel.SaveChannelStateHolder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * "main" has 30 saves, 100 down to 71, and was forked from save 5 of "old", which has 40 down to 1.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotPastSavesTest {

    private val holder = SaveChannelStateHolder().apply { state.value = state.value.copy(emulatorId = EMULATOR) }
    private val service = mockk<SnapshotChannelService> { coEvery { cachedSaves(any(), any()) } returns emptyList() }
    private val useOnDevice = mockk<UseSnapshotChannelOnDeviceUseCase>()
    private val runner = SnapshotActionRunner(
        holder = holder,
        service = service,
        useChannelOnDevice = useOnDevice,
        useLocalSaveCopy = mockk(),
        romMRepository = mockk<RomMRepository> { every { buildMediaUrlPublic(any()) } returns null },
        saveScreenshots = mockk<SaveScreenshotCapture> {
            every { snapshotThumbFor(any()) } returns null
            every { fileFor(any()) } returns File("none")
        },
        notificationManager = mockk(relaxed = true)
    )
    private val delegate = SnapshotViewDelegate(holder, runner)

    private val view get() = holder.state.value.snapshot!!
    private val list get() = view.pastSaves!!

    private fun snapshot(id: Long, parent: Long? = id - 1, channelId: String? = null) = RomMSnapshot(
        id = id, digest = "d$id", parentSnapshotId = parent, createdAt = "2026-12-20T10:00:00Z", channelId = channelId
    )

    private fun saves(newest: Long, oldest: Long, firstParent: Long? = null): List<RomMSnapshot> =
        (newest downTo oldest).map { if (it == oldest && firstParent != null) snapshot(it, firstParent) else snapshot(it) }

    private fun channel(id: String, current: Long, count: Int) = SnapshotChannelEntry(
        RomMChannel(id = id, label = id, currentSnapshotId = current, romFileId = FILE, current = snapshot(current), snapshotCount = count),
        emptyList()
    )

    private fun libraryOf(deviceSnapshotId: Long?) = SnapshotLibrary(
        romFileId = FILE,
        mine = listOf(channel("main", 100, 30), channel("old", 40, 40)),
        community = emptyList(),
        backups = emptyList(),
        deviceChannelId = "main",
        deviceSnapshotId = deviceSnapshotId
    )

    private fun TestScope.open(deviceSnapshotId: Long? = 98) {
        coEvery { service.cached(any()) } returns null
        coEvery { service.load(any()) } returns libraryOf(deviceSnapshotId)
        coEvery { service.localCopies(any(), any()) } returns emptyList()
        coEvery { service.history("main", null) } returns saves(100, 81)
        coEvery { service.history("main", 81) } returns saves(80, 71, firstParent = 5)
        coEvery { service.history("old", null) } returns saves(40, 21)
        coEvery { service.history("old", 21) } returns saves(20, 1)
        coEvery { service.snapshot(5) } returns snapshot(5, channelId = "old")
        delegate.start(this, showsTimeline = true)
        advanceUntilIdle()
    }

    private fun TestScope.openList() {
        delegate.confirm(this) {}
        advanceUntilIdle()
    }

    private fun TestScope.loadAll() {
        delegate.loadOlderPastSaves(this, isAtEnd = true)
        advanceUntilIdle()
    }

    @Test
    fun `the list opens latest first with the save in play marked, and nothing else on the server read`() = runTest {
        open()
        openList()

        assertEquals("main", list.label)
        assertEquals(30, list.saveCount)
        assertEquals((100L downTo 81L).toList(), list.cards.map { it.snapshotId })
        assertEquals(listOf(98L), list.cards.filter { it.isActive }.map { it.snapshotId })
        assertTrue(list.hasMore)
        assertNull(list.fork)
        coVerify(exactly = 0) { service.history("main", 81) }
    }

    @Test
    fun `a version picked while an action's reload runs never gets the other version's channels`() = runTest {
        open()
        val first = holder.currentVersion
        val second = SaveVersion(first.gameId, 62L)
        val slowReload = CompletableDeferred<SnapshotLibrary>()
        coEvery { service.load(first) } coAnswers { slowReload.await() }
        coEvery { service.load(second) } returns libraryOf(null).copy(mine = listOf(channel("other", 7, 1)))
        coEvery { useOnDevice(any(), any(), any(), any(), any()) } returns SnapshotActionResult.Done
        every { service.argosyChannelOf(any()) } returns "main"
        runner.useOnDevice(this, "main", onSaveStatusChanged = {})
        advanceUntilIdle()

        holder.currentVersion = second
        runner.start(this)
        advanceUntilIdle()
        slowReload.complete(libraryOf(98))
        advanceUntilIdle()

        assertEquals(listOf("other"), view.mine.map { it.channelId })
        assertEquals(listOf("other"), holder.snapshotLibrary.value!!.mine.map { it.channel.id })
    }

    @Test
    fun `older saves load as the cursor nears the end`() = runTest {
        open()
        openList()

        repeat(14) { delegate.moveVertical(1) }
        delegate.loadOlderPastSaves(this)
        advanceUntilIdle()
        assertEquals(20, list.cards.size)

        delegate.moveVertical(1)
        delegate.loadOlderPastSaves(this)
        advanceUntilIdle()

        assertEquals(30, list.cards.size)
        assertEquals(15, list.focusIndex)
        assertFalse(list.hasMore)
    }

    @Test
    fun `a page that fails keeps what is loaded and is not asked for again by itself`() = runTest {
        open()
        coEvery { service.history("main", 81) } returns null
        openList()

        loadAll()

        assertEquals(20, list.cards.size)
        assertTrue(list.hasMore && list.hasOlderFailed)
        assertFalse(list.canLoadOlder)
        assertNull(list.fork)
    }

    @Test
    fun `the first save of a forked channel is followed by the save it came from`() = runTest {
        open()
        openList()
        loadAll()

        assertEquals("old", list.fork?.channelLabel)
        assertEquals(5L, list.fork?.card?.snapshotId)
        assertEquals(31, list.rowCount)
    }

    @Test
    fun `the fork row opens that channel's list on that save`() = runTest {
        open()
        openList()
        loadAll()

        delegate.tapPastSave(this, index = 30)
        advanceUntilIdle()

        assertEquals("old", list.channelId)
        assertEquals(5L, list.focusedCard?.snapshotId)
        coVerify(exactly = 1) { service.history("old", 21) }
    }

    @Test
    fun `a fork whose save is gone or in a channel out of sight has no row`() = runTest {
        open()
        coEvery { service.snapshot(5) } returns null
        openList()
        loadAll()
        assertNull(list.fork)
        assertEquals(30, list.rowCount)

        coEvery { service.snapshot(5) } returns snapshot(5, channelId = "someone else's")
        runner.clear()
        open()
        coEvery { service.snapshot(5) } returns snapshot(5, channelId = "someone else's")
        openList()
        loadAll()
        assertNull(list.fork)
    }

    @Test
    fun `picking a save shows it in the panel with its place in the channel`() = runTest {
        open()
        openList()

        repeat(3) { delegate.moveVertical(1) }
        delegate.confirm(this) {}
        advanceUntilIdle()

        val panel = view.panel!!
        assertNull(view.pastSaves)
        assertEquals(SnapshotStop.PanelButton, view.stop)
        assertEquals(97L, panel.card.snapshotId)
        assertEquals(3, panel.behindLatest)
        assertEquals(100L, panel.latest?.snapshotId)
        assertEquals(96L, (panel.origin as SnapshotOriginUi.Continues).card.snapshotId)

        assertTrue(delegate.back())
        assertEquals(SnapshotStop.MineTiles, view.stop)
        assertEquals(97L, view.panel?.card?.snapshotId)
        assertFalse(delegate.back())
    }

    @Test
    fun `moving to another channel puts the panel back on that channel's latest save`() = runTest {
        open()
        openList()
        delegate.tapPastSave(this, index = 4)
        delegate.back()

        delegate.moveVertical(1)
        advanceUntilIdle()
        assertEquals("old", view.panel?.channelId)
        assertEquals(40L, view.panel?.card?.snapshotId)
        assertEquals(0, view.panel?.behindLatest)

        delegate.moveVertical(-1)
        advanceUntilIdle()
        assertEquals(100L, view.panel?.card?.snapshotId)
        assertNull(view.panel?.latest)
    }

    @Test
    fun `the button applies the picked save, and does nothing on the active one`() = runTest {
        open(deviceSnapshotId = 100)
        coEvery { useOnDevice(any(), any(), any(), any(), any()) } returns SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN)
        delegate.moveHorizontal(1)
        delegate.confirm(this) {}
        advanceUntilIdle()
        coVerify(exactly = 0) { useOnDevice(any(), any(), any(), any(), any()) }

        delegate.back()
        openList()
        delegate.tapPastSave(this, index = 1)
        var changes = 0
        delegate.confirm(this) { changes++ }
        advanceUntilIdle()

        coVerify(exactly = 1) { useOnDevice(holder.currentVersion, EMULATOR, FILE, match { it.id == "main" }, 99L) }
        assertEquals("a failed apply changes nothing on screen", 0, changes)
        assertEquals(99L, view.panel?.card?.snapshotId)
    }

    @Test
    fun `a file RomM has no match for is told apart from a failed load`() = runTest {
        open()
        coEvery { service.load(any()) } returns null
        coEvery { service.isMissingOnServer(any()) } returns true
        delegate.start(this, versionName = "Japan")
        advanceUntilIdle()

        assertTrue(view.loadFailed && view.hasNoMatchingFile)
        assertEquals("the other versions stay in reach", SnapshotStop.Version, view.stop)
    }

    private companion object {
        const val EMULATOR = "argosy"
        const val FILE = 9L
    }
}
