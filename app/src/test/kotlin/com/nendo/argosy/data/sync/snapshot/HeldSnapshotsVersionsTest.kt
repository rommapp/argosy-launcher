package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.fixtures.noSharedSaves
import com.nendo.argosy.data.sync.fixtures.versionFilesWith
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HeldSnapshotsVersionsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val engine = mockk<SnapshotSyncEngine>()
    private val store = mockk<HeldSnapshotStore>(relaxed = true)
    private val active = mockk<ActiveSaveRepository>()
    private val sharedSaves = noSharedSaves()
    private val held = mutableListOf<HeldSnapshot>()
    private lateinit var game: GameEntity
    private lateinit var snapshots: HeldSnapshots

    @Before
    fun setUp() {
        val usRom = temp.newFile("Hyrule (USA).sfc")
        val frenchRom = temp.newFile("Hyrule (France).sfc")
        game = GameEntity(
            id = GAME, platformId = 1L, platformSlug = "snes", title = "Hyrule", sortTitle = "hyrule",
            localPath = usRom.path, rommId = 8L, igdbId = null, source = GameSource.ROMM_SYNCED
        ).copy(rommFileName = usRom.name, mainRomFileId = 61L)
        coEvery { gameDao.getById(GAME) } returns game
        coEvery { active.getActiveRow(any()) } returns null
        coEvery { active.getActiveChannel(any()) } answers { if (firstArg<SaveVersion>() == FRENCH) "Speedrun" else null }
        coEvery { engine.collectHeld(any<VersionFile>(), any(), any(), any(), any()) } answers {
            snapshotOf(firstArg<VersionFile>().version, thirdArg())
        }
        every { store.keep(capture(held), any()) } returns true
        val syncPreferences = mockk<SyncPreferencesRepository>()
        every { syncPreferences.preferences } returns flowOf(SyncPreferences(saveSyncEnabled = true))
        val emulators = mockk<EmulatorResolver> { coEvery { getEmulatorIdForGame(any(), any(), any()) } returns EMULATOR }
        snapshots = HeldSnapshots(
            engine, store, emulators, active, syncPreferences, mockk(relaxed = true),
            versionFilesWith(gameDao, FRENCH, frenchRom.path), sharedSaves
        )
    }

    private fun snapshotOf(version: SaveVersion, channel: String?) = HeldSnapshot(
        ownerUserId = 1L, version = version, rommId = 8L, romPath = null, emulatorId = EMULATOR, channelName = channel,
        parentSnapshotId = null, isParentByChoice = false, isHardcore = false, save = null, states = emptyList()
    )

    @Test
    fun `deleting a game holds each version on its own channel`() = runTest {
        snapshots.hold(game)

        assertEquals(
            listOf(SaveVersionKeys.mainOf(GAME) to null, FRENCH to "Speedrun"), held.map { it.version to it.channelName }
        )
    }

    @Test
    fun `a save two versions share is held for the one it belongs to`() = runTest {
        coEvery { sharedSaves.ownsSave(FRENCH, EMULATOR) } returns false

        snapshots.hold(game)

        coVerify(exactly = 1) { engine.collectHeld(match<VersionFile> { it.isMain }, EMULATOR, any(), any(), ownsSave = true) }
        coVerify(exactly = 1) { engine.collectHeld(match<VersionFile> { !it.isMain }, EMULATOR, any(), any(), ownsSave = false) }
    }

    private companion object {
        const val GAME = 7L
        const val EMULATOR = "builtin"
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
