package com.nendo.argosy.data.sync.platform

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PokeDaisySaveNamesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun zip(name: String, vararg entries: Pair<String, Int>): File =
        File(temp.root, name).also { file ->
            ZipOutputStream(file.outputStream()).use { out ->
                entries.forEach { (entry, size) ->
                    out.putNextEntry(ZipEntry(entry))
                    out.write(ByteArray(size))
                    out.closeEntry()
                }
            }
        }

    private val heartAndSoul get() = zip("Pokemon Heart and Soul.gba.zip", "Pokemon Heart and Soul.gba" to 1024)

    @Test
    fun `a zipped rom saves under the stem of the rom inside before the zip's own stem`() {
        assertEquals(
            listOf("Pokemon Heart and Soul", "Pokemon Heart and Soul.gba"),
            PokeDaisySaveNames.candidates(heartAndSoul)
        )
    }

    @Test
    fun `the first stem with a save on disk wins`() {
        val rom = heartAndSoul

        assertEquals(
            "Pokemon Heart and Soul",
            PokeDaisySaveNames.stemFor(rom, listOf("Pokemon Heart and Soul.gba.sav", "Pokemon Heart and Soul.sav"))
        )
        assertEquals(
            "Pokemon Heart and Soul.gba",
            PokeDaisySaveNames.stemFor(rom, listOf("Pokemon Heart and Soul.gba.sav", "Other.sav"))
        )
        assertEquals("Pokemon Heart and Soul", PokeDaisySaveNames.stemFor(rom, listOf("pokemon heart and soul.SRM")))
    }

    @Test
    fun `with no save on disk the rom inside names it`() {
        assertEquals("Pokemon Heart and Soul", PokeDaisySaveNames.stemFor(heartAndSoul, emptyList()))
    }

    @Test
    fun `the rom inside is the largest gba entry and skips hidden and mac metadata entries`() {
        val rom = zip(
            "Heart.zip",
            "readme.txt" to 4096,
            "__MACOSX/._HGSS v1.2.gba" to 4096,
            "roms/.hidden.gba" to 4096,
            "roms/Patch.gb" to 8192,
            "roms/HGSS v1.2.gba" to 2048,
            "roms/tiny.gba" to 100
        )

        assertEquals(listOf("HGSS v1.2", "Heart"), PokeDaisySaveNames.candidates(rom))
    }

    @Test
    fun `a rom outside an archive saves under its stem`() {
        val rom = File(temp.root, "Pokemon Emerald.gba").apply { writeBytes(ByteArray(1024)) }

        assertEquals(listOf("Pokemon Emerald"), PokeDaisySaveNames.candidates(rom))
        assertEquals("Pokemon Emerald", PokeDaisySaveNames.stemFor(rom, listOf("Pokemon Emerald.gba.sav")))
    }

    @Test
    fun `an archive whose rom cannot be read falls back to its own stems`() {
        val rom = File(temp.root, "Broken.gba.zip").apply { writeBytes(ByteArray(64)) }

        assertEquals(listOf("Broken", "Broken.gba"), PokeDaisySaveNames.candidates(rom))
    }
}
