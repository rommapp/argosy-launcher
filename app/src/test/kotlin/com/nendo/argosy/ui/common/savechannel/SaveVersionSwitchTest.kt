package com.nendo.argosy.ui.common.savechannel

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.sync.NamedVersion
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewDelegate
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import com.nendo.argosy.ui.common.versionNamesOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SaveVersionSwitchTest {

    private val holder = SaveChannelStateHolder()
    private var active = USA
    private val activeVersions = mockk<ActiveVersionRepository> {
        coEvery { of(GAME) } answers { active }
        coEvery { makeActive(GAME, any()) } answers { active = if (secondArg<Long?>() == JAPAN_FILE) JAPAN else USA }
    }
    private val versionNames = mockk<VersionNames> {
        coEvery { of(GAME) } returns listOf(
            NamedVersion(USA, null, "USA", "Zelda (USA).sfc"),
            NamedVersion(JAPAN, JAPAN_FILE, "Japan", "Zelda (Japan).sfc")
        )
    }
    private val versions = SaveVersionDelegate(holder, activeVersions, versionNames)
    private val snapshots = mockk<SnapshotViewDelegate>(relaxed = true) { coEvery { isAvailable(any()) } returns true }
    private val activeSaves = mockk<ActiveSaveRepository>(relaxed = true) {
        coEvery { getActiveRow(any<SaveVersion>()) } returns null
        coEvery { registeredChannels(any<SaveVersion>()) } returns emptyList()
        coEvery { getActiveChannel(USA) } returns "Main"
        coEvery { getActiveChannel(JAPAN) } returns "Speedrun"
    }
    private val delegate = SaveChannelDelegate(
        holder = holder,
        savesDelegate = mockk(relaxed = true),
        statesDelegate = mockk(relaxed = true),
        snapshotDelegate = snapshots,
        versionDelegate = versions,
        saveSyncRepository = mockk(relaxed = true),
        activeSaveRepository = activeSaves,
        soundManager = mockk(relaxed = true)
    )

    @Test
    fun `the save manager opens on the version Play starts`() = runTest {
        active = JAPAN

        delegate.show(this, GAME, activeChannel = "Main")
        advanceUntilIdle()

        assertEquals(JAPAN, holder.currentVersion)
        assertEquals("Japan", delegate.state.value.versionName)
        assertEquals("Speedrun", delegate.state.value.activeChannel)
        verify(exactly = 1) { snapshots.start(any(), true, "Japan") }
    }

    @Test
    fun `picking a version moves the save manager, its channel and Play to it`() = runTest {
        delegate.show(this, GAME, activeChannel = "Main")
        advanceUntilIdle()

        versions.open()
        assertEquals(0, delegate.state.value.versionPickerIndex)
        versions.move(1)
        delegate.chooseVersion(this, delegate.state.value.versionPickerIndex!!)
        advanceUntilIdle()

        coVerify(exactly = 1) { activeVersions.makeActive(GAME, JAPAN_FILE) }
        assertEquals(JAPAN, holder.currentVersion)
        assertEquals("Japan", delegate.state.value.versionName)
        assertEquals("Speedrun", delegate.state.value.activeChannel)
        assertNull(delegate.state.value.versionPickerIndex)
        verify(exactly = 1) { snapshots.start(any(), true, "Japan") }
    }

    @Test
    fun `picking the version already on screen only closes the list`() = runTest {
        delegate.show(this, GAME, activeChannel = "Main")
        advanceUntilIdle()

        versions.open()
        delegate.chooseVersion(this, 0)
        advanceUntilIdle()

        coVerify(exactly = 0) { activeVersions.makeActive(any(), any()) }
        assertNull(delegate.state.value.versionPickerIndex)
        verify(exactly = 1) { snapshots.start(any(), any(), any()) }
    }

    @Test
    fun `the list neither opens nor switches while an action on this game's saves runs`() = runTest {
        delegate.show(this, GAME, activeChannel = "Main")
        advanceUntilIdle()
        versions.open()
        val finish = CompletableDeferred<Unit>()
        val action = launch { holder.whileActing(GAME) { finish.await() } }
        advanceUntilIdle()

        delegate.chooseVersion(this, 1)
        advanceUntilIdle()
        versions.open()

        coVerify(exactly = 0) { activeVersions.makeActive(any(), any()) }
        assertEquals(USA, holder.currentVersion)
        assertNull(holder.state.value.versionPickerIndex)

        finish.complete(Unit)
        action.join()
        versions.open()
        assertEquals(0, holder.state.value.versionPickerIndex)
    }

    @Test
    fun `an action that fails or is cancelled gives the list back`() = runTest {
        versions.load(GAME)

        runCatching { holder.whileActing(GAME) { error("no space left") } }
        assertFalse(holder.isSaveActionRunning)

        val action = launch { holder.whileActing(GAME) { awaitCancellation() } }
        advanceUntilIdle()
        assertTrue(holder.isSaveActionRunning)
        action.cancelAndJoin()

        versions.open()
        assertEquals(0, holder.state.value.versionPickerIndex)
    }

    @Test
    fun `an action on another game or one of two that ended changes nothing for the other`() = runTest {
        versions.load(GAME)
        val first = launch { holder.whileActing(GAME) { awaitCancellation() } }
        val second = launch { holder.whileActing(GAME) { awaitCancellation() } }
        val otherGame = launch { holder.whileActing(GAME + 1) { awaitCancellation() } }
        advanceUntilIdle()

        first.cancelAndJoin()
        assertTrue(holder.isSaveActionRunning)
        second.cancelAndJoin()
        assertFalse(holder.isSaveActionRunning)
        otherGame.cancelAndJoin()
    }

    @Test
    fun `a busy snapshot keeps the list shut`() = runTest {
        versions.load(GAME)
        holder.state.value = holder.state.value.copy(snapshot = SnapshotViewState(isBusy = true))

        versions.open()

        assertNull(holder.state.value.versionPickerIndex)
    }

    @Test
    fun `the list wraps at both ends`() = runTest {
        versions.load(GAME)
        versions.open()

        versions.move(-1)
        assertEquals(1, holder.state.value.versionPickerIndex)
        versions.move(1)
        assertEquals(0, holder.state.value.versionPickerIndex)
    }

    @Test
    fun `a game with one version has no row and no list`() = runTest {
        coEvery { versionNames.of(GAME) } returns listOf(NamedVersion(USA, null, "USA", "Zelda (USA).sfc"))

        versions.load(GAME)
        versions.open()

        assertNull(holder.state.value.versionName)
        assertNull(holder.state.value.versionPickerIndex)
    }

    @Test
    fun `versions are named by the tags of their files, and longer where those are the same`() {
        assertEquals(listOf("USA", "Japan"), versionNamesOf(listOf("Zelda (USA).sfc", "Zelda (Japan).sfc")))
        assertEquals(listOf("USA, Rev 1", "USA"), versionNamesOf(listOf("Zelda (USA) (Rev 1).sfc", "Zelda (USA).sfc")))
        assertEquals(
            listOf("Zelda, USA", "Zelda Redux, USA"),
            versionNamesOf(listOf("Zelda (USA).sfc", "Zelda Redux (USA).sfc"))
        )
        assertEquals(listOf("Zelda", "Zelda Redux"), versionNamesOf(listOf("Zelda.sfc", "Zelda Redux.sfc")))
        assertEquals(listOf("Zelda (USA).sfc", "Zelda (USA).smc"), versionNamesOf(listOf("Zelda (USA).sfc", "Zelda (USA).smc")))
    }

    private companion object {
        const val GAME = 5L
        const val JAPAN_FILE = 12L
        val USA: SaveVersion = SaveVersionKeys.mainOf(GAME)
        val JAPAN = SaveVersion(GAME, 150L)
    }
}
