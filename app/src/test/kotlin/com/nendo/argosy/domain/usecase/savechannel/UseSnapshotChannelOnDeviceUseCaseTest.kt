package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.rememberDeviceChannel
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncEngine
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncResult
import com.nendo.argosy.data.sync.snapshot.SnapshotTarget
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val GAME_ID = 12L
private const val EMULATOR = "argosy"
private const val FILE_ID = 99L

class UseSnapshotChannelOnDeviceUseCaseTest {

    private val activeSaves: ActiveSaveRepository = mockk(relaxed = true)
    private val activateChannel: ActivateSaveChannelUseCase = mockk(relaxed = true)
    private val channelService: SnapshotChannelService = mockk(relaxed = true)
    private val engine: SnapshotSyncEngine = mockk()
    private val handover: VersionSaveHandover = mockk()
    private val useCase = UseSnapshotChannelOnDeviceUseCase(activeSaves, activateChannel, channelService, engine, handover)

    private val version = SaveVersionKeys.mainOf(GAME_ID)
    private val speedrun = RomMChannel(id = "c-speedrun", label = "Speedrun", romFileId = FILE_ID)
    private val latest = SnapshotTarget("Speedrun", "c-speedrun", null)

    @Before
    fun setUp() {
        coEvery { activeSaves.getActiveChannel(GAME_ID) } returns null
        coEvery { handover.beforeLaunch(version, any()) } returns VersionSaveHandover.Outcome.NOT_NEEDED
        coEvery { activateChannel.alongsideSnapshot(version, any()) } returns true
        every { channelService.argosyChannelOf(speedrun) } returns "Speedrun"
        syncBeforeAnswers(SnapshotSyncResult.UpToDate)
    }

    private fun syncBeforeAnswers(result: SnapshotSyncResult) {
        coEvery { engine.sync(version, EMULATOR, null, any(), any(), placesServerSave = false) } returns result
    }

    private fun applyAnswers(target: SnapshotTarget, result: SnapshotSyncResult) {
        coEvery { engine.switchTo(version, EMULATOR, target, any()) } returns result
    }

    private fun verifyChannelUntouched() {
        coVerify(exactly = 0) { activateChannel(any(), any(), any()) }
        coVerify(exactly = 0) { activateChannel.alongsideSnapshot(any(), any()) }
        coVerify(exactly = 0) { channelService.rememberDeviceChannel(any(), any(), any(), any()) }
    }

    @Test
    fun `a picked save is applied together with its channel`() = runTest {
        coEvery { engine.switchTo(version, EMULATOR, latest.copy(snapshotId = 37), any()) } coAnswers {
            arg<suspend (String?) -> Boolean>(3).invoke("Speedrun")
            SnapshotSyncResult.Applied(37)
        }

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun, snapshotId = 37))

        coVerify(exactly = 1) { activateChannel.alongsideSnapshot(version, "Speedrun") }
    }

    @Test
    fun `without a picked save the channel's latest is applied`() = runTest {
        applyAnswers(latest, SnapshotSyncResult.Applied(42))

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))
    }

    @Test
    fun `a failed apply leaves the active channel as it was`() = runTest {
        applyAnswers(latest, SnapshotSyncResult.Failed("the states could not be moved into place"))

        assertEquals(SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN), useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        verifyChannelUntouched()
    }

    @Test
    fun `a server that stops answering is not reported as done`() = runTest {
        applyAnswers(latest, SnapshotSyncResult.NoConnection)

        assertEquals(SnapshotActionResult.Offline, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        verifyChannelUntouched()
    }

    @Test
    fun `an unsent save on the channel before stops the switch`() = runTest {
        syncBeforeAnswers(SnapshotSyncResult.NoConnection)

        assertEquals(SnapshotActionResult.Offline, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        coVerify(exactly = 0) { engine.switchTo(any(), any(), any(), any()) }
        verifyChannelUntouched()
    }

    @Test
    fun `a save before that RomM has moved on without stays here and doesn't stop the switch`() = runTest {
        syncBeforeAnswers(SnapshotSyncResult.Conflict(current = null, currentId = 40))
        applyAnswers(latest.copy(snapshotId = 37), SnapshotSyncResult.Applied(37))

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun, snapshotId = 37))
    }

    @Test
    fun `a version with no save on the device still takes one`() = runTest {
        syncBeforeAnswers(SnapshotSyncResult.Failed("no save on disk to push", SnapshotFailure.NO_SAVE_HERE))
        applyAnswers(latest, SnapshotSyncResult.Applied(42))

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))
    }

    @Test
    fun `another version's save in a shared place is kept and never synced into this version's channel`() = runTest {
        coEvery { handover.beforeLaunch(version, any()) } coAnswers {
            secondArg<suspend (String, String?) -> Boolean>().invoke(EMULATOR, null)
            VersionSaveHandover.Outcome.HANDED_OVER
        }
        applyAnswers(latest, SnapshotSyncResult.Applied(42))

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        coVerify(exactly = 0) { engine.sync(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `another version's save that can't be kept stops the switch`() = runTest {
        coEvery { handover.beforeLaunch(version, any()) } returns VersionSaveHandover.Outcome.FAILED

        assertEquals(SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN), useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        coVerify(exactly = 0) { engine.switchTo(any(), any(), any(), any()) }
    }

    @Test
    fun `a file RomM can't match says so`() = runTest {
        syncBeforeAnswers(SnapshotSyncResult.NotMatched)

        assertEquals(SnapshotActionResult.Failed(SnapshotFailure.NOT_MATCHED), useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))
    }

    @Test
    fun `an empty channel becomes the active one with nothing to place`() = runTest {
        applyAnswers(latest, SnapshotSyncResult.Empty)

        assertEquals(SnapshotActionResult.Done, useCase(GAME_ID, EMULATOR, FILE_ID, speedrun))

        coVerify { activateChannel(version, "Speedrun") }
        coVerify { channelService.rememberDeviceChannel(GAME_ID, "Speedrun", "c-speedrun", FILE_ID) }
    }
}
