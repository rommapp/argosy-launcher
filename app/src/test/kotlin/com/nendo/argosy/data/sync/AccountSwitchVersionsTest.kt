package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.GameVersionRow
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.fixtures.noSharedSaves
import com.nendo.argosy.data.sync.fixtures.versionFilesWith
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class AccountSwitchVersionsTest {

    private val gameDao = mockk<GameDao>()
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val ownershipDao = mockk<SaveOwnershipDao>(relaxed = true)
    private val cacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val syncRepository = mockk<SaveSyncRepository>(relaxed = true)
    private val variantResolver = mockk<VariantResolver>()
    private val frenchRow = GameFileEntity(
        id = 40L, gameId = GAME, rommFileId = FRENCH.romFileId, fileName = "Lunar (France).iso", filePath = "roms",
        category = "game", fileSize = 1L, localPath = "/roms/Lunar (France).iso", isLaunchTarget = true
    )
    private val gameFileDao = mockk<GameFileDao> { coEvery { getById(frenchRow.id) } returns frenchRow }
    private val sharedSaves = noSharedSaves()
    private val versionFiles = versionFilesWith(gameDao, FRENCH, "/roms/Lunar (France).iso")

    private val service = AccountSwitchArtifactService(
        gameDao, saveCacheDao, ownershipDao, cacheManager, syncRepository, mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true), versionFiles, sharedSaves
    )
    private val incoming = AccountSwitchIncomingSaves(
        saveCacheDao, ownershipDao, versionFiles, sharedSaves,
        ActiveVersionRepository(gameDao, variantResolver, SaveVersionKeys(mockk(), gameFileDao)), service
    )

    @Before
    fun setUp() {
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = "wii", title = "Lunar", sortTitle = "lunar",
            localPath = "/roms/Lunar (USA).iso", rommId = 8L, igdbId = null, source = GameSource.ROMM_SYNCED
        ).copy(rommFileName = "Lunar (USA).iso", mainRomFileId = US_FILE)
        coEvery { variantResolver.resolveVariant(any()) } returns null
        coEvery { ownershipDao.getInTransition() } returns emptyList()
        coEvery { ownershipDao.get(any(), any()) } returns null
        coEvery { saveCacheDao.getVersionsForOwner(TO) } returns
            listOf(GameVersionRow(GAME, US_FILE), GameVersionRow(GAME, FRENCH.romFileId))
        coEvery { saveCacheDao.getPlaceableForOwner(GAME, US_FILE, TO) } returns cache(1L, US_FILE)
        coEvery { saveCacheDao.getPlaceableForOwner(GAME, SaveVersionKeys.MAIN_FILE, TO) } returns cache(1L, US_FILE)
        coEvery { saveCacheDao.getPlaceableForOwner(GAME, FRENCH.romFileId, TO) } returns cache(2L, FRENCH.romFileId)
        coEvery { cacheManager.restoreSave(any(), any(), any()) } returns true
        coEvery { syncRepository.discoverSavePath(any(), any(), any(), any()) } returns null
        coEvery { syncRepository.constructSavePath(match { it.isMain }, any(), any(), any(), any()) } returns "/saves/US.sav"
        coEvery { syncRepository.constructSavePath(match { !it.isMain }, any(), any(), any(), any()) } returns "/saves/FR.sav"
    }

    private fun cache(id: Long, romFileId: Long) = SaveCacheEntity(
        id = id, gameId = GAME, emulatorId = EMULATOR, cachedAt = Instant.ofEpochSecond(id), saveSize = 1L,
        cachePath = "$id.sav", channelName = "autosave", romFileId = romFileId, ownerUserId = TO
    )

    private fun clearedRow(romFileId: Long) = SaveOwnershipEntity(
        id = 5L, savePath = "/saves/shared.sav", emulatorId = EMULATOR, ownerUserId = null, contentHash = null,
        transitionState = SaveOwnershipEntity.STATE_CLEARED, updatedAt = Instant.EPOCH, gameId = GAME, romFileId = romFileId
    )

    private fun bothWriteOneSave() {
        coEvery { sharedSaves.sharingWith(SaveVersionKeys.mainOf(GAME), any()) } returns listOf(FRENCH)
    }

    private suspend fun placeAll() = incoming.artifactsFor(TO).forEach { service.place(it, TO) }

    @Test
    fun `each version's save goes to that version's own path`() = runTest {
        placeAll()

        coVerify(exactly = 1) { cacheManager.restoreSave(1L, "/saves/US.sav", EMULATOR) }
        coVerify(exactly = 1) { cacheManager.restoreSave(2L, "/saves/FR.sav", EMULATOR) }
    }

    @Test
    fun `only the active version's save takes a place two versions share`() = runTest {
        bothWriteOneSave()
        val row = clearedRow(FRENCH.romFileId)
        coEvery { ownershipDao.getInTransition() } returns listOf(row)
        coEvery { ownershipDao.getById(5L) } returns row

        placeAll()

        coVerify(exactly = 1) { cacheManager.restoreSave(1L, "/saves/shared.sav", EMULATOR) }
        coVerify(exactly = 0) { cacheManager.restoreSave(2L, any(), any()) }
    }

    @Test
    fun `another version that Play starts takes a shared place from the main one`() = runTest {
        coEvery { variantResolver.resolveVariant(any()) } returns frenchRow
        coEvery { sharedSaves.sharingWith(FRENCH, any()) } returns listOf(SaveVersionKeys.mainOf(GAME))

        assertEquals(listOf(FRENCH), incoming.artifactsFor(TO).map { it.version })
    }

    @Test
    fun `a shared place stays empty when the account has no save of the active version`() = runTest {
        bothWriteOneSave()
        coEvery { saveCacheDao.getVersionsForOwner(TO) } returns listOf(GameVersionRow(GAME, FRENCH.romFileId))

        assertEquals(emptyList<AccountSwitchArtifact>(), incoming.artifactsFor(TO))
    }

    @Test
    fun `the version that last had a shared save is the one archived`() = runTest {
        val fal = mockk<com.nendo.argosy.data.storage.FileAccessLayer> { io.mockk.every { exists(any()) } returns true }
        val teardown = AccountSwitchArtifactService(
            gameDao, saveCacheDao, ownershipDao, cacheManager, syncRepository, mockk(relaxed = true), mockk(relaxed = true),
            fal, versionFiles, sharedSaves
        )
        coEvery {
            cacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Failed

        teardown.tearDown(
            clearedRow(FRENCH.romFileId).copy(transitionState = SaveOwnershipEntity.STATE_STABLE, ownerUserId = 1L), 1L, TO, false
        )

        coVerify(exactly = 1) {
            cacheManager.cacheCurrentSave(FRENCH, EMULATOR, any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    private companion object {
        const val GAME = 7L
        const val TO = 2L
        const val US_FILE = 61L
        const val EMULATOR = "dolphin"
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
