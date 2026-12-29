package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.model.VariantCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class NetplayRomSearchTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val library = NetplayTestLibrary()
    private val clock = TestTimeSource()
    private val read = mutableListOf<String>()
    private val search by lazy {
        NetplayRomSearch(
            gameFileDao = library.gameFileDao,
            hasher = object : RomHashProvider {
                override fun computeRomHashPrefix(file: File): String? {
                    read += file.name
                    clock += 1.seconds
                    return RomHashComputer.computeRomHashPrefix(file)
                }
            },
            clock = clock,
            longestReading = 5.seconds
        )
    }

    private fun rom(name: String, content: String = name): File = File(temp.root, name).apply { writeText(content) }

    private fun zip(name: String, inside: String, content: String): File = File(temp.root, name).also { file ->
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry(inside))
            it.write(content.toByteArray())
            it.closeEntry()
        }
    }

    private fun hashOf(content: String): String =
        requireNotNull(RomHashComputer.computeRomHashPrefix(File(temp.root, "hashed").apply { writeText(content) }))

    private fun find(content: String, title: String = "", igdbId: Long? = null, size: Long? = null, platforms: Set<String> = setOf("snes")) =
        runBlocking { search.find(WantedRom(hashOf(content), title, igdbId, size)) { it in platforms } }

    private fun titleOf(result: RomSearchResult): String? = (result as? RomSearchResult.Found)?.game?.title

    @Test
    fun `the same file is found under another title, with IGDB ids on neither side or on one`() {
        library.game("Zelda", rom("zelda.sfc", "zelda"))
        library.game("Metroid", rom("metroid.sfc"), igdbId = 5)
        assertEquals("Zelda", titleOf(find("zelda", title = "A Link to the Past")))
        assertEquals("Zelda", titleOf(find("zelda", title = "A Link to the Past", igdbId = 1026)))
        assertEquals("Metroid", titleOf(find("metroid.sfc", title = "Super Metroid")))
    }

    @Test
    fun `of two games with one IGDB id, the one with the file counts`() {
        library.game("Zelda (Europe)", rom("eu.sfc"), igdbId = 1026)
        library.game("Zelda (USA)", rom("us.sfc"), igdbId = 1026)
        assertEquals("Zelda (USA)", titleOf(find("us.sfc", igdbId = 1026)))
        assertEquals("Zelda (Europe)", titleOf(find("eu.sfc", igdbId = 1026)))
    }

    @Test
    fun `another file under the same title or id is another version, and any other game is none`() {
        library.game("Zelda", rom("eu.sfc"), igdbId = 1026)
        assertEquals(RomSearchResult.OtherVersion, find("us.sfc", title = "zelda"))
        assertEquals(RomSearchResult.OtherVersion, find("us.sfc", title = "Triforce", igdbId = 1026))
        assertEquals(RomSearchResult.NotFound, find("us.sfc", title = "Metroid", igdbId = 7))
    }

    @Test
    fun `each of a pair of games is found by its own file`() {
        val pairs = listOf("Pokemon - Red Version" to "gb", "Pokemon - Blue Version" to "gb", "Pokemon - Gold Version" to "gbc", "Pokemon - Silver Version" to "gbc")
        pairs.forEach { (title, platform) -> library.game(title, rom("$title.$platform", title), platform) }
        for ((title, _) in pairs) {
            assertEquals(title, titleOf(find(title, title, size = title.length.toLong(), platforms = setOf("gb", "gbc"))))
        }
        assertEquals(RomSearchResult.NotFound, find("Pokemon - Yellow Version", "Pokemon - Yellow Version", platforms = setOf("gb", "gbc")))
    }

    @Test
    fun `a zipped game matches its unpacked file, by content and by size`() {
        library.game("Zelda", zip("zelda.zip", "Zelda.sfc", "zelda"))
        assertEquals("Zelda", titleOf(find("zelda")))
        assertEquals("Zelda", titleOf(find("zelda", size = 5)))
        assertNull(titleOf(find("zelda", size = 6)))
    }

    @Test
    fun `only files of the room's size and platforms are read`() {
        library.game("Same size", rom("a.sfc", "12345"))
        library.game("Other size", rom("b.sfc", "1234567"))
        library.game("Other platform", rom("c.gba", "12345"), platformSlug = "gba")
        find("54321", size = 5)
        assertEquals(listOf("a.sfc"), read)
    }

    @Test
    fun `likely files are read first, and what was read is kept`() {
        val other = library.game("Another", rom("another.sfc")).also { library.file(it, File(temp.root, "another.sfc")) }
        val likely = library.game("Zelda no Densetsu", rom("jp.sfc")).also { library.file(it, File(temp.root, "jp.sfc")) }
        find("us.sfc", title = "Zelda")
        assertEquals(listOf("jp.sfc", "another.sfc"), read)
        assertEquals(setOf(other.id, likely.id), library.files.filter { it.romHashPrefix != null }.map { it.gameId }.toSet())
        assertEquals("Another", titleOf(find("another.sfc")))
        assertEquals("read again", 2, read.size)
    }

    @Test
    fun `a large library is read a part at a time until the file is found`() {
        repeat(12) { library.game("Game $it", rom("$it.sfc")) }
        assertEquals(RomSearchResult.NotFound, find("11.sfc"))
        assertEquals(5, read.size)
        assertEquals(RomSearchResult.NotFound, find("11.sfc"))
        assertEquals("Game 11", titleOf(find("11.sfc")))
        assertEquals(12, read.size)
    }

    @Test
    fun `a version of a game is launched as that version, and its music is never read`() {
        val game = library.game("Zelda", rom("zelda.sfc"))
        library.file(game, File(temp.root, "zelda.sfc"))
        val patched = library.file(game, rom("patched.sfc"), category = VariantCategory.PATCH)
        library.file(game, rom("theme.mp3"), category = VariantCategory.SOUNDTRACK)
        assertEquals(patched.id, (find("patched.sfc") as RomSearchResult.Found).variantFileId)
        assertNull((find("zelda.sfc") as RomSearchResult.Found).variantFileId)
        find("nothing")
        assertEquals(listOf("patched.sfc", "zelda.sfc"), read.sorted())
    }

    @Test
    fun `related arcade sets share files, so the game has to be the room's too`() {
        library.game("Fighter II Champion", zip("sf2ce.zip", "shared.bin", "shared"), platformSlug = "arcade", igdbId = 7)
        library.game("Dudley's Quest", zip("dudley.zip", "shared.bin", "shared"), platformSlug = "neogeo")
        fun findSet(title: String, igdbId: Long?) = find("shared", title, igdbId, platforms = setOf("arcade", "neogeo"))
        assertEquals(RomSearchResult.NotFound, findSet("Fighter II", igdbId = 6))
        assertEquals(RomSearchResult.NotFound, findSet("Fighter II", igdbId = null))
        assertEquals("Fighter II Champion", titleOf(findSet("Another Name", igdbId = 7)))
        assertEquals("Fighter II Champion", titleOf(findSet("Fighter II: Champion", igdbId = null)))
        assertEquals("Dudley's Quest", titleOf(findSet("Dudley's Quest", igdbId = 9)))
    }

    @Test
    fun `a room that names no file finds none`() {
        library.game("Zelda", rom("zelda.sfc"))
        val result = runBlocking { search.find(WantedRom("", "Zelda", null)) { true } }
        assertEquals(RomSearchResult.NotFound, result)
        assertEquals(emptyList<String>(), read)
    }
}
