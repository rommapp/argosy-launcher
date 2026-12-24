package com.nendo.argosy.data.sync

import android.provider.Settings
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.SaveCacheManager.LocalSaveProbe
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SaveWithinRoot
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant

class MissedSessionSavesTest {
    private val playSessionDao = mockk<PlaySessionDao>()
    private val saveCacheDao = mockk<SaveCacheDao>()
    private val savePathResolver = mockk<SavePathResolver>()
    private val registry = mockk<PlatformSaveHandlerRegistry>(relaxed = true)
    private val ownership = mockk<SaveOwnershipTracker>()
    private val fal = mockk<FileAccessLayer>(relaxed = true)
    private val missed = MissedSessionSaves(
        mockk(relaxed = true), playSessionDao, saveCacheDao, savePathResolver, registry, ownership, fal
    )

    private val kept = Instant.parse("2026-12-01T10:00:00Z")
    private val sessionStart = Instant.parse("2026-12-02T10:00:00Z")
    private val sessionEnd = Instant.parse("2026-12-02T11:00:00Z")
    private val active = SaveCacheEntity(
        id = 1L, gameId = GAME_ID, emulatorId = EMULATOR, cachedAt = kept, saveSize = 1L, cachePath = "a.srm",
        contentHash = "kept", identityHash = "kept"
    )

    @Before
    fun setup() {
        mockkStatic(Settings.Secure::class)
        every { Settings.Secure.getString(any(), Settings.Secure.ANDROID_ID) } returns DEVICE
        coEvery { saveCacheDao.getByGameAndHash(any(), any(), any(), any()) } returns null
        coEvery { saveCacheDao.getLatestByGameAndIdentity(any(), any(), any(), any()) } returns null
        coEvery { ownership.claim(any(), any()) } returns SaveClaim.Unowned
        coEvery { registry.sigil.saveWithin(any(), any(), any()) } returns null
        coEvery { playSessionDao.wasRunningAt(GAME_ID, OWNER, DEVICE, any(), any()) } answers {
            sessionStart <= arg<Instant>(3) && sessionEnd >= arg<Instant>(4)
        }
    }

    @After
    fun tearDown() = unmockkStatic(Settings.Secure::class)

    private fun writtenAt(time: Instant) {
        every { fal.lastModified(PATH) } returns time.toEpochMilli()
    }

    private suspend fun isMissed(disk: LocalSaveProbe.Present = LocalSaveProbe.Present("disk", "disk-alone"), active: SaveCacheEntity = this.active) =
        missed.isMissed(PATH, EMULATOR, disk, active, OWNER)

    @Test
    fun `a save written during a session is the player's`() = runTest {
        writtenAt(sessionStart.plusSeconds(600))
        assertTrue(isMissed())

        writtenAt(sessionEnd.plusSeconds(20))
        assertTrue("an emulator may write as it closes", isMissed())
    }

    @Test
    fun `a save written outside every session is not`() = runTest {
        writtenAt(sessionStart.minusSeconds(1))
        assertFalse(isMissed())

        writtenAt(sessionEnd.plusSeconds(600))
        assertFalse(isMissed())
    }

    @Test
    fun `a save older than the one Argosy kept is not`() = runTest {
        writtenAt(sessionStart.plusSeconds(600))

        assertFalse(isMissed(active = active.copy(cachedAt = sessionEnd)))
    }

    @Test
    fun `a save already in the history is not, whatever its clock says`() = runTest {
        writtenAt(sessionStart.plusSeconds(600))
        coEvery { saveCacheDao.getLatestByGameAndIdentity(GAME_ID, 0L, OWNER, "disk-alone") } returns active
        assertFalse(isMissed())
    }

    @Test
    fun `another account's save and a hardcore one are left to their own rules`() = runTest {
        writtenAt(sessionStart.plusSeconds(600))
        assertFalse(isMissed(active = active.copy(isHardcore = true)))

        coEvery { ownership.claim(PATH, EMULATOR) } returns SaveClaim.Foreign(9L)
        assertFalse(isMissed())
    }

    @Test
    fun `a clock file written later does not date the save`() = runTest {
        val save = File("$PATH/Game.srm")
        coEvery { registry.sigil.saveWithin(any(), EMULATOR, PATH) } returns SaveWithinRoot("key", listOf(save, File("$PATH/Game.rtc")))
        coEvery { savePathResolver.newestWriteTime(SaveWithinRoot("key", listOf(save))) } returns sessionStart.minusSeconds(5).toEpochMilli()

        assertFalse(isMissed())
    }

    private companion object {
        const val GAME_ID = 1L
        const val OWNER = 3L
        const val DEVICE = "device"
        const val EMULATOR = "pokedaisy"
        const val PATH = "/saves/game.srm"
    }
}
