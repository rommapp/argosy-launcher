package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.storage.RomPathOwners
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalRomFinderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun finder(
        root: File,
        owned: Set<String> = emptySet(),
        platformRoots: List<File> = listOf(root)
    ) = LocalRomFinder(
        roots = { listOf(root.absolutePath) },
        owners = { RomPathOwners(owned.map { RomPathOwnerRow(gameId = 99, path = it) }) },
        platformRoots = { platformRoots },
        hashesOf = { _, file -> RomFingerprint.hashFile(file) },
        fileDispatcher = Dispatchers.Unconfined,
        maxDepth = 8,
        timeBudgetMs = 60_000L,
        clock = { 0L }
    )

    private fun file(path: String, content: String): File =
        File(temp.root, path).apply {
            parentFile?.mkdirs()
            writeText(content)
        }

    @Test
    fun `a file matching the stored hash wins over a file with the same name`() = runBlocking {
        val renamed = file("moved/Renamed.sfc", "the real rom")
        file("other/Chrono Trigger (USA).sfc", "a different rom")
        val target = RomSearchTarget(
            gameId = 1,
            platformSlug = "snes",
            fileName = "Chrono Trigger (USA).sfc",
            hashes = RomFingerprint.hashFile(renamed)
        )

        val outcome = finder(temp.root).find(listOf(target)).getValue(1)

        assertEquals(RomSearchOutcome.Found(renamed.absolutePath, byHash = true), outcome)
    }

    @Test
    fun `a single file with the same name is found when no hash matches`() = runBlocking {
        val named = file("roms/Chrono Trigger (USA).sfc", "anything")
        val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

        assertEquals(
            RomSearchOutcome.Found(named.absolutePath, byHash = false),
            finder(temp.root).find(listOf(target)).getValue(1)
        )
    }

    @Test
    fun `several files with the same name are offered as a choice`() = runBlocking {
        val first = file("a/Chrono Trigger (USA).sfc", "one")
        val second = file("b/Chrono Trigger (USA).sfc", "two")
        val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

        assertEquals(
            RomSearchOutcome.Ambiguous(listOf(first.absolutePath, second.absolutePath)),
            finder(temp.root).find(listOf(target)).getValue(1)
        )
    }

    @Test
    fun `app-private folders and paths another game owns are never offered`() = runBlocking {
        file("Android/data/some.app/Chrono Trigger (USA).sfc", "private")
        val owned = file("roms/Chrono Trigger (USA).sfc", "owned")
        val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

        assertEquals(
            RomSearchOutcome.NotFound,
            finder(temp.root, owned = setOf(owned.absolutePath)).find(listOf(target)).getValue(1)
        )
    }

    @Test
    fun `a file inside a folder another game owns is never offered`() = runBlocking {
        val inside = file("pc/Some Game/Chrono Trigger (USA).sfc", "inside a folder game")
        val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

        assertEquals(
            RomSearchOutcome.NotFound,
            finder(temp.root, owned = setOf(inside.parentFile!!.absolutePath)).find(listOf(target)).getValue(1)
        )
    }

    @Test
    fun `a single name match outside the platform folders is offered as a choice when no hash is stored`() =
        runBlocking {
            val stray = file("Download/Chrono Trigger (USA).sfc", "anything")
            val platformFolder = File(temp.root, "roms/snes").apply { mkdirs() }
            val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

            assertEquals(
                RomSearchOutcome.Ambiguous(listOf(stray.absolutePath)),
                finder(temp.root, platformRoots = listOf(platformFolder)).find(listOf(target)).getValue(1)
            )
        }

    @Test
    fun `a single name match inside the platform folder is relinked when no hash is stored`() = runBlocking {
        val platformFolder = File(temp.root, "roms/snes").apply { mkdirs() }
        val inside = file("roms/snes/Chrono Trigger (USA).sfc", "anything")
        val target = RomSearchTarget(1, "snes", "Chrono Trigger (USA).sfc", RomHashes())

        assertEquals(
            RomSearchOutcome.Found(inside.absolutePath, byHash = false),
            finder(temp.root, platformRoots = listOf(platformFolder)).find(listOf(target)).getValue(1)
        )
    }
}
