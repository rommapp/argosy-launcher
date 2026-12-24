package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.TitleIdDownloadObserver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.CrossEmulatorSaveMigrator
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.data.sync.VersionSaveHandover.Outcome
import com.nendo.argosy.data.sync.fixtures.versionFilesWith
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.savechannel.ActivateSaveChannelUseCase
import com.nendo.argosy.domain.usecase.state.LaunchStates
import com.nendo.argosy.domain.usecase.state.LaunchStatesUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class LaunchVersionSyncTest {

    private val game = GameEntity(
        id = GAME, title = "Emerald", sortTitle = "emerald", platformId = 7L, platformSlug = "gba", rommId = ROM,
        igdbId = null, localPath = "/roms/Emerald (USA).gba", source = GameSource.ROMM_SYNCED
    )
    private val gameDao = mockk<GameDao> { coEvery { getById(GAME) } returns game }
    private val versionFiles = versionFilesWith(gameDao, FRENCH, "/roms/Emerald (France).gba")
    private val handover = mockk<VersionSaveHandover>()
    private val activeSaves = mockk<ActiveSaveRepository> { coEvery { getActiveChannel(any()) } returns null }
    private val activateChannel = mockk<ActivateSaveChannelUseCase>(relaxed = true)
    private val migrator = mockk<CrossEmulatorSaveMigrator>(relaxed = true)
    private val emulatorResolver = mockk<EmulatorResolver> {
        coEvery { getEmulatorPackageForGame(any(), any(), any()) } returns "com.retroarch"
        every { resolveEmulatorId("com.retroarch") } returns EMULATOR
    }
    private val preferences = mockk<SyncPreferencesRepository> {
        every { this@mockk.preferences } returns flowOf(SyncPreferences(saveSyncEnabled = true, secureSaves = true))
    }
    private val romM = mockk<RomMRepository>(relaxed = true)
    private val saves = mockk<SaveSyncRepository>(relaxed = true)
    private val titleIds = mockk<TitleIdDownloadObserver>(relaxed = true)
    private val states = LaunchStates(FRENCH, EMULATOR, "com.retroarch", "mgba", null, fromSnapshot = false)
    private val launchStates = mockk<LaunchStatesUseCase>(relaxed = true) {
        coEvery { prepare(FRENCH, any()) } returns states
    }

    private val useCase = LaunchWithSyncUseCase(
        gameDao, versionFiles,
        PrepareLaunchSavesUseCase(handover, activeSaves, activateChannel, migrator),
        emulatorResolver, preferences, romM, saves, titleIds, launchStates,
        mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
    )

    @Before
    fun setUp() {
        mockkObject(SavePathRegistry)
        every { SavePathRegistry.canSyncWithSettings(any(), any(), any()) } returns true
        coEvery { handover.beforeLaunch(any(), any()) } returns Outcome.NOT_NEEDED
        serverIs(isReachable = true, hasSnapshots = true)
        preLaunchAnswers(PreLaunchSyncResult.SnapshotSettled)
    }

    @After
    fun tearDown() = unmockkObject(SavePathRegistry)

    private fun serverIs(isReachable: Boolean, hasSnapshots: Boolean) {
        coEvery { romM.isReachable() } returns isReachable
        coEvery { romM.awaitReachable(any()) } returns isReachable
        every { saves.getCapabilities() } returns
            RomMCapabilities.from(if (hasSnapshots) "5.5.0" else "4.9.0", snapshotsEnabled = hasSnapshots)
    }

    private fun preLaunchAnswers(result: PreLaunchSyncResult) {
        coEvery { saves.preLaunchSyncForGame(any(), any(), any(), any(), any()) } returns result
    }

    private suspend fun launch(version: SaveVersion = FRENCH, channelName: String? = null) =
        useCase.invokeWithProgress(version, channelName).toList()

    private fun List<SyncProgress>.readsAsProblem() = any {
        it is SyncProgress.Error || it is SyncProgress.LocalModified || it is SyncProgress.HardcoreConflict ||
            (it is SyncProgress.PreLaunch.Connecting && it.success == false)
    }

    @Test
    fun `another version launches with its own disk check, sync and states, and none of the main file's repairs`() = runTest {
        val progress = launch()

        assertTrue(progress.last() is SyncProgress.PreLaunch.Launching)
        coVerifyOrder {
            handover.beforeLaunch(FRENCH, any())
            migrator.migrateBeforeLaunch(FRENCH)
            saves.checkDiskBeforeLaunch(FRENCH, EMULATOR, null, true)
            launchStates.prepare(FRENCH, null)
            saves.preLaunchSyncForGame(FRENCH, ROM, EMULATOR, null, true)
            launchStates.place(states)
        }
        coVerify(exactly = 0) { saves.checkDiskBeforeLaunch(SaveVersionKeys.mainOf(GAME), any(), any(), any()) }
        coVerify(exactly = 0) { migrator.migrateBeforeLaunch(SaveVersionKeys.mainOf(GAME)) }
        coVerify(exactly = 0) { titleIds.extractTitleIdForGame(any()) }
    }

    @Test
    fun `the main version still gets its repairs`() = runTest {
        launch(SaveVersionKeys.mainOf(GAME))

        coVerify(exactly = 1) { migrator.migrateBeforeLaunch(SaveVersionKeys.mainOf(GAME)) }
        coVerify(exactly = 1) { titleIds.extractTitleIdForGame(GAME) }
    }

    @Test
    fun `a channel asked for is activated on the version that launches, after a shared save changed hands`() = runTest {
        launch(channelName = "speedrun")

        coVerifyOrder {
            handover.beforeLaunch(FRENCH, any())
            activateChannel(FRENCH, "speedrun")
            saves.preLaunchSyncForGame(FRENCH, ROM, EMULATOR, "speedrun", true)
        }
    }

    @Test
    fun `an empty channel launches quietly and takes nothing from the older endpoints`() = runTest {
        preLaunchAnswers(PreLaunchSyncResult.NoServerSave)

        val progress = launch()

        assertTrue(progress.last() is SyncProgress.PreLaunch.Launching)
        assertFalse(progress.readsAsProblem())
        coVerify(exactly = 0) { saves.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a conflict on another version asks with the snapshot choices`() = runTest {
        preLaunchAnswers(
            PreLaunchSyncResult.LocalModified("/saves/french.srm", Instant.EPOCH, "autosave", snapshotConflict = true)
        )

        val asked = launch().filterIsInstance<SyncProgress.LocalModified>().single()

        assertTrue(asked.snapshotConflict)
        assertEquals("/saves/french.srm", asked.localSavePath)
    }

    @Test
    fun `an older server is not asked about another version, and nothing reads as a problem`() = runTest {
        serverIs(isReachable = true, hasSnapshots = false)
        assertFalse(launch().readsAsProblem())

        serverIs(isReachable = false, hasSnapshots = false)
        val offline = launch()

        assertEquals(SyncProgress.Skipped, offline.last())
        assertFalse(offline.readsAsProblem())
        coVerify(exactly = 0) { saves.preLaunchSyncForGame(any(), any(), any(), any(), any()) }
        coVerify(exactly = 2) { saves.checkDiskBeforeLaunch(FRENCH, any(), any(), any()) }
        coVerify(exactly = 2) { launchStates.place(states) }
    }

    @Test
    fun `a version RomM has no file for uses this device alone`() = runTest {
        val localOnly = SaveVersion(GAME, -FRENCH_ROW)
        coEvery { launchStates.prepare(localOnly, any()) } returns states.copy(version = localOnly)

        assertEquals(listOf(SyncProgress.Skipped), launch(localOnly))

        coVerify(exactly = 1) { saves.checkDiskBeforeLaunch(localOnly, EMULATOR, null, true) }
        coVerify(exactly = 1) { launchStates.place(match { it.version == localOnly }) }
        coVerify(exactly = 0) { romM.awaitReachable(any()) }
    }

    @Test
    fun `a shared save that could not be backed up stops the launch's save work and leaves the states to go on`() = runTest {
        coEvery { handover.beforeLaunch(any(), any()) } returns Outcome.FAILED

        assertEquals(SyncProgress.Skipped, launch(channelName = "speedrun").last())

        coVerify(exactly = 0) { activateChannel(any(), any(), any()) }
        coVerify(exactly = 0) { saves.checkDiskBeforeLaunch(any(), any(), any(), any()) }
        coVerify(exactly = 0) { saves.preLaunchSyncForGame(any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { launchStates.place(states) }

        launch(SaveVersionKeys.mainOf(GAME))
        coVerify(exactly = 0) { migrator.migrateBeforeLaunch(any()) }
    }

    @Test
    fun `a version without a save here is fetched from its channel, never from an older server`() = runTest {
        val fetch = slot<suspend (String, String?) -> Boolean>()
        coEvery { handover.beforeLaunch(FRENCH, capture(fetch)) } returns Outcome.HANDED_OVER
        coEvery { saves.downloadSave(FRENCH, EMULATOR, "speedrun", any(), any(), any()) } returns SaveSyncResult.Success()
        launch()

        assertTrue(fetch.captured(EMULATOR, "speedrun"))

        coEvery { saves.downloadSave(FRENCH, EMULATOR, "speedrun", any(), any(), any()) } returns SaveSyncResult.Success(noOp = true)
        assertFalse("an empty channel placed nothing", fetch.captured(EMULATOR, "speedrun"))

        serverIs(isReachable = true, hasSnapshots = false)
        assertFalse(fetch.captured(EMULATOR, "speedrun"))
        coVerify(exactly = 2) { saves.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    private companion object {
        const val GAME = 7L
        const val ROM = 100L
        const val EMULATOR = "retroarch"
        const val FRENCH_ROW = 40L
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
