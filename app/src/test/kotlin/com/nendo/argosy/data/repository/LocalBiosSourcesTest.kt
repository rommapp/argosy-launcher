package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.LocalBiosPlacement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class LocalBiosSourcesTest {

    private val root = File("build/tmp/local-bios-sources")

    @Before
    fun setUp() {
        root.deleteRecursively()
        root.mkdirs()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun file(path: String) = File(root, path).apply {
        parentFile.mkdirs()
        writeBytes(ByteArray(4))
    }

    @Test
    fun `platform folders are recognised by slug or alias and the bios folder is not one`() {
        File(root, "psx").mkdirs()
        File(root, "PS1").mkdirs()
        File(root, "Saturn").mkdirs()
        File(root, "BIOS").mkdirs()
        File(root, "screenshots").mkdirs()

        val folders = LocalBiosSources.platformFoldersIn(root).mapKeys { it.key.name }

        assertEquals(mapOf("psx" to "psx", "PS1" to "psx", "Saturn" to "saturn"), folders)
    }

    @Test
    fun `candidates cover the library bios folder, each platform bios folder and loose platform files`() {
        val shared = file("bios/scph5501.bin")
        val scoped = file("ps2/BIOS/SCPH-70012.bin")
        val loose = file("psx/scph5502.bin")
        file("psx/.scph5500.bin")
        file("psx/Game (USA)/track 01.bin")
        file("unsorted/scph1001.bin")

        val candidates = LocalBiosSources.candidates(root, LocalBiosSources.platformFoldersIn(root))

        assertEquals(
            setOf(
                LocalBiosCandidate(shared, LocalBiosPlacement.LIBRARY_BIOS_FOLDER, null),
                LocalBiosCandidate(scoped, LocalBiosPlacement.PLATFORM_BIOS_FOLDER, "ps2"),
                LocalBiosCandidate(loose, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER, "psx")
            ),
            candidates.toSet()
        )
    }

    @Test
    fun `a folder named bios in any case is a bios folder`() {
        assertTrue(LocalBiosSources.isBiosFolder(File(root, "Bios")))
        assertFalse(LocalBiosSources.isBiosFolder(File(root, "bios-backup")))
    }
}
