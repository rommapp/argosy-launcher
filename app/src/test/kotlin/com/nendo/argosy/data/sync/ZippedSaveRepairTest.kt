package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.sigil.SigilSaveMember
import com.nendo.sigil.SigilSaveUnit
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZippedSaveRepairTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val emulators = mockk<EmulatorResolver>()
    private val units = mockk<SaveUnitResolver>()
    private val cache = mockk<SaveCacheManager>()
    private val active = mockk<ActiveSaveRepository>(relaxed = true)
    private val saveSyncDao = mockk<SaveSyncDao>(relaxed = true)
    private val channelDao = mockk<SnapshotChannelDao>(relaxed = true)
    private val prefs = mockk<SyncPreferencesRepository>()
    private val fal = mockk<FileAccessLayer>()
    private val settled = mutableSetOf<Long>()
    private lateinit var saves: File
    private lateinit var game: GameEntity
    private lateinit var repair: ZippedSaveRepair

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
        val base = mockk<BuiltinSaveBase>()
        coEvery { base.forGame(any(), any()) } returns saves.absolutePath
        every { units.contentNameOf(any(), any()) } answers {
            ArchiveRomNaming.contentName(File(firstArg<GameEntity>().localPath!!), "snes", secondArg())
        }
        coEvery { units.layoutFor(any(), any(), any()) } returns "snes9x"
        coEvery { units.resolve(any(), any(), any(), any(), any(), any()) } answers { unitFor(File(arg<String>(3)).nameWithoutExtension) }
        coEvery { cache.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            SaveCacheManager.CacheResult.Created(0, CACHED)
        coEvery { active.getActiveRow(GAME) } returns null
        coEvery { active.getActiveChannel(GAME) } returns null
        coEvery { prefs.zippedSavesSettled() } answers { settled.toSet() }
        coEvery { prefs.markZippedSaveSettled(any()) } answers { settled += firstArg<Long>() }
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
        repair = ZippedSaveRepair(gameDao, emulators, base, units, { cache }, active, saveSyncDao, channelDao, prefs, fal)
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
    }
}
