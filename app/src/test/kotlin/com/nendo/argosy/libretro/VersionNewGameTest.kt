package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.platform.SigilRestore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class VersionNewGameTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val cache = mockk<SaveCacheManager>(relaxed = true)
    private val activeSaves = mockk<ActiveSaveRepository>()
    private val removed = mutableListOf<Int>()
    private lateinit var saves: File
    private lateinit var states: File

    @Before
    fun setUp() {
        saves = temp.newFolder("saves", "variants", "40")
        states = temp.newFolder("states", "variants", "40")
        coEvery { cache.unitMemberPaths(any(), any(), any()) } answers { listOf(thirdArg<String>()) }
        coEvery { cache.restoreThroughSigil(any()) } returns SigilRestore.NotRouted
        coEvery { cache.cachedFileTarget(any(), any()) } answers { secondArg() }
        coEvery { cache.getMostRecentSave(any()) } returns null
        coEvery { cache.getLatestHardcoreSave(any()) } returns null
        coEvery { activeSaves.getActiveRow(any()) } returns null
        rollbackAnswers(SaveCacheManager.CacheResult.Created(0L, 12L))
    }

    private fun rollbackAnswers(result: SaveCacheManager.CacheResult) {
        coEvery { cache.cacheAsRollback(any(), any(), any()) } returns result
    }

    private fun rolledBackFor(version: SaveVersion, times: Int) = coVerify(exactly = times) {
        cache.cacheAsRollback(version, EmulatorRegistry.BUILTIN_ID, File(saves, "$ROM.srm").absolutePath)
    }

    private fun version(rom: String = ROM) = SaveStateManager(
        savesDir = saves,
        statesDir = states,
        romPath = File(temp.root, "$rom.gbc").absolutePath,
        version = FRENCH,
        activeSaveRepository = activeSaves,
        saveCacheManager = cache,
        diskJudge = mockk(relaxed = true),
        secureSaves = true,
        ownerUserId = 3L,
        onLiveStateRemoved = { slot, _ -> removed += slot }
    )

    private fun File.holding(name: String, text: String): File =
        File(this, name).apply { parentFile?.mkdirs(); writeText(text) }

    private fun File.copiesOf(name: String): List<String> = listFiles().orEmpty()
        .filter { it.name.startsWith("$name.") && it.name.endsWith(".argosy-aside") }
        .map { it.readText() }

    @Test
    fun `a new game keeps the version's save in its own history and its side files beside it`() = runBlocking {
        saves.holding("$ROM.srm", "progress")
        saves.holding("$ROM.rtc", "clock")
        saves.holding("hi/$ROM.hi", "scores")

        val manager = version()
        val result = manager.withRtcFromDisk(manager.restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL))

        assertNull(result.sramData)
        assertNull("the old clock must not reach the new game", result.rtcData)
        assertFalse(File(saves, "$ROM.srm").exists())
        assertEquals(listOf("clock"), saves.copiesOf("$ROM.rtc"))
        assertEquals(listOf("scores"), File(saves, "hi").copiesOf("$ROM.hi"))
        rolledBackFor(FRENCH, times = 1)
        rolledBackFor(SaveVersionKeys.mainOf(GAME), times = 0)
    }

    @Test
    fun `a new game keeps a copy of every state, its screenshot and its save record`() = runBlocking {
        val auto = "$ROM.state.auto"
        states.holding(auto, "auto")
        states.holding("$auto.png", "picture")
        states.holding("$auto.sram", "record")
        states.holding("$ROM.state.resume", "resume")
        states.holding("$ROM.state.q3", "quick")

        val manager = version()
        manager.restoreSaveForLaunchMode(LaunchMode.NEW_HARDCORE)
        manager.initializeFromExistingSave(null)

        assertEquals(listOf("picture"), states.copiesOf("$auto.png"))
        assertEquals(listOf("record"), states.copiesOf("$auto.sram"))
        assertEquals(listOf("resume"), states.copiesOf("$ROM.state.resume"))
        assertEquals(listOf("quick"), states.copiesOf("$ROM.state.q3"))
        assertTrue("auto" in states.copiesOf(auto))
        assertTrue("no slot may offer an old state", manager.getSlotInfoList().all { it.file == null })
        assertFalse(manager.hasQuickSave)
        assertEquals(setOf(-1, -2, 103), removed.toSet())
    }

    @Test
    fun `the kept copy is never adopted by a later launch`() = runBlocking {
        rollbackAnswers(SaveCacheManager.CacheResult.Failed)
        saves.holding("$ROM.srm", "progress")
        saves.holding("${ROM}_1.mcd", "card")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        val later = version()
        later.adoptLegacySaveIfMissing()

        assertNull(later.restoreSaveForLaunchMode(LaunchMode.RESUME).sramData)
        assertFalse(File(saves, "$ROM.srm").exists())
        assertEquals(listOf("progress"), saves.copiesOf("$ROM.srm"))
    }

    private fun mainDiscGame(folder: File): SaveStateManager {
        val roms = temp.newFolder("roms")
        roms.holding("Koudelka (Disc 1).chd", "disc")
        val playlist = roms.holding("Koudelka.m3u", "Koudelka (Disc 1).chd")
        return SaveStateManager(
            savesDir = folder,
            statesDir = states,
            romPath = playlist.absolutePath,
            version = SaveVersionKeys.mainOf(GAME),
            activeSaveRepository = mockk(relaxed = true),
            saveCacheManager = cache,
            diskJudge = mockk(relaxed = true),
            secureSaves = true,
            ownerUserId = 3L
        )
    }

    @Test
    fun `a disc game finds the save it had when its first disc ran as a version`() {
        saves.holding("Koudelka (Disc 1).srm", "old progress")
        val folder = saves.parentFile!!.parentFile!!

        mainDiscGame(folder).adoptLegacySaveIfMissing()

        assertEquals("old progress", File(folder, "Koudelka.srm").readText())
        assertEquals("old progress", File(saves, "Koudelka (Disc 1).srm").readText())
    }

    @Test
    fun `the main version never takes another version's save, even one with its own name`() {
        saves.holding("Koudelka.srm", "french progress")
        saves.holding("Koudelka (France).srm", "french progress")
        val folder = saves.parentFile!!.parentFile!!

        mainDiscGame(folder).adoptLegacySaveIfMissing()

        assertFalse(File(folder, "Koudelka.srm").exists())
    }

    @Test
    fun `a version still finds its own older PlayStation card`() {
        saves.holding("${ROM}_1.mcd", "card")

        version().adoptLegacySaveIfMissing()

        assertEquals("card", File(saves, "$ROM.srm").readText())
    }

    @Test
    fun `a second new game without room in the history leaves the first copy alone`() = runBlocking {
        rollbackAnswers(SaveCacheManager.CacheResult.Failed)
        saves.holding("$ROM.srm", "first")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)
        saves.holding("$ROM.srm", "second")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        assertEquals(setOf("first", "second"), saves.copiesOf("$ROM.srm").toSet())
    }

    @Test
    fun `a save with no copy in the history that cannot be set aside stays in place and loads`() = runBlocking {
        rollbackAnswers(SaveCacheManager.CacheResult.Failed)
        val longName = "x".repeat(240)
        saves.holding("$longName.srm", "progress")
        states.holding("$longName.state1", "state")

        val result = version(longName).restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        assertEquals("progress", result.sramData?.decodeToString())
        assertEquals("progress", File(saves, "$longName.srm").readText())
        assertEquals("state", File(states, "$longName.state1").readText())
        assertTrue(removed.isEmpty())
        assertFalse(result.casualSaveInHardcore)
    }

    @Test
    fun `a new hardcore game that has to keep the old save says so`() = runBlocking {
        rollbackAnswers(SaveCacheManager.CacheResult.Failed)
        val longName = "x".repeat(240)
        saves.holding("$longName.srm", "progress")

        val kept = version(longName).restoreSaveForLaunchMode(LaunchMode.NEW_HARDCORE)
        assertEquals("progress", kept.sramData?.decodeToString())
        assertTrue(kept.casualSaveInHardcore)

        saves.holding("$ROM.srm", "progress")
        val cleared = version().restoreSaveForLaunchMode(LaunchMode.NEW_HARDCORE)
        assertNull(cleared.sramData)
        assertFalse(cleared.casualSaveInHardcore)
    }

    @Test
    fun `files are set aside together or not at all`() {
        val movable = saves.holding("$ROM.srm", "progress")
        val stuck = saves.holding("x".repeat(250), "stuck")

        assertFalse(SetAsideFiles.moveAll(listOf(movable, stuck)))

        assertEquals("progress", movable.readText())
        assertEquals("stuck", stuck.readText())
        assertTrue(saves.copiesOf("$ROM.srm").isEmpty())
    }

    @Test
    fun `resuming a version that has no history yet loads its save and touches nothing`() = runBlocking {
        saves.holding("$ROM.srm", "progress")

        val result = version().restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertEquals("progress", result.sramData?.decodeToString())
        assertEquals("progress", File(saves, "$ROM.srm").readText())
        assertTrue(saves.copiesOf("$ROM.srm").isEmpty())
        rolledBackFor(FRENCH, times = 0)
    }

    @Test
    fun `resuming a version places its own active save, never the main one's`() = runBlocking {
        val own = row(id = 5L, romFileId = FRENCH.romFileId, isHardcore = false)
        coEvery { activeSaves.getActiveRow(FRENCH) } returns own
        coEvery { activeSaves.getActiveRow(SaveVersionKeys.mainOf(GAME)) } returns row(id = 6L, romFileId = 0L, isHardcore = true)
        coEvery { cache.getSaveBytesFromEntity(own) } returns "french".toByteArray()
        coEvery { cache.probeLocalSave(any(), FRENCH, any()) } returns SaveCacheManager.LocalSaveProbe.Absent

        val result = version().restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertEquals("french", result.sramData?.decodeToString())
        assertFalse("the main version's hardcore save says nothing about this one", result.switchToHardcore)
        assertEquals("french", File(saves, "$ROM.srm").readText())
    }

    @Test
    fun `a version resumes hardcore from its own hardcore save, and says so when it only has a casual one`() = runBlocking {
        val hardcore = row(id = 7L, romFileId = FRENCH.romFileId, isHardcore = true)
        coEvery { activeSaves.getActiveRow(FRENCH) } returns hardcore
        coEvery { cache.isValidHardcoreSave(hardcore) } returns true
        coEvery { cache.getSaveBytesFromEntity(hardcore) } returns "hardcore".toByteArray()
        coEvery { cache.probeLocalSave(any(), FRENCH, any()) } returns SaveCacheManager.LocalSaveProbe.Absent
        assertTrue(version().restoreSaveForLaunchMode(LaunchMode.RESUME).switchToHardcore)

        coEvery { activeSaves.getActiveRow(FRENCH) } returns null
        saves.holding("$ROM.srm", "casual")
        val casual = version().restoreSaveForLaunchMode(LaunchMode.RESUME_HARDCORE)
        assertEquals("casual", casual.sramData?.decodeToString())
        assertTrue(casual.casualSaveInHardcore)
    }

    private fun row(id: Long, romFileId: Long, isHardcore: Boolean) = SaveCacheEntity(
        id = id,
        gameId = GAME,
        romFileId = romFileId,
        emulatorId = EmulatorRegistry.BUILTIN_ID,
        cachedAt = Instant.ofEpochMilli(1000),
        saveSize = 3,
        cachePath = "cache/$id.srm",
        isHardcore = isHardcore
    )

    @Test
    fun `a save the core refused is kept in the version's own history before anything is written`() = runBlocking {
        saves.holding("$ROM.srm", "refused")
        rollbackAnswers(SaveCacheManager.CacheResult.Failed)
        assertFalse(version().preserveUnloadedSave())

        rollbackAnswers(SaveCacheManager.CacheResult.Created(0L, 13L))
        assertTrue(version().preserveUnloadedSave())

        assertEquals("refused", File(saves, "$ROM.srm").readText())
        rolledBackFor(FRENCH, times = 2)
        rolledBackFor(SaveVersionKeys.mainOf(GAME), times = 0)
    }

    private companion object {
        const val ROM = "Emerald (France)"
        const val GAME = 7L
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
