package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMRom
import com.nendo.argosy.data.remote.romm.RomMRomFile
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File

class SnapshotFileResolverTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val api = mockk<RomMApi>()
    private val gameFileDao = mockk<GameFileDao>()
    private val saveVersionKeys = mockk<SaveVersionKeys>()
    private val recorded = mutableListOf<Long>()

    private fun file(name: String, category: String? = "game", path: String = "roms/game") =
        RomMRomFile(name.hashCode().toLong(), ROMM_ID, name, path, 1L, "$path/$name", category)

    private fun row(rommName: String, localPath: String?) = GameFileEntity(
        gameId = GAME_ID,
        rommFileId = file(rommName).id,
        fileName = rommName,
        filePath = "roms/game",
        category = "game",
        fileSize = 1L,
        localPath = localPath
    )

    private fun resolve(
        localPath: String?,
        files: List<RomMRomFile>,
        rows: List<GameFileEntity> = emptyList(),
        rommName: String = "Game folder"
    ): String? = runBlocking {
        coEvery { gameFileDao.getFilesForGame(GAME_ID) } returns rows
        coEvery { api.getRom(ROMM_ID) } returns Response.success(
            RomMRom(id = ROMM_ID, platformId = 1L, platformSlug = "gba", name = "Emerald", fileName = rommName, files = files)
        )
        val game = GameEntity(
            id = GAME_ID, title = "Emerald", sortTitle = "emerald", platformId = 1L, platformSlug = "gba",
            rommId = ROMM_ID, igdbId = null, localPath = localPath, source = GameSource.ROMM_SYNCED
        )
        coEvery { saveVersionKeys.recordMainFile(GAME_ID, localPath, capture(recorded)) } returns Unit
        coEvery { saveVersionKeys.adoptListedFiles(GAME_ID, any(), any(), true) } returns Unit
        SnapshotFileResolver(gameFileDao, saveVersionKeys).fileOf(api, VersionFile.ofMain(game))?.fileName
    }

    @Test
    fun `a match by name, by record or by a playlist's first disc is recorded as the main file`() {
        val renamed = "Emerald (USA) (Rev 1).gba"
        val discs = listOf(file("FF7 (USA) (Disc 2).chd"), file("FF7 (USA) (Disc 1).chd"))

        resolve("/roms/$US", listOf(file(FR), file(US)))
        resolve("/roms/$US", listOf(file(FR), file(renamed)), rows = listOf(row(renamed, "/roms/$US")))
        resolve("/roms/FF7/FF7.m3u", discs)

        assertEquals(listOf(file(US).id, file(renamed).id, discs.last().id), recorded)
    }

    @Test
    fun `an only file, an archive of the same name and a track sheet are used without being recorded`() {
        assertEquals("Emerald.zip", resolve("/roms/$US", listOf(file("Emerald.zip"))))
        assertEquals("FF7.zip", resolve("/roms/FF7/FF7.m3u", listOf(file("FF7.zip"))))
        resolve("/roms/$US", listOf(file("Emerald (France).zip"), file("Emerald (USA).zip")))
        resolve("/roms/Lunar.chd", listOf(file("Lunar (USA) (Track 1).bin"), file("Lunar (USA).cue")))
        assertNull(resolve("/roms/$US", listOf(file(FR), file("Emerald (Germany).gba"))))

        assertEquals(emptyList<Long>(), recorded)
    }

    private fun resolveOther(row: GameFileEntity, listed: List<RomMRomFile>): Long? = runBlocking {
        coEvery { gameFileDao.getById(ROW) } returns row
        coEvery { api.getRom(ROMM_ID) } returns Response.success(
            RomMRom(id = ROMM_ID, platformId = 1L, platformSlug = "gba", name = "Emerald", fileName = "Emerald", files = listed)
        )
        coEvery { saveVersionKeys.adoptListedFiles(GAME_ID, any(), any(), true) } returns Unit
        val game = GameEntity(
            id = GAME_ID, title = "Emerald", sortTitle = "emerald", platformId = 1L, platformSlug = "gba",
            rommId = ROMM_ID, igdbId = null, localPath = "/roms/$FR", source = GameSource.ROMM_SYNCED
        )
        val version = VersionFile(SaveVersion(GAME_ID, row.rommFileId ?: -ROW), game, variantFileId = ROW)
        SnapshotFileResolver(gameFileDao, saveVersionKeys).fileOf(api, version)?.id
    }

    @Test
    fun `another version is only ever its own RomM file`() {
        val french = row(FR, "/roms/$FR").copy(id = ROW)

        assertEquals(file(FR).id, resolveOther(french, listOf(file(US), file(FR))))
        assertNull(resolveOther(french, listOf(file(US))))
        assertNull(resolveOther(french.copy(rommFileId = null), listOf(file(US), file(FR))))
    }

    @Test
    fun `the launched file is matched by name among versions`() {
        assertEquals(US, resolve("/roms/$US", listOf(file(FR), file(US))))
    }

    @Test
    fun `a main version missing on RomM never resolves to another version`() {
        assertNull(resolve("/roms/$US", listOf(file(FR), file("Emerald (Germany).gba"))))
    }

    @Test
    fun `one other version left on RomM is not the launched file when it is its own download`() {
        val french = temp.newFile(FR)

        assertNull(resolve("/roms/$US", listOf(file(FR)), rows = listOf(row(FR, french.absolutePath))))
    }

    @Test
    fun `a file renamed on RomM is found through its record`() {
        val renamed = "Emerald (USA) (Rev 1).gba"

        assertEquals(
            renamed,
            resolve("/roms/$US", listOf(file(FR), file(renamed)), rows = listOf(row(FR, null), row(renamed, "/roms/$US")))
        )
    }

    @Test
    fun `a renamed or extracted single file keeps its only RomM file`() {
        assertEquals("Emerald.zip", resolve("/roms/$US", listOf(file("Emerald.zip"))))
        assertEquals("Emerald.zip", resolve("/roms/$US", listOf(file("Emerald.zip"), file("Kaizo.gba", category = "hack"))))
    }

    @Test
    fun `an extracted version matches the archive of the same name`() {
        val files = listOf(file("Emerald (France).zip"), file("Emerald (USA).zip"))

        assertEquals("Emerald (USA).zip", resolve("/roms/$US", files))
    }

    @Test
    fun `a playlist game keeps its first disc`() {
        val discs = listOf(
            file("FF7 (USA) (Disc 2).chd"), file("FF7 (USA) (Disc 1).chd"), file("FF7 (USA) (Disc 3).chd")
        )

        assertEquals("FF7 (USA) (Disc 1).chd", resolve("/roms/FF7/FF7.m3u", discs))
    }

    @Test
    fun `a playlist game of cue sheets keeps the first disc's sheet`() {
        val discs = listOf(1, 2).flatMap {
            listOf(file("GT2 (Disc $it) (Mode $it).bin"), file("GT2 (Disc $it) (Mode $it).cue"))
        }

        assertEquals("GT2 (Disc 1) (Mode 1).cue", resolve("/roms/GT2/GT2.m3u", discs))
    }

    @Test
    fun `a playlist game with another version beside it resolves to its own first disc`() {
        val folder = temp.newFolder("FF7")
        val own = listOf("FF7 (USA) (Disc 1).chd", "FF7 (USA) (Disc 2).chd")
        own.forEach { File(folder, it).writeText("disc") }
        val playlist = File(folder, "FF7.m3u").apply { writeText(own.joinToString("\n")) }
        val french = listOf(file("FF7 (France) (Disc 1).chd"), file("FF7 (France) (Disc 2).chd"))

        assertEquals(own.first(), resolve(playlist.absolutePath, french + own.map { file(it) }))
        assertNull(resolve("/gone/FF7.m3u", french + own.map { file(it) }))
    }

    @Test
    fun `discs of two regions are not one set`() {
        assertNull(resolve("/roms/FF7.m3u", listOf(file("FF7 (France) (Disc 1).chd"), file("FF7 (USA) (Disc 2).chd"))))
    }

    @Test
    fun `cue and gdi sets keep their sheet`() {
        val cue = listOf(file("Lunar (USA) (Track 1).bin"), file("Lunar (USA) (Track 2).bin"), file("Lunar (USA).cue"))
        val gdi = listOf(file("track01.bin"), file("track02.raw"), file("Sonic.gdi"))

        assertEquals("Lunar (USA).cue", resolve("/roms/Lunar.chd", cue))
        assertEquals("Sonic.gdi", resolve("/roms/Sonic Adventure.chd", gdi))
    }

    @Test
    fun `sheets of two regions are different versions`() {
        val files = listOf("France", "Germany").flatMap { listOf(file("Lunar ($it).cue"), file("Lunar ($it).bin")) }

        assertNull(resolve("/roms/Lunar (USA).cue", files))
    }

    @Test
    fun `a folder game keeps the file it had`() {
        val files = listOf(file("monkey.000"), file("SOUND.DAT"), file("art.lfl"))
        val folder = temp.newFolder("Monkey Island")

        assertEquals("art.lfl", resolve(folder.absolutePath, files))
        assertEquals("art.lfl", resolve("/gone/Monkey", files, rommName = "Monkey"))
    }

    @Test
    fun `files below the game's own folder that RomM did not sort are not versions`() {
        for (category in listOf(null, "game")) {
            for (name in listOf("notes.txt", "Aardvark.gba")) {
                val files = listOf(file("Emerald.gba"), file(name, category = category, path = "roms/game/extras"))

                assertEquals("$name as $category", "Emerald.gba", resolve("/roms/renamed.gba", files))
            }
        }
    }

    private companion object {
        const val GAME_ID = 7L
        const val ROW = 40L
        const val ROMM_ID = 70L
        const val US = "Emerald (USA).gba"
        const val FR = "Emerald (France).gba"
    }
}
