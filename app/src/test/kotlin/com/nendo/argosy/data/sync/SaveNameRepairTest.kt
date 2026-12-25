package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.cacheCurrentSave
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.protectBeforeOverwrite
import com.nendo.sigil.SigilSaveMember
import com.nendo.sigil.SigilSaveUnit
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SaveNameRepairTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val emulators = mockk<EmulatorResolver>()
    private val base = mockk<BuiltinSaveBase>()
    private val units = mockk<SaveUnitResolver>()
    private val cache = mockk<SaveCacheManager>()
    private val active = mockk<ActiveSaveRepository>(relaxed = true)
    private val saveSyncDao = mockk<SaveSyncDao>(relaxed = true)
    private val channelDao = mockk<SnapshotChannelDao>(relaxed = true)
    private val prefs = mockk<SyncPreferencesRepository>()
    private val fal = mockk<FileAccessLayer>()
    private val settled = mutableSetOf<Long>()
    private val stateCache = mockk<StateCacheManager>()
    private lateinit var saves: File
    private lateinit var states: File
    private lateinit var game: GameEntity
    private lateinit var repair: SaveNameRepair

    @Before
    fun setUp() {
        saves = temp.newFolder("saves")
        val rom = File(temp.newFolder("snes"), "Zelda.zip")
        ZipOutputStream(rom.outputStream()).use {
            it.putNextEntry(ZipEntry("Zelda (USA).sfc"))
            it.write(1)
        }
        game = GameEntity(
            id = GAME, title = "Zelda", sortTitle = "zelda", platformId = 1L, platformSlug = "snes", rommId = 7L, igdbId = null,
            localPath = rom.absolutePath, source = GameSource.ROMM_SYNCED
        )
        coEvery { gameDao.getById(GAME) } returns game
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(GAME, rom.absolutePath))
        coEvery { emulators.getEmulatorIdForGame(GAME, any(), any()) } returns EmulatorRegistry.BUILTIN_ID
        coEvery { base.forGame(any(), any()) } returns saves.absolutePath
        every { units.contentNameOf(any(), any()) } answers {
            val asked = firstArg<GameEntity>()
            ArchiveRomNaming.contentName(File(asked.localPath!!), asked.platformSlug, secondArg(), asked.isMultiDisc)
        }
        coEvery { units.layoutFor(any(), any(), any()) } returns "snes9x"
        coEvery { units.resolve(any(), any(), any(), any(), any(), any()) } answers { unitFor(File(arg<String>(3)).nameWithoutExtension) }
        coEvery { cache.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            SaveCacheManager.CacheResult.Created(0, CACHED)
        coEvery { active.getActiveRow(GAME) } returns null
        coEvery { active.getActiveChannel(GAME) } returns null
        coEvery { prefs.saveNamesSettled() } answers { settled.toSet() }
        coEvery { prefs.markSaveNameSettled(any()) } answers { settled += firstArg<Long>() }
        every { fal.listFiles(any()) } answers {
            File(firstArg<String>()).listFiles()?.map {
                FileInfo(it.absolutePath, it.name, it.isDirectory, it.isFile, it.length(), it.lastModified())
            }
        }
        every { fal.readBytes(any()) } answers { File(firstArg<String>()).takeIf { it.isFile }?.readBytes() }
        every { fal.copyFile(any(), any()) } answers {
            File(firstArg<String>()).copyTo(File(secondArg<String>()), overwrite = true)
            true
        }
        every { fal.exists(any()) } answers { File(firstArg<String>()).exists() }
        every { fal.isListable(any()) } answers { File(firstArg<String>()).isDirectory }
        every { fal.listFilesUnion(any()) } answers {
            File(firstArg<String>()).listFiles().orEmpty().map {
                FileInfo(it.absolutePath, it.name, it.isDirectory, it.isFile, it.length(), it.lastModified())
            }
        }
        states = temp.newFolder("states")
        val statePaths = mockk<LibretroStatePathResolver>()
        coEvery { statePaths.liveStateBaseDir(GAME) } returns states
        every { stateCache.displaceLiveState(any(), any()) } answers { firstArg<File>().delete() }
        coEvery { cache.protectBeforeOverwrite(any(), any(), any()) } returns true
        val keeper = PlayedSaveKeeper({ cache }, active, channelDao, com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao))
        val move = PlaylistSaveMove(statePaths, { stateCache }, keeper, fal)
        repair = SaveNameRepair(gameDao, emulators, base, units, keeper, move, saveSyncDao, prefs, fal)
    }

    @Test
    fun `a save only sync had is copied to the name the player reads`() = runBlocking {
        save("Zelda.srm", 1)

        repair.repair(GAME)

        assertArrayEquals(byteArrayOf(1), File(saves, "Zelda (USA).srm").readBytes())
        assertArrayEquals("the first copy stays", byteArrayOf(1), File(saves, "Zelda.srm").readBytes())
        coVerify { saveSyncDao.clearLocalPathsForGame(GAME) }
        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }
        assertEquals(setOf(GAME), settled)
    }

    @Test
    fun `two different saves are both kept and the next sync has to ask`() = runBlocking {
        save("Zelda.srm", 1)
        save("Zelda (USA).srm", 2)

        repair.repair(GAME)

        assertArrayEquals(byteArrayOf(1), File(saves, "Zelda.srm").readBytes())
        assertArrayEquals(byteArrayOf(2), File(saves, "Zelda (USA).srm").readBytes())
        coVerifyOrder {
            cache.cacheCurrentSave(
                GAME, EmulatorRegistry.BUILTIN_ID, File(saves, "Zelda (USA).srm").absolutePath, null,
                any(), any(), any(), any(), any(), needsRemoteSync = false, any(), any(), any()
            )
            active.activateCache(GAME, CACHED)
            channelDao.deleteAllForGame(GAME)
        }
        assertEquals(setOf(GAME), settled)
    }

    @Test
    fun `a playlist the player opens by its first disc settles the same way`() = runBlocking {
        playlistGame("Chrono [SLUS-01041].chd", "Chrono [SLUS-01080].chd")
        save("Chrono Cross.srm", 1)
        save("Chrono [SLUS-01041].srm", 2)

        repair.repair(GAME)

        coVerify { channelDao.deleteAllForGame(GAME) }
        assertArrayEquals(byteArrayOf(1), File(saves, "Chrono Cross.srm").readBytes())
        assertArrayEquals(byteArrayOf(2), File(saves, "Chrono [SLUS-01041].srm").readBytes())
    }

    @Test
    fun `a set known by other disc names carries the played save and states to the playlist`() = runBlocking {
        playlistGame("Chrono_CD1_[SLUS-01041].chd", "Chrono_CD2_[SLUS-01080].chd")
        save("Chrono Cross.srm", 1)
        save("Chrono_CD1_[SLUS-01041].srm", 2)
        File(states, "Chrono Cross.state1").writeBytes(byteArrayOf(3))
        File(states, "Chrono Cross.state1.sram").writeBytes(byteArrayOf(6))
        File(states, "Chrono_CD1_[SLUS-01041].state1").writeBytes(byteArrayOf(4))
        File(states, "Chrono_CD1_[SLUS-01041].state1.png").writeBytes(byteArrayOf(5))

        repair.repair(GAME)

        assertArrayEquals(byteArrayOf(2), File(saves, "Chrono Cross.srm").readBytes())
        assertArrayEquals(byteArrayOf(2), File(saves, "Chrono_CD1_[SLUS-01041].srm").readBytes())
        assertArrayEquals(byteArrayOf(4), File(states, "Chrono Cross.state1").readBytes())
        assertArrayEquals(byteArrayOf(5), File(states, "Chrono Cross.state1.png").readBytes())
        val playlistSave = File(saves, "Chrono Cross.srm").absolutePath
        coVerifyOrder {
            cache.protectBeforeOverwrite(GAME, EmulatorRegistry.BUILTIN_ID, playlistSave)
            channelDao.deleteAllForGame(GAME)
            stateCache.displaceLiveState(File(states, "Chrono Cross.state1"), EmulatorRegistry.BUILTIN_ID)
            stateCache.displaceLiveState(File(states, "Chrono Cross.state1.sram"), EmulatorRegistry.BUILTIN_ID)
            fal.copyFile(any(), playlistSave)
            cache.cacheCurrentSave(GAME, EmulatorRegistry.BUILTIN_ID, playlistSave, any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertEquals(setOf(GAME), settled)
    }

    @Test
    fun `a carry that fails after copying still leaves the next sync to ask`() = runBlocking {
        playlistGame("Chrono_CD1.chd", "Chrono_CD2.chd")
        save("Chrono Cross.srm", 1)
        save("Chrono_CD1.srm", 2)
        coEvery { cache.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            SaveCacheManager.CacheResult.Failed

        repair.repair(GAME)

        assertArrayEquals(byteArrayOf(2), File(saves, "Chrono Cross.srm").readBytes())
        coVerify { channelDao.deleteAllForGame(GAME) }
        assertEquals(emptySet<Long>(), settled)
    }

    @Test
    fun `a set with nothing to carry is settled, and one whose folder can't be read is not`() = runBlocking {
        playlistGame("Chrono_CD1.chd", "Chrono_CD2.chd")
        save("Chrono Cross.srm", 1)
        every { fal.listFiles(saves.absolutePath) } returns null

        repair.repair(GAME)
        assertEquals(emptySet<Long>(), settled)

        every { fal.listFiles(saves.absolutePath) } returns emptyList()
        repair.repair(GAME)
        assertEquals(setOf(GAME), settled)
        assertArrayEquals(byteArrayOf(1), File(saves, "Chrono Cross.srm").readBytes())
        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }
    }

    @Test
    fun `a played save alone is carried without a question, and nothing is overwritten without a backup`() = runBlocking {
        playlistGame("Chrono_CD1_[SLUS-01041].chd", "Chrono_CD2_[SLUS-01080].chd")
        save("Chrono_CD1_[SLUS-01041].srm", 2)
        repair.repair(GAME)
        assertArrayEquals(byteArrayOf(2), File(saves, "Chrono Cross.srm").readBytes())
        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }

        settled.clear()
        save("Chrono Cross.srm", 1)
        coEvery { cache.protectBeforeOverwrite(any(), any(), any()) } returns false
        repair.repair(GAME)
        assertArrayEquals(byteArrayOf(1), File(saves, "Chrono Cross.srm").readBytes())
        assertEquals(emptySet<Long>(), settled)
    }

    @Test
    fun `a set the player opens by its playlist keeps the playlist's save`() = runBlocking {
        playlistGame("Chrono Cross (Disc 1).chd", "Chrono Cross (Disc 2).chd")
        save("Chrono Cross.srm", 1)
        save("Chrono Cross (Disc 1).srm", 2)

        repair.repair(GAME)

        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }
        assertEquals(emptySet<Long>(), settled)
    }

    private fun playlistGame(vararg discs: String) {
        val dir = temp.newFolder("psx")
        discs.forEach { File(dir, it).writeBytes(byteArrayOf(1)) }
        val playlist = File(dir, "Chrono Cross.m3u").apply { writeText(discs.joinToString("\n")) }
        coEvery { gameDao.getById(GAME) } returns game.copy(platformSlug = "psx", localPath = playlist.absolutePath)
    }

    @Test
    fun `equal saves need no question`() = runBlocking {
        save("Zelda.srm", 1)
        save("Zelda (USA).srm", 1)

        repair.repair(GAME)

        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }
        assertEquals(setOf(GAME), settled)
    }

    @Test
    fun `a save that could not be cached leaves the game for the next start`() = runBlocking {
        save("Zelda.srm", 1)
        save("Zelda (USA).srm", 2)
        coEvery { cache.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            SaveCacheManager.CacheResult.Failed

        repair.repair(GAME)

        coVerify(exactly = 0) { channelDao.deleteAllForGame(any()) }
        assertEquals(emptySet<Long>(), settled)
    }

    @Test
    fun `a save another game or emulator uses is left alone`() = runBlocking {
        save("Zelda.srm", 1)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(GAME + 1, "/roms/snes/Zelda.sfc"))
        repair.repair(GAME)

        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        coEvery { emulators.getEmulatorIdForGame(GAME, any(), any()) } returns "retroarch"
        repair.repair(GAME)

        assertFalse(File(saves, "Zelda (USA).srm").exists())
        assertEquals(emptySet<Long>(), settled)
    }

    @Test
    fun `the saves of the game's other versions keep their names and bytes`() = runBlocking {
        val variants = File(saves, "variants/62").apply { mkdirs() }
        File(variants, "Zelda.srm").writeBytes(byteArrayOf(7))
        File(variants, "Zelda (Japan).srm").writeBytes(byteArrayOf(8))
        save("Zelda.srm", 1)
        save("Zelda (USA).srm", 2)

        repair.repair(GAME)

        assertEquals(setOf("Zelda.srm", "Zelda (Japan).srm"), variants.list()!!.toSet())
        assertArrayEquals(byteArrayOf(7), File(variants, "Zelda.srm").readBytes())
        assertArrayEquals(byteArrayOf(8), File(variants, "Zelda (Japan).srm").readBytes())
        coVerify(exactly = 0) {
            cache.cacheCurrentSave(
                match { it.romFileId != SaveVersionKeys.MAIN_FILE },
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()
            )
        }
        coVerify(exactly = 0) { active.activateCache(match { it.romFileId != SaveVersionKeys.MAIN_FILE }, any()) }
        io.mockk.verify(exactly = 0) { fal.copyFile(match { "variants" in it }, any()) }
        io.mockk.verify(exactly = 0) { fal.copyFile(any(), match { "variants" in it }) }
    }

    private class Hold(val game: GameEntity) {
        val reached = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
    }

    private fun holdAt(id: Long): Hold {
        val hold = Hold(game.copy(id = id, localPath = File(temp.root, "Other $id.zip").absolutePath))
        coEvery { base.forGame(match { it.id == id }, any()) } coAnswers {
            hold.reached.complete(Unit)
            hold.release.await()
            saves.absolutePath
        }
        return hold
    }

    @Test
    fun `a launch's game is settled while the library is still on another one, and only once`() = runBlocking {
        save("Zelda.srm", 1)
        val first = holdAt(GAME + 1)
        val second = holdAt(GAME + 2)
        coEvery { gameDao.getDownloadedRommGameIds() } returns listOf(first.game.id, second.game.id, GAME)
        coEvery { gameDao.getByIds(any()) } returns listOf(first.game, second.game, game)

        withTimeout(TIMEOUT_MS) {
            val library = launch { repair.repairOnce() }
            first.reached.await()
            val launched = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) { repair.repair(GAME) }
            first.release.complete(Unit)
            launched.join()

            assertEquals(setOf(GAME), settled)
            assertTrue("the library's repair is still running", library.isActive)

            second.release.complete(Unit)
            library.join()
        }
        coVerify(exactly = 1) { prefs.markSaveNameSettled(GAME) }
    }

    private fun save(name: String, value: Byte) = File(saves, name).writeBytes(byteArrayOf(value))

    private fun unitFor(base: String): ResolvedSaveUnit {
        val members = saves.listFiles().orEmpty().filter { it.nameWithoutExtension == base }.map {
            SigilSaveMember(path = it.name, entry = it.name, roleCode = SigilSaveMember.Role.Primary.code, present = true)
        }
        val unit = SigilSaveUnit(
            key = base, shapeCode = SigilSaveUnit.Shape.Single.code, members = members, expected = emptyList(),
            unkeyed = emptyList(), artifact = "", contentHash = "", identityHash = ""
        )
        return ResolvedSaveUnit(saves.absolutePath, "snes9x", unit)
    }

    private companion object {
        const val GAME = 5L
        const val CACHED = 11L
        const val TIMEOUT_MS = 10_000L
    }
}
