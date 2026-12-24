package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.cacheAsRollback
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class SaveFormRepairLaunchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val cache = mockk<SaveCacheManager>(relaxed = true)
    private val activeSaveRepository = mockk<ActiveSaveRepository>()
    private val events = mutableListOf<String>()

    private fun launchWith(diskBytes: ByteArray, rewritten: ByteArray?): Pair<SaveStateManager, File> {
        val saves = tempFolder.newFolder("saves")
        val primary = File(saves, "$ROM_STEM.srm").apply { writeBytes(diskBytes) }
        coEvery { activeSaveRepository.getActiveRow(GAME_ID) } returns SaveCacheEntity(
            gameId = GAME_ID,
            emulatorId = EmulatorRegistry.BUILTIN_ID,
            cachedAt = Instant.ofEpochMilli(1000),
            saveSize = diskBytes.size.toLong(),
            cachePath = "cache/x.srm",
            activeSaveApplied = true
        )
        val manager = SaveStateManager(
            savesDir = saves,
            statesDir = tempFolder.newFolder("states"),
            romPath = File(saves, "$ROM_STEM.gba").absolutePath,
            version = SaveVersionKeys.mainOf(GAME_ID),
            activeSaveRepository =activeSaveRepository,
            saveCacheManager = cache,
            diskJudge = mockk(relaxed = true),
            secureSaves = true,
            ownerUserId = null,
            formRepair = SaveStateManager.FormRepair(
                needed = { it % 512 == 16L },
                repair = { file ->
                    events += "repair ${file.absolutePath}"
                    if (rewritten != null) file.writeBytes(rewritten)
                    rewritten != null
                }
            )
        )
        return manager to primary
    }

    private fun rollback(result: SaveCacheManager.CacheResult) {
        coEvery { cache.cacheAsRollback(GAME_ID, EmulatorRegistry.BUILTIN_ID, any()) } answers {
            events += "rollback ${thirdArg<String>()}"
            result
        }
    }

    @Test
    fun `a footered save is kept as a rollback, rewritten, and the rewritten bytes load`() = runBlocking {
        rollback(SaveCacheManager.CacheResult.Created(timestamp = 1L, cacheId = 5L))
        val (manager, primary) = launchWith(FOOTERED, rewritten = CHIP)

        val result = manager.restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertArrayEquals(CHIP, result.sramData)
        assertArrayEquals(CHIP, primary.readBytes())
        assertEquals(listOf("rollback ${primary.absolutePath}", "repair ${primary.absolutePath}"), events)
    }

    @Test
    fun `a refused rewrite loads the save as it was`() = runBlocking {
        rollback(SaveCacheManager.CacheResult.Duplicate(cacheId = 5L, contentHash = "h"))
        val (manager, primary) = launchWith(FOOTERED, rewritten = null)

        val result = manager.restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertArrayEquals(FOOTERED, result.sramData)
        assertArrayEquals(FOOTERED, primary.readBytes())
    }

    @Test
    fun `no rewrite happens without a rollback copy`() = runBlocking {
        rollback(SaveCacheManager.CacheResult.Failed)
        val (manager, primary) = launchWith(FOOTERED, rewritten = CHIP)

        val result = manager.restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertArrayEquals(FOOTERED, result.sramData)
        assertArrayEquals(FOOTERED, primary.readBytes())
        assertEquals(listOf("rollback ${primary.absolutePath}"), events)
    }

    @Test
    fun `a save already in the core's form is neither copied nor rewritten`() = runBlocking {
        val (manager, _) = launchWith(CHIP, rewritten = ByteArray(1))

        val result = manager.restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertArrayEquals(CHIP, result.sramData)
        assertEquals(emptyList<String>(), events)
        coVerify(exactly = 0) { cache.cacheAsRollback(any(), any(), any()) }
    }

    private companion object {
        const val GAME_ID = 3L
        const val ROM_STEM = "Pokemon Emerald (USA)"
        val CHIP = ByteArray(1024) { 0x5A }
        val FOOTERED = CHIP + ByteArray(16) { 0x01 }
    }
}
