package com.nendo.argosy.data.download

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RomStagingManagerTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var context: Context
    private lateinit var filesDir: File
    private lateinit var destination: File
    private val rom = ByteArray(200_000) { ((it * 7 + 3) % 251).toByte() }
    private val cue = "FILE \"game.bin\" BINARY".toByteArray()

    @Before fun setup() {
        context = mockk()
        filesDir = folder.newFolder("private")
        every { context.filesDir } returns filesDir
        destination = folder.newFolder("roms", "psx")
    }

    private fun stagedTree(manager: RomStagingManager): StagingArea {
        val area = manager.open(StagingManifest(7, 70, "Game", "game.zip", destination.absolutePath, StagingPhase.EXTRACTING))
        File(area.outputDir, "Game").mkdirs()
        File(area.outputDir, "Game/game.bin").writeBytes(rom)
        File(area.outputDir, "Game/game.cue").writeBytes(cue)
        return manager.advance(area, StagingPhase.MOVING, "Game/game.cue")
    }

    @Test fun `staging falls back to internal storage when no app folder is on the destination volume`() {
        val manager = RomStagingManager(context, jvmMover())

        assertEquals(File(filesDir, "rom_staging"), manager.stagingRootFor(destination))
        assertEquals(listOf(File(filesDir, "rom_staging")), manager.stagingRoots())
    }

    @Test fun `staging uses the app folder on the destination volume`() {
        val primary = File("/storage/emulated/0/Android/data/com.nendo.argosy/files")
        val sd = File("/storage/75D7-DC5F/Android/data/com.nendo.argosy/files")
        every { context.getExternalFilesDirs(null) } returns arrayOf(primary, sd)
        val manager = RomStagingManager(context, jvmMover())

        assertEquals(File(sd, "rom_staging"), manager.stagingRootFor(File("/storage/75D7-DC5F/ROMs/psx")))
        assertEquals(File(primary, "rom_staging"), manager.stagingRootFor(File("/storage/emulated/0/ROMs/psx")))
        assertEquals(
            setOf(File(filesDir, "rom_staging"), File(primary, "rom_staging"), File(sd, "rom_staging")),
            manager.stagingRoots().toSet()
        )
    }

    @Test fun `deploy renames the tree into the destination`() = runBlocking {
        val manager = RomStagingManager(context, jvmMover())
        val area = stagedTree(manager)

        assertTrue(manager.deploy(area) { _, _ -> })

        assertArrayEquals(rom, File(destination, "Game/game.bin").readBytes())
        assertArrayEquals(cue, File(destination, "Game/game.cue").readBytes())
        assertTrue(area.outputDir.walkTopDown().none { it.isFile })
        assertTrue(destination.walkTopDown().none { it.name.endsWith(".partial") })
    }

    @Test fun `deploy copies through partials when the mount refuses a rename`() = runBlocking {
        val manager = RomStagingManager(context, StagedFileMover(renameFile = { _, _ -> false }))
        val area = stagedTree(manager)
        File(destination, "Game").mkdirs()
        File(destination, "Game/game.bin.partial").writeBytes(rom + rom)

        assertTrue(manager.deploy(area) { _, _ -> })

        assertArrayEquals(rom, File(destination, "Game/game.bin").readBytes())
        assertArrayEquals(cue, File(destination, "Game/game.cue").readBytes())
        assertTrue(destination.walkTopDown().none { it.name.endsWith(".partial") })
        assertTrue(File(area.outputDir, "Game/game.bin").isFile)
    }

    @Test fun `deploy resumes a copied prefix left in the destination`() = runBlocking {
        val manager = RomStagingManager(context, StagedFileMover(renameFile = { source, target ->
            !target.name.endsWith(".bin") && source.renameTo(target)
        }))
        val area = stagedTree(manager)
        File(destination, "Game").mkdirs()
        File(destination, "Game/game.bin.partial").writeBytes(rom.copyOf(50_000))

        assertTrue(manager.deploy(area) { _, _ -> })

        assertArrayEquals(rom, File(destination, "Game/game.bin").readBytes())
        assertArrayEquals(cue, File(destination, "Game/game.cue").readBytes())
        assertFalse(File(destination, "Game/game.bin.partial").exists())
    }

    @Test fun `deploy succeeds when an earlier run already moved every file`() = runBlocking {
        val manager = RomStagingManager(context, jvmMover())
        val area = stagedTree(manager)
        assertTrue(manager.deploy(area) { _, _ -> })

        assertTrue(manager.deploy(area) { _, _ -> })
    }

    @Test fun `deploy fails when the output is empty and the launch file is absent`() = runBlocking {
        val manager = RomStagingManager(context, jvmMover())
        val area = manager.advance(
            manager.open(StagingManifest(8, 80, "Game", "game.zip", destination.absolutePath, StagingPhase.EXTRACTING)),
            StagingPhase.MOVING, "Game/game.cue"
        )

        assertFalse(manager.deploy(area) { _, _ -> })
    }

    @Test fun `carry renames a verified file into place`() = runBlocking {
        val manager = RomStagingManager(context, jvmMover())
        val source = File(folder.newFolder("staged"), "game.bin.tmp").apply { writeBytes(rom) }
        val target = File(destination, "game.bin")

        assertTrue(manager.carry(source, target))

        assertArrayEquals(rom, target.readBytes())
        assertFalse(source.exists())
    }

    @Test fun `carry copies and removes the staged file when the rename is refused`() = runBlocking {
        val manager = RomStagingManager(context, StagedFileMover(renameFile = { _, _ -> false }))
        val source = File(folder.newFolder("staged"), "game.bin.tmp").apply { writeBytes(rom) }
        val target = File(destination, "game.bin").apply { writeBytes(ByteArray(10)) }

        assertTrue(manager.carry(source, target))

        assertArrayEquals(rom, target.readBytes())
        assertFalse(source.exists())
        assertFalse(File(destination, "game.bin.partial").exists())
    }

    @Test fun `a transfer only manifest survives a reload`() {
        val manager = RomStagingManager(context, jvmMover())
        manager.open(StagingManifest(9, 90, "Game", "game.bin", destination.absolutePath,
            StagingPhase.DOWNLOADING, unpacksInStaging = false))

        val reloaded = RomStagingManager(context, jvmMover()).list().single()

        assertFalse(reloaded.manifest.unpacksInStaging)
        assertEquals(destination, reloaded.destinationDir)
    }
}
