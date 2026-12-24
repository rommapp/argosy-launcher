package com.nendo.argosy.libretro

import com.nendo.argosy.data.repository.SaveCacheManager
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

class VersionNewGameTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val cache = mockk<SaveCacheManager>(relaxed = true)
    private val removed = mutableListOf<Int>()
    private lateinit var saves: File
    private lateinit var states: File

    @Before
    fun setUp() {
        saves = temp.newFolder("saves", "variants", "40")
        states = temp.newFolder("states", "variants", "40")
        coEvery { cache.unitMemberPaths(any(), any(), any()) } answers { listOf(thirdArg<String>()) }
    }

    private fun version(rom: String = ROM) = SaveStateManager(
        savesDir = saves,
        statesDir = states,
        romPath = File(temp.root, "$rom.gbc").absolutePath,
        gameId = 7L,
        activeSaveRepository = mockk(relaxed = true),
        saveCacheManager = cache,
        diskJudge = mockk(relaxed = true),
        secureSaves = true,
        ownerUserId = 3L,
        isVariant = true,
        onLiveStateRemoved = { slot, _ -> removed += slot }
    )

    private fun File.holding(name: String, text: String): File =
        File(this, name).apply { parentFile?.mkdirs(); writeText(text) }

    private fun File.copiesOf(name: String): List<String> = listFiles().orEmpty()
        .filter { it.name.startsWith("$name.") && it.name.endsWith(".argosy-aside") }
        .map { it.readText() }

    @Test
    fun `a new game keeps a copy of the version's save and side files, outside the main version's history`() = runBlocking {
        saves.holding("$ROM.srm", "progress")
        saves.holding("$ROM.rtc", "clock")
        saves.holding("hi/$ROM.hi", "scores")

        val manager = version()
        val result = manager.withRtcFromDisk(manager.restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL))

        assertNull(result.sramData)
        assertNull("the old clock must not reach the new game", result.rtcData)
        assertFalse(File(saves, "$ROM.srm").exists())
        assertEquals(listOf("progress"), saves.copiesOf("$ROM.srm"))
        assertEquals(listOf("clock"), saves.copiesOf("$ROM.rtc"))
        assertEquals(listOf("scores"), File(saves, "hi").copiesOf("$ROM.hi"))
        coVerify(exactly = 0) { cache.cacheAsRollback(any(), any(), any()) }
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
        saves.holding("$ROM.srm", "progress")
        saves.holding("${ROM}_1.mcd", "card")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        val later = version()
        later.adoptLegacySaveIfMissing()

        assertNull(later.restoreSaveForLaunchMode(LaunchMode.RESUME).sramData)
        assertFalse(File(saves, "$ROM.srm").exists())
    }

    private fun mainDiscGame(folder: File): SaveStateManager {
        val roms = temp.newFolder("roms")
        roms.holding("Koudelka (Disc 1).chd", "disc")
        val playlist = roms.holding("Koudelka.m3u", "Koudelka (Disc 1).chd")
        return SaveStateManager(
            savesDir = folder,
            statesDir = states,
            romPath = playlist.absolutePath,
            gameId = 7L,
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
    fun `a second new game leaves the first copy alone`() = runBlocking {
        saves.holding("$ROM.srm", "first")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)
        saves.holding("$ROM.srm", "second")
        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        assertEquals(setOf("first", "second"), saves.copiesOf("$ROM.srm").toSet())
    }

    @Test
    fun `a save that cannot be set aside stays in place and loads`() = runBlocking {
        val longName = "x".repeat(240)
        saves.holding("$longName.srm", "progress")
        states.holding("$longName.state1", "state")

        val result = version(longName).restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        assertEquals("progress", result.sramData?.decodeToString())
        assertEquals("progress", File(saves, "$longName.srm").readText())
        assertEquals("state", File(states, "$longName.state1").readText())
        assertTrue(removed.isEmpty())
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
    fun `resuming a version touches nothing`() = runBlocking {
        saves.holding("$ROM.srm", "progress")

        val result = version().restoreSaveForLaunchMode(LaunchMode.RESUME)

        assertEquals("progress", result.sramData?.decodeToString())
        assertTrue(saves.copiesOf("$ROM.srm").isEmpty())
    }

    @Test
    fun `a new game never moves the main version's files`() = runBlocking {
        val main = temp.newFolder("saves", "main").holding("Emerald (USA).srm", "main progress")
        saves.holding("$ROM.srm", "progress")
        coEvery { cache.unitMemberPaths(any(), any(), any()) } returns listOf(main.absolutePath)

        version().restoreSaveForLaunchMode(LaunchMode.NEW_CASUAL)

        assertEquals("main progress", main.readText())
        assertEquals(listOf("progress"), saves.copiesOf("$ROM.srm"))
    }

    @Test
    fun `a save the core refused is copied beside the version, once, and not into the main version's history`() = runBlocking {
        saves.holding("$ROM.srm", "refused")

        assertTrue(version().preserveUnloadedSave())
        assertTrue(version().preserveUnloadedSave())

        assertEquals("refused", File(saves, "$ROM.srm").readText())
        assertEquals(listOf("refused"), saves.copiesOf("$ROM.srm"))
        coVerify(exactly = 0) { cache.cacheAsRollback(any(), any(), any()) }
    }

    private companion object {
        const val ROM = "Emerald (France)"
    }
}
