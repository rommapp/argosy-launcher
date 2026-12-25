package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveCacheManager.CacheResult
import com.nendo.argosy.data.repository.SaveCacheManager.LocalSaveProbe
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncOrchestrator
import com.nendo.argosy.data.sync.VersionSaveHandover.Outcome
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class VersionSaveHandoverTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class CachedSave(val row: SaveCacheEntity, val bytes: String)

    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<GameFileDao>()
    private val sharedSaves = mockk<SharedVersionSaves>()
    private val ownership = mockk<SaveOwnershipTracker>()
    private val activeSaves = mockk<ActiveSaveRepository>()
    private val cache = mockk<SaveCacheManager>()
    private val orchestrator = mockk<SaveSyncOrchestrator>()
    private val apiClient = mockk<SaveSyncApiClient>()
    private val preferences = mockk<SyncPreferencesRepository>()
    private val migrator = mockk<CrossEmulatorSaveMigrator> {
        coEvery { migrateBeforeLaunch(any()) } returns CrossEmulatorSaveMigrator.Outcome.Untouched
    }
    private val emulatorResolver = mockk<EmulatorResolver> {
        coEvery { getEmulatorPackageForGame(any(), any(), any()) } returns "com.retroarch"
        every { resolveEmulatorId("com.retroarch") } returns EMULATOR
    }

    private val history = mutableListOf<CachedSave>()
    private val active = mutableMapOf<SaveVersion, Long>()
    private var disk: String? = null
    private var owner: SaveVersion? = null
    private var isBackupWorking = true
    private var isRestoreWorking = true

    private val handover = VersionSaveHandover(
        versionFiles = VersionFileResolver(
            gameDao, gameFileDao, mockk { coEvery { of(any(), any()) } returns VersionFileIds.NONE }
        ),
        saveVersionKeys = SaveVersionKeys(mockk(), gameFileDao),
        sharedSaves = sharedSaves,
        saveOwnershipTracker = ownership,
        activeSaveRepository = activeSaves,
        saveCacheManager = cache,
        orchestrator = orchestrator,
        apiClient = apiClient,
        emulatorResolver = emulatorResolver,
        syncPreferencesRepository = preferences,
        crossEmulatorSaveMigrator = migrator
    )

    @Before
    fun setUp() {
        val french = GameFileEntity(
            id = FRENCH_ROW, gameId = GAME, rommFileId = FRENCH.romFileId, fileName = "Lunar (France).iso", filePath = "roms",
            category = "game", fileSize = 1L, localPath = "/roms/Lunar (France).iso", isLaunchTarget = true
        )
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = "gba", title = "Lunar", sortTitle = "lunar",
            localPath = "/roms/Lunar (USA).iso", rommId = 10L, igdbId = null, source = GameSource.ROMM_SYNCED
        )
        coEvery { gameFileDao.getById(FRENCH_ROW) } returns french
        coEvery { gameFileDao.getByRommFileId(FRENCH.romFileId) } returns french
        coEvery { gameFileDao.getVariantsForGame(GAME) } returns listOf(french)

        coEvery { orchestrator.lookupSystemSave(any(), any(), any()) } answers { if (disk == null) SaveLookup.Absent else SaveLookup.Found(PATH) }
        coEvery { ownership.claim(any(), any()) } returns SaveClaim.Unowned
        coEvery { ownership.lastVersionAt(PATH, EMULATOR) } answers { owner }
        coEvery { ownership.record(any(), any(), any(), any(), any(), any()) } answers { owner = arg(3) }
        coEvery { sharedSaves.otherVersionAt(PATH, EMULATOR, any()) } answers { owner?.takeIf { it != thirdArg<SaveVersion>() } }
        coEvery { sharedSaves.sharingWith(MAIN, EMULATOR) } returns listOf(FRENCH)
        coEvery { sharedSaves.sharingWith(FRENCH, EMULATOR) } returns listOf(MAIN)
        secureSaves(true)
        coEvery { activeSaves.getActiveChannel(any()) } returns null
        coEvery { activeSaves.getActiveRow(any()) } answers { activeOf(firstArg())?.row }
        coEvery { activeSaves.activateCache(any(), any()) } answers { active[firstArg()] = secondArg(); true }
        stubCache()
    }

    private fun secureSaves(isOn: Boolean) {
        coEvery { preferences.isSecureSaves() } returns isOn
    }

    private fun stubCache() {
        coEvery { cache.probeLocalSave(PATH, any(), EMULATOR) } answers { disk?.let { LocalSaveProbe.Present(it) } ?: LocalSaveProbe.Absent }
        coEvery { cache.findCachedByHash(any(), any(), any()) } answers {
            savesOf(firstArg()).firstOrNull { it.bytes == secondArg<String>() || it.row.identityHash == thirdArg<String?>() }?.row
        }
        coEvery { cache.getMostRecentSave(any()) } answers { savesOf(firstArg()).lastOrNull { !it.row.isRollback }?.row }
        coEvery { cache.archiveRootNames(any()) } returns null
        every { cache.getCacheFile(any()) } answers { temp.newFile() }
        coEvery { cache.cacheAsRollback(any(), EMULATOR, PATH) } answers { store(firstArg(), isRollback = true) }
        coEvery {
            cache.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } answers {
            store(firstArg(), isRollback = false).also { if (it is CacheResult.Created) { active[firstArg()] = it.cacheId; owner = firstArg() } }
        }
        coEvery { apiClient.clearSavesBeforeRestore(PATH, any(), any(), any(), any(), any()) } answers { disk = null; true }
        coEvery { cache.restoreSave(any(), PATH, EMULATOR) } answers {
            val save = history.first { it.row.id == firstArg<Long>() }
            val isPlaced = isRestoreWorking || save.row.version == MAIN
            if (isPlaced) {
                disk = save.bytes
                owner = save.row.version
            }
            isPlaced
        }
    }

    private fun store(version: SaveVersion, isRollback: Boolean): CacheResult {
        if (!isBackupWorking) return CacheResult.Failed
        val bytes = disk ?: return CacheResult.Absent
        return CacheResult.Created(0L, hold(version, bytes, isRollback))
    }

    private fun hold(version: SaveVersion, bytes: String, isRollback: Boolean = false, emulatorId: String = EMULATOR): Long {
        val id = history.size + 1L
        val row = SaveCacheEntity(
            id = id, gameId = version.gameId, romFileId = version.romFileId, emulatorId = emulatorId, cachedAt = Instant.ofEpochSecond(id),
            saveSize = 1L, cachePath = "$id.srm", contentHash = bytes, identityHash = bytes, isRollback = isRollback
        )
        history += CachedSave(row, bytes)
        return id
    }

    private fun savesOf(version: SaveVersion) = history.filter { it.row.version == version }

    private fun activeOf(version: SaveVersion) = active[version]?.let { id -> history.first { it.row.id == id } }

    private suspend fun launch(version: SaveVersion) = handover.beforeLaunch(version) { _, _ -> false }

    private fun play(version: SaveVersion, bytes: String) {
        disk = bytes
        owner = version
        active[version] = hold(version, bytes)
    }

    @Test
    fun `alternating versions each get their own save back, and neither ever takes the other's`() = runTest {
        play(MAIN, "us 1")

        assertEquals(Outcome.HANDED_OVER, launch(FRENCH))
        assertEquals("a version with no save starts from the device's", "us 1", disk)
        assertEquals(FRENCH, owner)
        play(FRENCH, "french 1")

        assertEquals(Outcome.HANDED_OVER, launch(MAIN))
        assertEquals("us 1", disk)
        play(MAIN, "us 2")

        assertEquals(Outcome.HANDED_OVER, launch(FRENCH))
        assertEquals("french 1", disk)
        assertEquals(FRENCH, owner)
        assertEquals("us 2", activeOf(MAIN)?.bytes)
        assertEquals(listOf("us 1", "us 2"), savesOf(MAIN).map { it.bytes })
        assertEquals(listOf("us 1", "french 1"), savesOf(FRENCH).map { it.bytes })
    }

    @Test
    fun `a save changed outside Argosy is kept for the version that had it before the other one's is placed`() = runTest {
        play(MAIN, "us 1")
        launch(FRENCH)
        play(FRENCH, "french 1")
        launch(MAIN)
        disk = "us changed outside"

        assertEquals(Outcome.HANDED_OVER, launch(FRENCH))

        assertEquals("french 1", disk)
        assertEquals("us changed outside", savesOf(MAIN).last().bytes)
        assertEquals("with Secure Saves on the active save stays", "us 1", activeOf(MAIN)?.bytes)
    }

    @Test
    fun `with Secure Saves off that change becomes the previous version's active save`() = runTest {
        secureSaves(false)
        play(MAIN, "us 1")
        active[FRENCH] = hold(FRENCH, "french 1")
        disk = "us changed outside"

        assertEquals(Outcome.HANDED_OVER, launch(FRENCH))

        assertEquals("french 1", disk)
        assertEquals("us changed outside", activeOf(MAIN)?.bytes)
    }

    @Test
    fun `a backup that fails leaves the save where it is, for either version`() = runTest {
        for ((last, next) in listOf(MAIN to FRENCH, FRENCH to MAIN)) {
            history.clear()
            active.clear()
            active[next] = hold(next, "next")
            disk = "last"
            owner = last
            isBackupWorking = false

            assertEquals(Outcome.FAILED, launch(next))

            assertEquals("last", disk)
            assertEquals(last, owner)
        }
        coVerify(exactly = 0) { apiClient.clearSavesBeforeRestore(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { cache.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a save that cannot be placed puts the previous one back`() = runTest {
        active[FRENCH] = hold(FRENCH, "french 1")
        play(MAIN, "us 1")
        isRestoreWorking = false

        assertEquals(Outcome.FAILED, launch(FRENCH))

        assertEquals("us 1", disk)
        assertEquals(MAIN, owner)
    }

    @Test
    fun `a version last played in another emulator gets its own save, and never the one left there`() = runTest {
        for ((last, next) in listOf(FRENCH to MAIN, MAIN to FRENCH)) {
            play(last, "last")
            active[next] = hold(next, "next", emulatorId = "builtin")
            coEvery { migrator.migrateBeforeLaunch(next) } answers {
                assertEquals("the other version's save is out of the way first", null, disk)
                disk = "next converted"
                CrossEmulatorSaveMigrator.Outcome.Placed
            }

            assertEquals(Outcome.HANDED_OVER, launch(next))

            assertEquals("next converted", disk)
            assertEquals("last", activeOf(last)?.bytes)
        }
    }

    @Test
    fun `a save no emulator here can take leaves the place empty instead of with the other version's`() = runTest {
        play(FRENCH, "french 1")
        active[MAIN] = hold(MAIN, "us 1", emulatorId = "builtin")
        coEvery { migrator.migrateBeforeLaunch(MAIN) } returns
            CrossEmulatorSaveMigrator.Outcome.Refused(CrossEmulatorSaveMigrator.Refusal.NO_ROUTE)

        assertEquals(Outcome.HANDED_OVER, launch(MAIN))

        assertEquals(null, disk)
        assertEquals("us 1", activeOf(MAIN)?.bytes)
        assertEquals("french 1", activeOf(FRENCH)?.bytes)
    }

    @Test
    fun `two emulators that read one save file need no conversion`() = runTest {
        play(FRENCH, "french 1")
        active[MAIN] = hold(MAIN, "us 1", emulatorId = "retroarch_64")

        assertEquals(Outcome.HANDED_OVER, launch(MAIN))

        assertEquals("us 1", disk)
    }

    @Test
    fun `a session without a sync carries the save across emulators, unless the place is still another version's`() = runTest {
        play(FRENCH, "french 1")
        handover.beforeSession(GAME, FRENCH_ROW)
        coVerify(exactly = 1) { migrator.migrateBeforeLaunch(FRENCH) }

        active[MAIN] = hold(MAIN, "us 1")
        isBackupWorking = false
        disk = "french 2"
        assertEquals(Outcome.FAILED, handover.beforeSession(GAME, null))
        coVerify(exactly = 0) { migrator.migrateBeforeLaunch(MAIN) }
    }

    @Test
    fun `a save nobody changed since another version had it is not the session's`() = runTest {
        coEvery { ownership.recordedHash(PATH, EMULATOR) } returns "french 1"
        play(FRENCH, "french 1")

        assertEquals(true, handover.isStillAnothers(MAIN, EMULATOR, PATH))
        assertEquals(false, handover.isStillAnothers(FRENCH, EMULATOR, PATH))

        disk = "saved in this session"
        assertEquals(false, handover.isStillAnothers(MAIN, EMULATOR, PATH))
    }

    @Test
    fun `after a failed handover the same bytes written again stay the other version's, for either version`() = runTest {
        coEvery { ownership.recordedHash(PATH, EMULATOR) } returns "last"
        isBackupWorking = false
        for ((last, next) in listOf(MAIN to FRENCH, FRENCH to MAIN)) {
            disk = "last"
            owner = last
            assertEquals(Outcome.FAILED, launch(next))

            assertEquals(true, handover.isStillAnothers(next, EMULATOR, PATH))

            disk = "played by next"
            assertEquals(false, handover.isStillAnothers(next, EMULATOR, PATH))
        }
    }

    @Test
    fun `a clock that moved does not make another version's save the session's`() = runTest {
        coEvery { ownership.recordedHash(PATH, EMULATOR) } returns "french 1"
        play(FRENCH, "french 1")

        coEvery { cache.probeLocalSave(PATH, any(), EMULATOR) } returns LocalSaveProbe.Present("french 1, later clock", "french 1")
        assertEquals(true, handover.isStillAnothers(MAIN, EMULATOR, PATH))

        coEvery { cache.probeLocalSave(PATH, any(), EMULATOR) } returns LocalSaveProbe.Present("us 1, later clock", "us 1")
        assertEquals(false, handover.isStillAnothers(MAIN, EMULATOR, PATH))
    }

    @Test
    fun `an unrecorded shared save is the main file's and gets its first copy there`() = runTest {
        disk = "from before"

        assertEquals(Outcome.HANDED_OVER, launch(FRENCH))

        assertEquals("from before", activeOf(MAIN)?.bytes)
        assertEquals("from before", activeOf(FRENCH)?.bytes)
        assertEquals("from before", disk)
        assertEquals(FRENCH, owner)
    }

    @Test
    fun `without a record the save's content tells whose it is`() = runTest {
        play(FRENCH, "french 1")
        active[MAIN] = hold(MAIN, "us 1")
        owner = null

        assertEquals(Outcome.NOT_NEEDED, launch(FRENCH))
        assertEquals(Outcome.HANDED_OVER, launch(MAIN))
        assertEquals("us 1", disk)
    }

    @Test
    fun `a version with no save here takes the server's before the device's`() = runTest {
        play(MAIN, "us 1")

        val outcome = handover.beforeLaunch(FRENCH) { emulatorId, _ ->
            assertEquals(EMULATOR, emulatorId)
            disk = "french from the server"
            true
        }

        assertEquals(Outcome.HANDED_OVER, outcome)
        assertEquals("french from the server", disk)
        assertEquals("us 1", activeOf(MAIN)?.bytes)
        assertEquals(emptyList<String>(), savesOf(FRENCH).map { it.bytes })
    }

    @Test
    fun `a game with one version, an empty place and a version's own save need nothing`() = runTest {
        assertEquals(Outcome.NOT_NEEDED, launch(FRENCH))

        play(FRENCH, "french 1")
        assertEquals(Outcome.NOT_NEEDED, handover.beforeSession(GAME, FRENCH_ROW))

        owner = FRENCH
        coEvery { gameFileDao.getVariantsForGame(GAME) } returns emptyList()
        assertEquals(Outcome.NOT_NEEDED, handover.beforeSession(GAME, null))
        assertEquals("french 1", disk)
    }

    private companion object {
        const val GAME = 7L
        const val FRENCH_ROW = 40L
        const val EMULATOR = "retroarch"
        const val PATH = "/saves/Lunar.srm"
        val MAIN = SaveVersionKeys.mainOf(GAME)
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
