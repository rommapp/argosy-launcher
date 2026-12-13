package com.nendo.argosy.data.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.sync.platform.SigilRoute
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.sigil.PosixFileAccess
import com.nendo.sigil.Sigil
import com.nendo.sigil.SigilException
import com.nendo.sigil.SigilResult
import com.nendo.sigil.SigilSyncResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the real Sigil library over a Peanuts Saves folder, inside this app's own cache folder.
 */
@RunWith(AndroidJUnit4::class)
class OpenSavesFolderDeviceTest {

    private val scratch = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "open_saves_test")
    private val picked = File(scratch, "saves/Switch saves")
    private val packaged = File(scratch, "files")

    @Before
    fun setUp() {
        scratch.deleteRecursively()
        fill(picked)
        fill(File(packaged, "saves"))
    }

    @After
    fun tearDown() {
        scratch.deleteRecursively()
    }

    private fun fill(games: File) {
        write(games, "$TITLE/save.bin", "account")
        write(games, "$TITLE/slots/one.bin", "slot")
        write(games, "${TITLE}_device/shared.bin", "device")
        write(games, "${TITLE}_user_0123456789abcdef0123456789abcdef/save.bin", "second user")
        write(games, "$OTHER/save.bin", "another game")
    }

    private fun write(dir: File, path: String, text: String) =
        File(dir, path).apply { parentFile?.mkdirs() }.writeText(text)

    private fun route(root: File, open: Boolean) =
        SigilRoute("peanuts", root.absolutePath, null, null, openFolder = open)

    private fun game() = SigilResult.persisted("switch", TITLE, TITLE, 0)

    private fun collect(route: SigilRoute, state: ByteArray? = null): SigilSyncResult = Sigil.collect(
        game = game(),
        core = route.layout,
        contentPath = "game.nup",
        saveRoot = route.sigilRoot,
        state = state,
        unmanaged = true,
        fileAccess = route.accessThrough(PosixFileAccess)
    )

    private fun restore(route: SigilRoute, unit: ByteArray): SigilSyncResult = Sigil.restore(
        unit = unit,
        game = game(),
        core = route.layout,
        contentPath = "game.nup",
        saveRoot = route.sigilRoot,
        unmanaged = true,
        overwriteLocal = true,
        fileAccess = route.accessThrough(PosixFileAccess)
    )

    @Test
    fun aPickedFolderCollectsTheSameUnitAsTheAndroidDataFolder() {
        val fromPicked = collect(route(picked, open = true))
        val fromPackaged = collect(route(packaged, open = false))

        assertNotNull(fromPicked.data)
        assertEquals(fromPackaged.contentHash, fromPicked.contentHash)
        assertEquals(fromPackaged.identityHash, fromPicked.identityHash)
    }

    @Test
    fun aRestoreWritesTheGameAndLeavesEverythingElse() {
        val unit = requireNotNull(collect(route(packaged, open = false)).data)
        write(picked, "$TITLE/save.bin", "older")
        write(picked, "notes.txt", "mine")

        val restored = restore(route(picked, open = true), unit)

        assertEquals("account", File(picked, "$TITLE/save.bin").readText())
        assertEquals("slot", File(picked, "$TITLE/slots/one.bin").readText())
        assertEquals("device", File(picked, "${TITLE}_device/shared.bin").readText())
        assertEquals("another game", File(picked, "$OTHER/save.bin").readText())
        assertEquals("mine", File(picked, "notes.txt").readText())
        assertFalse(File(picked, "saves").exists())
        assertFalse(collect(route(picked, open = true), restored.state).changed)
    }

    @Test
    fun aRestoreFillsAFolderWithNoSaveYet() {
        val unit = requireNotNull(collect(route(packaged, open = false)).data)
        val empty = File(scratch, "Empty").apply { mkdirs() }

        restore(route(empty, open = true), unit)

        assertTrue(File(empty, "$TITLE/save.bin").isFile)
        assertTrue(File(empty, "${TITLE}_device/shared.bin").isFile)
    }

    private fun collectAs(saveId: String): SigilSyncResult {
        val route = route(packaged, open = false)
        return Sigil.collect(
            game = SigilResult.persisted("switch", TITLE, saveId, 0),
            core = route.layout,
            contentPath = "Game",
            saveRoot = route.sigilRoot,
            unmanaged = true,
            fileAccess = route.accessThrough(PosixFileAccess)
        )
    }

    @Test
    fun aGameKnownOnlyByItsTitleIdIsCollected() {
        write(File(packaged, "saves"), "$TITLE.work/save.bin", "transaction copy")
        write(File(packaged, "saves"), "${TITLE}_device.work/shared.bin", "transaction copy")
        val titleOnly = GameEntity(
            id = 1L, platformId = 1L, platformSlug = "switch", title = "Game", sortTitle = "game",
            localPath = null, rommId = 1L, igdbId = null, source = GameSource.ROMM_REMOTE,
            titleId = TITLE, saveId = null, playableInPeanuts = true
        )

        val refused = runCatching { collectAs("") }.exceptionOrNull() as? SigilException
        assertEquals(SigilException.INVALID_ARG, refused?.code)
        assertEquals(
            collect(route(packaged, open = false)).contentHash,
            collectAs(SigilSaveHandler.saveIdOf(titleOnly)).contentHash
        )
    }

    private companion object {
        const val TITLE = "0100A3501946E000"
        const val OTHER = "0100152000022000"
    }
}
